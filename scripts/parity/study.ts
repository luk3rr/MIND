/*
 * Filename: study.ts
 * Created on: November 30, 2026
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
  attempt,
  chunk,
  generationRun,
  item,
  material,
  topic,
} from "../../src/core/db/workspace-schema.js";
import { scriptedCardProvider } from "../../src/core/llm/scripted.js";
import { studyDay } from "../../src/core/study/scheduler.js";
import { createHandlers } from "../../src/main/ipc/handlers.js";
import { createRouter } from "../../src/main/ipc/router.js";
import { finalize } from "./sample.js";

/** The clock of the scenarios, and the clock the history of the study workspace ends on. */
export const STUDY_NOW = "2026-03-10T15:00:00.000Z";
export const FOLDER = "study";
export const MINUTE = 60_000;
export const DAY = 86_400_000;
const HISTORY_DAYS = 39;
/** How often an answer is right at each confidence level (guess, think so, certain). */
const CONFIDENCE_ACCURACY = [0.35, 0.65, 0.85];
const HISTORY_START = Date.parse("2026-01-30T10:00:00.000Z");

/** A deterministic pseudo random generator, so the history of the workspace never changes. */
function generator(seed: number): () => number {
  let state = seed;
  return () => {
    state = (state * 1_664_525 + 1_013_904_223) % 4_294_967_296;
    return state / 4_294_967_296;
  };
}

export interface Clock {
  ms: number;
  /** Minutes the local clock is behind UTC. */
  tz: number;
}

type Answer = { ok: true; data: unknown } | { ok: false; code: string; message: string };

export interface Session {
  core: ReturnType<typeof createCore>;
  folder: string;
  clock: Clock;
  call(channel: string, input: Record<string, unknown>): Promise<Answer>;
  /** The files the dialog of `material:import` hands over next. */
  picked: string[];
  close(): Promise<void>;
  dataDir: string;
}

/** Changes the scripted model of a session before the core is made. */
/** How a scenario answers when the app downloads a page. */
export type PageFetch = (url: string) => Promise<Response>;

export type Configure = (provider: ReturnType<typeof scriptedCardProvider>) => void;

/** The version a scenario installs, what answers in place of GitHub and the pages it opens. */
export interface UpdateSetup {
  appVersion: string;
  fetch: (url: string, init: RequestInit) => Promise<Response>;
  opened: string[];
}

/** The real core and IPC handlers over a data folder, with a clock and a time zone the caller moves. */
export function openSession(
  dataDir: string,
  clock: Clock,
  folder: string = FOLDER,
  configure?: Configure,
  pageFetch?: PageFetch,
  update?: UpdateSetup,
): Session {
  const provider = scriptedCardProvider();
  configure?.(provider);
  const core = createCore({
    dataDir,
    env: {},
    provider,
    ...(pageFetch ? { pageFetch } : {}),
    ...(update ? { appVersion: update.appVersion, updateFetch: update.fetch } : {}),
    clock: { now: () => new Date(clock.ms) },
    tzOffset: () => clock.tz,
  });
  const picked: string[] = [];
  const dispatch = createRouter(
    createHandlers(
      core,
      { lastRoute: null },
      {
        pickFiles: () => Promise.resolve([...picked]),
        ...(update
          ? {
              openExternal: (url: string) => {
                update.opened.push(url);
                return Promise.resolve();
              },
            }
          : {}),
      },
    ),
    { error: () => undefined },
  );
  return {
    picked,
    core,
    folder,
    clock,
    dataDir,
    call: async (channel, input) => {
      const result = await dispatch(channel, input);
      return result.ok
        ? { ok: true, data: result.data }
        : { ok: false, code: result.error.code, message: result.error.message };
    },
    close: () => core.close(),
  };
}

export async function ok(
  session: Session,
  channel: string,
  input: Record<string, unknown>,
): Promise<unknown> {
  const answer = await session.call(channel, input);
  if (!answer.ok) throw new Error(`${channel} failed: ${answer.code} ${answer.message}`);
  return answer.data;
}

const CARD_TEXT = [
  ["What is the powerhouse of the cell?", "The **mitochondrion**."],
  ["Define osmosis.", "Water moving through a membrane toward the higher solute concentration."],
  ["What does $\\Delta G < 0$ mean?", "The reaction is spontaneous."],
  ["Name the first law of thermodynamics.", "Energy is conserved: $\\Delta U = Q - W$."],
];

