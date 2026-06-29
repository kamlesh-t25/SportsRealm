import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Avatar from './Avatar';
import Modal from './Modal';
import PlayerRoleBadge from './PlayerRoleBadge';
import {
  PlayerAwardsList,
  PlayerRecentFormSection,
  PlayerStatsGrid,
  PlayerTournamentStatsList,
  usePaginatedProfileData,
} from './PlayerProfileSections';
import PageLoader from './PageLoader';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';

function profileFetchers(playerId, isAuthenticated) {
  return {
    loadProfile: () =>
      isAuthenticated ? api.playerProfile(playerId) : api.publicPlayerProfile(playerId),
    fetchAwards: (page, size) =>
      isAuthenticated
        ? api.playerAwardsById(playerId, { page, size })
        : api.publicPlayerAwards(playerId, { page, size }),
    fetchTournaments: (page, size) =>
      isAuthenticated
        ? api.playerTournamentStats(playerId, { page, size })
        : api.publicPlayerTournamentStats(playerId, { page, size }),
    loadRecentForm: () =>
      isAuthenticated
        ? api.playerRecentForm(playerId)
        : api.publicPlayerRecentForm(playerId),
  };
}

export default function PlayerProfileModal({ playerId, open, onClose }) {
  const { isAuthenticated } = useAuth();
  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(false);
  const [loadFailed, setLoadFailed] = useState(false);
  const [tab, setTab] = useState('overview');
  const [recentForm, setRecentForm] = useState([]);
  const [recentLoading, setRecentLoading] = useState(false);
  const [recentFailed, setRecentFailed] = useState(false);
  const [recentReloadKey, setRecentReloadKey] = useState(0);

  const fetchAwards = useCallback(
    (page, size) => {
      if (!playerId) return Promise.resolve({ items: [], totalPages: 0 });
      const { fetchAwards: fn } = profileFetchers(playerId, isAuthenticated);
      return fn(page, size);
    },
    [playerId, isAuthenticated]
  );

  const fetchTournaments = useCallback(
    (page, size) => {
      if (!playerId) return Promise.resolve({ items: [], totalPages: 0 });
      const { fetchTournaments: fn } = profileFetchers(playerId, isAuthenticated);
      return fn(page, size);
    },
    [playerId, isAuthenticated]
  );

  const awards = usePaginatedProfileData(fetchAwards, open && tab === 'awards');
  const tournaments = usePaginatedProfileData(fetchTournaments, open && tab === 'tournaments');

  useEffect(() => {
    if (!open || !playerId) return;
    setTab('overview');
    setProfile(null);
    setRecentForm([]);
    setRecentFailed(false);
    setLoadFailed(false);
    setLoading(true);

    const { loadProfile } = profileFetchers(playerId, isAuthenticated);
    loadProfile()
      .then(setProfile)
      .catch(() => setLoadFailed(true))
      .finally(() => setLoading(false));
  }, [open, playerId, isAuthenticated]);

  useEffect(() => {
    if (!open || !playerId || tab !== 'recent') return;

    setRecentLoading(true);
    setRecentFailed(false);
    const { loadRecentForm } = profileFetchers(playerId, isAuthenticated);
    loadRecentForm()
      .then(setRecentForm)
      .catch(() => setRecentFailed(true))
      .finally(() => setRecentLoading(false));
  }, [open, playerId, tab, isAuthenticated, recentReloadKey]);

  const title = profile?.name || 'Player profile';

  return (
    <Modal
      open={open}
      title={title}
      onClose={onClose}
      panelClassName="modal-panel modal-panel--profile"
      headerActions={
        profile?.id ? (
          <Link to={`/players/${profile.id}`} className="btn btn-secondary btn-sm" onClick={onClose}>
            Full page
          </Link>
        ) : null
      }
    >
      {loading ? (
        <PageLoader message="Loading profile" variant="inline" />
      ) : loadFailed ? (
        <p className="list-empty">Could not load this player&apos;s profile.</p>
      ) : profile ? (
        <div className="player-profile-modal">
          <div className="player-profile-modal-header">
            <Avatar name={profile.name} photoUrl={profile.avatarUrl} size={72} />
            <div className="player-profile-modal-meta">
              <div className="player-role-badges">
                <PlayerRoleBadge
                  role={profile.primaryRole}
                  label={profile.primaryRoleLabel || 'Role not set'}
                  bowlingStyle={profile.bowlingStyle}
                />
                {profile.battingHandLabel ? (
                  <span className="badge badge-upcoming">{profile.battingHandLabel}</span>
                ) : null}
                {profile.bowlingStyleLabel ? (
                  <span className="badge badge-upcoming">{profile.bowlingStyleLabel}</span>
                ) : null}
              </div>
              {profile.linkedEmail ? (
                <p className="field-hint" style={{ margin: '0.35rem 0 0' }}>
                  {profile.linkedEmail}
                </p>
              ) : null}
            </div>
          </div>

          <div className="tabs profile-tabs player-profile-modal-tabs">
            {['overview', 'recent', 'tournaments', 'awards'].map((t) => (
              <button
                key={t}
                type="button"
                className={tab === t ? 'active' : ''}
                onClick={() => setTab(t)}
              >
                {t === 'overview'
                  ? 'Stats'
                  : t === 'recent'
                    ? 'Recent'
                    : t === 'tournaments'
                      ? 'Tournaments'
                      : 'Awards'}
              </button>
            ))}
          </div>

          {tab === 'overview' && (
            <div className="player-profile-modal-section">
              <PlayerStatsGrid stats={profile.stats} />
            </div>
          )}

          {tab === 'recent' && (
            <div className="player-profile-modal-section">
              <PlayerRecentFormSection
                rows={recentForm}
                loading={recentLoading}
                failed={recentFailed}
                onRetry={() => {
                  setRecentForm([]);
                  setRecentReloadKey((k) => k + 1);
                }}
              />
            </div>
          )}

          {tab === 'tournaments' && (
            <div className="player-profile-modal-section">
              <PlayerTournamentStatsList
                rows={tournaments.items}
                loading={tournaments.loading}
                failed={tournaments.failed}
                hasMore={tournaments.hasMore}
                loadMore={tournaments.loadMore}
                retry={tournaments.retry}
              />
            </div>
          )}

          {tab === 'awards' && (
            <div className="player-profile-modal-section">
              <PlayerAwardsList
                awards={awards.items}
                loading={awards.loading}
                failed={awards.failed}
                hasMore={awards.hasMore}
                loadMore={awards.loadMore}
                retry={awards.retry}
              />
            </div>
          )}
        </div>
      ) : null}
    </Modal>
  );
}

export function usePlayerProfileModal() {
  const [playerId, setPlayerId] = useState(null);
  return {
    playerId,
    open: playerId != null,
    openPlayer: (id) => setPlayerId(id),
    closePlayer: () => setPlayerId(null),
  };
}
