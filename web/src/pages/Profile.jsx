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
import { useAuth } from '../context/AuthContext';
import { api, setAuth, getToken } from '../api/client';
import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useApiToast } from '../hooks/useApiToast';
import { usePlayerRoles } from '../utils/playerRoles';
import PageLoader from '../components/PageLoader';

export default function Profile() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { catalog } = usePlayerRoles();
  const { success, error: toastError } = useApiToast();
  const [playerProfile, setPlayerProfile] = useState(null);
  const [recentForm, setRecentForm] = useState([]);
  const [recentLoading, setRecentLoading] = useState(false);
  const [recentFailed, setRecentFailed] = useState(false);
  const [tab, setTab] = useState('overview');
  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [editing, setEditing] = useState(false);
  const [editingAccount, setEditingAccount] = useState(false);
  const [saving, setSaving] = useState(false);
  const [roleForm, setRoleForm] = useState({
    primaryRole: '',
    battingHand: '',
    bowlingStyle: '',
  });
  const [accountForm, setAccountForm] = useState({ displayName: '', avatarUrl: '' });

  const fetchAwards = useCallback(
    (page, size) => api.playerAwards({ page, size }),
    []
  );
  const fetchTournaments = useCallback(
    (page, size) => api.tournamentStats({ page, size }),
    []
  );

  const awards = usePaginatedProfileData(fetchAwards, tab === 'awards');
  const tournaments = usePaginatedProfileData(fetchTournaments, tab === 'tournaments');

  function loadPlayer() {
    setLoading(true);
    setLoadFailed(false);
    api
      .playerMe()
      .then((p) => {
        setPlayerProfile(p);
        setRoleForm({
          primaryRole: p.primaryRole || '',
          battingHand: p.battingHand || '',
          bowlingStyle: p.bowlingStyle || '',
        });
        setAccountForm({
          displayName: user?.displayName || p.name || '',
          avatarUrl: user?.avatarUrl || p.avatarUrl || '',
        });
        if (p.canEdit && !p.primaryRole && !p.battingHand) {
          setEditing(true);
        }
      })
      .catch((e) => {
        setLoadFailed(true);
        toastError(e);
      })
      .finally(() => setLoading(false));
  }

  function loadRecentForm() {
    setRecentLoading(true);
    setRecentFailed(false);
    api
      .recentForm()
      .then(setRecentForm)
      .catch((e) => {
        setRecentFailed(true);
        toastError(e);
      })
      .finally(() => setRecentLoading(false));
  }

  useEffect(() => {
    loadPlayer();
  }, []);

  useEffect(() => {
    if (tab === 'recent' && recentForm.length === 0 && !recentLoading && !recentFailed) {
      loadRecentForm();
    }
  }, [tab]);

  async function saveRoles(e) {
    e.preventDefault();
    if (!playerProfile) return;
    setSaving(true);
    try {
      const updated = await api.updatePlayerProfile(playerProfile.id, {
        primaryRole: roleForm.primaryRole || null,
        battingHand: roleForm.battingHand || null,
        bowlingStyle: roleForm.bowlingStyle || null,
      });
      setPlayerProfile(updated);
      setEditing(false);
      success('Playing profile updated.');
    } catch (err) {
      toastError(err);
    } finally {
      setSaving(false);
    }
  }

  async function saveAccount(e) {
    e.preventDefault();
    setSaving(true);
    try {
      const updated = await api.updateProfile({
        displayName: accountForm.displayName,
        avatarUrl: accountForm.avatarUrl,
      });
      setAuth(getToken(), updated);
      window.dispatchEvent(new Event('sportrealm-auth-updated'));
      setEditingAccount(false);
      loadPlayer();
      success('Account details saved.');
    } catch (err) {
      toastError(err);
    } finally {
      setSaving(false);
    }
  }

  function handleLogout() {
    logout();
    navigate('/login');
  }

  const needsRoleSetup =
    playerProfile && !playerProfile.primaryRole && !playerProfile.battingHand;

  return (
    <>
      <div className="card profile-card player-profile-header player-profile-hero">
        <Avatar
          name={playerProfile?.name || user?.displayName}
          photoUrl={accountForm.avatarUrl || playerProfile?.avatarUrl || user?.avatarUrl}
          size={96}
        />
        <div style={{ flex: 1 }}>
          <p className="player-profile-kicker">My cricket profile</p>
          <h1 style={{ margin: '0 0 0.25rem' }}>{playerProfile?.name || user?.displayName}</h1>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>{user?.email}</p>
          {playerProfile ? (
            <div className="player-role-badges" style={{ marginTop: '0.5rem' }}>
              <PlayerRoleBadge
                role={playerProfile.primaryRole}
                label={playerProfile.primaryRoleLabel || 'Set your role'}
                bowlingStyle={playerProfile.bowlingStyle}
              />
              {playerProfile.battingHandLabel ? (
                <span className="badge badge-upcoming">{playerProfile.battingHandLabel}</span>
              ) : null}
              {playerProfile.bowlingStyleLabel ? (
                <span className="badge badge-upcoming">{playerProfile.bowlingStyleLabel}</span>
              ) : null}
            </div>
          ) : null}
        </div>
        <div className="profile-header-actions">
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setEditingAccount((v) => !v)}
          >
            {editingAccount ? 'Cancel' : 'Edit name & photo'}
          </button>
          {playerProfile?.canEdit ? (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setEditing((v) => !v)}
            >
              {editing ? 'Cancel' : 'Edit playing role'}
            </button>
          ) : null}
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleLogout}>
            Sign out
          </button>
        </div>
      </div>

      {editingAccount ? (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3>Display name & photo</h3>
          <form onSubmit={saveAccount}>
            <div className="field">
              <label>Display name</label>
              <input
                value={accountForm.displayName}
                onChange={(e) => setAccountForm({ ...accountForm, displayName: e.target.value })}
                required
              />
            </div>
            <div className="field">
              <label>Photo URL (optional)</label>
              <input
                value={accountForm.avatarUrl}
                onChange={(e) => setAccountForm({ ...accountForm, avatarUrl: e.target.value })}
                placeholder="https://…"
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving…' : 'Save profile'}
            </button>
          </form>
        </div>
      ) : null}

      {loading ? (
        <PageLoader message="Loading your profile" variant="inline" />
      ) : loadFailed && !playerProfile ? (
        <div className="card" style={{ marginTop: '1rem' }}>
          <p className="list-empty">Could not load your profile.</p>
          <button type="button" className="btn btn-secondary btn-sm" onClick={loadPlayer}>
            Retry
          </button>
        </div>
      ) : playerProfile ? (
        <>
          {needsRoleSetup && !editing ? (
            <div className="card profile-hint" style={{ marginTop: '1rem' }}>
              <p style={{ margin: 0 }}>
                Complete your playing profile — pick your role, batting hand, and bowling style.
              </p>
              <button
                type="button"
                className="btn btn-primary btn-sm"
                style={{ marginTop: '0.75rem' }}
                onClick={() => setEditing(true)}
              >
                Set up now
              </button>
            </div>
          ) : null}

          {editing ? (
            <div className="card" style={{ marginTop: '1rem' }}>
              <h3>Playing role & style</h3>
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

          {tab === 'overview' && <PlayerStatsGrid stats={playerProfile.stats} />}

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
      ) : null}
    </>
  );
}
