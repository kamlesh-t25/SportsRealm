import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import Avatar from '../components/Avatar';
import TeamAvatar from '../components/TeamAvatar';
import { api } from '../api/client';
import { useApiToast } from '../hooks/useApiToast';
import PageLoader from '../components/PageLoader';

export default function TeamProfile() {
  const { id } = useParams();
  const { error: toastError } = useApiToast();
  const [team, setTeam] = useState(null);
  const [loadFailed, setLoadFailed] = useState(false);

  const load = () => {
    setLoadFailed(false);
    api
      .publicTeamProfile(id)
      .then(setTeam)
      .catch((e) => {
        setLoadFailed(true);
        toastError(e);
      });
  };

  useEffect(load, [id]);

  if (!team && !loadFailed) {
    return <PageLoader message="Loading team" />;
  }

  if (loadFailed && !team) {
    return (
      <div className="card">
        <p className="list-empty">Could not load team profile.</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={load}>
          Retry
        </button>
        <Link to="/teams" className="btn btn-secondary btn-sm" style={{ marginLeft: '0.5rem' }}>
          My teams
        </Link>
      </div>
    );
  }

  return (
    <div className="team-profile-page">
      <Link to="/matches" className="match-back-link">
        ← Back
      </Link>

      <section className="card team-profile-hero">
        <div className="team-profile-header">
          <TeamAvatar
            name={team.name}
            shortName={team.shortName}
            logoUrl={team.logoUrl}
            size={72}
          />
          <div>
            <h1 style={{ margin: '0 0 0.35rem' }}>{team.name}</h1>
            <div className="team-meta-row">
              <span className="badge badge-role">{team.shortName}</span>
              <span style={{ color: 'var(--text-muted)' }}>
                {team.memberCount} active member{team.memberCount === 1 ? '' : 's'}
              </span>
            </div>
          </div>
        </div>
      </section>

      <section className="card" style={{ marginTop: '1rem' }}>
        <h2 style={{ marginTop: 0, fontSize: '1.1rem' }}>Squad</h2>
        {team.members?.length ? (
          <ul className="team-profile-roster">
            {team.members.map((member) => (
              <li key={member.playerId ?? member.name} className="team-profile-roster-row">
                {member.playerId ? (
                  <Link to={`/players/${member.playerId}`} className="team-profile-member-link">
                    <Avatar name={member.name} photoUrl={member.avatarUrl} size={40} />
                    <div>
                      <strong>{member.name}</strong>
                      <div className="team-meta-row">
                        {member.primaryRoleLabel && (
                          <span className="badge badge-upcoming">{member.primaryRoleLabel}</span>
                        )}
                        {member.teamRole === 'CAPTAIN' && (
                          <span className="badge badge-role badge-captain">Captain</span>
                        )}
                      </div>
                    </div>
                  </Link>
                ) : (
                  <div className="team-profile-member-link">
                    <Avatar name={member.name} photoUrl={member.avatarUrl} size={40} />
                    <div>
                      <strong>{member.name}</strong>
                    </div>
                  </div>
                )}
              </li>
            ))}
          </ul>
        ) : (
          <p className="list-empty">No active members listed.</p>
        )}
      </section>
    </div>
  );
}
