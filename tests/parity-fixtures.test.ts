/*
 * Filename: parity-fixtures.test.ts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { createHash } from "node:crypto";
import {
  copyFileSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  readdirSync,
  rmSync,
  statSync,
} from "node:fs";
import { tmpdir } from "node:os";
import { join, relative } from "node:path";
import Database from "better-sqlite3";
import { afterAll, describe, expect, it } from "vitest";
import { generateParityFixtures } from "../scripts/make-parity-fixtures";
import { ERROR_CODES, channels } from "../src/core/contracts/index";
import type { ChannelName } from "../src/core/contracts/index";
import { openWorkspaceDatabase } from "../src/core/db/databases";
import { appMigrations, workspaceMigrations } from "../src/core/db/migrations";
import { Rating, Scheduler } from "../src/core/study/scheduler";
import type { CardSchedule } from "../src/core/study/scheduler";

const ROOT = join(import.meta.dirname, "..");
const COMMITTED = join(ROOT, "fixtures", "parity");
const scratch: string[] = [];

afterAll(() => {
  for (const dir of scratch) rmSync(dir, { recursive: true, force: true });
});

function temp(): string {
  const dir = mkdtempSync(join(tmpdir(), "mind-parity-test-"));
  scratch.push(dir);
  return dir;
}

function read<T>(...path: string[]): T {
  return JSON.parse(readFileSync(join(COMMITTED, ...path), "utf8")) as T;
}

/** Hash of every generated file (the ones in subfolders), keyed by its path in the folder. */
function hashes(dir: string): Record<string, string> {
  const result: Record<string, string> = {};
  const walk = (current: string): void => {
    for (const entry of readdirSync(current)) {
      const path = join(current, entry);
      if (statSync(path).isDirectory()) walk(path);
      else if (relative(dir, path).includes("/") && !/-(shm|wal)$/.test(path)) {
        result[relative(dir, path)] = createHash("sha256").update(readFileSync(path)).digest("hex");
      }
    }
  };
  walk(dir);
  return result;
}

describe("generation", () => {
  it("is deterministic and matches the committed fixtures", async () => {
    const first = temp();
    const second = temp();
    await generateParityFixtures(first, ROOT);
    await generateParityFixtures(second, ROOT);
    expect(hashes(second)).toEqual(hashes(first));
    expect(hashes(first)).toEqual(hashes(COMMITTED));
  }, 60_000);
});

interface Vector {
  id: string;
  params: string;
  now: string;
  before: CardSchedule | null;
  rating: number;
  after: CardSchedule;
  previews: Record<string, number>;
}

interface Vectors {
  tsFsrsVersion: string;
  params: Record<
    string,
    {
      desiredRetention: number;
      enableFuzz: boolean;
      options: ConstructorParameters<typeof Scheduler>[2];
    }
  >;
  cases: Vector[];
}

describe("FSRS vectors", () => {
  const vectors = read<Vectors>("fsrs", "vectors.json");

  it("covers the four ratings, every parameter set and a date with milliseconds", () => {
    expect(vectors.cases.length).toBeGreaterThanOrEqual(25);
    expect(new Set(vectors.cases.map((entry) => entry.rating))).toEqual(new Set([1, 2, 3, 4]));
    expect(new Set(vectors.cases.map((entry) => entry.params))).toEqual(
      new Set(Object.keys(vectors.params)),
    );
    expect(
      vectors.cases.some((entry) => /\.\d{3}Z$/.test(entry.now) && !entry.now.endsWith(".000Z")),
    ).toBe(true);
    // Only the `fuzz-default` set turns the (deterministic) fuzz on, like the app does.
    expect(
      Object.entries(vectors.params)
        .filter(([, set]) => set.enableFuzz)
        .map(([name]) => name),
    ).toEqual(["fuzz-default"]);
  });

  it.each(vectors.cases.map((entry) => [entry.id, entry] as const))(
    "%s reproduces with the current scheduler",
    (_id, entry) => {
      const set = vectors.params[entry.params];
      if (!set) throw new Error("unknown parameter set");
      const scheduler = new Scheduler(set.desiredRetention, set.enableFuzz, set.options);
      const now = new Date(entry.now);
      expect(scheduler.review(entry.before, entry.rating as Rating, now)).toEqual(entry.after);
      const preview = scheduler.preview(entry.before, now);
      expect({
        "1": preview[Rating.AGAIN],
        "2": preview[Rating.HARD],
        "3": preview[Rating.GOOD],
        "4": preview[Rating.EASY],
      }).toEqual(entry.previews);
    },
  );
});

