import crypto from "node:crypto";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import JSZip from "jszip";
import { afterEach, describe, expect, it } from "vitest";
import { bootstrapServer } from "../src/app.js";
import { loadConfig } from "../src/config.js";
import type { PublicReleaseDto } from "../src/domain/types.js";
import { createReleaseStorage } from "../src/storage/createReleaseStorage.js";
import {
  GitHubReleaseStorage,
  parseDatasetStorageKey,
} from "../src/storage/githubReleaseStorage.js";
import { LocalDiskReleaseStorage } from "../src/storage/releaseStorage.js";
import { createTestContext, seedMinimalRoute } from "./helpers.js";

interface FakeAsset {
  id: number;
  name: string;
  contentType: string;
  data: Buffer;
}

interface FakeRelease {
  id: number;
  tag_name: string;
  name: string;
  body: string;
  draft: boolean;
  prerelease: boolean;
  make_latest?: string;
  assets: FakeAsset[];
}

interface FakeBranchFile {
  sha: string;
  content: Buffer;
  lastCommitMessage: string;
}

interface RecordedRequest {
  method: string;
  url: string;
  headers: Record<string, string>;
  hasSignal: boolean;
}

/**
 * In-memory fake implementing the subset of GitHub REST API v3 (2022-11-28)
 * used by GitHubReleaseStorage (Releases, Release Assets, Git Data, Contents).
 */
class FakeGitHubServer {
  readonly releasesByTag = new Map<string, FakeRelease>();
  readonly assetsById = new Map<number, { release: FakeRelease; asset: FakeAsset }>();
  readonly branches = new Map<
    string,
    { headSha: string; files: Map<string, FakeBranchFile>; orphanBootstrapped: boolean }
  >();
  readonly blobs = new Map<string, string>();
  readonly trees = new Map<string, Array<{ path: string; sha: string }>>();
  readonly commits = new Map<string, { tree: string; parents: string[]; message: string }>();
  readonly requests: RecordedRequest[] = [];

  private nextReleaseId = 100;
  private nextAssetId = 500;
  private nextShaSeq = 1;

  constructor(
    private readonly repo: string,
    private readonly expectedToken: string,
  ) {}

  seedBranch(branch: string, files: Record<string, string> = {}): void {
    const fileMap = new Map<string, FakeBranchFile>();
    for (const [filePath, text] of Object.entries(files)) {
      const buf = Buffer.from(text, "utf8");
      fileMap.set(filePath, {
        sha: this.makeSha(`file:${branch}:${filePath}`),
        content: buf,
        lastCommitMessage: "seed",
      });
    }
    this.branches.set(branch, {
      headSha: this.makeSha(`head:${branch}`),
      files: fileMap,
      orphanBootstrapped: false,
    });
  }

  private makeSha(seed: string): string {
    return crypto
      .createHash("sha1")
      .update(`${seed}:${this.nextShaSeq++}`)
      .digest("hex");
  }

  private formatRelease(release: FakeRelease) {
    return {
      id: release.id,
      tag_name: release.tag_name,
      name: release.name,
      body: release.body,
      draft: release.draft,
      prerelease: release.prerelease,
      upload_url: `https://uploads.github.com/repos/${this.repo}/releases/${release.id}/assets{?name,label}`,
      assets: release.assets.map((asset) => ({
        id: asset.id,
        name: asset.name,
        url: `https://api.github.com/repos/${this.repo}/releases/assets/${asset.id}`,
        browser_download_url: `https://github.com/${this.repo}/releases/download/${release.tag_name}/${asset.name}`,
      })),
    };
  }

