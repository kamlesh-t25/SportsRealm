import Avatar from './Avatar';

/** Team badge: uploaded logo or initials from short name (e.g. MI). */
export default function TeamAvatar({ name, shortName, logoUrl, size = 40, className = '' }) {
  return (
    <Avatar
      name={shortName || name}
      photoUrl={logoUrl}
      size={size}
      className={className}
    />
  );
}
