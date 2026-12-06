package com.example.franchise_api.exception;

public class FranchiseNotFoundException extends NotFoundException {

	private static final long serialVersionUID = 1L;

	public FranchiseNotFoundException(String franchiseName) {
		super("Franchise not found with name " + franchiseName);
	}
}
