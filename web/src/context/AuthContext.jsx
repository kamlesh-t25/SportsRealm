import { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { api, clearAuth, getStoredUser, getToken, setAuth } from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => getStoredUser());
  const [token, setToken] = useState(() => localStorage.getItem('sportrealm_token'));
  const [authReady, setAuthReady] = useState(() => !getToken());

  useEffect(() => {
    function refreshFromStorage() {
      setUser(getStoredUser());
      setToken(getToken());
    }
    window.addEventListener('sportrealm-auth-updated', refreshFromStorage);
    return () => window.removeEventListener('sportrealm-auth-updated', refreshFromStorage);
  }, []);

  useEffect(() => {
    const storedToken = getToken();
    if (!storedToken) {
      setAuthReady(true);
      return;
    }
    api
      .me()
      .then((u) => {
        setAuth(storedToken, u);
        setUser(u);
      })
      .catch((err) => {
        // Only wipe the token if the server explicitly rejects it (401).
        // A network error (backend down/restarting) or 5xx means the token
        // may still be valid — don't log the user out for a transient failure.
        if (err.status === 401) {
          clearAuth();
          setToken(null);
          setUser(null);
        }
      })
      .finally(() => setAuthReady(true));
  }, []);

  const value = useMemo(
    () => ({
      user,
      token,
      authReady,
      isAuthenticated: !!token,
      async login(email, password) {
        const res = await api.login({ email, password });
        setAuth(res.token, res.user);
        setToken(res.token);
        setUser(res.user);
        return res.user;
      },
      async loginWithGoogle(idToken) {
        const res = await api.loginWithGoogle({ idToken });
        setAuth(res.token, res.user);
        setToken(res.token);
        setUser(res.user);
        return res.user;
      },
      async register(email, password, displayName) {
        const res = await api.register({ email, password, displayName });
        setAuth(res.token, res.user);
        setToken(res.token);
        setUser(res.user);
        return res.user;
      },
      logout() {
        clearAuth();
        setToken(null);
        setUser(null);
      },
    }),
    [user, token, authReady]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
