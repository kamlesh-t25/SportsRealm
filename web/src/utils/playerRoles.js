import { useEffect, useState } from 'react';
import { api } from '../api/client';

let cachedCatalog = null;
let catalogPromise = null;

export function usePlayerRoles() {
  const [catalog, setCatalog] = useState(cachedCatalog);
  const [loading, setLoading] = useState(!cachedCatalog);

  useEffect(() => {
    if (cachedCatalog) {
      setCatalog(cachedCatalog);
      setLoading(false);
      return;
    }
    if (!catalogPromise) {
      catalogPromise = api.playerRoles().then((data) => {
        cachedCatalog = data.categories || {};
        return cachedCatalog;
      });
    }
    catalogPromise
      .then((c) => {
        setCatalog(c);
        setLoading(false);
      })
      .catch(() => setLoading(false));
  }, []);

  return { catalog: catalog || {}, loading };
}

export function roleOptions(catalog, category) {
  const items = catalog[category] || [];
  return [{ code: '', label: 'Not set' }, ...items];
}

export function roleLabelFrom(catalog, category, code) {
  if (!code) return '—';
  const item = (catalog[category] || []).find((r) => r.code === code);
  return item?.label || code.replace(/_/g, ' ');
}

export function formatStat(value, suffix = '') {
  if (value == null || value === '') return '—';
  return `${value}${suffix}`;
}

export function roleLabel(code) {
  if (!code) return '—';
  return ROLE_META[code]?.label || code.replace(/_/g, ' ');
}

export const ROLE_META = {
  BATSMAN: { label: 'Batsman' },
  BOWLER: { label: 'Bowler' },
  ALL_ROUNDER: { label: 'All-rounder' },
  WICKET_KEEPER: { label: 'Wicket-keeper' },
};

export function roleShortLabel(code) {
  if (!code) return '—';
  return ROLE_META[code]?.label || roleLabel(code);
}

export function bowlingLabel(code) {
  return roleLabel(code);
}

const SPIN_BOWLING_HINTS = ['SPIN', 'ORTHODOX', 'CHINAMAN', 'WRIST'];
const PACE_BOWLING_HINTS = ['FAST', 'MEDIUM'];

export function bowlerVariant(bowlingStyle) {
  if (!bowlingStyle || bowlingStyle === 'DOES_NOT_BOWL') {
    return 'generic';
  }
  const code = bowlingStyle.toUpperCase();
  if (SPIN_BOWLING_HINTS.some((hint) => code.includes(hint))) {
    return 'spin';
  }
  if (PACE_BOWLING_HINTS.some((hint) => code.includes(hint))) {
    return 'pace';
  }
  if (code.includes('PART_TIME')) {
    return 'generic';
  }
  return 'generic';
}

export function roleModifierClasses(role, bowlingStyle, prefix) {
  if (!role) return '';
  const base = role.toLowerCase();
  const classes = [`${prefix}--${base}`];
  if (role === 'BOWLER' || role === 'ALL_ROUNDER') {
    const variant = bowlerVariant(bowlingStyle);
    if (variant !== 'generic') {
      classes.push(`${prefix}--${base}--${variant}`);
    }
  }
  return classes.join(' ');
}

export const ROLE_CATEGORIES = {
  PRIMARY: 'PRIMARY_ROLE',
  BATTING: 'BATTING_HAND',
  BOWLING: 'BOWLING_STYLE',
};
