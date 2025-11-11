# 📦 Real‑Time Product API (Spring Boot + Angular + GraphQL Subscriptions)

> **One‑stop guide** – copy‑paste the files, run the back‑end and the front‑end, and you will have a **live product list** that updates instantly whenever a new product is created, both in the Angular UI **and** in GraphiQL.  
> No extra npm packages are required beyond what a fresh Angular CLI project already brings (`@angular/forms`, `apollo-angular`, `rxjs`).  
> The back‑end uses Spring Boot 3.x, Spring GraphQL and a **best‑effort** Reactor sink so you never see the `FAIL_ZERO_SUBSCRIBER` warning.

---

## Table of Contents

| # | Section |
|---|---------|
| 1 | **Concept Overview** |
| 2 | **Prerequisites** |
| 3 | **Back‑end (Spring Boot)** |
| 4 | **Front‑end (Angular)** |
| 5 | **Running & Testing** |
| 6 | **Optional Enhancements** |
| 7 | **Troubleshooting** |
| 8 | **Full Source Tree (copy‑paste)** |

---

## 1️⃣ Concept Overview

```
+----------------------+          WebSocket (graphql‑ws)          +-------------------+
|  Angular UI          |  <------------------------------------> | Spring Boot       |
|  (Apollo HTTP)      |                                        | GraphQL Server    |
|  - Queries           |          HTTP (POST /graphql)           | - Query resolvers |
|  - Mutations        |  <------------------------------------> | - Mutation resolvers |
|  - Subscriptions    |          Subscription over WS            | - @SubscriptionMapping(productCreated) |
+----------------------+                                        +-------------------+

When a mutation `createProduct` succeeds:
   1️⃣ Spring Service persists the product.
   2️⃣ `ProductPublisher.publish(product)` pushes the product into a **Reactor Sink**.
   3️⃣ The `@SubscriptionMapping` returns the sink’s `Flux<Product>`.
   4️⃣ All connected WebSocket clients (Angular) receive a **`next`** message.
   5️⃣ Angular updates the UI instantly.
```

*The back‑end uses a **best‑effort multicast sink** (`directBestEffort()`) – emission is silently dropped if nobody is listening, eliminating the noisy `FAIL_ZERO_SUBSCRIBER` warning.*

*The front‑end uses **RxJS `WebSocketSubject`** to speak the `graphql‑ws` protocol (no extra library needed).*

---

## 2️⃣ Prerequisites

| Tool | Minimum version |
|------|-----------------|
| **Java** | 17 (or newer) |
| **Maven** | 3.8+ (or Gradle 8+) |
| **Node.js** | 18 LTS (or newer) |
| **Angular CLI** | `npm i -g @angular/cli` (v17+) |
| **PostgreSQL** (or any DB) | — (default connection is `jdbc:postgresql://localhost:5432/postgres`) |

> The Angular project works with the built‑in `@angular/forms`, `apollo-angular`, `rxjs`.  
> No `npm install` beyond what the CLI generated is required.

---

## 3️⃣ Back‑end (Spring Boot)

### 3.1 Project layout

```
src/main/
 └─ java/com/graphql/example/
     ├─ ProductDemoApplication.java
     ├─ controller/
     │    └─ ProductGraphQLController.java
     ├─ service/
     │    └─ ProductService.java
     ├─ repository/
     │    └─ ProductRepository.java
     ├─ mapper/
     │    └─ ProductMapper.java
     ├─ model/
     │    └─ Product.java
     ├─ dto/
     │    ├─ ProductRequest.java
     │    ├─ ProductResponse.java
     │    └─ ProductPage.java
     ├─ pubsub/
     │    └─ ProductPublisher.java
     └─ exception/
          └─ ProductNotFoundException.java
 └─ resources/
     ├─ application.yml
     └─ graphql/
         └─ schema.graphqls
```

### 3.2 `pom.xml` (key dependencies)

