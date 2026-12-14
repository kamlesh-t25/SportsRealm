import { getAvatarColor, getInitials } from '../utils/avatar';
import PlayerRoleBadge, { CaptainBadge } from './PlayerRoleBadge';

export default function Avatar({ name, photoUrl, size = 40, className = '' }) {
  const initials = getInitials(name);
  const color = getAvatarColor(name);
  const style = {
    width: size,
    height: size,
    fontSize: Math.max(12, Math.round(size * 0.38)),
  };

  if (photoUrl) {
    return (
      <img
        src={photoUrl}
        alt={name || 'Profile'}
        className={`avatar avatar-img ${className}`}
        style={style}
        referrerPolicy="no-referrer"
      />
    );
  }

  return (
    <span
      className={`avatar avatar-initials ${className}`}
      style={{ ...style, backgroundColor: color }}
      aria-hidden="true"
    >
      {initials}
    </span>
  );
}

export function UserRow({
  name,
  photoUrl,
  subtitle,
  primaryRole,
  primaryRoleLabel,
  bowlingStyle,
  teamRole,
  onClick,
  children,
}) {
  const showCaptain = teamRole === 'CAPTAIN';
  const interactive = typeof onClick === 'function';

  const content = (
    <>
      <Avatar name={name} photoUrl={photoUrl} size={44} />
      <div className="user-row-body">
        <strong>{name}</strong>
        {(showCaptain || primaryRole || primaryRoleLabel || subtitle) && (
          <div className="user-row-meta">
            {showCaptain && <CaptainBadge />}
            <PlayerRoleBadge
              role={primaryRole}
              label={primaryRoleLabel}
              bowlingStyle={bowlingStyle}
            />
            {subtitle && !primaryRole && !primaryRoleLabel && !showCaptain && (
              <span className="user-row-sub">{subtitle}</span>
            )}
            {subtitle && (primaryRole || primaryRoleLabel || showCaptain) && (
              <span className="user-row-sub user-row-sub--muted">{subtitle}</span>
            )}
          </div>
        )}
      </div>
      {children}
      {interactive ? <span className="user-row-chevron" aria-hidden="true">›</span> : null}
    </>
  );

  if (interactive) {
    return (
      <button type="button" className="user-row user-row--clickable" onClick={onClick}>
        {content}
      </button>
    );
  }

  return <div className="user-row">{content}</div>;
}
