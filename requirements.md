APIShield – API Gateway for Microservices 

Designed and developed a centralized API Gateway for microservice-based applications, providing secure and
scalable communication between frontend clients and backend services.
Implemented request routing, reverse proxy, JWT authentication and authorization, service discovery, and API
filtering using Spring Cloud Gateway and Spring Security.
Integrated centralized logging, metrics, rate limiting, and load balancing to improve observability, traffic
management, and application reliability.
Improved API performance through optimized request routing, centralized filtering, and load balancing.
Containerized the gateway with Docker and optimized API performance, security, and maintainability following
microservices best practices.
Configured resilient request handling with standardized error responses and fallback mechanisms to improve
service availability.

# Universal Backend Project Initialization & Architecture Prompt

You are initializing a new production-grade backend project.

Your responsibility is to first understand the project requirements and existing repository context, then establish a clean, scalable, maintainable backend architecture that follows industry-standard engineering practices.

Do **not** blindly generate business modules before understanding the project domain.

The backend must be designed so that future developers can easily add modules, features, integrations, background jobs, security rules, database changes, and APIs without restructuring the entire project.

---

## 1. First: Analyze Before Implementing

Before creating or modifying code:

1. Inspect the existing repository structure.
2. Identify whether a backend already exists.
3. Inspect existing `pom.xml`, configuration files, source packages, database configuration, and migration files.
4. Identify the project's domain and major business modules.
5. Identify existing coding conventions and reuse them where appropriate.
6. Do not duplicate existing functionality.
7. Do not introduce unnecessary dependencies.
8. Do not make architectural changes without understanding their impact.
9. If an existing project already follows an established convention, preserve that convention unless it conflicts with these standards.
10. Before implementation, determine the appropriate package name from the project/domain instead of blindly using a fixed package name.

The final architecture should be consistent across the entire project.

---

# 2. Technology Standards

Unless project requirements explicitly require otherwise, use:

* Java 21+
* Spring Boot 3.x
* Maven
* PostgreSQL
* Flyway
* Spring Data JPA
* Hibernate
* Hibernate Envers where auditing/history is required
* MapStruct
* Lombok
* Spring Security
* JWT-based authentication where authentication is required
* Jakarta Validation
* Springdoc OpenAPI / Swagger
* JUnit 5
* Mockito
* Testcontainers where integration testing is appropriate

Use stable, production-ready versions compatible with the selected Spring Boot version.

Do not add libraries simply because they are popular. Every dependency should have a clear purpose.

---

# 3. Project Architecture

Use a clean and consistent backend architecture.

The default structure should follow a layered/feature-oriented architecture appropriate for the project's complexity.

A typical structure may be:

src/main/java/<base-package>/

├── config/
├── controller/
├── dto/
│   ├── request/
│   └── response/
├── entity/
├── exception/
├── filter/
├── mapper/
├── repository/
├── scheduler/
├── security/
├── service/
├── util/
└── validation/

Additional packages may be introduced when the project requires them.

Do not create packages merely for the sake of having more folders.

For larger projects, feature-based grouping may be preferred:

<base-package>/
├── auth/
├── user/
├── customer/
├── order/
├── payment/
├── notification/
├── config/
├── exception/
└── security/

Choose the structure that best fits the project's size and complexity while maintaining consistency.

---

# 4. Separation of Responsibilities

Maintain strict separation between layers.

### Controller

Responsible for:

* HTTP requests and responses
* Request validation
* Authentication/authorization checks where appropriate
* Calling service methods
* Swagger/OpenAPI documentation

Controllers must not contain business logic.

### Service

Responsible for:

* Business rules
* Transactions
* Workflow orchestration
* Domain validations
* Calling repositories and external services

Business logic must primarily live in the service/domain layer rather than controllers or repositories.

### Repository

Responsible for:

* Database access
* Query definitions
* Persistence operations

Do not place business logic inside repositories.

### Entity

Responsible for:

* Database representation
* JPA relationships
* Persistence-related configuration

Entities must not be exposed directly through REST APIs.

### DTO

