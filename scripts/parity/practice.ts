/*
 * Filename: practice.ts
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { cpSync, mkdirSync, mkdtempSync, readdirSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { appMigrations, workspaceMigrations } from "../../src/core/db/migrations.js";
import {
  attempt,
  generationRun,
  item,
  material,
  pretestAttempt,
  topic,
} from "../../src/core/db/workspace-schema.js";
import { studyDay } from "../../src/core/study/scheduler.js";
import { finalize } from "./sample.js";
import {
  DAY,
  FOLDER,
  MINUTE,
  STUDY_NOW,
  fresh,
  openSession,
  record,
  scenario,
  sha256,
} from "./study.js";
import type { Rows, Step } from "./study.js";

const PRACTICE_FOLDER = "study";
const UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g;

/** The fixed id the Nth distinct random identifier of a scenario is rewritten to, so the files never change. */
export function stableId(index: number): string {
  return `00000000-0000-4000-8000-${String(index).padStart(12, "0")}`;
}

/** Replaces every random UUID in the recorded steps by a fixed one, in order of first appearance. */
export function stabilize<T>(steps: T): T {
  const text = JSON.stringify(steps);
  const seen = new Map<string, string>();
  const swapped = text.replace(UUID, (found) => {
    // The round the seed made is part of the frozen database and keeps its identifier.
    if (found.startsWith("00000000-0000-4000-8000-") || found.startsWith("11111111-")) return found;
    if (!seen.has(found)) seen.set(found, stableId(seen.size + 1));
    return seen.get(found) as string;
  });
  return JSON.parse(swapped) as T;
}

const OPTIONS = ["A", "B", "C", "D"] as const;

/** What the practice scenarios need to name: the ids the seed produced. */
export interface PracticeSeeded {
  topics: { id: number; name: string }[];
  materials: { id: number; title: string }[];
  questions: number[];
  /** An approved true or false question of the Brazilian exams (`certo_errado`), answered wrongly once. */
  certoErrado: number;
  draftQuestion: number;
  firstCard: number;
}

const HASH = (letter: string): string => letter.repeat(64);

function questionPayload(number: number, subtype: string): unknown {
  const options =
    subtype === "certo_errado"
      ? [
          { key: "C", text: "Certo", why: "It holds." },
          { key: "E", text: "Errado", why: "It does not." },
        ]
      : subtype === "true_false"
        ? [
            { key: "A", text: "True", why: "It holds." },
            { key: "B", text: "False", why: "It does not." },
          ]
        : OPTIONS.map((key, index) => ({
            key,
            text: `Option ${key} of ${number}`,
            why: index === number % 4 ? "This one is right." : `Not ${key}.`,
          }));
  return {
    statement: `Invented question ${number}?`,
    options,
    answer:
      subtype === "certo_errado"
        ? "C"
        : subtype === "true_false"
          ? "A"
          : (OPTIONS[number % 4] as string),
    explanation: `Because of reason ${number}.`,
    // Question 4 carries pictures: the statement's, one option's and the comment's.
    ...(number === 4
      ? {
          images: {
            statement: [{ hash: HASH("a") }],
            "option.A": [{ hash: HASH("b"), alt: "A picture." }],
            explanation: [{ hash: HASH("c") }],
          },
        }
      : {}),
  };
}

/**
 * Adds to a copy of the study workspace what the practice, pre-test, notebook, topic and workspace scenarios need:
 * a third topic and an empty fourth one, an empty material, twelve approved questions in three topics (two of them
 * true or false), a draft and a discarded question, and a history of answers and pre-test rounds, all invented.
 */
