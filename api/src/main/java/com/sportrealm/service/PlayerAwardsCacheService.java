package com.sportrealm.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.dto.PageResponse;
import com.sportrealm.dto.PlayerAwardRow;
import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class PlayerAwardsCacheService {

  private static final Duration TTL = Duration.ofMinutes(10);
  private static final TypeReference<PageResponse<PlayerAwardRow>> PAGE_TYPE =
      new TypeReference<>() {};

  private final StringRedisTemplate redis;
  private final ObjectMapper objectMapper;

  public PlayerAwardsCacheService(StringRedisTemplate redis, ObjectMapper objectMapper) {
    this.redis = redis;
    this.objectMapper = objectMapper;
  }

  public Optional<PageResponse<PlayerAwardRow>> get(String cacheKey) {
    try {
      String json = redis.opsForValue().get(cacheKey);
      if (json == null || json.isBlank()) {
        return Optional.empty();
      }
      return Optional.of(objectMapper.readValue(json, PAGE_TYPE));
    } catch (Exception e) {
      return Optional.empty();
    }
  }

  public void put(String cacheKey, PageResponse<PlayerAwardRow> page) {
    try {
      redis.opsForValue().set(cacheKey, objectMapper.writeValueAsString(page), TTL);
    } catch (Exception ignored) {
      // Redis cache is best-effort
    }
  }

  public void invalidateUser(Long userId) {
    try {
      var keys = redis.keys("awards:user:" + userId + ":*");
      if (keys != null && !keys.isEmpty()) {
        redis.delete(keys);
      }
    } catch (Exception ignored) {
      // best-effort
    }
  }
}
