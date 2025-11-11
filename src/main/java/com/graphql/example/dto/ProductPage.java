package com.graphql.example.dto;

import lombok.*;

import java.util.List;

/**
 * Simple POJO that maps one Spring‑Data {@code Page<ProductResponse>}
 * to a GraphQL‑friendly shape.
 */
@Getter @Setter @Builder @AllArgsConstructor @NoArgsConstructor
public class ProductPage {

    private List<ProductResponse> content;
    private long totalElements;
    private int totalPages;
    private int pageNumber;
    private int pageSize;
}