async function seedPractice(dataDir: string): Promise<PracticeSeeded> {
  const session = openSession(dataDir, { ms: Date.parse(STUDY_NOW) - DAY, tz: 0 });
  try {
    const { connection } = session.core.registry.open(1);
    const db = connection.db;
    const stamp = new Date(Date.parse(STUDY_NOW) - 5 * DAY).toISOString();
    const topics = [
      ...db.select().from(topic).all(),
      ...["Chemistry", "Geology"].map((name) =>
        db.insert(topic).values({ name }).returning().get(),
      ),
    ];
    const materials = [
      ...db.select().from(material).all(),
      db
        .insert(material)
        .values({
          title: "Empty notes",
          kind: "text",
          filename: "Empty notes.md",
          storedPath: join("files", "Empty notes.md"),
          status: "indexed",
          createdAt: stamp,
        })
        .returning()
        .get(),
    ];
    const runs = [0, 1].map(
      (side) =>
        db
          .insert(generationRun)
          .values({
            materialId: (materials[side] as { id: number }).id,
            kind: "question",
            subtype: "multiple_choice",
            model: "-",
            requested: 0,
            status: "done",
            createdAt: stamp,
          })
          .returning({ id: generationRun.id })
          .get().id,
    );
    const add = (number: number, subtype: string, status: string): number => {
      const side = number % 2;
      return db
        .insert(item)
        .values({
          runId: runs[side] as number,
          kind: "question",
          subtype,
          payloadJson: JSON.stringify(questionPayload(number, subtype)),
          status,
          topicId: (topics[number % 3] as { id: number }).id,
          sourceTitle: (materials[side] as { title: string }).title,
          sourcePage: 1 + (number % 5),
          quote: "Invented.",
          origin: "generated",
          createdAt: stamp,
          approvedAt: status === "approved" ? stamp : null,
        })
        .returning({ id: item.id })
        .get().id;
    };
    const questions: number[] = [];
    for (let number = 1; number <= 12; number += 1) {
      questions.push(add(number, number % 5 === 0 ? "true_false" : "multiple_choice", "approved"));
    }
    const draftQuestion = add(13, "multiple_choice", "draft");
    add(14, "multiple_choice", "discarded");
    const certoErrado = add(15, "certo_errado", "approved");

    const answer = (
      itemId: number,
      key: string,
      minutes: number,
      options: { confidence?: number | null; release?: string | null; seen?: string | null } = {},
    ): void => {
      const answeredAt = new Date(Date.parse(STUDY_NOW) - minutes * MINUTE).toISOString();
      const payload = JSON.parse(
        (
          db
            .select()
            .from(item)
            .all()
            .find((row) => row.id === itemId) as { payloadJson: string }
        ).payloadJson,
      ) as { answer: string };
      db.insert(attempt)
        .values({
          itemId,
          answer: key,
          correct: key === payload.answer,
          seconds: 4 + (itemId % 7),
          answeredAt,
          day: studyDay(new Date(answeredAt), () => 0),
          confidence: options.confidence ?? null,
          releaseAt: options.release === undefined ? answeredAt : options.release,
          seenAt: options.seen === undefined ? answeredAt : options.seen,
        })
        .run();
    };
    const right = (index: number): string =>
      JSON.parse(
        (
          db
            .select()
            .from(item)
            .all()
            .find((r) => r.id === questions[index]) as { payloadJson: string }
        ).payloadJson,
      ).answer;
    const wrong = (index: number): string => (right(index) === "B" ? "A" : "B");
    // Question 0 answered wrong once; 1 right; 2 wrong then right; 3 wrong twice; 4 and 5 left for the future.
    answer(questions[0] as number, wrong(0), 3 * 24 * 60, { confidence: 3 });
    answer(questions[1] as number, right(1), 3 * 24 * 60 - 5, { confidence: 2 });
    answer(questions[2] as number, wrong(2), 2 * 24 * 60, { confidence: 1 });
    answer(questions[2] as number, right(2), 24 * 60);
    answer(questions[3] as number, wrong(3), 2 * 24 * 60 + 10, { confidence: 3 });
    answer(questions[3] as number, wrong(3), 24 * 60 + 10, { confidence: 3 });
    // Feedback waiting: one that never got a release (an unfinished block), one released and not seen, one for later.
    answer(questions[4] as number, wrong(4), 90, { release: null, seen: null });
    answer(questions[5] as number, right(5), 60, {
      release: new Date(Date.parse(STUDY_NOW) - 30 * MINUTE).toISOString(),
      seen: null,
    });
    answer(questions[6] as number, wrong(6), 20, {
      release: new Date(Date.parse(STUDY_NOW) + 600 * MINUTE).toISOString(),
      seen: null,
    });
    answer(certoErrado, "E", 3 * 24 * 60 - 30, { confidence: 2 });
    // Two pre-test answers in a round the student made earlier, on questions of the first material.
    const asked = [questions[8], questions[10]] as number[];
    asked.forEach((itemId, index) => {
      const answeredAt = new Date(Date.parse(STUDY_NOW) - 4 * DAY + index * MINUTE).toISOString();
      db.insert(pretestAttempt)
        .values({
          itemId,
          roundId: "11111111-1111-4111-8111-111111111111",
          answer: "A",
          correct: false,
          confidence: null,
          seconds: 6,
          answeredAt,
          day: studyDay(new Date(answeredAt), () => 0),
        })
        .run();
    });
    return {
      topics: topics.map((t) => ({ id: t.id, name: t.name })),
      materials: materials.map((m) => ({ id: m.id, title: m.title })),
      questions,
      certoErrado,
      draftQuestion,
      firstCard: 1,
    };
  } finally {
    await session.close();
  }
}

