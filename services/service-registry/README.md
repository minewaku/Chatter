# service-registry

The Eureka server of Chatter. Every Spring service registers here under its application name, and the API gateway looks
services up by that name (`lb://MESSAGE`, `lb://PROFILE`, …) to spread requests over their running instances. Start it
before everything else.

It runs as a single standalone node and needs no database, Redis or Vault.

Built on Spring Boot 3.5 and Spring Cloud 2025.0 (Netflix Eureka Server), Java 21.

## Contents

- [Run](#run)
- [Configuration](#configuration)
- [Registered applications](#registered-applications)
- [Connecting a service](#connecting-a-service)
- [Endpoints](#endpoints)
- [How discovery behaves](#how-discovery-behaves)
- [Security](#security)
- [Tests](#tests)

## Run

From this folder:

```bash
./mvnw -DskipTests package
java -jar target/service-registry-0.0.1-SNAPSHOT.jar
```

or, while developing, `./mvnw spring-boot:run`.

The server listens on 5000. Check it with:

```bash
curl -s localhost:5000/actuator/health      # {"status":"UP"}
```

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `SERVER_PORT` | `5000` | HTTP port |
| `EUREKA_INSTANCE_HOSTNAME` | `localhost` | Host name of this server |
| `PREFERRED_NETWORKS` | `127.0.0.1` | Network address preferred when the host has several |

The same names can also go into a `.env` file (`KEY=value`, no quotes) in the folder the server is started from; a
real environment variable wins over the file.

The server neither registers with itself nor fetches the registry (`eureka.client.register-with-eureka=false`,
`fetch-registry=false`), and its own `defaultZone` points at itself so that it does not look for a peer on the Eureka
default port 8761.

## Registered applications

| Application name | Service | Port | Reached by the gateway as |
|---|---|---|---|
| `APIGATEWAY` | api-gateway | 5001 | — |
| `IDENTITY-ACCESS` | identity-access | 5002 | `lb://IDENTITY-ACCESS` |
| `PROFILE` | profile | 5003 | `lb://PROFILE` |
| `MESSAGE` | message | 5004 | `lb://MESSAGE`, `lb:ws://MESSAGE` |

The name is the service's `spring.application.name` in upper case. Each instance registers with the id
`<name>:<random value>`, so several instances of one service can run side by side.

## Connecting a service

A service needs `spring-cloud-starter-netflix-eureka-client` and:

```yaml
spring:
  application:
    name: profile                 # becomes PROFILE in the registry
  cloud:
    inetutils:
      preferred-networks: ${PREFERRED_NETWORKS:127.0.0.1}
eureka:
  instance:
    hostname: ${EUREKA_INSTANCE_HOSTNAME:localhost}
    instance-id: ${spring.application.name}:${spring.application.instance_id:${random.value}}
  client:
    service-url:
      defaultZone: ${EUREKA_DEFAULT_ZONE:http://localhost:5000/eureka}
    healthcheck:
      enabled: true               # report the actuator health, not just "the process is alive"
```

If the registry's host or port changes, set `EUREKA_DEFAULT_ZONE` on every service to the new address.

`PREFERRED_NETWORKS` decides which address an instance announces when its host has several (WSL, Docker and VPN
interfaces). Leave it at `127.0.0.1` when everything runs on one machine; set it to the shared network otherwise, or the
gateway will be told an address it cannot reach.

## Endpoints

| URL | Content |
|---|---|
| <http://localhost:5000> | Dashboard: registered instances, their status, and server details |
| `GET /eureka/apps` | Every registered application (XML; JSON with `Accept: application/json`) |
| `GET /eureka/apps/{APP}` | The instances of one application |
| `GET /actuator/health` | Health of the registry |

```bash
curl -s -H 'Accept: application/json' localhost:5000/eureka/apps
```

## How discovery behaves

These are the Eureka defaults; neither the server nor the clients change them.

- An instance sends a heartbeat every 30 seconds. One that misses 90 seconds of heartbeats is evicted.
- Clients, the gateway included, fetch the registry every 30 seconds and keep a local copy. A new instance can
  therefore take up to about a minute to receive traffic, and a stopped one can still be chosen for a short while.
  A service that shuts down cleanly unregisters at once.
- With `healthcheck.enabled`, an instance whose actuator health is `DOWN` is announced as `DOWN` and is no longer
  chosen. identity-access reports an open circuit breaker as `DEGRADED`, which still counts as up.
- Self-preservation is on: if many heartbeats stop at once, as after a network glitch, the server keeps the instances it
  knows instead of evicting them all. The dashboard then shows a red "EMERGENCY!" banner, which on a development machine
  usually only means services were stopped without unregistering.
- If the registry itself goes down, clients keep using their last copy, so running traffic continues; new or moved
  instances are not seen until it is back.

## Security

The dashboard and the REST API have no authentication. Anyone who can reach the port can read the topology and
register or remove instances. Do not expose port 5000 outside the machine or private network; the gateway is the only
public entry point.

## Tests

```bash
./mvnw test
```

One test starts the application context.
