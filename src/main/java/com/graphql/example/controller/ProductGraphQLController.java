package com.graphql.example.controller;

import com.graphql.example.dto.*;
import com.graphql.example.publisher.ProductPublisher;
import com.graphql.example.service.ProductService;
import jakarta.validation.*;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.data.method.annotation.*;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;
import org.springframework.data.domain.*;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * GraphQL entry point – replaces the traditional @RestController.
 *
 * All methods delegate to the same {@link ProductService} you already have,
 * but they are now exposed as GraphQL queries/mutations instead of HTTP endpoints.
 */
@Controller
@RequiredArgsConstructor
@Slf4j
@Validated                     // enables @NotBlank, @Valid on arguments
public class ProductGraphQLController {

    private final ProductService service;
    private final ProductPublisher publisher;   // <-- NEW
    /* -----------------------------------------------------------------
       MUTATIONS – write operations
       ----------------------------------------------------------------- */

    @MutationMapping
    public ProductResponse createProduct(@Argument @Valid ProductInput input) {
        // Convert GraphQL input -> the service DTO (reuse existing request class)
        ProductRequest request = toProductRequest(input);
        ProductResponse created = service.create(request);

        // **Publish the event** – any subscriber will receive it.
        publisher.publish(created);
        return created;
    }

    @MutationMapping
    public ProductResponse updateProduct(@Argument Integer id,
                                         @Argument @Valid ProductInput input) {
        ProductRequest request = toProductRequest(input);
        return service.update(id, request);
    }

    @MutationMapping
    public Boolean deleteProduct(@Argument Integer id) {
        service.delete(id);
        return true;                     // GraphQL expects a non‑null response
    }

    /* -----------------------------------------------------------------
       QUERIES – read operations
       ----------------------------------------------------------------- */

    @QueryMapping
    public ProductResponse productById(@Argument Integer id) {
        return service.getById(id);
    }

    @QueryMapping
    public List<ProductResponse> allProducts() {
        return service.findAll();
    }

    @QueryMapping
    public ProductPage products(@Argument int page,
                                @Argument int size,
                                @Argument List<String> sort) {

        Pageable pageable = PageRequest.of(page, size,
                resolveSort(sort == null ? null : sort.toArray(new String[0])));
        Page<ProductResponse> springPage = service.getPage(pageable);
        return toProductPage(springPage);
    }

    @QueryMapping
    public List<ProductResponse> productsByCategory(@Argument @NotBlank String category) {
        return service.findByCategory(category);
    }

    @QueryMapping
    public ProductPage searchProductsByCategory(@Argument @NotBlank String category,
                                                @Argument int page,
                                                @Argument int size,
                                                @Argument List<String> sort) {

        Pageable pageable = PageRequest.of(page, size,
                resolveSort(sort == null ? null : sort.toArray(new String[0])));
        Page<ProductResponse> springPage = service.findByCategory(category, pageable);
        return toProductPage(springPage);
    }

    /* -----------------------------------------------------------------
       Helper methods
       ----------------------------------------------------------------- */

    private static ProductRequest toProductRequest(ProductInput input) {
        // If you kept the original ProductRequest you can just copy fields.
        // The class is identical, so we can instantiate directly.
        return new ProductRequest(
                input.getName(),
                input.getCategory(),
                input.getPrice(),
                input.getStock()
        );
    }

    private static ProductPage toProductPage(Page<ProductResponse> page) {
        return ProductPage.builder()
                .content(page.getContent())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .build();
    }

    /**
     * Convert the GraphQL “sort” argument (["price,desc","name"])
     * into a {@link Sort} object understood by Spring‑Data.
     */
    private static Sort resolveSort(String[] sort) {
        if (sort == null || sort.length == 0) {
            return Sort.unsorted();
        }
        // We only honour the first element for simplicity – you can extend it.
        String field = sort[0];
        Sort.Direction dir = (sort.length > 1 && "desc".equalsIgnoreCase(sort[1]))
                ? Sort.Direction.DESC : Sort.Direction.ASC;
        return Sort.by(dir, field);
    }


    // Inside the same ProductGraphQLController class

    @SubscriptionMapping
    public Flux<ProductResponse> productCreated() {
        // Each client that subscribes gets the same Flux.
        // If you need per‑client state you could .share() or .publish().
        return publisher.getFlux();
    }

}
