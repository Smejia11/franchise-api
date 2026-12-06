package com.example.franchise_api.exception;

/** Base class for resources that do not exist: mapped to 404. */
public abstract class NotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	protected NotFoundException(String message) {
		super(message);
	}
}