/** Everything the seed puts in the workspace, so the scenarios can name ids without guessing. */
interface Seeded {
  workspaceId: number;
  materials: { id: number; title: string }[];
  topics: { id: number; name: string }[];
}

/**
 * Builds the workspace the queue, time and statistics scenarios run on: invented cards in two materials and two
 * topics, forty days of reviews and study time made with the real handlers, and answers with a confidence.
 */
async function seed(dataDir: string): Promise<Seeded> {
  const clock: Clock = { ms: HISTORY_START, tz: 0 };
  const session = openSession(dataDir, clock);
  const core = session.core;
  const rand = generator(20_260_310);
  try {
    const workspaceId = core.registry.create("Study workspace").id;
    const { connection } = core.registry.open(workspaceId);
    const db = connection.db;
    const stamp = new Date(HISTORY_START).toISOString();
    const materials = ["Biology notes", "Physics notes"].map((title) => ({
      id: db
        .insert(material)
        .values({
          title,
          kind: "text",
          filename: `${title}.md`,
          storedPath: join("files", `${title}.md`),
          status: "indexed",
          createdAt: stamp,
        })
        .returning({ id: material.id })
        .get().id,
      title,
    }));
    const topics = ["Biology", "Physics"].map((name) => ({
      id: db.insert(topic).values({ name }).returning({ id: topic.id }).get().id,
      name,
    }));
    const runs = materials.map(
      (entry) =>
        db
          .insert(generationRun)
          .values({
            materialId: entry.id,
            kind: "card",
            subtype: "qa",
            model: "-",
            requested: 0,
            status: "done",
            createdAt: stamp,
          })
          .returning({ id: generationRun.id })
          .get().id,
    );
    const chunks = materials.map(
      (entry, index) =>
        db
          .insert(chunk)
          .values({
            materialId: entry.id,
            ordinal: 0,
            page: 1,
            section: null,
            text: `Text ${index}`,
          })
          .returning({ id: chunk.id })
          .get().id,
    );
    const addItem = (
      side: 0 | 1,
      kind: "card" | "question",
      payload: unknown,
      status: string,
      at: string,
    ): number =>
      db
        .insert(item)
        .values({
          runId: runs[side] as number,
          kind,
          subtype: kind === "card" ? "qa" : "multiple_choice",
          payloadJson: JSON.stringify(payload),
          status,
          topicId: topics[side]?.id ?? null,
          chunkId: chunks[side] ?? null,
          sourceTitle: materials[side]?.title ?? "",
          sourcePage: 1,
          quote: "Invented.",
          origin: "generated",
          createdAt: at,
          approvedAt: status === "approved" ? at : null,
        })
        .returning({ id: item.id })
        .get().id;

    for (let number = 1; number <= 36; number += 1) {
      const side = number <= 18 ? 0 : 1;
      const text = CARD_TEXT[number % CARD_TEXT.length] as string[];
      addItem(side, "card", { front: `${text[0]} (${number})`, back: text[1] }, "approved", stamp);
    }
    const questionIds = [0, 1, 0, 1].map((side, index) =>
      addItem(
        side as 0 | 1,
        "question",
        {
          statement: `Question ${index + 1}?`,
          options: [
            { key: "A", text: "One", why: "No." },
            { key: "B", text: "Two", why: "Yes." },
          ],
          answer: "B",
          explanation: "Because.",
        },
        "approved",
        stamp,
      ),
    );
    addItem(0, "card", { front: "A draft", back: "Not approved." }, "draft", stamp);
    addItem(1, "card", { front: "A discarded card", back: "Not wanted." }, "discarded", stamp);

    // Forty days of study with the real handlers: reviews with a mix of ratings, and time sessions.
    for (let day = 0; day <= HISTORY_DAYS; day += 1) {
      clock.ms = HISTORY_START + day * DAY;
      const reviews = 5 + (day % 6);
      for (let done = 0; done < reviews; done += 1) {
        const next = (await ok(session, "study:next", { workspaceId })) as {
          card: { itemId: number } | null;
        };
        if (!next.card) break;
        const roll = rand();
        const rating = roll < 0.1 ? 1 : roll < 0.25 ? 2 : roll < 0.8 ? 3 : 4;
        await ok(session, "study:rate", {
          workspaceId,
          itemId: next.card.itemId,
          rating,
          durationMs: 3000 + Math.floor(rand() * 9000),
        });
        clock.ms += (1 + Math.floor(rand() * 2)) * MINUTE;
      }
      if (day % 3 !== 2) {
        clock.ms = HISTORY_START + day * DAY + 2 * 3_600_000;
        await ok(session, "time:start", { workspaceId, topicId: topics[day % 2]?.id as number });
        clock.ms += (20 + Math.floor(rand() * 30)) * MINUTE;
        await ok(session, "time:stop", { workspaceId });
      }
      if (day % 4 === 1) {
        clock.ms = HISTORY_START + day * DAY + 5 * 3_600_000;
        for (let tick = 0; tick < 3; tick += 1) {
          await ok(session, "time:activity", { workspaceId, source: "cards" });
          clock.ms += 3 * MINUTE;
        }
        clock.ms += 20 * MINUTE;
        await ok(session, "time:state", { workspaceId });
      }
      for (const itemId of questionIds) {
        if (rand() < 0.5) continue;
        const confidence = 1 + Math.floor(rand() * 3);
        const correct = rand() < (CONFIDENCE_ACCURACY[confidence - 1] as number);
        const answeredAt = new Date(HISTORY_START + day * DAY + 6 * 3_600_000).toISOString();
        db.insert(attempt)
          .values({
            itemId,
            answer: correct ? "B" : "A",
            correct,
            seconds: 5 + Math.floor(rand() * 20),
            answeredAt,
            day: studyDay(new Date(answeredAt), () => 0),
            confidence,
            releaseAt: answeredAt,
            seenAt: answeredAt,
          })
          .run();
      }
    }
    // Some unseen cards, approved just before the end of the history, and a feedback that is not seen yet.
    clock.ms = Date.parse(STUDY_NOW) - 2 * DAY;
    const addedAt = new Date(clock.ms).toISOString();
    for (let number = 1; number <= 30; number += 1) {
      addItem(
        number % 2 === 0 ? 0 : 1,
        "card",
        { front: `Fresh card ${number}`, back: "New." },
        "approved",
        addedAt,
      );
    }
    db.insert(attempt)
      .values({
        itemId: questionIds[0] as number,
        answer: "A",
        correct: false,
        seconds: 12,
        answeredAt: addedAt,
        day: studyDay(new Date(addedAt), () => 0),
        confidence: 3,
        releaseAt: addedAt,
        seenAt: null,
      })
      .run();
    // The end of the history leaves the queue with something in every state: cards forgotten in the last hours
    // (relearning, due), cards due earlier today and later today, and a new card still in its learning step.
    const reviewIds = (
      connection.sqlite
        .prepare("SELECT item_id AS id FROM card_state WHERE state = 2 ORDER BY item_id")
        .all() as { id: number }[]
    ).map((row) => row.id);
    clock.ms = Date.parse(STUDY_NOW) - 120 * MINUTE;
    for (const itemId of reviewIds.slice(0, 3)) {
      await ok(session, "study:rate", { workspaceId, itemId, rating: 1 });
      clock.ms += MINUTE;
    }
    const setDue = connection.sqlite.prepare("UPDATE card_state SET due = ? WHERE item_id = ?");
    for (const itemId of reviewIds.slice(3, 7)) setDue.run("2026-03-10T08:00:00.000Z", itemId);
    for (const itemId of reviewIds.slice(7, 9)) setDue.run("2026-03-10T20:30:00.000Z", itemId);
    clock.ms = Date.parse(STUDY_NOW) - 3 * MINUTE;
    await ok(session, "study:rate", { workspaceId, itemId: 43, rating: 3 });
    clock.ms = Date.parse(STUDY_NOW);
    return { workspaceId, materials, topics };
  } finally {
    await session.close();
  }
}