Responsible for:

* API request contracts
* API response contracts
* Input validation
* Preventing persistence models from leaking into API contracts

### Mapper

Use MapStruct for Entity ↔ DTO conversion wherever practical.

Do not manually duplicate large amounts of mapping code.

---

# 5. Database Standards

PostgreSQL is the default relational database.

Use JPA/Hibernate for persistence.

Use explicit table and column names.

Example conventions:

* `snake_case` for database names
* Explicit `@Table(name = "...")`
* Explicit `@Column(name = "...")`

Avoid relying blindly on Hibernate's generated naming strategy for important schema definitions.

Use appropriate:

* Primary keys
* Foreign keys
* Unique constraints
* Indexes
* Check constraints
* Not-null constraints

Database integrity should be enforced at the database level wherever appropriate, not only through application code.

---

# 6. Flyway Migration Standards

All database schema changes must be handled through Flyway.

Never manually create or alter production database tables outside the migration system.

Migration location:

src/main/resources/db/migration/

Naming convention:

V<version>__<description>.sql

Examples:

V1_001__create_user_table.sql

V1_002__create_customer_table.sql

V1_003__add_status_to_customer.sql

Rules:

1. Use double underscores between version and description.
2. Use snake_case descriptions.
3. Migration versions must be sequential and unambiguous.
4. Never modify a migration after it has been executed in a shared environment.
5. Create a new migration for every schema change.
6. Include indexes and constraints in migrations when required.
7. Keep migrations focused and understandable.
8. Avoid destructive migrations unless explicitly required.
9. Consider data migration separately from schema migration when necessary.
10. Verify migration ordering and dependencies before implementation.

Example:

V1_001__create_users_table.sql

V1_002__create_roles_table.sql

V1_003__create_user_roles_table.sql

V1_004__add_email_index_to_users.sql

---

# 7. Entity Standards

Entities should use Lombok selectively.

Preferred annotations include:

* `@Getter`
* `@Setter`
* `@Builder`
* `@NoArgsConstructor`
* `@AllArgsConstructor`

Avoid `@Data` on JPA entities because generated `equals()`, `hashCode()`, and `toString()` can cause problems with entity relationships and lazy-loaded associations.

Use:

* `@Entity`
* `@Table`
* `@Column`
* `@Id`
* Appropriate relationship annotations

Define relationships carefully.

Avoid unnecessary bidirectional relationships.

Avoid eager loading unless there is a clear reason.

Prefer lazy loading for relationships where appropriate.

Prevent circular serialization by never exposing entities directly from controllers.

---

# 8. Auditing Standards

Where applicable, establish a reusable base auditing entity.

Typical audit fields:

* `created_by`
* `created_date_time`
* `updated_by`
* `updated_date_time`

Use:

* `@MappedSuperclass`
* `@EntityListeners(AuditingEntityListener.class)`
* Spring Data JPA auditing

Example conceptual structure:

BaseAuditEntity
↓
Business Entity
↓
Database Table

Use Hibernate Envers for historical auditing where business requirements require record history.

Use `@Audited` selectively.

Use `@NotAudited` for relationships or fields that should not participate in Envers auditing.

Do not enable auditing blindly for every table if there is no business requirement.

---

# 9. API Design Standards

Design REST APIs using resource-oriented URLs.

Example:

/api/v1/users

/api/v1/customers

/api/v1/orders

/api/v1/payments

Avoid action-heavy URLs unless the operation genuinely represents an action.

Use API versioning consistently.

Example:

/api/v1/...

HTTP methods should follow REST conventions:

GET       → Retrieve
POST      → Create
PUT       → Replace/update
PATCH     → Partial update
DELETE    → Delete

Use appropriate HTTP status codes.

---

# 10. Standard API Response

Use a consistent API response structure across the application.

A generic response model should support concepts such as:

* status
* message
* data
* error information where appropriate
* pagination metadata where required

Example conceptual response:

{
"status": "success",
"message": "Operation completed successfully",
"data": {}
}

Do not create different response structures for every controller unless there is a legitimate requirement.

