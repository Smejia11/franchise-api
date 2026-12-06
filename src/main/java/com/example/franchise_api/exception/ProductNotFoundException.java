package com.example.franchise_api.exception;

public class ProductNotFoundException extends NotFoundException {

	private static final long serialVersionUID = 1L;

	public ProductNotFoundException(String productName) {
		super("Product not found with name " + productName);
	}
}
