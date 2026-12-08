# AGENTS.md — Java 21+ & Spring Boot 3.x Engineering Standards

## 1. Agent Operational Rules

- **Verify Before Finishing:** Always run `./mvnw test-compile` and execute relevant unit tests (`./mvnw test -Dtest=ClassName`) before completing any task.
- **No Unapproved Dependencies:** Do not modify `pom.xml` to add new dependencies without explicit confirmation. Prefer standard Java 21 APIs and existing Spring Boot starters first.
- **Immutable Migrations:** Never modify already-committed Flyway or Liquibase migration scripts; always create a new versioned migration file.
- **Minimal Diffs:** Keep edits scoped strictly to the requested task. Do not reformat or refactor unrelated files.

## 2. Maven Build & Tooling Standards

- **Maven Wrapper:** Always execute Maven via `./mvnw` rather than a globally installed `mvn` binary to guarantee version consistency.
- **Target Versions:** Java 21+ (`<java.version>21</java.version>`) and Spring Boot 3.x (`jakarta.*` namespace only; never `javax.*`).
- **Dependency Management:**
  - Inherit from `spring-boot-starter-parent` (or import `spring-boot-dependencies` BOM) and omit explicit `<version>` tags on BOM-managed dependencies.
  - Keep `<properties>` clean; declare versions for non-managed dependencies as properties rather than hardcoding them in `<dependencies>`.
- **Plugins & Test Separation:**
  - **Surefire (`*Test.java`):** Runs fast unit and slice tests during `./mvnw test`.
  - **Failsafe (`*IT.java`):** Runs Testcontainers integration tests during `./mvnw verify`.
  - **Spotless:** Run `./mvnw spotless:apply` if configured to enforce consistent Java formatting (Palantir or Google Java Format).
- **Mapping & Boilerplate:**
  - Use **MapStruct** (`componentModel = "spring"`) for compile-time DTO mapping; avoid reflection-based mappers.
  - Restrict **Lombok** to `@Slf4j` and `@RequiredArgsConstructor`; use native Java `record` types instead of `@Data` or `@Value`.

## 3. Core Java 21+ Best Practices

- **Immutability First:** Declare fields `private final` by default. Use `record` for immutable data carriers (DTOs, events, config properties) and unmodifiable collections (`List.of()`, `Set.of()`, `Map.of()`, `Stream.toList()`).
- **Domain Modeling:** Model finite states and closed type hierarchies with `sealed` interfaces/classes paired with exhaustive `switch` expressions (omit `default` branches on sealed types so the compiler enforces completeness).
- **Pattern Matching:** Use pattern matching for `instanceof` and `switch` (including record patterns) instead of manual type casting.
- **Null Handling:**
  - Never use `Optional` as a method parameter or class field; use it strictly as a return type when absence is a valid outcome.
  - Never call `.get()` directly on an `Optional`—use `.orElseThrow()`, `.map()`, or `.orElseGet()`.
  - Return empty collections (`List.of()`) instead of `null`.
- **Streams & Loops:** Keep stream pipelines short, readable, and side-effect-free. Use standard `for` loops when logic involves complex state, checked exceptions, or early exits.
- **Exception Handling:**
  - Catch specific exceptions rather than generic `Exception` or `Throwable`. Never swallow exceptions silently.
  - Use domain-specific `RuntimeException` subclasses for business errors and map them centrally at the web layer.
  - Always use `try-with-resources` for `AutoCloseable` resources.
- **Date/Time & Virtual Threads:**
  - Use `java.time` (`Instant`, `LocalDate`, `ZonedDateTime`, `Duration`) exclusively; never use `java.util.Date` or `Calendar`.
  - With Virtual Threads enabled (`spring.threads.virtual.enabled=true`), replace `synchronized` blocks around blocking I/O with `ReentrantLock` to avoid carrier thread pinning.

## 4. Architecture & Project Layout

