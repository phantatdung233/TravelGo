import { GITHUB_REPO_REGEX, parseSemVer } from "../domain/text.js";
import type { PublicReleaseDto } from "../domain/types.js";
import {
  assertSafeStorageKey,
  type ReleaseStorage,
} from "./releaseStorage.js";

const DEFAULT_API_BASE_URL = "https://api.github.com";
const DEFAULT_UPLOADS_BASE_URL = "https://uploads.github.com";
const DEFAULT_PAGES_BRANCH = "gh-pages";
export const DEFAULT_GITHUB_TIMEOUT_MS = 30_000;
const GITHUB_API_VERSION = "2022-11-28";
const USER_AGENT = "TravelGo-Backend-CMS";

const DATASET_KEY_PREFIX = "baseline-";
const DATASET_KEY_SUFFIX = ".zip";

export interface ParsedDatasetStorageKey {
  safeKey: string;
  version: string;
  tag: string;
  assetName: string;
}

export function parseDatasetStorageKey(key: string): ParsedDatasetStorageKey {
  const safeKey = assertSafeStorageKey(key);
  if (safeKey.includes("/")) {
    throw new Error(`Invalid dataset release storage key (must not contain path separators): "${key}"`);
  }
  if (
    !safeKey.startsWith(DATASET_KEY_PREFIX) ||
    !safeKey.endsWith(DATASET_KEY_SUFFIX)
  ) {
    throw new Error(
      `Invalid dataset release storage key (expected "baseline-<semver>.zip"): "${key}"`,
    );
  }
  const version = safeKey.slice(
    DATASET_KEY_PREFIX.length,
    safeKey.length - DATASET_KEY_SUFFIX.length,
  );
  if (!parseSemVer(version)) {
    throw new Error(
      `Invalid dataset release storage key (expected "baseline-<semver>.zip"): "${key}"`,
    );
  }
  return {
    safeKey,
    version,
    tag: `dataset-v${version}`,
    assetName: safeKey,
  };
}

interface GitHubReleaseAssetDto {
  id: number;
  name: string;
  url?: string;
  browser_download_url?: string;
}

interface GitHubReleaseDto {
  id: number;
  tag_name: string;
  upload_url?: string;
  assets?: GitHubReleaseAssetDto[];
}

interface GitHubContentsDto {
  sha?: string;
  content?: string;
  encoding?: string;
}

export interface GitHubReleaseStorageOptions {
  repo: string;
  token: string;
  pagesBranch?: string;
  pagesCname?: string;
  apiBaseUrl?: string;
  uploadsBaseUrl?: string;
  timeoutMs?: number;
  fetchFn?: typeof fetch;
}

function encodeContentPath(filePath: string): string {
  return filePath
    .split("/")
    .map((segment) => encodeURIComponent(segment))
    .join("/");
}

async function formatGitHubError(operation: string, res: Response): Promise<string> {
  let detail = "";
  try {
    const rawText = (await res.text()).trim();
    if (rawText) {
      try {
        const parsed = JSON.parse(rawText) as { message?: unknown };
        detail = typeof parsed.message === "string" ? parsed.message : rawText.slice(0, 300);
      } catch {
        detail = rawText.slice(0, 300);
      }
    }
  } catch {
    // Ignore body read failures on error responses.
  }
  return detail
    ? `GitHub API error during ${operation}: HTTP ${res.status} (${detail})`
    : `GitHub API error during ${operation}: HTTP ${res.status}`;
}

export class GitHubReleaseStorage implements ReleaseStorage {
  private readonly repo: string;
  private readonly token: string;
  private readonly pagesBranch: string;
  private readonly pagesCname: string | undefined;
  private readonly apiBaseUrl: string;
  private readonly uploadsBaseUrl: string;
  private readonly timeoutMs: number;
  private readonly fetchFn: typeof fetch;

