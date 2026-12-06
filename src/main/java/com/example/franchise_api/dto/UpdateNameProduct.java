package com.example.franchise_api.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateNameProduct(@NotBlank String name) {

}
