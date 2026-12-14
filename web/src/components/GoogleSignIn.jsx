import { GoogleLogin } from '@react-oauth/google';
import { useAuth } from '../context/AuthContext';

const GOOGLE_CLIENT_ID = import.meta.env.VITE_GOOGLE_CLIENT_ID || '';

export default function GoogleSignIn({ onSuccess, onError }) {
  if (!GOOGLE_CLIENT_ID) {
    return null;
  }

  return (
    <div style={{ display: 'grid', placeItems: 'center' }}>
      <GoogleLogin
        onSuccess={async (response) => {
          try {
            await onSuccess(response.credential);
          } catch (err) {
            onError?.(err.message || 'Google sign-in failed');
          }
        }}
        onError={() => onError?.('Google sign-in was cancelled or failed')}
        theme="outline"
        size="large"
        text="continue_with"
        shape="rectangular"
        width="100%"
      />
    </div>
  );
}

export function useGoogleEnabled() {
  return !!GOOGLE_CLIENT_ID;
}