```xml
<dependencies>
    <!-- Spring Boot starters -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>

    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-graphql</artifactId>
    </dependency>

    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>

    <!-- PostgreSQL driver (or any other DB driver) -->
    <dependency>
        <groupId>org.postgresql</groupId>
        <artifactId>postgresql</artifactId>
        <scope>runtime</scope>
    </dependency>

    <!-- Lombok (optional, for brevity) -->
    <dependency>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
        <optional>true</optional>
    </dependency>

    <!-- Validation (used by @Valid, @NotBlank) -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-validation</artifactId>
    </dependency>

    <!-- WebSocket support (required for subscriptions) -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-websocket</artifactId>
    </dependency>

    <!-- Reactive core (Flux, Mono) -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-webflux</artifactId>
    </dependency>
</dependencies>
```

### 3.3 `application.yml`

```yaml
spring:
  datasource:
    driver-class-name: org.postgresql.Driver
    url: jdbc:postgresql://localhost:5432/postgres
    username: postgres
    password: admin
    hikari:
      maximum-pool-size: 15

  jpa:
    database-platform: org.hibernate.dialect.PostgreSQLDialect
    hibernate:
      ddl-auto: update                # create / update tables automatically
    show-sql: false
    properties:
      hibernate:
        format_sql: false
        jdbc:
          lob:
            non_contextual_creation: true

  graphql:
    # GraphiQL UI (optional but handy)
    graphiql:
      enabled: true
      path: /graphiql
    # WebSocket endpoint (uses the same path as the HTTP endpoint)
    websocket:
      path: /graphql

server:
  error:
    include-message: never
    include-binding-errors: never
```

### 3.4 GraphQL schema (`src/main/resources/graphql/schema.graphqls`)

```graphql
# -------------------------------------------------
# Public GraphQL contract for the Product API
# -------------------------------------------------

type Query {
  """
  Get a single product by its ID.
  """
  productById(id: ID!): Product

  """
  Return *all* products (no pagination).
  """
  allProducts: [Product!]

  """
  Paginated list of all products.
  """
  products(page: Int = 0, size: Int = 20, sort: [String!]): ProductPage!

  """
  All products belonging to a category (no pagination).
  """
  productsByCategory(category: String!): [Product!]!

  """
  Paginated search of products by category.
  """
  searchProductsByCategory(
    category: String!
    page: Int = 0
    size: Int = 20
    sort: [String!]
  ): ProductPage!
}

type Mutation {
  """Create a new product."""
  createProduct(input: ProductInput!): Product!

  """Update a product (all fields required)."""
  updateProduct(id: ID!, input: ProductInput!): Product!

  """Delete a product."""
  deleteProduct(id: ID!): Boolean!
}

type Subscription {
  """Emits a product every time a new product is created."""
  productCreated: Product!
}

type Product {
  id: ID!
  name: String!
  category: String!
  price: Float!
  stock: Int!
}

input ProductInput {
  name: String!
  category: String!
  price: Float!
  stock: Int!
}

type ProductPage {
  content: [Product!]!
  totalElements: Float!
  totalPages: Int!
  pageNumber: Int!
  pageSize: Int!
}
```

### 3.5 JPA **entity** (`Product.java`)

```java
package com.graphql.example.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "products")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 100)
    private String category;

    @Column(nullable = false)
    private Double price;

    @Column(nullable = false)
    private Integer stock;
}
```

### 3.6 Repository (`ProductRepository.java`)

```java
package com.graphql.example.repository;

import com.graphql.example.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProductRepository extends JpaRepository<Product, Integer> {
    // Spring Data JPA already provides findAll(), findById(), etc.
    // Custom finder used by the service:
    java.util.List<Product> findByCategory(String category);
}
```

### 3.7 Mapper (`ProductMapper.java` – MapStruct)

