# Service Registry

Eureka server. The other services register here and the API gateway looks them up by application name
(for example `lb://PROFILE`). Start it before them.

It runs as a single standalone node and needs no database, Redis or Vault.

## Requirements

- Java 21

## Run

From `services/service-registry`:

```bash
./mvnw spring-boot:run
```

Or build the jar and run it:

```bash
./mvnw package
java -jar target/service-registry-0.0.1-SNAPSHOT.jar
```

| URL | Content |
| --- | --- |
| <http://localhost:5000> | Dashboard with the registered instances |
| <http://localhost:5000/eureka/apps> | Registry REST API |
| <http://localhost:5000/actuator/health> | Health check |

## Configuration

| Environment variable | Default | Meaning |
| --- | --- | --- |
| `SERVER_PORT` | `5000` | HTTP port |
| `EUREKA_INSTANCE_HOSTNAME` | `localhost` | Host name of this server |
| `PREFERRED_NETWORKS` | `127.0.0.1` | Network address preferred when the host has several |

The same names can also go into a `.env` file (`KEY=value`, no quotes) in the directory the service is started
from. A real environment variable wins over the file.

If the host or port changes, set `EUREKA_DEFAULT_ZONE` on every client service to the new address
(default `http://localhost:5000/eureka`).

The dashboard and the REST API have no authentication. Do not expose the port to an untrusted network.
