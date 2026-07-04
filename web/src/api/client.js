const API_BASE = import.meta.env.VITE_API_URL || '/api';

export function getToken() {
  return localStorage.getItem('sportrealm_token');
}

export function setAuth(token, user) {
  localStorage.setItem('sportrealm_token', token);
  localStorage.setItem('sportrealm_user', JSON.stringify(user));
}

export function clearAuth() {
  localStorage.removeItem('sportrealm_token');
  localStorage.removeItem('sportrealm_user');
}

export function getStoredUser() {
  try {
    return JSON.parse(localStorage.getItem('sportrealm_user'));
  } catch {
    return null;
  }
}

async function request(path, options = {}) {
  const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;

  let res;
  try {
    res = await fetch(`${API_BASE}${path}`, { ...options, headers });
  } catch {
    throw new Error('Unable to reach the server. Check that SportRealm API is running.');
  }
  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = { message: text };
    }
  }
  if (!res.ok) {
    const hadToken = !!token;
    // Clear session only when the token itself is confirmed invalid/expired:
    // - /auth/me explicitly rejected the token (server said "you are not logged in")
    // - Filter returned "Session expired" (JwtAuthFilter rejected the token signature)
    // Do NOT wipe the token for action-level 401s like "scorer access denied" or
    // "not a member" — those are permission errors, not auth failures.
    const isAuthEndpoint = path === '/auth/me';
    const isTokenExpired = data?.message === 'Session expired. Please log in again.';
    if (res.status === 401 && hadToken && (isAuthEndpoint || isTokenExpired)) {
      clearAuth();
      window.dispatchEvent(new Event('sportrealm-auth-updated'));
    }
    const err = new Error(data?.message || `Request failed (${res.status})`);
    err.status = res.status;
    if (data?.code) err.code = data.code;
    throw err;
  }
  return data;
}

/** Ensures list endpoints that support paging always return a PageResponse shape. */
function asPage(data, page = 0, size = 8) {
  if (Array.isArray(data)) {
    const total = data.length;
    return {
      items: data,
      page: 0,
      size: total,
      total,
      totalPages: Math.max(1, Math.ceil(total / size) || 1),
    };
  }
  if (data && Array.isArray(data.items)) {
    return {
      items: data.items,
      page: data.page ?? page,
      size: data.size ?? size,
      total: data.total ?? data.items.length,
      totalPages: data.totalPages ?? 1,
    };
  }
  return { items: [], page, size, total: 0, totalPages: 1 };
}

