import { Routes, Route, Navigate, useLocation } from 'react-router-dom';
import Layout from './components/Layout';
import Home from './pages/Home';
import Live from './pages/Live';
import Matches from './pages/Matches';
import Auth from './pages/Auth';
import Profile from './pages/Profile';
import PlayerProfile from './pages/PlayerProfile';
import Teams from './pages/Teams';
import TeamProfile from './pages/TeamProfile';
import Admin from './pages/Admin';
import TournamentPublic from './pages/TournamentPublic';
import MatchPublic from './pages/MatchPublic';
import Scorer from './pages/Scorer';
import StartMatch from './pages/StartMatch';
import VerifyEmail from './pages/VerifyEmail';
import { useAuth } from './context/AuthContext';
import PageLoader from './components/PageLoader';

function Protected({ children }) {
  const { isAuthenticated, authReady } = useAuth();
  const location = useLocation();

  if (!authReady) {
    return <PageLoader />;
  }

  if (!isAuthenticated) {
    const redirect = encodeURIComponent(location.pathname + location.search);
    return <Navigate to={`/login?redirect=${redirect}`} replace />;
  }

  return children;
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Auth />} />
      <Route path="/verify-email" element={<VerifyEmail />} />
      <Route path="/register" element={<Navigate to="/login?mode=signup" replace />} />
      <Route
        element={
          <Protected>
            <Layout />
          </Protected>
        }
      >
        <Route index element={<Home />} />
        <Route path="live" element={<Live />} />
        <Route path="matches" element={<Matches />} />
        <Route path="matches/start" element={<StartMatch />} />
        <Route path="profile" element={<Profile />} />
        <Route path="teams" element={<Teams />} />
        <Route path="teams/:id" element={<TeamProfile />} />
        <Route path="tournaments/:slug" element={<TournamentPublic />} />
        <Route path="players/:id" element={<PlayerProfile />} />
        <Route path="matches/:id" element={<MatchPublic />} />
        <Route path="admin/*" element={<Admin />} />
        <Route path="score/:matchId/*" element={<Scorer />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
