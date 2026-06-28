package com.sportrealm.controller;

import com.sportrealm.dto.CreateOrganizationRequest;
import com.sportrealm.dto.OrganizationResponse;
import com.sportrealm.dto.OrgMemberSearchResult;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.OrganizationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizations")
public class OrganizationController {

  private final OrganizationService organizationService;
  private final AuthContext authContext;

  public OrganizationController(OrganizationService organizationService, AuthContext authContext) {
    this.organizationService = organizationService;
    this.authContext = authContext;
  }

  @PostMapping
  public OrganizationResponse create(@Valid @RequestBody CreateOrganizationRequest request) {
    return organizationService.create(authContext.currentUserId(), request);
  }

  @GetMapping
  public List<OrganizationResponse> mine() {
    return organizationService.listForUser(authContext.currentUserId());
  }

  @GetMapping("/{orgId}")
  public OrganizationResponse get(@PathVariable Long orgId) {
    return organizationService.get(orgId, authContext.currentUserId());
  }

  @GetMapping("/{orgId}/members/search")
  public List<OrgMemberSearchResult> searchMembers(
      @PathVariable Long orgId, @RequestParam(defaultValue = "") String q) {
    return organizationService.searchMembers(orgId, authContext.currentUserId(), q);
  }
}
