import { useCallback, useEffect, useRef, useState } from 'react';
import { api, wsUrl } from '../api/client';
import { shouldCelebrateBall, isWicketCelebrationVariant, resolveCelebrationVariant } from '../util/celebrations';
import { pickNewerLiveState } from '../util/liveStateProgress';

/** Lightweight score poll — keeps hero score and ball feed in sync when WS is flaky. */
const LIVE_SCORE_POLL_MS = 2500;
/** Full scorecard (batting/bowling tables) refresh interval. */
const SCORECARD_POLL_MS = 5000;
const WS_STALE_MS = 9000;
const WS_RECONNECT_MS = 2000;
const PREVIEW_DEDUPE_MS = 20000;

const TERMINAL_STATUSES = new Set(['COMPLETED', 'CANCELLED']);

export function isCelebrationVariant(variant) {
  return shouldCelebrateBall({ variant });
}

/** Map engine state status to match detail status enum. */
function mapLiveStatus(wsStatus) {
  if (!wsStatus) return null;
  const map = {
    SCHEDULED: 'SCHEDULED',
    LIVE: 'LIVE',
    STOPPED: 'STOPPED',
    INNINGS_BREAK: 'INNINGS_BREAK',
    SUPER_OVER_BREAK: 'SUPER_OVER_BREAK',
    RESULT_PENDING: 'RESULT_PENDING',
    COMPLETED: 'COMPLETED',
  };
  return map[wsStatus] || wsStatus;
}

