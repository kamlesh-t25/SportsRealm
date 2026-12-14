import { CricketRoleIcon } from './CricketRoleIcons';
import { roleModifierClasses, roleShortLabel } from '../utils/playerRoles';

export function PlayerRoleIcon({ role, bowlingStyle, className = '' }) {
  if (!role) return null;
  return (
    <span className={`player-role-icon ${className}`.trim()} aria-hidden="true">
      <CricketRoleIcon role={role} bowlingStyle={bowlingStyle} />
    </span>
  );
}

export default function PlayerRoleBadge({
  role,
  label,
  bowlingStyle,
  size = 'sm',
  showLabel = true,
  showIcon = true,
  className = '',
}) {
  if (!role && !label) return null;
  const text = label || roleShortLabel(role);
  if (!text || text === '—') return null;

  const roleClass = roleModifierClasses(role, bowlingStyle, 'player-role-badge');

  return (
    <span
      className={`player-role-badge player-role-badge--${size} ${roleClass} ${className}`.trim()}
      title={text}
    >
      {showIcon && role && <PlayerRoleIcon role={role} bowlingStyle={bowlingStyle} />}
      {showLabel && <span className="player-role-text">{text}</span>}
    </span>
  );
}

export function CaptainBadge() {
  return (
    <span className="badge badge-role badge-captain" title="Team captain">
      Captain
    </span>
  );
}
