import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react()],
  server: {
    host: "127.0.0.1",
    proxy: {
      "/payments": {
        target: "http://127.0.0.1:9090",
      },
    },
  },
  test: {
    environment: "jsdom",
  },
});