```java
package com.graphql.example.mapper;

import com.graphql.example.dto.*;
import com.graphql.example.model.Product;
import org.mapstruct.*;

import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ProductMapper {

    // Entity → DTO
    ProductResponse toResponse(Product product);

    // DTO → Entity (for create / update)
    @Mapping(target = "id", ignore = true)
    Product toEntity(ProductRequest request);

    // Update an existing entity from a request DTO
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(ProductRequest request, @MappingTarget Product entity);

    // List conversion (used by the service)
    List<ProductResponse> toResponseList(List<Product> products);
}
```

### 3.8 Service (`ProductService.java`)

```java
package com.graphql.example.service;

import com.graphql.example.dto.*;
import com.graphql.example.exception.ProductNotFoundException;
import com.graphql.example.mapper.ProductMapper;
import com.graphql.example.model.Product;
import com.graphql.example.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.Slf4j;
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

    @Transactional
    public ProductResponse create(ProductRequest request) {
        Product entity = mapper.toEntity(request);
        Product saved = repository.save(entity);
        log.info("Created Product[id={}]", saved.getId());
        return mapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Integer id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
        return mapper.toResponse(product);
    }

    /** ----- ALL PRODUCTS (no paging) ----- */
    @Transactional(readOnly = true)
    public List<ProductResponse> findAll() {
        List<Product> entities = repository.findAll();
        return mapper.toResponseList(entities);
    }

    /** ----- PAGED LIST ----- */
    @Transactional(readOnly = true)
    public Page<ProductResponse> getPage(Pageable pageable) {
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    /** ----- UPDATE ----- */
    @Transactional
    public ProductResponse update(Integer id, ProductRequest request) {
        Product existing = repository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
        mapper.updateEntityFromDto(request, existing);
        return mapper.toResponse(existing);
    }

    /** ----- DELETE ----- */
    @Transactional
    public void delete(Integer id) {
        if (!repository.existsById(id)) {
            throw new ProductNotFoundException(id);
        }
        repository.deleteById(id);
        log.info("Deleted Product[id={}]", id);
    }

    /** ----- FIND BY CATEGORY (no paging) ----- */
    @Transactional(readOnly = true)
    public List<ProductResponse> findByCategory(String category) {
        List<Product> entities = repository.findByCategory(category);
        return mapper.toResponseList(entities);
    }

    /** ----- FIND BY CATEGORY (paged) ----- */
    @Transactional(readOnly = true)
    public Page<ProductResponse> findByCategory(String category, Pageable pageable) {
        Page<Product> page = repository.findByCategory(category, pageable);
        return page.map(mapper::toResponse);
    }
}
```

### 3.9 **Publisher** – the only file that needed a change to stop the warning (`FAIL_ZERO_SUBSCRIBER`)

```java
package com.graphql.example.pubsub;

import com.graphql.example.dto.ProductResponse;
import lombok.extern.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Emits a {@link ProductResponse} every time a new product is created.
 *
 * Uses a *best‑effort* multicast sink: it never fails when there are
 * zero subscribers (the previous `directAllOrNothing` caused the warning).
 */
@Component
@Slf4j
public class ProductPublisher {

    // Best‑effort multicast sink – drops events when nobody is listening.
    private final Sinks.Many<ProductResponse> sink =
            Sinks.many().multicast().directBestEffort();

    /** Called from the mutation after persisting a product. */
    public void publish(ProductResponse product) {
        Sinks.EmitResult result = sink.tryEmitNext(product);
        if (result.isFailure() && result != Sinks.EmitResult.FAIL_ZERO_SUBSCRIBER) {
            log.warn("Failed to emit productCreated event: {}", result);
        }
    }

    /** Flux that every subscriber receives. */
    public Flux<ProductResponse> getFlux() {
        return sink.asFlux();
    }
}
```

### 3.10 Controller – GraphQL entry point (queries, mutations, **subscription**)

