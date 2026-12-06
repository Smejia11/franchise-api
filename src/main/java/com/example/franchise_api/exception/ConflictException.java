package com.example.franchise_api.exception;

/** The request would duplicate a name that must be unique: mapped to 409. */
public class ConflictException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public ConflictException(String message) {
		super(message);
	}
}
