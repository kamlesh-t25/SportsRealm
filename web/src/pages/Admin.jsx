import { useEffect, useMemo, useState } from 'react';
import { Link, NavLink, Route, Routes, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useApiToast } from '../hooks/useApiToast';

import Avatar from '../components/Avatar';
import FixturePlanner from '../components/FixturePlanner';
import Modal from '../components/Modal';
import PageLoader from '../components/PageLoader';
import ScorerAssignModal from '../components/ScorerAssignModal';
import { BALL_TYPES, ballTypeLabel } from '../utils/ballType';
import {
  TournamentLeaderboardsPanel,
  TournamentStandingsPanel,
} from '../components/TournamentStatsPanels';
import { TeamSearchPanel } from './Teams';
import {
  applyStartDateChange,
  minEndDate,
  tournamentDatesComplete,
  validateRequiredTournamentDates,
  validateTournamentDates,
} from '../util/tournamentDates';
import { formatMatchWhen, isMatchScheduled } from '../util/matchDates';

function toLocalDatetimeInput(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}
import { isMatchScoreLocked, viewScorePath } from '../util/matchLinks';

const TOURNAMENT_TABS = [
  { id: 'overview', label: 'Overview' },
  { id: 'teams', label: 'Teams' },
  { id: 'fixtures', label: 'Fixtures' },
  { id: 'matches', label: 'Matches' },
  { id: 'standings', label: 'Standings' },
  { id: 'leaderboards', label: 'Leaderboards' },
];
const VALID_TOURNAMENT_TABS = new Set(TOURNAMENT_TABS.map((t) => t.id));

const WIZARD_STEPS = [
  'Organization',
  'Tournament',
  'Add teams',
  'Fixtures',
  'Done',
];

function regTeamId(team) {
  return team?.teamId ?? team?.id;
}

function isAssignedScorer(match, userId) {
  if (userId == null || !match?.scorers?.length) return false;
  const uid = Number(userId);
  return match.scorers.some((s) => Number(s.userId) === uid);
}

/** True if the user created this org or has an owner/admin role (not scorer-only member). */
function canManageOrg(org, userId) {
  if (!org) return false;
  const uid = userId != null ? Number(userId) : null;
  if (uid != null && Number(org.ownerId) === uid) return true;
  return org.myRole && org.myRole !== 'MEMBER';
}

function pickDefaultOrgId(orgs, userId) {
  if (!orgs.length) return null;
  const manageable = orgs.find((o) => canManageOrg(o, userId));
  return (manageable || orgs[0]).id;
}

function slugify(text) {
  return text
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '');
}

function AdminBreadcrumb({ items }) {
  return (
    <nav className="admin-breadcrumb" aria-label="Breadcrumb">
      {items.map((item, i) => (
        <span key={item.label}>
          {i > 0 && <span className="admin-breadcrumb-sep">/</span>}
          {item.to ? (
            <Link to={item.to} style={{ color: 'var(--accent)' }}>
              {item.label}
            </Link>
          ) : (
            <span>{item.label}</span>
          )}
        </span>
      ))}
    </nav>
  );
}

function statusBadgeClass(status) {
  if (status === 'LIVE') return 'badge-live';
  if (status === 'DRAFT') return 'badge-upcoming';
  if (status === 'COMPLETED') return 'badge-role';
  return 'badge-upcoming';
}

