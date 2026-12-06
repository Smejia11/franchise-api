package com.example.franchise_api.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateNameFranchise(@NotBlank String name) {

}
