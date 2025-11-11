package com.graphql.example.service;

import com.graphql.example.dto.ProductRequest;
import com.graphql.example.dto.ProductResponse;
import com.graphql.example.exception.ProductNotFoundException;
import com.graphql.example.mapper.ProductMapper;
import com.graphql.example.model.Product;
import com.graphql.example.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository repository;
    private final ProductMapper mapper;

    /**
     * Create a new product.
     */
    @Transactional
    public ProductResponse create(ProductRequest request) {
        Product entity = mapper.toEntity(request);
        Product saved = repository.save(entity);
        log.info("Created Product[id={}]", saved.getId());
        return mapper.toResponse(saved);
    }

    /**
     * Retrieve a product by its ID.
     */
    @Transactional(readOnly = true)
    public ProductResponse getById(Integer id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
        return mapper.toResponse(product);
    }

    // ---------- new “find‑all” ----------
    /**
     * Returns **all** products in the database.
     * <p>
     * The method is read‑only and runs inside a transaction so the
     * JPA session stays open while MapStruct does the conversion.
     *
     * @return a list of {@link ProductResponse} DTOs; never {@code null}
     */
    @Transactional(readOnly = true)
    public List<ProductResponse> findAll() {
        List<Product> entities = repository.findAll();   // JpaRepository already provides it
        List<ProductResponse> dtos = mapper.toResponseList(entities);
        log.debug("findAll → {} products", dtos.size());
        return dtos;
    }

    /**
     * Retrieve a page of products.
     *
     * @param pageable Spring Data pageable (page, size, sort)
     * @return a page of {@link ProductResponse}
     */
    @Transactional(readOnly = true)
    public Page<ProductResponse> getPage(Pageable pageable) {
        // Page.map applies the mapper function to each element – no extra conversion logic needed.
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    /**
     * Update an existing product.
     *
     * @param id      the product to update
     * @param request new values
     * @return the updated product
     */
    @Transactional
    public ProductResponse update(Integer id, ProductRequest request) {
        Product existing = repository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));

        // MapStruct will copy all non‑null properties from the request onto the entity.
        mapper.updateEntityFromDto(request, existing);
        // Because we are inside a @Transactional context, a flush will happen automatically.
        log.info("Updated Product[id={}]", id);
        return mapper.toResponse(existing);
    }

    /**
     * Delete a product.
     */
    @Transactional
    public void delete(Integer id) {
        if (!repository.existsById(id)) {
            throw new ProductNotFoundException(id);
        }
        repository.deleteById(id);
        log.info("Deleted Product[id={}]", id);
    }


    /** ------------------- NON‑PAGED version ------------------- */
    @Transactional(readOnly = true)
    public List<ProductResponse> findByCategory(String category) {
        List<Product> entities = repository.findByCategory(category);
        List<ProductResponse> dtos = mapper.toResponseList(entities);
        log.debug("findByCategory(category='{}') → {} results", category, dtos.size());
        return dtos;
    }

    /** ------------------- PAGED version ------------------- */
    @Transactional(readOnly = true)
    public Page<ProductResponse> findByCategory(String category, Pageable pageable) {
        Page<Product> page = repository.findByCategory(category, pageable);
        Page<ProductResponse> dtoPage = page.map(mapper::toResponse);
        log.debug("findByCategory(category='{}', page={}, size={}) → total {}",
                category, pageable.getPageNumber(), pageable.getPageSize(), page.getTotalElements());
        return dtoPage;
    }
}