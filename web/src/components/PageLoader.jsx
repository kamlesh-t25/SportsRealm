/**
 * Centered loading indicator for full-page and in-section fetch states.
 * @param {{ message?: string, variant?: 'screen' | 'inline' | 'compact', className?: string }} props
 */
export default function PageLoader({ message, variant = 'screen', className = '' }) {
  const variantClass =
    variant === 'inline'
      ? 'page-loader--inline'
      : variant === 'compact'
        ? 'page-loader--compact'
        : 'page-loader--screen';

  return (
    <div
      className={`page-loader ${variantClass}${className ? ` ${className}` : ''}`}
      role="status"
      aria-live="polite"
      aria-busy="true"
      aria-label={message || 'Loading'}
    >
      <span className="page-loader-spinner" aria-hidden="true" />
      {message ? <p className="page-loader-message">{message}</p> : null}
    </div>
  );
}
