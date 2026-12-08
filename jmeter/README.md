# Load test

A JMeter test plan that measures the latency and throughput of the two most common operations: creating a task and reading it back.

## Files

| File | Purpose |
|---|---|
| `task-management-api-load-test.jmx` | JMeter test plan |
| `run-load-test.ps1` | Runs the plan without the GUI, prints a summary and generates the JMeter HTML dashboard |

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
.\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3"                              # scenario 1
.\run-load-test.ps1 -JMeterHome "C:\tools\apache-jmeter-5.6.3" -Threads 100 -RampUp 1 -Loops 20   # scenario 2
```

The script prints the number of requests and errors, throughput, the peak number of concurrent users and average / p50 / p90 / p95 / p99 latency. The HTML dashboard is written to `results/<timestamp>/html-report/index.html`.

The same can be done with the JMeter command directly:

```bash
jmeter -n -t task-management-api-load-test.jmx -Jthreads=100 -Jrampup=10 -Jloops=5 -l results/results.jtl -e -o results/html-report
```

**GUI (for demonstrations):** open `task-management-api-load-test.jmx` in JMeter, press **Start**, then open **Aggregate Report (p90 / p95 / p99)** to watch the latency percentiles live. Use **Run > Clear All** before each new run. The GUI itself consumes CPU, so use the command line for reported numbers.

## Results

Environment: API, PostgreSQL and JMeter on one Windows 11 laptop; Java 17; default configuration (10 pooled database connections). Each scenario was measured after one warm-up run, so the numbers reflect a warmed-up JVM.

### Scenario 1 — steady load: 100 users joining over 10 seconds

| Request | Count | Average | p95 | p99 |
|---|---|---|---|---|
| `POST /api/v1/tasks` | 500 | 5.2 ms | 9 ms | 12 ms |
| `GET /api/v1/tasks/{id}` | 500 | 2.8 ms | 4 ms | 7 ms |
| **Total** | **1,000** | **4.0 ms** | **7 ms** | **11 ms** |

0 errors, about 100 requests per second for 10 seconds. The throughput is the pace set by the test (1,000 requests spread over 10 seconds), not the limit of the API. Each user finishes in a few milliseconds, so at most 2 users were active at the same time.

### Scenario 2 — concurrency: 100 users at the same time

| Request | Count | Average | p95 | p99 |
|---|---|---|---|---|
| `POST /api/v1/tasks` | 2,000 | 169 ms | 860 ms | 1,554 ms |
| `GET /api/v1/tasks/{id}` | 2,000 | 121 ms | 622 ms | 1,232 ms |
| **Total** | **4,000** | **145 ms** | **748 ms** | **1,506 ms** |

0 errors, 502 requests per second, median latency 32 ms, 100 users active at the same time.

### Interpretation

- Under a steady load the API answers in single-digit milliseconds.
- With 100 simultaneous users the median stays low (32 ms), but the tail grows. The connection-pool metrics (`/actuator/metrics/hikaricp.connections.acquire` and `hikaricp.connections.usage`) show that requests spent about five times longer **waiting for one of the 10 pooled database connections** than using one. The pool is therefore the first bottleneck; raising `DB_POOL_SIZE` is the first tuning step, followed by running more application instances behind a load balancer.
- No request failed in any run: validation, transactions and constraints held under concurrency.
