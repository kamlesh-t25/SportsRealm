import { bowlerVariant } from '../utils/playerRoles';

/** Side-profile cricket bat: narrow handle + wide angled blade (not a pad). */
function BatsmanIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className="player-role-icon-svg">
      <rect x="9.2" y="14.5" width="2.4" height="7.5" rx="0.9" fill="currentColor" />
      <path
        d="M10.8 14.5 L12 13 L13.5 4.2 C13.9 2.8 15.2 2.2 16.8 2.6 C18.8 3.2 19.6 5.2 19 7.4 L17.4 12.8 L16.6 20.2 L11.2 19.6 Z"
        fill="currentColor"
      />
      <path
        d="M12.5 7.5 L17.2 8.5"
        stroke="currentColor"
        strokeWidth="0.65"
        strokeLinecap="round"
        opacity="0.35"
      />
      <path
        d="M9.8 17 L11.2 17 M9.8 15.2 L11.2 15.2"
        stroke="currentColor"
        strokeWidth="0.55"
        strokeLinecap="round"
        opacity="0.45"
      />
    </svg>
  );
}

/** Padded wicket-keeping mitts with finger stalls and offset thumbs. */
function WicketKeeperIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className="player-role-icon-svg">
      <path
        d="M1.2 11.5 C1.2 8.8 2.6 7.2 4.4 7.2 C5.9 7.2 6.7 8.2 6.7 9.8 L6.7 18.2 C6.7 19.8 5.6 21 4 21 C2.1 21 1.2 19.2 1.2 17 Z"
        fill="currentColor"
        opacity="0.2"
        stroke="currentColor"
        strokeWidth="1.1"
        strokeLinejoin="round"
      />
      <path
        d="M6.7 10.2 C8 9 9.1 9.6 9.1 11.4 L9.1 14.2 L7 13.6 Z"
        fill="currentColor"
        opacity="0.32"
        stroke="currentColor"
        strokeWidth="0.75"
        strokeLinejoin="round"
      />
      <path
        d="M2.5 8.8 L2.5 13.2 M3.8 8.2 L3.8 13.8 M5.1 9 L5.1 12.6"
        stroke="currentColor"
        strokeWidth="0.75"
        strokeLinecap="round"
      />
      <path
        d="M12.2 10.2 C12.2 7 14 5.2 16.4 5.2 C18.6 5.2 19.8 7 19.8 9.2 L19.8 18.8 C19.8 20.6 18.4 22 16.4 22 C13.6 22 12.2 19.8 12.2 17 Z"
        fill="currentColor"
        opacity="0.2"
        stroke="currentColor"
        strokeWidth="1.1"
        strokeLinejoin="round"
      />
      <path
        d="M19.8 9.8 C21.2 8.6 22.3 9.4 22.3 11.4 L22.3 14.4 L20.2 13.8 Z"
        fill="currentColor"
        opacity="0.32"
        stroke="currentColor"
        strokeWidth="0.75"
        strokeLinejoin="round"
      />
      <path
        d="M13.8 7.2 L13.8 13.5 M15.6 6.6 L15.6 14.2 M17.4 7.4 L17.4 13.8"
        stroke="currentColor"
        strokeWidth="0.75"
        strokeLinecap="round"
      />
    </svg>
  );
}

function PaceMotion({ x = 4, y = 12 }) {
  return (
    <>
      <path
        d={`M${x} ${y - 2.5} H${x + 4.5}`}
        stroke="currentColor"
        strokeWidth="1.1"
        strokeLinecap="round"
        opacity="0.7"
      />
      <path
        d={`M${x} ${y} H${x + 5.5}`}
        stroke="currentColor"
        strokeWidth="1.1"
        strokeLinecap="round"
        opacity="0.85"
      />
      <path
        d={`M${x} ${y + 2.5} H${x + 4}`}
        stroke="currentColor"
        strokeWidth="1.1"
        strokeLinecap="round"
        opacity="0.6"
      />
    </>
  );
}

function SpinArc({ cx = 12, cy = 12 }) {
  return (
    <path
      d={`M${cx + 6.5} ${cy - 4} Q${cx + 9} ${cy + 1} ${cx + 5.5} ${cy + 6.5}`}
      stroke="currentColor"
      strokeWidth="1.15"
      fill="none"
      strokeLinecap="round"
      opacity="0.75"
    />
  );
}

function CricketBall({ cx, cy, r = 5.2, spin = false }) {
  return (
    <>
      {spin ? <SpinArc cx={cx} cy={cy} /> : null}
      <circle cx={cx} cy={cy} r={r} fill="currentColor" opacity="0.18" />
      <circle cx={cx} cy={cy} r={r} stroke="currentColor" strokeWidth="1.45" fill="none" />
      <path
        d={`M${cx - r + 0.8} ${cy - 1.8} Q${cx} ${cy - 0.2} ${cx + r - 0.8} ${cy - 1.8}`}
        stroke="currentColor"
        strokeWidth="1"
        fill="none"
      />
      <path
        d={`M${cx - r + 0.8} ${cy + 1.8} Q${cx} ${cy + 0.2} ${cx + r - 0.8} ${cy + 1.8}`}
        stroke="currentColor"
        strokeWidth="1"
        fill="none"
      />
      {!spin ? (
        <path
          d={`M${cx - 1.6} ${cy - r + 0.8} Q${cx} ${cy} ${cx + 1.6} ${cy + r - 0.8}`}
          stroke="currentColor"
          strokeWidth="0.9"
          fill="none"
          opacity="0.5"
        />
      ) : null}
    </>
  );
}

function BowlerIcon({ spin = false }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className="player-role-icon-svg">
      {!spin ? <PaceMotion x={3.5} y={12} /> : null}
      <CricketBall cx={15.5} cy={12} spin={spin} />
    </svg>
  );
}

function AllRounderIcon({ variant }) {
  const spin = variant === 'spin';
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className="player-role-icon-svg">
      <rect x="2.8" y="14.8" width="1.6" height="5.5" rx="0.6" fill="currentColor" />
      <path
        d="M4 14.8 L4.8 13.8 L5.8 8.2 C6 7.4 6.6 6.9 7.5 7.1 C8.5 7.3 9 8.2 8.8 9 L8 13.2 L7.6 18.2 L4.2 17.8 Z"
        fill="currentColor"
      />
      {!spin ? <PaceMotion x={12.5} y={16.5} /> : <SpinArc cx={17.5} cy={16.5} />}
      <CricketBall cx={17.5} cy={16.5} r={3.2} spin={spin} />
    </svg>
  );
}

function UnknownRoleIcon() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className="player-role-icon-svg">
      <circle cx="12" cy="12" r="7" stroke="currentColor" strokeWidth="1.6" fill="none" />
    </svg>
  );
}

export function CricketRoleIcon({ role, bowlingStyle }) {
  const variant = bowlerVariant(bowlingStyle);

  switch (role) {
    case 'BATSMAN':
      return <BatsmanIcon />;
    case 'BOWLER':
      return <BowlerIcon spin={variant === 'spin'} />;
    case 'ALL_ROUNDER':
      return <AllRounderIcon variant={variant} />;
    case 'WICKET_KEEPER':
      return <WicketKeeperIcon />;
    default:
      return <UnknownRoleIcon />;
  }
}
