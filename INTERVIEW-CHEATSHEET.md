# Interview Cheat Sheet

## Service-to-service authentication

> I use OAuth2 Client Credentials Flow. Each backend service has its own client identity in Keycloak. The service requests an access token and sends it as a Bearer token to the downstream API. The receiver validates issuer, signature, expiry, audience, client ID, and scopes.

## Gateway vs backend authorization

> The gateway performs coarse-grained checks like JWT validation, route access, rate limiting, CORS, and logging. The backend performs fine-grained domain authorization because it understands the business rules.

## RBAC

> Roles are best for user permissions, such as transaction-reader or transaction-approver. I map AD/Keycloak groups to roles and include them in the token.

## Scopes

> Scopes are useful for service permissions, such as account.read, account.debit, and notification.send.

## Audience validation

> Audience validation ensures that a token issued for one API cannot be reused against another API.

## Rate limiting

> Rate limiting protects APIs from abuse, brute force attempts, accidental overload, and noisy clients. I normally enforce this at the gateway using Kong/WSO2 or distributed rate limiting.

## mTLS

> For sensitive internal communication, I would combine OAuth2 tokens with mTLS. OAuth2 handles authorization; mTLS strengthens transport-level service identity.
