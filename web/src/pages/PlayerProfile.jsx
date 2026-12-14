import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import Avatar from '../components/Avatar';
import PlayerRoleBadge from '../components/PlayerRoleBadge';
import {
  PlayerAwardsList,
  PlayerRecentFormSection,
  PlayerRoleForm,
  PlayerStatsGrid,
  PlayerTournamentStatsList,
  usePaginatedProfileData,
} from '../components/PlayerProfileSections';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useApiToast } from '../hooks/useApiToast';
import { usePlayerRoles } from '../utils/playerRoles';
import PageLoader from '../components/PageLoader';

export default function PlayerProfile() {
  const { id } = useParams();
  const { isAuthenticated } = useAuth();
  const { catalog } = usePlayerRoles();
  const { success, error: toastError } = useApiToast();
  const [profile, setProfile] = useState(null);
  const [loadFailed, setLoadFailed] = useState(false);
  const [tab, setTab] = useState('overview');
  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [roleForm, setRoleForm] = useState({
    primaryRole: '',
    battingHand: '',
    bowlingStyle: '',
  });

  const fetchAwards = useCallback(
    (page, size) =>
      isAuthenticated
        ? api.playerAwardsById(id, { page, size })
        : api.publicPlayerAwards(id, { page, size }),
    [id, isAuthenticated]
  );
  const fetchTournaments = useCallback(
    (page, size) =>
      isAuthenticated
        ? api.playerTournamentStats(id, { page, size })
        : api.publicPlayerTournamentStats(id, { page, size }),
    [id, isAuthenticated]
  );

  const awards = usePaginatedProfileData(fetchAwards, tab === 'awards');
  const tournaments = usePaginatedProfileData(fetchTournaments, tab === 'tournaments');
  const [recentForm, setRecentForm] = useState([]);
  const [recentLoading, setRecentLoading] = useState(false);
  const [recentFailed, setRecentFailed] = useState(false);

  const load = () => {
    setLoadFailed(false);
    const req = isAuthenticated ? api.playerProfile(id) : api.publicPlayerProfile(id);
    req
      .then((p) => {
        setProfile(p);
        setRoleForm({
          primaryRole: p.primaryRole || '',
          battingHand: p.battingHand || '',
          bowlingStyle: p.bowlingStyle || '',
        });
      })
      .catch((e) => {
        setLoadFailed(true);
        toastError(e);
      });
  };

  useEffect(load, [id, isAuthenticated]);

  function loadRecentForm() {
    if (!id) return;
    setRecentLoading(true);
    setRecentFailed(false);
    const req = isAuthenticated ? api.playerRecentForm(id) : api.publicPlayerRecentForm(id);
    req
      .then(setRecentForm)
      .catch(() => setRecentFailed(true))
      .finally(() => setRecentLoading(false));
  }

  useEffect(() => {
    if (tab !== 'recent') return;
    loadRecentForm();
  }, [tab, id, isAuthenticated]); // eslint-disable-line react-hooks/exhaustive-deps

  const saveRoles = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const updated = await api.updatePlayerProfile(id, {
        primaryRole: roleForm.primaryRole || '',
        battingHand: roleForm.battingHand || '',
        bowlingStyle: roleForm.bowlingStyle || '',
      });
      setProfile(updated);
      setEditing(false);
      success('Playing profile updated.');
    } catch (err) {
      toastError(err);
    } finally {
      setSaving(false);
    }
  };

  if (loadFailed && !profile) {
    return (
      <div className="card">
        <p className="list-empty">Could not load player profile.</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={load}>
          Retry
        </button>
        <Link to="/" className="btn btn-secondary" style={{ marginLeft: '0.5rem' }}>
          Back home
        </Link>
      </div>
    );
  }

  if (!profile) {
    return <PageLoader message="Loading player profile" />;
  }

  return (
    <>
      <div className="card profile-card player-profile-header player-profile-hero">
        <Avatar name={profile.name} photoUrl={profile.avatarUrl} size={96} />
        <div style={{ flex: 1 }}>
          <p className="player-profile-kicker">Player profile</p>
          <h1 style={{ margin: '0 0 0.35rem' }}>{profile.name}</h1>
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
        </div>
        {profile.canEdit ? (
          <button type="button" className="btn btn-secondary" onClick={() => setEditing((v) => !v)}>
            {editing ? 'Cancel' : 'Edit role'}
          </button>
        ) : null}
        {profile.canClaim ? (
          <button
            type="button"
            className="btn btn-primary"
            onClick={async () => {
              try {
                const updated = await api.claimPlayer(id);
                setProfile(updated);
                success('Profile linked to your account.');
              } catch (err) {
                toastError(err);
              }
            }}
          >
            Claim this profile
          </button>
        ) : null}
      </div>

      {editing && profile.canEdit ? (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3>Playing role</h3>
          <PlayerRoleForm
            roleForm={roleForm}
            setRoleForm={setRoleForm}
            catalog={catalog}
            onSubmit={saveRoles}
            saving={saving}
            onCancel={() => setEditing(false)}
          />
        </div>
      ) : null}

      <div className="tabs profile-tabs" style={{ marginTop: '1rem' }}>
        {['overview', 'recent', 'tournaments', 'awards'].map((t) => (
          <button
            key={t}
            type="button"
            className={tab === t ? 'active' : ''}
            onClick={() => setTab(t)}
          >
            {t === 'overview'
              ? 'Career stats'
              : t === 'recent'
                ? 'Recent form'
                : t === 'tournaments'
                  ? 'Tournaments'
                  : 'Awards'}
          </button>
        ))}
      </div>

      {tab === 'overview' && <PlayerStatsGrid stats={profile.stats} statsByBallType={profile.statsByBallType} />}

      {tab === 'recent' && (
        <PlayerRecentFormSection
          rows={recentForm}
          loading={recentLoading}
          failed={recentFailed}
          onRetry={loadRecentForm}
        />
      )}

      {tab === 'tournaments' && (
        <PlayerTournamentStatsList
          rows={tournaments.items}
          loading={tournaments.loading}
          failed={tournaments.failed}
          hasMore={tournaments.hasMore}
          loadMore={tournaments.loadMore}
          retry={tournaments.retry}
        />
      )}

      {tab === 'awards' && (
        <PlayerAwardsList
          awards={awards.items}
          loading={awards.loading}
          failed={awards.failed}
          hasMore={awards.hasMore}
          loadMore={awards.loadMore}
          retry={awards.retry}
        />
      )}
    </>
  );
}
