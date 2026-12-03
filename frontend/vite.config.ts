import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";

// The dev server proxies the API so the browser talks to a single origin and the
// HttpOnly session cookie is first-party (no third-party cookie / CORS edge cases).
const backend = "http://localhost:8080";

export default defineConfig({
  plugins: [react()],
  server: {
    host: "localhost",
    port: 3000,
    strictPort: true,
    proxy: {
      "/api": { target: backend, changeOrigin: false },
      "/actuator": { target: backend, changeOrigin: false },
    },
  },
  test: {
    environment: "jsdom",
    setupFiles: "./src/test/setup.ts",
    clearMocks: true,
  },
});
