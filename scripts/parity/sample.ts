/*
 * Filename: sample.ts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { createHash } from "node:crypto";
import { cpSync, mkdirSync, mkdtempSync, readFileSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { createCore } from "../../src/core/core.js";
import { appMigrations, workspaceMigrations } from "../../src/core/db/migrations.js";
import {
  cardState,
  chunk,
  generationRun,
  item,
  material,
  topic,
} from "../../src/core/db/workspace-schema.js";
import { scriptedCardProvider } from "../../src/core/llm/scripted.js";
import type { Rating } from "../../src/core/study/scheduler.js";
import { Scheduler } from "../../src/core/study/scheduler.js";
import { createHandlers } from "../../src/main/ipc/handlers.js";
import { createRouter } from "../../src/main/ipc/router.js";

/** Every timestamp of the sample is fixed, so two generations produce the same files. */
const STAMP = "2026-03-10T15:00:00.000Z";
const FOLDER = "sample";

interface ItemSeed {
  kind: "card" | "question";
  subtype: string;
  payload: Record<string, unknown>;
  status: string;
  topic: string;
  quote: string;
  page: number;
  /** The ratings the card already received, applied in order from the review time. */
  reviews?: number[];
}

/** Invented content only: nothing here comes from a real person or workspace. */
const SEEDS: ItemSeed[] = [
  {
    kind: "card",
    subtype: "qa",
    payload: {
      front: "What is **photosynthesis**?",
      back: "The process that turns light into chemical energy: $6CO_2 + 6H_2O \\to C_6H_{12}O_6 + 6O_2$.",
    },
    status: "approved",
    topic: "Biology",
    quote: "Photosynthesis converts light energy into chemical energy.",
    page: 1,
    reviews: [3],
  },
  {
    kind: "card",
    subtype: "qa",
    payload: {
      front: "List the stages of cellular respiration.",
      back: "1. Glycolysis\n2. Krebs cycle\n3. Oxidative phosphorylation\n\n```text\nglucose -> pyruvate -> ATP\n```",
    },
    status: "approved",
    topic: "Biology",
    quote: "Cellular respiration releases the energy stored in glucose.",
    page: 2,
    reviews: [3, 3],
  },
  {
    kind: "card",
    subtype: "qa",
    payload: {
      front: "State the mass-energy relation.",
      back: "$$E = mc^2$$ where $c$ is the speed of light.",
    },
    status: "approved",
    topic: "Physics",
    quote: "The mass-energy relation links energy and mass.",
    page: 3,
  },
  {
    kind: "card",
    subtype: "qa",
    payload: { front: "What does ATP stand for?", back: "Adenosine triphosphate." },
    status: "approved",
    topic: "Biology",
    quote: "ATP is the energy currency of the cell.",
    page: 2,
    reviews: [1],
  },
  {
    kind: "question",
    subtype: "multiple_choice",
    payload: {
      statement: "Where does the Calvin cycle take place?",
      options: [
        { key: "A", text: "Mitochondria", why: "Respiration happens there." },
        { key: "B", text: "Chloroplast stroma", why: "Correct: carbon is fixed here." },
        { key: "C", text: "Nucleus", why: "It stores DNA." },
        { key: "D", text: "Ribosome", why: "It builds proteins." },
      ],
      answer: "B",
      explanation: "The Calvin cycle fixes carbon dioxide in the stroma of the chloroplast.",
    },
    status: "approved",
    topic: "Biology",
    quote: "The Calvin cycle fixes carbon dioxide.",
    page: 3,
  },
  {
    kind: "question",
    subtype: "certo_errado",
    payload: {
      statement: "Energy can be created from nothing.",
      options: [],
      answer: "E",
      explanation: "Energy is conserved.",
    },
    status: "approved",
    topic: "Physics",
    quote: "Energy is conserved.",
    page: 3,
  },
  {
    kind: "card",
    subtype: "qa",
    payload: { front: "A draft card", back: "Not approved yet." },
    status: "draft",
    topic: "Biology",
    quote: "A draft.",
    page: 1,
  },
  {
    kind: "card",
    subtype: "qa",
    payload: { front: "A discarded card", back: "Thrown away." },
    status: "discarded",
    topic: "Physics",
    quote: "A discarded one.",
    page: 1,
  },
];

