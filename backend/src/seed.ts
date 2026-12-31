import { loadConfig } from "./config.js";
import { openDatabase } from "./db/database.js";
import { seedBaseline } from "./seed/seedBaseline.js";
import { createReleaseStorage } from "./storage/createReleaseStorage.js";

async function main(): Promise<void> {
  const config = loadConfig();
  const db = await openDatabase(config);
  try {
    const releaseStorage = createReleaseStorage(config);
    const result = await seedBaseline(db, releaseStorage, config.seedRawDir);
    console.log(
      JSON.stringify(
        {
          databaseTarget: config.tursoDatabaseUrl ?? config.databasePath,
          storageTarget: config.githubStorageRepo
            ? `github:${config.githubStorageRepo}`
            : config.releasesDir,
          ...result,
        },
        null,
        2,
      ),
    );
  } finally {
    await db.close();
  }
}

main().catch((error) => {
  console.error("Seed failed:", error);
  process.exit(1);
});
