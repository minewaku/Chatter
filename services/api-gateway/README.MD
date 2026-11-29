## Pulling via Docker
```powershell
docker compose -p apigateway_chatter -f docker-compose.yml up -d
```

**Improvement notes:**
- Consider removing the Vault key rotation logic, the Vault database engine doesn't support redis

## Authentication
The gateway does not authenticate requests. Every service behind it must validate the access token itself and deny by
default. The gateway reads the token only to count rate limits per user; the actuator endpoints are not reachable.

## Client address behind a proxy
Requests without a valid token are rate limited by the connecting address. Behind a proxy such as Cloudflare Tunnel that
address is the proxy's, so every such client shares one limit until the proxy is trusted:

| Environment variable | Default | Meaning |
| --- | --- | --- |
| `TRUSTED_PROXIES` | empty | Proxy IP addresses or CIDR ranges, comma separated |
| `CLIENT_IP_HEADER` | `CF-Connecting-IP` | Header in which those proxies name the client |

List only proxies you run: their connections are believed about who the client is.
