package com.sportrealm.controller;

import com.sportrealm.dto.NotificationResponse;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.NotificationService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

  private final NotificationService notificationService;
  private final AuthContext authContext;

  public NotificationController(NotificationService notificationService, AuthContext authContext) {
    this.notificationService = notificationService;
    this.authContext = authContext;
  }

  @GetMapping
  public List<NotificationResponse> list() {
    return notificationService.listForUser(authContext.currentUserId());
  }

  @GetMapping("/unread-count")
  public Map<String, Long> unreadCount() {
    return Map.of("count", notificationService.unreadCount(authContext.currentUserId()));
  }

  @PatchMapping("/{id}/read")
  public void markRead(@PathVariable Long id) {
    notificationService.markRead(authContext.currentUserId(), id);
  }

  @PostMapping("/read-all")
  public void markAllRead() {
    notificationService.markAllRead(authContext.currentUserId());
  }
}
