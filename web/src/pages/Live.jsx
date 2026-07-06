import { Navigate } from 'react-router-dom';

/** Live page now lives under Matches with period=live */
export default function Live() {
  return <Navigate to="/matches?period=live" replace />;
}
