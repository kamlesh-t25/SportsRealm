package com.sportrealm.controller;

import com.sportrealm.dto.AuthResponse;
import com.sportrealm.dto.GoogleAuthRequest;
import com.sportrealm.dto.LoginRequest;
import com.sportrealm.dto.RegisterRequest;
import com.sportrealm.dto.UpdateUserProfileRequest;
import com.sportrealm.dto.UserResponse;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.AuthService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ApiController {

  private final AuthService authService;
  private final AuthContext authContext;

  public ApiController(AuthService authService, AuthContext authContext) {
    this.authService = authService;
    this.authContext = authContext;
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "UP", "service", "sportrealm-api");
  }

  @PostMapping("/auth/register")
  public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
    return authService.register(request);
  }

  @PostMapping("/auth/login")
  public AuthResponse login(@Valid @RequestBody LoginRequest request) {
    return authService.login(request);
  }

  @PostMapping("/auth/google")
  public AuthResponse google(@Valid @RequestBody GoogleAuthRequest request) {
    return authService.loginWithGoogle(request);
  }

  @GetMapping("/auth/me")
  public UserResponse me() {
    return authService.me(authContext.currentUserId());
  }

  @PatchMapping("/auth/me")
  public UserResponse updateMe(@Valid @RequestBody UpdateUserProfileRequest request) {
    return authService.updateProfile(authContext.currentUserId(), request);
  }

  @GetMapping("/auth/verify-email")
  public Map<String, String> verifyEmail(@RequestParam String token) {
    authService.verifyEmail(token);
    return Map.of("message", "Email verified successfully");
  }

  @PostMapping("/auth/resend-verification")
  public Map<String, String> resendVerification(@RequestBody Map<String, String> body) {
    String email = body.getOrDefault("email", "");
    if (email.isBlank()) {
      throw new org.springframework.web.server.ResponseStatusException(
          org.springframework.http.HttpStatus.BAD_REQUEST, "email is required");
    }
    authService.resendVerification(email);
    return Map.of("message", "Verification email sent");
  }
}
