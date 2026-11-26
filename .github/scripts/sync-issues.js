#!/usr/bin/env node
/**
 * Đồng bộ `docs/tasks/TASK-*.md` lên GitHub Issues tương ứng,
 * bao gồm title, body, milestone, labels và quan hệ phụ thuộc native (`blocked_by`).
 *
 * Chạy:
 *   node .github/scripts/sync-issues.js [--dry-run]
 */

const fs = require("node:fs");
const path = require("node:path");
const { execFileSync } = require("node:child_process");

const REPO = "phantatdung233/TravelGo";
const ROOT_DIR = path.resolve(__dirname, "..", "..");
const TASKS_DIR = path.join(ROOT_DIR, "docs", "tasks");
const DRY_RUN = process.argv.includes("--dry-run");

function gh(args, input) {
  return execFileSync("gh", args, {
    cwd: ROOT_DIR,
    input,
    encoding: "utf8",
    stdio: ["pipe", "pipe", "pipe"],
  }).trim();
}

function stripTicks(s) {
  return s.replace(/^`+|`+$/g, "").trim();
}

function parseField(header, label) {
  const escaped = label.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const re = new RegExp(`^\\*\\*${escaped}\\*\\*:\\s*(.+)$`, "m");
  const m = header.match(re);
  if (!m) {
    throw new Error(`Thiếu trường "**${label}**:"`);
  }
  return m[1].trim();
}