/** The rows an answer or a release leaves behind, and how many practice answers the workspace has. */
const attemptRows: Rows = (db) => ({
  kind: "practice",
  attempts: db
    .prepare(
      `SELECT id, item_id AS itemId, answer, correct, seconds, answered_at AS answeredAt, day,
              confidence, release_at AS releaseAt, seen_at AS seenAt
         FROM attempt ORDER BY id DESC LIMIT 6`,
    )
    .all(),
  attemptCount: (db.prepare("SELECT COUNT(*) AS n FROM attempt").get() as { n: number }).n,
  pretestCount: (db.prepare("SELECT COUNT(*) AS n FROM pretest_attempt").get() as { n: number }).n,
  meta: db
    .prepare(
      "SELECT key, value FROM meta WHERE key LIKE 'practice.%' OR key = 'study.interleave' ORDER BY key",
    )
    .all(),
});

const pretestRows: Rows = (db) => ({
  kind: "pretest",
  pretest: db
    .prepare(
      `SELECT id, item_id AS itemId, round_id AS roundId, answer, correct, confidence, seconds,
              answered_at AS answeredAt, day
         FROM pretest_attempt ORDER BY id`,
    )
    .all(),
  attemptCount: (db.prepare("SELECT COUNT(*) AS n FROM attempt").get() as { n: number }).n,
});

const notebookRows: Rows = (db) => ({
  kind: "notebook",
  cards: db
    .prepare(
      `SELECT id, run_id AS runId, kind, subtype, payload_json AS payloadJson, status, topic_id AS topicId,
              chunk_id AS chunkId, source_title AS sourceTitle, source_page AS sourcePage, quote, origin,
              origin_item_id AS originItemId, created_at AS createdAt, approved_at AS approvedAt
         FROM item WHERE origin = 'error_note' ORDER BY id`,
    )
    .all(),
  runs: db
    .prepare(
      `SELECT id, kind, subtype, material_id AS materialId, model, requested, status, finished_at AS finishedAt
         FROM generation_run WHERE kind = 'notebook' ORDER BY id`,
    )
    .all(),
});

const topicRows: Rows = (db) => ({
  kind: "topics",
  topics: db.prepare("SELECT id, name FROM topic ORDER BY id").all(),
  itemTopics: db
    .prepare(
      "SELECT topic_id AS topicId, COUNT(*) AS items FROM item GROUP BY topic_id ORDER BY topic_id",
    )
    .all(),
});

const w = { workspaceId: 1 };