  readonly fetch: typeof fetch = async (input, init) => {
    const urlStr = typeof input === "string" ? input : input instanceof URL ? input.href : input.url;
    const url = new URL(urlStr);
    const method = (init?.method ?? "GET").toUpperCase();
    const rawHeaders = new Headers(init?.headers);
    const headersObj: Record<string, string> = {};
    rawHeaders.forEach((value, key) => {
      headersObj[key.toLowerCase()] = value;
    });
    this.requests.push({
      method,
      url: urlStr,
      headers: headersObj,
      hasSignal: init?.signal instanceof AbortSignal,
    });

    if (headersObj.authorization !== `Bearer ${this.expectedToken}`) {
      return new Response(JSON.stringify({ message: "Bad credentials" }), {
        status: 401,
        headers: { "Content-Type": "application/json" },
      });
    }

    const prefix = `/repos/${this.repo}`;

    // Upload asset: POST https://uploads.github.com/repos/{repo}/releases/{id}/assets?name=...
    if (url.hostname === "uploads.github.com" && method === "POST") {
      const uploadMatch = new RegExp(`^${prefix}/releases/(\\d+)/assets$`).exec(url.pathname);
      if (uploadMatch?.[1]) {
        const releaseId = Number(uploadMatch[1]);
        const release = [...this.releasesByTag.values()].find((r) => r.id === releaseId);
        if (!release) {
          return new Response(JSON.stringify({ message: "Release not found" }), { status: 404 });
        }
        const name = url.searchParams.get("name");
        if (!name) {
          return new Response(JSON.stringify({ message: "Missing asset name" }), { status: 422 });
        }
        if (release.assets.some((a) => a.name === name)) {
          return new Response(JSON.stringify({ message: "Asset already exists" }), { status: 422 });
        }
        const rawBody = init?.body;
        let data: Buffer;
        if (rawBody instanceof Uint8Array) {
          data = Buffer.from(rawBody);
        } else if (rawBody instanceof ArrayBuffer) {
          data = Buffer.from(rawBody);
        } else if (typeof rawBody === "string") {
          data = Buffer.from(rawBody, "utf8");
        } else {
          data = Buffer.alloc(0);
        }
        const asset: FakeAsset = {
          id: this.nextAssetId++,
          name,
          contentType: headersObj["content-type"] ?? "application/octet-stream",
          data,
        };
        release.assets.push(asset);
        this.assetsById.set(asset.id, { release, asset });
        return new Response(
          JSON.stringify({
            id: asset.id,
            name: asset.name,
            url: `https://api.github.com/repos/${this.repo}/releases/assets/${asset.id}`,
            browser_download_url: `https://github.com/${this.repo}/releases/download/${release.tag_name}/${asset.name}`,
          }),
          { status: 201, headers: { "Content-Type": "application/json" } },
        );
      }
    }

    // GET release by tag
    const tagMatch = new RegExp(`^${prefix}/releases/tags/(.+)$`).exec(url.pathname);
    if (tagMatch?.[1] && method === "GET") {
      const tag = decodeURIComponent(tagMatch[1]);
      const release = this.releasesByTag.get(tag);
      if (!release) {
        return new Response(JSON.stringify({ message: "Not Found" }), { status: 404 });
      }
      return new Response(JSON.stringify(this.formatRelease(release)), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    }

    // POST create release
    if (url.pathname === `${prefix}/releases` && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}")) as {
        tag_name: string;
        name?: string;
        body?: string;
        draft?: boolean;
        prerelease?: boolean;
        make_latest?: string;
      };
      if (this.releasesByTag.has(body.tag_name)) {
        return new Response(JSON.stringify({ message: "Release already exists" }), {
          status: 422,
        });
      }
      const created: FakeRelease = {
        id: this.nextReleaseId++,
        tag_name: body.tag_name,
        name: body.name ?? body.tag_name,
        body: body.body ?? "",
        draft: body.draft ?? false,
        prerelease: body.prerelease ?? false,
        make_latest: body.make_latest,
        assets: [],
      };
      this.releasesByTag.set(created.tag_name, created);
      return new Response(JSON.stringify(this.formatRelease(created)), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }

    // GET / DELETE release asset by ID
    const assetMatch = new RegExp(`^${prefix}/releases/assets/(\\d+)$`).exec(url.pathname);
    if (assetMatch?.[1]) {
      const assetId = Number(assetMatch[1]);
      const entry = this.assetsById.get(assetId);
      if (!entry) {
        return new Response(JSON.stringify({ message: "Asset Not Found" }), { status: 404 });
      }
      if (method === "DELETE") {
        entry.release.assets = entry.release.assets.filter((a) => a.id !== assetId);
        this.assetsById.delete(assetId);
        return new Response(null, { status: 204 });
      }
      if (method === "GET" && headersObj.accept === "application/octet-stream") {
        return new Response(new Uint8Array(entry.asset.data), {
          status: 200,
          headers: { "Content-Type": entry.asset.contentType },
        });
      }
    }

    // Git Data API: GET ref
    const refMatch = new RegExp(`^${prefix}/git/ref/heads/(.+)$`).exec(url.pathname);
    if (refMatch?.[1] && method === "GET") {
      const branch = decodeURIComponent(refMatch[1]);
      const b = this.branches.get(branch);
      if (!b) {
        return new Response(JSON.stringify({ message: "Not Found" }), { status: 404 });
      }
      return new Response(
        JSON.stringify({ ref: `refs/heads/${branch}`, object: { sha: b.headSha } }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    }

    // Git Data API: POST blobs
    if (url.pathname === `${prefix}/git/blobs` && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}")) as { content: string };
      const sha = this.makeSha("blob");
      this.blobs.set(sha, body.content ?? "");
      return new Response(JSON.stringify({ sha }), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }

    // Git Data API: POST trees
    if (url.pathname === `${prefix}/git/trees` && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}")) as {
        base_tree?: string;
        tree: Array<{ path: string; sha: string }>;
      };
      const sha = this.makeSha("tree");
      this.trees.set(sha, body.tree);
      return new Response(JSON.stringify({ sha }), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }

    // Git Data API: POST commits
    if (url.pathname === `${prefix}/git/commits` && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}")) as {
        message: string;
        tree: string;
        parents: string[];
      };
      const sha = this.makeSha("commit");
      this.commits.set(sha, {
        tree: body.tree,
        parents: body.parents,
        message: body.message,
      });
      return new Response(JSON.stringify({ sha }), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }

    // Git Data API: POST refs
    if (url.pathname === `${prefix}/git/refs` && method === "POST") {
      const body = JSON.parse(String(init?.body ?? "{}")) as { ref: string; sha: string };
      const branch = body.ref.replace(/^refs\/heads\//, "");
      if (this.branches.has(branch)) {
        return new Response(JSON.stringify({ message: "Reference already exists" }), {
          status: 422,
        });
      }
      const commit = this.commits.get(body.sha);
      const treeEntries = commit ? this.trees.get(commit.tree) ?? [] : [];
      const files = new Map<string, FakeBranchFile>();
      for (const entry of treeEntries) {
        const blobContent = this.blobs.get(entry.sha) ?? "";
        files.set(entry.path, {
          sha: entry.sha,
          content: Buffer.from(blobContent, "utf8"),
          lastCommitMessage: commit?.message ?? "",
        });
      }
      this.branches.set(branch, {
        headSha: body.sha,
        files,
        orphanBootstrapped: (commit?.parents.length ?? 1) === 0,
      });
      return new Response(JSON.stringify({ ref: body.ref, object: { sha: body.sha } }), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }

    // Contents API: GET / PUT /repos/{repo}/contents/{path}
    const contentsMatch = new RegExp(`^${prefix}/contents/(.+)$`).exec(url.pathname);
    if (contentsMatch?.[1]) {
      const filePath = contentsMatch[1]
        .split("/")
        .map(decodeURIComponent)
        .join("/");

      if (method === "GET") {
        const branchName = url.searchParams.get("ref") ?? "main";
        const branch = this.branches.get(branchName);
        const existing = branch?.files.get(filePath);
        if (!existing) {
          return new Response(JSON.stringify({ message: "Not Found" }), { status: 404 });
        }
        return new Response(
          JSON.stringify({
            path: filePath,
            sha: existing.sha,
            encoding: "base64",
            content: existing.content.toString("base64"),
          }),
          { status: 200, headers: { "Content-Type": "application/json" } },
        );
      }

      if (method === "PUT") {
        const body = JSON.parse(String(init?.body ?? "{}")) as {
          message: string;
          content: string;
          branch: string;
          sha?: string;
        };
        const branch = this.branches.get(body.branch);
        if (!branch) {
          return new Response(
            JSON.stringify({ message: `Branch ${body.branch} not found` }),
            { status: 404 },
          );
        }
        const existing = branch.files.get(filePath);
        if (existing && body.sha !== existing.sha) {
          return new Response(
            JSON.stringify({ message: "sha does not match existing blob" }),
            { status: 409 },
          );
        }
        if (!existing && body.sha) {
          return new Response(
            JSON.stringify({ message: "unexpected sha for new file" }),
            { status: 422 },
          );
        }
        const decoded = Buffer.from(body.content, "base64");
        const newSha = this.makeSha(`put:${body.branch}:${filePath}`);
        branch.files.set(filePath, {
          sha: newSha,
          content: decoded,
          lastCommitMessage: body.message,
        });
        branch.headSha = this.makeSha(`head:${body.branch}`);
        return new Response(
          JSON.stringify({ content: { path: filePath, sha: newSha } }),
          { status: existing ? 200 : 201, headers: { "Content-Type": "application/json" } },
        );
      }
    }

    return new Response(
      JSON.stringify({ message: `Unhandled fake GitHub route: ${method} ${urlStr}` }),
      { status: 500 },
    );
  };
}

describe("GitHubReleaseStorage & gh-pages snapshot publishing seam", () => {
  const REPO = "phantatdung233/TravelGo";
  const TOKEN = "ghp_test_secret_token";
  const tempDirs: string[] = [];

  afterEach(async () => {
    for (const dir of tempDirs.splice(0)) {
      await fs.rm(dir, { recursive: true, force: true });
    }
  });

  it("validates dataset storage keys strictly and builds canonical dataset-v* download URLs", () => {
    expect(parseDatasetStorageKey("baseline-1.0.0.zip")).toEqual({
      safeKey: "baseline-1.0.0.zip",
      version: "1.0.0",
      tag: "dataset-v1.0.0",
      assetName: "baseline-1.0.0.zip",
    });

    for (const badKey of [
      "",
      "../baseline-1.0.0.zip",
      "/baseline-1.0.0.zip",
      "nested/baseline-1.0.0.zip",
      "app-v1.0.0.apk",
      "baseline-1.0.zip",
      "baseline-01.0.0.zip",
      "baseline-latest.zip",
    ]) {
      expect(() => parseDatasetStorageKey(badKey), badKey).toThrow();
    }

    const storage = new GitHubReleaseStorage({ repo: REPO, token: TOKEN });
    expect(storage.getPublicUrl("baseline-1.2.3.zip")).toBe(
      "https://github.com/phantatdung233/TravelGo/releases/download/dataset-v1.2.3/baseline-1.2.3.zip",
    );
  });

  it("creates dataset-v* releases, uploads/reads/replaces zip assets, and reports exists accurately", async () => {
    const fake = new FakeGitHubServer(REPO, TOKEN);
    const storage = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      fetchFn: fake.fetch,
    });

    expect(await storage.exists("baseline-1.0.0.zip")).toBe(false);
    expect(await storage.read("baseline-1.0.0.zip")).toBeNull();

    const zipV1 = Buffer.from("PK\x03\x04first-payload-bytes");
    await storage.save("baseline-1.0.0.zip", zipV1);

    const release = fake.releasesByTag.get("dataset-v1.0.0");
    expect(release).toBeDefined();
    expect(release?.draft).toBe(false);
    expect(release?.prerelease).toBe(false);
    expect(release?.make_latest).toBe("false");
    expect(release?.assets).toHaveLength(1);
    expect(release?.assets[0]?.name).toBe("baseline-1.0.0.zip");
    expect(release?.assets[0]?.contentType).toBe("application/zip");

    expect(await storage.exists("baseline-1.0.0.zip")).toBe(true);
    const downloaded1 = await storage.read("baseline-1.0.0.zip");
    expect(downloaded1?.equals(zipV1)).toBe(true);

    // Re-uploading replaces stale asset on existing release instead of failing with 422.
    const zipV1Updated = Buffer.from("PK\x03\x04replaced-payload-bytes");
    await storage.save("baseline-1.0.0.zip", zipV1Updated);

    expect(fake.releasesByTag.size).toBe(1);
    expect(release?.assets).toHaveLength(1);
    const downloaded2 = await storage.read("baseline-1.0.0.zip");
    expect(downloaded2?.equals(zipV1Updated)).toBe(true);
  });

  it("bootstraps orphan gh-pages branch when missing and upserts api/releases/latest + CNAME cleanly", async () => {
    const fake = new FakeGitHubServer(REPO, TOKEN);
    const storage = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      pagesBranch: "gh-pages",
      pagesCname: "data.travelgo.example",
      fetchFn: fake.fetch,
    });

    const dto1: PublicReleaseDto = {
      version: "1.0.0",
      releasedAt: "2026-12-31T10:00:00+07:00",
      sizeBytes: 12345,
      sha256: "a".repeat(64),
      url: storage.getPublicUrl("baseline-1.0.0.zip"),
      notes: "Initial release",
      rollbackFromVersion: null,
      counts: { routes: 118, directions: 236, stops: 4279, stopVisits: 9888 },
    };

    await storage.publishLatest(dto1);

    const ghPages = fake.branches.get("gh-pages");
    expect(ghPages).toBeDefined();
    expect(ghPages?.orphanBootstrapped).toBe(true);
    expect(ghPages?.files.has(".nojekyll")).toBe(true);
    expect(ghPages?.files.get("CNAME")?.content.toString("utf8")).toBe(
      "data.travelgo.example\n",
    );
    expect(
      JSON.parse(ghPages!.files.get("api/releases/latest")!.content.toString("utf8")),
    ).toEqual(dto1);

    // Second publish updates api/releases/latest with existing SHA and skips redundant CNAME commit.
    const requestCountBefore = fake.requests.length;
    const dto2: PublicReleaseDto = {
      ...dto1,
      version: "1.0.1",
      url: storage.getPublicUrl("baseline-1.0.1.zip"),
      notes: "Patch update",
    };
    await storage.publishLatest(dto2);

    expect(
      JSON.parse(ghPages!.files.get("api/releases/latest")!.content.toString("utf8")),
    ).toEqual(dto2);
    const putCnameCallsAfter = fake.requests
      .slice(requestCountBefore)
      .filter((r) => r.method === "PUT" && r.url.includes("/contents/CNAME"));
    expect(putCnameCallsAfter).toHaveLength(0);
  });

  it("omits CNAME when pagesCname is unset and surfaces clear errors on GitHub API failures", async () => {
    const fake = new FakeGitHubServer(REPO, TOKEN);
    fake.seedBranch("gh-pages");

    const storageNoCname = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      fetchFn: fake.fetch,
    });

    await storageNoCname.publishLatest({
      version: "1.0.0",
      releasedAt: "2026-12-31T10:00:00+07:00",
      sizeBytes: 100,
      sha256: "b".repeat(64),
      url: storageNoCname.getPublicUrl("baseline-1.0.0.zip"),
      notes: "",
      rollbackFromVersion: null,
      counts: { routes: 1, directions: 2, stops: 2, stopVisits: 4 },
    });

    expect(fake.branches.get("gh-pages")?.files.has("CNAME")).toBe(false);
    expect(fake.branches.get("gh-pages")?.files.has("api/releases/latest")).toBe(true);

    // Bad token -> clear error with status 401 and GitHub message.
    const badAuthStorage = new GitHubReleaseStorage({
      repo: REPO,
      token: "wrong-token",
      fetchFn: fake.fetch,
    });
    await expect(badAuthStorage.exists("baseline-1.0.0.zip")).rejects.toThrow(
      /401.*Bad credentials/,
    );
    await expect(
      badAuthStorage.save("baseline-1.0.0.zip", Buffer.from("zip")),
    ).rejects.toThrow(/401.*Bad credentials/);
    await expect(badAuthStorage.read("baseline-1.0.0.zip")).rejects.toThrow(
      /401.*Bad credentials/,
    );
  });

  it("integrates with ReleaseService publish & rollback end-to-end (absolute GitHub URL + gh-pages snapshot)", async () => {
    const fake = new FakeGitHubServer(REPO, TOKEN);
    const ghStorage = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      pagesBranch: "gh-pages",
      pagesCname: "data.travelgo.app",
      fetchFn: fake.fetch,
    });

    const ctx = await createTestContext({ storage: ghStorage });
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      // 1. Publish 1.0.0.
      const pub100 = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "First cloud release" },
      });
      expect(pub100.statusCode).toBe(201);
      expect(pub100.json().url).toBe(
        "https://github.com/phantatdung233/TravelGo/releases/download/dataset-v1.0.0/baseline-1.0.0.zip",
      );
      expect(fake.releasesByTag.has("dataset-v1.0.0")).toBe(true);

      // 2. Edit fare and publish 1.0.1.
      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/routes/${seeded.routeId}`,
        headers: ctx.authHeader,
        payload: { fareVnd: 9000 },
      });
      const pub101 = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Fare hike" },
      });
      expect(pub101.statusCode).toBe(201);
      expect(pub101.json().version).toBe("1.0.1");

      // 3. Rollback to 1.0.0 reads baseline-1.0.0.zip from GitHub Releases and publishes dataset-v1.0.2 + gh-pages!
      const rollback = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/1.0.0/rollback",
        headers: ctx.authHeader,
        payload: { notes: "Revert fare hike" },
      });
      expect(rollback.statusCode).toBe(201);
      const rel102 = rollback.json();
      expect(rel102.version).toBe("1.0.2");
      expect(rel102.rollbackFromVersion).toBe("1.0.0");
      expect(rel102.url).toBe(
        "https://github.com/phantatdung233/TravelGo/releases/download/dataset-v1.0.2/baseline-1.0.2.zip",
      );

      // Verify GET /api/releases/latest matches gh-pages api/releases/latest JSON exactly (no isActive leak).
      const latestApi = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/latest",
      });
      expect(latestApi.statusCode).toBe(200);
      const ghLatestJson = JSON.parse(
        fake.branches
          .get("gh-pages")!
          .files.get("api/releases/latest")!
          .content.toString("utf8"),
      );
      expect(ghLatestJson).toEqual(latestApi.json());
      expect("isActive" in ghLatestJson).toBe(false);

      // Verify the uploaded dataset-v1.0.2 zip on GitHub contains the rolled-back fare (5000 VND).
      const uploadedZipBuf = await ghStorage.read("baseline-1.0.2.zip");
      expect(uploadedZipBuf).not.toBeNull();
      const zip = await JSZip.loadAsync(uploadedZipBuf!);
      const routesJson = JSON.parse(await zip.file("routes.json")!.async("string"));
      expect(routesJson[0].fareVnd).toBe(5000);
    } finally {
      await ctx.close();
    }
  });

  it("createReleaseStorage factory picks GitHubReleaseStorage when configured and LocalDiskReleaseStorage otherwise", () => {
    const localCfg = loadConfig({}, {});
    expect(createReleaseStorage(localCfg)).toBeInstanceOf(LocalDiskReleaseStorage);

    const ghCfg = loadConfig(
      {},
      {
        GITHUB_STORAGE_REPO: REPO,
        GITHUB_STORAGE_TOKEN: TOKEN,
        GITHUB_PAGES_BRANCH: "gh-pages",
        GITHUB_PAGES_CNAME: "data.travelgo.app",
      },
    );
    const created = createReleaseStorage(ghCfg);
    expect(created).toBeInstanceOf(GitHubReleaseStorage);
    expect(created.getPublicUrl?.("baseline-1.0.0.zip")).toBe(
      "https://github.com/phantatdung233/TravelGo/releases/download/dataset-v1.0.0/baseline-1.0.0.zip",
    );
  });

  it("autoSeedOnStart populates 118 routes + publishes 1.0.0 on first boot and skips safely on second boot", async () => {
    const tmpDir = await fs.mkdtemp(path.join(os.tmpdir(), "travelgo-autoseed-test-"));
    tempDirs.push(tmpDir);
    const dbPath = path.join(tmpDir, "travelgo.db");

    const fake = new FakeGitHubServer(REPO, TOKEN);
    const ghStorage = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      pagesBranch: "gh-pages",
      pagesCname: "data.travelgo.app",
      fetchFn: fake.fetch,
    });

    const baseConfig = {
      databasePath: dbPath,
      adminPassword: "test-admin-password",
      sessionSecret: "test-session-secret",
      corsOrigin: "http://localhost:5173",
    };

    // When autoSeedOnStart is false, DB stays empty and no GitHub writes occur.
    const noSeedBoot = await bootstrapServer({
      config: { ...baseConfig, autoSeedOnStart: false },
      releaseStorage: ghStorage,
    });
    try {
      expect(noSeedBoot.seedResult).toBeNull();
      const health = await noSeedBoot.app.inject({ method: "GET", url: "/health" });
      expect(health.json()).toEqual({ status: "ok", activeVersion: null });
      expect(fake.requests).toHaveLength(0);
    } finally {
      await noSeedBoot.app.close();
    }

    // First boot with autoSeedOnStart=true seeds 118 routes & publishes 1.0.0 to GitHub Releases + gh-pages.
    const firstBoot = await bootstrapServer({
      config: { ...baseConfig, autoSeedOnStart: true },
      releaseStorage: ghStorage,
    });
    let editedRouteId: number;
    try {
      expect(firstBoot.seedResult).toEqual({
        seededData: true,
        publishedInitialRelease: true,
        activeVersion: "1.0.0",
        counts: {
          routes: 118,
          directions: 236,
          stops: 4279,
          stopVisits: 9888,
        },
      });
      expect(fake.releasesByTag.has("dataset-v1.0.0")).toBe(true);
      expect(fake.branches.get("gh-pages")?.files.has("api/releases/latest")).toBe(true);
      expect(fake.branches.get("gh-pages")?.files.get("CNAME")?.content.toString("utf8")).toBe(
        "data.travelgo.app\n",
      );

      // Simulate an admin edit that must survive restart.
      const routesRes = await firstBoot.app.inject({
        method: "GET",
        url: "/api/admin/routes",
        headers: { authorization: "Bearer test-admin-password" },
      });
      editedRouteId = routesRes.json().items[0].id;
      const editRes = await firstBoot.app.inject({
        method: "PUT",
        url: `/api/admin/routes/${editedRouteId}`,
        headers: { authorization: "Bearer test-admin-password" },
        payload: { fareVnd: 12345 },
      });
      expect(editRes.statusCode).toBe(200);
    } finally {
      await firstBoot.app.close();
    }

    // Second boot against the same persisted DB skips seeding/publishing & creates zero GitHub write requests.
    const requestsBeforeSecondBoot = fake.requests.length;
    const secondBoot = await bootstrapServer({
      config: { ...baseConfig, autoSeedOnStart: true },
      releaseStorage: ghStorage,
    });
    try {
      expect(secondBoot.seedResult).toEqual({
        seededData: false,
        publishedInitialRelease: false,
        activeVersion: "1.0.0",
        counts: {
          routes: 118,
          directions: 236,
          stops: 4279,
          stopVisits: 9888,
        },
      });
      const secondBootWrites = fake.requests
        .slice(requestsBeforeSecondBoot)
        .filter((r) => r.method !== "GET");
      expect(secondBootWrites).toHaveLength(0);
      expect(fake.requests.every((r) => r.hasSignal)).toBe(true);

      const routeAfterRestart = await secondBoot.app.inject({
        method: "GET",
        url: `/api/admin/routes/${editedRouteId}`,
        headers: { authorization: "Bearer test-admin-password" },
      });
      expect(routeAfterRestart.statusCode).toBe(200);
      expect(routeAfterRestart.json().fareVnd).toBe(12345);
    } finally {
      await secondBoot.app.close();
    }

    // Simulate prior transient gh-pages failure: api/releases/latest missing on gh-pages while DB already has 1.0.0.
    fake.branches.get("gh-pages")!.files.delete("api/releases/latest");
    expect(fake.branches.get("gh-pages")!.files.has("api/releases/latest")).toBe(false);

    const thirdBoot = await bootstrapServer({
      config: { ...baseConfig, autoSeedOnStart: true },
      releaseStorage: ghStorage,
    });
    try {
      expect(thirdBoot.seedResult?.seededData).toBe(false);
      expect(thirdBoot.seedResult?.publishedInitialRelease).toBe(false);
      expect(thirdBoot.seedResult?.activeVersion).toBe("1.0.0");

      // Self-healed: api/releases/latest was restored on gh-pages!
      const healedRaw = fake.branches
        .get("gh-pages")
        ?.files.get("api/releases/latest")
        ?.content.toString("utf8");
      expect(healedRaw).toBeDefined();
      expect(JSON.parse(healedRaw!).version).toBe("1.0.0");
    } finally {
      await thirdBoot.app.close();
    }
  });

  it("passes AbortSignal.timeout on every fetch call and aborts hung requests cleanly", async () => {
    let observedSignal: AbortSignal | null | undefined;
    const hangingFetch: typeof fetch = (_input, init) => {
      observedSignal = init?.signal;
      return new Promise<Response>((_resolve, reject) => {
        if (init?.signal?.aborted) {
          reject(init.signal.reason ?? new Error("Aborted"));
          return;
        }
        init?.signal?.addEventListener("abort", () => {
          reject(init.signal?.reason ?? new Error("Aborted"));
        });
      });
    };

    const storage = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      timeoutMs: 25,
      fetchFn: hangingFetch,
    });

    await expect(storage.exists("baseline-1.0.0.zip")).rejects.toThrow();
    expect(observedSignal).toBeInstanceOf(AbortSignal);
    expect(observedSignal?.aborted).toBe(true);
  });

  it("retries publishLatest once automatically on transient publisher failure", async () => {
    const fake = new FakeGitHubServer(REPO, TOKEN);
    const ghStorage = new GitHubReleaseStorage({
      repo: REPO,
      token: TOKEN,
      pagesBranch: "gh-pages",
      fetchFn: fake.fetch,
    });

    let publishAttempts = 0;
    const origPublishLatest = ghStorage.publishLatest.bind(ghStorage);
    ghStorage.publishLatest = async (latest) => {
      publishAttempts += 1;
      if (publishAttempts === 1) {
        throw new Error("Transient GitHub 502 Bad Gateway");
      }
      await origPublishLatest(latest);
    };

    const ctx = await createTestContext({ storage: ghStorage });
    try {
      await seedMinimalRoute(ctx.db);

      const pubRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Transient retry test" },
      });
      expect(pubRes.statusCode).toBe(201);
      expect(publishAttempts).toBe(2);
      expect(fake.branches.get("gh-pages")?.files.has("api/releases/latest")).toBe(true);
    } finally {
      await ctx.close();
    }
  });
});
