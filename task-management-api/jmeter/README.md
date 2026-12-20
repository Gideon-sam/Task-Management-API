# Load test

A JMeter test plan that measures the latency and throughput of the two most common operations: creating a task and reading it back.

## Contents

| Path | Purpose |
| --- | --- |
| `task-management-api-load-test.jmx` | JMeter test plan |
| `run-load-test.ps1` | Runs the plan without the GUI, prints a summary and generates the JMeter HTML dashboard |
| `screenshots/` | JMeter dashboards of the measured runs below |

Raw results (`results/`) are generated on each run. Git ignores them.

## What the test does

1. **Setup thread group** creates one user (`POST /api/users`), logs in as that user (`POST /api/auth/login`), and shares the user's ID and token with all virtual users.
2. **Load thread group**: every virtual user sends the token in an `Authorization: Bearer` header and repeats, for each loop:
   - `POST /api/tasks`, asserts `201 Created` and extracts the new task ID
   - `GET /api/tasks/{id}`, asserts `200 OK`

All parameters are JMeter properties, so they can be changed without editing the plan:

| Property | Default | Meaning |
| --- | --- | --- |
| `threads` | `100` | Number of virtual users |
| `rampup` | `10` | Seconds until all users have started |
| `loops` | `5` | Iterations per user (each iteration is 2 requests) |
| `host` | `localhost` | API host |
| `port` | `8081` | API port |

The test talks to the app on 8081, not to nginx on 8080. All virtual users share one IP address, so nginx's limit of 5 requests a second would turn almost every request into a 429 and measure nothing but the limit. The token lasts 15 minutes, which is far longer than a run.

Every run creates real users and tasks. Point it at a local or test database, **never at the live server**.

## How to run

You need the API running, Java on the `PATH`, and [Apache JMeter 5.6](https://jmeter.apache.org/download_jmeter.cgi) unzipped, for example to `C:\tools\apache-jmeter-5.6.3`.

**Command line (use this for measurements):**

```powershell
cd jmeter
.\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3"                                    # scenario 1
.\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3" -Threads 100 -RampUp 1 -Loops 20   # scenario 2
```

The script prints the number of requests and errors, the throughput, the peak number of concurrent users and the latency percentiles. The HTML dashboard is written to `results/<timestamp>/html-report/index.html`.

The same run with the JMeter command directly:

```bash
jmeter -n -t task-management-api-load-test.jmx -Jthreads=100 -Jrampup=10 -Jloops=5 -l results/results.jtl -e -o results/html-report
```

**GUI (for demonstrations):** open `task-management-api-load-test.jmx` in JMeter, press **Start**, then open **Aggregate Report (p90 / p95 / p99)** to watch the percentiles live. Use **Run > Clear All** before each new run. The GUI itself uses CPU, so use the command line for reported numbers.

## Results from the first version

These numbers were measured on the **first version of this API**, which ran on PostgreSQL with the same two requests. They have not been re-measured on the current MySQL version yet. Run the scenarios above to get current numbers.

**Environment:** API, PostgreSQL and JMeter on one Windows 11 laptop; Java 17; default pool of 10 database connections. Each scenario was measured after one warm-up run. Totals include the single setup request.

### Scenario 1: steady load, 100 users joining over 10 seconds

| Request | Samples | Errors | Average | Median | p95 | p99 |
| --- | --- | --- | --- | --- | --- | --- |
| Create task | 500 | 0 | 5.2 ms | 5 ms | 9 ms | 12 ms |
| Get task | 500 | 0 | 2.8 ms | 3 ms | 4 ms | 7 ms |
| **Total** | **1,001** | **0** | **4.1 ms** | **4 ms** | **7 ms** | **11 ms** |

Throughput was 93 requests per second. That is the pace the test sets (1,000 requests over about 10 seconds), not the limit of the API.

![Scenario 1 dashboard](screenshots/scenario-1-steady-load.png)

### Scenario 2: 100 users at the same time

| Request | Samples | Errors | Average | Median | p95 | p99 |
| --- | --- | --- | --- | --- | --- | --- |
| Create task | 2,000 | 0 | 169 ms | 39 ms | 864 ms | 1,558 ms |
| Get task | 2,000 | 0 | 121 ms | 27 ms | 625 ms | 1,246 ms |
| **Total** | **4,001** | **0** | **145 ms** | **32 ms** | **752 ms** | **1,514 ms** |

Throughput was 439 requests per second, with all 100 users active at the same time.

![Scenario 2 dashboard](screenshots/scenario-2-concurrent-users.png)

### What the numbers mean

- **Steady load:** the API answered in single-digit milliseconds.
- **100 users at once:** half the requests still finished within 32 ms, but the slowest ones grew. Requests spent most of that time **waiting for one of the 10 pooled database connections**, so the connection pool was the first bottleneck.
- **No request failed** in any run. Validation, transactions and constraints held under concurrency.
- **Next steps:** raise the connection pool size, then run more app instances behind a load balancer.
