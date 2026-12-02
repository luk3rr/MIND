/*
 * Filename: reopen.ts
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

/**
 * Opens, with the code of the Electron app, the data folders the multiplatform app wrote during its tests, and
 * checks that they open, are intact and hold what the app says it wrote.
 *
 *   pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
 *
 * Every folder of the given directory holds `app.db`, `workspaces/<folder>/workspace.db` and `expected.json`.
 */

import { existsSync, mkdtempSync, readdirSync, readFileSync, rmSync, statSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { asc } from "drizzle-orm";
import { openAppDatabase, openWorkspaceDatabase } from "../../src/core/db/databases.js";
import {
  attempt,
  cardState,
  item,
  pretestAttempt,
  reviewLog,
  topic,
} from "../../src/core/db/workspace-schema.js";
import { workspace as registry } from "../../src/core/db/app-schema.js";
import { createCore } from "../../src/core/core.js";
import { SecretStore } from "../../src/core/secrets.js";
import { scriptedCardProvider } from "../../src/core/llm/scripted.js";
import { importWorkspace } from "../../src/core/workspaces/archive.js";
import { readTable } from "../../src/core/importing/read.js";
import { columnsOf, examplesOf } from "../../src/core/importing/templates.js";

interface Expected {
  workspaceFolder: string;
  cardState: {
    itemId: number;
    fsrsJson: string;
    due: string;
    state: number;
    reps: number;
    lapses: number;
  }[];
  reviewLog: {
    itemId: number;
    rating: number;
    reviewedAt: string;
    durationMs: number | null;
    day: string;
  }[];
  /** Written by the practice, pre-test, notebook, topic and workspace areas; every list is optional. */
  attempts?: Record<string, unknown>[];
  pretest?: Record<string, unknown>[];
  topics?: { id: number; name: string }[];
  /** Items by id with the topic they must have after a merge or a delete. */
  itemTopics?: { id: number; topicId: number | null }[];
  errorCards?: { originItemId: number; kind: string; status: string; origin: string }[];
  workspaces?: { id: number; name: string; nameKey: string; createdAt: string }[];
}

/** Every wanted field must be in the row; the row may have others (ids the database chose, for instance). */
function holds(row: object | undefined, want: Record<string, unknown>): boolean {
  if (row === undefined) return false;
  const got = row as Record<string, unknown>;
  return Object.entries(want).every(([key, value]) => got[key] === value);
}

/** The problems found in one folder; empty means the Electron core opens it and reads what was written. */
export function checkFolder(folder: string): string[] {
  const problems: string[] = [];
  const expected = JSON.parse(readFileSync(join(folder, "expected.json"), "utf8")) as Expected;

  const app = openAppDatabase(join(folder, "app.db"));
  try {
    const check = app.sqlite.pragma("integrity_check") as { integrity_check: string }[];
    if (check[0]?.integrity_check !== "ok") problems.push("app.db failed the integrity check");
  } finally {
    app.close();
  }

  const workspace = openWorkspaceDatabase(
    join(folder, "workspaces", expected.workspaceFolder, "workspace.db"),
  );
  try {
    const check = workspace.sqlite.pragma("integrity_check") as { integrity_check: string }[];
    if (check[0]?.integrity_check !== "ok")
      problems.push("workspace.db failed the integrity check");
    const keys = workspace.sqlite.pragma("foreign_key_check") as unknown[];
    if (keys.length > 0) problems.push(`workspace.db has ${keys.length} broken foreign key(s)`);

    const states = workspace.db.select().from(cardState).all();
    for (const want of expected.cardState) {
      const got = states.find((row) => row.itemId === want.itemId);
      if (!got) {
        problems.push(`card_state of item ${want.itemId} is missing`);
        continue;
      }
      const same =
        got.fsrsJson === want.fsrsJson &&
        got.due === want.due &&
        got.state === want.state &&
        got.reps === want.reps &&
        got.lapses === want.lapses;
      if (!same) problems.push(`card_state of item ${want.itemId} differs from what was written`);
    }

    const log = workspace.db.select().from(reviewLog).orderBy(asc(reviewLog.id)).all();
    for (const want of expected.reviewLog) {
      const got = log.find(
        (row) => row.itemId === want.itemId && row.reviewedAt === want.reviewedAt,
      );
      const same =
        got !== undefined &&
        got.rating === want.rating &&
        got.durationMs === want.durationMs &&
        got.day === want.day;
      if (!same) problems.push(`review_log line of item ${want.itemId} differs or is missing`);
    }

    problems.push(...checkAreas(workspace.db, expected));
  } finally {
    workspace.close();
  }
  problems.push(...checkRegistry(folder, expected));
  return problems;
}

type WorkspaceDb = ReturnType<typeof openWorkspaceDatabase>["db"];

/** The rows of the areas added after the study loop: practice, pre-test, topics and the notebook. */
function checkAreas(db: WorkspaceDb, expected: Expected): string[] {
  const problems: string[] = [];
  const attempts = db.select().from(attempt).all();
  for (const want of expected.attempts ?? []) {
    const found = attempts.find(
      (row) => row.itemId === want["itemId"] && row.answeredAt === want["answeredAt"],
    );
    if (!holds(found, want))
      problems.push(`attempt of item ${String(want["itemId"])} differs or is missing`);
  }
  const rounds = db.select().from(pretestAttempt).all();
  for (const want of expected.pretest ?? []) {
    const found = rounds.find(
      (row) => row.roundId === want["roundId"] && row.itemId === want["itemId"],
    );
    if (!holds(found, want))
      problems.push(`pretest answer of item ${String(want["itemId"])} differs or is missing`);
  }
  const topics = db.select().from(topic).all();
  for (const want of expected.topics ?? []) {
    if (
      !holds(
        topics.find((row) => row.id === want.id),
        want,
      )
    )
      problems.push(`topic ${want.id} differs or is missing`);
  }
  const items = db.select().from(item).all();
  for (const want of expected.itemTopics ?? []) {
    if (items.find((row) => row.id === want.id)?.topicId !== want.topicId)
      problems.push(`item ${want.id} is not in topic ${String(want.topicId)}`);
  }
  for (const want of expected.errorCards ?? []) {
    const found = items.find((row) => row.originItemId === want.originItemId);
    if (!holds(found, want))
      problems.push(`the error card of question ${want.originItemId} differs or is missing`);
  }
  return problems;
}

/** The registry of workspaces in `app.db`, and the database of each, when the folder says what it must hold. */
function checkRegistry(folder: string, expected: Expected): string[] {
  if (!expected.workspaces) return [];
  const app = openAppDatabase(join(folder, "app.db"));
  try {
    const rows = app.db.select().from(registry).all();
    const problems: string[] = [];
    for (const want of expected.workspaces) {
      if (
        !holds(
          rows.find((row) => row.id === want.id),
          want,
        )
      )
        problems.push(`workspace ${want.id} differs or is missing`);
    }
    if (rows.length !== expected.workspaces.length)
      problems.push(`the registry has ${rows.length} workspace(s)`);
    for (const row of rows) problems.push(...checkWorkspaceFile(folder, row));
    return problems;
  } finally {
    app.close();
  }
}

/** Every workspace of the registry has a folder whose database opens and is intact. */
function checkWorkspaceFile(folder: string, row: { id: number; folder: string }): string[] {
  const root = join(folder, "workspaces", row.folder);
  if (!existsSync(join(root, "workspace.db"))) return [`workspace ${row.id} has no database`];
  const opened = openWorkspaceDatabase(join(root, "workspace.db"));
  try {
    const problems: string[] = [];
    const check = opened.sqlite.pragma("integrity_check") as { integrity_check: string }[];
    if (check[0]?.integrity_check !== "ok")
      problems.push(`workspace ${row.id} failed the integrity check`);
    return problems;
  } finally {
    opened.close();
  }
}

/** The templates the multiplatform app wrote must read back, with the code of the Electron app, as the examples they hold. */
async function checkTemplates(root: string): Promise<string[]> {
  const folder = join(root, "import-files");
  if (!existsSync(folder)) return [];
  const problems: string[] = [];
  for (const [file, kind] of [
    ["template-cards.xlsx", "card"],
    ["template-questions.xlsx", "question"],
  ] as const) {
    try {
      const { table, format } = await readTable(join(folder, file));
      const wanted = [columnsOf(kind), ...examplesOf(kind)];
      const got = [table.header, ...table.rows.map((row) => row.cells)];
      if (format !== "xlsx") problems.push(`${file}: not read as xlsx`);
      if (JSON.stringify(got) !== JSON.stringify(wanted))
        problems.push(`${file}: the cells differ from the template`);
    } catch (error) {
      problems.push(`${file}: ${error instanceof Error ? error.message : String(error)}`);
    }
  }
  return problems;
}

/** The backup the multiplatform app wrote must be imported by the Electron code, with its items and pictures. */
async function checkBackup(root: string): Promise<string[]> {
  const archive = join(root, "backup-files", "kotlin.zip");
  if (!existsSync(archive)) return [];
  const dataDir = mkdtempSync(join(tmpdir(), "mind-backup-check-"));
  const core = createCore({
    dataDir,
    env: {},
    provider: scriptedCardProvider(),
    clock: { now: () => new Date("2026-03-10T15:00:00.000Z") },
    tzOffset: () => 0,
  });
  try {
    const imported = await importWorkspace(core.registry, archive);
    const opened = core.registry.open(imported.id);
    const items = (
      opened.connection.sqlite.prepare("SELECT COUNT(*) AS n FROM item").get() as { n: number }
    ).n;
    const pictures = existsSync(join(opened.filesDir, "images"))
      ? readdirSync(join(opened.filesDir, "images")).length
      : 0;
    const problems: string[] = [];
    if (items < 1) problems.push("the imported workspace has no items");
    if (pictures < 1) problems.push("the imported workspace has no pictures");
    return problems;
  } catch (error) {
    return [error instanceof Error ? error.message : String(error)];
  } finally {
    await core.close();
    rmSync(dataDir, { recursive: true, force: true });
  }
}

/** The provider key the multiplatform app stored must be read by the Electron code, which has the same format. */
function checkKey(root: string): string[] {
  const folder = join(root, "ai-files");
  if (!existsSync(folder)) return [];
  const got = new SecretStore(folder, {}).apiKey();
  return got === "sk-or-kotlin-key-9876"
    ? []
    : [`the stored key reads back as ${JSON.stringify(got)}`];
}

async function main(): Promise<void> {
  const root = resolve(process.argv[2] ?? "kmp/build/reopen");
  if (!existsSync(root)) {
    console.error(`No such directory: ${root}. Run the Gradle tests of kmp/ first.`);
    process.exit(1);
  }
  const folders = readdirSync(root)
    .map((name) => join(root, name))
    .filter((path) => statSync(path).isDirectory() && existsSync(join(path, "expected.json")));
  if (folders.length === 0) {
    console.error(`No folder written by the multiplatform app in ${root}.`);
    process.exit(1);
  }
  let failed = false;
  for (const folder of folders) {
    const problems = checkFolder(folder);
    console.log(`${problems.length === 0 ? "ok  " : "FAIL"} ${folder}`);
    for (const problem of problems) console.log(`     - ${problem}`);
    if (problems.length > 0) failed = true;
  }
  const templates = await checkTemplates(root);
  console.log(`${templates.length === 0 ? "ok  " : "FAIL"} ${join(root, "import-files")}`);
  for (const problem of templates) console.log(`     - ${problem}`);
  const backup = await checkBackup(root);
  console.log(`${backup.length === 0 ? "ok  " : "FAIL"} ${join(root, "backup-files")}`);
  for (const problem of backup) console.log(`     - ${problem}`);
  const key = checkKey(root);
  console.log(`${key.length === 0 ? "ok  " : "FAIL"} ${join(root, "ai-files")}`);
  for (const problem of key) console.log(`     - ${problem}`);
  process.exit(failed || templates.length > 0 || backup.length > 0 || key.length > 0 ? 1 : 0);
}

if (process.argv[1] && resolve(process.argv[1]) === resolve(new URL(import.meta.url).pathname))
  void main();
