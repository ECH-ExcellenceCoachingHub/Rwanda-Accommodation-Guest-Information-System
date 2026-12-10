# Infrastructure

The government owns the infrastructure; ECH supplies parameterised deployment artefacts. Nothing
about the data centre (Kubernetes distribution, storage classes, KMS/HSM, network zones) is
assumed — values are inputs to the templates.

## Environments
Development (local Compose) · Integration · Staging/UAT · Production · Disaster recovery.

## Components
| Component | Purpose | Local dev | Production expectation |
|---|---|---|---|
| RAGIS API | Spring Boot container (`backend/Dockerfile`), non-root, ports 8080 (API) / 8082 (management, internal only) | `mvnw spring-boot:run` | ≥2 replicas, HPA, liveness `/actuator/health/liveness`, readiness `/actuator/health/readiness` |
| PostgreSQL + PostGIS | Primary store | Compose `postgres` (host port 15432) | HA cluster with streaming replication, PITR backups |
| Redis | Rate limiting, short-lived state | Compose `redis` | HA (Sentinel) with auth and TLS |
| Keycloak | OIDC / MFA | Compose `keycloak` | Or the approved government IAM |
| Kafka | Async integration where justified | Compose profile `messaging` | Not yet used by the application |
| S3-compatible storage | Protected documents, archives | Compose profile `storage` (MinIO) | Private buckets, SSE with KMS keys |
| Prometheus / Grafana | Metrics | Compose profile `observability` | Central monitoring |

Kubernetes manifests/Helm charts, the sizing document and backup/DR runbooks are planned (see [TASKS.md](../../TASKS.md)).