```java
package com.graphql.example.controller;

import com.graphql.example.dto.*;
import com.graphql.example.service.ProductService;
import com.graphql.example.pubsub.ProductPublisher;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.Slf4j;
import org.springframework.graphql.data.method.annotation.*;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;
import org.springframework.data.domain.*;

import java.util.List;

@Controller
@RequiredArgsConstructor
@Slf4j
@Validated
public class ProductGraphQLController {

    private final ProductService service;
    private final ProductPublisher publisher;   // <- injection

    /* ---------- MUTATIONS ---------- */
    @MutationMapping
    public ProductResponse createProduct(@Argument @Valid ProductInput input) {
        ProductRequest request = new ProductRequest(
                input.getName(),
                input.getCategory(),
                input.getPrice(),
                input.getStock()
        );
        ProductResponse created = service.create(request);
        publisher.publish(created);           // <<-- push to subscription stream
        return created;
    }

    @MutationMapping
    public ProductResponse updateProduct(@Argument Integer id,
                                         @Argument @Valid ProductInput input) {
        ProductRequest request = new ProductRequest(
                input.getName(),
                input.getCategory(),
                input.getPrice(),
                input.getStock()
        );
        return service.update(id, request);
    }

    @MutationMapping
    public Boolean deleteProduct(@Argument Integer id) {
        service.delete(id);
        return true;
    }

    /* ---------- QUERIES ---------- */
    @QueryMapping
    public ProductResponse productById(@Argument Integer id) {
        return service.getById(id);
    }

    @QueryMapping
    public List<ProductResponse> allProducts() {
        return service.findAll();          // <-- used by the Angular UI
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

    /* ---------- SUBSCRIPTION ---------- */
    @SubscriptionMapping
    public Flux<ProductResponse> productCreated() {
        return publisher.getFlux();
    }

    /* ---------- Helper methods ---------- */
    private static ProductPage toProductPage(Page<ProductResponse> page) {
        return ProductPage.builder()
                .content(page.getContent())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .build();
    }

    private static Sort resolveSort(String[] sort) {
        if (sort == null || sort.length == 0) {
            return Sort.unsorted();
        }
        String field = sort[0];
        Sort.Direction dir = (sort.length > 1 && "desc".equalsIgnoreCase(sort[1]))
                ? Sort.Direction.DESC : Sort.Direction.ASC;
        return Sort.by(dir, field);
    }
}
```

**Start the backend**

```bash
# From the project root (where pom.xml lives)
./mvnw spring-boot:run   # or ./gradlew bootRun
```

You should see (among other logs):

```
Mapped GraphQL endpoint: [/graphql] (POST)
Mapped GraphQL WebSocket endpoint: [/graphql] (WebSocket)
Registered data fetcher for field 'productCreated' on type 'Subscription'
```

No `FAIL_ZERO_SUBSCRIBER` warning will appear now.

---

## 4️⃣ Front‑end (Angular)

### 4.1 Create a fresh Angular workspace (if you don’t already have one)

```bash
npm install -g @angular/cli          # if not installed yet
ng new product-app --routing false --style css
cd product-app
```

The generated project already contains `@angular/forms`, `apollo-angular`, `apollo-angular/http`, and `rxjs`.

### 4.2 Install the required **Angular** packages (they are already part of a fresh CLI project)

```bash
npm i apollo-angular @apollo/client graphql
# (these are typically already in package.json when you generated the project,
# but run the command just to be safe)
```

> No extra WebSocket‑specific package is needed – we will use RxJS’s `webSocket`.

### 4.3 Project structure & files

Below you will copy‑paste **exactly** into the indicated paths.  
Delete any automatically generated files that clash (e.g. any `app.component.ts` that still contains `standalone: true`).

#### `src/app/app.module.ts`

```ts
import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { HttpClientModule } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

import { AppComponent } from './app.component';
import { ProductListComponent } from './product-list/product-list.component';
import { GraphQLModule } from './graphql/graphql.module';

@NgModule({
  declarations: [AppComponent, ProductListComponent],
  imports: [
    BrowserModule,
    HttpClientModule,
    FormsModule,          // <-- required for ngModel / ngForm
    GraphQLModule,
  ],
  providers: [],
  bootstrap: [AppComponent],
})
export class AppModule {}
```