/** The practice queue, the counts and the facets under every filter, redo, exclusion and mix. */
async function queueScenario(source: string): Promise<Step[]> {
  return scenario(source, 0, async (session) => {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      minutes = 0,
    ) => {
      const step = await record(
        session,
        new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString(),
        0,
        channel,
        input,
        { note },
      );
      steps.push(step);
      return step;
    };
    await call("practice:counts", w, "counts of the workspace");
    await call("practice:counts", { ...w, filter: { topicId: 3 } }, "counts of the third topic");
    await call(
      "practice:counts",
      { ...w, filter: { subtype: "true_false" } },
      "counts of the true or false questions",
    );
    await call("practice:counts", { ...w, filter: { topicId: 4 } }, "counts of an empty topic");
    await call("practice:facets", w, "facets of the questions");
    const first = await call("practice:next", w, "the next question");
    await call("practice:next", { ...w, redo: true }, "with the right ones to redo");
    const firstId = (first.output as { question: { item: { id: number } } | null }).question?.item
      .id;
    await call(
      "practice:next",
      { ...w, exclude: firstId === undefined ? [] : [firstId] },
      "skipping the first",
    );
    await call("practice:next", { ...w, filter: { materialId: 2 } }, "only the second material");
    await call("practice:next", { ...w, filter: { subtype: "true_false" } }, "only true or false");
    await call("practice:next", { ...w, filter: { topicId: 4 } }, "an empty topic has no question");
    for (const by of ["topic", "material"] as const) {
      let afterKey: string | null = null;
      for (let turn = 0; turn < 4; turn += 1) {
        const step: Step = await call(
          "practice:next",
          { ...w, redo: true, mix: { by, afterKey } },
          `mixing by ${by}, turn ${turn + 1}`,
        );
        afterKey = (step.output as { mixKey: string | null } | undefined)?.mixKey ?? null;
        const shown = (step.output as { question: { item: { id: number } } | null } | undefined)
          ?.question?.item.id;
        if (shown !== undefined) {
          await call(
            "practice:next",
            { ...w, redo: true, exclude: [shown] },
            `after ${shown} is excluded`,
          );
        }
      }
    }
    await call("practice:counts", { workspaceId: 0 }, "a workspace id that is not valid");
    await call("practice:next", { ...w, exclude: [0] }, "an excluded id that is not valid");
    return stabilize(steps);
  });
}

/** Answering in the three feedback modes and releasing, opening and counting the feedback. */
async function answerScenario(source: string, seeded: PracticeSeeded): Promise<Step[]> {
  const q = seeded.questions;
  const wrongKey = (index: number): string => (index % 4 === 0 ? "B" : "A");
  return scenario(source, 0, async (session) => {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      when: string,
      tz = 0,
      rows: Rows | undefined = attemptRows,
    ) => {
      const step = await record(session, when, tz, channel, input, { note, rows });
      steps.push(step);
      return step;
    };
    const t = (minutes: number): string =>
      new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString();
    await call("practice:settings", w, "the defaults", t(0));
    await call(
      "practice:answer",
      { ...w, itemId: q[7], answer: "A", seconds: 12.5 },
      "immediate: a wrong answer",
      t(1),
    );
    await call(
      "practice:answer",
      { ...w, itemId: q[8], answer: "B" },
      "immediate: another answer",
      t(2),
    );
    await call(
      "practice:answer",
      { ...w, itemId: q[9], answer: "Z" },
      "an option that does not exist",
      t(3),
    );
    await call(
      "practice:answer",
      { ...w, itemId: seeded.draftQuestion, answer: "A" },
      "a question that is not approved",
      t(3),
    );
    await call(
      "practice:answer",
      { ...w, itemId: 99_999, answer: "A" },
      "a question that does not exist",
      t(3),
    );
    await call(
      "practice:answer",
      { ...w, itemId: seeded.firstCard, answer: "A" },
      "a card is not a question",
      t(3),
    );
    await call(
      "practice:answer",
      { ...w, itemId: q[7], answer: "A", confidence: 5 },
      "a confidence out of range",
      t(3),
    );
    await call(
      "practice:saveSettings",
      { ...w, feedback: "block" },
      "feedback at the end of the block",
      t(4),
      0,
      attemptRows,
    );
    const a = await call(
      "practice:answer",
      { ...w, itemId: q[10], answer: wrongKey(10) },
      "block: the first answer",
      t(5),
    );
    const b = await call(
      "practice:answer",
      { ...w, itemId: q[11], answer: "A", confidence: 2 },
      "block: the second answer",
      t(6),
    );
    await call("practice:pendingCount", w, "nothing is ready before the block ends", t(7));
    const ids = [a, b].map((step) => (step.output as { attemptId: number }).attemptId);
    await call("practice:releaseBlock", { ...w, attemptIds: ids }, "the block is released", t(8));
    await call(
      "practice:releaseBlock",
      { ...w, attemptIds: [987_654] },
      "an answer that does not exist",
      t(8),
    );
    await call("practice:releaseBlock", { ...w, attemptIds: [] }, "an empty block", t(8));
    await call("practice:pendingCount", w, "the older waiting answers appear", t(9));
    await call("practice:openFeedback", { ...w, limit: 1 }, "opening one", t(10));
    await call("practice:openFeedback", w, "opening the rest", t(11));
    await call("practice:releaseAbandoned", w, "releasing what was left", t(12));
    await call("practice:openFeedback", w, "what the release made visible", t(13));
    await call(
      "practice:saveSettings",
      { ...w, confidence: true },
      "asking for the confidence",
      t(14),
    );
    await call(
      "practice:answer",
      { ...w, itemId: q[7], answer: "B" },
      "no confidence when it is asked",
      t(15),
    );
    await call(
      "practice:answer",
      { ...w, itemId: q[7], answer: "B", confidence: 3 },
      "with the confidence",
      t(16),
    );
    await call(
      "practice:saveSettings",
      { ...w, feedback: "next_day" },
      "feedback on the next day",
      t(17),
    );
    const tz = 180;
    const before = "2026-03-12T06:59:00.000Z";
    const after = "2026-03-12T07:01:00.000Z";
    await call(
      "practice:answer",
      { ...w, itemId: q[8], answer: "B", confidence: 1 },
      "just before the day turns over",
      before,
      tz,
    );
    await call(
      "practice:answer",
      { ...w, itemId: q[9], answer: "A", confidence: 1 },
      "just after the day turns over",
      after,
      tz,
    );
    await call(
      "practice:pendingCount",
      w,
      "after the first release time",
      "2026-03-12T07:00:30.000Z",
      tz,
    );
    await call("practice:pendingCount", w, "a day later", "2026-03-13T07:00:30.000Z", tz);
    await call(
      "practice:openFeedback",
      w,
      "opening what the new day released",
      "2026-03-13T07:01:00.000Z",
      tz,
    );
    await call(
      "practice:counts",
      w,
      "counts at the end",
      "2026-03-13T07:02:00.000Z",
      tz,
      undefined,
    );
    return stabilize(steps);
  });
}