export function sha256(path: string): string {
  return createHash("sha256").update(readFileSync(path)).digest("hex");
}

export interface StudyBuild {
  manifest: Record<string, unknown>;
  scenarios: Record<string, unknown>;
}

/** One recorded call: what the scenario sent, with which clock, and what the real handler answered. */
export interface Step {
  note?: string;
  at: string;
  tzOffset: number;
  channel: string;
  input: Record<string, unknown>;
  ok: boolean;
  output?: unknown;
  error?: { code: string; message: string };
  rows?: unknown;
}

export type Rows = (db: Database.Database) => unknown;

export async function record(
  session: Session,
  at: string,
  tz: number,
  channel: string,
  input: Record<string, unknown>,
  options: { note?: string; rows?: Rows } = {},
): Promise<Step> {
  session.clock.ms = Date.parse(at);
  session.clock.tz = tz;
  const answer = await session.call(channel, input);
  const step: Step = {
    ...(options.note ? { note: options.note } : {}),
    at,
    tzOffset: tz,
    channel,
    input,
    ok: answer.ok,
    ...(answer.ok
      ? { output: answer.data }
      : { error: { code: answer.code, message: answer.message } }),
  };
  if (options.rows) {
    const db = new Database(join(session.dataDir, "workspaces", session.folder, "workspace.db"), {
      readonly: true,
    });
    try {
      step.rows = options.rows(db);
    } finally {
      db.close();
    }
  }
  return step;
}

