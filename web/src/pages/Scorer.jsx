import { useEffect, useMemo, useState, useCallback, useRef } from 'react';
import { Link, Navigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useApiToast } from '../hooks/useApiToast';
import { useConfirmDialog } from '../components/ConfirmDialog';
import Modal from '../components/Modal';
import PlayerPickModal from '../components/PlayerPickModal';
import { isOverCompleted, needsNextBowlerSelection, lastOverBowlerId, availableReplacementBatsmen, filterPlayingXiSquad, nextOverBowlerExcludeIds, inningsBattingTeamId, resolveInningsTeamIds } from '../util/scoring';
import PageLoader from '../components/PageLoader';
import ScorerAssignModal from '../components/ScorerAssignModal';
import ScorerLivePanel from '../components/scorer/ScorerLivePanel';
import MatchPreMatchWizard from '../components/scorer/MatchPreMatchWizard';
import { buildCelebrationPayload } from '../util/celebrations';
import { resolveSquadPlayer, validateInningsOpeners } from '../util/inningsStart';
import { isScorerAccessDenied } from '../util/scorerAccess';
import { BALL_TYPES, ballTypeLabel } from '../utils/ballType';
import { isMatchScoreLocked, viewScorePath } from '../util/matchLinks';

const WICKET_TYPES = [
  { value: 'CAUGHT', label: 'Caught' },
  { value: 'CAUGHT_BOWLED', label: 'Caught & bowled' },
  { value: 'BOWLED', label: 'Bowled' },
  { value: 'LBW', label: 'LBW' },
  { value: 'RUN_OUT', label: 'Run out' },
  { value: 'STUMPED', label: 'Stumped' },
  { value: 'HIT_WICKET', label: 'Hit wicket' },
  { value: 'OBSTRUCTING_THE_FIELD', label: 'Obstructing field' },
  { value: 'TIMED_OUT', label: 'Timed out' },
];

const FREE_HIT_WICKET_TYPES = new Set(['RUN_OUT', 'OBSTRUCTING_THE_FIELD', 'HIT_WICKET', 'TIMED_OUT']);

const PAUSE_REASONS = [
  'Rain shower',
  'Dust storm',
  'Bad daylight / light failure',
  'Ground conditions',
  'Other interruption',
];

const RETIRE_TYPES = [
  { value: 'RETIRED_HURT', label: 'Retired hurt (may return later)' },
  { value: 'RETIRED_OUT', label: 'Retired out (cannot return)' },
];

function wicketNeedsFielder(type) {
  return ['CAUGHT', 'STUMPED', 'RUN_OUT'].includes(type);
}

function wicketNeedsNewBatsman(type) {
  return true;
}