function parseTaskFile(filePath) {
  const relPath = path.relative(ROOT_DIR, filePath).split(path.sep).join("/");
  const raw = fs.readFileSync(filePath, "utf8");

  const titleMatch = raw.match(/^#\s+(.+)$/m);
  if (!titleMatch) {
    throw new Error(`${relPath}: thiếu dòng tiêu đề # [TASK-XX]`);
  }
  const title = titleMatch[1].trim();

  const firstSep = raw.indexOf("\n---\n");
  if (firstSep === -1) {
    throw new Error(`${relPath}: thiếu dấu phân cách --- sau phần header`);
  }
  const header = raw.slice(0, firstSep);
  const rest = raw.slice(firstSep + "\n---\n".length);

  const lastSep = rest.lastIndexOf("\n---\n");
  if (lastSep === -1) {
    throw new Error(`${relPath}: thiếu dấu phân cách --- trước dòng nguồn chuẩn`);
  }
  const sectionsBody = rest.slice(0, lastSep).trim();

  const specRaw = parseField(header, "Part of Spec");
  const specMatch = specRaw.match(/#(\d+)/);
  const specNumber = specMatch ? Number(specMatch[1]) : 17;

  const taskCode = stripTicks(parseField(header, "Mã Task"));
  const issueRaw = parseField(header, "GitHub Issue");
  const issueMatch = issueRaw.match(/#(\d+)/);
  if (!issueMatch) {
    throw new Error(`${relPath}: không đọc được số GitHub Issue từ "${issueRaw}"`);
  }
  const issueNumber = Number(issueMatch[1]);

  const assignee = parseField(header, "Thành viên đảm nhiệm");
  const assignees = [...assignee.matchAll(/@([A-Za-z0-9-]+)/g)].map((m) => m[1]);
  const priority = stripTicks(parseField(header, "Mức độ ưu tiên"));
  const branch = stripTicks(parseField(header, "Nhánh làm việc"));
  const milestone = parseField(header, "Milestone");
  const timeframe = parseField(header, "Khung thời gian dự kiến");
  const labelsRaw = parseField(header, "Labels");
  const labels = [...labelsRaw.matchAll(/`([^`]+)`/g)].map((m) => m[1]);
  const blockedByRaw = parseField(header, "Blocked by");
  const blockedByNumbers = [...blockedByRaw.matchAll(/#(\d+)/g)].map((m) => Number(m[1]));

  const fileName = path.basename(filePath);
  const issueBody = [
    `> Part of SPEC #${specNumber} · Nguồn chuẩn: \`${relPath}\` · Spec: [Issue #${specNumber}](https://github.com/${REPO}/issues/${specNumber})`,
    "",
    `# ${title}`,
    "",
    "## Thông tin Task",
    "",
    "| Trường | Giá trị |",
    "|---|---|",
    `| Mã Task | \`${taskCode}\` |`,
    `| Thành viên | ${assignee} |`,
    `| Ưu tiên | ${priority} |`,
    `| Branch | \`${branch}\` |`,
    `| Milestone | ${milestone} |`,
    `| Khung thời gian | ${timeframe} |`,
    `| Blocked by | ${blockedByRaw} |`,
    `| Labels | ${labelsRaw} |`,
    "",
    "---",
    "",
    sectionsBody,
    "",
    "---",
    "",
    "---",
    "",
    "## Tham khảo",
    "",
    `- SPEC tổng: #${specNumber} — TravelGo MVP (Android, Kotlin + Compose, bộ dữ liệu nền 129 tuyến)`,
    `- Tài liệu gốc: [\`${relPath}\`](https://github.com/${REPO}/blob/main/${relPath})`,
    `- Hệ thống thiết kế: [\`DESIGN.md\`](https://github.com/${REPO}/blob/main/DESIGN.md)`,
    `- Glossary thuật ngữ: [\`GLOSSARY.md\`](https://github.com/${REPO}/blob/main/GLOSSARY.md)`,
    `- Quyết định kiến trúc: [\`docs/adr/\`](https://github.com/${REPO}/tree/main/docs/adr)`,
    "",
    `*Đồng bộ từ \`${fileName}\` — mọi chỉnh sửa thực hiện trong file đó rồi chạy \`.github/scripts/sync-issues.js\`.*`,
    "",
  ].join("\n");

  return {
    relPath,
    taskCode,
    title,
    issueNumber,
    assignees,
    milestone,
    labels,
    blockedByRaw,
    blockedByNumbers,
    issueBody,
  };
}

function main() {
  const files = fs
    .readdirSync(TASKS_DIR)
    .filter((f) => /^TASK-\d+[A-Z]?\.md$/.test(f))
    .sort()
    .map((f) => path.join(TASKS_DIR, f));

  const tasks = files.map(parseTaskFile);
  console.log(`Đã đọc ${tasks.length} task từ docs/tasks/ (${DRY_RUN ? "DRY RUN" : "LIVE"}):`);

  const issueMetaByNumber = new Map();
  for (const t of tasks) {
    const info = JSON.parse(gh(["api", `repos/${REPO}/issues/${t.issueNumber}`]));
    issueMetaByNumber.set(t.issueNumber, {
      id: info.id,
      labels: (info.labels || []).map((l) => l.name),
      assignees: (info.assignees || []).map((a) => a.login),
    });
  }

  for (const t of tasks) {
    console.log(
      `- ${t.taskCode} -> #${t.issueNumber} | ${t.assignees.map((a) => "@" + a).join(", ") || "Chưa gán"} | ${t.milestone.split(":")[0]} | Blocked by: ${t.blockedByRaw}`
    );
    if (DRY_RUN) continue;

    const currentLabels = new Set(issueMetaByNumber.get(t.issueNumber).labels);
    const desiredLabels = new Set(t.labels);
    const currentAssignees = new Set(issueMetaByNumber.get(t.issueNumber).assignees);
    const desiredAssignees = new Set(t.assignees);

    const editArgs = [
      "issue",
      "edit",
      String(t.issueNumber),
      "--title",
      t.title,
      "--milestone",
      t.milestone,
      "--body-file",
      "-",
    ];
    for (const label of desiredLabels) {
      if (!currentLabels.has(label)) {
        editArgs.push("--add-label", label);
      }
    }
    for (const label of currentLabels) {
      if (!desiredLabels.has(label)) {
        editArgs.push("--remove-label", label);
      }
    }
    for (const login of desiredAssignees) {
      if (!currentAssignees.has(login)) {
        editArgs.push("--add-assignee", login);
      }
    }
    for (const login of currentAssignees) {
      if (!desiredAssignees.has(login)) {
        editArgs.push("--remove-assignee", login);
      }
    }
    gh(editArgs, t.issueBody);

    // Đồng bộ native GitHub issue dependencies (blocked_by)
    const existingBlockers = JSON.parse(
      gh(["api", `repos/${REPO}/issues/${t.issueNumber}/dependencies/blocked_by`])
    );
    const existingIds = new Set(existingBlockers.map((b) => b.id));
    const desiredIds = new Set(
      t.blockedByNumbers.map((num) => {
        const meta = issueMetaByNumber.get(num);
        if (!meta) {
          throw new Error(`${t.taskCode}: không tìm thấy database id cho blocker #${num}`);
        }
        return meta.id;
      })
    );

    for (const id of desiredIds) {
      if (!existingIds.has(id)) {
        gh([
          "api",
          "--method",
          "POST",
          `repos/${REPO}/issues/${t.issueNumber}/dependencies/blocked_by`,
          "-F",
          `issue_id=${id}`,
        ]);
      }
    }

    for (const id of existingIds) {
      if (!desiredIds.has(id)) {
        gh([
          "api",
          "--method",
          "DELETE",
          `repos/${REPO}/issues/${t.issueNumber}/dependencies/blocked_by/${id}`,
        ]);
      }
    }
  }

  console.log(
    DRY_RUN
      ? "Dry-run hoàn tất."
      : `Đồng bộ hoàn tất cả ${tasks.length} GitHub Issues, Milestones & dependencies.`
  );
}

main();
