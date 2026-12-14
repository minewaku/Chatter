import path from "node:path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

// The gateway is the only entry point; proxying /api keeps the refresh cookie (Path=/api/v1/auth) same-origin.
const gateway = process.env.CHATTER_GATEWAY ?? "http://localhost:5001";
const proxy = { "/api": { target: gateway, ws: true } };
// The Cloudflare tunnel (a container) reaches the server through the host's bridge address, so listen on all
// addresses like the gateway does; Vite still refuses requests whose Host it does not know.
const allowedHosts = ["chatter.minewaku.id.vn"];

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: { alias: { "@": path.resolve(import.meta.dirname, "src") } },
  // Chatter's frontend ports: 5100 dev server, 5101 built app (Spring services count up from 5000).
  server: { host: true, port: 5100, strictPort: true, allowedHosts, proxy },
  preview: { host: true, port: 5101, strictPort: true, allowedHosts, proxy },
});
