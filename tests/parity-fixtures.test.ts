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
        // A file written by a compressor carries the time it was made or depends on the zlib version, so only its presence is compared.
        result[relative(dir, path)] = /\.xlsx$|^backup\/files\/.*\.zip$|^settings\/ai\//.test(
          relative(dir, path),
        )
          ? "written by a compressor"
          : createHash("sha256").update(readFileSync(path)).digest("hex");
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

  it("covers the channels of the skeleton, the study loop and the practice areas", () => {
    expect(files.sort()).toEqual(
      [
        "assist-improve",
        "errors-list",
        "errors-makeCard",
        "generation-list",
        "image-get",
        "image-stats",
        "image-sweep",
        "items-bulk",
        "items-create",
        "items-list",
        "material-chunks",
        "material-delete",
        "material-list",
        "material-rename",
        "material-search",
        "material-setChunkLabel",
        "material-setSubject",
        "practice-answer",
        "practice-counts",
        "practice-facets",
        "practice-next",
        "practice-openFeedback",
        "practice-pendingCount",
        "practice-releaseAbandoned",
        "practice-releaseBlock",
        "practice-saveSettings",
        "practice-settings",
        "pretest-answer",
        "pretest-history",
        "pretest-start",
        "pretest-summary",
        "review-approve",
        "review-approveAll",
        "review-discard",
        "review-discardApproved",
        "review-edit",
        "review-get",
        "review-list",
        "review-restore",
        "settings-clearKey",
        "settings-get",
        "settings-getCost",
        "settings-save",
        "settings-setConsent",
        "source-resolve",
        "stats-calibration",
        "stats-materials",
        "stats-overview",
        "study-next",
        "study-rate",
        "study-saveSettings",
        "study-today",
        "study-undo",
        "time-activity",
        "time-blur",
        "time-deleteSession",
        "time-getSettings",
        "time-pause",
        "time-resume",
        "time-saveSettings",
        "time-sessions",
        "time-start",
        "time-state",
        "time-stats",
        "time-stop",
        "today-summary",
        "topics-delete",
        "topics-list",
        "topics-merge",
        "topics-rename",
        "workspace-create",
        "workspace-delete",
        "workspace-list",
        "workspace-rename",
      ].map((name) => `${name}.json`),
    );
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

interface Recorded {
  channel: ChannelName;
  ok: boolean;
  output?: unknown;
  error?: { code: string };
  rows?: unknown;
}

/** Every call recorded in a scenario file, wherever it is nested. */
function calls(value: unknown, found: Recorded[] = []): Recorded[] {
  if (Array.isArray(value)) {
    for (const entry of value) calls(entry, found);
  } else if (value !== null && typeof value === "object") {
    const record = value as Record<string, unknown>;
    if (typeof record["channel"] === "string" && "ok" in record)
      found.push(record as unknown as Recorded);
    else for (const entry of Object.values(record)) calls(entry, found);
  }
  return found;
}

describe("assist scenario", () => {
  it("answers with what the output schema accepts, with known error codes, and keeps its 16 steps", () => {
    const steps = calls(read<unknown>("assist", "assist.json"));
    expect(steps.length).toBe(16);
    expect(steps.filter((call) => call.channel === "assist:improve").length).toBe(14);
    for (const call of steps) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("text import scenario", () => {
  it("imports the files, refuses what it cannot read and answers with what the schema accepts", () => {
    const steps = calls(read<unknown>("ingest", "text.json"));
    expect(steps.length).toBe(20);
    expect(steps.filter((call) => call.channel === "material:import").length).toBe(6);
    for (const call of steps) {
      expect(call.ok, call.channel).toBe(true);
      expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(true);
    }
  });
});

describe("analysis scenario", () => {
  it("analyzes and refuses what the schema and the known error codes accept, in 26 steps", () => {
    const steps = calls(read<unknown>("analysis", "analysis.json"));
    expect(steps.length).toBe(26);
    expect(steps.filter((call) => call.channel === "material:analyze").length).toBe(5);
    for (const call of steps) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("generation scenario", () => {
  it("generates cards and questions, answering what the schema and the known error codes accept", () => {
    const steps = calls(read<unknown>("generation", "generation.json"));
    expect(steps.filter((call) => call.channel === "generation:start").length).toBe(13);
    expect(steps.filter((call) => call.channel === "generation:estimate").length).toBe(17);
    for (const call of steps) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("chat scenario", () => {
  it("answers from the material with what the schema and the known error codes accept", () => {
    const steps = calls(read<unknown>("chat", "chat.json"));
    expect(steps.filter((call) => call.channel === "chat:ask").length).toBe(12);
    for (const call of steps) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("selection scenario", () => {
  it("writes drafts from a passage with what the schema and the known error codes accept", () => {
    const steps = calls(read<unknown>("selection", "selection.json"));
    expect(steps.filter((call) => call.channel === "selection:generate").length).toBe(12);
    for (const call of steps) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("update scenario", () => {
  it("announces new versions with what the schema and the known error codes accept", () => {
    const recorded = read<{ steps: unknown[]; opened: string[] }>("update", "update.json");
    expect(recorded.opened.length).toBe(2);
    for (const call of calls(recorded.steps)) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("reader scenario", () => {
  it("answers what the schema accepts for the example PDFs", () => {
    const { steps } = read<{ steps: unknown[] }>("reader", "reader.json");
    const all = calls(steps);
    expect(all.filter((call) => call.channel.startsWith("reader:")).length).toBe(all.length);
    for (const call of all) {
      // The pictures are drawn by another engine, so the fixture keeps only their sizes.
      const drawn = call.channel === "reader:page" || call.channel === "reader:cropRegion";
      if (call.ok && !drawn) {
        const output = call.channel === "reader:savePosition" ? {} : call.output;
        expect(channels[call.channel].output.safeParse(output).success, call.channel).toBe(true);
      } else if (!call.ok) {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("document import scenario", () => {
  it("imports Word and PDF files and answers with what the schema accepts", () => {
    const steps = calls(read<unknown>("documents", "documents.json"));
    expect(steps.filter((call) => call.channel === "material:import").length).toBe(7);
    for (const call of steps) {
      expect(call.ok, call.channel).toBe(true);
      expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(true);
    }
  });
});

describe("web import scenario", () => {
  it("imports web pages, refusing what the schema and the known error codes accept", () => {
    const steps = calls(read<unknown>("web", "web.json"));
    expect(steps.filter((call) => call.channel === "material:importUrl").length).toBe(14);
    for (const call of steps) {
      if (call.ok) {
        expect(channels[call.channel].output.safeParse(call.output).success, call.channel).toBe(
          true,
        );
      } else {
        expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
      }
    }
  });
});

describe("study scenarios", () => {
  const names = ["rate-undo", "queue", "settings", "time", "stats"];
  const studyManifest = read<{
    workspace: { folder: string };
    now: string;
    counts: Record<string, number>;
    migrations: { workspace: string[] };
  }>("db", "study", "manifest.json");

  it("answers with what the output schema of the channel accepts, and with known error codes", () => {
    for (const name of names) {
      for (const call of calls(read<unknown>("study", `${name}.json`))) {
        if (call.ok) {
          expect(
            channels[call.channel].output.safeParse(call.output).success,
            `${name} ${call.channel}`,
          ).toBe(true);
        } else {
          expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
        }
      }
    }
  });

  it("exercises every channel of the study loop", () => {
    const used = new Set(
      names.flatMap((name) =>
        calls(read<unknown>("study", `${name}.json`)).map((call) => call.channel),
      ),
    );
    for (const channel of [
      "study:today",
      "study:next",
      "study:rate",
      "study:undo",
      "study:saveSettings",
      "today:summary",
      "time:state",
      "time:start",
      "time:pause",
      "time:resume",
      "time:stop",
      "time:activity",
      "time:blur",
      "time:getSettings",
      "time:saveSettings",
      "time:stats",
      "time:sessions",
      "time:deleteSession",
      "stats:overview",
      "stats:calibration",
      "stats:materials",
    ] as ChannelName[]) {
      expect(used.has(channel), channel).toBe(true);
    }
  });

  it("refuses what the TypeScript core refuses: unknown items, drafts, questions, limits", () => {
    const codes = (name: string): string[] =>
      calls(read<unknown>("study", `${name}.json`))
        .filter((call) => !call.ok)
        .map((call) => call.error?.code ?? "");
    expect(codes("rate-undo")).toEqual(["ITEM_NOT_FOUND", "VALIDATION_ERROR", "VALIDATION_ERROR"]);
    expect(codes("settings").every((code) => code === "VALIDATION_ERROR")).toBe(true);
    expect(codes("time")).toContain("SESSION_NOT_FOUND");
  });

  it("gives the queue a card in every state and a different count by time zone", () => {
    const today = calls(read<unknown>("study", "queue.json")).filter(
      (call) => call.channel === "study:today",
    );
    const counts = today.map((call) => (call.output as { counts: Record<string, number> }).counts);
    expect(counts.some((entry) => (entry["learning"] ?? 0) > 0)).toBe(true);
    expect(counts.some((entry) => (entry["review"] ?? 0) > 0)).toBe(true);
    expect(new Set(counts.map((entry) => entry["review"])).size).toBeGreaterThan(1);
  });

  it("keeps the hashes and the schema of the study database", () => {
    const manifest = read<{ files: Record<string, string> }>("db", "study", "manifest.json");
    for (const [file, hash] of Object.entries(manifest.files)) {
      const bytes = readFileSync(join(COMMITTED, "db", "study", file));
      expect(createHash("sha256").update(bytes).digest("hex")).toBe(hash);
    }
    const dir = temp();
    const copy = join(dir, "workspace.db");
    copyFileSync(
      join(COMMITTED, "db", "study", "workspaces", studyManifest.workspace.folder, "workspace.db"),
      copy,
    );
    const db = new Database(copy, { readonly: true });
    try {
      const count = (sql: string): number => (db.prepare(sql).get() as { n: number }).n;
      expect(count("SELECT COUNT(*) AS n FROM review_log")).toBe(studyManifest.counts["reviews"]);
      expect(count("SELECT COUNT(*) AS n FROM study_session")).toBe(
        studyManifest.counts["sessions"],
      );
      expect(count("SELECT COUNT(*) AS n FROM attempt")).toBe(studyManifest.counts["attempts"]);
      const applied = db.prepare("SELECT id FROM _migrations ORDER BY id").all() as {
        id: string;
      }[];
      expect(applied.map((row) => row.id)).toEqual(studyManifest.migrations.workspace);
    } finally {
      db.close();
    }
  });
});

describe("practice, pre-test, notebook, topic and workspace scenarios", () => {
  const names = ["practice", "pretest", "notebook", "topics", "workspaces"];
  const manifest = read<{
    workspace: { folder: string };
    counts: Record<string, number>;
    files: Record<string, string>;
  }>("db", "practice", "manifest.json");

  it("answers with what the output schema of the channel accepts, and with known error codes", () => {
    for (const name of names) {
      for (const call of calls(read<unknown>("practice", `${name}.json`))) {
        if (call.ok) {
          expect(
            channels[call.channel].output.safeParse(call.output).success,
            `${name} ${call.channel}`,
          ).toBe(true);
        } else {
          expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
        }
      }
    }
  });

  it("exercises every channel of these areas", () => {
    const used = new Set(
      names.flatMap((name) =>
        calls(read<unknown>("practice", `${name}.json`)).map((call) => call.channel),
      ),
    );
    for (const channel of [
      "practice:next",
      "practice:answer",
      "practice:counts",
      "practice:facets",
      "practice:settings",
      "practice:saveSettings",
      "practice:pendingCount",
      "practice:openFeedback",
      "practice:releaseBlock",
      "practice:releaseAbandoned",
      "pretest:start",
      "pretest:answer",
      "pretest:summary",
      "pretest:history",
      "errors:list",
      "errors:makeCard",
      "topics:list",
      "topics:rename",
      "topics:merge",
      "topics:delete",
      "workspace:list",
      "workspace:create",
      "workspace:rename",
      "workspace:delete",
    ] as ChannelName[]) {
      expect(used.has(channel), channel).toBe(true);
    }
  });

  it("never leaves a random identifier in the files", () => {
    for (const name of names) {
      const text = readFileSync(join(COMMITTED, "practice", `${name}.json`), "utf8");
      const found = text.match(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g);
      for (const id of found ?? []) {
        expect(id.startsWith("00000000-0000-4000-8000-") || id.startsWith("11111111-")).toBe(true);
      }
    }
  });

  it("keeps the hashes and the counts of the practice database", () => {
    for (const [file, hash] of Object.entries(manifest.files)) {
      const bytes = readFileSync(join(COMMITTED, "db", "practice", file));
      expect(createHash("sha256").update(bytes).digest("hex")).toBe(hash);
    }
    const dir = temp();
    const copy = join(dir, "workspace.db");
    copyFileSync(
      join(COMMITTED, "db", "practice", "workspaces", manifest.workspace.folder, "workspace.db"),
      copy,
    );
    const db = new Database(copy, { readonly: true });
    try {
      const count = (sql: string): number => (db.prepare(sql).get() as { n: number }).n;
      expect(count("SELECT COUNT(*) AS n FROM attempt")).toBe(manifest.counts["attempts"]);
      expect(count("SELECT COUNT(*) AS n FROM pretest_attempt")).toBe(
        manifest.counts["pretestAttempts"],
      );
      expect(count("SELECT COUNT(*) AS n FROM topic")).toBe(manifest.counts["topics"]);
    } finally {
      db.close();
    }
  });
});

describe("library scenarios", () => {
  const names = ["materials", "chunks", "labels", "search"];
  const manifest = read<{
    workspace: { folder: string };
    counts: Record<string, number>;
    files: Record<string, string>;
  }>("db", "library", "manifest.json");

  it("answers with what the output schema accepts, and with known error codes", () => {
    for (const name of names) {
      for (const call of calls(read<unknown>("library", `${name}.json`))) {
        if (call.ok) {
          expect(
            channels[call.channel].output.safeParse(call.output).success,
            `${name} ${call.channel}`,
          ).toBe(true);
        } else {
          expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
        }
      }
    }
  });

  it("exercises every channel of the library", () => {
    const used = new Set(
      names.flatMap((name) =>
        calls(read<unknown>("library", `${name}.json`)).map((call) => call.channel),
      ),
    );
    for (const channel of [
      "material:list",
      "material:rename",
      "material:setSubject",
      "material:setChunkLabel",
      "material:delete",
      "material:chunks",
      "material:search",
    ] as ChannelName[]) {
      expect(used.has(channel), channel).toBe(true);
    }
  });

  it("keeps the hashes and the counts of the library database", () => {
    for (const [file, hash] of Object.entries(manifest.files)) {
      const bytes = readFileSync(join(COMMITTED, "db", "library", file));
      expect(createHash("sha256").update(bytes).digest("hex")).toBe(hash);
    }
    const dir = temp();
    const copy = join(dir, "workspace.db");
    copyFileSync(
      join(COMMITTED, "db", "library", "workspaces", manifest.workspace.folder, "workspace.db"),
      copy,
    );
    const db = new Database(copy, { readonly: true });
    try {
      const count = (sql: string): number => (db.prepare(sql).get() as { n: number }).n;
      expect(count("SELECT COUNT(*) AS n FROM material")).toBe(manifest.counts["materials"]);
      expect(count("SELECT COUNT(*) AS n FROM chunk")).toBe(manifest.counts["chunks"]);
    } finally {
      db.close();
    }
  });
});

describe("review scenarios", () => {
  const names = ["reading", "deciding", "editing", "bulk", "authoring", "images", "pictures"];
  const manifest = read<{
    workspace: { folder: string };
    counts: Record<string, number>;
    files: Record<string, string>;
  }>("db", "review", "manifest.json");

  it("answers with what the output schema accepts, and with known error codes", () => {
    for (const name of names) {
      for (const call of calls(read<unknown>("review", `${name}.json`))) {
        if (call.ok) {
          expect(
            channels[call.channel].output.safeParse(call.output).success,
            `${name} ${call.channel}`,
          ).toBe(true);
        } else {
          expect(ERROR_CODES as readonly string[]).toContain(call.error?.code);
        }
      }
    }
  });

  it("exercises every channel of the review", () => {
    const used = new Set(
      names.flatMap((name) =>
        calls(read<unknown>("review", `${name}.json`)).map((call) => call.channel),
      ),
    );
    for (const channel of [
      "review:list",
      "review:get",
      "review:approve",
      "review:discard",
      "review:approveAll",
      "review:edit",
      "review:discardApproved",
      "review:restore",
      "items:bulk",
      "items:create",
      "source:resolve",
      "image:get",
      "image:stats",
      "image:sweep",
    ] as ChannelName[]) {
      expect(used.has(channel), channel).toBe(true);
    }
  });

  it("keeps the hashes and the counts of the review database", () => {
    for (const [file, hash] of Object.entries(manifest.files)) {
      const bytes = readFileSync(join(COMMITTED, "db", "review", file));
      expect(createHash("sha256").update(bytes).digest("hex")).toBe(hash);
    }
    const dir = temp();
    const copy = join(dir, "workspace.db");
    copyFileSync(
      join(COMMITTED, "db", "review", "workspaces", manifest.workspace.folder, "workspace.db"),
      copy,
    );
    const db = new Database(copy, { readonly: true });
    try {
      const count = (sql: string): number => (db.prepare(sql).get() as { n: number }).n;
      expect(count("SELECT COUNT(*) AS n FROM item")).toBe(manifest.counts["items"]);
      expect(count("SELECT COUNT(*) AS n FROM generation_run")).toBe(manifest.counts["runs"]);
    } finally {
      db.close();
    }
  });
});
