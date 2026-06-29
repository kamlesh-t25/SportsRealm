import { Link, useNavigate } from 'react-router-dom';
import TeamAvatar from './TeamAvatar';
import { isMatchScoreLocked, viewScorePath } from '../util/matchLinks';

const STATUS_BADGE = {
  LIVE:              { cls: 'badge-live',     label: 'Live' },
  INNINGS_BREAK:     { cls: 'badge-live',     label: 'Innings break' },
  SUPER_OVER_BREAK:  { cls: 'badge-live',     label: 'Super over' },
  RESULT_PENDING:    { cls: 'badge-upcoming', label: 'Confirming result' },
  STOPPED:           { cls: 'badge-upcoming', label: 'Stopped' },
};

export default function MatchCard({ match, className = '', canScore = false }) {
  const navigate = useNavigate();
  const badge = STATUS_BADGE[match.status];
  const scoreLocked = isMatchScoreLocked(match.status);

  return (
    <article
      className={`match-card card ${className}`.trim()}
      onClick={() => navigate(`/matches/${match.id}`)}
      style={{ cursor: 'pointer' }}
    >
      <div className="match-card-top">
        <div className="match-card-heading">
          {match.tournamentSlug ? (
            <Link
              to={`/tournaments/${match.tournamentSlug}`}
              className="match-card-tournament match-card-tournament--link"
              onClick={(e) => e.stopPropagation()}
            >
              {match.tournamentName}
            </Link>
          ) : (
            <span className="match-card-tournament">{match.tournamentName}</span>
          )}
          {match.matchNumber != null && (
            <span className="match-card-context">Match {match.matchNumber}</span>
          )}
        </div>
        {match.formatLabel && (
          <span className="match-card-format">{match.formatLabel}</span>
        )}
      </div>

      <div className="match-card-team">
        <TeamAvatar
          name={match.homeTeamName}
          shortName={match.homeTeamShortName}
          logoUrl={match.homeTeamLogoUrl}
          size={32}
        />
        <div className="match-card-team-body">
          <span className="match-card-team-name">{match.homeTeamName}</span>
          {match.homeScoreText ? (
            <span className="match-card-team-score">{match.homeScoreText}</span>
          ) : null}
        </div>
      </div>

      <div className="match-card-team">
        <TeamAvatar
          name={match.awayTeamName}
          shortName={match.awayTeamShortName}
          logoUrl={match.awayTeamLogoUrl}
          size={32}
        />
        <div className="match-card-team-body">
          <span className="match-card-team-name">{match.awayTeamName}</span>
          {match.awayScoreText ? (
            <span className="match-card-team-score">{match.awayScoreText}</span>
          ) : null}
        </div>
      </div>

      <div className="match-card-footer">
        {badge && <span className={`badge ${badge.cls}`}>{badge.label}</span>}
        {match.statusLine && (
          <span
            className={`match-card-status${match.status === 'COMPLETED' ? ' match-card-status-result' : ''}`}
          >
            {match.statusLine}
          </span>
        )}
      </div>

      {(scoreLocked || canScore) && (
        <div className="match-card-actions" onClick={(e) => e.stopPropagation()}>
          {scoreLocked && (
            <Link to={viewScorePath(match.id)} className="btn btn-secondary btn-sm">
              View score
            </Link>
          )}
          {canScore && !scoreLocked && (
            <Link to={`/score/${match.id}`} className="btn btn-primary btn-sm">
              Score
            </Link>
          )}
        </div>
      )}
    </article>
  );
}
