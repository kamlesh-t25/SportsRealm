export function deriveShortName(name) {
  const parts = name.trim().split(/\s+/);
  if (parts.length >= 2) {
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }
  return name.trim().length <= 3 ? name.trim().toUpperCase() : name.trim().slice(0, 2).toUpperCase();
}