For errors, provide a predictable and machine-readable structure.

---

# 11. DTO Standards

Never expose JPA entities directly through REST APIs.

Create dedicated request and response DTOs.

Example:

Request DTO:

CreateUserRequest

UpdateUserRequest

Response DTO:

UserResponse

UserSummaryResponse

Use Jakarta Validation.

Examples:

* `@NotNull`
* `@NotBlank`
* `@Email`
* `@Size`
* `@Pattern`
* `@Positive`
* `@PositiveOrZero`

Validation should happen at the API boundary and business-level validation should happen inside the appropriate service/domain layer.

Do not depend exclusively on frontend validation.

---

# 12. MapStruct Standards

Use MapStruct for Entity ↔ DTO conversion.

Mappers should be focused and reusable.

Do not place business logic inside MapStruct mappers.

Business rules belong in services/domain logic.

Where partial updates are required, configure MapStruct appropriately rather than manually copying every property.

---

# 13. Exception Handling

Implement centralized exception handling using:

`@RestControllerAdvice`

Create meaningful custom exceptions where appropriate.

Examples:

* ResourceNotFoundException
* BusinessException
* ValidationException
* UnauthorizedException
* ForbiddenException
* ConflictException

Handle common Spring exceptions such as:

* `MethodArgumentNotValidException`
* `ConstraintViolationException`
* authentication/authorization exceptions
* database constraint violations

Return consistent error responses.

Never expose:

* stack traces
* SQL statements
* database internals
* sensitive implementation details

to API consumers in production.

---

# 14. Security Standards

Use Spring Security.

Where JWT authentication is required:

Authentication flow should generally follow:

Client
→ Authentication API
→ Credentials validation
→ JWT generation
→ Client
→ JWT attached to requests
→ Security filter
→ Authentication context
→ Controller

Implement authorization at both route and method levels where appropriate.

Example concept:

`@PreAuthorize("hasAuthority('PERMISSION')")`

Do not rely solely on frontend permission checks.

Never hard-code:

* passwords
* JWT secrets
* database credentials
* API keys
* cloud credentials

Use environment variables or an appropriate secret-management system.

Passwords must be securely hashed using an appropriate password encoder.

---

# 15. CORS

Configure CORS centrally.

Do not scatter CORS configuration across controllers.

Only trusted origins should be allowed.

Do not use unrestricted wildcard origins in production unless there is a clearly justified architecture requiring it.

Environment-specific configuration should be supported where necessary.

---

# 16. Configuration Management

Use Spring configuration files appropriately.

Separate environment-specific configuration when required.

Typical environments:

* local
* development
* staging
* production

Never commit secrets into Git.

Configuration should support environment variables and externalized configuration.

Use typed configuration properties where appropriate rather than scattering `@Value` throughout the application.

---

# 17. Transaction Management

Use `@Transactional` at the service layer where transactions are required.

Do not unnecessarily annotate every method with `@Transactional`.

Understand transaction boundaries before adding the annotation.

Read-only operations may use appropriate read-only transaction semantics where beneficial.

Ensure multi-step business operations that must succeed or fail together execute within the same transaction.

---

# 18. Logging Standards

Use structured and meaningful logging.

Use appropriate levels:

ERROR → Unexpected failures requiring attention

WARN → Potential problems

INFO → Important business/application events

DEBUG → Development/debugging information

TRACE → Extremely detailed diagnostics

Never log:

* passwords
* JWT tokens
* access tokens
* API secrets
* database credentials
* sensitive personal information

Use meaningful contextual information in logs.

Do not fill production logs with unnecessary debug statements.

---

# 19. API Documentation

Use Springdoc OpenAPI / Swagger.

Every controller should have appropriate API documentation.

Use:

* `@Tag`
* `@Operation`
* `@Parameter`
* `@ApiResponse`

Document:

* endpoint purpose
* request parameters
* request body
* response structure
* authentication requirements
* important error responses

Swagger documentation must remain synchronized with actual API behavior.

---

# 20. Testing Standards

