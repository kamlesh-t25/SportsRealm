package com.sportrealm.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.sportrealm.domain.AuthProvider;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.dto.AuthResponse;
import com.sportrealm.dto.GoogleAuthRequest;
import com.sportrealm.dto.LoginRequest;
import com.sportrealm.dto.RegisterRequest;
import com.sportrealm.dto.UpdateUserProfileRequest;
import com.sportrealm.dto.UserResponse;
import com.sportrealm.repository.UserRepository;
import com.sportrealm.security.JwtService;
import java.util.Collections;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final PlayerService playerService;
  private final EmailService emailService;
  private final GoogleIdTokenVerifier googleVerifier;

  public AuthService(
      UserRepository userRepository,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      PlayerService playerService,
      EmailService emailService,
      @Value("${sportrealm.google-client-id:}") String googleClientId) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.playerService = playerService;
    this.emailService = emailService;
    if (googleClientId == null || googleClientId.isBlank()) {
      this.googleVerifier = null;
    } else {
      this.googleVerifier =
          new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
              .setAudience(Collections.singletonList(googleClientId))
              .build();
    }
  }

  @Transactional
  public AuthResponse register(RegisterRequest request) {
    if (userRepository.existsByEmailIgnoreCase(request.email())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
    }
    UserEntity user = new UserEntity();
    user.setEmail(request.email().trim().toLowerCase());
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setDisplayName(request.displayName().trim());
    user.setAuthProvider(AuthProvider.LOCAL);
    user.setEmailVerified(false);
    String token = UUID.randomUUID().toString().replace("-", "");
    user.setEmailVerificationToken(token);
    userRepository.save(user);
    playerService.ensurePersonalPlayer(user);
    emailService.sendVerificationEmail(user.getEmail(), token);
    return toAuthResponse(user);
  }

  @Transactional
  public void verifyEmail(String token) {
    UserEntity user =
        userRepository
            .findByEmailVerificationToken(token)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification link"));
    user.setEmailVerified(true);
    user.setEmailVerificationToken(null);
    userRepository.save(user);
  }

  @Transactional
  public void resendVerification(String email) {
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(email.trim())
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No account found for that email"));
    if (user.isEmailVerified()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is already verified");
    }
    String token = UUID.randomUUID().toString().replace("-", "");
    user.setEmailVerificationToken(token);
    userRepository.save(user);
    emailService.sendVerificationEmail(user.getEmail(), token);
  }

  public AuthResponse login(LoginRequest request) {
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(request.email().trim())
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
    if (user.getAuthProvider() == AuthProvider.GOOGLE || user.getPasswordHash() == null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "This account uses Google sign-in. Continue with Google.");
    }
    if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    }
    playerService.ensurePersonalPlayer(user);
    return toAuthResponse(user);
  }

  @Transactional
  public AuthResponse loginWithGoogle(GoogleAuthRequest request) {
    if (googleVerifier == null) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured on the server");
    }
    GoogleIdToken idToken;
    try {
      idToken = googleVerifier.verify(request.idToken());
    } catch (Exception e) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google token");
    }
    if (idToken == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google token");
    }

    GoogleIdToken.Payload payload = idToken.getPayload();
    String googleSub = payload.getSubject();
    String email = payload.getEmail().toLowerCase();
    String name = payload.get("name") != null ? payload.get("name").toString() : email;
    String picture = payload.get("picture") != null ? payload.get("picture").toString() : null;

    UserEntity user =
        userRepository
            .findByGoogleSub(googleSub)
            .or(() -> userRepository.findByEmailIgnoreCase(email))
            .orElse(null);

    if (user == null) {
      user = new UserEntity();
      user.setEmail(email);
      user.setDisplayName(name);
      user.setAuthProvider(AuthProvider.GOOGLE);
      user.setGoogleSub(googleSub);
      user.setEmailVerified(true);
      if (picture != null) {
        user.setAvatarUrl(picture);
      }
      userRepository.save(user);
      playerService.ensurePersonalPlayer(user);
    } else {
      if (user.getGoogleSub() == null) {
        user.setGoogleSub(googleSub);
      }
      if (picture != null) {
        user.setAvatarUrl(picture);
      }
      if (user.getAuthProvider() == AuthProvider.LOCAL && user.getPasswordHash() != null) {
        user.setAuthProvider(AuthProvider.GOOGLE);
      }
      if (user.getDisplayName() == null || user.getDisplayName().isBlank()) {
        user.setDisplayName(name);
      }
      playerService.ensurePersonalPlayer(user);
    }

    return toAuthResponse(user);
  }

  public UserResponse me(Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    }
    UserEntity user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    return toUserResponse(user);
  }

  @Transactional
  public UserResponse updateProfile(Long userId, UpdateUserProfileRequest request) {
    UserEntity user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    if (request.displayName() != null && !request.displayName().isBlank()) {
      user.setDisplayName(request.displayName().trim());
    }
    if (request.avatarUrl() != null) {
      user.setAvatarUrl(request.avatarUrl().isBlank() ? null : request.avatarUrl().trim());
    }
    userRepository.save(user);
    playerService.ensurePersonalPlayer(user);
    return toUserResponse(user);
  }

  private AuthResponse toAuthResponse(UserEntity user) {
    String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getDisplayName());
    return new AuthResponse(token, toUserResponse(user));
  }

  public static UserResponse toUserResponse(UserEntity user) {
    return new UserResponse(
        user.getId(),
        user.getEmail(),
        user.getDisplayName(),
        user.getAuthProvider().name(),
        user.getAvatarUrl(),
        user.isEmailVerified());
  }
}
