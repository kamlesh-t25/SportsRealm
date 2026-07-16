export default function MatchBallFeed({
  matchId,
  isLive = false,
  liveState,
  scorecardInnings = [],
  ballEvent,
  wsConnected = false,
  feedResyncToken = 0,
  embedded = false,
  matchStarted = false,
}) {
  const summary = liveState ? `${liveState.runs ?? 0}/${liveState.wickets ?? 0}` : 'No live score yet';
  const overs = liveState ? `${liveState.overs ?? 0}.${liveState.balls ?? 0}` : '0.0';

  return (
    <div className={embedded ? 'card' : 'card'} style={{ marginTop: embedded ? '0.75rem' : '1rem' }}>
      <h4 style={{ marginTop: 0, marginBottom: '0.5rem' }}>Ball feed</h4>
      <p style={{ margin: 0, color: 'var(--text-muted)' }}>
        {isLive ? 'Live updates connected' : 'Updates will appear once the match starts'}
      </p>
      <div style={{ marginTop: '0.75rem', display: 'grid', gap: '0.5rem' }}>
        <div className="match-detail-meta" style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem' }}>
          <span className="badge badge-live">{summary}</span>
          <span className="badge badge-upcoming">{overs} overs</span>
          {wsConnected ? <span className="badge badge-live">WS connected</span> : null}
          {matchStarted ? <span className="badge badge-upcoming">Match underway</span> : null}
        </div>
        {ballEvent ? (
          <p style={{ margin: 0 }}>
            Latest event: <strong>{ballEvent.eventType || ballEvent.description || 'Ball update'}</strong>
          </p>
        ) : (
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>The feed will populate as scoring events are recorded.</p>
        )}
      </div>
    </div>
  );
}