async function settingsScenario(source: string): Promise<Step[]> {
  return scenario(source, 0, async (session) => {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      minutes: number,
    ) => {
      steps.push(
        await record(
          session,
          new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString(),
          0,
          channel,
          input,
          {
            note,
            rows: attemptRows,
          },
        ),
      );
    };
    await call("practice:settings", w, "the defaults", 0);
    await call(
      "practice:saveSettings",
      { ...w, feedback: "weekly" },
      "a mode that does not exist",
      1,
    );
    await call(
      "practice:saveSettings",
      { ...w, confidence: "yes" },
      "a value that is not a boolean",
      2,
    );
    await call("practice:saveSettings", { ...w, feedback: "block" }, "only the feedback", 3);
    await call(
      "practice:saveSettings",
      { ...w, confidence: true, interleave: true },
      "the two switches",
      4,
    );
    await call("practice:settings", w, "what was saved", 5);
    await call(
      "practice:saveSettings",
      { ...w, feedback: "immediate", confidence: false, interleave: false },
      "back to the defaults",
      6,
    );
    await call("practice:saveSettings", w, "nothing to change", 7);
    return steps;
  });
}

/** Rounds of the pre-test: starting with every kind of count, answering, the summary and the history. */
async function pretestScenario(source: string, seeded: PracticeSeeded): Promise<Step[]> {
  return scenario(source, 0, async (session) => {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      minutes: number,
    ) => {
      const step = await record(
        session,
        new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString(),
        0,
        channel,
        input,
        {
          note,
          rows: pretestRows,
        },
      );
      steps.push(step);
      return step;
    };
    const m1 = (seeded.materials[0] as { id: number }).id;
    const empty = (seeded.materials[2] as { id: number }).id;
    await call("pretest:start", { ...w, materialId: m1, count: 0 }, "no question", 0);
    await call("pretest:start", { ...w, materialId: m1, count: 21 }, "too many questions", 1);
    await call(
      "pretest:start",
      { ...w, materialId: 999, count: 3 },
      "a material that does not exist",
      2,
    );
    await call(
      "pretest:start",
      { ...w, materialId: empty, count: 3 },
      "a material without questions",
      3,
    );
    const round = await call(
      "pretest:start",
      { ...w, materialId: m1, count: 4 },
      "a round of four",
      4,
    );
    const out = round.output as { roundId: string; questions: { id: number }[] };
    const ids = out.questions.map((question) => question.id);
    await call(
      "pretest:answer",
      { ...w, roundId: out.roundId, itemId: ids[0], answer: "Z" },
      "an option that does not exist",
      5,
    );
    await call(
      "pretest:answer",
      { ...w, roundId: out.roundId, itemId: seeded.draftQuestion, answer: "A" },
      "a question that is not approved",
      5,
    );
    await call(
      "pretest:answer",
      { ...w, roundId: out.roundId, itemId: ids[0], answer: "A", confidence: 4 },
      "a confidence out of range",
      5,
    );
    await call(
      "pretest:answer",
      { ...w, roundId: out.roundId, itemId: ids[0], answer: "A", seconds: 8 },
      "the first answer",
      6,
    );
    await call(
      "pretest:answer",
      { ...w, roundId: out.roundId, itemId: ids[1], answer: "B" },
      "the second answer",
      7,
    );
    await call(
      "pretest:answer",
      { ...w, roundId: out.roundId, itemId: ids[2], answer: "C" },
      "the third answer",
      8,
    );
    await call("pretest:summary", { ...w, roundId: out.roundId }, "the summary of the round", 9);
    await call(
      "pretest:summary",
      { ...w, roundId: "not-a-round" },
      "a round that has no answers",
      9,
    );
    await call("pretest:history", { ...w, materialId: m1 }, "the rounds of the first material", 10);
    await call("pretest:history", { ...w, materialId: empty }, "a material with no rounds", 10);
    await call(
      "pretest:start",
      { ...w, materialId: m1, count: 20 },
      "the questions already asked come last",
      11,
    );
    return stabilize(steps);
  });
}