/** What the write channels changed: the card states and the review log of some items. */
function rowsOf(itemIds: number[]): Rows {
  return (db) => ({
    itemIds,
    cardState: db
      .prepare(
        `SELECT item_id AS itemId, fsrs_json AS fsrsJson, due, state, reps, lapses, updated_at AS updatedAt
           FROM card_state WHERE item_id IN (${itemIds.join(",")}) ORDER BY item_id`,
      )
      .all(),
    reviewLog: db
      .prepare(
        `SELECT id, item_id AS itemId, rating, reviewed_at AS reviewedAt, previous_state_json AS previousStateJson,
                duration_ms AS durationMs, day
           FROM review_log WHERE item_id IN (${itemIds.join(",")}) ORDER BY id`,
      )
      .all(),
    reviewLogCount: (db.prepare("SELECT COUNT(*) AS n FROM review_log").get() as { n: number }).n,
  });
}

/** What the time channels left in the database. */
const sessionRows: Rows = (db) => ({
  studySession: db
    .prepare(
      `SELECT id, started_at AS startedAt, ended_at AS endedAt, seconds, source, day,
              material_id AS materialId, topic_id AS topicId
         FROM study_session ORDER BY id DESC LIMIT 5`,
    )
    .all(),
});

const settingsRows: Rows = (db) => db.prepare("SELECT key, value FROM meta ORDER BY key").all();

export function scalar(db: Database.Database, sql: string): number {
  return (db.prepare(sql).get() as { n: number }).n;
}

/** A fresh copy of a built database folder to run a scenario on. */
export function fresh(source: string): string {
  const dataDir = mkdtempSync(join(tmpdir(), "mind-scenario-"));
  cpSync(source, dataDir, { recursive: true });
  return dataDir;
}

export async function scenario(
  source: string,
  tz: number,
  run: (session: Session, db: Database.Database) => Promise<Step[]>,
  folder: string = FOLDER,
  configure?: Configure,
  pageFetch?: PageFetch,
  update?: UpdateSetup,
): Promise<Step[]> {
  const dataDir = fresh(source);
  const clock = { ms: Date.parse(STUDY_NOW), tz };
  const session = openSession(dataDir, clock, folder, configure, pageFetch, update);
  const db = new Database(join(dataDir, "workspaces", folder, "workspace.db"), { readonly: true });
  try {
    return await run(session, db);
  } finally {
    db.close();
    await session.close();
    rmSync(dataDir, { recursive: true, force: true });
  }
}

export const T0 = STUDY_NOW;
export const at = (minutes: number, from: string = T0): string =>
  new Date(Date.parse(from) + minutes * MINUTE).toISOString();

/** Reads from the built database to choose the ids a scenario works on. */
function pick(db: Database.Database, sql: string): number {
  return scalar(db, sql);
}