function OrganizationHub({ orgs, userId }) {
  const { user } = useAuth();
  const myOrgs = orgs.filter((o) => canManageOrg(o, userId));
  const scorerOrgs = orgs.filter((o) => !canManageOrg(o, userId));

  return (
    <>
      <div className="page-header">
        <div>
          <h1 style={{ marginBottom: '0.25rem' }}>My organizations</h1>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            Choose an organization to manage its tournaments, or create a new one.
          </p>
        </div>
        <Link to="/admin/create-org" className="btn btn-primary">
          Create organization
        </Link>
      </div>

      <p style={{ color: 'var(--text-muted)', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
        <Avatar name={user?.displayName} photoUrl={user?.avatarUrl} size={28} />
        Signed in as <strong>{user?.displayName}</strong>
      </p>

      {myOrgs.length === 0 ? (
        <div className="card empty-state" style={{ marginTop: '1rem' }}>
          <h3>Create your first organization</h3>
          <p>
            An organization is your league or club — e.g. a college cricket society or IT department
            league. You&apos;ll add tournaments inside it.
          </p>
          <Link to="/admin/create-org" className="btn btn-primary" style={{ marginTop: '0.75rem' }}>
            Create organization
          </Link>
        </div>
      ) : (
        <div className="org-card-grid">
          {myOrgs.map((org) => (
            <Link key={org.id} to={`/admin/org/${org.id}`} className="card org-card">
              <div className="org-card-top">
                <h3>{org.name}</h3>
                <span className="badge badge-role">{org.myRole || 'OWNER'}</span>
              </div>
              {org.description && (
                <p className="org-card-desc">{org.description}</p>
              )}
              <span className="org-card-cta">View tournaments →</span>
            </Link>
          ))}
        </div>
      )}

      {scorerOrgs.length > 0 && (
        <div className="card" style={{ marginTop: '1.5rem' }}>
          <h3 style={{ marginTop: 0 }}>Scorer access only</h3>
          <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
            You can score matches in these organizations but cannot create tournaments.
          </p>
          <ul className="scorer-org-list">
            {scorerOrgs.map((org) => (
              <li key={org.id}>
                <strong>{org.name}</strong>
                <span className="badge badge-upcoming">MEMBER</span>
                <Link to="/matches?mine=1" style={{ color: 'var(--accent)', fontSize: '0.9rem' }}>
                  My matches
                </Link>
              </li>
            ))}
          </ul>
        </div>
      )}
    </>
  );
}

function CreateOrgPage({ onCreated }) {
  const navigate = useNavigate();
  const { success, error: toastError } = useApiToast();
  const [form, setForm] = useState({ name: '', description: '' });
  const [loading, setLoading] = useState(false);

  function onNameChange(name) {
    setForm((prev) => ({ ...prev, name }));
  }

  async function submit(e) {
    e.preventDefault();
    setLoading(true);
    try {
      const org = await api.createOrg(form);
      if (onCreated) await onCreated(org.id);
      success('Organization created.');
      navigate(`/admin/org/${org.id}`);
    } catch (err) {
      toastError(err);
    } finally {
      setLoading(false);
    }
  }

  return (
    <>
      <AdminBreadcrumb
        items={[
          { label: 'My organizations', to: '/admin' },
          { label: 'Create organization' },
        ]}
      />
      <h1 style={{ marginTop: '0.75rem' }}>Create organization</h1>
      <p style={{ color: 'var(--text-muted)' }}>
        Your league or club. Tournaments and player rosters live under an organization.
      </p>
      <form className="card" style={{ marginTop: '1rem' }} onSubmit={submit}>
        <div className="field">
          <label>Organization name</label>
          <input
            value={form.name}
            onChange={(e) => onNameChange(e.target.value)}
            placeholder="e.g. IIT Delhi Cricket"
            required
          />
        </div>
        <div className="field">
          <label>Description (optional)</label>
          <textarea
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            rows={3}
            placeholder="Short note about this league"
          />
        </div>
        <div className="form-actions">
          <Link to="/admin" className="btn btn-secondary">
            Cancel
          </Link>
          <button type="submit" className="btn btn-primary" disabled={loading || !form.name}>
            {loading ? 'Creating…' : 'Create organization'}
          </button>
        </div>
      </form>
    </>
  );
}

function OrgDashboard({ orgs, userId }) {
  const { orgId } = useParams();
  const org = orgs.find((o) => o.id === Number(orgId));
  const canManage = canManageOrg(org, userId);
  const [tournaments, setTournaments] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!org?.id) return;
    setLoading(true);
    api
      .tournaments(org.id)
      .then(setTournaments)
      .catch(() => setTournaments([]))
      .finally(() => setLoading(false));
  }, [org?.id]);

  if (!org) {
    return (
      <div className="card">
        <p>Organization not found.</p>
        <Link to="/admin" className="btn btn-secondary btn-sm">
          Back to organizations
        </Link>
      </div>
    );
  }

  if (!canManage) {
    return (
      <>
        <AdminBreadcrumb items={[{ label: 'My organizations', to: '/admin' }, { label: org.name }]} />
        <div className="card" style={{ marginTop: '1rem' }}>
          <p>You have scorer access in {org.name} only. Create your own organization to run tournaments.</p>
          <Link to="/admin/create-org" className="btn btn-primary btn-sm">
            Create organization
          </Link>
        </div>
      </>
    );
  }

  const draftCount = tournaments.filter((t) => t.status === 'DRAFT').length;
  const liveCount = tournaments.filter((t) => t.status === 'LIVE' || t.status === 'UPCOMING').length;

  return (
    <>
      <AdminBreadcrumb items={[{ label: 'My organizations', to: '/admin' }, { label: org.name }]} />
      <div className="page-header" style={{ marginTop: '0.75rem' }}>
        <div>
          <h1 style={{ marginBottom: '0.25rem' }}>{org.name}</h1>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            {tournaments.length} tournament{tournaments.length === 1 ? '' : 's'}
            {draftCount > 0 ? ` · ${draftCount} in setup` : ''}
            {liveCount > 0 ? ` · ${liveCount} active` : ''}
          </p>
        </div>
        <div className="page-header-actions">
          <Link to={`/admin/org/${org.id}/tournaments/new`} className="btn btn-primary">
            Create tournament
          </Link>
          <Link to={`/admin/org/${org.id}/wizard`} className="btn btn-secondary">
            Guided setup
          </Link>
        </div>
      </div>

      {loading ? (
        <PageLoader message="Loading tournaments" variant="inline" />
      ) : tournaments.length === 0 ? (
        <div className="card empty-state">
          <h3>No tournaments yet</h3>
          <p>Create a tournament, register teams, generate fixtures, then publish when ready.</p>
          <div className="form-actions" style={{ marginTop: '0.75rem' }}>
            <Link to={`/admin/org/${org.id}/tournaments/new`} className="btn btn-primary btn-sm">
              Create tournament
            </Link>
          </div>
        </div>
      ) : (
        <div className="tournament-admin-grid">
          {tournaments.map((t) => (
            <div key={t.id} className="card tournament-admin-card">
              <div className="tournament-admin-card-top">
                <h3>{t.name}</h3>
                <span className={`badge ${statusBadgeClass(t.status)}`}>{t.status}</span>
              </div>
              <p style={{ color: 'var(--text-muted)', margin: '0.35rem 0 0' }}>
                {t.oversPerInnings} overs
                {t.venue ? ` · ${t.venue}` : ''}
              </p>
              {t.slug && <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>/{t.slug}</p>}
              <div className="form-actions" style={{ marginTop: '0.85rem' }}>
                <Link to={`/admin/tournament/${t.id}`} className="btn btn-primary btn-sm">
                  {t.status === 'DRAFT' ? 'Continue setup' : 'Manage'}
                </Link>
                {t.slug && (
                  <Link to={`/tournaments/${t.slug}`} className="btn btn-secondary btn-sm">
                    Public page
                  </Link>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </>
  );
}

function CreateTournamentPage({ orgs, userId }) {
  const { orgId } = useParams();
  const navigate = useNavigate();
  const { success, error: toastError } = useApiToast();
  const org = orgs.find((o) => o.id === Number(orgId));
  const canManage = canManageOrg(org, userId);
  const [loading, setLoading] = useState(false);
  const [form, setForm] = useState({
    name: '',
    oversPerInnings: 20,
    superOverOnTie: false,
    ballType: 'LEATHER',
    venue: '',
    startDate: '',
    endDate: '',
  });

  async function submit(e) {
    e.preventDefault();
    if (!org?.id) return;
    const dateError = validateRequiredTournamentDates(form.startDate, form.endDate);
    if (dateError) {
      toastError(dateError);
      return;
    }
    setLoading(true);
    try {
      const body = {
        ...form,
        startDate: form.startDate,
        endDate: form.endDate,
      };
      const t = await api.createTournament(org.id, body);
      success('Tournament created.');
      navigate(`/admin/tournament/${t.id}?tab=teams`);
    } catch (err) {
      toastError(err);
    } finally {
      setLoading(false);
    }
  }

  if (!org || !canManage) {
    return (
      <div className="card">
        <p>You cannot create tournaments in this organization.</p>
        <Link to="/admin" className="btn btn-secondary btn-sm">
          Back
        </Link>
      </div>
    );
  }

  return (
    <>
      <AdminBreadcrumb
        items={[
          { label: 'My organizations', to: '/admin' },
          { label: org.name, to: `/admin/org/${org.id}` },
          { label: 'New tournament' },
        ]}
      />
      <h1 style={{ marginTop: '0.75rem' }}>Create tournament</h1>
      <p style={{ color: 'var(--text-muted)' }}>
        After creating, register teams, generate fixtures, assign scorers, and publish from the tournament page.
      </p>
      <form className="card" style={{ marginTop: '1rem' }} onSubmit={submit}>
        <div className="field">
          <label>Tournament name</label>
          <input
            value={form.name}
            onChange={(e) => setForm({ ...form, name: e.target.value })}
            placeholder="e.g. Inter-hostel T20 2026"
            required
          />
          <p className="field-hint">
            Public URL is generated automatically from your organization and tournament name.
          </p>
        </div>
        <div className="field">
          <label>Overs per innings</label>
          <div className="overs-presets">
              {[
                { label: 'T10', value: 10 },
                { label: 'T20', value: 20 },
                { label: 'T30', value: 30 },
                { label: 'ODI', value: 50 },
              ].map((p) => (
                <button
                  key={p.value}
                  type="button"
                  className={`btn btn-secondary btn-sm${form.oversPerInnings === p.value ? ' active' : ''}`}
                  onClick={() => setForm({ ...form, oversPerInnings: p.value })}
                >
                  {p.label}
                </button>
              ))}
            </div>
            <input
              type="number"
              min={1}
              max={100}
              value={form.oversPerInnings}
              onChange={(e) => setForm({ ...form, oversPerInnings: Number(e.target.value) })}
            style={{ marginTop: '0.5rem', maxWidth: '8rem' }}
          />
        </div>
        <div className="field">
          <label>Ball type</label>
          <select
            value={form.ballType}
            onChange={(e) => setForm({ ...form, ballType: e.target.value })}
          >
            {BALL_TYPES.map((b) => (
              <option key={b.value} value={b.value}>
                {b.label}
              </option>
            ))}
          </select>
          <p className="field-hint">Applies to all matches in this tournament.</p>
        </div>
        <div className="field">
          <label>Region / city (optional)</label>
          <input
            value={form.venue}
            onChange={(e) => setForm({ ...form, venue: e.target.value })}
            placeholder="e.g. Bangalore, India"
          />
        </div>
        <div className="form-row">
          <div className="field">
            <label>Start date</label>
            <input
              type="date"
              value={form.startDate}
              required
              onChange={(e) => setForm((prev) => applyStartDateChange(prev, e.target.value))}
            />
          </div>
          <div className="field">
            <label>End date</label>
            <input
              type="date"
              value={form.endDate}
              required
              min={minEndDate(form.startDate) || undefined}
              onChange={(e) => setForm({ ...form, endDate: e.target.value })}
            />
          </div>
        </div>
        <div className="form-actions">
          <Link to={`/admin/org/${org.id}`} className="btn btn-secondary">
            Cancel
          </Link>
          <button
            type="submit"
            className="btn btn-primary"
            disabled={loading || !form.name || !tournamentDatesComplete(form.startDate, form.endDate)}
          >
            {loading ? 'Creating…' : 'Create & continue setup'}
          </button>
        </div>
      </form>
    </>
  );
}

export default function Admin() {
  const { user } = useAuth();
  const { error: toastError } = useApiToast();
  const [orgs, setOrgs] = useState([]);

  async function refreshOrgs(preferredOrgId) {
    const list = await api.organizations();
    setOrgs(list);
    if (preferredOrgId && list.some((o) => o.id === preferredOrgId)) {
      return list;
    }
    return list;
  }

  useEffect(() => {
    refreshOrgs().catch((e) => toastError(e));
  }, [user?.id]);

  return (
    <div className="admin-layout">
      <aside className="sidebar">
        <NavLink to="/admin" end>
          Organizations
        </NavLink>
      </aside>
      <div>
        <Routes>
          <Route index element={<OrganizationHub orgs={orgs} userId={user?.id} />} />
          <Route path="create-org" element={<CreateOrgPage onCreated={refreshOrgs} />} />
          <Route path="org/:orgId" element={<OrgDashboard orgs={orgs} userId={user?.id} />} />
          <Route
            path="org/:orgId/tournaments/new"
            element={<CreateTournamentPage orgs={orgs} userId={user?.id} />}
          />
          <Route
            path="org/:orgId/wizard"
            element={
              <SetupWizard orgs={orgs} userId={user?.id} onOrgsUpdated={refreshOrgs} scopedOrg />
            }
          />
          <Route
            path="setup"
            element={<SetupWizard orgs={orgs} userId={user?.id} onOrgsUpdated={refreshOrgs} />}
          />
          <Route
            path="tournament/:tournamentId"
            element={<TournamentManage orgs={orgs} userId={user?.id} />}
          />
        </Routes>
      </div>
    </div>
  );
}

function WizardProgress({ step }) {
  return (
    <div className="wizard-progress">
      {WIZARD_STEPS.map((label, i) => {
        const n = i + 1;
        const cls = n === step ? 'wizard-step active' : n < step ? 'wizard-step done' : 'wizard-step';
        return (
          <div key={label} className={cls}>
            {n}. {label}
          </div>
        );
      })}
    </div>
  );
}

function SetupWizard({ orgs, userId, onOrgsUpdated, scopedOrg = false }) {
  const navigate = useNavigate();
  const { orgId: routeOrgId } = useParams();
  const [searchParams] = useSearchParams();
  const { user } = useAuth();
  const { success, error: toastError } = useApiToast();
  const manageableOrg = orgs.find((o) => canManageOrg(o, userId));
  const hasManageableOrg = !!manageableOrg;
  const resumeTournamentId = searchParams.get('tournament');
  const routeOrgNumeric = routeOrgId ? Number(routeOrgId) : null;

  const [orgId, setOrgId] = useState(
    scopedOrg && routeOrgNumeric ? routeOrgNumeric : manageableOrg?.id ?? routeOrgNumeric,
  );
  const [step, setStep] = useState(hasManageableOrg ? 2 : 1);
  const [loading, setLoading] = useState(false);

  const [orgForm, setOrgForm] = useState({ name: '', description: '' });
  const [tournamentForm, setTournamentForm] = useState({
    name: '',
    oversPerInnings: 20,
    superOverOnTie: false,
    ballType: 'LEATHER',
    venue: '',
    startDate: '',
    endDate: '',
  });
  const [registeredTeams, setRegisteredTeams] = useState([]);
  const [tournamentId, setTournamentId] = useState(resumeTournamentId ? Number(resumeTournamentId) : null);
  const [matches, setMatches] = useState([]);
  const [checklist, setChecklist] = useState(null);

  useEffect(() => {
    if (scopedOrg && routeOrgNumeric) {
      setOrgId(routeOrgNumeric);
      return;
    }
    const preferred = routeOrgNumeric;
    if (preferred && orgs.some((o) => o.id === preferred && canManageOrg(o, userId))) {
      setOrgId(preferred);
    } else if (manageableOrg) {
      setOrgId(manageableOrg.id);
    }
  }, [scopedOrg, routeOrgNumeric, manageableOrg?.id, orgs, userId]);

  useEffect(() => {
    if (!resumeTournamentId && !manageableOrg && orgs.length > 0 && step > 1) {
      setStep(1);
    }
  }, [manageableOrg, orgs.length, resumeTournamentId, step]);

  useEffect(() => {
    const wizardInProgress = step > 1 && step < 5;
    if (!wizardInProgress) return undefined;
    const handle = (e) => {
      e.preventDefault();
      e.returnValue = '';
    };
    window.addEventListener('beforeunload', handle);
    return () => window.removeEventListener('beforeunload', handle);
  }, [step]);

  useEffect(() => {
    if (resumeTournamentId && orgId) {
      const tid = Number(resumeTournamentId);
      setTournamentId(tid);
      loadTournamentProgress(tid, true);
    }
  }, [resumeTournamentId, orgId]);

  async function loadRegisteredTeams(tId) {
    const t = await api.tournamentTeams(tId);
    setRegisteredTeams(t);
    return t;
  }

  async function loadTournamentProgress(tId, fromResume = false) {
    try {
      const [teams, matchList, cl] = await Promise.all([
        api.tournamentTeams(tId),
        api.tournamentMatches(tId),
        api.publishChecklist(tId).catch(() => null),
      ]);
      setRegisteredTeams(teams);
      setMatches(matchList);
      setChecklist(cl);
      if (fromResume) {
        setStep(teams.length >= 2 ? 4 : 3);
      }
    } catch (e) {
      toastError(e);
    }
  }

  useEffect(() => {
    if (tournamentId && step >= 3) {
      loadRegisteredTeams(tournamentId).catch(() => {});
    }
  }, [tournamentId, step]);

  useEffect(() => {
    if (!tournamentId) return;
    api.tournamentMatches(tournamentId).then(setMatches).catch(() => {});
  }, [tournamentId]);

  useEffect(() => {
    if (!tournamentId || step !== 4) return;
    api.publishChecklist(tournamentId).then(setChecklist).catch(() => setChecklist(null));
  }, [tournamentId, step, matches.length, registeredTeams.length]);

  function onOrgNameChange(name) {
    setOrgForm((prev) => ({ ...prev, name }));
  }

  function onTournamentNameChange(name) {
    setTournamentForm((prev) => ({ ...prev, name }));
  }

  async function createOrg() {
    setLoading(true);
    try {
      const org = await api.createOrg(orgForm);
      if (onOrgsUpdated) {
        await onOrgsUpdated(org.id);
      }
      setOrgId(org.id);
      success('Organization created.');
      setStep(2);
    } catch (e) {
      toastError(e);
    } finally {
      setLoading(false);
    }
  }

  async function createTournament(e) {
    e?.preventDefault?.();
    const dateError = validateRequiredTournamentDates(tournamentForm.startDate, tournamentForm.endDate);
    if (dateError) {
      toastError(dateError);
      return;
    }
    if (!tournamentForm.name?.trim()) {
      toastError('Tournament name is required.');
      return;
    }
    setLoading(true);
    try {
      const body = {
        ...tournamentForm,
        startDate: tournamentForm.startDate,
        endDate: tournamentForm.endDate,
      };
      const t = await api.createTournament(orgId, body);
      setTournamentId(t.id);
      success('Tournament created.');
      setStep(3);
    } catch (e) {
      toastError(e);
    } finally {
      setLoading(false);
    }
  }

  async function publishAndFinish() {
    if (registeredTeams.length < 2) {
      toastError('Register at least 2 teams first (Step 3 — Register teams).');
      setStep(3);
      return;
    }
    if (matches.length === 0) {
      toastError('Generate matchups first: choose a format below, then click Generate matchups.');
      return;
    }
    setLoading(true);
    try {
      await api.publishTournament(tournamentId);
      const current = await api.tournamentMatches(tournamentId);
      setMatches(current);
      success('Tournament published — it is now visible on public pages.');
      setStep(5);
    } catch (e) {
      toastError(e);
    } finally {
      setLoading(false);
    }
  }

  const canAdmin = useMemo(() => {
    const org = orgs.find((o) => o.id === orgId);
    return canManageOrg(org, userId);
  }, [orgs, orgId, userId]);

  if (orgId && !canAdmin && step > 1) {
    return (
      <div className="card">
        <h2>Create your organization first</h2>
        <p>
          The selected organization only gives you scorer access. Create your own organization to
          run tournaments, or switch the organization dropdown to one you own.
        </p>
        <div className="form-actions">
          <button type="button" className="btn btn-primary" onClick={() => setStep(1)}>
            Create organization
          </button>
          <Link to="/admin" className="btn btn-secondary">
            Back to organizations
          </Link>
        </div>
      </div>
    );
  }

  return (
    <>
      {scopedOrg && orgId && (
        <AdminBreadcrumb
          items={[
            { label: 'My organizations', to: '/admin' },
            { label: orgs.find((o) => o.id === orgId)?.name || 'Organization', to: `/admin/org/${orgId}` },
            { label: 'Guided setup' },
          ]}
        />
      )}
      <h1 style={{ marginTop: scopedOrg ? '0.75rem' : 0 }}>Tournament setup wizard</h1>
      <p style={{ color: 'var(--text-muted)' }}>
        Set up your organization, tournament, registered teams, and fixtures. Manage team rosters on{' '}
        <Link to="/teams" style={{ color: 'var(--accent)' }}>
          My teams
        </Link>
        .
      </p>

      <WizardProgress step={step} />

      {step === 1 && (
        <div className="card">
          <h3>Step 1 — Create your organization</h3>
          <p style={{ marginBottom: '1rem' }}>
            An organization runs tournaments. Teams are created separately and added by search.
          </p>
          <div className="field">
            <label>Organization name</label>
            <input
              value={orgForm.name}
              onChange={(e) => onOrgNameChange(e.target.value)}
              placeholder="e.g. IIT Delhi Cricket"
            />
          </div>
          <div className="form-actions">
            {hasManageableOrg && (
              <button type="button" className="btn btn-secondary" onClick={() => setStep(2)}>
                Skip — use my organization
              </button>
            )}
            <button className="btn btn-primary" onClick={createOrg} disabled={loading || !orgForm.name}>
              Create organization
            </button>
          </div>
        </div>
      )}

      {step === 2 && (
        <form
          className="card"
          onSubmit={createTournament}
        >
          <h3>Step 2 — Create a tournament</h3>
          <p style={{ marginBottom: '1rem' }}>
            A tournament is a competition (T20, limited overs) inside your organization.
          </p>
          <div className="field">
            <label>Tournament name</label>
            <input
              value={tournamentForm.name}
              onChange={(e) => onTournamentNameChange(e.target.value)}
              placeholder="e.g. Inter-hostel T20 2026"
              required
            />
            <p className="field-hint">
              Public URL is generated automatically (e.g. {manageableOrg?.slug || 'your-org'}-inter-hostel-t20-2026).
            </p>
          </div>
          <div className="field">
            <label>Overs per innings</label>
            <div className="overs-presets">
                {[
                  { label: 'T10', value: 10 },
                  { label: 'T20', value: 20 },
                  { label: 'T30', value: 30 },
                  { label: 'ODI', value: 50 },
                ].map((p) => (
                  <button
                    key={p.value}
                    type="button"
                    className={`btn btn-secondary btn-sm${tournamentForm.oversPerInnings === p.value ? ' active' : ''}`}
                    onClick={() =>
                      setTournamentForm({ ...tournamentForm, oversPerInnings: p.value })
                    }
                  >
                    {p.label}
                  </button>
                ))}
              </div>
              <input
                type="number"
                min={1}
                max={100}
                value={tournamentForm.oversPerInnings}
                onChange={(e) =>
                  setTournamentForm({ ...tournamentForm, oversPerInnings: Number(e.target.value) })
                }
                style={{ marginTop: '0.5rem', maxWidth: '8rem' }}
              />
              <p className="field-hint">Any format — scoring uses this limit per innings for the whole tournament.</p>
          </div>
          <div className="field">
            <label>Ball type</label>
            <select
              value={tournamentForm.ballType}
              onChange={(e) => setTournamentForm({ ...tournamentForm, ballType: e.target.value })}
            >
              {BALL_TYPES.map((b) => (
                <option key={b.value} value={b.value}>
                  {b.label}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label>If a league/group match is tied</label>
            <div className="tie-breaker-options">
              <label className="checkbox-row">
                <input
                  type="radio"
                  name="tieBreaker"
                  checked={tournamentForm.superOverOnTie === false}
                  onChange={() => setTournamentForm({ ...tournamentForm, superOverOnTie: false })}
                />
                Share points — 1 point each (no super over)
              </label>
              <label className="checkbox-row">
                <input
                  type="radio"
                  name="tieBreaker"
                  checked={tournamentForm.superOverOnTie !== false}
                  onChange={() => setTournamentForm({ ...tournamentForm, superOverOnTie: true })}
                />
                Super over — ICC tie-breaker (required for knockouts)
              </label>
            </div>
            <p className="field-hint">
              Knockout and playoff matches always use a super over if level after both innings.
            </p>
          </div>
          <div className="field">
            <label>Region / city (optional)</label>
            <input
              value={tournamentForm.venue}
              onChange={(e) => setTournamentForm({ ...tournamentForm, venue: e.target.value })}
              placeholder="e.g. Bangalore, India"
            />
            <span className="field-hint">
              Each match has its own ground — set venues per match when scheduling fixtures.
            </span>
          </div>
          <div className="form-row">
            <div className="field">
              <label>Start date</label>
              <input
                type="date"
                value={tournamentForm.startDate}
                required
                onChange={(e) =>
                  setTournamentForm((prev) => applyStartDateChange(prev, e.target.value))
                }
              />
            </div>
            <div className="field">
              <label>End date</label>
              <input
                type="date"
                value={tournamentForm.endDate}
                required
                min={minEndDate(tournamentForm.startDate) || undefined}
                onChange={(e) => setTournamentForm({ ...tournamentForm, endDate: e.target.value })}
              />
            </div>
          </div>
          <div className="form-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setStep(1)} disabled={hasManageableOrg}>
              Back
            </button>
            <button
              type="submit"
              className="btn btn-primary"
              disabled={
                loading ||
                !tournamentForm.name ||
                !orgId ||
                !tournamentDatesComplete(tournamentForm.startDate, tournamentForm.endDate)
              }
            >
              Create tournament
            </button>
          </div>
        </form>
      )}

      {step === 3 && (
        <div className="card">
          <h3>Step 3 — Register teams</h3>
          <p style={{ marginBottom: '1rem' }}>
            Search for existing teams and add them to this tournament. Create teams under{' '}
            <Link to="/teams" style={{ color: 'var(--accent)' }}>
              My teams
            </Link>{' '}
            first — captains manage player rosters there, not on this page.
          </p>

          <TeamSearchPanel
            tournamentId={Number(tournamentId)}
            registeredTeams={registeredTeams}
            onRegistered={() => loadRegisteredTeams(tournamentId)}
            onError={toastError}
          />

          <div className="form-actions">
            <button type="button" className="btn btn-secondary" onClick={() => setStep(2)}>
              Back
            </button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => setStep(4)}
              disabled={registeredTeams.length < 2}
            >
              Continue
            </button>
          </div>
        </div>
      )}

      {step === 4 && (
        <>
          <div className="card wizard-step-guide" style={{ marginBottom: '1rem' }}>
            <h3 style={{ marginTop: 0 }}>Step 4 — Fixtures & publish</h3>
            <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
              {registeredTeams.length} teams registered ·{' '}
              {matches.length > 0
                ? `${matches.length} matches generated`
                : 'no fixtures yet — generate before publishing'}
            </p>
            <ol className="setup-steps-list" style={{ marginBottom: 0 }}>
              <li>Choose a fixture format (round robin, groups, etc.)</li>
              {registeredTeams.length >= 2 && (
                <li>
                  For group formats — assign teams to groups and confirm the split before generating
                </li>
              )}
              <li>
                Click <strong>Generate matchups</strong> — required; set date & venue on Matches tab later
              </li>
              <li>Publish when ready — makes the tournament visible to fans</li>
            </ol>
            {checklist && !checklist.readyToPublish && (
              <p className="field-hint" style={{ marginTop: '0.75rem', marginBottom: 0 }}>
                {checklist.items
                  .filter((i) => i.required && !i.done)
                  .map((i) => i.label)
                  .join(' · ') || 'Complete required items below'}
              </p>
            )}
          </div>
          <div className="card">
            <FixturePlanner
              tournamentId={tournamentId}
              registeredTeams={registeredTeams}
              wizardMode
              onMatchesChange={(list) => {
                setMatches(list);
              }}
              onTeamsChange={(teams) => {
                if (Array.isArray(teams)) setRegisteredTeams(teams);
                else loadRegisteredTeams(tournamentId);
              }}
              onError={toastError}
            />
            <div className="form-actions" style={{ marginTop: '1rem' }}>
              <button type="button" className="btn btn-secondary" onClick={() => setStep(3)}>
                Back to teams
              </button>
              <Link
                to={`/admin/tournament/${tournamentId}`}
                className="btn btn-secondary"
              >
                Save & manage later
              </Link>
              <button
                type="button"
                className="btn btn-primary"
                disabled={loading || matches.length === 0 || registeredTeams.length < 2}
                title={
                  matches.length === 0
                    ? 'Generate matchups first'
                    : registeredTeams.length < 2
                      ? 'Register at least 2 teams first'
                      : 'Publish tournament'
                }
                onClick={publishAndFinish}
              >
                Publish tournament
              </button>
            </div>
            {matches.length === 0 && (
              <p className="field-hint" style={{ marginTop: '0.5rem' }}>
                Publish is disabled until you generate at least one match.
              </p>
            )}
          </div>
        </>
      )}

      {step === 5 && (
        <div className="card">
          <h3>All set!</h3>
          <p>
            {matches.length} matches scheduled. Your tournament is now visible on public pages.
            Assign scorers from the tournament Matches tab before play starts.
          </p>
          <div className="form-actions">
            {matches[0] ? (
              <>
                <Link to={`/score/${matches[0].id}`} className="btn btn-primary">
                  Open scorer pad
                </Link>
                <Link to={`/matches/${matches[0].id}`} className="btn btn-secondary">
                  Public match page
                </Link>
              </>
            ) : null}
            <button type="button" className="btn btn-secondary" onClick={() => navigate(`/admin/tournament/${tournamentId}?tab=teams`)}>
              Manage tournament
            </button>
          </div>
        </div>
      )}
    </>
  );
}

function TournamentManage({ orgs, userId }) {
  const { tournamentId } = useParams();
  const { user } = useAuth();
  const { success, error: toastError } = useApiToast();
  const [searchParams, setSearchParams] = useSearchParams();
  const tabFromUrl = searchParams.get('tab');
  const [tab, setTab] = useState(() =>
    VALID_TOURNAMENT_TABS.has(tabFromUrl) ? tabFromUrl : 'overview',
  );

  function selectTab(next) {
    setTab(next);
    setSearchParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        p.set('tab', next);
        return p;
      },
      { replace: true },
    );
  }

  useEffect(() => {
    if (tabFromUrl && VALID_TOURNAMENT_TABS.has(tabFromUrl) && tabFromUrl !== tab) {
      setTab(tabFromUrl);
    }
  }, [tabFromUrl, tab]);
  const [tournament, setTournament] = useState(null);
  const tournamentOrg = useMemo(
    () => orgs.find((o) => o.id === tournament?.orgId),
    [orgs, tournament?.orgId],
  );
  const isAdmin = canManageOrg(tournamentOrg, userId);
  const [registeredTeams, setRegisteredTeams] = useState([]);
  const [matches, setMatches] = useState([]);
  const [standings, setStandings] = useState([]);
  const [groupStandings, setGroupStandings] = useState([]);
  const [battingLeaders, setBattingLeaders] = useState([]);
  const [bowlingLeaders, setBowlingLeaders] = useState([]);
  const [catchesLeaders, setCatchesLeaders] = useState([]);
  const [mvpLeaders, setMvpLeaders] = useState([]);
  const [checklist, setChecklist] = useState(null);
  const [loadFailed, setLoadFailed] = useState(false);
  const [scheduleModalMatch, setScheduleModalMatch] = useState(null);
  const [scheduleForm, setScheduleForm] = useState({ scheduledAt: '', venue: '' });
  const [scheduleSaving, setScheduleSaving] = useState(false);
  const [scorerModalMatch, setScorerModalMatch] = useState(null);
  const [assigningScorer, setAssigningScorer] = useState(false);

  useEffect(() => {
    Promise.all([api.getTournament(tournamentId), api.tournamentMatches(tournamentId)])
      .then(([t, m]) => {
        setTournament(t);
        setMatches(m);
      })
      .catch((e) => {
        toastError(e);
        setLoadFailed(true);
      });
    api.publishChecklist(tournamentId).then(setChecklist).catch(() => {});
  }, [tournamentId]);

  useEffect(() => {
    if (tournamentId) api.tournamentTeams(tournamentId).then(setRegisteredTeams).catch(() => {});
  }, [tournamentId]);

  useEffect(() => {
    if (!isAdmin) return;
    if (tab !== 'standings' && tab !== 'leaderboards') return;
    reloadStandings();
  }, [tournamentId, isAdmin, registeredTeams.length, tab]);

  async function reloadStandings() {
    if (!tournamentId || !isAdmin) return;
    try {
      const [s, gs, bat, bowl, catches, mvp] = await Promise.all([
        api.standings(tournamentId),
        api.groupedStandings(tournamentId),
        api.battingLeaderboard(tournamentId),
        api.bowlingLeaderboard(tournamentId),
        api.catchesLeaderboard(tournamentId),
        api.mvpLeaderboard(tournamentId),
      ]);
      setStandings(s);
      setGroupStandings(gs);
      setBattingLeaders(bat);
      setBowlingLeaders(bowl);
      setCatchesLeaders(catches);
      setMvpLeaders(mvp);
    } catch {
      /* ignore */
    }
  }

  async function assignScorerByEmail(matchId, email) {
    const trimmed = email.trim();
    if (!trimmed) {
      toastError('Enter or select a user email to assign as scorer.');
      return;
    }
    const hadScorer = scorerModalMatch?.scorers?.length > 0;
    const conflictMatch = matches.find(
      (m) =>
        m.id !== matchId &&
        ['SCHEDULED', 'LIVE', 'INNINGS_BREAK', 'SUPER_OVER_BREAK'].includes(m.status) &&
        m.scorers?.some((s) => s.email === trimmed),
    );
    if (conflictMatch) {
      const ok = window.confirm(
        `Warning: ${trimmed} is already assigned as scorer for another match (${conflictMatch.homeTeamName} vs ${conflictMatch.awayTeamName}). Assign anyway?`,
      );
      if (!ok) return;
    }
    setAssigningScorer(true);
    try {
      await api.assignScorerByEmail(matchId, trimmed);
      success(
        hadScorer
          ? `Scorer updated (${trimmed}).`
          : `Scorer assigned (${trimmed}). They will see a notification in SportRealm.`,
      );
      setScorerModalMatch(null);
      const updated = await api.tournamentMatches(tournamentId);
      setMatches(updated);
      api.publishChecklist(tournamentId).then(setChecklist).catch(() => {});
    } catch (e) {
      toastError(e);
    } finally {
      setAssigningScorer(false);
    }
  }

  function openScheduleModal(match) {
    setScheduleModalMatch(match);
    setScheduleForm({
      scheduledAt: toLocalDatetimeInput(match.scheduledAt),
      venue: match.venue || '',
    });
  }

  async function saveSchedule(matchId) {
    const wasScheduled = isMatchScheduled(scheduleModalMatch);
    setScheduleSaving(true);
    try {
      const body = {
        scheduledAt: scheduleForm.scheduledAt
          ? new Date(scheduleForm.scheduledAt).toISOString()
          : null,
        venue: scheduleForm.venue || null,
      };
      const updated = await api.rescheduleMatch(matchId, body);
      setMatches((prev) => prev.map((m) => (m.id === matchId ? updated : m)));
      setScheduleModalMatch(null);
      success(wasScheduled ? 'Match rescheduled.' : 'Match scheduled.');
    } catch (e) {
      toastError(e);
    } finally {
      setScheduleSaving(false);
    }
  }

  if (!tournament) {
    return loadFailed ? (
      <p>Tournament not found or failed to load.</p>
    ) : (
      <PageLoader message="Loading tournament" />
    );
  }

  if (!isAdmin) {
    return (
      <>
        <Link to={`/admin/org/${tournament.orgId}`} style={{ color: 'var(--accent)', fontSize: '0.9rem' }}>
          ← Back to {tournamentOrg?.name || 'organization'}
        </Link>
        <h1 style={{ marginTop: '0.5rem' }}>{tournament.name}</h1>
        <div className="card" style={{ marginTop: '1rem' }}>
          <p>
            This tournament belongs to an organization where you only have scorer access.{' '}
            <Link to="/admin" style={{ color: 'var(--accent)' }}>
              View your organizations
            </Link>
            .
          </p>
          <p style={{ color: 'var(--text-muted)' }}>
            You can score matches assigned to you from the links below or from{' '}
            <Link to="/matches?mine=1" style={{ color: 'var(--accent)' }}>
              Matches (yours only)
            </Link>
            .
          </p>
        </div>
        <div className="table-wrap" style={{ marginTop: '1rem' }}>
          <table>
            <thead>
              <tr>
                <th>#</th>
                <th>Match</th>
                <th>Status</th>
                <th>Score</th>
              </tr>
            </thead>
            <tbody>
              {matches.map((m) => (
                <tr key={m.id}>
                  <td>{m.matchNumber}</td>
                  <td>
                    {m.homeTeamName} vs {m.awayTeamName}
                  </td>
                  <td>{m.status}</td>
                  <td>
                    {isMatchScoreLocked(m.status) ? (
                      <Link to={viewScorePath(m.id)} className="btn btn-primary btn-sm">
                        View score
                      </Link>
                    ) : isAssignedScorer(m, user?.id) ? (
                      <Link to={`/score/${m.id}`} className="btn btn-primary btn-sm">
                        Open scorer
                      </Link>
                    ) : (
                      <span className="field-hint">Not assigned</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </>
    );
  }

  return (
    <>
      <AdminBreadcrumb
        items={[
          { label: 'My organizations', to: '/admin' },
          {
            label: tournamentOrg?.name || 'Organization',
            to: tournament?.orgId ? `/admin/org/${tournament.orgId}` : '/admin',
          },
          { label: tournament.name },
        ]}
      />
      <h1 style={{ marginTop: '0.5rem' }}>{tournament.name}</h1>
      <p style={{ color: 'var(--text-muted)' }}>
        {tournament.status} · {tournament.oversPerInnings} overs
        {tournament.ballType ? ` · ${ballTypeLabel(tournament.ballType)}` : ''}
        {tournament.venue ? ` · ${tournament.venue}` : ''}
        {(tournament.startDate || tournament.endDate) ? (
          ` · ${tournament.startDate || '?'} → ${tournament.endDate || '?'}`
        ) : ''}
      </p>

      <div className="tabs">
        {TOURNAMENT_TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            className={tab === t.id ? 'active' : ''}
            onClick={() => selectTab(t.id)}
          >
            {t.label}
          </button>
        ))}
      </div>

      {tab === 'overview' && (
        <>
          {tournament.status === 'DRAFT' && (
            <div className="card tournament-setup-guide">
              <h3 style={{ marginTop: 0 }}>Setup your tournament</h3>
              <ol className="setup-steps-list">
                <li>
                  <button type="button" className="link-btn" onClick={() => selectTab('teams')}>
                    Register teams
                  </button>
                  — search and add existing teams ({registeredTeams.length} so far)
                </li>
                <li>
                  <Link to="/teams" style={{ color: 'var(--accent)' }}>
                    Team rosters
                  </Link>
                  — captains add players on My teams (not here)
                </li>
                <li>
                  <button type="button" className="link-btn" onClick={() => selectTab('fixtures')}>
                    Generate matchups
                  </button>
                  — who plays whom; set date & venue on Matches tab
                </li>
                <li>
                  <button type="button" className="link-btn" onClick={() => selectTab('matches')}>
                    Assign scorers
                  </button>
                  — recommended before first match
                </li>
                <li>Publish when required checklist items are done — then fans can see it publicly</li>
              </ol>
            </div>
          )}
          <div className="card">
            {tournament.slug && (
              <p>
                Public page:{' '}
                {tournament.status === 'DRAFT' ? (
                  <span style={{ color: 'var(--text-muted)' }}>
                    /tournaments/{tournament.slug} (hidden until published)
                  </span>
                ) : (
                  <Link to={`/tournaments/${tournament.slug}`} style={{ color: 'var(--accent)' }}>
                    /tournaments/{tournament.slug}
                  </Link>
                )}
              </p>
            )}
            <p style={{ marginTop: '0.75rem' }}>
              {registeredTeams.length} teams registered · {matches.length} matches
            </p>
            <p style={{ marginTop: '0.5rem', fontSize: '0.9rem', color: 'var(--text-muted)' }}>
              Publishing makes this tournament visible on the public tournaments list and match pages.
              Live scores appear on the home page when matches are in progress.
            </p>
            <Link to={`/admin/org/${tournament.orgId}/wizard?tournament=${tournament.id}`} className="btn btn-secondary btn-sm" style={{ marginTop: '0.75rem' }}>
              Guided setup
            </Link>
          </div>
          {checklist && (
            <div className="card" style={{ marginTop: '1rem' }}>
              <h3>Publish checklist</h3>
              <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
                {checklist.completedCount}/{checklist.totalCount} items complete
                {checklist.readyToPublish ? ' · Ready to publish' : ' · Complete required items to publish'}
              </p>
              <ul className="checklist">
                {checklist.items.map((item) => (
                  <li key={item.id} className={item.done ? 'done' : ''}>
                    <span className="checklist-mark">{item.done ? '✓' : '○'}</span>
                    <div>
                      <strong>
                        {item.label}{' '}
                        {item.required ? (
                          <span className="badge badge-live" style={{ fontSize: '0.7rem', marginLeft: '0.25rem' }}>
                            Required
                          </span>
                        ) : item.id !== 'published' ? (
                          <span className="badge badge-upcoming" style={{ fontSize: '0.7rem', marginLeft: '0.25rem' }}>
                            Recommended
                          </span>
                        ) : null}
                      </strong>
                      <p style={{ margin: '0.15rem 0 0', color: 'var(--text-muted)', fontSize: '0.9rem' }}>
                        {item.hint}
                      </p>
                    </div>
                  </li>
                ))}
              </ul>
              {tournament.status === 'DRAFT' && checklist.readyToPublish && (
                <button
                  type="button"
                  className="btn btn-primary btn-sm"
                  style={{ marginTop: '0.75rem' }}
                  onClick={() =>
                    api
                      .publishTournament(tournamentId)
                      .then(() => {
                        success('Tournament published.');
                        return Promise.all([
                          api.getTournament(tournamentId).then(setTournament),
                          api.publishChecklist(tournamentId).then(setChecklist),
                        ]);
                      })
                      .catch((e) => toastError(e))
                  }
                >
                  Publish tournament
                </button>
              )}
            </div>
          )}
        </>
      )}

      {tab === 'fixtures' && (
        <FixturePlanner
          tournamentId={Number(tournamentId)}
          registeredTeams={registeredTeams}
          canManage={isAdmin}
          initialPlan={tournament?.fixturePlan}
          onMatchesChange={setMatches}
          onGoToTeams={() => selectTab('teams')}
          onTeamsChange={(teams) => {
            if (Array.isArray(teams)) setRegisteredTeams(teams);
            else api.tournamentTeams(tournamentId).then(setRegisteredTeams).catch(toastError);
          }}
          onError={toastError}
        />
      )}

      {tab === 'matches' && (
        <>
          <p className="field-hint" style={{ marginTop: '0.5rem' }}>
            Set date, time, and venue for each match, assign one scorer, then open the scorer pad when
            play starts. Org admins can always score; the assigned scorer handles day-to-day scoring.
          </p>
          {matches.length === 0 && (
            <div className="card empty-state" style={{ marginTop: '0.75rem' }}>
              <h3>No fixtures yet</h3>
              <p>Generate fixtures first using the Fixtures tab.</p>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                style={{ marginTop: '0.5rem' }}
                onClick={() => selectTab('fixtures')}
              >
                Go to Fixtures
              </button>
            </div>
          )}
          {matches.length > 0 && (
          <div className="table-wrap" style={{ marginTop: '0.75rem' }}>
            <table>
              <thead>
                <tr>
                  <th>#</th>
                  <th>Match</th>
                  <th>Ball</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {matches.map((m) => (
                  <tr key={m.id}>
                    <td>{m.matchNumber}</td>
                    <td>
                      {m.homeTeamName} vs {m.awayTeamName}
                      {m.round && (
                        <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>{m.round}</div>
                      )}
                      {formatMatchWhen(m.scheduledAt) ? (
                        <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                          {formatMatchWhen(m.scheduledAt)}
                          {m.venue ? ` · ${m.venue}` : ''}
                        </div>
                      ) : (
                        <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                          Not scheduled{m.venue ? ` · ${m.venue}` : ''}
                        </div>
                      )}
                      <Link
                        to={`/matches/${m.id}`}
                        style={{ fontSize: '0.85rem', color: 'var(--accent)' }}
                        title="Opens the public match page fans see (scores, scorecard, live updates)"
                      >
                        View public page →
                      </Link>
                    </td>
                    <td>
                      {m.matchKind === 'FRIENDLY' ? (
                        m.status !== 'COMPLETED' && m.status !== 'LIVE' && m.status !== 'INNINGS_BREAK' && m.status !== 'SUPER_OVER_BREAK' ? (
                          <select
                            className="match-ball-type-select"
                            value={m.ballType || m.effectiveBallType || 'TENNIS'}
                            onChange={async (e) => {
                              try {
                                await api.updateMatchBallType(m.id, e.target.value);
                                const updated = await api.tournamentMatches(tournamentId);
                                setMatches(updated);
                                success('Ball type updated.');
                              } catch (err) {
                                toastError(err);
                              }
                            }}
                          >
                            {BALL_TYPES.map((b) => (
                              <option key={b.value} value={b.value}>
                                {b.label}
                              </option>
                            ))}
                          </select>
                        ) : (
                          ballTypeLabel(m.effectiveBallType)
                        )
                      ) : (
                        <span title="Set at tournament level">{ballTypeLabel(m.effectiveBallType || tournament.ballType)}</span>
                      )}
                    </td>
                    <td>{m.status}</td>
                    <td>
                      <div className="match-actions">
                        {isMatchScoreLocked(m.status) ? (
                          <Link to={viewScorePath(m.id)} className="btn btn-primary btn-sm">
                            View score
                          </Link>
                        ) : (isAssignedScorer(m, user?.id) || isAdmin) ? (
                          <Link to={`/score/${m.id}`} className="btn btn-primary btn-sm">
                            Score
                          </Link>
                        ) : (
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            disabled
                            title="Only assigned scorers can open the scorer pad"
                          >
                            Score
                          </button>
                        )}
                        {!isMatchScoreLocked(m.status) && (
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => openScheduleModal(m)}
                          >
                            {isMatchScheduled(m) ? 'Reschedule' : 'Schedule'}
                          </button>
                        )}
                        {!isMatchScoreLocked(m.status) && (
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => setScorerModalMatch(m)}
                          >
                            {m.scorers?.length ? 'Update scorer' : 'Assign scorer'}
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          )}

        </>
      )}

      <Modal
        open={!!scheduleModalMatch}
        title={
          scheduleModalMatch && isMatchScheduled(scheduleModalMatch)
            ? 'Reschedule match'
            : 'Schedule match'
        }
        onClose={() => setScheduleModalMatch(null)}
      >
        {scheduleModalMatch && (
          <>
            <p style={{ marginTop: 0, color: 'var(--text-muted)' }}>
              {scheduleModalMatch.homeTeamName} vs {scheduleModalMatch.awayTeamName}
            </p>
            <div className="field">
              <label>Date & time</label>
              <input
                type="datetime-local"
                value={scheduleForm.scheduledAt}
                onChange={(e) =>
                  setScheduleForm({ ...scheduleForm, scheduledAt: e.target.value })
                }
              />
            </div>
            <div className="field">
              <label>Venue / ground</label>
              <input
                value={scheduleForm.venue}
                onChange={(e) => setScheduleForm({ ...scheduleForm, venue: e.target.value })}
                placeholder="e.g. College Ground A"
              />
            </div>
            <div className="form-actions">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setScheduleModalMatch(null)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-primary btn-sm"
                disabled={scheduleSaving}
                onClick={() => saveSchedule(scheduleModalMatch.id)}
              >
                {scheduleSaving ? 'Saving…' : 'Save'}
              </button>
            </div>
          </>
        )}
      </Modal>

      <ScorerAssignModal
        open={!!scorerModalMatch}
        match={scorerModalMatch}
        assigning={assigningScorer}
        onClose={() => setScorerModalMatch(null)}
        onAssign={(email) => assignScorerByEmail(scorerModalMatch?.id, email)}
        searchCandidates={(q) => api.searchScorerCandidates(tournamentId, q)}
      />

      {tab === 'teams' && (
        <div className="card">
          <h3>Registered teams</h3>
          <p style={{ color: 'var(--text-muted)', marginTop: 0 }}>
            Register existing teams for this tournament. Create teams and manage player rosters on{' '}
            <Link to="/teams" style={{ color: 'var(--accent)' }}>
              My teams
            </Link>
            . Remove teams while the tournament is still in draft.
          </p>
          <TeamSearchPanel
            tournamentId={Number(tournamentId)}
            registeredTeams={registeredTeams}
            canRemove={tournament.status === 'DRAFT'}
            onRegistered={() =>
              api.tournamentTeams(tournamentId).then(setRegisteredTeams).catch(toastError)
            }
            onRemoved={(teamId) =>
              setRegisteredTeams((prev) => prev.filter((t) => regTeamId(t) !== teamId))
            }
            onError={toastError}
          />
        </div>
      )}

      {tab === 'standings' && (
        <TournamentStandingsPanel
          standings={standings}
          groupStandings={groupStandings}
          matches={matches}
          registeredTeamCount={registeredTeams.length}
          fixtureFormat={tournament?.fixturePlan?.format}
        />
      )}

      {tab === 'leaderboards' && (
        <TournamentLeaderboardsPanel
          battingLeaders={battingLeaders}
          bowlingLeaders={bowlingLeaders}
          catchesLeaders={catchesLeaders}
          mvpLeaders={mvpLeaders}
        />
      )}
    </>
  );
}
