package com.sportrealm.bootstrap;

import com.sportrealm.service.FriendlyPoolService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class FriendlyPoolSeeder implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(FriendlyPoolSeeder.class);

  private final FriendlyPoolService friendlyPoolService;

  public FriendlyPoolSeeder(FriendlyPoolService friendlyPoolService) {
    this.friendlyPoolService = friendlyPoolService;
  }

  @Override
  public void run(String... args) {
    friendlyPoolService.ensureFriendlyPool();
    log.info("Friendly match pool ready");
  }
}