  constructor(options: GitHubReleaseStorageOptions) {
    const repo = options.repo.trim();
    if (!GITHUB_REPO_REGEX.test(repo)) {
      throw new Error(`Invalid GitHub storage repository "${options.repo}" (expected "owner/repo").`);
    }
    const token = options.token.trim();
    if (!token) {
      throw new Error("GitHub storage token must not be empty.");
    }
    this.repo = repo;
    this.token = token;
    this.pagesBranch = options.pagesBranch?.trim() || DEFAULT_PAGES_BRANCH;
    const cname = options.pagesCname?.trim();
    this.pagesCname = cname ? cname : undefined;
    this.apiBaseUrl = (options.apiBaseUrl ?? DEFAULT_API_BASE_URL).replace(/\/+$/, "");
    this.uploadsBaseUrl = (options.uploadsBaseUrl ?? DEFAULT_UPLOADS_BASE_URL).replace(/\/+$/, "");
    this.timeoutMs =
      options.timeoutMs !== undefined && Number.isFinite(options.timeoutMs) && options.timeoutMs > 0
        ? options.timeoutMs
        : DEFAULT_GITHUB_TIMEOUT_MS;
    this.fetchFn = options.fetchFn ?? globalThis.fetch;
  }

  private requestFetch(url: string, init: RequestInit): Promise<Response> {
    return this.fetchFn(url, {
      ...init,
      signal: AbortSignal.timeout(this.timeoutMs),
    });
  }

  private apiHeaders(extra: Record<string, string> = {}): Record<string, string> {
    return {
      Authorization: `Bearer ${this.token}`,
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": GITHUB_API_VERSION,
      "User-Agent": USER_AGENT,
      ...extra,
    };
  }

  getPublicUrl(key: string): string {
    const { tag, assetName } = parseDatasetStorageKey(key);
    return `https://github.com/${this.repo}/releases/download/${tag}/${assetName}`;
  }

  async exists(key: string): Promise<boolean> {
    const { tag, assetName } = parseDatasetStorageKey(key);
    const release = await this.findReleaseByTag(tag);
    if (!release) {
      return false;
    }
    return (release.assets ?? []).some((asset) => asset.name === assetName);
  }

  async read(key: string): Promise<Buffer | null> {
    const { tag, assetName } = parseDatasetStorageKey(key);
    const release = await this.findReleaseByTag(tag);
    if (!release) {
      return null;
    }
    const asset = (release.assets ?? []).find((item) => item.name === assetName);
    if (!asset) {
      return null;
    }

    const assetUrl =
      asset.url ?? `${this.apiBaseUrl}/repos/${this.repo}/releases/assets/${asset.id}`;
    const res = await this.requestFetch(assetUrl, {
      method: "GET",
      headers: this.apiHeaders({ Accept: "application/octet-stream" }),
    });
    if (res.status === 404) {
      return null;
    }
    if (!res.ok) {
      throw new Error(await formatGitHubError(`download asset ${assetName}`, res));
    }
    return Buffer.from(await res.arrayBuffer());
  }

  async save(key: string, buffer: Buffer): Promise<void> {
    const { version, tag, assetName } = parseDatasetStorageKey(key);
    const release =
      (await this.findReleaseByTag(tag)) ?? (await this.createRelease(version, tag));

    const staleAsset = (release.assets ?? []).find((asset) => asset.name === assetName);
    if (staleAsset) {
      await this.deleteAsset(staleAsset.id, assetName);
    }

    const rawUploadUrl =
      release.upload_url ??
      `${this.uploadsBaseUrl}/repos/${this.repo}/releases/${release.id}/assets`;
    const baseUploadUrl = rawUploadUrl.replace(/\{[^}]*\}$/, "");
    const separator = baseUploadUrl.includes("?") ? "&" : "?";
    const uploadUrl = `${baseUploadUrl}${separator}name=${encodeURIComponent(assetName)}`;

