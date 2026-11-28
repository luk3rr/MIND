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

import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import { join, resolve } from "node:path";
import { asc } from "drizzle-orm";
import { openAppDatabase, openWorkspaceDatabase } from "../../src/core/db/databases.js";
import { cardState, reviewLog } from "../../src/core/db/workspace-schema.js";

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
  } finally {
    workspace.close();
  }
  return problems;
}

function main(): void {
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
  process.exit(failed ? 1 : 0);
}

if (process.argv[1] && resolve(process.argv[1]) === resolve(new URL(import.meta.url).pathname))
  main();
