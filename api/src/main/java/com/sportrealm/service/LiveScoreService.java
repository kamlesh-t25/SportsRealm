package com.sportrealm.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.sport.cricket.CricketMatchState;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class LiveScoreService {

  private static final String KEY_PREFIX = "match:";

  private final StringRedisTemplate redis;
  private final ObjectMapper objectMapper;

  public LiveScoreService(StringRedisTemplate redis, ObjectMapper objectMapper) {
    this.redis = redis;
    this.objectMapper = objectMapper;
  }

  public void saveState(Long matchId, CricketMatchState state) {
    try {
      redis.opsForValue().set(key(matchId), objectMapper.writeValueAsString(state));
      if ("LIVE".equals(state.getStatus()) || "RESULT_PENDING".equals(state.getStatus())) {
        redis.opsForSet().add("live:matches", String.valueOf(matchId));
      }
      if ("COMPLETED".equals(state.getStatus())) {
        redis.opsForSet().remove("live:matches", String.valueOf(matchId));
      }
    } catch (Exception e) {
      // Redis cache is best-effort; Postgres events are source of truth
    }
  }

  public CricketMatchState getState(Long matchId) {
    try {
      String json = redis.opsForValue().get(key(matchId));
      if (json == null) {
        return null;
      }
      return objectMapper.readValue(json, CricketMatchState.class);
    } catch (Exception e) {
      return null;
    }
  }

  public void clearState(Long matchId) {
    try {
      redis.delete(key(matchId));
    } catch (Exception ignored) {
      // best-effort
    }
  }

  /** Match ids with an active live scoreboard in Redis (best-effort). */
  public Set<Long> getLiveMatchIds() {
    try {
      Set<String> members = redis.opsForSet().members("live:matches");
      if (members == null || members.isEmpty()) {
        return Set.of();
      }
      Set<Long> ids = new LinkedHashSet<>();
      for (String member : members) {
        try {
          ids.add(Long.parseLong(member));
        } catch (NumberFormatException ignored) {
          // skip malformed entries
        }
      }
      return ids;
    } catch (Exception e) {
      return Set.of();
    }
  }

  private String key(Long matchId) {
    return KEY_PREFIX + matchId + ":scoreboard";
  }
}
