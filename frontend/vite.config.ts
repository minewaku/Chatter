import path from "node:path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

// The gateway is the only entry point; proxying /api keeps the refresh cookie (Path=/api/v1/auth) same-origin.
const gateway = process.env.CHATTER_GATEWAY ?? "http://localhost:5001";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: { alias: { "@": path.resolve(import.meta.dirname, "src") } },
  server: {
    port: 5173,
    strictPort: true,
    proxy: { "/api": { target: gateway, ws: true } },
  },
});
