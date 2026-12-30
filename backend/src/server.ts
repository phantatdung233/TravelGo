import { buildApp } from "./app.js";
import { loadConfig } from "./config.js";

async function start(): Promise<void> {
  const config = loadConfig();
  const app = await buildApp({ config, logger: true });

  const shutdown = async (signal: string) => {
    app.log.info({ signal }, "Shutting down TravelGo CMS backend");
    await app.close();
    process.exit(0);
  };

  process.on("SIGINT", () => void shutdown("SIGINT"));
  process.on("SIGTERM", () => void shutdown("SIGTERM"));

  await app.listen({ port: config.port, host: config.host });
}

start().catch((error) => {
  console.error("Failed to start server:", error);
  process.exit(1);
});