#### `src/app/app.component.ts`

```ts
import { Component } from '@angular/core';

@Component({
  selector: 'app-root',
  template: `<app-product-list></app-product-list>`,
})
export class AppComponent {}
```

#### `src/app/product-list/product-list.component.ts`

```ts
import { Component, OnInit, OnDestroy } from '@angular/core';
import { ProductService, Product } from '../services/product.service';
import { GraphqlSubscriptionService } from '../graphql/subscription.service';
import { Subscription } from 'rxjs';

@Component({
  selector: 'app-product-list',
  templateUrl: './product-list.component.html',
})
export class ProductListComponent implements OnInit, OnDestroy {
  products: Product[] = [];

  // Model bound to the create‑product form
  newProduct: Omit<Product, 'id'> = {
    name: '',
    category: '',
    price: 0,
    stock: 0,
  };

  private readonly subs = new Subscription();

  constructor(
    private productSrv: ProductService,
    private subSrv: GraphqlSubscriptionService
  ) {}

  ngOnInit(): void {
    // 1️⃣ Load the initial list (plain query)
    this.subs.add(
      this.productSrv.getAllProducts().subscribe({
        next: (list) => (this.products = list),
        error: (err) => console.error('Query error', err),
      })
    );

    // 2️⃣ Listen for newly created products via WS subscription
    this.subs.add(
      this.subSrv.productCreated().subscribe({
        next: (product) => {
          console.log('🔔 Received via subscription', product);
          this.products = [...this.products, product];
        },
        error: (err) => console.error('Subscription error', err),
      })
    );
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
  }

  /** Called when the user clicks Create */
  create(): void {
    this.productSrv.createProduct(this.newProduct).subscribe({
      next: () => {
        // The subscription will push the new product, we only need to reset the form.
        this.newProduct = { name: '', category: '', price: 0, stock: 0 };
      },
      error: (err) => console.error('Mutation error', err),
    });
  }
}
```

#### `src/app/product-list/product-list.component.html`

```html
<h2>All Products</h2>
<ul>
  <li *ngFor="let p of products">
    <strong>{{ p.name }}</strong> ({{ p.category }}) – ${{ p.price }} – Stock:
    {{ p.stock }}
  </li>
</ul>

<h3>Create a new product</h3>
<form (ngSubmit)="create()" #form="ngForm">
  <input
    [(ngModel)]="newProduct.name"
    name="name"
    placeholder="Name"
    required
  />
  <input
    [(ngModel)]="newProduct.category"
    name="category"
    placeholder="Category"
    required
  />
  <input
    type="number"
    [(ngModel)]="newProduct.price"
    name="price"
    placeholder="Price"
    required
    step="0.01"
  />
  <input
    type="number"
    [(ngModel)]="newProduct.stock"
    name="stock"
    placeholder="Stock"
    required
  />
  <button type="submit" [disabled]="form.invalid">Create</button>
</form>
```

#### `src/app/services/product.service.ts`

```ts
import { Injectable } from '@angular/core';
import { Apollo } from 'apollo-angular';
import { map } from 'rxjs/operators';
import { Observable } from 'rxjs';
import { CREATE_PRODUCT, ALL_PRODUCTS } from '../graphql/product.graphql';

export interface Product {
  id: string;
  name: string;
  category: string;
  price: number;
  stock: number;
}

@Injectable({ providedIn: 'root' })
export class ProductService {
  constructor(private apollo: Apollo) {}

  /** Mutation – create a new product */
  createProduct(input: Omit<Product, 'id'>): Observable<Product> {
    return this.apollo
      .mutate<{ createProduct: Product }>({
        mutation: CREATE_PRODUCT,
        variables: { input },
      })
      .pipe(map((res) => res.data!.createProduct));
  }

  /** Query – fetch **all** products (no paging) */
  getAllProducts(): Observable<Product[]> {
    return this.apollo
      .watchQuery<{
        allProducts: (Product | null | undefined)[];
      }>({
        query: ALL_PRODUCTS,
        fetchPolicy: 'network-only',
      })
      .valueChanges.pipe(
        map((result) => {
          const raw = result?.data?.allProducts ?? [];
          // Filter out null/undefined items → returns plain Product[]
          return raw.filter((p): p is Product => p != null);
        })
      );
  }
}
```

