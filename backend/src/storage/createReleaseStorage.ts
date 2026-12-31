import type { AppConfig } from "../config.js";
import { GitHubReleaseStorage } from "./githubReleaseStorage.js";
import { LocalDiskReleaseStorage, type ReleaseStorage } from "./releaseStorage.js";

export function createReleaseStorage(
  config: Pick<
    AppConfig,
    | "releasesDir"
    | "githubStorageRepo"
    | "githubStorageToken"
    | "githubPagesBranch"
    | "githubPagesCname"
  >,
  fetchFn?: typeof fetch,
): ReleaseStorage {
  if (config.githubStorageRepo && config.githubStorageToken) {
    return new GitHubReleaseStorage({
      repo: config.githubStorageRepo,
      token: config.githubStorageToken,
      pagesBranch: config.githubPagesBranch,
      pagesCname: config.githubPagesCname,
      fetchFn,
    });
  }
  return new LocalDiskReleaseStorage(config.releasesDir);
}