const CHUNKS = [
  "Photosynthesis converts light energy into chemical energy inside the chloroplasts of plants.",
  "Cellular respiration releases the energy stored in glucose within the mitochondria.",
  "The Calvin cycle fixes carbon dioxide into sugars using ATP and NADPH made earlier.",
];

export interface Sample {
  /** What the real handlers answer for the sample, used as golden outputs. */
  golden: {
    workspaceList: unknown;
    itemsList: unknown;
    studyNext: Record<string, unknown>;
  };
  manifest: Record<string, unknown>;
}

function sha256(path: string): string {
  return createHash("sha256").update(readFileSync(path)).digest("hex");
}

/** Copies a database without its history: fixed migration times, one compact WAL-mode file. */
export function finalize(
  source: string,
  target: string,
  fix: (db: Database.Database) => void,
): void {
  const db = new Database(source);
  try {
    db.exec(`UPDATE _migrations SET applied_at = '${STAMP}'`);
    fix(db);
    db.exec(`VACUUM INTO '${target}'`);
  } finally {
    db.close();
  }
  const copy = new Database(target);
  try {
    copy.pragma("journal_mode = WAL");
  } finally {
    copy.close();
  }
}

function count(db: Database.Database, sql: string): number {
  return (db.prepare(sql).get() as { n: number }).n;
}