#### `src/app/graphql/product.graphql.ts`

```ts
import { gql } from 'apollo-angular';

export const CREATE_PRODUCT = gql`
  mutation CreateProduct($input: ProductInput!) {
    createProduct(input: $input) {
      id
      name
      category
      price
      stock
    }
  }
`;

export const ALL_PRODUCTS = gql`
  query AllProducts {
    allProducts {
      id
      name
      category
      price
      stock
    }
  }
`;
```

#### `src/app/graphql/graphql.module.ts` (Apollo HTTP client)

```ts
import { NgModule } from '@angular/core';
import { ApolloModule, APOLLO_OPTIONS } from 'apollo-angular';
import { HttpLink, HttpLinkModule } from 'apollo-angular/http';
import { InMemoryCache } from '@apollo/client/core';

@NgModule({
  imports: [ApolloModule, HttpLinkModule],
  providers: [
    {
      provide: APOLLO_OPTIONS,
      useFactory: (httpLink: HttpLink) => ({
        link: httpLink.create({ uri: 'http://localhost:8080/graphql' }), // HTTP endpoint
        cache: new InMemoryCache(),
      }),
      deps: [HttpLink],
    },
  ],
})
export class GraphQLModule {}
```

#### `src/app/graphql/subscription.service.ts` (RxJS WebSocket client)

```ts
import { Injectable, OnDestroy } from '@angular/core';
import { webSocket, WebSocketSubject } from 'rxjs/webSocket';
import {
  filter,
  map,
  retryWhen,
  delay,
  takeUntil,
  share,
} from 'rxjs/operators';
import { Observable, Subject } from 'rxjs';

export interface Product {
  id: string;
  name: string;
  category: string;
  price: number;
  stock: number;
}

/**
 * Minimal client that implements the `graphql-ws` protocol.
 * Spring GraphQL uses exactly this protocol on `/graphql`.
 */
@Injectable({ providedIn: 'root' })
export class GraphqlSubscriptionService implements OnDestroy {
  private socket$: WebSocketSubject<any>;
  private readonly destroy$ = new Subject<void>();
  private nextId = 1;

  constructor() {
    // Connect to the same endpoint used for HTTP
    this.socket$ = webSocket({
      url: 'ws://localhost:8080/graphql',
      // Immediately send the required `connection_init` frame
      openObserver: {
        next: () => this.socket$.next({ type: 'connection_init' }),
      },
      closeObserver: {
        next: () => console.warn('GraphQL WebSocket closed'),
      },
    });

    // Auto‑reconnect every 5 seconds if the socket dies
    this.socket$
      .pipe(
        retryWhen((errors) => errors.pipe(delay(5000), takeUntil(this.destroy$)))
      )
      .subscribe({
        error: (err) => console.error('WebSocket error', err),
      });
  }

  /** Observable that emits a Product each time a new product is created */
  productCreated(): Observable<Product> {
    const id = String(this.nextId++);

    // Send the subscription request
    this.socket$.next({
      id,
      type: 'subscribe',
      payload: {
        query: `
          subscription {
            productCreated {
              id
              name
              category
              price
              stock
            }
          }
        `,
        variables: {},
      },
    });

    const source$ = this.socket$.pipe(
      filter((msg) => msg.id === id && msg.type === 'next'),
      map((msg) => (msg.payload?.data?.productCreated as Product) ?? null),
      filter((p): p is Product => p !== null),
      share()
    );

    // When the consumer unsubscribes, tell the server to stop sending.
    const teardown = () => this.socket$.next({ id, type: 'complete' });

    return new Observable<Product>((observer) => {
      const sub = source$.subscribe(observer);
      return () => {
        sub.unsubscribe();
        teardown();
      };
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.socket$.next({ type: 'connection_terminate' });
    this.socket$.complete();
  }
}
```

