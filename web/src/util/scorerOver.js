/** Legal delivery labels count toward the over; wides/no-balls do not. */
export function isLegalBallLabel(label) {
  if (!label) return false;
  if (label.startsWith('Wd') || label.startsWith('Nb') || label.startsWith('Pen')) return false;
  return true;
}

/** Ball labels in the current over only (from rolling recentBalls on live state). */
export function currentOverBallLabels(recentBalls, legalBallsInOver) {
  if (!recentBalls?.length) return [];

  const collected = [];
  let legalSeen = 0;

  for (let i = recentBalls.length - 1; i >= 0; i--) {
    const label = recentBalls[i];
    const legal = isLegalBallLabel(label);

    if (legalSeen >= legalBallsInOver && legal) {
      break;
    }

    collected.unshift(label);

    if (legal) {
      legalSeen++;
    }
  }

  return collected;
}

export function runsFromBallLabel(label) {
  if (!label) return 0;
  if (label === '4') return 4;
  if (label === '6') return 6;
  if (label === 'W' || label === 'RH' || label === 'RO') return 0;
  if (label === '0') return 0;
  if (/^[1-3]$/.test(label)) return Number(label);

  let m = label.match(/^Wd\+(\d+)$/);
  if (m) return Number(m[1]);
  m = label.match(/^Nb\+(\d+)$/);
  if (m) return Number(m[1]);
  m = label.match(/^Pen\+(\d+)$/);
  if (m) return Number(m[1]);
  m = label.match(/^[BL]b?(\d+)$/i);
  if (m) return Number(m[1]);

  const n = parseInt(label, 10);
  return Number.isNaN(n) ? 0 : n;
}

export function chipVariantFromLabel(label) {
  if (!label) return 'dot';
  if (label === 'W') return 'wicket';
  if (label === 'RH' || label === 'RO') return 'retire';
  if (label === '4') return 'four';
  if (label === '6') return 'six';
  if (label.startsWith('Wd')) return 'wide';
  if (label.startsWith('Nb')) return 'noball';
  if (label.startsWith('Pen')) return 'penalty';
  if (label === '0') return 'dot';
  if (/^[1-3]$/.test(label)) return 'runs';
  return 'runs';
}

export function chipDisplayFromLabel(label) {
  if (!label || label === '0') return '·';
  if (label === 'W') return 'W';
  if (label === 'RH') return 'RH';
  if (label === 'RO') return 'RO';
  if (label === '4' || label === '6') return label;
  if (/^[1-3]$/.test(label)) return label;
  if (label.startsWith('Wd')) return 'Wd';
  if (label.startsWith('Nb')) return 'Nb';
  if (label.startsWith('Pen')) return 'P';
  return label.length > 4 ? label.slice(0, 3) : label;
}
