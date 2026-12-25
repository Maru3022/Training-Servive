# Training Service Kubernetes secrets

The Kubernetes workloads require externally provisioned Secrets in namespace `training`. No database or gateway credentials are stored in the deployment manifests.

## Required Secrets

- `training-postgres-credentials`: keys `username` and `password`. Used by both the Training Service and PostgreSQL.
- `fitflow-internal-secrets`: key `INTERNAL_GATEWAY_SECRET`. Used to authenticate trusted Gateway identity headers.
- `training-auth-credentials`: key `JWT_SECRET`. A dedicated high-entropy signing key for Training-Service access and refresh tokens.
- `training-redis-credentials`: key `password`. Redis authentication password, shared only with Training-Service and Redis.
- `grafana-admin-credentials`: keys `username` and `password`. Dedicated Grafana administrator credentials.

## Provisioning

Create the namespace before creating the Secrets:

```sh
kubectl create namespace training --dry-run=client -o yaml | kubectl apply -f -
```

Prepare environment files outside the repository with restrictive filesystem permissions.

`postgres.credentials.env`:
```dotenv
username=<dedicated-database-user>
password=<unique-long-random-password>
```

`gateway.secret.env`:
```dotenv
INTERNAL_GATEWAY_SECRET=<independent-long-random-secret>
```

On Linux:

```sh
chmod 600 /secure/path/postgres.credentials.env /secure/path/gateway.secret.env /secure/path/training.auth.env /secure/path/redis.credentials.env /secure/path/grafana.credentials.env
kubectl create secret generic training-postgres-credentials -n training \
  --from-env-file=/secure/path/postgres.credentials.env --dry-run=client -o yaml | kubectl apply -f -
kubectl create secret generic fitflow-internal-secrets -n training \
  --from-env-file=/secure/path/gateway.secret.env --dry-run=client -o yaml | kubectl apply -f -
kubectl create secret generic training-auth-credentials -n training \
  --from-env-file=/secure/path/training.auth.env --dry-run=client -o yaml | kubectl apply -f -
kubectl create secret generic training-redis-credentials -n training \
  --from-env-file=/secure/path/redis.credentials.env --dry-run=client -o yaml | kubectl apply -f -
kubectl create secret generic grafana-admin-credentials -n training \
  --from-env-file=/secure/path/grafana.credentials.env --dry-run=client -o yaml | kubectl apply -f -
```

Only apply the application manifests after both Secrets exist.

## Production controls

The in-repository Kafka Deployment is a single-node PLAINTEXT development/integration fixture. Do not expose or deploy it as a production broker. Production must use an approved Kafka service with SASL/SCRAM authentication over TLS, broker authorization, network restrictions, and rotated credentials. The Prometheus lifecycle reload endpoint is intentionally disabled; update configuration through a controlled rollout instead.

Kubernetes Secret data is base64-encoded, not encrypted at rest by default. Enable API-server encryption at rest, enforce least-privilege RBAC, audit Secret access, and preferably use an approved external secret manager. Use a dedicated database role with only the required schema privileges. Rotate credentials through a reviewed secret-management process.

Do not reuse local Compose credentials, CI placeholders, or the Gateway shared secret as a database password, JWT signing key, Redis password, or Grafana credential.
