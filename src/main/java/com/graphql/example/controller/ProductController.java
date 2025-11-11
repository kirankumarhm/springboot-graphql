//package com.graphql.example.controller;
//
//import com.graphql.example.dto.ProductRequest;
//import com.graphql.example.dto.ProductResponse;
//import com.graphql.example.service.ProductService;
//import jakarta.validation.Valid;
//import jakarta.validation.constraints.NotBlank;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.data.domain.*;
//import org.springframework.http.*;
//import org.springframework.validation.annotation.Validated;
//import org.springframework.web.bind.annotation.*;
//import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
//
//import java.util.List;
//
//@RestController
//@RequestMapping("/api/v1/products")
//@RequiredArgsConstructor
//@Slf4j
//@Validated
//public class ProductController {
//
//    private final ProductService service;
//
//    /**
//     * POST /api/v1/products
//     * Create a new product.
//     */
//    @PostMapping
//    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
//        ProductResponse created = service.create(request);
//        // According to REST best‑practice we return 201 + Location header
//        return ResponseEntity.created(
//                        // Build the URI of the newly created resource
//                        ServletUriComponentsBuilder.fromCurrentRequest()
//                                .path("/{id}")
//                                .buildAndExpand(created.getId())
//                                .toUri())
//                .body(created);
//    }
//
//    /**
//     * GET /api/v1/products/all
//     *
//     * Returns every product in the system – **use with care on large tables**.
//     * For typical UI listings you should prefer the paged endpoint
//     * {@code GET /api/v1/products}.
//     *
//     * @return list of {@link ProductResponse}
//     */
//    @GetMapping("/all")
//    public ResponseEntity<List<ProductResponse>> findAll() {
//        List<ProductResponse> allProducts = service.findAll();
//        return ResponseEntity.ok(allProducts);
//    }
//
//    /**
//     * GET /api/v1/products/{id}
//     */
//    @GetMapping("/{id}")
//    public ResponseEntity<ProductResponse> getOne(@PathVariable Integer id) {
//        ProductResponse product = service.getById(id);
//        return ResponseEntity.ok(product);
//    }
//
//    /**
//     * GET /api/v1/products
//     * Supports pagination & sorting via Spring Data's Pageable.
//     *
//     * Example: GET /api/v1/products?page=0&size=20&sort=price,desc
//     */
//    @GetMapping
//    public ResponseEntity<Page<ProductResponse>> list(
//            Pageable pageable) {
//
//        // Spring will automatically bind ?page=&size=&sort= parameters to Pageable
//        Page<ProductResponse> page = service.getPage(pageable);
//        return ResponseEntity.ok(page);
//    }
//
//    /**
//     * PUT /api/v1/products/{id}
//     * Full update – the request must contain *all* updatable fields.
//     */
//    @PutMapping("/{id}")
//    public ResponseEntity<ProductResponse> update(@PathVariable Integer id,
//                                                  @Valid @RequestBody ProductRequest request) {
//        ProductResponse updated = service.update(id, request);
//        return ResponseEntity.ok(updated);
//    }
//
//    /**
//     * DELETE /api/v1/products/{id}
//     */
//    @DeleteMapping("/{id}")
//    @ResponseStatus(HttpStatus.NO_CONTENT)
//    public void delete(@PathVariable Integer id) {
//        service.delete(id);
//    }
//
//
//    /* -------------------------------------------------------------
//    1️⃣  Simple, non‑paged endpoint – returns **all** products
//         that match the supplied category.
//    ------------------------------------------------------------- */
//    @GetMapping("/category/{category}")
//    public ResponseEntity<List<ProductResponse>> getByCategory(
//            @PathVariable @NotBlank String category) {
//
//        List<ProductResponse> result = service.findByCategory(category);
//        return ResponseEntity.ok(result);
//    }
//
//    /* -------------------------------------------------------------
//       2️⃣  Paged search endpoint – useful for UI tables.
//           Same path (/search) but you can pass any combination of:
//
//           * category (mandatory)
//           * page     (default 0)
//           * size     (default 20)
//           * sort     (e.g. sort=price,desc)
//
//       ------------------------------------------------------------- */
//    @GetMapping("/search")
//    public ResponseEntity<Page<ProductResponse>> searchByCategory(
//            @RequestParam @NotBlank String category,
//            @RequestParam(defaultValue = "0") int page,
//            @RequestParam(defaultValue = "20") int size,
//            @RequestParam(required = false) String[] sort) {
//
//        Pageable pageable = PageRequest.of(page, size, resolveSort(sort));
//        Page<ProductResponse> result = service.findByCategory(category, pageable);
//        return ResponseEntity.ok(result);
//    }
//
//    /* -------------------------------------------------------------
//       Helper that converts Spring’s `sort` param (String[]) into a
//       `Sort` object. Allows the same “field,desc” syntax you already
//       use on the generic /api/v1/products endpoint.
//       ------------------------------------------------------------- */
//    private Sort resolveSort(String[] sort) {
//        if (sort == null || sort.length == 0) {
//            return Sort.unsorted();
//        }
//        // Accept either "field" or "field,desc"
//        String field = sort[0];
//        Sort.Direction dir = (sort.length > 1 && "desc".equalsIgnoreCase(sort[1]))
//                ? Sort.Direction.DESC : Sort.Direction.ASC;
//        return Sort.by(dir, field);
//    }
//}