-- Run manually if not using spring.jpa.hibernate.ddl-auto=update
ALTER TABLE matches ADD COLUMN IF NOT EXISTS finalized_at TIMESTAMP WITH TIME ZONE;

-- Extend status check: RESULT_PENDING is stored as enum string in JPA
COMMENT ON COLUMN matches.finalized_at IS 'When scorer confirmed result; side effects applied at this time';
