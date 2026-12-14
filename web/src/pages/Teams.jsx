import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import Avatar, { UserRow } from '../components/Avatar';
import { IconActionButton } from '../components/ActionIcons';
import Modal from '../components/Modal';
import PlayerProfileModal, { usePlayerProfileModal } from '../components/PlayerProfileModal';
import ConfirmDialog from '../components/ConfirmDialog';
import Pagination from '../components/Pagination';
import TeamAvatar from '../components/TeamAvatar';
import { deriveShortName } from '../utils/team';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useApiToast } from '../hooks/useApiToast';
import PageLoader from '../components/PageLoader';

const PAGE_SIZE = 6;
const MODAL_PAGE_SIZE = 8;

const emptyPage = { items: [], page: 0, totalPages: 1, total: 0 };

export default function Teams() {
  const { user } = useAuth();
  const { success, error: toastError } = useApiToast();
  const [ownedPage, setOwnedPage] = useState({ items: [], page: 0, totalPages: 1, total: 0 });
  const [joinedPage, setJoinedPage] = useState({ items: [], page: 0, totalPages: 1, total: 0 });
  const [panel, setPanel] = useState(null);
  const [form, setForm] = useState({ name: '', shortName: '', logoUrl: '' });
  const [joinQuery, setJoinQuery] = useState('');
  const [joinPage, setJoinPage] = useState(emptyPage);
  const [myPendingTeams, setMyPendingTeams] = useState([]);
  const [loading, setLoading] = useState(false);
  const [detailTeam, setDetailTeam] = useState(null);
  const [detailTab, setDetailTab] = useState('roster');
  const [editOpen, setEditOpen] = useState(false);
  const [editForm, setEditForm] = useState({ name: '', shortName: '', logoUrl: '' });
  const [editSaving, setEditSaving] = useState(false);
  const [deleteSaving, setDeleteSaving] = useState(false);
  const [deleteConfirmOpen, setDeleteConfirmOpen] = useState(false);
  const [rosterPage, setRosterPage] = useState(emptyPage);
  const [rosterLoading, setRosterLoading] = useState(false);
  const [playerSearch, setPlayerSearch] = useState('');
  const [playerPage, setPlayerPage] = useState(emptyPage);
  const [requestSearch, setRequestSearch] = useState('');
  const [requestPage, setRequestPage] = useState(emptyPage);
  const [addingPlayer, setAddingPlayer] = useState(false);
  const [approvingId, setApprovingId] = useState(null);
  const [rejectingId, setRejectingId] = useState(null);
  const playerProfile = usePlayerProfileModal();

  async function loadOwned(page = 0) {
    const data = await api.myTeamsSection('owned', page, PAGE_SIZE);
    setOwnedPage(data);
    return data;
  }

  async function loadJoined(page = 0) {
    const data = await api.myTeamsSection('joined', page, PAGE_SIZE);
    setJoinedPage(data);
    return data;
  }

  async function loadMyPendingTeams() {
    try {
      const teams = await api.myTeams();
      setMyPendingTeams(teams.filter((t) => t.myStatus === 'PENDING' && !t.isCaptain));
    } catch {
      setMyPendingTeams([]);
    }
  }

  useEffect(() => {
    loadOwned(0).catch((e) => toastError(e));
    loadJoined(0).catch((e) => toastError(e));
    loadMyPendingTeams();
  }, []);

  useEffect(() => {
    if (joinQuery.trim().length < 2) {
      setJoinPage(emptyPage);
      return;
    }
    const timer = setTimeout(() => {
      api
        .searchTeamsPaged(joinQuery.trim(), joinPage.page, PAGE_SIZE)
        .then(setJoinPage)
        .catch(() => setJoinPage(emptyPage));
    }, 300);
    return () => clearTimeout(timer);
  }, [joinQuery, joinPage.page]);

  useEffect(() => {
    if (!detailTeam?.isCaptain) return;
    api
      .teamMembersPaged(detailTeam.id, { status: 'PENDING', page: 0, size: 1 })
      .then((data) =>
        setRequestPage((prev) => ({
          ...prev,
          total: data.total,
          totalPages: data.totalPages,
        }))
      )
      .catch(() => {});
  }, [detailTeam?.id, detailTeam?.isCaptain]);

  useEffect(() => {
    if (!detailTeam?.id) return;
    if (detailTab !== 'roster') return;
    setRosterLoading(true);
    const timer = setTimeout(() => {
      api
        .teamMembersPaged(detailTeam.id, {
          status: 'ACTIVE',
          page: rosterPage.page,
          size: MODAL_PAGE_SIZE,
        })
        .then(setRosterPage)
        .catch(() => setRosterPage(emptyPage))
        .finally(() => setRosterLoading(false));
    }, 0);
    return () => clearTimeout(timer);
  }, [detailTeam?.id, detailTab, rosterPage.page]);

  useEffect(() => {
    if (!detailTeam?.isCaptain || detailTab !== 'add') return;
    if (playerSearch.trim().length < 2) {
      setPlayerPage(emptyPage);
      return;
    }
    const timer = setTimeout(() => {
      api
        .searchUsersForInvitePaged(playerSearch.trim(), playerPage.page, MODAL_PAGE_SIZE)
        .then(setPlayerPage)
        .catch(() => setPlayerPage(emptyPage));
    }, 300);
    return () => clearTimeout(timer);
  }, [detailTeam, detailTab, playerSearch, playerPage.page]);

  useEffect(() => {
    if (!detailTeam?.isCaptain || detailTab !== 'requests') return;
    const timer = setTimeout(() => {
      api
        .teamMembersPaged(detailTeam.id, {
          status: 'PENDING',
          q: requestSearch.trim(),
          page: requestPage.page,
          size: MODAL_PAGE_SIZE,
        })
        .then(setRequestPage)
        .catch(() => setRequestPage(emptyPage));
    }, 300);
    return () => clearTimeout(timer);
  }, [detailTeam, detailTab, requestSearch, requestPage.page]);

  async function refreshAfterMembershipChange(teamId) {
    await Promise.all([loadOwned(ownedPage.page), loadJoined(joinedPage.page), loadMyPendingTeams()]);
    if (detailTeam?.id === teamId) {
      const refreshedOwned = await api.myTeamsSection('owned', ownedPage.page, PAGE_SIZE);
      const updated = refreshedOwned.items.find((t) => t.id === teamId);
      if (updated) setDetailTeam(updated);
      if (detailTab === 'roster') {
        const roster = await api.teamMembersPaged(teamId, {
          status: 'ACTIVE',
          page: rosterPage.page,
          size: MODAL_PAGE_SIZE,
        });
        setRosterPage(roster);
      }
      if (detailTab === 'requests') {
        const pending = await api.teamMembersPaged(teamId, {
          status: 'PENDING',
          q: requestSearch.trim(),
          page: requestPage.page,
          size: MODAL_PAGE_SIZE,
        });
        setRequestPage(pending);
      }
    }
  }

  async function onSubmitCreate(e) {
    e.preventDefault();
    setLoading(true);
    try {
      await api.createTeam({
        name: form.name,
        shortName: form.shortName || deriveShortName(form.name),
        logoUrl: form.logoUrl || undefined,
      });
      setForm({ name: '', shortName: '', logoUrl: '' });
      setPanel(null);
      await loadOwned(0);
      success('Team created.');
    } catch (err) {
      toastError(err);
    } finally {
      setLoading(false);
    }
  }

  function onTeamNameChange(name) {
    setForm((prev) => ({
      ...prev,
      name,
      shortName: prev.shortName || (name.trim() ? deriveShortName(name) : ''),
    }));
  }

  function onEditNameChange(name) {
    setEditForm((prev) => ({
      ...prev,
      name,
      shortName: prev.shortName || (name.trim() ? deriveShortName(name) : ''),
    }));
  }

  async function saveTeamEdit(e) {
    e.preventDefault();
    if (!detailTeam?.isCaptain) return;
    setEditSaving(true);
    try {
      const updated = await api.updateTeam(detailTeam.id, {
        name: editForm.name.trim(),
        shortName: editForm.shortName.trim() || undefined,
        logoUrl: editForm.logoUrl.trim() || '',
      });
      setDetailTeam(updated);
      setEditOpen(false);
      await loadOwned(ownedPage.page);
      success('Team updated.');
    } catch (err) {
      toastError(err);
    } finally {
      setEditSaving(false);
    }
  }

  function requestDeleteTeam() {
    if (!detailTeam?.isCaptain) return;
    setDeleteConfirmOpen(true);
  }

  async function confirmDeleteTeam() {
    if (!detailTeam?.isCaptain) return;
    const teamName = detailTeam.name;
    setDeleteSaving(true);
    try {
      await api.deleteTeam(detailTeam.id);
      setDeleteConfirmOpen(false);
      closeTeamDetail();
      await Promise.all([
        loadOwned(ownedPage.page),
        loadJoined(joinedPage.page),
        loadMyPendingTeams(),
      ]);
      success(`${teamName} removed from My Teams.`);
    } catch (err) {
      toastError(err, 'Could not delete team.');
    } finally {
      setDeleteSaving(false);
    }
  }

  async function joinTeam(team) {
    try {
      await api.joinTeam(team.id);
      setPanel(null);
      setJoinQuery('');
      setJoinPage(emptyPage);
      await loadJoined(0);
      await loadMyPendingTeams();
      success('Join request sent to the captain.');
    } catch (err) {
      toastError(err);
    }
  }

  async function approve(teamId, userId) {
    setApprovingId(userId);
    try {
      await api.approveTeamMember(teamId, userId);
      await refreshAfterMembershipChange(teamId);
      success('Member approved.');
    } catch (err) {
      toastError(err);
    } finally {
      setApprovingId(null);
    }
  }

  async function rejectRequest(teamId, userId) {
    setRejectingId(userId);
    try {
      await api.rejectTeamMember(teamId, userId);
      await refreshAfterMembershipChange(teamId);
      success('Join request rejected.');
    } catch (err) {
      toastError(err);
    } finally {
      setRejectingId(null);
    }
  }

  async function addPlayerToTeam(email) {
    if (!detailTeam?.isCaptain || !email) return;
    setAddingPlayer(true);
    try {
      await api.addTeamMember(detailTeam.id, email);
      setPlayerSearch('');
      setPlayerPage(emptyPage);
      setDetailTab('roster');
      setRosterPage(emptyPage);
      await refreshAfterMembershipChange(detailTeam.id);
      success('Player added to the team.');
    } catch (err) {
      toastError(err);
    } finally {
      setAddingPlayer(false);
    }
  }

  function openTeamDetail(team) {
    setDetailTeam(team);
    setDetailTab('roster');
    setEditOpen(false);
    setPlayerSearch('');
    setPlayerPage(emptyPage);
    setRequestSearch('');
    setRequestPage(emptyPage);
    setRosterPage(emptyPage);
    setEditForm({
      name: team.name,
      shortName: team.shortName || '',
      logoUrl: team.logoUrl || '',
    });
  }

  function closeTeamDetail() {
    setDetailTeam(null);
    setEditOpen(false);
    setDeleteConfirmOpen(false);
    setDetailTab('roster');
    setPlayerSearch('');
    setPlayerPage(emptyPage);
    setRequestSearch('');
    setRequestPage(emptyPage);
    setRosterPage(emptyPage);
  }

  function renderTeamSummary(team) {
    return (
      <>
        <TeamAvatar name={team.name} shortName={team.shortName} logoUrl={team.logoUrl} size={44} />
        <div style={{ flex: 1, minWidth: 0 }}>
          <strong>{team.name}</strong>
          <div className="team-meta-row">
            <span className="badge badge-role">{team.shortName}</span>
            {team.isCaptain && <span className="badge badge-role badge-captain">Captain</span>}
            <span style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>
              {team.memberCount} members
            </span>
          </div>
        </div>
      </>
    );
  }

  function joinLabel(team) {
    if (team.myStatus === 'ACTIVE') return 'Joined';
    if (team.myStatus === 'PENDING') return 'Request sent';
    return 'Request to join';
  }

  function formatRequestTime(value) {
    if (value == null || value === '') return '';
    const ms = typeof value === 'number' ? value * 1000 : Date.parse(value);
    if (Number.isNaN(ms)) return '';
    return new Date(ms).toLocaleString(undefined, {
      month: 'short',
      day: 'numeric',
      hour: 'numeric',
      minute: '2-digit',
    });
  }

  return (
    <>
      <div className="page-header">
        <div>
          <h1 style={{ marginBottom: '0.25rem' }}>My teams</h1>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            Create a team, add players by search, or approve join requests from other players.
          </p>
        </div>
        <div className="page-header-actions">
          <button type="button" className="btn btn-secondary" onClick={() => setPanel('create')}>
            Create team
          </button>
          <button type="button" className="btn btn-secondary" onClick={() => setPanel('join')}>
            Join a team
          </button>
        </div>
      </div>

      <Modal open={panel === 'create'} title="Create a team" onClose={() => setPanel(null)}>
        <form onSubmit={onSubmitCreate}>
          <div className="form-row">
            <div className="field">
              <label>Team name</label>
              <input
                value={form.name}
                onChange={(e) => onTeamNameChange(e.target.value)}
                required
              />
              <span className="field-hint">
                Unique across SportRealm. Players request to join; you approve or add them directly.
              </span>
            </div>
            <div className="field">
              <label>Short name (optional)</label>
              <input
                maxLength={10}
                value={form.shortName}
                onChange={(e) => setForm({ ...form, shortName: e.target.value.toUpperCase() })}
                placeholder="Auto from name, e.g. MI"
              />
            </div>
          </div>
          <div className="field">
            <label>Team logo URL (optional)</label>
            <input
              value={form.logoUrl}
              onChange={(e) => setForm({ ...form, logoUrl: e.target.value })}
              placeholder="https://…"
            />
            <span className="field-hint">Paste an image URL for your team badge</span>
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setPanel(null)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={loading}>
              {loading ? 'Creating…' : 'Create team'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal open={panel === 'join'} title="Request to join a team" onClose={() => setPanel(null)}>
        <div className="field">
          <label>Search by team name</label>
          <input
            value={joinQuery}
            onChange={(e) => {
              setJoinQuery(e.target.value);
              setJoinPage((p) => ({ ...p, page: 0 }));
            }}
            placeholder="Type at least 2 characters…"
            autoFocus
          />
        </div>
        {joinPage.items.map((t) => (
          <UserRow key={t.id} name={t.name} subtitle={`${t.shortName} · ${t.memberCount} members`}>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled={!!t.myStatus || t.createdByUserId === user?.id}
              onClick={() => joinTeam(t)}
            >
              {t.createdByUserId === user?.id ? 'Your team' : joinLabel(t)}
            </button>
          </UserRow>
        ))}
        {joinQuery.trim().length >= 2 && joinPage.total === 0 && (
          <p className="list-empty">No teams found.</p>
        )}
        <Pagination
          page={joinPage.page}
          totalPages={joinPage.totalPages}
          total={joinPage.total}
          onPageChange={(p) => setJoinPage((prev) => ({ ...prev, page: p }))}
        />
      </Modal>

      <Modal
        open={!!detailTeam}
        title={detailTeam ? detailTeam.name : 'Team'}
        onClose={closeTeamDetail}
        headerActions={
          detailTeam?.isCaptain ? (
            <div className="icon-action-group">
              <IconActionButton
                action="edit"
                label="Edit team"
                onClick={() => setEditOpen((v) => !v)}
                disabled={deleteSaving}
              />
              <IconActionButton
                action="delete"
                label="Delete team"
                danger
                onClick={requestDeleteTeam}
                disabled={deleteSaving || editSaving}
              />
            </div>
          ) : null
        }
      >
        {detailTeam && (
          <>
            <div className="team-roster-meta">
              <TeamAvatar
                name={detailTeam.name}
                shortName={detailTeam.shortName}
                logoUrl={detailTeam.logoUrl}
                size={36}
              />
              <span className="badge badge-role">{detailTeam.shortName}</span>
              <span>{detailTeam.memberCount} active members</span>
            </div>

            {editOpen && detailTeam.isCaptain && (
              <form className="card team-edit-panel" onSubmit={saveTeamEdit}>
                <h4 style={{ marginTop: 0 }}>Edit team</h4>
                <div className="field">
                  <label>Team name</label>
                  <input
                    value={editForm.name}
                    onChange={(e) => onEditNameChange(e.target.value)}
                    required
                  />
                  <span className="field-hint">Must be unique across SportRealm</span>
                </div>
                <div className="field">
                  <label>Short name</label>
                  <input
                    maxLength={10}
                    value={editForm.shortName}
                    onChange={(e) =>
                      setEditForm({ ...editForm, shortName: e.target.value.toUpperCase() })
                    }
                  />
                </div>
                <div className="field">
                  <label>Logo URL</label>
                  <input
                    type="url"
                    value={editForm.logoUrl}
                    onChange={(e) => setEditForm({ ...editForm, logoUrl: e.target.value })}
                    placeholder="https://…"
                  />
                </div>
                <div className="form-actions">
                  <button type="button" className="btn btn-secondary btn-sm" onClick={() => setEditOpen(false)}>
                    Cancel
                  </button>
                  <button type="submit" className="btn btn-primary btn-sm" disabled={editSaving}>
                    {editSaving ? 'Saving…' : 'Save changes'}
                  </button>
                </div>
              </form>
            )}

            {detailTeam.isCaptain && (
              <div className="tab-row" style={{ marginBottom: '1rem' }}>
                <button
                  type="button"
                  className={`tab ${detailTab === 'roster' ? 'active' : ''}`}
                  onClick={() => setDetailTab('roster')}
                >
                  Roster
                </button>
                <button
                  type="button"
                  className={`tab ${detailTab === 'add' ? 'active' : ''}`}
                  onClick={() => setDetailTab('add')}
                >
                  Add player
                </button>
                <button
                  type="button"
                  className={`tab ${detailTab === 'requests' ? 'active' : ''}`}
                  onClick={() => setDetailTab('requests')}
                >
                  Requests
                  {requestPage.total > 0 ? ` (${requestPage.total})` : ''}
                </button>
              </div>
            )}
          </>
        )}

        {detailTab === 'add' && detailTeam?.isCaptain ? (
          <>
            <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
              Search SportRealm accounts by name or email and add them directly to your roster.
            </p>
            <div className="field">
              <label>Search players</label>
              <input
                value={playerSearch}
                onChange={(e) => {
                  setPlayerSearch(e.target.value);
                  setPlayerPage((p) => ({ ...p, page: 0 }));
                }}
                placeholder="Type at least 2 characters…"
                autoFocus
              />
            </div>
            {(playerPage.items ?? []).map((u) => (
              <UserRow
                key={u.id}
                name={u.displayName || u.email}
                photoUrl={u.avatarUrl}
                primaryRole={u.primaryRole}
                primaryRoleLabel={u.primaryRoleLabel}
                bowlingStyle={u.bowlingStyle}
                subtitle={u.email}
              >
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  disabled={addingPlayer}
                  onClick={() => addPlayerToTeam(u.email)}
                >
                  Add to team
                </button>
              </UserRow>
            ))}
            {playerSearch.trim().length >= 2 && playerPage.total === 0 && (
              <p className="list-empty">No matching accounts.</p>
            )}
            <Pagination
              page={playerPage.page}
              totalPages={playerPage.totalPages}
              total={playerPage.total}
              onPageChange={(p) => setPlayerPage((prev) => ({ ...prev, page: p }))}
            />
          </>
        ) : detailTab === 'requests' && detailTeam?.isCaptain ? (
          <>
            <div className="field">
              <label>Search by name or email</label>
              <input
                value={requestSearch}
                onChange={(e) => {
                  setRequestSearch(e.target.value);
                  setRequestPage((p) => ({ ...p, page: 0 }));
                }}
                placeholder="Filter join requests…"
              />
            </div>
            {requestPage.items?.length === 0 ? (
              <p className="list-empty">No pending join requests.</p>
            ) : (
              (requestPage.items ?? []).map((m) => (
                <UserRow
                  key={m.userId}
                  name={m.displayName || m.email || 'Player'}
                  photoUrl={m.avatarUrl}
                  primaryRole={m.primaryRole}
                  primaryRoleLabel={m.primaryRoleLabel}
                  bowlingStyle={m.bowlingStyle}
                  subtitle={formatRequestTime(m.requestedAt)}
                >
                  <div className="join-request-actions">
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      disabled={approvingId === m.userId || rejectingId === m.userId}
                      onClick={() => approve(detailTeam.id, m.userId)}
                    >
                      {approvingId === m.userId ? 'Approving…' : 'Approve'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={approvingId === m.userId || rejectingId === m.userId}
                      onClick={() => rejectRequest(detailTeam.id, m.userId)}
                    >
                      {rejectingId === m.userId ? 'Declining…' : 'Decline'}
                    </button>
                  </div>
                </UserRow>
              ))
            )}
            <Pagination
              page={requestPage.page}
              totalPages={requestPage.totalPages}
              total={requestPage.total}
              onPageChange={(p) => setRequestPage((prev) => ({ ...prev, page: p }))}
            />
          </>
        ) : rosterLoading ? (
          <PageLoader message="Loading roster" variant="compact" />
        ) : rosterPage.total === 0 ? (
          <p className="list-empty">No active members yet. Add players or approve join requests.</p>
        ) : (
          <>
            {(rosterPage.items ?? []).map((m) => (
              <UserRow
                key={m.userId}
                name={m.displayName || 'Player'}
                photoUrl={m.avatarUrl}
                teamRole={m.role}
                primaryRole={m.primaryRole}
                primaryRoleLabel={m.primaryRoleLabel}
                bowlingStyle={m.bowlingStyle}
                onClick={m.playerId ? () => playerProfile.openPlayer(m.playerId) : undefined}
              />
            ))}
            <Pagination
              page={rosterPage.page}
              totalPages={rosterPage.totalPages}
              total={rosterPage.total}
              onPageChange={(p) => setRosterPage((prev) => ({ ...prev, page: p }))}
            />
          </>
        )}
      </Modal>

      <div className="card" style={{ marginTop: '1rem' }}>
        <h3>Teams you captain</h3>
        {ownedPage.total === 0 ? (
          <p className="list-empty">
            You don&apos;t captain any teams yet.{' '}
            <button type="button" className="link-btn" onClick={() => setPanel('create')}>
              Create one
            </button>
          </p>
        ) : (
          ownedPage.items.map((t) => (
            <button
              key={t.id}
              type="button"
              className="team-card-open"
              onClick={() => openTeamDetail(t)}
            >
              <div className="profile-team-row">{renderTeamSummary(t)}</div>
            </button>
          ))
        )}
        <Pagination
          page={ownedPage.page}
          totalPages={ownedPage.totalPages}
          total={ownedPage.total}
          onPageChange={(p) => loadOwned(p).catch((e) => toastError(e))}
        />
      </div>

      <div className="card" style={{ marginTop: '1rem' }}>
        <h3>Teams you&apos;ve joined</h3>
        {joinedPage.total === 0 ? (
          <p className="list-empty">
            You haven&apos;t joined any teams yet.{' '}
            <button type="button" className="link-btn" onClick={() => setPanel('join')}>
              Search and join
            </button>
          </p>
        ) : (
          joinedPage.items.map((t) => (
            <button
              key={t.id}
              type="button"
              className="team-card-open"
              onClick={() => openTeamDetail(t)}
            >
              <div className="profile-team-row">{renderTeamSummary(t)}</div>
            </button>
          ))
        )}
        <Pagination
          page={joinedPage.page}
          totalPages={joinedPage.totalPages}
          total={joinedPage.total}
          onPageChange={(p) => loadJoined(p).catch((e) => toastError(e))}
        />
      </div>

      {myPendingTeams.length > 0 && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h3>Awaiting captain approval</h3>
          <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
            You requested to join these teams. The captain will approve or decline.
          </p>
          {myPendingTeams.map((t) => (
            <div key={t.id} className="profile-team-row">
              <TeamAvatar name={t.name} shortName={t.shortName} logoUrl={t.logoUrl} size={40} />
              <strong>{t.name}</strong>
              <span className="badge badge-upcoming">Request sent</span>
            </div>
          ))}
        </div>
      )}

      <p style={{ marginTop: '1rem', color: 'var(--text-muted)', fontSize: '0.9rem' }}>
        <Link to="/profile" style={{ color: 'var(--accent)' }}>
          View your profile
        </Link>{' '}
        ·{' '}
        <Link to="/admin" style={{ color: 'var(--accent)' }}>
          Create tournament
        </Link>
      </p>

      <PlayerProfileModal
        playerId={playerProfile.playerId}
        open={playerProfile.open}
        onClose={playerProfile.closePlayer}
      />

      <ConfirmDialog
        open={deleteConfirmOpen}
        title="Delete team?"
        message={`Remove ${detailTeam?.name || 'this team'} from My Teams? Match history, player stats, and tournament records for this team will be kept.`}
        confirmLabel="Delete team"
        cancelLabel="Keep team"
        onConfirm={confirmDeleteTeam}
        onCancel={() => !deleteSaving && setDeleteConfirmOpen(false)}
        loading={deleteSaving}
      />
    </>
  );
}

function TeamSearchPanel({ tournamentId, registeredTeams, onRegistered, onRemoved, onError, canRemove = true }) {
  const { success, error: toastError } = useApiToast();
  const notifyError = onError ?? toastError;
  const [query, setQuery] = useState('');
  const [searchPage, setSearchPage] = useState(0);
  const [pageData, setPageData] = useState({ items: [], page: 0, totalPages: 1, total: 0 });
  const [searching, setSearching] = useState(false);
  const [adding, setAdding] = useState(false);
  const [selectedTeams, setSelectedTeams] = useState(() => new Map());
  const [removeConfirmOpen, setRemoveConfirmOpen] = useState(false);
  const [teamToRemove, setTeamToRemove] = useState(null);
  const [removeSaving, setRemoveSaving] = useState(false);
  const SEARCH_PAGE_SIZE = 20;

  function regTeamId(team) {
    return team?.teamId ?? team?.id;
  }

  const registeredIds = useMemo(
    () => new Set(registeredTeams.map((t) => regTeamId(t))),
    [registeredTeams]
  );

  const addableResults = useMemo(
    () => pageData.items.filter((t) => !registeredIds.has(t.id)),
    [pageData.items, registeredIds]
  );

  useEffect(() => {
    if (query.trim().length < 2 || tournamentId == null) {
      setPageData({ items: [], page: 0, totalPages: 1, total: 0 });
      return undefined;
    }
    const timer = setTimeout(() => {
      setSearching(true);
      api
        .searchTeamsPaged(query.trim(), searchPage, SEARCH_PAGE_SIZE, tournamentId)
        .then(setPageData)
        .catch((e) => notifyError(e))
        .finally(() => setSearching(false));
    }, 300);
    return () => clearTimeout(timer);
  }, [query, searchPage, tournamentId, registeredTeams.length, notifyError]);

  useEffect(() => {
    setSelectedTeams((prev) => {
      let changed = false;
      const next = new Map(prev);
      for (const id of registeredIds) {
        if (next.delete(id)) changed = true;
      }
      return changed ? next : prev;
    });
  }, [registeredIds]);

  const sortedRegisteredTeams = useMemo(
    () =>
      [...registeredTeams].sort((a, b) => (a.name || '').localeCompare(b.name || '')),
    [registeredTeams]
  );

  function toggleTeamSelection(team, checked) {
    setSelectedTeams((prev) => {
      const next = new Map(prev);
      if (checked) {
        next.set(team.id, team);
      } else {
        next.delete(team.id);
      }
      return next;
    });
  }

  function toggleSelectAllOnPage(checked) {
    setSelectedTeams((prev) => {
      const next = new Map(prev);
      for (const team of addableResults) {
        if (checked) {
          next.set(team.id, team);
        } else {
          next.delete(team.id);
        }
      }
      return next;
    });
  }

  const allOnPageSelected =
    addableResults.length > 0 && addableResults.every((t) => selectedTeams.has(t.id));

  async function addSelectedTeams() {
    const teams = [...selectedTeams.values()];
    if (teams.length === 0) return;
    setAdding(true);
    try {
      await api.registerTeamsBulk(
        tournamentId,
        teams.map((t) => t.id)
      );
      setSelectedTeams(new Map());
      onRegistered?.();
      success(
        teams.length === 1
          ? `${teams[0].name} added to tournament.`
          : `${teams.length} teams added to tournament.`
      );
    } catch (e) {
      notifyError(e);
    } finally {
      setAdding(false);
    }
  }

  async function addTeam(team) {
    if (registeredIds.has(team.id)) return;
    setAdding(true);
    try {
      await api.registerTeam(tournamentId, team.id);
      setSelectedTeams((prev) => {
        const next = new Map(prev);
        next.delete(team.id);
        return next;
      });
      onRegistered?.();
      success(`${team.name} added to tournament.`);
    } catch (e) {
      notifyError(e);
    } finally {
      setAdding(false);
    }
  }

  async function requestRemoveTeam(team) {
    setTeamToRemove(team);
    setRemoveConfirmOpen(true);
  }

  async function confirmRemoveTeam() {
    if (!teamToRemove) return;
    const tid = regTeamId(teamToRemove);
    setRemoveSaving(true);
    try {
      await api.unregisterTeam(tournamentId, tid);
      onRemoved?.(tid);
      setRemoveConfirmOpen(false);
      success(`${teamToRemove.name} removed from tournament.`);
      setTeamToRemove(null);
    } catch (e) {
      notifyError(e);
    } finally {
      setRemoveSaving(false);
    }
  }

  function clearSearch() {
    setQuery('');
    setSearchPage(0);
    setPageData({ items: [], page: 0, totalPages: 1, total: 0 });
    setSelectedTeams(new Map());
  }

  return (
    <div>
      <div className="field">
        <label>Search team by name</label>
        <div className="search-field-with-clear">
          <input
            value={query}
            onChange={(e) => {
              setQuery(e.target.value);
              setSearchPage(0);
            }}
            placeholder="Type at least 2 characters…"
          />
          {query ? (
            <button
              type="button"
              className="search-clear-btn"
              onClick={clearSearch}
              aria-label="Clear search"
              title="Clear search"
            >
              ×
            </button>
          ) : null}
        </div>
        <p className="field-hint">
          Select one or more teams from the results, then add them together. Already-registered teams
          are excluded from search.
        </p>
      </div>

      {searching && <PageLoader message="Searching" variant="compact" />}

      {!searching && query.trim().length >= 2 && pageData.total === 0 && (
        <p className="list-empty">No teams found matching &ldquo;{query.trim()}&rdquo;.</p>
      )}

      {!searching &&
        query.trim().length >= 2 &&
        pageData.total > 0 &&
        addableResults.length === 0 && (
          <p className="list-empty">
            All matching teams are already in this tournament ({registeredTeams.length} registered).
          </p>
        )}

      {!searching && addableResults.length > 0 && (
        <>
          <div className="team-search-actions">
            <span className="field-hint">
              {selectedTeams.size > 0
                ? `${selectedTeams.size} team${selectedTeams.size === 1 ? '' : 's'} selected`
                : 'Select teams to add'}
            </span>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={adding || selectedTeams.size === 0}
              onClick={addSelectedTeams}
            >
              {adding ? 'Adding…' : `Add selected (${selectedTeams.size})`}
            </button>
          </div>
          <div className="table-wrap" style={{ marginBottom: '0.5rem' }}>
            <table>
              <thead>
                <tr>
                  <th style={{ width: '2.5rem' }}>
                    <input
                      type="checkbox"
                      aria-label="Select all on this page"
                      checked={allOnPageSelected}
                      onChange={(e) => toggleSelectAllOnPage(e.target.checked)}
                    />
                  </th>
                  <th>Team</th>
                  <th>Short</th>
                  <th>Members</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {addableResults.map((t) => (
                  <tr key={t.id}>
                    <td>
                      <input
                        type="checkbox"
                        checked={selectedTeams.has(t.id)}
                        onChange={(e) => toggleTeamSelection(t, e.target.checked)}
                        aria-label={`Select ${t.name}`}
                      />
                    </td>
                    <td>{t.name}</td>
                    <td>{t.shortName}</td>
                    <td>{t.memberCount}</td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={adding}
                        onClick={() => addTeam(t)}
                      >
                        Add
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      {!searching && query.trim().length >= 2 && pageData.totalPages > 1 && (
        <Pagination
          page={pageData.page}
          totalPages={pageData.totalPages}
          total={pageData.total}
          onPageChange={setSearchPage}
        />
      )}

      {registeredTeams.length > 0 && (
        <>
          <h4>Teams in this tournament ({registeredTeams.length})</h4>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Team</th>
                  <th>Short</th>
                  <th>Group</th>
                  {canRemove && <th />}
                </tr>
              </thead>
              <tbody>
                {sortedRegisteredTeams.map((t) => (
                  <tr key={regTeamId(t)}>
                    <td>{t.name}</td>
                    <td>{t.shortName}</td>
                    <td>{t.groupName || 'A'}</td>
                    {canRemove && (
                      <td className="table-actions">
                        <IconActionButton
                          action="delete"
                          label={`Remove ${t.name}`}
                          danger
                          onClick={() => requestRemoveTeam(t)}
                        />
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      <ConfirmDialog
        open={removeConfirmOpen}
        title="Remove team from tournament?"
        message={
          teamToRemove
            ? `Remove ${teamToRemove.name} from this tournament? Scheduled matches for this team will be deleted.`
            : ''
        }
        confirmLabel="Remove team"
        onConfirm={confirmRemoveTeam}
        onCancel={() => !removeSaving && setRemoveConfirmOpen(false)}
        loading={removeSaving}
      />
    </div>
  );
}

export { TeamSearchPanel };
