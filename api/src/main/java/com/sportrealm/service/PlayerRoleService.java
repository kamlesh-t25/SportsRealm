package com.sportrealm.service;

import com.sportrealm.domain.PlayerRoleOptionEntity;
import com.sportrealm.dto.PlayerRoleOptionDto;
import com.sportrealm.dto.PlayerRolesCatalogResponse;
import com.sportrealm.repository.PlayerRoleOptionRepository;
import jakarta.annotation.PostConstruct;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlayerRoleService {

  public static final String PRIMARY_ROLE = "PRIMARY_ROLE";
  public static final String BATTING_HAND = "BATTING_HAND";
  public static final String BOWLING_STYLE = "BOWLING_STYLE";

  private final PlayerRoleOptionRepository repository;

  public PlayerRoleService(PlayerRoleOptionRepository repository) {
    this.repository = repository;
  }

  @PostConstruct
  void seedDefaults() {
    if (repository.count() > 0) {
      return;
    }
    int order = 0;
    seed(PRIMARY_ROLE, "BATSMAN", "Batsman", ++order);
    seed(PRIMARY_ROLE, "BOWLER", "Bowler", ++order);
    seed(PRIMARY_ROLE, "ALL_ROUNDER", "All-rounder", ++order);
    seed(PRIMARY_ROLE, "WICKET_KEEPER", "Wicket-keeper", ++order);

    order = 0;
    seed(BATTING_HAND, "RIGHT_HAND_BAT", "Right-hand bat", ++order);
    seed(BATTING_HAND, "LEFT_HAND_BAT", "Left-hand bat", ++order);

    order = 0;
    seed(BOWLING_STYLE, "RIGHT_ARM_FAST", "Right-arm fast", ++order);
    seed(BOWLING_STYLE, "LEFT_ARM_FAST", "Left-arm fast", ++order);
    seed(BOWLING_STYLE, "RIGHT_ARM_MEDIUM_FAST", "Right-arm medium-fast", ++order);
    seed(BOWLING_STYLE, "LEFT_ARM_MEDIUM_FAST", "Left-arm medium-fast", ++order);
    seed(BOWLING_STYLE, "RIGHT_ARM_MEDIUM", "Right-arm medium pace", ++order);
    seed(BOWLING_STYLE, "LEFT_ARM_MEDIUM", "Left-arm medium pace", ++order);
    seed(BOWLING_STYLE, "RIGHT_ARM_OFF_SPIN", "Right-arm off-spin", ++order);
    seed(BOWLING_STYLE, "RIGHT_ARM_LEG_SPIN", "Right-arm leg-spin", ++order);
    seed(BOWLING_STYLE, "LEFT_ARM_ORTHODOX", "Left-arm orthodox (SLAO)", ++order);
    seed(BOWLING_STYLE, "LEFT_ARM_WRIST_SPIN", "Left-arm wrist spin (chinaman)", ++order);
    seed(BOWLING_STYLE, "RIGHT_ARM_PART_TIME", "Right-arm part-time", ++order);
    seed(BOWLING_STYLE, "LEFT_ARM_PART_TIME", "Left-arm part-time", ++order);
    seed(BOWLING_STYLE, "DOES_NOT_BOWL", "Does not bowl", ++order);
    // Legacy codes kept for existing records
    seed(BOWLING_STYLE, "FAST", "Fast (legacy)", 100);
    seed(BOWLING_STYLE, "MEDIUM_FAST", "Medium-fast (legacy)", 101);
    seed(BOWLING_STYLE, "MEDIUM", "Medium pace (legacy)", 102);
    seed(BOWLING_STYLE, "OFF_SPIN", "Off-spin (legacy)", 103);
    seed(BOWLING_STYLE, "LEG_SPIN", "Leg-spin (legacy)", 104);
    seed(BOWLING_STYLE, "PART_TIME", "Part-time (legacy)", 105);
  }

  private void seed(String category, String code, String label, int sortOrder) {
    PlayerRoleOptionEntity row = new PlayerRoleOptionEntity();
    row.setCategory(category);
    row.setCode(code);
    row.setLabel(label);
    row.setSortOrder(sortOrder);
    repository.save(row);
  }

  public PlayerRolesCatalogResponse getCatalog() {
    Map<String, List<PlayerRoleOptionDto>> categories = new LinkedHashMap<>();
    for (PlayerRoleOptionEntity row : repository.findAllByOrderByCategoryAscSortOrderAscLabelAsc()) {
      categories
          .computeIfAbsent(row.getCategory(), k -> new java.util.ArrayList<>())
          .add(new PlayerRoleOptionDto(row.getCode(), row.getLabel()));
    }
    return new PlayerRolesCatalogResponse(categories);
  }

  public boolean isValid(String category, String code) {
    return code == null || code.isBlank() || repository.existsByCategoryAndCode(category, code);
  }

  public String normalize(String category, String raw) {
    if (raw == null) {
      return null;
    }
    String code = raw.trim().toUpperCase();
    if (code.isEmpty()) {
      return null;
    }
    if (!repository.existsByCategoryAndCode(category, code)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + category + ": " + raw);
    }
    return code;
  }

  public String labelFor(String category, String code) {
    if (code == null || code.isBlank()) {
      return null;
    }
    return repository
        .findByCategoryAndCode(category, code)
        .map(PlayerRoleOptionEntity::getLabel)
        .orElse(code.replace('_', ' '));
  }
}
