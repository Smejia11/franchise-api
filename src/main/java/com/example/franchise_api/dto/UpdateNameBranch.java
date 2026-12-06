package com.example.franchise_api.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateNameBranch(@NotBlank String name) {

}
