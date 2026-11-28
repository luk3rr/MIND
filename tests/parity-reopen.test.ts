/*
 * Filename: parity-reopen.test.ts
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { cpSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { checkFolder } from "../scripts/parity/reopen.js";

const ROOT = join(import.meta.dirname, "..");
const SAMPLE = join(ROOT, "fixtures", "parity", "db", "sample");
const AT = "2026-03-10T15:00:00.000Z";

const EXPECTED = {
  workspaceFolder: "sample",
  cardState: [{ itemId: 3, fsrsJson: "{}", due: AT, state: 1, reps: 1, lapses: 0 }],
  reviewLog: [{ itemId: 3, rating: 3, reviewedAt: AT, durationMs: 4200, day: "2026-03-10" }],
};

describe("reopen script", () => {
  let dir = "";

  /** A copy of the sample with what the multiplatform app would have written for item 3. */
  function writeLikeTheApp(): void {
    const db = new Database(join(dir, "workspaces", "sample", "workspace.db"));
    db.pragma("foreign_keys = ON");
    db.prepare(
      "INSERT INTO card_state (item_id, fsrs_json, due, state, reps, lapses, updated_at) VALUES (3, '{}', ?, 1, 1, 0, ?)",
    ).run(AT, AT);
    db.prepare(
      "INSERT INTO review_log (item_id, rating, reviewed_at, previous_state_json, duration_ms, day) VALUES (3, 3, ?, NULL, 4200, '2026-03-10')",
    ).run(AT);
    db.close();
  }

  function expect_(value: unknown): void {
    writeFileSync(join(dir, "expected.json"), JSON.stringify(value));
  }

  beforeEach(() => {
    dir = mkdtempSync(join(tmpdir(), "mind-reopen-"));
    cpSync(SAMPLE, dir, { recursive: true });
  });
  afterEach(() => rmSync(dir, { recursive: true, force: true }));

  it("accepts a folder that holds what the app wrote", () => {
    writeLikeTheApp();
    expect_(EXPECTED);
    expect(checkFolder(dir)).toEqual([]);
  });

  it("reports a card state that was not written", () => {
    expect_(EXPECTED);
    expect(checkFolder(dir)).toEqual([
      "card_state of item 3 is missing",
      "review_log line of item 3 differs or is missing",
    ]);
  });

  it("reports a value that differs from what the app says it wrote", () => {
    writeLikeTheApp();
    expect_({
      ...EXPECTED,
      cardState: [{ ...EXPECTED.cardState[0], reps: 7 }],
    });
    expect(checkFolder(dir)).toEqual(["card_state of item 3 differs from what was written"]);
  });

  it("reports a review line that points to no item", () => {
    writeLikeTheApp();
    const db = new Database(join(dir, "workspaces", "sample", "workspace.db"));
    db.pragma("foreign_keys = OFF");
    db.prepare(
      "INSERT INTO review_log (item_id, rating, reviewed_at, previous_state_json, duration_ms, day) VALUES (999, 3, ?, NULL, NULL, '2026-03-10')",
    ).run(AT);
    db.close();
    expect_(EXPECTED);
    expect(checkFolder(dir)).toEqual(["workspace.db has 1 broken foreign key(s)"]);
  });
});
