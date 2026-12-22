# api-gateway

The single entry point of Chatter. Every request from outside, HTTP or WebSocket, comes through here: the gateway checks
CORS, rate limits per user or per address, finds a running instance of the target service in Eureka and forwards the
request. It does not authenticate: each service validates the access token itself.

Built on Spring Cloud Gateway (WebFlux), Bucket4j on Redis, and Log4j2.

## Contents

- [Run](#run)
- [Configuration](#configuration)
- [Routes](#routes)
- [Request pipeline](#request-pipeline)
- [Authentication](#authentication)
- [CORS](#cors)
- [Rate limiting](#rate-limiting)
- [Client address behind a proxy](#client-address-behind-a-proxy)
- [Errors](#errors)
- [Logging](#logging)
- [Tests](#tests)
- [Known gaps](#known-gaps)

## Run

Needs the service registry, Vault, and the gateway's own Redis.

Vault must hold:

| Path | Keys | Shared with |
|---|---|---|
| `secret/common/jwt/rs256` | `public-key` | every service; used here only to tell users apart for rate limiting |
| `secret/apigateway` | `redis.username`, `redis.password` | — |

`configure-secrets.sh apigateway` (in `infrastructure/components/vault/scripts`) writes `secret/apigateway` from
`APIGATEWAY_REDIS_USERNAME` and `APIGATEWAY_REDIS_PASSWORD` in the Vault `.env`.

**Redis.** The gateway has a Redis of its own on port 6380 (6379 + 1, owned by the gateway). Start it from this folder:

```bash
docker compose -p apigateway_chatter -f docker-compose.yml up -d
```

It reads its users from `environment/redis/.data/users.acl` (gitignored), which must hold the user that Vault gives the
gateway.

**Service.** Create `.env` here (gitignored; it is read when the gateway starts from this folder) with at least
`VAULT_TOKEN`, then:

```bash
./mvnw -DskipTests package
java -jar target/apigateway-0.0.1-SNAPSHOT.jar
```

The gateway listens on 5001 and registers as `APIGATEWAY`. Start it after the service registry; services can start in
any order, a route answers 503 until its service has registered.

## Configuration

Environment variables:

| Variable | Default | Meaning |
|---|---|---|
| `SERVER_PORT` | `5001` | HTTP port |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6380` | Rate-limit Redis |
| `REDIS_SSL_ENABLED` | `false` | TLS to Redis |
| `VAULT_TOKEN` | — (**required**) | Vault token |
| `VAULT_SCHEME`, `VAULT_HOST`, `VAULT_PORT` | `http`, `localhost`, `8200` | Vault address |
| `EUREKA_DEFAULT_ZONE` | `http://localhost:5000/eureka` | Service registry |
| `EUREKA_INSTANCE_HOSTNAME`, `PREFERRED_NETWORKS` | `localhost`, `127.0.0.1` | Address registered with Eureka |
| `CORS_ALLOWED_ORIGINS` | the site and localhost, see [below](#cors) | Origins accepted from browsers, comma separated |
| `TRUSTED_PROXIES` | empty | Proxies allowed to name the client, see [below](#client-address-behind-a-proxy) |
| `CLIENT_IP_HEADER` | `CF-Connecting-IP` | Header in which those proxies name the client |

Files in `src/main/resources`:

| File | Holds |
|---|---|
| `application.properties` | server, Eureka, Vault, Redis, client address |
| `bucket4j.yml` | rate-limit rules |
| `log4j2.properties` | log format and rotation |

## Routes

Routes are static, in `route/AuthenticationRoute.java`; discovery-based routing is off. A target `lb://NAME` is the
application name in Eureka, and requests are spread over its instances.

| Path | Target | Rate limited |
|---|---|---|
| `/api/v*/auth/**` | `IDENTITY-ACCESS` | yes |
| `/api/v*/users/**` | `IDENTITY-ACCESS` | yes |
| `/api/v*/sessions/**` | `IDENTITY-ACCESS` | filter on, no rule yet |
| `/api/v*/profiles/**` | `PROFILE` | filter on, no rule yet |
| `/api/v*/guilds/**` | `MESSAGE` | yes |
| `/api/v*/invites/**` | `MESSAGE` | filter on, no rule yet |
| `/api/v*/channels/**` | `MESSAGE` | filter on, no rule yet |
| `/api/v*/attachments/**` | `MESSAGE` | filter on, no rule yet |
| `/api/v*/ws` (WebSocket) | `MESSAGE` (`lb:ws://`) | no |

To add a route, add it to `AuthenticationRoute`, attach `RequestThrottlingFilter` like the others, and add a rule to
`bucket4j.yml` if it needs a limit.

## Request pipeline

```mermaid
flowchart LR
    c([Client]) --> sec{Security chain<br/>CORS check}
    sec -- foreign Origin --> r403[403]
    sec -- /actuator/** --> r401[401]
    sec --> route{Route match}
    route -- none --> r404[404]
    route --> rl{Rate limit<br/>user or address}
    rl -- bucket empty --> r429[429 + Retry-After]
    rl --> lb[Eureka lookup<br/>load balance]
    lb -- no instance --> r503[503]
    lb --> svc[Service]
```

## Authentication

The gateway does not authenticate requests. Every service behind it validates the access token itself and denies by
default, so there is only one list of public endpoints per service and none here to keep in step.

The gateway reads a bearer token only to count rate limits per user: a token whose signature checks out with the public
key counts against `user:<sub>`; a missing, expired or forged one is counted by address and forwarded unchanged, for
the service to refuse. The actuator endpoints are not reachable over HTTP (`/actuator/**` answers 401).

## CORS

The gateway is the only CORS check. Allowed origins come from `CORS_ALLOWED_ORIGINS`; the default is:

- `https://chatter.minewaku.id.vn`
- `http://localhost:*` and `http://127.0.0.1:*`

Methods `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`; any request header; credentials allowed (the refresh cookie
needs it). A request from any other origin answers 403.

The services behind the gateway have CORS turned off: they neither refuse an `Origin` nor add CORS headers, so a new
frontend address is added here only. The localhost entries are for development; a deployment that serves only the real
site should set `CORS_ALLOWED_ORIGINS=https://chatter.minewaku.id.vn`.

## Rate limiting

`RequestThrottlingFilter` takes the first rule in `bucket4j.yml` whose `pathPattern` matches the request path, and
spends one token from the bucket `<pathPattern>|<client>`, where `<client>` is `user:<id>` for a valid token, otherwise
`ip:<address>`. Buckets live in Redis, so every gateway instance shares them. An empty bucket answers 429 with
`Retry-After` set to the rule's period in seconds; a request that matches no rule is not limited.

| Path pattern | Capacity | Refill |
|---|---|---|
| `/api/v*/auth/**` | 10 | 10 every second |
| `/api/v*/users/**` | 100 | 100 every second |
| `/api/v*/guilds/**` | 100 | 100 every second |
| `/api/index` | 10 | 10 every second |

A rule:

```yaml
app:
  rate-limit:
    rules:
      - pathPattern: "/api/v*/auth/**"
        initialTokens: 10
        capacity: 10
        refilltokens: 10       # tokens added each period
        period: 1s
        isGreedyRefill: false  # false: all at once at the end of the period; true: spread over it
```

The rules are checked at start-up: an empty list or a value below 1 stops the gateway.

These limits protect the services from floods. Account-level limits such as sign-in attempts are kept by identity-access
itself.

## Client address behind a proxy

Requests without a valid token are limited by the connecting address. Behind a proxy such as Cloudflare Tunnel that
address is the proxy's, so every such client shares one limit until the proxy is trusted:

| Variable | Default | Meaning |
|---|---|---|
| `TRUSTED_PROXIES` | empty | Proxy IP addresses or CIDR ranges, comma separated |
| `CLIENT_IP_HEADER` | `CF-Connecting-IP` | Header in which those proxies name the client |

The header is read only on connections from a listed proxy, and from a list such as `X-Forwarded-For` only the last
entry (the one the proxy added) is used. List only proxies you run: their connections are believed about who the client
is.

## Errors

Errors raised by the gateway itself have this body:

```json
{ "status": 503, "error": "Service Unavailable", "message": "Service Unavailable" }
```

| Status | When |
|---|---|
| 401 | `/actuator/**`, which is closed to HTTP |
| 403 | foreign `Origin` |
| 404 | no route matches |
| 429 | rate limit reached; empty body, `Retry-After` header |
| 503 | the target service has no running instance |
| 500 | anything unexpected |

The message never names internal services. Errors from a service (401, 403, validation, …) pass through unchanged in
that service's own format.

## Logging

Log4j2 (`src/main/resources/log4j2.properties`): INFO and above to the console, and everything to `logs/app.log`
(gitignored), rolled over daily to `logs/<yyyy-MM-dd>.log`, keeping 30 files.

## Tests

```bash
./mvnw test
```

Unit tests cover the CORS and security chain, the rate-limit filter and its rules, the client address
behind trusted proxies, and the error handler.

## Known gaps

- Only `auth`, `users` and `guilds` have rate-limit rules; `sessions`, `profiles`, `invites`, `channels` and
  `attachments` run the filter without a rule, and the WebSocket route has no filter.
- `application.properties` still turns on Vault lease renewal (`spring.cloud.vault.config.lifecycle.*`), left from a
  Vault database engine that is no longer used for the gateway's Redis.