/** The error notebook and the card made from an error. */
async function notebookScenario(source: string, seeded: PracticeSeeded): Promise<Step[]> {
  return scenario(source, 0, async (session) => {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      minutes: number,
    ) => {
      steps.push(
        await record(
          session,
          new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString(),
          0,
          channel,
          input,
          {
            note,
            rows: notebookRows,
          },
        ),
      );
    };
    const q = seeded.questions;
    await call("errors:list", w, "the notebook", 0);
    await call("errors:list", { ...w, topicId: 1 }, "only the first topic", 1);
    await call("errors:list", { ...w, topicId: 999 }, "a topic that does not exist", 1);
    await call(
      "errors:makeCard",
      { ...w, questionId: 99_999 },
      "a question that does not exist",
      2,
    );
    await call(
      "errors:makeCard",
      { ...w, questionId: seeded.firstCard },
      "a card is not a question",
      2,
    );
    await call(
      "errors:makeCard",
      { ...w, questionId: seeded.draftQuestion },
      "a question that is not approved",
      2,
    );
    await call("errors:makeCard", { ...w, questionId: q[1] }, "a question never missed", 2);
    await call("errors:makeCard", { ...w, questionId: q[0] }, "the card of a missed question", 3);
    await call(
      "errors:makeCard",
      { ...w, questionId: q[0] },
      "asking again gives the same card",
      4,
    );
    await call(
      "errors:makeCard",
      { ...w, questionId: q[3] },
      "a second missed question, same material",
      5,
    );
    await call(
      "errors:makeCard",
      { ...w, questionId: 38 },
      "a missed question of the other material",
      6,
    );
    await call(
      "errors:makeCard",
      { ...w, questionId: seeded.certoErrado },
      "a true or false question of the exams",
      6,
    );
    await call("errors:list", w, "the notebook with the new cards", 7);
    await call("errors:list", { ...w, topicId: 2 }, "the second topic", 8);
    return steps;
  });
}