export const api = {
  health: () => request('/health'),
  register: (body) => request('/auth/register', { method: 'POST', body: JSON.stringify(body) }),
  login: (body) => request('/auth/login', { method: 'POST', body: JSON.stringify(body) }),
  loginWithGoogle: (body) => request('/auth/google', { method: 'POST', body: JSON.stringify(body) }),
  me: () => request('/auth/me'),
  updateProfile: (body) => request('/auth/me', { method: 'PATCH', body: JSON.stringify(body) }),
  verifyEmail: (token) => request(`/auth/verify-email?token=${encodeURIComponent(token)}`),
  resendVerification: (email) =>
    request('/auth/resend-verification', { method: 'POST', body: JSON.stringify({ email }) }),
  organizations: () => request('/organizations'),
  createOrg: (body) => request('/organizations', { method: 'POST', body: JSON.stringify(body) }),
  searchOrgMembers: (orgId, q) =>
    request(`/organizations/${orgId}/members/search?q=${encodeURIComponent(q)}`),
  tournaments: (orgId) => request(`/organizations/${orgId}/tournaments`),
  createTournament: (orgId, body) =>
    request(`/organizations/${orgId}/tournaments`, { method: 'POST', body: JSON.stringify(body) }),
  publishTournament: (id) => request(`/tournaments/${id}/publish`, { method: 'POST' }),
  createTeam: (body) => request('/teams', { method: 'POST', body: JSON.stringify(body) }),
  getTeam: (teamId) => request(`/teams/${teamId}`),
  updateTeam: (teamId, body) =>
    request(`/teams/${teamId}`, { method: 'PATCH', body: JSON.stringify(body) }),
  deleteTeam: (teamId) => request(`/teams/${teamId}`, { method: 'DELETE' }),
  myTeams: () => request('/teams/mine'),
  myTeamsSection: (section, page = 0, size = 8) =>
    request(`/teams/mine?section=${encodeURIComponent(section)}&page=${page}&size=${size}`),
  searchTeams: (q) => request(`/teams/search?q=${encodeURIComponent(q)}`),
  searchTeamsPaged: async (q, page = 0, size = 8, excludeTournamentId) => {
    const params = new URLSearchParams({
      q,
      paged: 'true',
      page: String(page),
      size: String(size),
    });
    if (excludeTournamentId != null) {
      params.set('excludeTournamentId', String(excludeTournamentId));
    }
    return asPage(await request(`/teams/search?${params}`), page, size);
  },
  joinTeam: (teamId) => request(`/teams/${teamId}/join`, { method: 'POST' }),
  pendingTeamJoinRequests: () => request('/teams/mine/pending-requests'),
  searchUsersForInvite: (q) =>
    request(`/teams/user-search?q=${encodeURIComponent(q)}`),
  searchUsersForInvitePaged: async (q, page = 0, size = 8) =>
    asPage(
      await request(
        `/teams/user-search?q=${encodeURIComponent(q)}&paged=true&page=${page}&size=${size}`
      ),
      page,
      size
    ),
  teamMembers: (teamId) => request(`/teams/${teamId}/members`),
  teamMembersPaged: async (teamId, { status, q, page = 0, size = 8 } = {}) => {
    const params = new URLSearchParams({
      paged: 'true',
      page: String(page),
      size: String(size),
    });
    if (status) params.set('status', status);
    if (q) params.set('q', q);
    return asPage(await request(`/teams/${teamId}/members?${params}`), page, size);
  },
  addTeamMember: (teamId, email) =>
    request(`/teams/${teamId}/members`, {
      method: 'POST',
      body: JSON.stringify({ email }),
    }),
  approveTeamMember: (teamId, userId) =>
    request(`/teams/${teamId}/members/${userId}/approve`, { method: 'POST' }),
  rejectTeamMember: (teamId, userId) =>
    request(`/teams/${teamId}/members/${userId}`, { method: 'DELETE' }),
  tournamentTeams: (tournamentId) => request(`/tournaments/${tournamentId}/teams`),
  players: (orgId, params = {}) => {
    const q = new URLSearchParams();
    if (params.sortBy) q.set('sortBy', params.sortBy);
    if (params.role) q.set('role', params.role);
    const qs = q.toString();
    return request(`/organizations/${orgId}/players${qs ? `?${qs}` : ''}`);
  },
  createPlayer: (orgId, body) =>
    request(`/organizations/${orgId}/players`, { method: 'POST', body: JSON.stringify(body) }),
  updatePlayer: (orgId, playerId, body) =>
    request(`/organizations/${orgId}/players/${playerId}`, {
      method: 'PATCH',
      body: JSON.stringify(body),
    }),
  playerProfile: (id) => request(`/players/${id}/profile`),
  playerMe: () => request('/players/me'),
  recentForm: () => request('/players/me/recent-form'),
  tournamentStats: (params = {}) => {
    const q = new URLSearchParams();
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    const qs = q.toString();
    return request(`/players/me/tournament-stats${qs ? `?${qs}` : ''}`).then((data) =>
      asPage(data, params.page ?? 0, params.size ?? 5)
    );
  },
  playerAwards: (params = {}) => {
    const q = new URLSearchParams();
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    const qs = q.toString();
    return request(`/players/me/awards${qs ? `?${qs}` : ''}`).then((data) =>
      asPage(data, params.page ?? 0, params.size ?? 5)
    );
  },
  publicPlayerAwards: (id, params = {}) => {
    const q = new URLSearchParams();
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    const qs = q.toString();
    return request(`/public/players/${id}/awards${qs ? `?${qs}` : ''}`).then((data) =>
      asPage(data, params.page ?? 0, params.size ?? 5)
    );
  },
  updatePlayerProfile: (id, body) =>
    request(`/players/${id}/profile`, { method: 'PATCH', body: JSON.stringify(body) }),
  claimPlayer: (id) => request(`/players/${id}/claim`, { method: 'POST' }),
  publicPlayerProfile: (id) => request(`/public/players/${id}`),
  publicTeamProfile: (id) => request(`/public/teams/${id}`),
  publicPlayerRecentForm: (id) => request(`/public/players/${id}/recent-form`),
  publicPlayerTournamentStats: (id, params = {}) => {
    const q = new URLSearchParams();
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    const qs = q.toString();
    return request(`/public/players/${id}/tournament-stats${qs ? `?${qs}` : ''}`).then((data) =>
      asPage(data, params.page ?? 0, params.size ?? 5)
    );
  },
  playerRecentForm: (id) => request(`/players/${id}/recent-form`),
  playerTournamentStats: (id, params = {}) => {
    const q = new URLSearchParams();
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    const qs = q.toString();
    return request(`/players/${id}/tournament-stats${qs ? `?${qs}` : ''}`).then((data) =>
      asPage(data, params.page ?? 0, params.size ?? 5)
    );
  },
  playerAwardsById: (id, params = {}) => {
    const q = new URLSearchParams();
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    const qs = q.toString();
    return request(`/players/${id}/awards${qs ? `?${qs}` : ''}`).then((data) =>
      asPage(data, params.page ?? 0, params.size ?? 5)
    );
  },
  playerRoles: () => request('/public/player-roles'),
  registerTeam: (tournamentId, teamId) =>
    request(`/tournaments/${tournamentId}/teams`, {
      method: 'POST',
      body: JSON.stringify({ teamId }),
    }),
  registerTeamsBulk: (tournamentId, teamIds) =>
    request(`/tournaments/${tournamentId}/teams/bulk`, {
      method: 'POST',
      body: JSON.stringify({ teamIds }),
    }),
  unregisterTeam: (tournamentId, teamId) =>
    request(`/tournaments/${tournamentId}/teams/${teamId}`, { method: 'DELETE' }),
  addSquad: (tournamentId, teamId, playerId) =>
    request(`/tournaments/${tournamentId}/squads`, {
      method: 'POST',
      body: JSON.stringify({ teamId, playerId }),
    }),
  squad: (tournamentId, teamId) =>
    request(`/tournaments/${tournamentId}/squads?teamId=${teamId}`),
  generateFixtures: (tournamentId, body = {}) =>
    request(`/tournaments/${tournamentId}/fixtures/generate`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  getFixturePlan: (tournamentId) => request(`/tournaments/${tournamentId}/fixture-plan`),
  saveFixturePlan: (tournamentId, body, options = {}) => {
    const q = new URLSearchParams();
    if (options.rebalanceGroups) q.set('rebalanceGroups', 'true');
    const qs = q.toString();
    return request(`/tournaments/${tournamentId}/fixture-plan${qs ? `?${qs}` : ''}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    });
  },
  rebalanceTournamentGroups: (tournamentId, force = true) =>
    request(
      `/tournaments/${tournamentId}/teams/rebalance-groups?force=${force ? 'true' : 'false'}`,
      { method: 'POST' }
    ),
  updateGroupSettings: (tournamentId, body) =>
    request(`/tournaments/${tournamentId}/groups/settings`, {
      method: 'PATCH',
      body: JSON.stringify(body),
    }),
  previewFixtures: (tournamentId) => request(`/tournaments/${tournamentId}/fixtures/preview`),
  assignTeamGroup: (tournamentId, teamId, groupName) =>
    request(`/tournaments/${tournamentId}/teams/${teamId}/group`, {
      method: 'PATCH',
      body: JSON.stringify({ groupName }),
    }),
  createTournamentMatch: (tournamentId, body) =>
    request(`/tournaments/${tournamentId}/matches`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  updateTournamentMatch: (tournamentId, matchId, body) =>
    request(`/tournaments/${tournamentId}/matches/${matchId}`, {
      method: 'PATCH',
      body: JSON.stringify(body),
    }),
  deleteTournamentMatch: (tournamentId, matchId) =>
    request(`/tournaments/${tournamentId}/matches/${matchId}`, { method: 'DELETE' }),
  groupedStandings: (tournamentId) => request(`/tournaments/${tournamentId}/standings/groups`),
  tournamentMatches: (tournamentId) => request(`/tournaments/${tournamentId}/matches`),
  searchScorerCandidates: (tournamentId, q) =>
    request(`/tournaments/${tournamentId}/scorer-search?q=${encodeURIComponent(q)}`),
  getTournament: (tournamentId) => request(`/tournaments/${tournamentId}`),
  updateTournament: (tournamentId, body) =>
    request(`/tournaments/${tournamentId}`, { method: 'PATCH', body: JSON.stringify(body) }),
  publishChecklist: (tournamentId) => request(`/tournaments/${tournamentId}/publish-checklist`),
  lookupUser: (orgId, email) =>
    request(`/organizations/${orgId}/users/lookup?email=${encodeURIComponent(email)}`),
  createPlayerFromEmail: (orgId, email) =>
    request(
      `/organizations/${orgId}/players/from-email?email=${encodeURIComponent(email)}`,
      { method: 'POST' }
    ),
  standings: (tournamentId) => request(`/tournaments/${tournamentId}/standings`),
  battingLeaderboard: (tournamentId) => request(`/tournaments/${tournamentId}/leaderboard/batting`),
  bowlingLeaderboard: (tournamentId) => request(`/tournaments/${tournamentId}/leaderboard/bowling`),
  catchesLeaderboard: (tournamentId) => request(`/tournaments/${tournamentId}/leaderboard/catches`),
  mvpLeaderboard: (tournamentId) => request(`/tournaments/${tournamentId}/leaderboard/mvp`),
  assignScorer: (matchId, userId) =>
    request(`/matches/${matchId}/officials`, {
      method: 'POST',
      body: JSON.stringify({ userId }),
    }),
  assignScorerByEmail: (matchId, email) =>
    request(`/matches/${matchId}/officials/by-email`, {
      method: 'POST',
      body: JSON.stringify({ email }),
    }),
  searchMatchScorerCandidates: (matchId, q) =>
    request(`/matches/${matchId}/scorer-candidates?q=${encodeURIComponent(q)}`),
  searchQuickMatchScorerCandidates: (q) =>
    request(`/quick-matches/scorer-candidates?q=${encodeURIComponent(q)}`),
  generatePlayoffs: (tournamentId) =>
    request(`/tournaments/${tournamentId}/fixtures/playoffs`, { method: 'POST' }),
  notifications: () => request('/notifications'),
  notificationUnreadCount: () => request('/notifications/unread-count'),
  markNotificationRead: (id) => request(`/notifications/${id}/read`, { method: 'PATCH' }),
  markAllNotificationsRead: () => request('/notifications/read-all', { method: 'POST' }),
  finalizeMatch: (matchId) => request(`/matches/${matchId}/finalize`, { method: 'POST' }),
  voidMatchResult: (matchId, force = false) =>
    request(`/matches/${matchId}/void-result?force=${force ? 'true' : 'false'}`, { method: 'POST' }),
  createQuickMatch: (body) =>
    request('/quick-matches', { method: 'POST', body: JSON.stringify(body) }),
  updateMatchBallType: (matchId, ballType) =>
    request(`/quick-matches/${matchId}/ball-type`, {
      method: 'PATCH',
      body: JSON.stringify({ ballType }),
    }),
  startSuperOver: (matchId, body) =>
    request(`/matches/${matchId}/super-over/start`, { method: 'POST', body: JSON.stringify(body) }),
  toss: (matchId, body) =>
    request(`/matches/${matchId}/toss`, { method: 'POST', body: JSON.stringify(body) }),
  playingXi: (matchId) => request(`/matches/${matchId}/playing-xi`),
  savePlayingXi: (matchId, body) =>
    request(`/matches/${matchId}/playing-xi`, { method: 'PUT', body: JSON.stringify(body) }),
  startInnings: (matchId, body) =>
    request(`/matches/${matchId}/innings/start`, { method: 'POST', body: JSON.stringify(body) }),
  ball: (matchId, body) =>
    request(`/matches/${matchId}/balls`, { method: 'POST', body: JSON.stringify(body) }),
  retireBatsman: (matchId, body) =>
    request(`/matches/${matchId}/retire`, { method: 'POST', body: JSON.stringify(body) }),
  celebrationPreview: (matchId, body) =>
    request(`/matches/${matchId}/celebration-preview`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  selectBowler: (matchId, body) =>
    request(`/matches/${matchId}/bowler`, { method: 'POST', body: JSON.stringify(body) }),
  undoBall: (matchId) => request(`/matches/${matchId}/balls/last`, { method: 'DELETE' }),
  rain: (matchId, body) =>
    request(`/matches/${matchId}/rain`, { method: 'POST', body: JSON.stringify(body) }),
  pauseMatch: (matchId, body) =>
    request(`/matches/${matchId}/pause`, { method: 'POST', body: JSON.stringify(body) }),
  resumeMatch: (matchId) =>
    request(`/matches/${matchId}/resume`, { method: 'POST' }),
  abandonMatch: (matchId, body) =>
    request(`/matches/${matchId}/abandon`, { method: 'POST', body: JSON.stringify(body) }),
  editScorecard: (matchId, body) =>
    request(`/matches/${matchId}/score-edit`, { method: 'POST', body: JSON.stringify(body) }),
  rescheduleMatch: (matchId, body) =>
    request(`/matches/${matchId}/schedule`, { method: 'PATCH', body: JSON.stringify(body) }),
  myMatches: () => request('/matches/mine'),
  match: (matchId) => request(`/matches/${matchId}`),
  scoreboard: (matchId) => request(`/matches/${matchId}/scoreboard`),
  publicLive: (params = {}) => {
    const q = new URLSearchParams();
    if (params.tournamentId) q.set('tournamentId', params.tournamentId);
    if (params.mine) q.set('mine', 'true');
    const qs = q.toString();
    return request(`/public/live${qs ? `?${qs}` : ''}`);
  },
  publicMatches: (params = {}) => {
    const q = new URLSearchParams();
    if (params.period && params.period !== 'all') q.set('period', params.period);
    if (params.tournamentId) q.set('tournamentId', params.tournamentId);
    if (params.mine) q.set('mine', 'true');
    const qs = q.toString();
    return request(`/public/matches${qs ? `?${qs}` : ''}`);
  },
  publicMatch: (id) => request(`/public/matches/${id}`, { cache: 'no-store' }),
  publicBallFeed: (id, params = {}) => {
    const q = new URLSearchParams();
    if (params.innings != null) q.set('innings', String(params.innings));
    if (params.page != null) q.set('page', String(params.page));
    if (params.size != null) q.set('size', String(params.size));
    if (params.latest) q.set('latest', 'true');
    const qs = q.toString();
    return request(`/public/matches/${id}/ball-feed${qs ? `?${qs}` : ''}`, { cache: 'no-store' });
  },
  publicScoreboard: (id) => request(`/public/matches/${id}/scoreboard`, { cache: 'no-store' }),
  publicTournament: (slug) => request(`/public/tournaments/${slug}`),
  publicTournaments: () => request('/public/tournaments'),
  publicTournamentMatches: (slug) => request(`/public/tournaments/${slug}/matches`),
  publicTournamentMatchSummaries: (slug) =>
    request(`/public/tournaments/${slug}/match-summaries`),
  publicStandings: (slug) => request(`/public/tournaments/${slug}/standings`),
  publicGroupedStandings: (slug) => request(`/public/tournaments/${slug}/standings/groups`),
  publicBattingLeaderboard: (slug) => request(`/public/tournaments/${slug}/leaderboard/batting`),
  publicBowlingLeaderboard: (slug) => request(`/public/tournaments/${slug}/leaderboard/bowling`),
};

export function wsUrl(matchId) {
  const proto = window.location.protocol === 'https:' ? 'wss' : 'ws';
  const host = import.meta.env.VITE_WS_HOST || window.location.host;
  return `${proto}://${host}/ws/matches/${matchId}`;
}
