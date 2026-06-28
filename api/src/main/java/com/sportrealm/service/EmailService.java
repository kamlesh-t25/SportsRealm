package com.sportrealm.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

  private static final Logger log = LoggerFactory.getLogger(EmailService.class);

  @Value("${sportrealm.app-url:http://localhost:5173}")
  private String appUrl;

  public void sendVerificationEmail(String toEmail, String verificationToken) {
    String link = appUrl + "/verify-email?token=" + verificationToken;
    // When spring.mail is configured, replace this log with real JavaMailSender send.
    log.info("==== EMAIL VERIFICATION ====");
    log.info("To:   {}", toEmail);
    log.info("Link: {}", link);
    log.info("============================");
  }
}