/** Listing, renaming, merging and deleting topics. */
async function topicsScenario(source: string): Promise<Step[]> {
  return scenario(source, 0, async (session) => {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      minutes: number,
    ) => {
      steps.push(
        await record(
          session,
          new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString(),
          0,
          channel,
          input,
          {
            note,
            rows: topicRows,
          },
        ),
      );
    };
    await call("topics:list", w, "the topics", 0);
    await call("topics:rename", { ...w, topicId: 3, name: "   " }, "an empty name", 1);
    await call(
      "topics:rename",
      { ...w, topicId: 3, name: "biology" },
      "a name in use with other letters",
      1,
    );
    await call(
      "topics:rename",
      { ...w, topicId: 999, name: "Anything" },
      "a topic that does not exist",
      1,
    );
    await call(
      "topics:rename",
      { ...w, topicId: 3, name: "  Organic   Chemistry  " },
      "spaces are collapsed",
      2,
    );
    await call(
      "topics:rename",
      { ...w, topicId: 3, name: "x".repeat(150) },
      "a very long name is cut",
      3,
    );
    await call("topics:rename", { ...w, topicId: 3, name: "Chemistry" }, "back to a short name", 4);
    await call(
      "topics:merge",
      { ...w, sourceId: 3, targetId: 3 },
      "merging a topic into itself",
      5,
    );
    await call(
      "topics:merge",
      { ...w, sourceId: 999, targetId: 1 },
      "merging a topic that does not exist",
      5,
    );
    await call(
      "topics:merge",
      { ...w, sourceId: 1, targetId: 999 },
      "merging into a topic that does not exist",
      5,
    );
    await call(
      "topics:merge",
      { ...w, sourceId: 3, targetId: 1 },
      "merging into the first topic",
      6,
    );
    await call("topics:delete", { ...w, topicId: 999 }, "deleting a topic that does not exist", 7);
    await call("topics:delete", { ...w, topicId: 2 }, "deleting a topic with items", 8);
    await call("topics:delete", { ...w, topicId: 4 }, "deleting an empty topic", 9);
    await call("topics:list", w, "the topics that are left", 10);
    return steps;
  });
}

/** What the workspaces left behind: the registry, how many folders exist and the schema of a new database. */
function workspaceRows(dataDir: string, schemaOf: number | null): Rows {
  return () => {
    const app = new Database(join(dataDir, "app.db"), { readonly: true });
    try {
      const workspaces = app
        .prepare(
          "SELECT id, name, name_key AS nameKey, created_at AS createdAt FROM workspace ORDER BY id",
        )
        .all();
      const folders = readdirSync(join(dataDir, "workspaces")).length;
      let schema: unknown = null;
      if (schemaOf !== null) {
        const row = app.prepare("SELECT folder FROM workspace WHERE id = ?").get(schemaOf) as
          { folder: string } | undefined;
        if (row) {
          const created = new Database(join(dataDir, "workspaces", row.folder, "workspace.db"), {
            readonly: true,
          });
          try {
            schema = {
              objects: created
                .prepare(
                  "SELECT type, name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY type, name",
                )
                .all(),
              migrations: created.prepare("SELECT id FROM _migrations ORDER BY id").all(),
              hasFiles: readdirSync(join(dataDir, "workspaces", row.folder)).includes("files"),
            };
          } finally {
            created.close();
          }
        }
      }
      return { kind: "workspaces", workspaces, folders, schemaOf, schema };
    } finally {
      app.close();
    }
  };
}

/** Creating, renaming and deleting workspaces, including names that differ only by case or width. */
async function workspacesScenario(source: string): Promise<Step[]> {
  const dataDir = fresh(source);
  const session = openSession(dataDir, { ms: Date.parse(STUDY_NOW), tz: 0 });
  try {
    const steps: Step[] = [];
    const call = async (
      channel: string,
      input: Record<string, unknown>,
      note: string,
      minutes: number,
      schemaOf: number | null = null,
    ) => {
      steps.push(
        await record(
          session,
          new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString(),
          0,
          channel,
          input,
          { note, rows: workspaceRows(dataDir, schemaOf) },
        ),
      );
    };
    await call("workspace:list", {}, "the workspaces", 0);
    await call(
      "workspace:create",
      { name: "  Estatística  " },
      "a name with spaces around it",
      1,
      2,
    );
    await call("workspace:create", { name: "ESTATÍSTICA" }, "the same name in capitals", 2);
    await call(
      "workspace:create",
      { name: "Estatistica" },
      "the same name without the accent",
      3,
      3,
    );
    await call("workspace:create", { name: "" }, "an empty name", 4);
    await call("workspace:create", { name: "x".repeat(81) }, "a name of 81 characters", 4);
    await call("workspace:create", { name: "y".repeat(501) }, "a name of 501 characters", 4);
    await call("workspace:create", { name: "x".repeat(80) }, "a name of 80 characters", 5);
    await call(
      "workspace:create",
      { name: "Ｆｕｌｌ　Ｗｉｄｔｈ" },
      "a name in full width letters",
      6,
    );
    await call("workspace:create", { name: "full width" }, "the same name in plain letters", 7);
    await call(
      "workspace:rename",
      { id: 2, name: "Study workspace" },
      "a name that another workspace has",
      8,
    );
    await call(
      "workspace:rename",
      { id: 2, name: "  estatística  " },
      "the same name with other letters",
      9,
    );
    await call("workspace:rename", { id: 2, name: "Cálculo II" }, "a new name", 10);
    await call(
      "workspace:rename",
      { id: 999, name: "Nobody" },
      "a workspace that does not exist",
      11,
    );
    await call("workspace:delete", { id: 999 }, "deleting a workspace that does not exist", 12);
    await call("workspace:delete", { id: 3 }, "deleting a workspace", 13);
    await call("workspace:list", {}, "the workspaces that are left", 14);
    return stabilize(steps);
  } finally {
    await session.close();
    rmSync(dataDir, { recursive: true, force: true });
  }
}

