/** @returns {string|null} user-facing error or null if valid */
export function validateTournamentDates(startDate, endDate) {
  if (startDate && endDate && endDate < startDate) {
    return 'End date must be on or after the start date.';
  }
  return null;
}

/** @returns {string|null} user-facing error or null if valid */
export function validateRequiredTournamentDates(startDate, endDate) {
  if (!startDate) {
    return 'Start date is required.';
  }
  if (!endDate) {
    return 'End date is required.';
  }
  return validateTournamentDates(startDate, endDate);
}

export function tournamentDatesComplete(startDate, endDate) {
  return !!(startDate && endDate && !validateTournamentDates(startDate, endDate));
}

export function applyStartDateChange(prev, startDate) {
  const next = { ...prev, startDate };
  if (prev.endDate && startDate && prev.endDate < startDate) {
    next.endDate = startDate;
  }
  return next;
}

export function minEndDate(startDate) {
  return startDate || undefined;
}