export async function buildStudy(outDir: string, sampleDir: string): Promise<StudyBuild> {
  const dataDir = mkdtempSync(join(tmpdir(), "mind-study-"));
  try {
    const seeded = await seed(dataDir);
    const registry = new Database(join(dataDir, "app.db"), { readonly: true });
    const folder = (registry.prepare("SELECT folder FROM workspace").get() as { folder: string })
      .folder;
    registry.close();
    const stage = mkdtempSync(join(tmpdir(), "mind-study-out-"));
    mkdirSync(join(stage, "workspaces", FOLDER), { recursive: true });
    finalize(
      join(dataDir, "workspaces", folder, "workspace.db"),
      join(stage, "workspaces", FOLDER, "workspace.db"),
      () => undefined,
    );
    finalize(join(dataDir, "app.db"), join(stage, "app.db"), (appDb) =>
      appDb.exec(`UPDATE workspace SET folder = '${FOLDER}'`),
    );
    for (const leftover of ["workspace.db-wal", "workspace.db-shm"]) {
      rmSync(join(stage, "workspaces", FOLDER, leftover), { force: true });
    }
    const target = join(outDir, "db", "study");
    rmSync(target, { recursive: true, force: true });
    mkdirSync(join(outDir, "db"), { recursive: true });
    cpSync(stage, target, { recursive: true });
    rmSync(stage, { recursive: true, force: true });

    const check = new Database(join(target, "workspaces", FOLDER, "workspace.db"), {
      readonly: true,
    });
    const counts = {
      items: scalar(check, "SELECT COUNT(*) AS n FROM item"),
      approvedCards: scalar(
        check,
        "SELECT COUNT(*) AS n FROM item WHERE kind = 'card' AND status = 'approved'",
      ),
      cardStates: scalar(check, "SELECT COUNT(*) AS n FROM card_state"),
      reviews: scalar(check, "SELECT COUNT(*) AS n FROM review_log"),
      sessions: scalar(check, "SELECT COUNT(*) AS n FROM study_session"),
      attempts: scalar(check, "SELECT COUNT(*) AS n FROM attempt"),
    };
    check.close();

    const scenarios = {
      rateUndo: await rateUndoScenarios(target, sampleDir),
      queue: await queueScenarios(target),
      settings: await settingsScenarios(target),
      time: await timeScenarios(target),
      stats: await statsScenarios(target),
    };
    return {
      manifest: {
        workspace: { id: seeded.workspaceId, name: "Study workspace", folder: FOLDER },
        now: STUDY_NOW,
        materials: seeded.materials,
        topics: seeded.topics,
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
      scenarios,
    };
  } finally {
    rmSync(dataDir, { recursive: true, force: true });
  }
}

async function rateUndoScenarios(source: string, sampleDir: string): Promise<unknown> {
  const history = await scenario(source, 0, async (session, db) => {
    const unseen = pick(
      db,
      `SELECT id AS n FROM item WHERE kind = 'card' AND status = 'approved'
         AND id NOT IN (SELECT item_id FROM card_state) ORDER BY id LIMIT 1`,
    );
    const second = pick(
      db,
      `SELECT id AS n FROM item WHERE kind = 'card' AND status = 'approved'
         AND id NOT IN (SELECT item_id FROM card_state) ORDER BY id LIMIT 1 OFFSET 1`,
    );
    const review = pick(
      db,
      "SELECT item_id AS n FROM card_state WHERE state = 2 ORDER BY due, item_id LIMIT 1",
    );
    const w = { workspaceId: 1 };
    const steps: Step[] = [];
    steps.push(
      await record(
        session,
        T0,
        0,
        "study:rate",
        { ...w, itemId: 99_999, rating: 3 },
        { note: "no such item" },
      ),
    );
    steps.push(
      await record(
        session,
        T0,
        0,
        "study:rate",
        { ...w, itemId: 41, rating: 3 },
        { note: "a draft is not studied" },
      ),
    );
    steps.push(
      await record(
        session,
        T0,
        0,
        "study:rate",
        { ...w, itemId: 37, rating: 3 },
        { note: "a question is not studied" },
      ),
    );
    steps.push(
      await record(
        session,
        T0,
        0,
        "study:rate",
        { ...w, itemId: unseen, rating: 3, durationMs: 4200 },
        { note: "first review of a new card", rows: rowsOf([unseen]) },
      ),
    );
    steps.push(
      await record(
        session,
        at(10),
        0,
        "study:rate",
        { ...w, itemId: unseen, rating: 3 },
        { note: "second review, after the learning step", rows: rowsOf([unseen]) },
      ),
    );
    steps.push(
      await record(
        session,
        at(11),
        0,
        "study:rate",
        { ...w, itemId: second, rating: 1 },
        { note: "forgotten at once", rows: rowsOf([second]) },
      ),
    );
    steps.push(
      await record(
        session,
        at(12),
        0,
        "study:rate",
        { ...w, itemId: review, rating: 1 },
        { note: "a review card forgotten: a lapse", rows: rowsOf([review]) },
      ),
    );
    steps.push(
      await record(session, at(13), 0, "study:undo", w, {
        note: "undo the lapse",
        rows: rowsOf([review]),
      }),
    );
    steps.push(
      await record(session, at(14), 0, "study:undo", w, {
        note: "undo the new card that was forgotten",
        rows: rowsOf([second]),
      }),
    );
    steps.push(
      await record(session, at(15), 0, "study:undo", w, {
        note: "undo the second review",
        rows: rowsOf([unseen]),
      }),
    );
    steps.push(
      await record(session, at(16), 0, "study:undo", w, {
        note: "undo the first review: the card has no state again",
        rows: rowsOf([unseen]),
      }),
    );
    return steps;
  });

  const boundary = await scenario(source, 180, async (session, db) => {
    const unseen = pick(
      db,
      `SELECT id AS n FROM item WHERE kind = 'card' AND status = 'approved'
         AND id NOT IN (SELECT item_id FROM card_state) ORDER BY id LIMIT 1`,
    );
    const w = { workspaceId: 1 };
    const steps: Step[] = [];
    steps.push(
      await record(
        session,
        "2026-03-10T02:30:00.000Z",
        180,
        "study:rate",
        { ...w, itemId: unseen, rating: 3 },
        { note: "23:30 local: still the day before the turnover", rows: rowsOf([unseen]) },
      ),
    );
    steps.push(
      await record(
        session,
        "2026-03-10T06:30:00.000Z",
        180,
        "study:rate",
        { ...w, itemId: unseen, rating: 3 },
        { note: "03:30 local: before the 4 h turnover", rows: rowsOf([unseen]) },
      ),
    );
    steps.push(
      await record(
        session,
        "2026-03-10T07:30:00.000Z",
        180,
        "study:rate",
        { ...w, itemId: unseen, rating: 4 },
        { note: "04:30 local: after the turnover", rows: rowsOf([unseen]) },
      ),
    );
    return steps;
  });

  const empty = await scenario(
    sampleDir,
    0,
    async (session) => [
      await record(
        session,
        T0,
        0,
        "study:undo",
        { workspaceId: 1 },
        { note: "nothing to undo in a workspace without reviews" },
      ),
    ],
    "sample",
  );
  return { workspace: "study", history, boundary, empty: { workspace: "sample", steps: empty } };
}

async function queueScenarios(source: string): Promise<unknown> {
  const w = { workspaceId: 1 };
  const queries = async (
    session: Session,
    at0: string,
    tz: number,
    label: string,
  ): Promise<Step[]> => [
    await record(session, at0, tz, "study:today", w, { note: `${label}: counts and facets` }),
    await record(session, at0, tz, "study:next", w, { note: `${label}: the next card` }),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, early: true },
      { note: `${label}: studying early` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, extraNew: 5 },
      { note: `${label}: five more new cards` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, filter: { topicId: 1 } },
      { note: `${label}: only the first topic` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, filter: { materialId: 2 } },
      { note: `${label}: only the second material` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, mix: { by: "topic", afterKey: null } },
      { note: `${label}: mixed by topic, first` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, mix: { by: "topic", afterKey: "1" } },
      { note: `${label}: mixed by topic, after topic 1` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, mix: { by: "material", afterKey: null } },
      { note: `${label}: mixed by material` },
    ),
    await record(
      session,
      at0,
      tz,
      "study:next",
      { ...w, itemId: 2 },
      { note: `${label}: a given card` },
    ),
  ];
  const clock = await scenario(source, 0, async (session) => {
    const steps = await queries(session, T0, 0, "now");
    steps.push(...(await queries(session, T0, 180, "three hours behind UTC")));
    steps.push(...(await queries(session, T0, -480, "eight hours ahead of UTC")));
    steps.push(...(await queries(session, at(24 * 60), 0, "a day later")));
    steps.push(...(await queries(session, at(7 * 24 * 60), 0, "a week later")));
    return steps;
  });
  const limit = await scenario(source, 0, async (session, db) => {
    const steps: Step[] = [];
    const settings = await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, newPerDay: 3 },
      { note: "a limit of three new cards a day" },
    );
    steps.push(settings);
    for (let studied = 0; studied < 4; studied += 1) {
      const next = await record(session, at(studied), 0, "study:next", w, {
        note: `new card ${studied + 1}`,
      });
      steps.push(next);
      const card = (next.output as { card: { itemId: number } | null } | undefined)?.card;
      if (card) {
        steps.push(
          await record(
            session,
            at(studied),
            0,
            "study:rate",
            { ...w, itemId: card.itemId, rating: 3 },
            { note: "rate it", rows: rowsOf([card.itemId]) },
          ),
        );
      }
    }
    steps.push(
      await record(session, at(10), 0, "study:today", w, {
        note: "the limit is reached: new cards wait",
      }),
    );
    void db;
    return steps;
  });
  return { workspace: "study", clock, limit };
}

