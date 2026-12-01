# Time Deposit Refactoring Kata - Take-Home Assignment

## XA Bank Time Deposit

### Context
A junior developer implemented domain logic for a time deposit system but did not complete the API functionality. Your task is to refactor the existing codebase to implement all required functionalities based on the provided business requirements, ensuring no breaking changes occur.

### Requirements

1. **API Endpoints**:
    - Create a RESTful API endpoint to update the balances of all time deposits in the database.
    - Create a RESTful API endpoint to retrieve all time deposits.
        - The GET endpoint should return a list of all time deposits with the following schema:
            - `id`
            - `planType`
            - `balance`
            - `days`
            - `withdrawals`

2. **Database Setup**:
    - Store all time deposit plans in a database.
    - Define the following tables:
        - `timeDeposits`:
            - `id`: Integer (primary key)
            - `planType`: String (required)
            - `days`: Integer (required)
            - `balance`: Decimal (required)
        - `withdrawals`:
            - `id`: Integer (primary key)
            - `timeDepositId`: Integer (foreign key, required)
            - `amount`: Decimal (required)
            - `date`: Date (required)

3. **Interest Calculation**:
    - Implement logic to calculate monthly interest based on the plan type:
        - **Basic Plan**: 1% interest
        - **Student Plan**: 3% interest (no interest after 1 year)
        - **Premium Plan**: 5% interest (interest starts after 45 days)
    - No interest is applied for the first 30 days for any existing plans.

4. **Refactoring Constraints**:
    - Preserve the `TimeDeposit` constructor/accessor behavior and the `updateBalance` method signature and behavior. Moving these classes into their appropriate packages is allowed; update in-repository imports and tests.
    - Ensure the design is extensible to accommodate future complexities in interest calculations.

5. **Code Quality**:
    - Adhere to SOLID principles, design patterns, and clean code practices where applicable.

6. **AI-Assisted Development**:
    - Set up an AI harness or agent workflow and use it throughout the development for this take-home exercise.
    - Briefly document the tools and setup used (e.g., LLMs, coding assistants, agentic frameworks, configuration).
    - Ensure your AI setup is practical and reproducible.
    - Include any custom rules, system prompts, or agent configurations used.
    - Include a brief summary of which parts of the solution were AI-assisted and why.

### Important Guidelines
- The existing `TimeDepositCalculator.updateBalance` method is functioning correctly. Ensure its behavior remains unchanged after refactoring.
- The final solution must include **exactly two API endpoints**. Do not develop additional endpoints.
- **Do not** create a pull request or a new branch in the ikigai-digital repository. Instead, fork the repository into your own GitHub repository and develop the solution there.
- Handling invalid input or exceptions is not required.
- Use any tools, frameworks, or libraries you find suitable.
- In case of ambiguity, make logical assumptions and justify them in code comments.

### Preferred Stack
- Use an OpenAPI Swagger contract.
- Embrace Hexagonal Architecture.
- Follow atomic commit practices.
- Utilize testcontainers.
- Leverage AI-assisted development tools for code generation, testing, and refactoring.

### Submission Instructions

- Provide clear instructions on how to trigger the endpoints using the Swagger contract.
- Email the link to your public GitHub repository.
- Include `ASSUMPTIONS.md`: some details are left out on purpose. For each one you noticed, write a line or two: what was unclear, what you assumed, and why.
- Include `AI_USAGE.md`: what tools and setup you used and why (including custom rules or agent configuration); the brief you gave your agent, pasted as written; 3 to 5 key prompts; at least two agent corrections, how you caught each, and what you changed so it doesn't recur; and how you proved `updateBalance` behaves the same.
- Optional: in `AI_USAGE.md`, you may add an approximate cost of this take-home (subscription or API spend, tokens if known), and the model or combination of models you'd recommend for this kind of task and why. This is optional. Leaving it out won't count against you.
- Include tests that show your refactor did not change the existing calculator's results. Assert literal expected values; do not re-implement the calculation in the test code.

## Java implementation

Design: [SPEC](java/docs/SPEC.md) · contract: [OpenAPI](java/src/main/resources/static/openapi.yaml) · scale notes: [SCALABILITY](java/docs/SCALABILITY.md).

### Build and run

Requires Java 17+ and Docker (Testcontainers starts PostgreSQL).

```bash
mvn -f java/pom.xml verify
```

```bash
mvn -f java/pom.xml spring-boot:test-run
```

`test-run` starts the API on port 8080 with a PostgreSQL container and demo deposits. Against your own database, set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` and use `mvn spring-boot:run`.

### Triggering the endpoints (Swagger)

Open `http://localhost:8080/swagger-ui.html`, pick an operation, then **Try it out** → **Execute**. Swagger UI renders the same `src/main/resources/static/openapi.yaml` the controller interfaces are generated from.

```bash
curl 'http://localhost:8080/api/v1/time-deposits?page=0&size=20&sort=id,asc&withdrawalLimit=5'
```

```bash
curl -X POST http://localhost:8080/api/v1/time-deposits/interest-accruals -H 'Content-Type: application/json' -d '{"asOf":"2026-12-01","limit":1000}'
```

### GET `/api/v1/time-deposits`

- `page` (default `0`, `page * size <= 10000`), `size` (default `20`, max `100`).
- `sort`: `id` or `days`, `asc`/`desc`; `id` tie-breaker. No `balance` sort.
- Filters: `planType`, `minDays`. `withdrawalLimit` `0..50` (default `50`), latest first.
- `days` derived from `opened_on` and today; response has `hasNext`/`hasPrevious`, no total count.

### POST `/api/v1/time-deposits/interest-accruals`

Updates the balances of all time deposits, one batch per call (repeat while `hasMore`). POST, not PUT: each call processes different deposits, so it is a command rather than a state replacement.

- Each deposit has its own `next_accrual_on` (monthly anniversary of `opened_on`).
- One call locks up to `limit` deposits (optional, 1–5000, default 1000) due on or before `asOf` (`FOR UPDATE SKIP LOCKED`), applies every due monthly cycle via the `TimeDepositCalculator` rules, and advances their schedule in the same transaction.
- Returns `{asOf, processed, updated, hasMore}`. Loop while `hasMore` (if `processed` is 0, back off: other callers hold the rows); concurrent calls are safe; nothing due → no-op. Every missed cycle is applied in one call (monthly compounding).
- `asOf` defaults to today; a future date returns `400`.

Trade-offs left out of this exercise are listed in [SPEC §10](java/docs/SPEC.md#10-trade-offs-not-implemented).

## Submission documents

- [ASSUMPTIONS.md](ASSUMPTIONS.md): what was unclear, what I assumed, and why.
- [AI_USAGE.md](AI_USAGE.md): tools and rules, the brief, key prompts, agent corrections, and how `updateBalance` was proven unchanged.