/** Builds a workspace with the real core, answers a few channels and writes the two databases. */
export async function buildSample(
  outDir: string,
  options: { extraItems?: number } = {},
): Promise<Sample> {
  const dataDir = mkdtempSync(join(tmpdir(), "mind-parity-"));
  const clock = { now: () => new Date(STAMP) };
  const core = createCore({
    dataDir,
    env: {},
    provider: scriptedCardProvider(),
    clock,
    tzOffset: () => 0,
  });
  let closed = false;
  const close = async (): Promise<void> => {
    if (closed) return;
    closed = true;
    await core.close();
  };
  try {
    const workspaceId = core.registry.create("Sample workspace").id;
    const { connection } = core.registry.open(workspaceId);
    const db = connection.db;
    const materialId = db
      .insert(material)
      .values({
        title: "Sample notes",
        kind: "text",
        filename: "notes.md",
        storedPath: join("files", "notes.md"),
        status: "indexed",
        createdAt: STAMP,
      })
      .returning({ id: material.id })
      .get().id;
    const chunkIds = CHUNKS.map(
      (text, ordinal) =>
        db
          .insert(chunk)
          .values({ materialId, ordinal, page: ordinal + 1, section: null, text })
          .returning({ id: chunk.id })
          .get().id,
    );
    const topicIds = new Map<string, number>();
    for (const name of ["Biology", "Physics"]) {
      topicIds.set(name, db.insert(topic).values({ name }).returning({ id: topic.id }).get().id);
    }
    const runId = db
      .insert(generationRun)
      .values({
        kind: "card",
        subtype: "qa",
        model: "-",
        requested: 0,
        status: "done",
        createdAt: STAMP,
      })
      .returning({ id: generationRun.id })
      .get().id;
    const scheduler = new Scheduler(0.9, false);
    for (const seed of SEEDS) {
      const itemId = db
        .insert(item)
        .values({
          runId,
          kind: seed.kind,
          subtype: seed.subtype,
          payloadJson: JSON.stringify(seed.payload),
          status: seed.status,
          topicId: topicIds.get(seed.topic) ?? null,
          chunkId: chunkIds[seed.page - 1] ?? null,
          sourceTitle: "Sample notes",
          sourcePage: seed.page,
          quote: seed.quote,
          origin: "generated",
          createdAt: STAMP,
          approvedAt: seed.status === "approved" ? STAMP : null,
        })
        .returning({ id: item.id })
        .get().id;
      if (seed.reviews && seed.reviews.length > 0) {
        let schedule = null as ReturnType<Scheduler["review"]> | null;
        let when = new Date(STAMP);
        for (const rating of seed.reviews) {
          schedule = scheduler.review(schedule, rating as Rating, when);
          when = new Date(Date.parse(schedule.due));
        }
        if (schedule) {
          db.insert(cardState)
            .values({ itemId, ...schedule, updatedAt: STAMP })
            .run();
        }
      }
    }

    const extra = options.extraItems ?? 0;
    if (extra > 0) {
      const topicId = topicIds.get("Biology") ?? null;
      connection.sqlite.transaction(() => {
        for (let number = 1; number <= extra; number += 1) {
          db.insert(item)
            .values({
              runId,
              kind: "card",
              subtype: "qa",
              payloadJson: JSON.stringify({
                front: `Generated card ${number}`,
                back: `Generated answer ${number} with $x_{${number}}$`,
              }),
              status: "approved",
              topicId,
              chunkId: chunkIds[number % chunkIds.length] ?? null,
              sourceTitle: "Sample notes",
              sourcePage: (number % 3) + 1,
              quote: "Generated.",
              origin: "generated",
              createdAt: STAMP,
              approvedAt: STAMP,
            })
            .run();
        }
      })();
    }

    const dispatch = createRouter(
      createHandlers(core, { lastRoute: null }, { pickFiles: () => Promise.resolve([]) }),
      { error: () => undefined },
    );
    const answer = async (channel: string, payload: unknown): Promise<unknown> => {
      const result = await dispatch(channel, payload);
      if (!result.ok) throw new Error(`${channel} failed: ${result.error.code}`);
      return result.data;
    };
    const golden = {
      workspaceList: await answer("workspace:list", {}),
      itemsList: await answer("items:list", { workspaceId }),
      studyNext: {} as Record<string, unknown>,
    };
    for (const itemId of [1, 2, 3, 4]) {
      golden.studyNext[String(itemId)] = await answer("study:next", { workspaceId, itemId });
    }
    await close();

    const registry = new Database(join(dataDir, "app.db"), { readonly: true });
    const folder = (registry.prepare("SELECT folder FROM workspace").get() as { folder: string })
      .folder;
    registry.close();
    const stage = mkdtempSync(join(tmpdir(), "mind-parity-out-"));
    const workspaceDb = join(stage, "workspaces", FOLDER, "workspace.db");
    mkdirSync(join(stage, "workspaces", FOLDER), { recursive: true });
    finalize(join(dataDir, "workspaces", folder, "workspace.db"), workspaceDb, () => undefined);
    finalize(join(dataDir, "app.db"), join(stage, "app.db"), (appDb) =>
      appDb.exec(`UPDATE workspace SET folder = '${FOLDER}'`),
    );

    const check = new Database(workspaceDb, { readonly: true });
    const counts = {
      items: count(check, "SELECT COUNT(*) AS n FROM item"),
      cards: count(check, "SELECT COUNT(*) AS n FROM item WHERE kind = 'card'"),
      questions: count(check, "SELECT COUNT(*) AS n FROM item WHERE kind = 'question'"),
      approved: count(check, "SELECT COUNT(*) AS n FROM item WHERE status = 'approved'"),
      topics: count(check, "SELECT COUNT(*) AS n FROM topic"),
      chunks: count(check, "SELECT COUNT(*) AS n FROM chunk"),
      cardStates: count(check, "SELECT COUNT(*) AS n FROM card_state"),
    };
    check.close();
    for (const leftover of ["workspace.db-wal", "workspace.db-shm"]) {
      rmSync(join(stage, "workspaces", FOLDER, leftover), { force: true });
    }

    const target = join(outDir, "db", "sample");
    rmSync(target, { recursive: true, force: true });
    mkdirSync(join(outDir, "db"), { recursive: true });
    cpSync(stage, target, { recursive: true });
    rmSync(stage, { recursive: true, force: true });
    rmSync(dataDir, { recursive: true, force: true });
    return {
      golden,
      manifest: {
        workspace: { id: workspaceId, name: "Sample workspace", folder: FOLDER },
        migrations: {
          app: appMigrations.map((migration) => migration.id),
          workspace: workspaceMigrations.map((migration) => migration.id),
        },
        counts,
        files: {
          "app.db": sha256(join(target, "app.db")),
          [`workspaces/${FOLDER}/workspace.db`]: sha256(
            join(target, "workspaces", FOLDER, "workspace.db"),
          ),
        },
      },
    };
  } finally {
    await close();
  }
}
