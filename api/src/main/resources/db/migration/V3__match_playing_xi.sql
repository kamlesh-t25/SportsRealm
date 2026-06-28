CREATE TABLE IF NOT EXISTS match_playing_xi (
  id BIGSERIAL PRIMARY KEY,
  match_id BIGINT NOT NULL,
  team_id BIGINT NOT NULL,
  player_id BIGINT NOT NULL,
  confirmed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (match_id, team_id, player_id)
);

CREATE INDEX IF NOT EXISTS idx_match_playing_xi_match ON match_playing_xi (match_id);