    const payload = new Uint8Array(buffer.buffer, buffer.byteOffset, buffer.byteLength);
    const uploadRes = await this.requestFetch(uploadUrl, {
      method: "POST",
      headers: this.apiHeaders({
        "Content-Type": "application/zip",
        "Content-Length": String(buffer.length),
      }),
      body: payload,
    });
    if (!uploadRes.ok) {
      throw new Error(
        await formatGitHubError(`upload release asset ${assetName} to ${tag}`, uploadRes),
      );
    }
  }

  async publishLatest(latest: PublicReleaseDto): Promise<void> {
    await this.ensurePagesBranch();

    const latestJson = JSON.stringify(latest, null, 2) + "\n";
    await this.upsertBranchFile(
      "api/releases/latest",
      latestJson,
      `Publish dataset snapshot v${latest.version}`,
      { skipIfUnchanged: true },
    );

    if (this.pagesCname) {
      await this.upsertBranchFile(
        "CNAME",
        `${this.pagesCname}\n`,
        `Configure GitHub Pages CNAME (${this.pagesCname})`,
        { skipIfUnchanged: true },
      );
    }
  }

  private async findReleaseByTag(tag: string): Promise<GitHubReleaseDto | null> {
    const url = `${this.apiBaseUrl}/repos/${this.repo}/releases/tags/${encodeURIComponent(tag)}`;
    const res = await this.requestFetch(url, {
      method: "GET",
      headers: this.apiHeaders(),
    });
    if (res.status === 404) {
      return null;
    }
    if (!res.ok) {
      throw new Error(await formatGitHubError(`fetch release by tag ${tag}`, res));
    }
    return (await res.json()) as GitHubReleaseDto;
  }

  private async createRelease(version: string, tag: string): Promise<GitHubReleaseDto> {
    const url = `${this.apiBaseUrl}/repos/${this.repo}/releases`;
    const res = await this.requestFetch(url, {
      method: "POST",
      headers: this.apiHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({
        tag_name: tag,
        name: `Dataset v${version}`,
        body: `TravelGo transit baseline dataset snapshot v${version}`,
        draft: false,
        prerelease: false,
        make_latest: "false",
      }),
    });
    if (!res.ok) {
      throw new Error(await formatGitHubError(`create release ${tag}`, res));
    }
    return (await res.json()) as GitHubReleaseDto;
  }

  private async deleteAsset(assetId: number, assetName: string): Promise<void> {
    const url = `${this.apiBaseUrl}/repos/${this.repo}/releases/assets/${assetId}`;
    const res = await this.requestFetch(url, {
      method: "DELETE",
      headers: this.apiHeaders(),
    });
    if (res.status === 404) {
      return;
    }
    if (!res.ok) {
      throw new Error(await formatGitHubError(`delete stale asset ${assetName}`, res));
    }
  }

  private async ensurePagesBranch(): Promise<void> {
    const refUrl = `${this.apiBaseUrl}/repos/${this.repo}/git/ref/heads/${encodeContentPath(
      this.pagesBranch,
    )}`;
    const checkRes = await this.requestFetch(refUrl, {
      method: "GET",
      headers: this.apiHeaders(),
    });
    if (checkRes.ok) {
      return;
    }
    if (checkRes.status !== 404) {
      throw new Error(
        await formatGitHubError(`check branch ${this.pagesBranch}`, checkRes),
      );
    }

    // Bootstrap an isolated orphan branch containing `.nojekyll` via Git Data API.
    const blobRes = await this.requestFetch(`${this.apiBaseUrl}/repos/${this.repo}/git/blobs`, {
      method: "POST",
      headers: this.apiHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({ content: "", encoding: "utf-8" }),
    });
    if (!blobRes.ok) {
      throw new Error(
        await formatGitHubError(`create initial blob for ${this.pagesBranch}`, blobRes),
      );
    }
    const { sha: blobSha } = (await blobRes.json()) as { sha: string };

    const treeRes = await this.requestFetch(`${this.apiBaseUrl}/repos/${this.repo}/git/trees`, {
      method: "POST",
      headers: this.apiHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({
        tree: [
          {
            path: ".nojekyll",
            mode: "100644",
            type: "blob",
            sha: blobSha,
          },
        ],
      }),
    });
    if (!treeRes.ok) {
      throw new Error(
        await formatGitHubError(`create orphan tree for ${this.pagesBranch}`, treeRes),
      );
    }
    const { sha: treeSha } = (await treeRes.json()) as { sha: string };

    const commitRes = await this.requestFetch(
      `${this.apiBaseUrl}/repos/${this.repo}/git/commits`,
      {
        method: "POST",
        headers: this.apiHeaders({ "Content-Type": "application/json" }),
        body: JSON.stringify({
          message: `Initialize ${this.pagesBranch} branch for TravelGo dataset snapshots`,
          tree: treeSha,
          parents: [],
        }),
      },
    );
    if (!commitRes.ok) {
      throw new Error(
        await formatGitHubError(`create orphan commit for ${this.pagesBranch}`, commitRes),
      );
    }
    const { sha: commitSha } = (await commitRes.json()) as { sha: string };

    const createRefRes = await this.requestFetch(
      `${this.apiBaseUrl}/repos/${this.repo}/git/refs`,
      {
        method: "POST",
        headers: this.apiHeaders({ "Content-Type": "application/json" }),
        body: JSON.stringify({
          ref: `refs/heads/${this.pagesBranch}`,
          sha: commitSha,
        }),
      },
    );
    if (createRefRes.ok) {
      return;
    }
    // Handle concurrent creation cleanly if another instance created the branch first.
    if (createRefRes.status === 422) {
      const recheck = await this.requestFetch(refUrl, {
        method: "GET",
        headers: this.apiHeaders(),
      });
      if (recheck.ok) {
        return;
      }
    }
    throw new Error(
      await formatGitHubError(`create ref heads/${this.pagesBranch}`, createRefRes),
    );
  }

  private async upsertBranchFile(
    filePath: string,
    contentText: string,
    commitMessage: string,
    options: { skipIfUnchanged: boolean },
  ): Promise<void> {
    const encodedPath = encodeContentPath(filePath);
    const getUrl = `${this.apiBaseUrl}/repos/${this.repo}/contents/${encodedPath}?ref=${encodeURIComponent(
      this.pagesBranch,
    )}`;
    const getRes = await this.requestFetch(getUrl, {
      method: "GET",
      headers: this.apiHeaders(),
    });

    let existingSha: string | undefined;
    if (getRes.ok) {
      const existing = (await getRes.json()) as GitHubContentsDto;
      existingSha = existing.sha;
      if (
        options.skipIfUnchanged &&
        existing.encoding === "base64" &&
        typeof existing.content === "string"
      ) {
        const decoded = Buffer.from(
          existing.content.replace(/\s+/g, ""),
          "base64",
        ).toString("utf8");
        if (decoded === contentText) {
          return;
        }
      }
    } else if (getRes.status !== 404) {
      throw new Error(
        await formatGitHubError(`read ${filePath} on ${this.pagesBranch}`, getRes),
      );
    }

    const putUrl = `${this.apiBaseUrl}/repos/${this.repo}/contents/${encodedPath}`;
    const putRes = await this.requestFetch(putUrl, {
      method: "PUT",
      headers: this.apiHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify({
        message: commitMessage,
        content: Buffer.from(contentText, "utf8").toString("base64"),
        branch: this.pagesBranch,
        ...(existingSha ? { sha: existingSha } : {}),
      }),
    });
    if (!putRes.ok) {
      throw new Error(
        await formatGitHubError(`upsert ${filePath} on ${this.pagesBranch}`, putRes),
      );
    }
  }
}
