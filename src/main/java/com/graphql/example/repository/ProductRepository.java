package com.graphql.example.repository;

import com.graphql.example.model.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;


@Repository
public interface ProductRepository extends JpaRepository<Product, Integer> {

    /** Find **all** products that belong to the given category (no paging). */
    List<Product> findByCategory(String category);

    /** Find products by category with pagination. */
    Page<Product> findByCategory(String category, Pageable pageable);
}