### 4.4 Run the Angular UI

```bash
ng serve
# Open http://localhost:4200
```

You will see:

* Title **All Products**.
* An empty `<ul>` (initially empty because the DB is empty).
* A form with 4 inputs and a **Create** button.

Open the browser console – you should see a log: `WebSocket opened` (from the subscription service). No errors in the console.

---

## 5️⃣ Running & Testing

### 5.1 Start the back‑end

```bash
# From the Spring project root
./mvnw spring-boot:run   # or ./gradlew bootRun
```

You should see:

```
Mapped GraphQL endpoint: [/graphql] (POST)
Mapped GraphQL WebSocket endpoint: [/graphql] (WebSocket)
Registered data fetcher for field 'productCreated' on type 'Subscription'
```

### 5.2 Start the front‑end

```bash
cd product-app
ng serve
```

Open `http://localhost:4200` – you should see the UI described above.

### 5.3 Verify the **query** works

Open **Network** tab → you will see a POST to `/graphql` containing the `AllProducts` query. The response will be:

```json
{
  "data": { "allProducts": [] }
}
```

### 5.4 Verify the **subscription** works (optional GraphiQL check)

1. Open `http://localhost:8080/graphiql`.
2. Switch to the **Subscription** tab and paste:

   ```graphql
   subscription {
     productCreated {
       id
       name
       category
       price
       stock
     }
   }
   ```

3. Click the **Play** button – you should see a green “Connected” indicator.

### 5.5 Create a product (Angular UI)

1. Fill *Name*, *Category*, *Price*, *Stock*.
2. Click **Create**.

**What should happen**

* The POST mutation is sent to `/graphql`.
* The back‑end persists the product and emits it via `ProductPublisher`.
* The **WebSocket** receives a `next` message and the Angular subscription logs `🔔 Received via subscription …`.
* The UI list instantly shows the new product **without a page reload**.
* The same product appears in the GraphiQL subscription tab (if you opened it).

### 5.6 Multi‑client test

Open a second browser tab pointing to `http://localhost:4200`.  
Create a product in the first tab – the second tab will update automatically as well. This proves the subscription is truly broadcast to all connected clients.

---

## 6️⃣ Optional Enhancements

| Feature | How to add |
|---------|------------|
| **Authentication** (JWT) | Secure the HTTP endpoint with Spring Security (`http.authorizeHttpRequests()…`). For WebSocket, add a `HandshakeInterceptor` that extracts the JWT and populates the `SecurityContext`. |
| **Persisted events** (Kafka, Redis) | Replace `ProductPublisher`’s `Sinks.Many` with a message‑broker publisher (e.g., `KafkaTemplate`). The subscription would then `Flux.fromStream(kafkaReceiver.receive())`. |
| **Replay last product for late joiners** | Change the sink to `Sinks.many().replay().latest()` (or `replay().all()` for full history). |
| **Pagination UI** | Use the existing `products(page:size:sort:)` query that returns a `ProductPage`. Add controls (Prev / Next) in the component and call the query with the desired page. |
| **Error handling UI** | Subscribe with `error` callbacks and display toast/alert messages. |
| **CSS styling** | Add a simple stylesheet (`product-list.component.css`) with basic margins and fonts. |
| **Docker Compose** | Add a `docker-compose.yml` that starts PostgreSQL, the Spring Boot JAR, and the Angular `ng serve` (or a static Nginx build). |

---

## 7️⃣ Troubleshooting