- **Root Application:** Place `@SpringBootApplication` in the root package (`com.company.service`) so component scanning discovers all subpackages automatically.
- **Package by Feature:** Group code by business domain rather than technical layer:
  ```text
  src/
  ├── main/
  │   ├── java/com/company/service/
  │   │   ├── ServiceApplication.java
  │   │   ├── config/          # Security, OpenAPI, global beans
  │   │   ├── common/          # Shared exceptions, ProblemDetail handlers
  │   │   └── order/           # Feature domain
  │   │       ├── OrderController.java
  │   │       ├── OrderService.java
  │   │       ├── OrderRepository.java
  │   │       ├── OrderMapper.java
  │   │       ├── Order.java
  │   │       └── dto/
  │   │           ├── CreateOrderRequest.java
  │   │           └── OrderResponse.java
  │   └── resources/
  │       ├── application.yml
  │       └── db/migration/    # Flyway SQL scripts (V1__init.sql)
  └── test/
      └── java/com/company/service/
          └── order/
              ├── OrderServiceTest.java     # Unit test (Surefire)
              ├── OrderControllerTest.java  # @WebMvcTest slice (Surefire)
              └── OrderIntegrationIT.java   # Testcontainers IT (Failsafe)
  ```

## 5. Spring Boot 3.x Conventions

- **Dependency Injection:** Use constructor injection exclusively (`private final` fields). Never use `@Autowired` on fields.
- **Configuration Properties:** Bind configuration via `@ConfigurationProperties` on `@Validated` `record` classes rather than scattered `@Value` annotations.
- **REST APIs:**
  - Keep `@RestController` thin; delegate all business logic to `@Service`.
  - Never accept or return JPA `@Entity` objects in controller endpoints—always convert to/from DTOs.
  - Validate request DTOs with `@Valid` and Jakarta Validation (`@NotNull`, `@NotBlank`, `@Size`).
  - Handle exceptions globally with `@RestControllerAdvice` returning RFC 9457 `ProblemDetail`.
- **Persistence (JPA):**
  - Place `@Transactional` on `@Service` methods (`readOnly = true` for read queries), never on controllers.
  - Default all associations (`@OneToMany`, `@ManyToOne`) to `FetchType.LAZY`; resolve N+1 queries with `@EntityGraph` or `JOIN FETCH`.
  - Set `spring.jpa.hibernate.ddl-auto=validate` (or `none`) in shared and production profiles.

## 6. Security, Logging & Testing Commands

- **Security:** Configure `SecurityFilterChain` beans using the Spring Security 6 lambda DSL. Externalize all secrets via environment variables.
- **Logging:** Use SLF4J parameterized logging (`log.info("Order created orderId={}", orderId)`). Never concatenate strings in log calls or log sensitive data/PII.
- **Key Maven Commands:**
  - `./mvnw test` — Run fast unit (`*Test`) and web/data slice tests (JUnit 5, Mockito, AssertJ).
  - `./mvnw verify` — Run full build including integration tests (`*IT`) using `@SpringBootTest` + `@ServiceConnection` + **Testcontainers** (never H2).

## 7. Binary & Photo Storage Best Practices

- **Keep Binaries Out of the Database:** Do not store image or file binaries as `BYTEA`/BLOB columns in PostgreSQL. Store binaries in object storage (S3, Cloudflare R2, GCS, or MinIO) or on a persistent local volume, and persist only relative storage keys and metadata in the database.
- **Abstract Storage Behind an Interface:** Access file/object storage through a domain-neutral interface (e.g., `PhotoStorage`) so local filesystem storage can be swapped for S3/MinIO without changing services or controllers.
- **Relative Keys & Generated Filenames:** Never store absolute OS paths or full URLs in the database, and never trust user-supplied filenames on disk. Generate random UUID-based relative keys (e.g., `persons/{personId}/{uuid}.jpg`) and validate resolved paths against the configured base directory to prevent path traversal.
- **Separate Multipart & Streaming Endpoints:** Do not embed Base64-encoded binaries in JSON CRUD payloads. Serve uploads via `multipart/form-data` and downloads by streaming `Resource` responses with `Content-Type`, `ETag`, and `Cache-Control` headers; include only lightweight metadata and URLs in entity responses.
- **Validate Content & Size:** Enforce maximum file size limits (at both servlet multipart config and service layers) and verify allowed media types by inspecting file magic bytes rather than trusting only the file extension or `Content-Type` header.
- **Transactional File Lifecycle:** Delete files from storage only after the database transaction commits (`@TransactionalEventListener(phase = AFTER_COMMIT)`) so rolled-back transactions never cause data loss, and clean up newly written files if an upload transaction fails (`AFTER_ROLLBACK`).