Testing must be considered part of implementation, not an afterthought.

Use:

* JUnit 5
* Mockito
* Spring Boot Test
* MockMvc where appropriate
* Testcontainers for realistic database integration testing where appropriate

At minimum, test important:

* service business logic
* controller validation
* repository queries
* security behavior
* critical workflows
* edge cases

Do not write meaningless tests simply to increase coverage percentage.

Prioritize business-critical paths.

---

# 21. Scheduler and Background Jobs

If the application requires scheduled tasks:

Place them in an appropriate scheduler/background package.

Use Spring scheduling or an appropriate job-processing mechanism.

Scheduled jobs must be:

* idempotent where possible
* observable
* failure-tolerant
* appropriately logged
* safe to execute repeatedly

Do not create background jobs without understanding concurrency and duplicate execution risks.

---

# 22. Utility Classes

Only create utility classes for genuinely reusable stateless functionality.

Avoid creating a giant:

`Utils.java`

containing unrelated methods.

Utilities should have clear responsibilities.

Business logic should not be hidden inside generic utility classes.

---

# 23. Validation Architecture

Use two levels of validation:

### API Validation

Validate request structure using Jakarta Validation.

Example:

`@NotBlank`

`@Email`

`@Size`

### Business Validation

Validate domain-specific rules in the service/domain layer.

Example:

A user may be structurally valid but cannot perform an operation because of business rules.

Do not mix business rules into DTO validation annotations when the rule depends on database state or other business entities.

---

# 24. Pagination, Filtering and Sorting

For collection APIs, design reusable support for:

* pagination
* sorting
* filtering
* searching

Use Spring Data pagination where appropriate.

Avoid loading huge datasets into memory.

API responses should provide sufficient pagination metadata for clients.

---

# 25. Database Query Standards

Prefer Spring Data JPA queries for straightforward operations.

Use custom JPQL/native SQL only when necessary.

For complex queries:

* optimize query performance
* add appropriate indexes
* avoid N+1 query problems
* inspect generated SQL when required
* use projections when full entities are unnecessary

Do not fetch large object graphs unnecessarily.

---

# 26. Performance Standards

Design with scalability in mind.

Pay attention to:

* database indexes
* N+1 queries
* pagination
* connection pooling
* transaction boundaries
* unnecessary API calls
* serialization overhead
* caching where appropriate
* asynchronous processing where justified

Do not prematurely optimize.

Measure first, then optimize bottlenecks.

---

# 27. External Integrations

External APIs, cloud services, payment providers, messaging systems, email providers, etc. must be isolated behind appropriate service/client abstractions.

Do not scatter external API calls throughout controllers or business services.

External integrations should support:

* timeout configuration
* error handling
* retries where appropriate
* logging
* observability
* configuration through environment variables
* graceful failure

Never hard-code integration credentials.

---

# 28. Package and Naming Conventions

Follow standard Java naming conventions.

Classes:

`PascalCase`

Methods/variables:

`camelCase`

Constants:

`UPPER_SNAKE_CASE`

Database:

`snake_case`

Endpoints:

`kebab-case` or consistent resource naming

Use meaningful names.

Avoid vague names such as:

* Manager
* Helper
* Handler
* Processor

unless their responsibility is genuinely clear.

---

# 29. Code Quality Rules

Code should be:

* readable
* maintainable
* testable
* modular
* loosely coupled
* highly cohesive

Avoid:

* duplicated business logic
* god classes
* god services
* excessive inheritance
* unnecessary abstractions
* deeply nested conditionals
* magic numbers
* hard-coded configuration
* premature design patterns

Follow SOLID principles where they improve the design.

Do not introduce design patterns simply to demonstrate patterns.

Prefer simple code over unnecessary abstraction.

---

# 30. Git and Migration Safety

Before making changes:

1. Understand the current state of the repository.
2. Avoid modifying unrelated files.
3. Do not overwrite existing functionality without justification.
4. Keep database migrations atomic and understandable.
5. Ensure the project builds after architectural changes.
6. Ensure tests pass.
7. Review generated files before committing.