async function settingsScenarios(source: string): Promise<unknown> {
  const w = { workspaceId: 1 };
  const study = await scenario(source, 0, async (session) => [
    await record(session, T0, 0, "study:today", w, { note: "defaults" }),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      {
        ...w,
        newPerDay: 5,
        dailyGoal: 30,
        desiredRetention: 0.85,
        maximumInterval: 365,
        learningSteps: "2m 20m",
        relearningSteps: "15m",
        enableFuzz: false,
      },
      { note: "valid settings", rows: settingsRows },
    ),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, newPerDay: 501 },
      { note: "above the limit of new cards" },
    ),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, dailyGoal: 0 },
      { note: "a goal below one" },
    ),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, desiredRetention: 1.2 },
      { note: "retention above one" },
    ),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, learningSteps: "1m 2m 3m 4m 5m 6m" },
      { note: "more steps than allowed" },
    ),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, learningSteps: "ten minutes" },
      { note: "steps that do not parse" },
    ),
    await record(
      session,
      T0,
      0,
      "study:saveSettings",
      { ...w, unknown: 1 },
      { note: "an unknown field" },
    ),
    await record(session, T0, 0, "study:today", w, { note: "unchanged by the refused ones" }),
    await record(session, T0, 0, "today:summary", w, {
      note: "library counts and the feedback not seen yet",
    }),
  ]);
  const time = await scenario(source, 0, async (session) => [
    await record(session, T0, 0, "time:getSettings", w, { note: "defaults" }),
    await record(
      session,
      T0,
      0,
      "time:saveSettings",
      { ...w, dailyGoalMin: 90, idleSeconds: 60, autoEnabled: false },
      { note: "valid settings", rows: settingsRows },
    ),
    await record(
      session,
      T0,
      0,
      "time:saveSettings",
      { ...w, dailyGoalMin: 601 },
      { note: "a goal above the limit" },
    ),
    await record(
      session,
      T0,
      0,
      "time:saveSettings",
      { ...w, idleSeconds: 10 },
      { note: "idleness below the limit" },
    ),
    await record(
      session,
      T0,
      0,
      "time:saveSettings",
      { ...w, idleSeconds: 601 },
      { note: "idleness above the limit" },
    ),
    await record(session, T0, 0, "time:getSettings", w, { note: "unchanged by the refused ones" }),
  ]);
  return { workspace: "study", study, time };
}