export default function useMatchLive(
  matchId,
  detail,
  setDetail,
  watchMatch = true,
  refreshScorecardEnabled = true
) {
  const [liveState, setLiveState] = useState(null);
  const [wsConnected, setWsConnected] = useState(false);
  const [wsFresh, setWsFresh] = useState(false);
  const [ballEvent, setBallEvent] = useState(null);
  const [celebration, setCelebration] = useState(null);
  const [feedResyncToken, setFeedResyncToken] = useState(0);
  const lastBallSeqRef = useRef(0);
  const lastWsMessageAtRef = useRef(0);
  const recentPreviewRef = useRef(null);
  const detailLiveSyncedRef = useRef(false);

  const applyLiveState = useCallback((incoming) => {
    if (!incoming) return;
    setLiveState((prev) => pickNewerLiveState(prev, incoming));
  }, []);

  useEffect(() => {
    detailLiveSyncedRef.current = false;
    lastBallSeqRef.current = 0;
    lastWsMessageAtRef.current = 0;
  }, [matchId]);

  useEffect(() => {
    if (!detail?.liveState || detailLiveSyncedRef.current) return;
    applyLiveState(detail.liveState);
    detailLiveSyncedRef.current = true;
  }, [detail?.liveState, matchId, applyLiveState]);

  const syncDetailFromLiveState = useCallback(
    (state) => {
      const mapped = mapLiveStatus(state.status);
      if (!mapped) return;
      setDetail((prev) => {
        if (!prev) return prev;
        return {
          ...prev,
          status: mapped,
          liveState: pickNewerLiveState(prev.liveState, state),
        };
      });
    },
    [setDetail]
  );

  const refreshLiveScore = useCallback(() => {
    if (!matchId) return;
    api
      .publicScoreboard(matchId)
      .then(({ state }) => {
        if (!state) return;
        applyLiveState(state);
        syncDetailFromLiveState(state);
      })
      .catch(() => {});
  }, [matchId, applyLiveState, syncDetailFromLiveState]);

  const refreshScorecard = useCallback(() => {
    if (!matchId || !refreshScorecardEnabled) return;
    api
      .publicMatch(matchId)
      .then((d) => {
        setDetail((prev) =>
          prev
            ? {
                ...prev,
                status: d.status,
                resultText: d.resultText,
                statusLine: d.statusLine,
                scorecard: d.scorecard,
                homeTeam: d.homeTeam,
                awayTeam: d.awayTeam,
                liveState: pickNewerLiveState(prev.liveState, d.liveState),
                motmPlayerName: d.motmPlayerName,
                matchMvp: d.matchMvp,
                effectiveBallType: d.effectiveBallType,
                scorers: d.scorers,
              }
            : d
        );
        applyLiveState(d.liveState);
      })
      .catch(() => {});
  }, [matchId, setDetail, refreshScorecardEnabled, applyLiveState]);

  const requestFeedResync = useCallback(() => {
    setFeedResyncToken((token) => token + 1);
  }, []);

  const prevLiveInningsRef = useRef(null);
  const prevCreaseRef = useRef(null);
  useEffect(() => {
    const inn = liveState?.innings;
    if (!inn || inn === prevLiveInningsRef.current) return;
    prevLiveInningsRef.current = inn;
    requestFeedResync();
    refreshScorecard();
  }, [liveState?.innings, requestFeedResync, refreshScorecard]);

  useEffect(() => {
    if (!liveState?.strikerId && !liveState?.nonStrikerId) return;
    const creaseKey = `${liveState.strikerId}:${liveState.nonStrikerId}`;
    if (creaseKey === prevCreaseRef.current) return;
    prevCreaseRef.current = creaseKey;
    refreshScorecard();
  }, [liveState?.strikerId, liveState?.nonStrikerId, refreshScorecard]);

  const maybeCelebrateBall = useCallback((payload) => {
    if (!shouldCelebrateBall(payload)) return;
    const variant = resolveCelebrationVariant(payload);
    const preview = recentPreviewRef.current;
    if (
      preview &&
      isWicketCelebrationVariant(variant) &&
      isWicketCelebrationVariant(preview.variant) &&
      Date.now() - preview.at < PREVIEW_DEDUPE_MS &&
      (preview.wicketType === payload.wicketType || preview.variant === variant)
    ) {
      recentPreviewRef.current = null;
      return;
    }
    setCelebration(payload);
  }, []);

  const terminal =
    TERMINAL_STATUSES.has(detail?.status) || TERMINAL_STATUSES.has(mapLiveStatus(liveState?.status));
  const shouldConnect = Boolean(matchId && watchMatch && !terminal);

  useEffect(() => {
    if (!shouldConnect) return undefined;

    let ws;
    let reconnectTimer;
    let closed = false;

    function markWsMessage() {
      lastWsMessageAtRef.current = Date.now();
      setWsFresh(true);
    }

    function handleMessage(event) {
      try {
        const msg = JSON.parse(event.data);
        markWsMessage();
        if (msg.type === 'state.full' && msg.payload) {
          applyLiveState(msg.payload);
          syncDetailFromLiveState(msg.payload);
          refreshScorecard();
        }
        if (msg.type === 'event.feed.resync') {
          requestFeedResync();
        }
        if (msg.type === 'event.celebration' && msg.payload) {
          recentPreviewRef.current = {
            variant: resolveCelebrationVariant(msg.payload),
            wicketType: msg.payload.wicketType,
            at: Date.now(),
            previewId: msg.payload.previewId,
          };
          setCelebration({ ...msg.payload, preview: true });
        }
        if (msg.type === 'event.ball' && msg.payload) {
          const seq = msg.payload.sequenceNum || 0;
          if (seq > lastBallSeqRef.current) {
            if (lastBallSeqRef.current > 0 && seq > lastBallSeqRef.current + 1) {
              requestFeedResync();
              refreshLiveScore();
              refreshScorecard();
            }
            lastBallSeqRef.current = seq;
            setBallEvent({ ...msg.payload, receivedAt: Date.now() });
            maybeCelebrateBall(msg.payload);
            refreshLiveScore();
            refreshScorecard();
          }
        }
      } catch {
        /* ignore malformed */
      }
    }

    function connect() {
      ws = new WebSocket(wsUrl(matchId));
      ws.onopen = () => {
        setWsConnected(true);
        requestFeedResync();
        refreshLiveScore();
        refreshScorecard();
      };
      ws.onmessage = handleMessage;
      ws.onerror = () => {
        setWsConnected(false);
        setWsFresh(false);
      };
      ws.onclose = () => {
        setWsConnected(false);
        setWsFresh(false);
        if (!closed) {
          reconnectTimer = setTimeout(connect, WS_RECONNECT_MS);
        }
      };
    }

    connect();

    return () => {
      closed = true;
      clearTimeout(reconnectTimer);
      setWsConnected(false);
      setWsFresh(false);
      if (ws) {
        ws.onclose = null;
        ws.close();
      }
    };
  }, [
    matchId,
    shouldConnect,
    maybeCelebrateBall,
    requestFeedResync,
    syncDetailFromLiveState,
    applyLiveState,
    refreshLiveScore,
    refreshScorecard,
  ]);

  /** Detect silent WebSocket (open but no messages) — common on LAN / proxy setups. */
  useEffect(() => {
    if (!shouldConnect) {
      setWsFresh(false);
      return undefined;
    }
    const tick = setInterval(() => {
      const fresh =
        wsConnected && Date.now() - lastWsMessageAtRef.current < WS_STALE_MS;
      setWsFresh(fresh);
    }, 1000);
    return () => clearInterval(tick);
  }, [shouldConnect, wsConnected]);

  /** Always poll during live play — WebSocket gives instant updates when it works. */
  useEffect(() => {
    if (!shouldConnect || !matchId) return undefined;
    refreshLiveScore();
    refreshScorecard();
    const scoreTimer = setInterval(refreshLiveScore, LIVE_SCORE_POLL_MS);
    const cardTimer = refreshScorecardEnabled
      ? setInterval(refreshScorecard, SCORECARD_POLL_MS)
      : null;
    return () => {
      clearInterval(scoreTimer);
      if (cardTimer) clearInterval(cardTimer);
    };
  }, [shouldConnect, matchId, refreshLiveScore, refreshScorecard, refreshScorecardEnabled]);

  const clearCelebration = useCallback(() => setCelebration(null), []);

  return {
    liveState,
    wsConnected,
    wsFresh,
    ballEvent,
    celebration,
    clearCelebration,
    setCelebration,
    feedResyncToken,
  };
}
