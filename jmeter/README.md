# Load test

A JMeter test plan that measures the latency and throughput of the two most common operations: creating a task and reading it back.

## Contents

| Path | Purpose |
|---|---|
| `task-management-api-load-test.jmx` | JMeter test plan |
| `run-load-test.ps1` | Runs the plan without the GUI, prints a summary and generates the JMeter HTML dashboard |
| `screenshots/` | JMeter dashboards of the measured runs below |

Raw results (`results/`) are generated on each run and are not committed.

## What the test does

1. **Setup thread group** — creates one user (`POST /api/v1/users`) and shares its id with all virtual users.
2. **Load thread group** — every virtual user repeats, for each loop:
   - `POST /api/v1/tasks` — asserts `201 Created` and extracts the new task id
   - `GET /api/v1/tasks/{id}` — asserts `200 OK`

All parameters are JMeter properties, so they can be changed without editing the plan:

| Property | Default | Meaning |
|---|---|---|
| `threads` | `100` | Number of virtual users |
| `rampup` | `10` | Seconds until all users have started |
| `loops` | `5` | Iterations per user (each iteration = 2 requests) |
| `host` | `localhost` | API host |
| `port` | `8081` | API port |

## How to run

Prerequisites: the API is running, Java is on the `PATH`, and [Apache JMeter 5.6](https://jmeter.apache.org/download_jmeter.cgi) is unzipped (for example to `C:\tools\apache-jmeter-5.6.3`).

**Command line (recommended for measurements):**

```powershell
cd jmeter
.\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3"                                    # scenario 1
.\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3" -Threads 100 -RampUp 1 -Loops 20   # scenario 2
```

The script prints the number of requests and errors, throughput, the peak number of concurrent users and the latency percentiles. The HTML dashboard is written to `results/<timestamp>/html-report/index.html`.

The same can be done with the JMeter command directly:

```bash
jmeter -n -t task-management-api-load-test.jmx -Jthreads=100 -Jrampup=10 -Jloops=5 -l results/results.jtl -e -o results/html-report
```

**GUI (for demonstrations):** open `task-management-api-load-test.jmx` in JMeter, press **Start**, then open **Aggregate Report (p90 / p95 / p99)** to watch the latency percentiles live. Use **Run > Clear All** before each new run. The GUI itself consumes CPU, so use the command line for reported numbers.

## Results

**Environment:** API, PostgreSQL and JMeter on one Windows 11 laptop; Java 17; default configuration (10 pooled database connections). Each scenario was measured after one warm-up run. All numbers come from the JMeter HTML dashboard of each run; totals include the single setup request.

### Scenario 1 — steady load: 100 users joining over 10 seconds

| Request | Samples | Errors | Average | Median | p95 | p99 |
|---|---|---|---|---|---|---|
| `POST /api/v1/tasks` | 500 | 0 | 5.2 ms | 5 ms | 9 ms | 12 ms |
| `GET /api/v1/tasks/{id}` | 500 | 0 | 2.8 ms | 3 ms | 4 ms | 7 ms |
| **Total** | **1,001** | **0** | **4.1 ms** | **4 ms** | **7 ms** | **11 ms** |

Throughput 93 requests per second. This is the pace set by the test (1,000 requests spread over about 10 seconds), not the limit of the API: each user finishes in a few milliseconds, so very few users are active at the same time.

![Scenario 1 dashboard](screenshots/scenario-1-steady-load.png)

### Scenario 2 — concurrency: 100 users at the same time

| Request | Samples | Errors | Average | Median | p95 | p99 |
|---|---|---|---|---|---|---|
| `POST /api/v1/tasks` | 2,000 | 0 | 169 ms | 39 ms | 864 ms | 1,558 ms |
| `GET /api/v1/tasks/{id}` | 2,000 | 0 | 121 ms | 27 ms | 625 ms | 1,246 ms |
| **Total** | **4,001** | **0** | **145 ms** | **32 ms** | **752 ms** | **1,514 ms** |

Throughput 439 requests per second, with all 100 users active at the same time.

![Scenario 2 dashboard](screenshots/scenario-2-concurrent-users.png)

### Interpretation

- **Steady load:** the API answers in single-digit milliseconds, and the APDEX score is 1.000 (every request faster than 500 ms).
- **100 simultaneous users:** half of the requests still finish within 32 ms, but the tail grows. The connection-pool metrics (`/actuator/metrics/hikaricp.connections.acquire` and `hikaricp.connections.usage`) show that requests spent about five times longer **waiting for one of the 10 pooled database connections** than using one. The connection pool is therefore the first bottleneck.
- **Next tuning steps:** raise `DB_POOL_SIZE`, then run more application instances behind a load balancer. [Version 2](../version-2/README.md) takes the second step.
- **Correctness under load:** no request failed in any run. Validation, transactions and constraints held under concurrency.
