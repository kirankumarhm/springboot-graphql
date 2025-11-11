package com.graphql.example.exception;

public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException(Integer id) {
        super("Product with id " + id + " not found");
    }
}