describe("migrations and the sample workspace", () => {
  const known = read<{ app: string[]; workspace: string[] }>("migrations", "known.json");
  const manifest = read<{
    counts: Record<string, number>;
    files: Record<string, string>;
    migrations: { app: string[]; workspace: string[] };
    workspace: { folder: string };
  }>("db", "sample", "manifest.json");

  it("lists the migrations of the folders", () => {
    expect(known.app).toEqual(appMigrations.map((migration) => migration.id));
    expect(known.workspace).toEqual(workspaceMigrations.map((migration) => migration.id));
    expect(manifest.migrations).toEqual(known);
    const onDisk = readdirSync(join(ROOT, "src", "core", "db", "migrations", "workspace")).filter(
      (name) => name.endsWith(".sql"),
    );
    expect(known.workspace).toEqual(onDisk.sort());
  });

  it("keeps the hashes of the database files", () => {
    for (const [file, hash] of Object.entries(manifest.files)) {
      const bytes = readFileSync(join(COMMITTED, "db", "sample", file));
      expect(createHash("sha256").update(bytes).digest("hex")).toBe(hash);
    }
  });

  it("has the schema the real migrations create and the counts of the manifest", () => {
    const dir = temp();
    mkdirSync(join(dir, "sample"));
    const copy = join(dir, "sample", "workspace.db");
    copyFileSync(
      join(COMMITTED, "db", "sample", "workspaces", manifest.workspace.folder, "workspace.db"),
      copy,
    );
    const fresh = openWorkspaceDatabase(join(dir, "fresh.db"));
    const schemaOf = (db: Database.Database): unknown =>
      db
        .prepare(
          "SELECT type, name, sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY type, name",
        )
        .all();
    const sample = new Database(copy, { readonly: true });
    try {
      expect(schemaOf(sample)).toEqual(schemaOf(fresh.sqlite));
      const items = sample.prepare("SELECT COUNT(*) AS n FROM item").get() as { n: number };
      expect(items.n).toBe(manifest.counts["items"]);
      const applied = sample.prepare("SELECT id FROM _migrations ORDER BY id").all() as {
        id: string;
      }[];
      expect(applied.map((row) => row.id)).toEqual(known.workspace);
      const hits = sample
        .prepare("SELECT COUNT(*) AS n FROM chunk_fts WHERE chunk_fts MATCH 'photosynthesis'")
        .get() as { n: number };
      expect(hits.n).toBe(1);
    } finally {
      sample.close();
      fresh.close();
    }
  });
});

interface Side {
  valid: { id: string; payload: unknown }[];
  invalid: { id: string; payload: unknown; code: string }[];
}

describe("contract fixtures", () => {
  const files = readdirSync(join(COMMITTED, "contract")).filter((name) => name !== "errors.json");

  it("covers the channels of the skeleton", () => {
    expect(files.sort()).toEqual(["items-list.json", "study-next.json", "workspace-list.json"]);
  });

  it.each(files)("%s: valid payloads pass and invalid ones are refused", (file) => {
    const fixture = read<{ channel: ChannelName; input: Side; output: Side }>("contract", file);
    for (const side of ["input", "output"] as const) {
      const schema = channels[fixture.channel][side];
      for (const entry of fixture[side].valid) {
        expect(schema.safeParse(entry.payload).success, `${side} ${entry.id}`).toBe(true);
      }
      for (const entry of fixture[side].invalid) {
        expect(schema.safeParse(entry.payload).success, `${side} ${entry.id}`).toBe(false);
        expect(entry.code).toBe("VALIDATION_ERROR");
      }
    }
  });

  it("lists every error code", () => {
    const errors = read<{ codes: string[] }>("contract", "errors.json");
    expect(errors.codes).toEqual([...ERROR_CODES]);
    expect(errors.codes).toHaveLength(31);
  });
});

describe("channel catalog", () => {
  const catalog = read<{
    channels: { name: string; destination: string }[];
    events: { name: string; destination: string }[];
  }>("catalog", "channels.json");

  it("sends every channel and event to an intent", () => {
    expect(catalog.channels).toHaveLength(115);
    expect(catalog.events).toHaveLength(5);
    const byDestination: Record<string, number> = {};
    for (const entry of catalog.channels) {
      byDestination[entry.destination] = (byDestination[entry.destination] ?? 0) + 1;
    }
    expect(byDestination).toEqual({ R4: 49, R5: 8, R6: 50, R7: 3, R8: 5 });
  });
});
