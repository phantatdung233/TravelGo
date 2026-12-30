import { loadConfig } from "./config.js";
import { openDatabase } from "./db/database.js";
import { seedBaseline } from "./seed/seedBaseline.js";
import { LocalDiskReleaseStorage } from "./storage/releaseStorage.js";

async function main(): Promise<void> {
  const config = loadConfig();
  const db = openDatabase(config.databasePath);
  try {
    const releaseStorage = new LocalDiskReleaseStorage(config.releasesDir);
    const result = await seedBaseline(db, releaseStorage, config.seedRawDir);
    console.log(
      JSON.stringify(
        {
          databasePath: config.databasePath,
          releasesDir: config.releasesDir,
          ...result,
        },
        null,
        2,
      ),
    );
  } finally {
    db.close();
  }
}

main().catch((error) => {
  console.error("Seed failed:", error);
  process.exit(1);
});
