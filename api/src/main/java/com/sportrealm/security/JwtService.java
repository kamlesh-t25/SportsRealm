package com.sportrealm.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

  private final SecretKey key;
  private final long expiryHours;

  public JwtService(
      @Value("${sportrealm.jwt-secret:${JWT_SECRET}}") String secret,
      @Value("${sportrealm.jwt-expiry-hours:24}") long expiryHours) {
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.expiryHours = expiryHours;
  }

  public String generateToken(Long userId, String email, String displayName) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(String.valueOf(userId))
        .claim("email", email)
        .claim("name", displayName)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(expiryHours, ChronoUnit.HOURS)))
        .signWith(key)
        .compact();
  }

  public Claims parseToken(String token) {
    return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
  }

  public Long getUserId(String token) {
    return Long.parseLong(parseToken(token).getSubject());
  }
}
