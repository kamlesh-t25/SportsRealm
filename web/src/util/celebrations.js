const WICKET_LABELS = {
  BOWLED: 'Bowled!',
  CAUGHT: 'Caught!',
  CAUGHT_BOWLED: 'Caught & bowled!',
  LBW: 'LBW!',
  RUN_OUT: 'Run out!',
  STUMPED: 'Stumped!',
  HIT_WICKET: 'Hit wicket!',
  OBSTRUCTING_THE_FIELD: 'Out!',
  RETIRED_OUT: 'Retired out',
  RETIRED_HURT: 'Retired hurt',
};

export function celebrationVariantFromWicketType(wicketType) {
  if (!wicketType) return 'wicket';
  const map = {
    RETIRED_HURT: 'retired_hurt',
    RETIRED_OUT: 'retired_out',
    BOWLED: 'wicket_bowled',
    CAUGHT: 'wicket_caught',
    CAUGHT_BOWLED: 'wicket_caught',
    RUN_OUT: 'wicket_runout',
    STUMPED: 'wicket_stumped',
    LBW: 'wicket_lbw',
    HIT_WICKET: 'wicket_hit',
  };
  return map[wicketType] || 'wicket';
}

export function isWicketCelebrationVariant(variant) {
  if (!variant) return false;
  return (
    variant === 'wicket' ||
    variant.startsWith('wicket_') ||
    variant === 'retired_out'
  );
}

export function resolveCelebrationVariant(event) {
  if (!event) return null;
  if (event.wicketType) {
    return celebrationVariantFromWicketType(event.wicketType);
  }
  if (event.variant === 'runs' && (event.totalRuns ?? 0) >= 3) {
    return 'runs';
  }
  return event.variant;
}

export function buildCelebrationPayload(wicketType, label) {
  const variant = celebrationVariantFromWicketType(wicketType);
  return {
    variant,
    wicketType,
    label: label || WICKET_LABELS[wicketType] || 'OUT!',
    previewId: crypto.randomUUID(),
  };
}

export function shouldCelebrateBall(payload) {
  if (!payload?.variant) return false;
  const variant = resolveCelebrationVariant(payload);
  if (!variant) return false;
  if (
    [
      'four',
      'six',
      'wide',
      'noball',
      'penalty',
      'hat_trick_bowler',
      'hat_trick_sixes',
      'three_fours',
    ].includes(variant)
  ) {
    return true;
  }
  if (isWicketCelebrationVariant(variant)) return true;
  if (variant === 'retired_hurt') return false;
  if (variant === 'runs' && (payload.totalRuns ?? 0) >= 3) return true;
  return false;
}

export function celebrationCopy(event) {
  const variant = resolveCelebrationVariant(event);
  if (!variant) return null;

  const copies = {
    four: { title: 'FOUR!', subtitle: 'Boundary', icon: 'four' },
    six: { title: 'SIX!', subtitle: 'Maximum', icon: 'six' },
    wide: { title: 'WIDE', subtitle: 'Extra', icon: 'extra' },
    noball: { title: 'NO BALL', subtitle: 'Free hit next', icon: 'extra' },
    penalty: { title: 'PENALTY', subtitle: 'Extra runs', icon: 'extra' },
    runs: {
      title: `${event.totalRuns} RUNS!`,
      subtitle: 'Scoring burst',
      icon: 'runs',
    },
    wicket: { title: 'OUT!', subtitle: 'Wicket', icon: 'wicket' },
    wicket_bowled: { title: 'BOWLED!', subtitle: 'Timber!', icon: 'bowled' },
    wicket_caught: { title: 'CAUGHT!', subtitle: 'In the field', icon: 'caught' },
    wicket_runout: { title: 'RUN OUT!', subtitle: 'Direct hit', icon: 'runout' },
    wicket_stumped: { title: 'STUMPED!', subtitle: 'Off the crease', icon: 'stumped' },
    wicket_lbw: { title: 'LBW!', subtitle: 'Plumb in front', icon: 'lbw' },
    wicket_hit: { title: 'HIT WICKET!', subtitle: 'Out', icon: 'bowled' },
    retired_out: { title: 'RETIRED OUT', subtitle: 'Cannot return', icon: 'retired' },
    retired_hurt: { title: 'RETIRED HURT', subtitle: 'May return later', icon: 'retired_hurt' },
    hat_trick_bowler: { title: 'HAT-TRICK!', subtitle: 'Three wickets in three balls', icon: 'hat_trick' },
    hat_trick_sixes: { title: 'THREE SIXES!', subtitle: 'Maximum ×3 in a row', icon: 'six' },
    three_fours: { title: 'THREE FOURS!', subtitle: 'Boundary burst', icon: 'four' },
  };

  if (copies[variant]) {
    const base = copies[variant];
    if (event.label && variant.startsWith('hat_trick')) {
      return { ...base, title: event.label };
    }
    if (event.label && !base.title.includes(event.label)) {
      return { ...base, detail: event.label };
    }
    return base;
  }
  return { title: 'OUT!', subtitle: 'Wicket', icon: 'wicket' };
}
