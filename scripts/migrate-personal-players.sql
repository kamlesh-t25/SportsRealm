-- Required for auto-created personal cricket profiles (org_id null).
ALTER TABLE players ALTER COLUMN org_id DROP NOT NULL;
