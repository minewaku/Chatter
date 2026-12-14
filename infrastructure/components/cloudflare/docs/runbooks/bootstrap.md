# Cloudflare Tunnel Runbook

1. **Create/Retrieve Tunnel Token**  
   - In Cloudflare Zero Trust: `Networks → Tunnels → Create tunnel`.  
   - Copy the generated token.

2. **Set the Token**  
   ```bash
   cp .env.example .env    # then set CLOUDFLARE_TUNNEL_TOKEN; .env is gitignored
   ```

3. **Start the Tunnel**  
   ```bash
   docker compose -p cloudflared_chatter -f docker-compose.yml up -d
   ```

4. **Verify**  
   - `docker logs cloudflared-chatter` should show “Connection established”.  
   - Visit the Zero Trust dashboard to confirm healthy status.

5. **Stop the Tunnel**  
   ```bash
   docker compose -p cloudflared_chatter -f docker-compose.yml down
   ```

6. **Expose Additional Services**  
   - Add a public hostname → local service on the tunnel in the Zero Trust dashboard; `docker-compose.yml` does not change.  
   - Containers on `chatter-net` are reachable by container name; services on the host through `host.docker.internal`
     or the host's address.
