export const BALL_TYPES = [
  { value: 'LEATHER', label: 'Leather ball' },
  { value: 'TENNIS', label: 'Tennis ball' },
  { value: 'SOFT', label: 'Soft ball' },
];

export function ballTypeLabel(value) {
  return BALL_TYPES.find((b) => b.value === value)?.label || value || '—';
}
