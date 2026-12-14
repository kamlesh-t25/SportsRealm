import { useCallback, useEffect, useMemo, useState } from 'react';
import { api } from '../../api/client';

const PAGE_SIZE = 6;

function ballClass(ball) {
  if (ball.wicket) return 'wicket';
  const type = String(ball.extraType || '').toLowerCase();
  if (type.includes('wide')) return 'wide';
  if (type.includes('no_ball') || type.includes('noball')) return 'noball';
  if (type.includes('bye')) return 'bye';
  if (type.includes('penalty')) return 'penalty';
  if (ball.runsOffBat === 6) return 'six';
  if (ball.runsOffBat === 4) return 'four';
  if (ball.runsOffBat === 0) return 'dot';
  if (ball.runsOffBat >= 4) return 'runs';
  return ['one', 'two', 'three'][ball.runsOffBat - 1] || 'runs';
}

export default function MatchBallFeed({
  matchId,
  isLive = false,
  liveState,
  scorecardInnings = [],
  ballEvent,
  wsConnected = false,
  feedResyncToken = 0,
  embedded = false,
  matchStarted = true,
}) {
  const initialInnings = liveState?.innings || scorecardInnings?.[scorecardInnings.length - 1]?.inningsNumber || 1;
  const [selectedInnings, setSelectedInnings] = useState(initialInnings);
  const [feed, setFeed] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [page, setPage] = useState(0);
  const innings = useMemo(() => scorecardInnings || [], [scorecardInnings]);

  useEffect(() => {
    setSelectedInnings(initialInnings);
  }, [initialInnings]);

  const loadFeed = useCallback(async (nextPage = 0, append = false) => {
    if (!matchId || !matchStarted) return;
    setLoading(true);
    setError('');
    try {
      const result = await api.publicBallFeed(matchId, {
        innings: selectedInnings,
        page: nextPage,
        size: PAGE_SIZE,
        latest: nextPage === 0,
      });
      setFeed((previous) => {
        if (!append || !previous) return result;
        const oldOvers = previous.overs || [];
        const newOvers = result.overs || [];
        const byNumber = new Map([...newOvers, ...oldOvers].map((over) => [over.overNumber, over]));
        return { ...result, overs: [...byNumber.values()].sort((a, b) => a.overNumber - b.overNumber) };
      });
      setPage(nextPage);
    } catch (loadError) {
      setError(loadError?.message || 'Could not load the ball-by-ball feed.');
    } finally {
      setLoading(false);
    }
  }, [matchId, matchStarted, selectedInnings]);

  useEffect(() => {
    setFeed(null);
    setPage(0);
    loadFeed(0);
  }, [loadFeed, feedResyncToken, ballEvent]);

  useEffect(() => {
    if (!isLive) return undefined;
    const timer = window.setInterval(() => loadFeed(0), 5000);
    return () => window.clearInterval(timer);
  }, [isLive, loadFeed, feedResyncToken]);

  function selectInnings(value) {
    setSelectedInnings(Number(value));
  }

  if (!matchStarted) {
    return <p className="match-ball-feed-empty">Ball-by-ball updates will appear once the match starts.</p>;
  }

  const rootClass = embedded ? 'match-ball-feed-inline' : 'card match-ball-feed';
  return (
    <section className={rootClass} aria-label="Ball-by-ball feed">
      {innings.length > 1 && (
        <div className="match-ball-feed-innings-tabs" role="tablist" aria-label="Choose innings">
          {innings.map((item) => (
            <button
              type="button"
              role="tab"
              aria-selected={Number(item.inningsNumber) === Number(selectedInnings)}
              className={Number(item.inningsNumber) === Number(selectedInnings) ? 'active' : ''}
              key={item.inningsNumber}
              onClick={() => selectInnings(item.inningsNumber)}
            >
              {item.inningsTitle || `Innings ${item.inningsNumber}`}
              {item.totalDisplay ? ` · ${item.totalDisplay}` : ''}
            </button>
          ))}
        </div>
      )}
      {error && <p className="match-ball-feed-error" role="alert">{error}</p>}
      {feed?.overs?.length ? (
        <div className={`match-ball-rail${isLive ? ' match-ball-rail--fade-right' : ''}`}>
          <div className="match-ball-rail-scroll">
            <div className="match-ball-rail-track">
              {feed.overs.map((over) => (
                <div className="match-ball-over-col" key={over.overNumber}>
                  <span className="match-ball-over-title">Over {over.overNumber}</span>
                  <div className="match-ball-over-balls">
                    {(over.balls || []).map((ball) => (
                      <span
                        key={ball.sequenceNum}
                        className={`ball-chip ball-chip-${ballClass(ball)}`}
                        title={`${ball.label}: ${ball.totalRuns} run${ball.totalRuns === 1 ? '' : 's'}`}
                      >
                        {ball.label}
                      </span>
                    ))}
                  </div>
                </div>
              ))}
              {isLive && <span className="match-ball-rail-live" aria-label="Live" />}
            </div>
          </div>
        </div>
      ) : (
        !loading && <p className="match-ball-feed-empty">No balls have been recorded in this innings yet.</p>
      )}
      {loading && <p className="match-ball-feed-empty" aria-live="polite">Loading ball-by-ball feed…</p>}
      <div className="match-ball-feed-footer">
        {feed?.hasMoreBefore && (
          <button
            type="button"
            className="match-ball-feed-load-earlier"
            onClick={() => loadFeed(page + 1, true)}
            disabled={loading}
          >
            Load earlier overs
          </button>
        )}
        {wsConnected && <span className="match-ball-feed-live-hint">Live updates connected</span>}
      </div>
    </section>
  );
}