async function timeScenarios(source: string): Promise<unknown> {
  const w = { workspaceId: 1 };
  const manual = await scenario(source, 0, async (session) => {
    const t = "2026-03-11T13:00:00.000Z";
    return [
      await record(session, t, 0, "time:state", w, { note: "idle" }),
      await record(
        session,
        t,
        0,
        "time:start",
        { ...w, topicId: 1 },
        { note: "start the manual timer on a topic" },
      ),
      await record(session, at(10, t), 0, "time:state", w, { note: "running" }),
      await record(session, at(10, t), 0, "time:pause", w, { note: "pause" }),
      await record(session, at(15, t), 0, "time:state", w, {
        note: "paused by hand: nothing is counted",
      }),
      await record(session, at(15, t), 0, "time:resume", w, { note: "resume" }),
      await record(session, at(25, t), 0, "time:stop", w, { note: "stop", rows: sessionRows }),
      await record(
        session,
        at(26, t),
        0,
        "time:sessions",
        { ...w, limit: 3 },
        { note: "the last sessions" },
      ),
      await record(session, at(26, t), 0, "time:stats", { ...w, days: 7 }, { note: "a week" }),
      await record(session, at(26, t), 0, "time:stats", { ...w, days: 30 }, { note: "a month" }),
    ];
  });
  const auto = await scenario(source, 0, async (session) => {
    const t = "2026-03-11T14:00:00.000Z";
    return [
      await record(
        session,
        t,
        0,
        "time:activity",
        { ...w, source: "cards" },
        { note: "the first interaction starts counting" },
      ),
      await record(
        session,
        at(1, t),
        0,
        "time:activity",
        { ...w, source: "cards" },
        { note: "it keeps counting" },
      ),
      await record(session, at(2, t), 0, "time:state", w, { note: "running, automatic" }),
      await record(session, at(2, t), 0, "time:blur", w, { note: "the app lost focus" }),
      await record(session, at(3, t), 0, "time:state", w, { note: "paused by blur" }),
      await record(
        session,
        at(4, t),
        0,
        "time:activity",
        { ...w, source: "cards" },
        { note: "the next interaction resumes" },
      ),
      await record(
        session,
        at(5, t),
        0,
        "time:activity",
        { ...w, source: "practice" },
        { note: "another source starts another interval" },
      ),
      await record(session, at(9, t), 0, "time:state", w, {
        note: "more than the idle limit later: paused by idleness",
      }),
      await record(session, at(60, t), 0, "time:state", w, {
        note: "a long pause ends the session",
        rows: sessionRows,
      }),
      await record(
        session,
        at(61, t),
        0,
        "time:sessions",
        { ...w, limit: 5 },
        { note: "the sessions" },
      ),
    ];
  });
  const rollover = await scenario(source, 0, async (session) => {
    const t = "2026-03-11T03:30:00.000Z";
    return [
      await record(session, t, 0, "time:start", w, { note: "30 minutes before the turnover" }),
      await record(session, at(60, t), 0, "time:stop", w, {
        note: "stopped after the turnover",
        rows: sessionRows,
      }),
      await record(
        session,
        at(61, t),
        0,
        "time:sessions",
        { ...w, limit: 3 },
        { note: "which study day it belongs to" },
      ),
    ];
  });
  const refused = await scenario(source, 0, async (session) => [
    await record(
      session,
      T0,
      0,
      "time:deleteSession",
      { ...w, id: 99_999 },
      { note: "no such session" },
    ),
    await record(
      session,
      T0,
      0,
      "time:stats",
      { ...w, days: 14 },
      { note: "days must be 7 or 30" },
    ),
    await record(
      session,
      T0,
      0,
      "time:sessions",
      { ...w, limit: 0 },
      { note: "a limit below one" },
    ),
    await record(
      session,
      T0,
      0,
      "time:deleteSession",
      { ...w, id: 1 },
      { note: "delete a session of the history", rows: sessionRows },
    ),
  ]);
  return { workspace: "study", manual, auto, rollover, refused };
}

async function statsScenarios(source: string): Promise<unknown> {
  const w = { workspaceId: 1 };
  const reads = async (
    session: Session,
    when: string,
    tz: number,
    label: string,
  ): Promise<Step[]> => [
    await record(session, when, tz, "stats:overview", w, { note: `${label}: overview` }),
    await record(session, when, tz, "stats:calibration", w, {
      note: `${label}: calibration, 30 days`,
    }),
    await record(
      session,
      when,
      tz,
      "stats:calibration",
      { ...w, days: 7 },
      { note: `${label}: calibration, 7 days` },
    ),
    await record(
      session,
      when,
      tz,
      "stats:calibration",
      { ...w, days: 365 },
      { note: `${label}: calibration, 365 days` },
    ),
    await record(session, when, tz, "stats:materials", w, {
      note: `${label}: progress by material`,
    }),
  ];
  const run = await scenario(source, 0, async (session) => {
    const steps = await reads(session, T0, 0, "now");
    steps.push(...(await reads(session, T0, 180, "three hours behind UTC")));
    steps.push(
      ...(await reads(session, at(10 * 24 * 60), 0, "ten days later: the streak is broken")),
    );
    return steps;
  });
  return { workspace: "study", run, tolerance: 1e-9 };
}
