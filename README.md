# API Security Hands-On: Keycloak + Spring Boot + Gateway Policies

This project is a practical interview-preparation lab for:

- Keycloak / AD / ADFS style identity provider concepts
- OIDC / OAuth2 JWT validation
- RBAC using Keycloak roles
- Service-to-service authentication using OAuth2 Client Credentials Flow
- Scope-based authorization
- Audience validation
- Gateway-style policy enforcement
- Rate limiting
- Kong policy example

> Java version: 21  
> Spring Boot: 3.3.x  
> Identity Provider: Keycloak running in Docker

---

## Project structure

```text
api-security-hands-on/
├── api-gateway/          # Spring Cloud Gateway: JWT validation, RBAC route checks, rate limit filter
├── account-service/      # Protected resource server: validates JWT, audience, scopes, roles
├── payment-service/      # User-protected API + client credentials call to account-service
├── infra/keycloak/       # Keycloak realm import
├── infra/kong/           # Optional Kong policy example
└── docker-compose.yml
```

---

## Security flow

```text
User / Postman
   |
   | OIDC password test token from Keycloak
   v
API Gateway :8080
   | validates JWT, RBAC, rate limit
   v
Payment Service :8083
   | obtains its own service token using client_credentials
   v
Account Service :8082
   | validates issuer, signature, expiry, audience, scope
   v
Debit account
```

---

## Start Keycloak

```bash
docker compose up -d keycloak
```

Open Keycloak:

```text
http://localhost:8081
```

Admin login:

```text
username: admin
password: admin
```

Imported realm:

```text
api-security
```

Demo user:

```text
username: bilal
password: password
roles: transaction-reader, transaction-approver
```

---

## Run the services

Open three terminals:

```bash
mvn -pl account-service spring-boot:run
```

```bash
mvn -pl payment-service spring-boot:run
```

```bash
mvn -pl api-gateway spring-boot:run
```

Ports:

```text
Keycloak        8081
API Gateway     8080
Account Service 8082
Payment Service 8083
```

---

## Get a user token

This uses password grant only for local hands-on testing. In production, use Authorization Code + PKCE for user login.

```bash
curl -X POST "http://localhost:8081/realms/api-security/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=postman-client" \
  -d "username=bilal" \
  -d "password=password"
```

Copy `access_token`.

Set it:

```bash
TOKEN="paste-access-token-here"
```

---

## Test RBAC through the gateway

Read balance:

```bash
curl -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/accounts/1001/balance
```

Create payment. This endpoint requires `transaction-approver` role.

```bash
curl -X POST http://localhost:8080/payments/debit \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"accountId":"1001","amount":25.50,"idempotencyKey":"demo-001"}'
```

What happens internally:

1. Gateway validates the user's JWT.
2. Gateway checks RBAC.
3. Payment Service validates the user's JWT.
4. Payment Service gets a service token using `client_credentials`.
5. Payment Service calls Account Service with `Authorization: Bearer <service-token>`.
6. Account Service validates issuer, signature, expiry, audience, and `account.debit` scope.

---

## Test service-to-service token directly

```bash
curl -X POST "http://localhost:8081/realms/api-security/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=client_credentials" \
  -d "client_id=payment-service" \
  -d "client_secret=payment-secret" \
  -d "scope=account.debit account.read"
```

Copy the access token:

```bash
SERVICE_TOKEN="paste-service-token-here"
```

Call Account Service directly:

```bash
curl -X POST http://localhost:8082/accounts/1001/debit \
  -H "Authorization: Bearer $SERVICE_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"amount":10.00,"idempotencyKey":"svc-001"}'
```

---

## What to inspect in the code

### 1. API Gateway security

File:

```text
api-gateway/src/main/java/com/example/security/gateway/SecurityConfig.java
```

Shows:

- JWT resource server validation
- Route-level RBAC
- Role/scope authority mapping

### 2. Rate limiting

File:

```text
api-gateway/src/main/java/com/example/security/gateway/RateLimitFilter.java
```

Shows a simple fixed-window limiter.

Interview note:

> For production, use Kong, WSO2, Redis-backed Spring Cloud Gateway rate limiting, or service mesh policy. Do not rely on a local map in a multi-instance deployment.

### 3. Service-to-service authentication

Files:

```text
payment-service/src/main/java/com/example/security/payment/OAuth2ClientConfig.java
payment-service/src/main/java/com/example/security/payment/AccountClient.java
```

Shows:

- OAuth2 client credentials flow
- Token acquisition
- Token reuse through Spring OAuth2 client manager
- Bearer token call to Account Service

### 4. Audience validation

File:

```text
account-service/src/main/java/com/example/security/account/AudienceValidator.java
```

Shows:

- Reject token if `aud` does not contain `account-service`

Interview line:

> Audience validation prevents a token issued for one API from being replayed against another API.

### 5. RBAC and scope authorization

File:

```text
account-service/src/main/java/com/example/security/account/AccountController.java
```

Shows:

```java
@PreAuthorize("hasAuthority('SCOPE_account.debit') or hasRole('transaction-approver')")
```

Meaning:

- User tokens may use roles
- Service tokens may use scopes

---

## Optional Kong example

Run Kong profile:

```bash
docker compose --profile kong up -d kong
```

Kong proxy:

```text
http://localhost:8000
```

Kong config:

```text
infra/kong/kong.yml
```

This demonstrates:

- API gateway routing
- Rate limiting plugin
- Request size limiting plugin

In a real enterprise setup, Kong/WSO2 can validate OIDC/JWT, apply subscription policies, throttle consumers, log traffic, and forward trusted requests to backend services.

---

## Interview explanation

Use this answer:

> In this project, the user first authenticates with Keycloak and receives an OIDC JWT. The API Gateway validates the token and applies route-level RBAC and rate limiting. The Payment Service then performs a service-to-service call to Account Service using OAuth2 Client Credentials Flow. Account Service validates the service token, including issuer, expiry, audience, and scopes. This gives defense in depth because the gateway handles centralized policies while each backend still enforces its own domain-level authorization.

---

## Common production improvements

- Use Authorization Code + PKCE instead of password grant for users
- Store client secrets in Vault / Kubernetes Secrets, not source code
- Use short-lived access tokens
- Use mTLS or private_key_jwt for sensitive service clients
- Use Redis-backed distributed rate limiting
- Add audit logs with correlation IDs
- Add idempotency table for debit/payment APIs
- Add refresh strategy and circuit breaker around Keycloak token calls
- Add centralized observability: Prometheus, Grafana, OpenTelemetry
- Add WAF/API threat protection for public APIs
