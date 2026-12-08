# Testing

The API is verified at three levels:

| Level | Tool | Scope | Result |
|---|---|---|---|
| Unit and controller tests | JUnit 5, Mockito, MockMvc | Business rules, routing, validation, error responses, CORS | 30 tests, all passing |
| API tests | Postman / Newman | Every endpoint and every error status against the running API | 46 requests, 171 assertions, 0 failures |
| Load tests | Apache JMeter | Latency and throughput under steady and concurrent load | 0 errors in every run |

## Unit and controller tests

```bash
mvn test      # runs all 30 tests; no database needed
mvn verify    # tests plus the JaCoCo coverage report: target/site/jacoco/index.html
```

GitHub Actions runs `mvn verify` on every push and pull request ([workflow](../.github/workflows/ci.yml)).

### Service tests (17)

Plain unit tests with Mockito: repositories are mocked, so each test checks one business rule in isolation.

| Class | What is verified |
|---|---|
| `TaskServiceTest` (8) | Default status and priority; missing user or task gives "not found"; outdated version is rejected; reassigning a task; `PATCH` changes only the status; search arguments; tasks of a missing user |
| `UserServiceTest` (9) | Emails stored in lower case; duplicate email detected by the check and by the database constraint; outdated version is rejected; email uniqueness on update; a user with tasks cannot be deleted |

### Controller tests (13)

`@WebMvcTest` starts only the web layer, with the service mocked, and sends real HTTP requests through MockMvc.

| Class | What is verified |
|---|---|
| `TaskControllerTest` (6) | `201` with `Location` header; every missing field is listed; unknown enum values list the allowed values; `404` and `400` error bodies |
| `UserControllerTest` (7) | Field-level validation errors; text id returns `400`; `204` on delete; `409` when the user still has tasks; CORS allows the React dev server and rejects unknown sites; `405` lists the allowed methods |

Test names follow `method_condition_expectedResult`, for example `deleteUser_whenUserHasTasks_returns409`.

## Postman collection

[`postman/Task-Management-API.postman_collection.json`](../postman/Task-Management-API.postman_collection.json) runs against the live API. It creates its own data and removes it at the end, so it can be run any number of times.

| Folder | Contents |
|---|---|
| 1. Users | Create, get, list and update users |
| 2. Tasks | Create, get, update, change status and reassign tasks |
| 3. Search & Filter | Filters by status, user, priority and title, alone and combined |
| 4. Error Handling | One request per error case: 400, 404, 405, 415 and 409 |
| 5. Delete & Cleanup | Removes the data created by the run |
| 6. Health & API Docs | Health check and OpenAPI specification |

**Run in Postman:** import the file and click **Run collection**.

**Run from the command line:**

```bash
npx newman run postman/Task-Management-API.postman_collection.json
```

The collection uses a `baseUrl` variable (default `http://localhost:8081`) and stores ids returned by the API in collection variables, so requests can be chained.

## Load tests

The [`jmeter/`](../jmeter/README.md) folder contains the JMeter test plan, a runner script, full results and screenshots of the JMeter reports.

| Scenario | Requests | Errors | Average | Median | p95 | p99 | Throughput |
|---|---|---|---|---|---|---|---|
| 100 users joining over 10 s | 1,001 | 0 | 4.1 ms | 4 ms | 7 ms | 11 ms | 93 req/s |
| 100 users at the same time | 4,001 | 0 | 145 ms | 32 ms | 752 ms | 1,514 ms | 439 req/s |

Under steady load the API answers in single-digit milliseconds. With 100 simultaneous users the median stays low, while the slowest requests wait for one of the 10 pooled database connections. The [load test README](../jmeter/README.md#interpretation) explains the results in detail.
