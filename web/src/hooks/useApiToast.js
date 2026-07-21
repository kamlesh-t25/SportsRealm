import { useCallback, useMemo } from 'react';
import { useToast } from '../context/ToastContext';

export function useApiToast() {
  const toast = useToast();

  const error = useCallback(
    (err, fallback = 'Something went wrong') => {
      const message = typeof err === 'string' ? err : err?.message || fallback;
      toast.error(message);
      return message;
    },
    [toast]
  );

  return useMemo(
    () => ({
      success: toast.success,
      info: toast.info,
      error,
    }),
    [toast, error]
  );
}
