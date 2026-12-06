package com.example.franchise_api.exception;

public class BranchNotFoundException extends NotFoundException {

	private static final long serialVersionUID = 1L;

	public BranchNotFoundException(String branchName) {
		super("Branch not found with name " + branchName);
	}
}