export interface PracticeBuild {
  manifest: Record<string, unknown>;
  scenarios: Record<string, unknown>;
}

/** Builds `db/practice` from the study workspace and records the practice, pre-test, notebook, topic and workspace steps. */
export async function buildPractice(outDir: string, studyDir: string): Promise<PracticeBuild> {
  const work = mkdtempSync(join(tmpdir(), "mind-practice-"));
  try {
    cpSync(studyDir, work, { recursive: true });
    const seeded = await seedPractice(work);
    const stage = mkdtempSync(join(tmpdir(), "mind-practice-out-"));
    mkdirSync(join(stage, "workspaces", PRACTICE_FOLDER), { recursive: true });
    finalize(
      join(work, "workspaces", FOLDER, "workspace.db"),
      join(stage, "workspaces", PRACTICE_FOLDER, "workspace.db"),
      () => undefined,
    );
    finalize(join(work, "app.db"), join(stage, "app.db"), () => undefined);
    for (const leftover of ["workspace.db-wal", "workspace.db-shm"]) {
      rmSync(join(stage, "workspaces", PRACTICE_FOLDER, leftover), { force: true });
    }
    const target = join(outDir, "db", "practice");
    rmSync(target, { recursive: true, force: true });
    mkdirSync(join(outDir, "db"), { recursive: true });
    cpSync(stage, target, { recursive: true });
    rmSync(stage, { recursive: true, force: true });

    const check = new Database(join(target, "workspaces", PRACTICE_FOLDER, "workspace.db"), {
      readonly: true,
    });
    const number = (sql: string): number => (check.prepare(sql).get() as { n: number }).n;
    const counts = {
      questions: number("SELECT COUNT(*) AS n FROM item WHERE kind = 'question'"),
      attempts: number("SELECT COUNT(*) AS n FROM attempt"),
      pretestAttempts: number("SELECT COUNT(*) AS n FROM pretest_attempt"),
      topics: number("SELECT COUNT(*) AS n FROM topic"),
    };
    check.close();

    const scenarios = {
      practice: {
        queue: await queueScenario(target),
        answer: await answerScenario(target, seeded),
        settings: await settingsScenario(target),
      },
      pretest: { rounds: await pretestScenario(target, seeded) },
      notebook: { run: await notebookScenario(target, seeded) },
      topics: { run: await topicsScenario(target) },
      workspaces: { run: await workspacesScenario(target) },
    };
    return {
      manifest: {
        workspace: { id: 1, name: "Study workspace", folder: PRACTICE_FOLDER },
        now: STUDY_NOW,
        topics: seeded.topics,
        materials: seeded.materials,
        questions: seeded.questions,
        certoErrado: seeded.certoErrado,
        draftQuestion: seeded.draftQuestion,
        migrations: {
          app: appMigrations.map((migration) => migration.id),
          workspace: workspaceMigrations.map((migration) => migration.id),
        },
        counts,
        files: {
          "app.db": sha256(join(target, "app.db")),
          [`workspaces/${PRACTICE_FOLDER}/workspace.db`]: sha256(
            join(target, "workspaces", PRACTICE_FOLDER, "workspace.db"),
          ),
        },
      },
      scenarios,
    };
  } finally {
    rmSync(work, { recursive: true, force: true });
  }
}
