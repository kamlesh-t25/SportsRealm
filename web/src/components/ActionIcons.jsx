function EditIcon() {
  return (
    <svg viewBox="0 0 20 20" aria-hidden="true" className="action-icon-svg">
      <path
        d="M13.13 2.87a1.75 1.75 0 0 1 2.47 2.47l-8.4 8.4-3.3.83.83-3.3 8.4-8.4Z"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        strokeLinejoin="round"
      />
      <path
        d="M11.5 4.5 15.5 8.5"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
    </svg>
  );
}

function DeleteIcon() {
  return (
    <svg viewBox="0 0 20 20" aria-hidden="true" className="action-icon-svg">
      <path
        d="M4.5 6.5h11"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
      <path
        d="M8 6.5V5a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v1.5"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        strokeLinecap="round"
      />
      <path
        d="M6.5 6.5 7.2 15a1.5 1.5 0 0 0 1.5 1.3h2.6a1.5 1.5 0 0 0 1.5-1.3l.7-8.5"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function IconActionButton({
  action = 'edit',
  label,
  variant = 'secondary',
  danger = false,
  className = '',
  disabled = false,
  onClick,
  type = 'button',
}) {
  const Icon = action === 'delete' ? DeleteIcon : EditIcon;
  const btnClass = danger ? 'btn-danger' : `btn-${variant}`;

  return (
    <button
      type={type}
      className={`btn btn-icon btn-sm ${btnClass} ${className}`.trim()}
      onClick={onClick}
      disabled={disabled}
      aria-label={label}
      title={label}
    >
      <Icon />
      <span className="sr-only">{label}</span>
    </button>
  );
}
