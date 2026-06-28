-- Backfill slug for organizations that were created before slug column was added.
-- Uses org id as suffix to guarantee uniqueness (e.g. "my-org-7").
UPDATE organizations
SET slug = regexp_replace(lower(trim(name)), '[^a-z0-9]+', '-', 'g')
        || '-' || id
WHERE slug IS NULL OR slug = '';

-- Backfill slug for tournaments that were created before slug column was added.
-- Uses "tournament-{id}" so it is always unique and stable.
UPDATE tournaments
SET slug = 'tournament-' || id
WHERE slug IS NULL OR slug = '';
