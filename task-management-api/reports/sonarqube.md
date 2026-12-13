# SonarQube quality report

![SonarQube project health dashboard: quality gate passed, 0 issues, 1.8% duplication, 100% coverage](sonarqube-dashboard.png)

Growfin Task Management API was analyzed on **13 December 2026** with SonarQube Community Build **26.11.0.134175** and its default quality gate.

| Measure | Result |
| --- | --- |
| Quality gate | Passed |
| Overall test coverage | 100.0% |
| Line coverage | 100.0% across 251 executable lines |
| Branch coverage | 100.0% across 28 branches |
| Duplicated lines | **1.8%** (22 lines) |
| Open issues, including critical and blocker issues | 0 |
| Bugs, vulnerabilities, and code smells | 0 bugs, 0 vulnerabilities, 0 code smells |
| Tests | **150 passed** |

Maven passed 38 unit and controller tests and 112 integration tests with H2 and PostgreSQL 17. JUnit counts each row in a parameterized test as one case. The added cases cover field requirements, length limits, malformed values, filters, and what stays unchanged after a request fails. The service unit tests covered all 75 service lines and all 14 service branches.

The remaining duplication is in the name and email validations for the separate create-user and update-user request bodies. The scan uses the default Java duplication rules and imports JaCoCo without project coverage exclusions.

The GitHub Actions workflow passed Actionlint. The Maven verification ran locally against both databases. A hosted run requires a connected GitHub repository.

- [Local SonarQube dashboard](http://127.0.0.1:9000/dashboard?id=growfin-task-management-api)
- [Raw scan results](../target/quality/sonarqube.json)
- [Combined JaCoCo report](../target/site/jacoco/index.html)
- [Service unit coverage](../target/site/jacoco-unit/com.growfin.task_management_api.service/index.html)