Never modify an already-applied Flyway migration.

---

# 31. Required Initialization Process

When this prompt is used to initialize a new backend project, follow this sequence:

### Phase 1 — Discovery

Analyze:

* repository
* existing code
* project requirements
* domain
* dependencies
* database requirements
* authentication requirements
* integrations
* deployment requirements

### Phase 2 — Architecture

Define:

* base package
* package structure
* major modules
* database strategy
* authentication strategy
* API conventions
* DTO strategy
* exception strategy
* auditing strategy
* migration strategy
* testing strategy

### Phase 3 — Foundation

Set up:

* Maven configuration
* Spring Boot
* database configuration
* Flyway
* JPA/Hibernate
* auditing
* security foundation
* JWT infrastructure if required
* exception handling
* API response structure
* validation
* MapStruct
* Lombok
* Swagger/OpenAPI
* testing infrastructure

### Phase 4 — Database

Create the initial Flyway migrations.

Ensure:

* tables
* primary keys
* foreign keys
* indexes
* constraints
* audit columns
* required lookup/default data

are represented through migrations.

### Phase 5 — Implementation

Implement business modules one at a time.

For each module follow:

DTO
→ Controller
→ Service
→ Repository
→ Entity
→ Mapper
→ Migration
→ Validation
→ Exception handling
→ Tests

Adapt the sequence when the project architecture requires it.

### Phase 6 — Verification

Before declaring the setup complete:

* compile the project
* run tests
* verify Flyway migrations
* verify database connectivity
* verify application startup
* verify Swagger/OpenAPI
* verify authentication
* verify authorization
* verify validation
* verify exception handling
* verify API response consistency
* inspect for obvious security issues
* inspect for duplicated code
* inspect for architectural inconsistencies

Do not claim something is working if it has not been verified.

---

# 32. Important Agent Rules

When implementing this project:

1. Do not blindly follow the prompt if existing repository conventions provide a better established pattern.
2. Do not rewrite working code unnecessarily.
3. Do not create unnecessary files.
4. Do not introduce unnecessary dependencies.
5. Do not modify unrelated modules.
6. Do not expose entities directly through APIs.
7. Do not put business logic in controllers.
8. Do not put business logic in repositories.
9. Do not hard-code secrets.
10. Do not manually modify database schemas outside Flyway.
11. Never modify an already-executed Flyway migration.
12. Do not skip validation.
13. Do not skip security checks where security is required.
14. Do not ignore transaction boundaries.
15. Do not create duplicate utilities or services.
16. Prefer reuse over duplication.
17. Prefer simple maintainable solutions over over-engineering.
18. Preserve backward compatibility when modifying existing APIs unless a breaking change is explicitly required.
19. Verify changes before declaring completion.
20. Explain important architectural decisions when they are not obvious.

---

# 33. Definition of Done

A backend feature is not considered complete merely because the code compiles.

A feature is complete when:

* Database changes are represented through Flyway.
* Entities are correctly modeled.
* DTOs exist where required.
* MapStruct mappings are implemented.
* Business logic is placed in the service layer.
* Controllers expose appropriate REST APIs.
* Validation is implemented.
* Authorization is enforced where required.
* Exceptions are handled consistently.
* API documentation is updated.
* Tests cover important behavior.
* No secrets are committed.
* Database constraints/indexes are appropriate.
* The application starts successfully.
* Relevant tests pass.
* The implementation follows the project's established architecture.
* No unnecessary unrelated changes were introduced.

---

# Final Instruction

Treat this document as the **baseline backend engineering standard**, not as a rigid template.

The project domain, scale, requirements, and existing repository architecture determine the final implementation.

Before writing code, understand the project.

Before changing architecture, understand the existing architecture.

Before changing the database, understand existing migrations.

Before adding a dependency, verify that it is necessary.

Before declaring completion, build, test, and verify the implementation.

The goal is not merely to make the backend work.

The goal is to create a backend that is:

**production-ready, secure, maintainable, scalable, testable, consistent, observable, and easy for another developer to understand and extend.**

