import { useEffect, useMemo, useState } from 'react';
import { Link, Navigate, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import TeamAvatar from '../components/TeamAvatar';
import MatchScorecard, { formatMatchDate } from '../components/match/MatchScorecard';
import MatchMvpPanel from '../components/match/MatchMvpPanel';
import MatchBallFeed from '../components/match/MatchBallFeed';
// TODO: Re-enable BallCelebration animations (hattrick, four, six, wicket) once scroll jitter is resolved
// import BallCelebration from '../components/match/BallCelebration';
import PlayerProfileModal, { usePlayerProfileModal } from '../components/PlayerProfileModal';
import useMatchLive from '../hooks/useMatchLive';
import { useApiToast } from '../hooks/useApiToast';
import { useAuth } from '../context/AuthContext';
import PageLoader from '../components/PageLoader';
import { isMatchScoreLocked, viewScorePath } from '../util/matchLinks';
import { ballTypeLabel } from '../utils/ballType';

function isLiveStatus(status) {
  return (
    status === 'LIVE' ||
    status === 'STOPPED' ||
    status === 'INNINGS_BREAK' ||
    status === 'SUPER_OVER_BREAK' ||
    status === 'RESULT_PENDING'
  );
}

function isInProgressStatus(status) {
  return isLiveStatus(status);
}

function classifyMatchLoadError(err) {
  const msg = err?.message || '';
  const status = err?.status;
  if (
    status === 403 ||
    msg.includes('not available yet') ||
    msg.includes('not published')
  ) {
    return { kind: 'unpublished', message: msg };
  }
  if (status === 404 || /match not found/i.test(msg)) {
    return { kind: 'not_found', message: msg };
  }
  return { kind: 'error', message: msg || 'Could not load match.' };
}

function liveScoreText(liveState, teamId, fallback) {
  if (!liveState?.matchStarted && !liveState?.inningsStarted) {
    return fallback || '';
  }
  const homeId = liveState.homeTeamId;
  const inn1Bat = liveState.innings1BattingTeamId;

  if (liveState.innings === 1 && liveState.inningsStarted) {
    if (teamId === liveState.battingTeamId) {
      return `${liveState.runs}/${liveState.wickets} (${liveState.overs}.${liveState.balls})`;
    }
    return 'Yet to bat';
  }

  if (inn1Bat != null) {
    const inn1 =
      `${liveState.innings1Runs}/${liveState.innings1Wickets}` +
      ` (${liveState.innings1Overs}.${liveState.innings1Balls})`;
    if (teamId === inn1Bat) {
      return inn1;
    }
    if (liveState.innings >= 2 || liveState.status === 'COMPLETED') {
      if (teamId === liveState.battingTeamId && liveState.innings === 2) {
        return `${liveState.runs}/${liveState.wickets} (${liveState.overs}.${liveState.balls})`;
      }
    }
    if (teamId !== inn1Bat) {
      return liveState.innings >= 2 ? fallback : 'Yet to bat';
    }
  }

  if (teamId === liveState.battingTeamId && liveState.inningsStarted) {
    return `${liveState.runs}/${liveState.wickets} (${liveState.overs}.${liveState.balls})`;
  }

  return fallback || (teamId === homeId ? '' : 'Yet to bat');
}

export default function MatchPublic() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const stayOnMatchCentre = searchParams.get('view') === 'centre';
  const tabFromUrl = searchParams.get('tab');
  const { isAuthenticated, user } = useAuth();
  const [detail, setDetail] = useState(null);
  const [canScore, setCanScore] = useState(false);
  const [scorerCheckDone, setScorerCheckDone] = useState(!isAuthenticated);
  const [tab, setTab] = useState(() =>
    tabFromUrl === 'scorecard' || tabFromUrl === 'mvp' ? tabFromUrl : 'overview'
  );
  const [inningsTab, setInningsTab] = useState(0);
  const { error: toastError } = useApiToast();
  const [loadFailed, setLoadFailed] = useState(false);
  const [loadError, setLoadError] = useState(null);
  const playerProfile = usePlayerProfileModal();

  const loadDetail = () =>
    api
      .publicMatch(id)
      .then((d) => {
        setDetail(d);
        setLoadFailed(false);
        setLoadError(null);
      })
      .catch((e) => {
        const classified = classifyMatchLoadError(e);
        setLoadFailed(true);
        setLoadError(classified);
        if (classified.kind === 'error') {
          toastError(e);
        }
      });

  useEffect(() => {
    loadDetail();
  }, [id]);

  useEffect(() => {
    if (tabFromUrl === 'scorecard') {
      setTab('scorecard');
    } else if (tabFromUrl === 'mvp' && detail?.status === 'COMPLETED') {
      setTab('mvp');
    } else if (tabFromUrl === 'overview') {
      setTab('overview');
    }
  }, [tabFromUrl, detail?.status]);

  useEffect(() => {
    if (!isAuthenticated || !id || !user?.id) {
      setCanScore(false);
      setScorerCheckDone(true);
      return undefined;
    }
    let cancelled = false;
    setScorerCheckDone(false);
    api
      .match(id)
      .then((m) => {
        if (cancelled) return;
        const uid = Number(user.id);
        setCanScore(m.scorers?.some((s) => Number(s.userId) === uid) ?? false);
      })
      .catch(() => {
        if (!cancelled) setCanScore(false);
      })
      .finally(() => {
        if (!cancelled) setScorerCheckDone(true);
      });
    return () => {
      cancelled = true;
    };
  }, [id, isAuthenticated, user?.id]);

  const matchCompleted = detail?.status === 'COMPLETED';

  const displayedMotm = useMemo(() => {
    if (!detail) return null;
    if (detail.motmPlayerId && detail.motmPlayerName) {
      return { playerId: detail.motmPlayerId, playerName: detail.motmPlayerName };
    }
    if (matchCompleted && detail.matchMvp?.length) {
      const top = detail.matchMvp[0];
      return { playerId: top.playerId, playerName: top.playerName };
    }
    return null;
  }, [detail, matchCompleted]);
  const watchMatch = detail?.status !== 'COMPLETED' && detail?.status !== 'CANCELLED';

  useEffect(() => {
    if (tab === 'mvp' && detail && !matchCompleted) {
      setTab('overview');
    }
  }, [tab, detail, matchCompleted]);

  const { liveState, wsConnected, wsFresh, ballEvent, celebration, clearCelebration, feedResyncToken } =
    useMatchLive(id, detail, setDetail, watchMatch !== false, true);

  const live = useMemo(() => {
    const fromDetail = detail ? isInProgressStatus(detail.status) : false;
    const fromWs = liveState?.status ? isInProgressStatus(liveState.status) : false;
    return fromDetail || fromWs;
  }, [detail, liveState?.status]);

  const scoringLive = detail?.status === 'LIVE' || liveState?.status === 'LIVE';

  const stopped = detail?.status === 'STOPPED' || liveState?.status === 'STOPPED';
  const inningsBreak =
    detail?.status === 'INNINGS_BREAK' ||
    detail?.status === 'SUPER_OVER_BREAK' ||
    detail?.status === 'RESULT_PENDING' ||
    liveState?.status === 'INNINGS_BREAK' ||
    liveState?.status === 'SUPER_OVER_BREAK' ||
    liveState?.status === 'RESULT_PENDING';

  const teamA = useMemo(() => {
    if (!detail) return null;
    if (detail.homeTeam.battingFirst) return detail.homeTeam;
    if (detail.awayTeam.battingFirst) return detail.awayTeam;
    return detail.homeTeam;
  }, [detail]);

  const teamB = useMemo(() => {
    if (!detail) return null;
    if (detail.homeTeam.battingFirst) return detail.awayTeam;
    if (detail.awayTeam.battingFirst) return detail.homeTeam;
    return detail.awayTeam;
  }, [detail]);

  const scoreA = useMemo(() => {
    if (!teamA) return '';
    return liveScoreText(liveState, teamA.id, teamA.scoreText) || teamA.scoreText || '—';
  }, [teamA, liveState]);

  const scoreB = useMemo(() => {
    if (!teamB) return '';
    const text = liveScoreText(liveState, teamB.id, teamB.scoreText) || teamB.scoreText;
    return text || 'Yet to bat';
  }, [teamB, liveState]);

  if (loadFailed && !detail) {
    if (loadError?.kind === 'unpublished') {
      return (
        <div className="card match-preview-notice">
          <h2 style={{ marginTop: 0 }}>Not public yet</h2>
          <p style={{ color: 'var(--text-muted)' }}>
            This match is not visible to fans until the tournament is published. Schedule the match
            and publish the tournament from the admin page when you are ready.
          </p>
          <Link to="/matches" className="btn btn-secondary btn-sm">
            Back to matches
          </Link>
        </div>
      );
    }
    if (loadError?.kind === 'not_found') {
      return (
        <div className="card">
          <h2 style={{ marginTop: 0 }}>Match not found</h2>
          <p style={{ color: 'var(--text-muted)' }}>
            This match does not exist or may have been removed.
          </p>
          <Link to="/matches" className="btn btn-secondary btn-sm">
            Back to matches
          </Link>
        </div>
      );
    }
    return (
      <div className="card">
        <p className="list-empty">{loadError?.message || 'Could not load match.'}</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={loadDetail}>
          Retry
        </button>
      </div>
    );
  }
  if (!detail || (isAuthenticated && !scorerCheckDone)) {
    return <PageLoader message="Loading match" />;
  }

  if (scorerCheckDone && canScore && scoringLive && !stayOnMatchCentre) {
    return <Navigate to={`/score/${id}`} replace />;
  }

  return (
    <>
      {/* TODO: Re-enable BallCelebration once scroll jitter is resolved */}
      {/* <BallCelebration event={celebration} onDone={clearCelebration} /> */}

      <div className="match-page-nav">
        <Link to="/matches" className="match-back-link">
          ← Back to matches
        </Link>
        {canScore && scoringLive && !stayOnMatchCentre && (
          <Link to={`/matches/${id}?view=centre`} className="btn btn-secondary btn-sm">
            Match centre
          </Link>
        )}
        {canScore && (
          isMatchScoreLocked(detail?.status) ? (
            <Link to={viewScorePath(id)} className="btn btn-primary btn-sm">
              View score
            </Link>
          ) : (
            <Link to={`/score/${id}`} className="btn btn-primary btn-sm">
              {scoringLive ? 'Open scoring' : 'Scoring desk'}
            </Link>
          )
        )}
      </div>

      {isAuthenticated && canScore && detail.tournamentPublished === false && (
        <div className="card match-preview-notice" style={{ marginBottom: '1rem' }}>
          <strong>Admin preview</strong>
          <p style={{ margin: '0.35rem 0 0', color: 'var(--text-muted)' }}>
            This tournament is still in draft — fans will see this page after you publish.
          </p>
        </div>
      )}

      <section className="match-detail-hero card">
        <div className="match-detail-teams">
          <div className="match-detail-team match-detail-team-left">
            <TeamAvatar
              name={teamA.name}
              shortName={teamA.shortName}
              logoUrl={teamA.logoUrl}
              size={56}
            />
            <div className="match-detail-team-text">
              <Link to={`/teams/${teamA.id}`} className="match-detail-team-name match-detail-team-link">
                {teamA.name}
              </Link>
              <span className="match-detail-team-short">{teamA.shortName}</span>
            </div>
            <div className="match-detail-team-score">{scoreA}</div>
          </div>

          <div className="match-detail-vs">vs</div>

          <div className="match-detail-team match-detail-team-right">
            <div className="match-detail-team-score">{scoreB}</div>
            <div className="match-detail-team-text match-detail-team-text-right">
              <Link to={`/teams/${teamB.id}`} className="match-detail-team-name match-detail-team-link">
                {teamB.name}
              </Link>
              <span className="match-detail-team-short">{teamB.shortName}</span>
            </div>
            <TeamAvatar
              name={teamB.name}
              shortName={teamB.shortName}
              logoUrl={teamB.logoUrl}
              size={56}
            />
          </div>
        </div>

        <div className="match-detail-meta">
          {stopped && (
            <span className="badge badge-upcoming">
              Stopped{liveState?.pauseReason ? ` · ${liveState.pauseReason}` : ''}
            </span>
          )}
          {live && !stopped && (
            <span className="badge badge-live">
              Live
              {wsFresh ? ' · instant' : wsConnected ? ' · syncing…' : ' · updating…'}
            </span>
          )}
          {live && !stopped && !inningsBreak && liveState?.inningsStarted && (() => {
            const decimalOvers = (liveState.overs || 0) + (liveState.balls || 0) / 6;
            const crr = decimalOvers > 0 ? (liveState.runs / decimalOvers).toFixed(2) : null;
            const totalOvers = detail?.oversPerInnings || 0;
            const isSecondInnings =
              liveState.innings === 2 &&
              liveState.innings1Runs != null;
            const target = isSecondInnings ? (liveState.innings1Runs + 1) : null;
            const needed = isSecondInnings ? (target - liveState.runs) : null;
            const ballsDone = (liveState.overs || 0) * 6 + (liveState.balls || 0);
            const ballsLeft = totalOvers > 0 ? totalOvers * 6 - ballsDone : null;
            const rrr =
              isSecondInnings && ballsLeft > 0 && needed > 0
                ? ((needed / ballsLeft) * 6).toFixed(2)
                : null;
            return (
              <div className="match-live-stats">
                {crr && <span>CRR <strong>{crr}</strong></span>}
                {rrr && <span>RRR <strong>{rrr}</strong></span>}
                {isSecondInnings && needed != null && (
                  <span>
                    Need <strong>{needed > 0 ? needed : 0}</strong> off{' '}
                    <strong>{ballsLeft > 0 ? ballsLeft : 0}</strong> balls
                  </span>
                )}
              </div>
            );
          })()}
          {detail.tournamentSlug ? (
            <Link to={`/tournaments/${detail.tournamentSlug}`} className="match-detail-tournament match-detail-tournament--link">
              {detail.tournamentName}
            </Link>
          ) : (
            <p className="match-detail-tournament">{detail.tournamentName}</p>
          )}
          <p className="match-detail-fixture">
            Match {detail.matchNumber}{detail.totalMatchesInTournament ? ` of ${detail.totalMatchesInTournament}` : ''}
            {detail.formatLabel ? ` · ${detail.formatLabel}` : ''}
          </p>
          {detail.scheduledAt && (
            <p className="match-detail-date">{formatMatchDate(detail.scheduledAt)}</p>
          )}
          {detail.resultText && (
            <p className="match-detail-result">{detail.resultText}</p>
          )}
          {!detail.resultText && detail.statusLine && !live && (
            <p className="match-detail-status">{detail.statusLine}</p>
          )}
          {liveState?.rainNotes && (
            <p className="match-detail-status">{liveState.rainNotes}</p>
          )}
          {detail.status === 'SCHEDULED' && !live && (
            <p className="field-hint" style={{ marginTop: '0.5rem', marginBottom: 0 }}>
              Scores and ball-by-ball updates will appear here once the match starts.
            </p>
          )}
        </div>

        <MatchBallFeed
          matchId={id}
          isLive={live || wsConnected}
          liveState={liveState}
          scorecardInnings={detail.scorecard?.innings}
          ballEvent={ballEvent}
          wsConnected={wsConnected}
          feedResyncToken={feedResyncToken}
          embedded
          matchStarted={detail?.status !== 'SCHEDULED' && detail?.status !== 'CANCELLED'}
        />
      </section>

      <div className="match-detail-tabs">
        <button
          type="button"
          className={tab === 'overview' ? 'active' : ''}
          onClick={() => setTab('overview')}
        >
          Overview
        </button>
        <button
          type="button"
          className={tab === 'scorecard' ? 'active' : ''}
          onClick={() => setTab('scorecard')}
        >
          Scorecard
        </button>
        {matchCompleted && (
          <button
            type="button"
            className={tab === 'mvp' ? 'active' : ''}
            onClick={() => setTab('mvp')}
          >
            MVP
          </button>
        )}
      </div>

      {tab === 'overview' && (
        <div className="card match-overview">
          <dl className="match-overview-list">
            <dt>Tournament</dt>
            <dd>
              {detail.tournamentSlug ? (
                <Link to={`/tournaments/${detail.tournamentSlug}`} className="match-overview-link">
                  {detail.tournamentName}
                </Link>
              ) : (
                detail.tournamentName
              )}
            </dd>
            <dt>Teams</dt>
            <dd>
              <Link to={`/teams/${detail.homeTeam.id}`} className="match-overview-link">
                {detail.homeTeam.name}
              </Link>
              <span className="match-overview-vs"> vs </span>
              <Link to={`/teams/${detail.awayTeam.id}`} className="match-overview-link">
                {detail.awayTeam.name}
              </Link>
            </dd>
            {detail.tossLine && (
              <>
                <dt>Toss</dt>
                <dd>{detail.tossLine}</dd>
              </>
            )}
            {detail.venue && (
              <>
                <dt>Venue</dt>
                <dd>{detail.venue}</dd>
              </>
            )}
            {detail.effectiveBallType && (
              <>
                <dt>Ball type</dt>
                <dd>{ballTypeLabel(detail.effectiveBallType)}</dd>
              </>
            )}
            <dt>Format</dt>
            <dd>
              {detail.formatLabel} ({detail.oversPerInnings} overs per side)
            </dd>
            {detail.scorers?.length > 0 && (
              <>
                <dt>Scorer{detail.scorers.length > 1 ? 's' : ''}</dt>
                <dd>
                  {detail.scorers.map((s) => s.displayName || s.email).join(', ')}
                </dd>
              </>
            )}
          </dl>

          {detail.status === 'RESULT_PENDING' && (
            <div className="match-summary-block">
              <span className="badge badge-live">Awaiting confirmation</span>
              <p style={{ marginTop: '0.75rem' }}>{detail.resultText || 'Result recorded — scorer must confirm.'}</p>
            </div>
          )}

          {detail.status === 'COMPLETED' && (
            <div className="match-summary-block">
              <h3>Match summary</h3>
              <p>{detail.resultText}</p>
              {displayedMotm && (
                <p>
                  <strong>Player of the match:</strong>{' '}
                  <Link to={`/players/${displayedMotm.playerId}`} className="match-overview-link">
                    {displayedMotm.playerName}
                  </Link>
                </p>
              )}
            </div>
          )}
        </div>
      )}

      {tab === 'scorecard' && (detail.scorecard?.innings?.length > 0 ? (
        <MatchScorecard
          innings={detail.scorecard.innings}
          selectedInnings={inningsTab}
          onSelectInnings={setInningsTab}
          homeSquad={detail.homeSquad}
          awaySquad={detail.awaySquad}
          liveState={liveState}
          isLive={live || wsConnected}
          onPlayerClick={playerProfile.openPlayer}
        />
      ) : (
        <div className="card" style={{ marginTop: '1rem' }}>
          <p className="list-empty">Scorecard will appear once the match starts.</p>
        </div>
      ))}

      {tab === 'mvp' && matchCompleted && (
        <MatchMvpPanel
          rows={detail.matchMvp}
          motmPlayerId={displayedMotm?.playerId ?? detail.motmPlayerId}
          onPlayerClick={(playerId) => navigate(`/players/${playerId}`)}
          emptyMessage="No MVP data available for this match."
        />
      )}

      <PlayerProfileModal
        playerId={playerProfile.playerId}
        open={playerProfile.open}
        onClose={playerProfile.closePlayer}
      />
    </>
  );
}