export default function Scorer() {
  const { matchId } = useParams();
  const { user } = useAuth();
  const { success, error: toastError } = useApiToast();
  const { confirm, ConfirmDialogPortal } = useConfirmDialog();
  const [match, setMatch] = useState(null);
  const [state, setState] = useState(null);
  const [squad, setSquad] = useState([]);
  const [bowlingSquad, setBowlingSquad] = useState([]);
  const [homeSquad, setHomeSquad] = useState([]);
  const [awaySquad, setAwaySquad] = useState([]);
  const [playingXi, setPlayingXi] = useState(null);
  const [matchPlayers, setMatchPlayers] = useState([]);
  const [phase, setPhase] = useState('setup');
  const [loading, setLoading] = useState(false);
  const [scorerModalOpen, setScorerModalOpen] = useState(false);
  const [assigningScorer, setAssigningScorer] = useState(false);
  const wasAssignedScorerRef = useRef(false);
  const [wicketType, setWicketType] = useState('CAUGHT');
  const [rainOpen, setRainOpen] = useState(false);
  const [rainForm, setRainForm] = useState({ reducedOvers: 10, note: '' });
  const [pauseOpen, setPauseOpen] = useState(false);
  const [pauseReason, setPauseReason] = useState(PAUSE_REASONS[0]);
  const [pauseNote, setPauseNote] = useState('');
  const [scoreEditOpen, setScoreEditOpen] = useState(false);
  const [scoreEdit, setScoreEdit] = useState({
    innings1Runs: 0,
    innings1Wickets: 0,
    innings1Overs: 0,
    innings1Balls: 0,
    innings2Runs: 0,
    innings2Wickets: 0,
    innings2Overs: 0,
    innings2Balls: 0,
  });
  const [wicketFlow, setWicketFlow] = useState(null);
  const [nextBowlerOpen, setNextBowlerOpen] = useState(false);
  const [mustSelectNextBowler, setMustSelectNextBowler] = useState(false);
  const [bowlerPickMode, setBowlerPickMode] = useState('over');
  const [ballFeedSync, setBallFeedSync] = useState(0);
  const refreshBallFeed = useCallback(() => setBallFeedSync((token) => token + 1), []);

  const [tossWinner, setTossWinner] = useState('');
  const [tossElected, setTossElected] = useState('BAT');
  const [strikerId, setStrikerId] = useState('');
  const [nonStrikerId, setNonStrikerId] = useState('');
  const [bowlerId, setBowlerId] = useState('');
  const [newBatsmanId, setNewBatsmanId] = useState('');
  const [outPlayerId, setOutPlayerId] = useState('');
  const [fielderId, setFielderId] = useState('');
  const [nominatedIds, setNominatedIds] = useState(['', '', '']);
  const [rescheduleOpen, setRescheduleOpen] = useState(false);
  const [scheduleForm, setScheduleForm] = useState({ scheduledAt: '', venue: '' });
  const [scorerAccessBlocked, setScorerAccessBlocked] = useState(false);
  // null | 'BYE' | 'LEG_BYE' — when set, show inline run-count input for bye/leg-bye
  const [extraMode, setExtraMode] = useState(null);
  const [byeRunsInput, setByeRunsInput] = useState('');
  // null | 'BYE' | 'LEG_BYE' — bye runs on top of a no-ball (NB+bye combo)
  const [nbByeType, setNbByeType] = useState(null);

  function superOverBattingTeamId(liveState) {
    if (!liveState || !match) return null;
    if (liveState.superOverHalf === 0) {
      return liveState.mainInnings2BattingTeamId;
    }
    if (liveState.superOverFirstBattingTeamId === match.homeTeamId) {
      return match.awayTeamId;
    }
    return match.homeTeamId;
  }

  function superOverBowlingTeamId(liveState) {
    const bat = superOverBattingTeamId(liveState);
    if (!bat || !match) return null;
    return bat === match.homeTeamId ? match.awayTeamId : match.homeTeamId;
  }

  useEffect(() => {
    if (phase === 'innings1' || phase === 'innings2') return;
    if (phase === 'superover1' || phase === 'superover2') return;
    if (!state?.strikerId) return;
    setStrikerId(String(state.strikerId));
    setNonStrikerId(String(state.nonStrikerId));
    if (state.bowlerId) setBowlerId(String(state.bowlerId));
    setOutPlayerId((prev) => {
      if (wicketType === 'RUN_OUT') return prev || String(state.strikerId);
      return String(state.strikerId);
    });
  }, [state?.strikerId, state?.nonStrikerId, state?.bowlerId, wicketType, phase]);

  useEffect(() => {
    if (phase !== 'innings1' && phase !== 'innings2') return;
    setStrikerId('');
    setNonStrikerId('');
    setBowlerId('');
  }, [phase, matchId]);

  useEffect(() => {
    if (phase !== 'superover1' && phase !== 'superover2') return;
    setNominatedIds(['', '', '']);
    setStrikerId('');
    setNonStrikerId('');
    setBowlerId('');
  }, [phase, matchId]);

  const scorecardLocked = isMatchScoreLocked(match?.status);
  const matchStopped = state?.status === 'STOPPED' || state?.paused;
  const canReschedule =
    match?.status === 'SCHEDULED'
    && !state?.matchStarted
    && !state?.inningsStarted
    && ['setup', 'playingXiHome', 'playingXiAway', 'toss'].includes(phase);
  const scoringBlocked = matchStopped || mustSelectNextBowler || wicketFlow != null;

  const isAssignedScorer = useMemo(
    () => match?.scorers?.some((s) => Number(s.userId) === Number(user?.id)) ?? false,
    [match?.scorers, user?.id],
  );

  useEffect(() => {
    if (isAssignedScorer) wasAssignedScorerRef.current = true;
  }, [isAssignedScorer]);

  useEffect(() => {
    if (!match || !user?.id) return;
    if (match.canScore === false) {
      setScorerAccessBlocked(true);
    }
  }, [match?.canScore, match?.id, user?.id]);

  function reportActionError(err) {
    if (isScorerAccessDenied(err)) {
      setScorerAccessBlocked(true);
      wasAssignedScorerRef.current = true;
      api.match(matchId).then(setMatch).catch(() => {});
      return true;
    }
    toastError(err);
    return false;
  }

  const padLocked = scoringBlocked || scorerAccessBlocked;
  const assignedScorerLabel = match?.scorers?.[0]
    ? match.scorers[0].displayName || match.scorers[0].email
    : null;
  const revokedScorerMessage = wasAssignedScorerRef.current
    ? assignedScorerLabel
      ? `You're no longer the assigned scorer. ${assignedScorerLabel} is assigned now.`
      : "You're no longer the assigned scorer."
    : 'You do not have scorer access for this match.';
  const nextBowlerModalOpen = mustSelectNextBowler || nextBowlerOpen;

  function closeBowlerModal() {
    if (mustSelectNextBowler) return;
    setNextBowlerOpen(false);
  }

  function syncNextBowlerGate(liveState, selectedBowlerId = bowlerId, livePhase = phase) {
    const required =
      liveState &&
      livePhase === 'score' &&
      !liveState.superOverActive &&
      needsNextBowlerSelection(liveState, selectedBowlerId);
    setMustSelectNextBowler(required);
    if (required) {
      setBowlerPickMode('over');
      setNextBowlerOpen(true);
    }
    return required;
  }

  useEffect(() => {
    if (phase !== 'score' || state?.superOverActive) {
      setMustSelectNextBowler(false);
      return;
    }
    syncNextBowlerGate(state, bowlerId);
  }, [
    state?.lastCompletedOverBowlerId,
    state?.balls,
    state?.bowlerId,
    state?.superOverActive,
    bowlerId,
    phase,
  ]);

  useEffect(() => {
    api
      .match(matchId)
      .then(async (m) => {
        setMatch(m);
        const sb = await api.scoreboard(matchId);
        setState(sb.state);
        if (sb.state?.tossWinnerTeamId) {
          setTossWinner(String(sb.state.tossWinnerTeamId));
        }
        if (sb.state?.tossChoice) {
          setTossElected(sb.state.tossChoice);
        }
        if (sb.state?.status === 'LIVE') setPhase('score');
        else if (sb.state?.status === 'STOPPED') {
          const before = sb.state.statusBeforePause;
          if (before === 'INNINGS_BREAK') setPhase('innings2');
          else if (before === 'SUPER_OVER_BREAK') {
            setPhase(sb.state.superOverHalf === 0 ? 'superover1' : 'superover2');
          } else if (before === 'RESULT_PENDING') setPhase('confirm');
          else setPhase('score');
        } else if (sb.state?.status === 'INNINGS_BREAK') setPhase('innings2');
        else if (sb.state?.status === 'SUPER_OVER_BREAK') {
          setPhase(sb.state.superOverHalf === 0 ? 'superover1' : 'superover2');
        } else if (sb.state?.status === 'RESULT_PENDING') {
          setPhase('confirm');
        } else if (sb.state?.status === 'COMPLETED') setPhase('done');
        else if (sb.state?.tossWinnerTeamId) setPhase('innings1');
        else if (m.playingXi && !m.playingXi.homeConfirmed) setPhase('playingXiHome');
        else if (m.playingXi && !m.playingXi.awayConfirmed) setPhase('playingXiAway');
        else if (m.playingXi?.readyForToss) setPhase('toss');
        else setPhase('playingXiHome');
        setPlayingXi(m.playingXi || null);
        const [homeSq, awaySq] = await Promise.all([
          m.homeTeamId
            ? api.squad(m.tournamentId, m.homeTeamId)
            : Promise.resolve([]),
          m.awayTeamId
            ? api.squad(m.tournamentId, m.awayTeamId)
            : Promise.resolve([]),
        ]);
        setHomeSquad(homeSq);
        setAwaySquad(awaySq);
        const all = [...homeSq, ...awaySq];
        if (sb.state?.battingTeamId) {
          setSquad(sb.state.battingTeamId === m.homeTeamId ? homeSq : awaySq);
        }
        if (sb.state?.bowlingTeamId) {
          setBowlingSquad(sb.state.bowlingTeamId === m.homeTeamId ? homeSq : awaySq);
        }
        const stats = sb.state?.playerStats || {};
        const played = all.filter((p) => stats[p.id] != null || stats[String(p.id)] != null);
        setMatchPlayers(played.length ? played : all);
      })
      .catch((e) => toastError(e));
  }, [matchId]);

  useEffect(() => {
    if (!match || (phase !== 'innings1' && phase !== 'innings2')) return;
    const { battingTeamId, bowlingTeamId } = resolveInningsTeamIds(match, {
      phase,
      tossWinner,
      tossElected,
      state,
    });
    if (!battingTeamId) return;

    const batFromCache =
      Number(battingTeamId) === Number(match.homeTeamId) ? homeSquad : awaySquad;
    const bowlFromCache =
      Number(bowlingTeamId) === Number(match.homeTeamId) ? homeSquad : awaySquad;

    if (batFromCache?.length) setSquad(batFromCache);
    else api.squad(match.tournamentId, battingTeamId).then(setSquad).catch(() => {});

    if (bowlingTeamId) {
      if (bowlFromCache?.length) setBowlingSquad(bowlFromCache);
      else api.squad(match.tournamentId, bowlingTeamId).then(setBowlingSquad).catch(() => {});
    }
  }, [match, phase, tossWinner, tossElected, state?.status, state?.innings1BattingTeamId, homeSquad, awaySquad]);

  useEffect(() => {
    if (!match || !state?.battingTeamId || phase !== 'score') return;
    api.squad(match.tournamentId, state.battingTeamId).then(setSquad).catch(() => {});
  }, [match, state?.battingTeamId, phase]);

  useEffect(() => {
    if (!match || !state?.bowlingTeamId || phase !== 'score') return;
    const bowlTeamId = state.bowlingTeamId;
    api.squad(match.tournamentId, bowlTeamId).then(setBowlingSquad).catch(() => {});
  }, [match, state?.bowlingTeamId, phase]);

  useEffect(() => {
    if (!match || (phase !== 'superover1' && phase !== 'superover2')) return;
    let batId = state?.mainInnings2BattingTeamId;
    if (phase === 'superover2' && state?.superOverFirstBattingTeamId) {
      batId =
        state.superOverFirstBattingTeamId === match.homeTeamId
          ? match.awayTeamId
          : match.homeTeamId;
    }
    if (!batId) return;
    api
      .squad(match.tournamentId, batId)
      .then((players) => {
        setSquad(players);
        if (!strikerId && players[0]) setStrikerId(String(players[0].id));
        if (!nonStrikerId && players[1]) setNonStrikerId(String(players[1].id));
      })
      .catch(() => {});
    const bowlId = batId === match.homeTeamId ? match.awayTeamId : match.homeTeamId;
    api.squad(match.tournamentId, bowlId).then(setBowlingSquad).catch(() => {});
  }, [match, phase, state?.superOverHalf, state?.mainInnings2BattingTeamId]);

  async function saveReschedule() {
    setLoading(true);
    try {
      const body = {};
      if (scheduleForm.scheduledAt) {
        body.scheduledAt = new Date(scheduleForm.scheduledAt).toISOString();
      }
      if (scheduleForm.venue) body.venue = scheduleForm.venue;
      const updated = await api.rescheduleMatch(matchId, body);
      setMatch(updated);
      setRescheduleOpen(false);
      success('Match schedule updated.');
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function assignScorerByEmail(email) {
    const trimmed = email.trim();
    if (!trimmed) return;
    setAssigningScorer(true);
    try {
      await api.assignScorerByEmail(matchId, trimmed);
      const updated = await api.match(matchId);
      setMatch(updated);
      setScorerModalOpen(false);
      success(
        updated.scorers?.length
          ? `Scorer updated (${trimmed}).`
          : `Scorer assigned (${trimmed}).`,
      );
    } catch (e) {
      reportActionError(e);
    } finally {
      setAssigningScorer(false);
    }
  }

  async function saveHomeXi(playerIds) {
    setLoading(true);
    try {
      const xi = await api.savePlayingXi(matchId, { teamId: match.homeTeamId, playerIds });
      setPlayingXi(xi);
      setMatch((prev) => (prev ? { ...prev, playingXi: xi } : prev));
      setPhase('playingXiAway');
      success(`${match.homeTeamName} playing XI confirmed.`);
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function saveAwayXi(playerIds) {
    setLoading(true);
    try {
      const xi = await api.savePlayingXi(matchId, { teamId: match.awayTeamId, playerIds });
      setPlayingXi(xi);
      setMatch((prev) => (prev ? { ...prev, playingXi: xi } : prev));
      setPhase('toss');
      success(`${match.awayTeamName} playing XI confirmed.`);
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function recordToss() {
    if (!tossWinner) {
      toastError('Select the toss winner before recording.');
      return;
    }
    setLoading(true);
    try {
      const s = await api.toss(matchId, {
        winnerTeamId: Number(tossWinner),
        elected: tossElected,
      });
      setState(s);
      setPhase('innings1');
      success('Toss recorded.');
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function startInnings(inningsPhase) {
    const openerError = validateInningsOpeners(strikerId, nonStrikerId, bowlerId);
    if (openerError) {
      toastError(openerError);
      return;
    }

    setLoading(true);
    try {
      const battingTeamId = inningsBattingTeamId(match, tossWinner, tossElected, inningsPhase);
      const bowlingTeamId = battingTeamId === match.homeTeamId ? match.awayTeamId : match.homeTeamId;
      const battingSquad =
        battingTeamId === match.homeTeamId
          ? await api.squad(match.tournamentId, match.homeTeamId)
          : await api.squad(match.tournamentId, match.awayTeamId);

      const strikerPick = resolveSquadPlayer(battingSquad, strikerId, 'striker');
      if (strikerPick.error) {
        toastError(strikerPick.error);
        return;
      }
      const nonStrikerPick = resolveSquadPlayer(battingSquad, nonStrikerId, 'non-striker');
      if (nonStrikerPick.error) {
        toastError(nonStrikerPick.error);
        return;
      }
      const bowlingSquad =
        bowlingTeamId === match.homeTeamId
          ? await api.squad(match.tournamentId, match.homeTeamId)
          : await api.squad(match.tournamentId, match.awayTeamId);
      const bowlerPick = resolveSquadPlayer(bowlingSquad, bowlerId, 'bowler');
      if (bowlerPick.error) {
        toastError(bowlerPick.error);
        return;
      }

      const striker = strikerPick.player;
      const nonStriker = nonStrikerPick.player;
      const bowler = bowlerPick.player;

      const s = await api.startInnings(matchId, {
        battingTeamId,
        bowlingTeamId,
        strikerId: striker.id,
        strikerName: striker.name,
        nonStrikerId: nonStriker.id,
        nonStrikerName: nonStriker.name,
        bowlerId: bowler.id,
        bowlerName: bowler.name,
      });
      setState(s);
      setSquad(battingSquad);
      const bowlSq =
        bowlingTeamId === match.homeTeamId
          ? await api.squad(match.tournamentId, match.homeTeamId)
          : await api.squad(match.tournamentId, match.awayTeamId);
      setBowlingSquad(bowlSq);
      setPhase('score');
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function startSuperOverInnings() {
    const openerError = validateInningsOpeners(strikerId, nonStrikerId, bowlerId);
    if (openerError) {
      toastError(openerError);
      return;
    }

    setLoading(true);
    try {
      const battingTeamId = superOverBattingTeamId(state);
      const bowlingTeamId = superOverBowlingTeamId(state);
      const nominated = nominatedIds.map(Number).filter(Boolean);
      if (nominated.length !== 3) {
        toastError('Nominate exactly three batters for the super over (ICC rule).');
        setLoading(false);
        return;
      }
      if (!nominated.includes(Number(strikerId)) || !nominated.includes(Number(nonStrikerId))) {
        toastError('Striker and non-striker must be among the three nominated batters.');
        setLoading(false);
        return;
      }
      const battingSquad =
        battingTeamId === match.homeTeamId
          ? await api.squad(match.tournamentId, match.homeTeamId)
          : await api.squad(match.tournamentId, match.awayTeamId);
      const strikerPick = resolveSquadPlayer(battingSquad, strikerId, 'striker');
      if (strikerPick.error) {
        toastError(strikerPick.error);
        return;
      }
      const nonStrikerPick = resolveSquadPlayer(battingSquad, nonStrikerId, 'non-striker');
      if (nonStrikerPick.error) {
        toastError(nonStrikerPick.error);
        return;
      }
      const bowlingSquad =
        bowlingTeamId === match.homeTeamId
          ? await api.squad(match.tournamentId, match.homeTeamId)
          : await api.squad(match.tournamentId, match.awayTeamId);
      const bowlerPick = resolveSquadPlayer(bowlingSquad, bowlerId, 'bowler');
      if (bowlerPick.error) {
        toastError(bowlerPick.error);
        return;
      }

      const striker = strikerPick.player;
      const nonStriker = nonStrikerPick.player;
      const bowler = bowlerPick.player;

      const s = await api.startSuperOver(matchId, {
        battingTeamId,
        bowlingTeamId,
        strikerId: striker.id,
        strikerName: striker.name,
        nonStrikerId: nonStriker.id,
        nonStrikerName: nonStriker.name,
        bowlerId: bowler.id,
        bowlerName: bowler.name,
        nominatedBatsmanIds: nominated,
      });
      setState(s);
      setSquad(battingSquad.filter((p) => nominated.includes(p.id)));
      setBowlingSquad(bowlingSquad);
      setPhase('score');
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function scoreBall(
    runsOffBat,
    extras = { type: 'NONE', runs: 0 },
    isLegal = true,
    wicket = null,
    overrides = {}
  ) {
    if (mustSelectNextBowler || needsNextBowlerSelection(state, bowlerId)) {
      toastError('Select the bowler for the new over first — a bowler cannot bowl consecutive overs.');
      setBowlerPickMode('over');
      setMustSelectNextBowler(true);
      setNextBowlerOpen(true);
      return;
    }
    setExtraMode(null);
    setByeRunsInput('');
    setNbByeType(null);
    setLoading(true);
    const prevSnapshot =
      state && isLegal ? { overs: state.overs, balls: state.balls } : null;
    try {
      const effectiveType = overrides.wicketType ?? wicket?.type ?? wicketType;
      const effectiveFielderId = overrides.fielderId ?? fielderId;
      const effectiveOutPlayerId = overrides.outPlayerId ?? outPlayerId ?? state?.strikerId;
      const effectiveNewBatsmanId = overrides.newBatsmanId ?? newBatsmanId;
      const needsFielder = wicketNeedsFielder(effectiveType);

      const body = {
        runsOffBat,
        extras,
        isLegalDelivery: isLegal,
        clientEventId: crypto.randomUUID(),
      };
      const activeBowlerId = Number(bowlerId || state?.bowlerId);
      if (activeBowlerId) {
        body.bowlerId = activeBowlerId;
        const bp = bowlingSquad.find((p) => p.id === activeBowlerId);
        if (bp?.name) body.bowlerName = bp.name;
      }
      if (wicket || overrides.wicketType) {
        const wicketPayload = { type: effectiveType };
        if (needsFielder && effectiveFielderId) {
          const fp = fieldingOptions.find((p) => String(p.id) === String(effectiveFielderId));
          wicketPayload.fielderId = Number(effectiveFielderId);
          if (fp?.name) wicketPayload.fielderName = fp.name;
        }
        body.wicket = wicketPayload;
        body.wicketPlayerOutId = Number(effectiveOutPlayerId);
        if (effectiveNewBatsmanId) {
          body.newBatsmanId = Number(effectiveNewBatsmanId);
          const p = battingSquadOptions.find((x) => String(x.id) === String(effectiveNewBatsmanId));
          body.newBatsmanName = p?.name || 'New batsman';
        }
      }
      const s = await api.ball(matchId, body);
      setState(s);
      refreshBallFeed();
      if (
        isLegal &&
        !s.superOverActive &&
        phase === 'score' &&
        s.status === 'LIVE' &&
        prevSnapshot &&
        isOverCompleted(prevSnapshot, s)
      ) {
        setMustSelectNextBowler(true);
        setBowlerPickMode('over');
        setNextBowlerOpen(true);
      } else {
        syncNextBowlerGate(s, bowlerId, phase);
      }
      if (s.status === 'INNINGS_BREAK') {
        setMustSelectNextBowler(false);
        setNextBowlerOpen(false);
        setPhase('innings2');
      }
      if (s.status === 'SUPER_OVER_BREAK') {
        setMustSelectNextBowler(false);
        setNextBowlerOpen(false);
        setPhase(s.superOverHalf === 0 ? 'superover1' : 'superover2');
      }
      if (s.status === 'RESULT_PENDING') {
        setMustSelectNextBowler(false);
        setNextBowlerOpen(false);
        setPhase('confirm');
      }
      if (s.status === 'COMPLETED') {
        setPhase('done');
        const refreshed = await api.match(matchId);
        setMatch(refreshed);
      }
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  function openWicketFlow() {
    const isWideMode = extraMode === 'WIDE';
    const wideRuns = isWideMode ? Math.max(1, parseInt(byeRunsInput, 10) || 1) : 0;
    if (isWideMode) {
      setExtraMode(null);
      setByeRunsInput('');
    }
    setWicketFlow({
      mode: 'wicket',
      step: 'type',
      type: isWideMode ? 'STUMPED' : state?.freeHitActive ? 'RUN_OUT' : 'CAUGHT',
      fielderId: '',
      outPlayerId: String(state?.strikerId || ''),
      newBatsmanId: '',
      wideWicket: isWideMode,
      wideRuns,
    });
  }

  function openRetireFlow() {
    setWicketFlow({
      mode: 'retire',
      step: 'type',
      type: 'RETIRED_HURT',
      fielderId: '',
      outPlayerId: String(state?.strikerId || ''),
      newBatsmanId: '',
    });
  }

  function broadcastWicketCelebrationToViewers(wicketType) {
    const payload = buildCelebrationPayload(wicketType);
    api
      .celebrationPreview(matchId, {
        variant: payload.variant,
        wicketType: payload.wicketType,
        label: payload.label,
        previewId: payload.previewId,
      })
      .catch(() => {});
  }

  function goToBatsmanStep(flow) {
    setWicketFlow({ ...flow, step: 'batsman' });
  }

  function closeWicketFlow(cancelled = false) {
    setWicketFlow(null);
    if (cancelled) {
      success('Wicket cancelled — no delivery recorded.');
    }
  }

  function advanceWicketFlow() {
    if (!wicketFlow) return;
    const { step, type, fielderId: fId, outPlayerId: outId } = wicketFlow;
    if (step === 'type') {
      broadcastWicketCelebrationToViewers(type);
      if (wicketFlow.mode === 'retire') {
        setWicketFlow({ ...wicketFlow, step: 'out' });
        return;
      }
      if (wicketNeedsFielder(type)) {
        setWicketFlow({ ...wicketFlow, step: 'fielder' });
      } else if (wicketNeedsNewBatsman(type)) {
        goToBatsmanStep(wicketFlow);
      } else {
        submitWicketFromFlow();
      }
      return;
    }
    if (step === 'out') {
      if (!outId) {
        toastError('Select which batter is retiring.');
        return;
      }
      if (wicketNeedsNewBatsman(type)) {
        goToBatsmanStep(wicketFlow);
      } else {
        submitWicketFromFlow();
      }
      return;
    }
    if (step === 'fielder') {
      if (!fId) {
        toastError('Select the fielder.');
        return;
      }
      if (type === 'RUN_OUT' && !outId) {
        toastError('Select which batter was run out.');
        return;
      }
      if (wicketNeedsNewBatsman(type)) {
        goToBatsmanStep({ ...wicketFlow, fielderId: fId, outPlayerId: outId });
      } else {
        submitWicketFromFlow({ fielderId: fId, outPlayerId: outId });
      }
      return;
    }
    if (step === 'batsman') {
      if (!wicketFlow.newBatsmanId) {
        toastError('Select the new batsman.');
        return;
      }
      submitWicketFromFlow();
    }
  }

  async function submitRetireFromFlow(extra = {}) {
    if (!wicketFlow) return;
    const type = extra.type ?? wicketFlow.type;
    const outId = extra.outPlayerId ?? wicketFlow.outPlayerId;
    const nbId = extra.newBatsmanId ?? wicketFlow.newBatsmanId;
    closeWicketFlow();
    setLoading(true);
    try {
      const p = battingSquadOptions.find((x) => String(x.id) === String(nbId));
      const s = await api.retireBatsman(matchId, {
        type,
        wicketPlayerOutId: Number(outId),
        newBatsmanId: Number(nbId),
        newBatsmanName: p?.name || 'New batsman',
        clientEventId: crypto.randomUUID(),
      });
      setState(s);
      refreshBallFeed();
      syncNextBowlerGate(s, bowlerId, phase);
      if (s.status === 'INNINGS_BREAK') setPhase('innings2');
      if (s.status === 'RESULT_PENDING') setPhase('confirm');
      if (s.status === 'COMPLETED') {
        setPhase('done');
        const refreshed = await api.match(matchId);
        setMatch(refreshed);
      }
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function submitWicketFromFlow(extra = {}) {
    if (!wicketFlow) return;
    if (wicketFlow.mode === 'retire') {
      return submitRetireFromFlow(extra);
    }
    const type = extra.type ?? wicketFlow.type;
    const fId = extra.fielderId ?? wicketFlow.fielderId;
    const outId = extra.outPlayerId ?? wicketFlow.outPlayerId;
    const nbId = extra.newBatsmanId ?? wicketFlow.newBatsmanId;
    const isWideWicket = !!wicketFlow.wideWicket;
    const wideRuns = isWideWicket ? (wicketFlow.wideRuns || 1) : 0;
    closeWicketFlow();
    setWicketType(type);
    setFielderId(fId);
    setOutPlayerId(outId);
    setNewBatsmanId(nbId);
    if (isWideWicket) {
      await scoreBall(
        0,
        { type: 'WIDE', runs: wideRuns },
        false,
        { type },
        { wicketType: type, fielderId: fId, outPlayerId: outId, newBatsmanId: nbId }
      );
    } else {
      await scoreBall(
        0,
        { type: 'NONE', runs: 0 },
        true,
        { type },
        { wicketType: type, fielderId: fId, outPlayerId: outId, newBatsmanId: nbId }
      );
    }
  }

  async function undoLastBall() {
    setLoading(true);
    try {
      const s = await api.undoBall(matchId);
      setState(s);
      refreshBallFeed();
      syncNextBowlerGate(s, bowlerId, s.status === 'LIVE' ? 'score' : phase);
      if (s.status === 'LIVE') setPhase('score');
      if (s.status === 'INNINGS_BREAK') setPhase('innings2');
      if (s.status === 'SUPER_OVER_BREAK') {
        setPhase(s.superOverHalf === 0 ? 'superover1' : 'superover2');
      }
      if (s.status === 'SCHEDULED') {
        if (s.tossWinnerTeamId) setPhase('innings1');
        else if (playingXi && !playingXi.homeConfirmed) setPhase('playingXiHome');
        else if (playingXi && !playingXi.awayConfirmed) setPhase('playingXiAway');
        else if (playingXi?.readyForToss) setPhase('toss');
        else setPhase('playingXiHome');
      }
      if (s.status === 'RESULT_PENDING') setPhase('confirm');
      if (s.status !== 'COMPLETED' && s.status !== 'RESULT_PENDING') {
        setMatch((m) => (m ? { ...m, motmPlayerId: null, status: s.status } : m));
      }
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function applyRain(e) {
    e.preventDefault();
    setLoading(true);
    try {
      const s = await api.rain(matchId, {
        reducedOvers: Number(rainForm.reducedOvers),
        note: rainForm.note,
      });
      setState(s);
      setRainOpen(false);
      success('Rain interruption applied.');
    } catch (err) {
      reportActionError(err);
    } finally {
      setLoading(false);
    }
  }

  async function stopPlay(e) {
    e.preventDefault();
    const reason = pauseNote.trim()
      ? `${pauseReason} — ${pauseNote.trim()}`
      : pauseReason;
    setLoading(true);
    try {
      const s = await api.pauseMatch(matchId, { reason });
      setState(s);
      setPauseOpen(false);
      setPauseNote('');
      success('Match stopped. Resume play or end the match when ready.');
    } catch (err) {
      try {
        const sb = await api.scoreboard(matchId);
        if (sb.state?.status === 'STOPPED' || sb.state?.paused) {
          setState(sb.state);
          setPauseOpen(false);
          setPauseNote('');
          success('Match is stopped.');
          return;
        }
      } catch {
        /* fall through */
      }
      reportActionError(err);
    } finally {
      setLoading(false);
    }
  }

  async function endMatchNoResult() {
    await confirm(
      {
        title: 'End match with no result?',
        message:
          'Both teams will receive 1 point each (shared). You can review and edit the scorecard before confirming the result.',
        confirmLabel: 'End match',
        danger: false,
      },
      async () => {
        setLoading(true);
        try {
          const s = await api.abandonMatch(matchId, {
            reason: state?.pauseReason || 'Match abandoned — no result',
          });
          setState(s);
          setPhase('confirm');
          setScoreEdit({
            innings1Runs: s.innings1Runs ?? 0,
            innings1Wickets: s.innings1Wickets ?? 0,
            innings1Overs: s.innings1Overs ?? 0,
            innings1Balls: s.innings1Balls ?? 0,
            innings2Runs: s.mainInnings2Runs ?? s.runs ?? 0,
            innings2Wickets: s.mainInnings2Wickets ?? s.wickets ?? 0,
            innings2Overs: s.mainInnings2Overs ?? s.overs ?? 0,
            innings2Balls: s.mainInnings2Balls ?? s.balls ?? 0,
          });
          success('Match ended — 1 point each when you confirm.');
        } catch (err) {
          reportActionError(err);
          throw err;
        } finally {
          setLoading(false);
        }
      }
    );
  }

  async function saveScoreEdit(e) {
    e.preventDefault();
    setLoading(true);
    try {
      const s = await api.editScorecard(matchId, scoreEdit);
      setState(s);
      setScoreEditOpen(false);
      success('Scorecard updated.');
    } catch (err) {
      reportActionError(err);
    } finally {
      setLoading(false);
    }
  }

  async function resumePlay() {
    setLoading(true);
    try {
      const s = await api.resumeMatch(matchId);
      setState(s);
      if (s.status === 'INNINGS_BREAK') setPhase('innings2');
      else if (s.status === 'SUPER_OVER_BREAK') {
        setPhase(s.superOverHalf === 0 ? 'superover1' : 'superover2');
      } else if (s.status === 'RESULT_PENDING') setPhase('confirm');
      else if (s.status === 'LIVE') setPhase('score');
      success('Play resumed.');
    } catch (err) {
      reportActionError(err);
    } finally {
      setLoading(false);
    }
  }

  async function confirmResult() {
    setLoading(true);
    try {
      const s = await api.finalizeMatch(matchId);
      setState(s);
      setPhase('done');
      const refreshed = await api.match(matchId);
      setMatch(refreshed);
      success('Result confirmed. Player of the match assigned automatically.');
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  async function voidResult(force = false) {
    await confirm(
      {
        title: force ? 'Force void result?' : 'Void confirmed result?',
        message: force
          ? 'The winner will be removed from the next knockout slot even if that match has started (admin only).'
          : 'Standings and stats will be recalculated. You can undo events or confirm again afterward.',
        confirmLabel: force ? 'Force void' : 'Void result',
      },
      async () => {
        setLoading(true);
        try {
          const s = await api.voidMatchResult(matchId, force);
          setState(s);
          setPhase('confirm');
          const refreshed = await api.match(matchId);
          setMatch(refreshed);
          success(
            force
              ? 'Result force-voided. Knockout slot cleared where allowed.'
              : 'Result voided. You can undo events or confirm again.'
          );
        } catch (e) {
          reportActionError(e);
        } finally {
          setLoading(false);
        }
      }
    );
  }

  const crr = useMemo(() => {
    if (!state) return null;
    const totalBalls = state.overs * 6 + state.balls;
    if (!totalBalls) return null;
    return (state.runs * 6) / totalBalls;
  }, [state]);

  const { battingTeamId: activeBattingTeamId, bowlingTeamId: activeBowlingTeamId } = useMemo(
    () =>
      resolveInningsTeamIds(match, {
        phase,
        tossWinner,
        tossElected,
        state,
      }),
    [match, phase, tossWinner, tossElected, state?.battingTeamId, state?.bowlingTeamId, state?.status, state?.innings, state?.innings1BattingTeamId, state?.mainInnings2BattingTeamId]
  );

  const battingXiIds = useMemo(() => {
    if (!match || !playingXi || !activeBattingTeamId) return [];
    return Number(activeBattingTeamId) === Number(match.homeTeamId)
      ? playingXi.homePlayerIds
      : playingXi.awayPlayerIds;
  }, [match, playingXi, activeBattingTeamId]);

  const bowlingXiIds = useMemo(() => {
    if (!match || !playingXi || !activeBowlingTeamId) return [];
    return Number(activeBowlingTeamId) === Number(match.homeTeamId)
      ? playingXi.homePlayerIds
      : playingXi.awayPlayerIds;
  }, [match, playingXi, activeBowlingTeamId]);

  const inningsBattingXi = useMemo(
    () => filterPlayingXiSquad(squad, battingXiIds),
    [squad, battingXiIds]
  );

  const inningsBowlingXi = useMemo(
    () => filterPlayingXiSquad(bowlingSquad, bowlingXiIds),
    [bowlingSquad, bowlingXiIds]
  );

  const scorePhaseBowlingXi = useMemo(
    () => filterPlayingXiSquad(bowlingSquad, bowlingXiIds),
    [bowlingSquad, bowlingXiIds]
  );

  const fieldingOptions = scorePhaseBowlingXi.length ? scorePhaseBowlingXi : bowlingSquad;

  // Full squad for catch/stumped/run-out fielder selection — includes substitute fielders.
  // Bowler selection uses fieldingOptions (XI-only) so subs can't bowl.
  const fielderPickOptions = useMemo(() => {
    if (!bowlingXiIds.length) return bowlingSquad;
    const xiIds = new Set(bowlingXiIds.map(Number));
    const xiPlayers = bowlingSquad.filter((p) => xiIds.has(Number(p.id)));
    const subPlayers = bowlingSquad
      .filter((p) => !xiIds.has(Number(p.id)))
      .map((p) => ({ ...p, isSubstitute: true }));
    return [...xiPlayers, ...subPlayers];
  }, [bowlingSquad, bowlingXiIds]);

  const superOverBattingXi = useMemo(() => {
    if (!match || !playingXi || !state) return [];
    const batId = (phase === 'superover1' || phase === 'superover2')
      ? superOverBattingTeamId(state)
      : null;
    if (!batId) return [];
    const xiIds = Number(batId) === Number(match.homeTeamId)
      ? playingXi.homePlayerIds
      : playingXi.awayPlayerIds;
    return filterPlayingXiSquad(squad, xiIds);
  }, [match, playingXi, state, phase, squad]);

  const superOverBowlingXi = useMemo(() => {
    if (!match || !playingXi || !state) return [];
    const bowlId = (phase === 'superover1' || phase === 'superover2')
      ? superOverBowlingTeamId(state)
      : null;
    if (!bowlId) return [];
    const xiIds = Number(bowlId) === Number(match.homeTeamId)
      ? playingXi.homePlayerIds
      : playingXi.awayPlayerIds;
    return filterPlayingXiSquad(bowlingSquad, xiIds);
  }, [match, playingXi, state, phase, bowlingSquad]);

  const nominatedSquad = useMemo(() => {
    if (!state?.superOverActive || !state?.superOverNominatedBatsmanIds?.length) {
      return squad;
    }
    const ids = new Set(state.superOverNominatedBatsmanIds.map(Number));
    return squad.filter((p) => ids.has(p.id));
  }, [state, squad]);

  const battingSquadOptions = useMemo(() => {
    const base = state?.superOverActive ? nominatedSquad : squad;
    return base;
  }, [state?.superOverActive, nominatedSquad, squad]);

  const replacementBatsmen = useMemo(
    () => availableReplacementBatsmen(state, battingSquadOptions, battingXiIds),
    [state, battingSquadOptions, battingXiIds]
  );

  const displayBowler = useMemo(() => {
    const id = Number(bowlerId || state?.bowlerId);
    if (!id) {
      return { id: null, name: '—', wickets: 0, runs: 0 };
    }
    const fromSquad = bowlingSquad.find((p) => Number(p.id) === id);
    const name = fromSquad?.name || state?.bowlerName || '—';
    const statsCurrent = Number(state?.bowlerId) === id;
    return {
      id,
      name,
      wickets: statsCurrent ? state?.bowlerWickets ?? 0 : 0,
      runs: statsCurrent ? state?.bowlerRuns ?? 0 : 0,
    };
  }, [bowlerId, state?.bowlerId, state?.bowlerName, state?.bowlerWickets, state?.bowlerRuns, bowlingSquad]);

  async function pickNextBowler(player) {
    const blocked = lastOverBowlerId(state);
    if (bowlerPickMode === 'over' && blocked != null && Number(player.id) === blocked) {
      toastError('This bowler cannot bowl consecutive overs — choose someone else.');
      return;
    }
    setLoading(true);
    try {
      const s = await api.selectBowler(matchId, { bowlerId: player.id, bowlerName: player.name });
      setState(s);
      setBowlerId(String(player.id));
      setMustSelectNextBowler(false);
      setNextBowlerOpen(false);
      if (bowlerPickMode === 'over') {
        success(`${player.name} will bowl the next over.`);
      } else {
        success(`${player.name} is now bowling.`);
      }
    } catch (e) {
      reportActionError(e);
    } finally {
      setLoading(false);
    }
  }

  function openChangeBowler() {
    setBowlerPickMode('change');
    setNextBowlerOpen(true);
  }

  const rrr = useMemo(() => {
    if (!state || !state.target) return null;
    const chasing =
      state.superOverActive ? state.superOverHalf === 2 : state.innings === 2;
    if (!chasing) return null;
    const maxOvers = state.maxOvers || 20;
    const ballsRemaining = maxOvers * 6 - (state.overs * 6 + state.balls);
    if (ballsRemaining <= 0) return null;
    const runsNeeded = state.target - state.runs;
    if (runsNeeded <= 0) return 0;
    return (runsNeeded * 6) / ballsRemaining;
  }, [state]);

  const scorerFeedInnings = useMemo(() => {
    if (!state) return null;
    const rows = [];
    if (state.innings1BattingTeamId != null || state.innings >= 2) {
      rows.push({
        inningsNumber: 1,
        inningsTitle: 'Innings 1',
        totalDisplay: `${state.innings1Runs}/${state.innings1Wickets}`,
      });
    }
    if (state.innings >= 2) {
      rows.push({
        inningsNumber: 2,
        inningsTitle: 'Innings 2',
        totalDisplay: `${state.runs}/${state.wickets}`,
      });
    }
    return rows.length ? rows : null;
  }, [state]);

  const inningsOpenersReady = useMemo(
    () => !validateInningsOpeners(strikerId, nonStrikerId, bowlerId),
    [strikerId, nonStrikerId, bowlerId]
  );

  if (!match) return <PageLoader message="Loading scorer" />;

  if (scorecardLocked) {
    return <Navigate to={viewScorePath(matchId)} replace />;
  }

  return (
    <>
      <div className="scorer-top">
        <div>
          <h1 style={{ marginBottom: 0 }}>Scorer</h1>
          <p style={{ color: 'var(--text-muted)' }}>
            {match.homeTeamName} vs {match.awayTeamName}
            {match.effectiveBallType ? (
              <span className="match-ball-type-badge"> · {ballTypeLabel(match.effectiveBallType)}</span>
            ) : null}
            {match.matchKind === 'FRIENDLY' ? ' · Friendly' : ''}
          </p>
          {match.matchKind === 'FRIENDLY' && match.status === 'SCHEDULED' && (
            <div className="scorer-ball-type-edit">
              <label htmlFor="scorer-ball-type">Ball type</label>
              <select
                id="scorer-ball-type"
                value={match.ballType || match.effectiveBallType || 'TENNIS'}
                onChange={async (e) => {
                  const next = e.target.value;
                  setLoading(true);
                  try {
                    const updated = await api.updateMatchBallType(matchId, next);
                    setMatch(updated);
                    success('Ball type updated.');
                  } catch (err) {
                    reportActionError(err);
                  } finally {
                    setLoading(false);
                  }
                }}
                disabled={loading || padLocked}
              >
                {BALL_TYPES.map((b) => (
                  <option key={b.value} value={b.value}>
                    {b.label}
                  </option>
                ))}
              </select>
            </div>
          )}
        </div>
        {canReschedule && (
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              setRescheduleOpen((v) => !v);
              setScheduleForm({
                scheduledAt: match.scheduledAt
                  ? new Date(match.scheduledAt).toISOString().slice(0, 16)
                  : '',
                venue: match.venue || '',
              });
            }}
          >
            Reschedule
          </button>
        )}
        <Link to={`/matches/${matchId}?view=centre`} className="btn btn-secondary btn-sm">
          Match centre
        </Link>
      </div>

      {scorerAccessBlocked && (
        <div className="card match-scorer-revoked-banner">
          <strong>Scorer access removed</strong>
          <p style={{ margin: '0.35rem 0 0', color: 'var(--text-muted)' }}>{revokedScorerMessage}</p>
          <p style={{ margin: '0.35rem 0 0', color: 'var(--text-muted)', fontSize: '0.9rem' }}>
            Scoring is blocked — each action is checked against the assigned scorer. This screen is
            read-only. Close it or return to{' '}
            <Link to="/matches" style={{ color: 'var(--accent)' }}>
              Matches
            </Link>
            .
          </p>
        </div>
      )}

      {matchStopped && (
        <div className="card match-stopped-banner">
          <strong>Match stopped</strong>
          <p style={{ margin: '0.35rem 0 0', color: 'var(--text-muted)' }}>
            {state?.pauseReason || 'Play is halted. Resume when conditions allow.'}
          </p>
          <div className="form-actions" style={{ marginTop: '0.75rem', flexWrap: 'wrap', gap: '0.5rem' }}>
            <button type="button" className="btn btn-primary btn-sm" onClick={resumePlay} disabled={loading}>
              Resume play
            </button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={endMatchNoResult} disabled={loading}>
              End match (1 pt each)
            </button>
          </div>
        </div>
      )}

      {mustSelectNextBowler && !matchStopped && (
        <div className="card match-next-bowler-banner">
          <strong>New over — select bowler</strong>
          <p style={{ margin: '0.35rem 0 0', color: 'var(--text-muted)' }}>
            {state?.bowlerName || 'The previous bowler'} cannot bowl consecutive overs. Choose the
            next bowler from the bowling team to continue scoring.
          </p>
        </div>
      )}

      {wicketFlow && !matchStopped && (
        <div className="card match-next-bowler-banner match-wicket-flow-banner">
          <strong>
            {wicketFlow.step === 'type'
              ? 'Wicket — select dismissal type'
              : wicketFlow.step === 'fielder'
                ? 'Wicket — select fielder'
                : wicketFlow.step === 'batsman'
                  ? 'Wicket — select new batter'
                  : 'Retirement in progress'}
          </strong>
          <p style={{ margin: '0.35rem 0 0', color: 'var(--text-muted)' }}>
            {wicketFlow.step === 'type'
              ? 'Complete the wicket details in the modal to continue scoring.'
              : 'Finish the wicket in the modal — scoring is paused until this is recorded.'}
          </p>
        </div>
      )}

      {rescheduleOpen && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3 style={{ marginTop: 0 }}>Reschedule match</h3>
          <div className="field">
            <label>Date & time</label>
            <input
              type="datetime-local"
              value={scheduleForm.scheduledAt}
              onChange={(e) => setScheduleForm({ ...scheduleForm, scheduledAt: e.target.value })}
            />
          </div>
          <div className="field">
            <label>Venue</label>
            <input
              value={scheduleForm.venue}
              onChange={(e) => setScheduleForm({ ...scheduleForm, venue: e.target.value })}
            />
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setRescheduleOpen(false)}>
              Cancel
            </button>
            <button type="button" className="btn btn-primary btn-sm" onClick={saveReschedule} disabled={loading}>
              Save
            </button>
          </div>
        </div>
      )}

      {match?.canManageScorer && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3 style={{ marginTop: 0 }}>Scorer</h3>
          <p className="field-hint" style={{ marginTop: 0 }}>
            {match.scorers?.length ? (
              <>
                Assigned:{' '}
                <strong>{match.scorers.map((s) => s.displayName || s.email).join(', ')}</strong>
              </>
            ) : (
              'No scorer assigned yet.'
            )}{' '}
            One scorer per match — change the assignment before the match goes live.
          </p>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setScorerModalOpen(true)}
          >
            {match.scorers?.length ? 'Update scorer' : 'Assign scorer'}
          </button>
        </div>
      )}

      {phase === 'setup' && match?.scorers?.length > 0 && !playingXi?.readyForToss && (
        <p className="field-hint" style={{ marginTop: '1rem' }}>
          Scorer assigned — continue with playing XI selection below.
        </p>
      )}

      {(phase === 'playingXiHome' || phase === 'playingXiAway' || phase === 'toss') && match && (
        <MatchPreMatchWizard
          match={match}
          playingXi={playingXi}
          homeSquad={homeSquad}
          awaySquad={awaySquad}
          phase={phase}
          tossWinner={tossWinner}
          tossElected={tossElected}
          onTossWinnerChange={setTossWinner}
          onTossElectedChange={setTossElected}
          onSaveHomeXi={saveHomeXi}
          onSaveAwayXi={saveAwayXi}
          onRecordToss={recordToss}
          loading={loading}
          padLocked={padLocked}
        />
      )}

      {(phase === 'innings1' || phase === 'innings2') && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3>Start innings {phase === 'innings2' ? 2 : 1}</h3>
          <p className="field-hint" style={{ marginTop: 0 }}>
            {activeBattingTeamId === match.homeTeamId ? match.homeTeamName : match.awayTeamName}{' '}
            bat ·{' '}
            {activeBowlingTeamId === match.homeTeamId ? match.homeTeamName : match.awayTeamName}{' '}
            bowl — pick openers and opening bowler from each team&apos;s playing XI.
          </p>
          <div className="field">
            <label>Striker</label>
            <select value={strikerId} onChange={(e) => setStrikerId(e.target.value)}>
              <option value="">Select</option>
              {inningsBattingXi.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label>Non-striker</label>
            <select value={nonStrikerId} onChange={(e) => setNonStrikerId(e.target.value)}>
              <option value="">Select</option>
              {inningsBattingXi
                .filter((p) => !strikerId || String(p.id) !== strikerId)
                .map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name}
                  </option>
                ))}
            </select>
          </div>
          <div className="field">
            <label>Bowler</label>
            <select value={bowlerId} onChange={(e) => setBowlerId(e.target.value)}>
              <option value="">Select</option>
              {inningsBowlingXi.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          </div>
          <button
            className="btn btn-primary"
            onClick={() => startInnings(phase)}
            disabled={loading || !inningsOpenersReady || padLocked}
          >
            Start innings
          </button>
        </div>
      )}

      {(phase === 'superover1' || phase === 'superover2') && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3>
            Super over{state?.superOverNumber > 1 ? ` (${state.superOverNumber})` : ''} — innings{' '}
            {phase === 'superover2' ? 2 : 1}
          </h3>
          <p className="field-hint" style={{ marginTop: 0 }}>
            ICC rules: one over per side, max two wickets, three nominated batters.{' '}
            {phase === 'superover1'
              ? 'The team that batted second in the main match bats first.'
              : `Chase ${(state?.superOverFirstRuns ?? 0) + 1} runs.`}
          </p>
          {(phase === 'superover1' || phase === 'superover2') && (
            <div className="field">
              <label>Nominate three batters ({phase === 'superover1' ? 'batting' : 'chasing'} team)</label>
              {[0, 1, 2].map((idx) => (
                <select
                  key={idx}
                  value={nominatedIds[idx]}
                  onChange={(e) => {
                    const next = [...nominatedIds];
                    next[idx] = e.target.value;
                    setNominatedIds(next);
                  }}
                  style={{ display: 'block', marginTop: '0.35rem', width: '100%' }}
                >
                  <option value="">Select batter {idx + 1}</option>
                  {superOverBattingXi.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name}
                    </option>
                  ))}
                </select>
              ))}
            </div>
          )}
          <div className="field">
            <label>Striker</label>
            <select value={strikerId} onChange={(e) => setStrikerId(e.target.value)}>
              <option value="">Select</option>
              {superOverBattingXi
                .filter((p) => nominatedIds.includes(String(p.id)))
                .map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name}
                  </option>
                ))}
            </select>
          </div>
          <div className="field">
            <label>Non-striker</label>
            <select value={nonStrikerId} onChange={(e) => setNonStrikerId(e.target.value)}>
              <option value="">Select</option>
              {superOverBattingXi
                .filter((p) => nominatedIds.includes(String(p.id)))
                .map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name}
                  </option>
                ))}
            </select>
          </div>
          <div className="field">
            <label>Bowler (one bowler for the entire over)</label>
            <select value={bowlerId} onChange={(e) => setBowlerId(e.target.value)}>
              <option value="">Select</option>
              {superOverBowlingXi.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          </div>
          <button type="button" className="btn btn-primary" onClick={startSuperOverInnings} disabled={loading || padLocked}>
            Start super over innings
          </button>
        </div>
      )}

      {phase === 'score' && state && (
        <div className="scorer-live-layout">
          <ScorerLivePanel
            state={state}
            displayBowler={displayBowler}
            crr={crr}
            rrr={rrr}
            onChangeBowler={openChangeBowler}
            changeBowlerDisabled={matchStopped || mustSelectNextBowler}
            showChangeBowler={!state.superOverActive}
            matchId={matchId}
            ballFeedSync={ballFeedSync}
            scorecardInnings={scorerFeedInnings}
            matchStopped={matchStopped}
            bowlingSquad={bowlingSquad}
          />

          <div
            className="scorer-pad-dock"
            style={{ opacity: padLocked ? 0.55 : 1, pointerEvents: padLocked ? 'none' : 'auto' }}
          >
            <div className="scorer-tools">
              <button type="button" className="btn btn-secondary btn-sm" onClick={undoLastBall} disabled={loading || padLocked}>
                Undo last event
              </button>
              {!state.superOverActive && !matchStopped && (
                <>
                  <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPauseOpen(true)}>
                    Stop play
                  </button>
                  <button type="button" className="btn btn-secondary btn-sm" onClick={() => setRainOpen(true)}>
                    Rain / DLS
                  </button>
                </>
              )}
            </div>

            {extraMode === 'NO_BALL' && (
              <div className="scorer-nb-banner">
                <strong>No-ball</strong> — tap the runs scored by the batsman (0 if none). +1 penalty added automatically.
                <div className="scorer-nb-banner-extras">
                  <button
                    type="button"
                    className={`btn btn-sm${nbByeType === 'BYE' ? ' btn-primary' : ' btn-secondary'}`}
                    onClick={() => setNbByeType(nbByeType === 'BYE' ? null : 'BYE')}
                  >
                    +By
                  </button>
                  <button
                    type="button"
                    className={`btn btn-sm${nbByeType === 'LEG_BYE' ? ' btn-primary' : ' btn-secondary'}`}
                    onClick={() => setNbByeType(nbByeType === 'LEG_BYE' ? null : 'LEG_BYE')}
                  >
                    +LB
                  </button>
                </div>
                <button type="button" className="btn btn-secondary btn-sm" style={{ marginLeft: '0.75rem' }} onClick={() => { setExtraMode(null); setByeRunsInput(''); setNbByeType(null); }}>
                  Cancel
                </button>
              </div>
            )}
            {extraMode === 'NO_BALL' && nbByeType && (
              <div className="scorer-bye-input-row">
                <span>{nbByeType === 'BYE' ? 'By' : 'LB'} runs:</span>
                <input
                  type="number"
                  min="1"
                  className="scorer-bye-input"
                  value={byeRunsInput}
                  onChange={(e) => setByeRunsInput(e.target.value)}
                  placeholder="runs"
                />
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  disabled={loading || padLocked || !byeRunsInput}
                  onClick={() => {
                    const byeR = Math.max(1, parseInt(byeRunsInput, 10) || 1);
                    scoreBall(0, { type: 'NO_BALL', runs: 1 + byeR, byeType: nbByeType }, false);
                  }}
                >
                  Score NB+{nbByeType === 'BYE' ? 'By' : 'LB'}
                </button>
              </div>
            )}
            <div className="scorer-pad">
            {[0, 1, 2, 3].map((n) => (
              <button
                key={n}
                type="button"
                onClick={() => {
                  if (extraMode === 'NO_BALL') {
                    scoreBall(n, { type: 'NO_BALL', runs: 1 }, false);
                  } else {
                    scoreBall(n);
                  }
                }}
                disabled={loading || padLocked || (!!extraMode && extraMode !== 'NO_BALL') || !!nbByeType}
                className={extraMode === 'NO_BALL' ? 'nb-mode' : undefined}
              >
                {extraMode === 'NO_BALL' ? (n === 0 ? 'NB' : `${n}+NB`) : n}
              </button>
            ))}
            <button
              type="button"
              className={`run-four${extraMode === 'NO_BALL' ? ' nb-mode' : ''}`}
              onClick={() => {
                if (extraMode === 'NO_BALL') scoreBall(4, { type: 'NO_BALL', runs: 1 }, false);
                else scoreBall(4);
              }}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'NO_BALL') || !!nbByeType}
            >
              {extraMode === 'NO_BALL' ? '4+NB' : '4'}
            </button>
            <button
              type="button"
              className={`run-six${extraMode === 'NO_BALL' ? ' nb-mode' : ''}`}
              onClick={() => {
                if (extraMode === 'NO_BALL') scoreBall(6, { type: 'NO_BALL', runs: 1 }, false);
                else scoreBall(6);
              }}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'NO_BALL') || !!nbByeType}
            >
              {extraMode === 'NO_BALL' ? '6+NB' : '6'}
            </button>
            <button
              type="button"
              className="wicket"
              onClick={openWicketFlow}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'NO_BALL' && extraMode !== 'WIDE')}
            >
              W
            </button>
            <button
              type="button"
              title="Retire hurt (may return) or retired out (cannot return)"
              onClick={openRetireFlow}
              disabled={loading || padLocked || !!extraMode}
            >
              Ret
            </button>
            <button
              type="button"
              title="Wide — ball not reachable by batsman. Default 1 wide run; tap for boundary wide (+4) or batsmen running."
              onClick={() => { setExtraMode(extraMode === 'WIDE' ? null : 'WIDE'); setByeRunsInput('1'); }}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'WIDE')}
              style={extraMode === 'WIDE' ? { background: 'var(--accent)', color: '#fff', fontWeight: 700 } : undefined}
            >
              WD
            </button>
            <button
              type="button"
              title="No-ball — then tap the runs scored by batsman off the delivery."
              onClick={() => { setExtraMode(extraMode === 'NO_BALL' ? null : 'NO_BALL'); setByeRunsInput(''); }}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'NO_BALL')}
              style={extraMode === 'NO_BALL' ? { background: 'var(--accent)', color: '#fff', fontWeight: 700 } : undefined}
            >
              NB
            </button>
            <button
              type="button"
              title="Bye — ball missed by keeper, batsmen run. Legal delivery, counts to team total not batsman."
              onClick={() => { setExtraMode(extraMode === 'BYE' ? null : 'BYE'); setByeRunsInput(''); }}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'BYE')}
              style={extraMode === 'BYE' ? { background: 'var(--accent)', color: '#fff', fontWeight: 700 } : undefined}
            >
              By
            </button>
            <button
              type="button"
              title="Leg bye — ball strikes body, batsmen run. Legal delivery, counts to team total not batsman."
              onClick={() => { setExtraMode(extraMode === 'LEG_BYE' ? null : 'LEG_BYE'); setByeRunsInput(''); }}
              disabled={loading || padLocked || (!!extraMode && extraMode !== 'LEG_BYE')}
              style={extraMode === 'LEG_BYE' ? { background: 'var(--accent)', color: '#fff', fontWeight: 700 } : undefined}
            >
              LB
            </button>
            <button
              type="button"
              title="Penalty runs (+5 to batting team). Not a legal delivery — use for ICC penalty awards."
              onClick={() => scoreBall(0, { type: 'PENALTY', runs: 5 }, false)}
              disabled={loading || padLocked || !!extraMode}
            >
              Pen +5
            </button>
            </div>
            {(extraMode === 'BYE' || extraMode === 'LEG_BYE' || extraMode === 'WIDE') && (
              <div className="scorer-bye-input-row">
                <span className="scorer-bye-label">
                  {extraMode === 'BYE' ? 'Bye' : extraMode === 'LEG_BYE' ? 'Leg bye' : 'Wide'} runs:
                </span>
                <input
                  type="number"
                  min="1"
                  max="99"
                  className="scorer-bye-input"
                  placeholder={extraMode === 'WIDE' ? '1' : 'runs'}
                  value={byeRunsInput}
                  onChange={(e) => setByeRunsInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      const n = parseInt(byeRunsInput, 10);
                      if (!isNaN(n) && n > 0) {
                        const isLegal = extraMode !== 'WIDE';
                        scoreBall(0, { type: extraMode, runs: n }, isLegal);
                      }
                    }
                  }}
                  autoFocus
                />
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  disabled={loading || !byeRunsInput || parseInt(byeRunsInput, 10) <= 0}
                  onClick={() => {
                    const n = parseInt(byeRunsInput, 10);
                    if (!isNaN(n) && n > 0) {
                      const isLegal = extraMode !== 'WIDE';
                      scoreBall(0, { type: extraMode, runs: n }, isLegal);
                    }
                  }}
                >
                  Score {extraMode === 'BYE' ? 'By' : extraMode === 'LEG_BYE' ? 'LB' : 'WD'}
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => { setExtraMode(null); setByeRunsInput(''); }}
                >
                  Cancel
                </button>
              </div>
            )}
          </div>
        </div>
      )}

      {phase === 'confirm' && state && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3>Confirm match result</h3>
          <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
            {state.abandonedMatch
              ? 'Match abandoned — both teams receive 1 point each. Review the scorecard below; you can edit innings totals before confirming.'
              : 'Review the result below. Standings, player stats, and knockout advancement are applied only after you confirm. You can still undo the last ball before confirming.'}
          </p>
          {state.abandonedMatch && (
            <div style={{ marginTop: '1rem' }}>
              {!scoreEditOpen ? (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => {
                    setScoreEdit({
                      innings1Runs: state.innings1Runs ?? 0,
                      innings1Wickets: state.innings1Wickets ?? 0,
                      innings1Overs: state.innings1Overs ?? 0,
                      innings1Balls: state.innings1Balls ?? 0,
                      innings2Runs: state.mainInnings2Runs ?? 0,
                      innings2Wickets: state.mainInnings2Wickets ?? 0,
                      innings2Overs: state.mainInnings2Overs ?? 0,
                      innings2Balls: state.mainInnings2Balls ?? 0,
                    });
                    setScoreEditOpen(true);
                  }}
                >
                  Edit scorecard
                </button>
              ) : (
                <form onSubmit={saveScoreEdit} className="score-edit-form">
                  <h4 style={{ marginTop: 0 }}>Innings totals</h4>
                  <div className="score-edit-grid">
                    <fieldset>
                      <legend>Innings 1</legend>
                      <label>
                        Runs
                        <input
                          type="number"
                          min="0"
                          value={scoreEdit.innings1Runs}
                          onChange={(e) =>
                            setScoreEdit({ ...scoreEdit, innings1Runs: Number(e.target.value) })
                          }
                        />
                      </label>
                      <label>
                        Wickets
                        <input
                          type="number"
                          min="0"
                          max="10"
                          value={scoreEdit.innings1Wickets}
                          onChange={(e) =>
                            setScoreEdit({ ...scoreEdit, innings1Wickets: Number(e.target.value) })
                          }
                        />
                      </label>
                      <label>
                        Overs
                        <input
                          type="number"
                          min="0"
                          value={scoreEdit.innings1Overs}
                          onChange={(e) =>
                            setScoreEdit({ ...scoreEdit, innings1Overs: Number(e.target.value) })
                          }
                        />
                      </label>
                      <label>
                        Balls
                        <input
                          type="number"
                          min="0"
                          max="5"
                          value={scoreEdit.innings1Balls}
                          onChange={(e) =>
                            setScoreEdit({ ...scoreEdit, innings1Balls: Number(e.target.value) })
                          }
                        />
                      </label>
                    </fieldset>
                    {(state.innings >= 2 || state.mainInnings2Runs > 0) && (
                      <fieldset>
                        <legend>Innings 2</legend>
                        <label>
                          Runs
                          <input
                            type="number"
                            min="0"
                            value={scoreEdit.innings2Runs}
                            onChange={(e) =>
                              setScoreEdit({ ...scoreEdit, innings2Runs: Number(e.target.value) })
                            }
                          />
                        </label>
                        <label>
                          Wickets
                          <input
                            type="number"
                            min="0"
                            max="10"
                            value={scoreEdit.innings2Wickets}
                            onChange={(e) =>
                              setScoreEdit({ ...scoreEdit, innings2Wickets: Number(e.target.value) })
                            }
                          />
                        </label>
                        <label>
                          Overs
                          <input
                            type="number"
                            min="0"
                            value={scoreEdit.innings2Overs}
                            onChange={(e) =>
                              setScoreEdit({ ...scoreEdit, innings2Overs: Number(e.target.value) })
                            }
                          />
                        </label>
                        <label>
                          Balls
                          <input
                            type="number"
                            min="0"
                            max="5"
                            value={scoreEdit.innings2Balls}
                            onChange={(e) =>
                              setScoreEdit({ ...scoreEdit, innings2Balls: Number(e.target.value) })
                            }
                          />
                        </label>
                      </fieldset>
                    )}
                  </div>
                  <div className="form-actions" style={{ marginTop: '0.75rem' }}>
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setScoreEditOpen(false)}>
                      Cancel
                    </button>
                    <button type="submit" className="btn btn-primary btn-sm" disabled={loading}>
                      Save scorecard
                    </button>
                  </div>
                </form>
              )}
            </div>
          )}
          <div className="score-hero" style={{ marginTop: '1rem' }}>
            <div className="runs">
              {state.abandonedMatch
                ? `${state.innings1Runs}/${state.innings1Wickets}${state.mainInnings2Runs || state.innings >= 2 ? ` · ${state.mainInnings2Runs}/${state.mainInnings2Wickets}` : ''}`
                : `${state.runs}/${state.wickets}`}
            </div>
            <div className="meta">
              {state.resultType === 'TIE' && !state.superOverRequired
                ? state.abandonedMatch
                  ? 'No result — 1 point each'
                  : 'Match tied — shared points'
                : state.resultType === 'WIN_WICKETS'
                  ? `Won by ${state.margin} wicket${state.margin === 1 ? '' : 's'}`
                  : state.resultType === 'WIN_RUNS'
                    ? `Won by ${state.margin} runs`
                    : state.resultType === 'WIN_SUPER_OVER'
                      ? `Won super over by ${state.margin} runs`
                      : state.resultType || 'Result ready'}
            </div>
          </div>
          <div className="form-actions" style={{ marginTop: '1.25rem' }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={undoLastBall} disabled={loading || padLocked}>
              Undo last event
            </button>
            <button type="button" className="btn btn-primary" onClick={confirmResult} disabled={loading || padLocked}>
              {loading ? 'Confirming…' : 'Confirm result'}
            </button>
          </div>
        </div>
      )}

      {phase === 'done' && (
        <div className="card scorer-done-card" style={{ marginTop: '1rem' }}>
          <div className="scorer-done-badge">Match complete</div>
          <h3 className="scorer-done-title">
            {match?.homeTeamName} vs {match?.awayTeamName}
          </h3>
          {state?.winnerTeamId ? (
            <p className="scorer-done-result">
              {state.winnerTeamId === match?.homeTeamId
                ? match?.homeTeamName
                : match?.awayTeamName}{' '}
              won
              {state.resultType === 'WIN_SUPER_OVER' ? ' (Super over)' : ''}
              {state.margin ? ` by ${state.margin}${state.marginUnit === 'WICKETS' ? ' wickets' : state.marginUnit === 'RUNS' ? ' runs' : ''}` : ''}
            </p>
          ) : (
            <p className="scorer-done-result">
              {state?.resultType === 'TIE' ? 'Match tied' : state?.resultType === 'NO_RESULT' ? 'No result' : 'Match ended'}
            </p>
          )}
          {match?.motmPlayerName && (
            <p className="scorer-done-motm">
              Man of the Match: <strong>{match.motmPlayerName}</strong>
            </p>
          )}
          <div className="scorer-done-actions">
            <Link to={`/matches/${matchId}`} className="btn btn-primary btn-sm">
              View scorecard
            </Link>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => {
                const url = `${window.location.origin}/matches/${matchId}`;
                navigator.clipboard?.writeText(url).then(() => success('Match link copied!')).catch(() => {});
              }}
            >
              Copy match link
            </button>
            {match?.tournamentId && (
              <Link to={`/matches?tournament=${match.tournamentId}`} className="btn btn-secondary btn-sm">
                Tournament matches
              </Link>
            )}
            <Link to="/matches" className="btn btn-secondary btn-sm">
              All matches
            </Link>
          </div>
          {!isMatchScoreLocked(match?.status) && (
            <details className="scorer-done-admin" style={{ marginTop: '1.25rem' }}>
              <summary style={{ cursor: 'pointer', fontSize: '0.8rem', color: 'var(--text-muted)' }}>Admin actions</summary>
              <div className="form-actions" style={{ marginTop: '0.75rem', flexWrap: 'wrap', gap: '0.5rem' }}>
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => voidResult(false)} disabled={loading}>
                  Void result
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => voidResult(true)}
                  disabled={loading}
                  title="Organization admin only — clears knockout slot even if next match started"
                >
                  Force void (admin)
                </button>
              </div>
            </details>
          )}
        </div>
      )}

      <Modal
        open={wicketFlow != null}
        elevated
        dismissible={false}
        title={
          wicketFlow?.mode === 'retire'
            ? wicketFlow?.step === 'type'
              ? 'Retire batter — type'
              : wicketFlow?.step === 'out'
                ? 'Retire batter — who'
                : 'Retire batter — replacement'
            : wicketFlow?.step === 'type'
              ? 'Wicket — type'
              : wicketFlow?.step === 'fielder'
                ? 'Wicket — fielder'
                : 'Wicket — new batsman'
        }
        onClose={() => {}}
      >
        {wicketFlow && (
          <>
            {wicketFlow.step === 'type' && (
              <>
                <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
                  {wicketFlow.mode === 'retire'
                    ? 'Retired hurt may return later; retired out cannot bat again this innings.'
                    : wicketFlow.wideWicket
                    ? 'Wide ball — only stumped or run-out is possible off a wide.'
                    : state?.freeHitActive
                    ? 'Free hit — only run-out, obstructing the field, hit wicket, or timed out allowed.'
                    : 'How was the batter dismissed? Cancel dismisses this wicket — no delivery is recorded.'}
                </p>
                <div className="field">
                  <label>{wicketFlow.mode === 'retire' ? 'Retirement type' : 'Wicket type'}</label>
                  <select
                    value={wicketFlow.type}
                    onChange={(e) => setWicketFlow({ ...wicketFlow, type: e.target.value })}
                  >
                    {(wicketFlow.mode === 'retire'
                      ? RETIRE_TYPES
                      : wicketFlow.wideWicket
                      ? WICKET_TYPES.filter((w) => w.value === 'STUMPED' || w.value === 'RUN_OUT')
                      : state?.freeHitActive
                      ? WICKET_TYPES.filter((w) => FREE_HIT_WICKET_TYPES.has(w.value))
                      : WICKET_TYPES
                    ).map((w) => (
                      <option key={w.value} value={w.value}>
                        {w.label}
                      </option>
                    ))}
                  </select>
                </div>
              </>
            )}
            {wicketFlow.step === 'out' && (
              <>
                <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
                  Which batter is{' '}
                  {wicketFlow.type === 'RETIRED_HURT' ? 'retiring hurt' : 'retiring out'}?
                </p>
                <ul className="player-pick-list player-pick-list-inline">
                  <li>
                    <button
                      type="button"
                      className={`player-pick-item${wicketFlow.outPlayerId === String(state?.strikerId) ? ' active' : ''}`}
                      onClick={() => setWicketFlow({ ...wicketFlow, outPlayerId: String(state?.strikerId) })}
                    >
                      {state?.strikerName} (striker)
                    </button>
                  </li>
                  <li>
                    <button
                      type="button"
                      className={`player-pick-item${wicketFlow.outPlayerId === String(state?.nonStrikerId) ? ' active' : ''}`}
                      onClick={() => setWicketFlow({ ...wicketFlow, outPlayerId: String(state?.nonStrikerId) })}
                    >
                      {state?.nonStrikerName} (non-striker)
                    </button>
                  </li>
                </ul>
                <div className="form-actions">
                  <button type="button" className="btn btn-secondary" onClick={() => setWicketFlow({ ...wicketFlow, step: 'type' })}>
                    Back
                  </button>
                  <button type="button" className="btn btn-primary" onClick={advanceWicketFlow} disabled={loading}>
                    Next
                  </button>
                </div>
              </>
            )}
            {wicketFlow.step === 'fielder' && (
              <>
                <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
                  {wicketFlow.type === 'RUN_OUT'
                    ? 'Who was run out, and who effected the dismissal?'
                    : wicketFlow.type === 'STUMPED'
                      ? 'Who was the wicket-keeper?'
                      : 'Who took the catch?'}
                </p>
                {wicketFlow.type === 'RUN_OUT' && (
                  <div className="field">
                    <label>Batter out</label>
                    <ul className="player-pick-list player-pick-list-inline">
                      <li>
                        <button
                          type="button"
                          className={`player-pick-item${wicketFlow.outPlayerId === String(state?.strikerId) ? ' active' : ''}`}
                          onClick={() => setWicketFlow({ ...wicketFlow, outPlayerId: String(state?.strikerId) })}
                        >
                          {state?.strikerName} (striker)
                        </button>
                      </li>
                      <li>
                        <button
                          type="button"
                          className={`player-pick-item${wicketFlow.outPlayerId === String(state?.nonStrikerId) ? ' active' : ''}`}
                          onClick={() => setWicketFlow({ ...wicketFlow, outPlayerId: String(state?.nonStrikerId) })}
                        >
                          {state?.nonStrikerName} (non-striker)
                        </button>
                      </li>
                    </ul>
                  </div>
                )}
                <div className="field">
                  <label>{wicketFlow.type === 'STUMPED' ? 'Wicket-keeper' : 'Fielder'} (bowling team)</label>
                  {(() => {
                    const xiFielders = fielderPickOptions.filter((p) => !p.isSubstitute);
                    const subFielders = fielderPickOptions.filter((p) => p.isSubstitute);
                    const makeFielderButton = (p) => (
                      <li key={p.id}>
                        <button
                          type="button"
                          className="player-pick-item player-pick-item--with-badge"
                          onClick={() => {
                            const fielderId = String(p.id);
                            if (wicketFlow.type === 'RUN_OUT' && !wicketFlow.outPlayerId) {
                              toastError('Select which batter was run out first.');
                              return;
                            }
                            if (wicketNeedsNewBatsman(wicketFlow.type)) {
                              goToBatsmanStep({ ...wicketFlow, fielderId });
                            } else {
                              submitWicketFromFlow({ fielderId });
                            }
                          }}
                        >
                          <strong>{p.name}</strong>
                          {p.isSubstitute && (
                            <span className="player-pick-badge player-pick-badge--sub">Sub</span>
                          )}
                        </button>
                      </li>
                    );
                    return (
                      <>
                        {xiFielders.length > 0 && (
                          <ul className="player-pick-list">{xiFielders.map(makeFielderButton)}</ul>
                        )}
                        {subFielders.length > 0 && (
                          <>
                            <p className="player-pick-section-label player-pick-section-label--sub">
                              Substitute fielder
                            </p>
                            <ul className="player-pick-list">{subFielders.map(makeFielderButton)}</ul>
                          </>
                        )}
                      </>
                    );
                  })()}
                </div>
                <div className="form-actions">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => setWicketFlow({ ...wicketFlow, step: 'type' })}
                  >
                    Back
                  </button>
                </div>
              </>
            )}
            {wicketFlow.step === 'batsman' && (
              <>
                <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
                  {wicketFlow.type === 'RETIRED_HURT'
                    ? 'Who replaces them at the crease?'
                    : 'Who is the new batsman?'}
                </p>
                {(() => {
                  const xiNext = replacementBatsmen.filter((p) => !p.substitute && !p.returning);
                  const injuryReplacements = replacementBatsmen.filter((p) => p.substitute && !p.returning);
                  const returning = replacementBatsmen.filter((p) => p.returning);
                  const makeBatsmanButton = (p) => (
                    <li key={p.id}>
                      <button
                        type="button"
                        className="player-pick-item"
                        onClick={() =>
                          submitWicketFromFlow({
                            fielderId: wicketFlow.fielderId,
                            outPlayerId: wicketFlow.outPlayerId,
                            newBatsmanId: String(p.id),
                          })
                        }
                      >
                        <strong>{p.name}</strong>
                      </button>
                    </li>
                  );
                  return (
                    <>
                      {returning.length > 0 && (
                        <>
                          <p className="player-pick-section-label">Returning — retired hurt</p>
                          <ul className="player-pick-list">{returning.map(makeBatsmanButton)}</ul>
                        </>
                      )}
                      {xiNext.length > 0 && (
                        <>
                          <p className="player-pick-section-label">Playing XI — yet to bat</p>
                          <ul className="player-pick-list">{xiNext.map(makeBatsmanButton)}</ul>
                        </>
                      )}
                      {injuryReplacements.length > 0 && (
                        <>
                          <p className="player-pick-section-label player-pick-section-label--sub">
                            Injury replacement (not in XI)
                          </p>
                          <p className="field-hint" style={{ marginTop: 0, marginBottom: '0.5rem' }}>
                            Per ICC rules, select only if a playing XI member is injured and cannot
                            continue. This player joins the XI for the rest of the match.
                          </p>
                          <ul className="player-pick-list">{injuryReplacements.map(makeBatsmanButton)}</ul>
                        </>
                      )}
                      {replacementBatsmen.length === 0 && (
                        <>
                          <p className="field-hint">No batters available — this is the last wicket.</p>
                          <button
                            type="button"
                            className="btn btn-primary"
                            style={{ width: '100%', marginTop: '0.5rem' }}
                            onClick={() =>
                              submitWicketFromFlow({
                                fielderId: wicketFlow.fielderId,
                                outPlayerId: wicketFlow.outPlayerId,
                                newBatsmanId: null,
                              })
                            }
                          >
                            Record last wicket &amp; end innings
                          </button>
                        </>
                      )}
                    </>
                  );
                })()}
                <div className="form-actions">
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() =>
                      setWicketFlow({
                        ...wicketFlow,
                        step:
                          wicketFlow.mode === 'retire'
                            ? 'out'
                            : wicketNeedsFielder(wicketFlow.type)
                              ? 'fielder'
                              : 'type',
                      })
                    }
                  >
                    Back
                  </button>
                </div>
              </>
            )}
            {wicketFlow.step === 'type' && (
              <div className="form-actions">
                <button type="button" className="btn btn-secondary" onClick={() => closeWicketFlow(true)}>
                  Cancel
                </button>
                <button type="button" className="btn btn-primary" onClick={advanceWicketFlow} disabled={loading}>
                  Next
                </button>
              </div>
            )}
          </>
        )}
      </Modal>

      {mustSelectNextBowler && <div className="scorer-gate-overlay" aria-hidden="true" />}
      {wicketFlow != null && <div className="scorer-gate-overlay" aria-hidden="true" />}

      <PlayerPickModal
        open={nextBowlerModalOpen}
        title={bowlerPickMode === 'over' ? 'Next over — select bowler' : 'Change bowler'}
        hint={
          bowlerPickMode === 'over'
            ? `${state?.bowlerName || 'The previous bowler'} cannot bowl consecutive overs. Choose another bowler from the bowling team.`
            : 'Choose a bowler from the bowling team for the rest of this over.'
        }
        players={fieldingOptions.length ? fieldingOptions : bowlingSquad}
        required={mustSelectNextBowler}
        elevated
        excludeIds={bowlerPickMode === 'over' ? nextOverBowlerExcludeIds(state) : []}
        getExtra={(p) => {
          const ps = state?.playerStats;
          if (!ps) return null;
          const s = ps[p.id] || ps[String(p.id)];
          if (!s || (!s.ballsBowled && !s.wickets)) return null;
          const ov = Math.floor((s.ballsBowled || 0) / 6);
          const bl = (s.ballsBowled || 0) % 6;
          return `${ov}.${bl} ov · ${s.wickets || 0}/${s.runsConceded || 0}`;
        }}
        onPick={pickNextBowler}
        onClose={closeBowlerModal}
      />

      <Modal open={pauseOpen} title="Stop play" onClose={() => setPauseOpen(false)}>
        <form onSubmit={stopPlay}>
          <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
            Halts scoring until you resume. Fans will see the match as stopped with your reason.
          </p>
          <div className="field">
            <label>Reason</label>
            <select value={pauseReason} onChange={(e) => setPauseReason(e.target.value)}>
              {PAUSE_REASONS.map((reason) => (
                <option key={reason} value={reason}>
                  {reason}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label>Details (optional)</label>
            <input
              value={pauseNote}
              onChange={(e) => setPauseNote(e.target.value)}
              placeholder="e.g. Heavy shower expected for 30 min"
            />
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setPauseOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={loading}>
              Stop play
            </button>
          </div>
        </form>
      </Modal>

      <Modal open={rainOpen} title="Rain interruption / reduced overs" onClose={() => setRainOpen(false)}>
        <form onSubmit={applyRain}>
          <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
            Set revised overs per innings. Target will be recalculated for the chase.
          </p>
          <div className="field">
            <label>Reduced overs per innings</label>
            <input
              type="number"
              min={1}
              max={50}
              value={rainForm.reducedOvers}
              onChange={(e) => setRainForm({ ...rainForm, reducedOvers: e.target.value })}
              required
            />
          </div>
          <div className="field">
            <label>Note (optional)</label>
            <input
              value={rainForm.note}
              onChange={(e) => setRainForm({ ...rainForm, note: e.target.value })}
              placeholder="e.g. Rain delay 45 min"
            />
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setRainOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={loading}>
              Apply
            </button>
          </div>
        </form>
      </Modal>
      {ConfirmDialogPortal}
      <ScorerAssignModal
        open={scorerModalOpen}
        match={match}
        assigning={assigningScorer}
        onClose={() => setScorerModalOpen(false)}
        onAssign={assignScorerByEmail}
        searchCandidates={(q) =>
          match?.matchKind === 'FRIENDLY'
            ? api.searchQuickMatchScorerCandidates(q)
            : api.searchMatchScorerCandidates(matchId, q)
        }
      />
    </>
  );
}