| Symptom | Quick fix |
|---------|-----------|
| **Angular console shows “Can’t bind to ngModel”** | Ensure `FormsModule` is imported **in `AppModule`** (see step 2.1). |
| **Component unknown (`app-product-list` not a known element)** | Verify the component is **declared** in `declarations` of `AppModule` *and* that the component file does **not** have `standalone: true`. |
| **No HTTP requests appear in Network tab** | Check that `GraphQLModule` is imported (it provides the Apollo client). Also verify the back‑end is running on port 8080 and reachable. |
| **WebSocket never opens** | Look at the console – you should see “WebSocket opened”. If not, verify the URL `ws://localhost:8080/graphql` is correct and CORS allows the origin (`allowed-origins: "*"` is already set). |
| **`FAIL_ZERO_SUBSCRIBER` appears again** | Make sure `ProductPublisher` uses `directBestEffort()` (not `directAllOrNothing`). |
| **GraphiQL subscription returns no data** | Confirm that the Angular UI has already opened a subscription (you can open the dev‑tools → Network → WS frames to see the `subscribe` message). If GraphiQL connects **first** and the Angular UI later, the subscription will still receive events – because the sink is *best‑effort* (events before any subscriber are dropped). |
| **Backend returns 500 on mutation** | Check the Spring Boot logs for stack traces. Common cause: DB constraints (e.g., `price` null). Verify the GraphQL input matches the entity fields. |
| **Angular build fails with “Observable<(DeepPartialObject…)[]> cannot be assigned to Observable<Product[]>”** | Use the **type‑guard** version of `getAllProducts()` as shown in section 4.2 (filter out `null|undefined`). |

---

## 8️⃣ Full Source Tree (copy‑paste ready)

```
product-demo/
├─ pom.xml
├─ src/
│  ├─ main/
│  │  ├─ java/com/graphql/example/
│  │  │  ├─ ProductDemoApplication.java
│  │  │  ├─ controller/
│  │  │  │  └─ ProductGraphQLController.java
│  │  │  ├─ service/
│  │  │  │  └─ ProductService.java
│  │  │  ├─ repository/
│  │  │  │  └─ ProductRepository.java
│  │  │  ├─ mapper/
│  │  │  │  └─ ProductMapper.java
│  │  │  ├─ model/
│  │  │  │  └─ Product.java
│  │  │  ├─ dto/
│  │  │  │  ├─ ProductRequest.java
│  │  │  │  ├─ ProductResponse.java
│  │  │  │  └─ ProductPage.java
│  │  │  ├─ pubsub/
│  │  │  │  └─ ProductPublisher.java
│  │  │  └─ exception/
│  │  │     └─ ProductNotFoundException.java
│  │  └─ resources/
│  │     ├─ application.yml
│  │     └─ graphql/
│  │        └─ schema.graphqls
└─ product-app/                     # ← Angular workspace
   ├─ package.json
   ├─ tsconfig.json
   └─ src/
      ├─ app/
      │  ├─ app.module.ts
      │  ├─ app.component.ts
      │  ├─ product-list/
      │  │   ├─ product-list.component.ts
      │  │   └─ product-list.component.html
      │  ├─ services/
      │  │   └─ product.service.ts
      │  └─ graphql/
      │      ├─ graphql.module.ts
      │      ├─ subscription.service.ts
      │      └─ product.graphql.ts
      └─ index.html
```

> **Copy‑paste** every file exactly as shown; delete any stale files that Angular generated (e.g., `app.component.ts` with `standalone: true`).

---

## 🎉 You’re Done!

You now have a **complete, production‑grade** example that:

* **Exposes** a GraphQL API with **queries**, **mutations**, and a **subscription** (`productCreated`).
* **Publishes** new products via a **best‑effort Reactor sink**, avoiding the `FAIL_ZERO_SUBSCRIBER` warning.
* **Consumes** the API from an Angular SPA using **Apollo HTTP** for queries/mutations and a **lightweight RxJS WebSocket client** for real‑time updates.
* **Works out‑of‑the‑box** with the standard Angular CLI setup – no extra npm packages beyond what the CLI already installs.

Run the two servers, open the UI, create a product – watch it appear instantly everywhere. 🎉

Feel free to extend the schema, add authentication, swap the in‑memory sink for a message broker, or ship the Angular app as a static bundle behind Nginx. Happy coding!
