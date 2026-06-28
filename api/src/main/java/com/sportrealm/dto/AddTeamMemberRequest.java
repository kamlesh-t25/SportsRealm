package com.sportrealm.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record AddTeamMemberRequest(@NotBlank @Email String email) {}
