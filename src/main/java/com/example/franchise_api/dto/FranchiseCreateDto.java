package com.example.franchise_api.dto;

import jakarta.validation.constraints.NotBlank;

public class FranchiseCreateDto {
	@NotBlank
	private String name;

	public FranchiseCreateDto(String name) {
		this.name = name;
	}

	/**
	 * @return the name
	 */
	public String getName() {
		return name;
	}

	/**
	 * @param name the name to set
	 */
	public void setName(String name) {
		this.name = name;
	}
}
