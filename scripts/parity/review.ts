/*
 * Filename: review.ts
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { cpSync, mkdirSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { appMigrations, workspaceMigrations } from "../../src/core/db/migrations.js";
import { generationRun, item } from "../../src/core/db/workspace-schema.js";
import { finalize } from "./sample.js";
import { DAY, FOLDER, MINUTE, STUDY_NOW, openSession, record, scenario, sha256 } from "./study.js";
import type { Rows, Step } from "./study.js";

const REVIEW_FOLDER = "study";
const w = { workspaceId: 1 };

export interface ReviewSeeded {
  cardRun: number;
  questionRun: number;
  emptyRun: number;
  cards: Record<string, number>;
  questions: Record<string, number>;
}

/** The items the review scenarios look at, and the counters of their runs. */
const reviewRows: Rows = (db) => ({
  kind: "review",
  items: db
    .prepare(
      `SELECT id, status, edited, topic_id AS topicId, approved_at AS approvedAt, payload_json AS payloadJson
         FROM item WHERE run_id IN (SELECT id FROM generation_run WHERE id >= 5) ORDER BY id`,
    )
    .all(),
  runs: db
    .prepare(
      `SELECT id, approved, approved_unedited AS approvedUnedited, discarded_review AS discardedReview
         FROM generation_run WHERE id >= 5 ORDER BY id`,
    )
    .all(),
  topics: db.prepare("SELECT id, name FROM topic ORDER BY id").all(),
});

const question = (statement: string, keys: string[], answer: string, extra: object = {}) => ({
  statement,
  options: keys.map((key) => ({
    key,
    text: `Alternativa ${key} de ${statement}`,
    why: `Porque ${key}.`,
  })),
  answer,
  explanation: `Comentário de ${statement}`,
  ...extra,
});

/** Adds, to a copy of the library workspace, two generations of drafts (cards and questions) and an empty one. */
function seedReview(dataDir: string): ReviewSeeded {
  const session = openSession(dataDir, { ms: Date.parse(STUDY_NOW) - DAY, tz: 0 });
  try {
    const { connection } = session.core.registry.open(1);
    const db = connection.db;
    const stamp = new Date(Date.parse(STUDY_NOW) - 2 * DAY).toISOString();
    const makeRun = (kind: string, subtype: string, materialId: number, extra: object = {}) =>
      db
        .insert(generationRun)
        .values({
          kind,
          subtype,
          materialId,
          model: "modelo-de-teste",
          requested: 6,
          generated: 6,
          status: "done",
          createdAt: stamp,
          finishedAt: stamp,
          discardLog: JSON.stringify([{ reason: "duplicate", front: "Repetido" }]),
          ...extra,
        })
        .returning()
        .get();
    const cardRun = makeRun("card", "qa", 4, { discardedReview: 1 });
    const questionRun = makeRun("question", "multiple_choice", 4);
    const emptyRun = makeRun("card", "qa", 5);
    const add = (
      runId: number,
      kind: string,
      subtype: string,
      payload: object,
      extra: Partial<typeof item.$inferInsert> = {},
    ) =>
      db
        .insert(item)
        .values({
          runId,
          kind,
          subtype,
          payloadJson: JSON.stringify(payload),
          sourceTitle: "Biologia celular",
          sourcePage: 1,
          quote: "A célula é a unidade básica da vida.",
          chunkId: 3,
          createdAt: stamp,
          ...extra,
        })
        .returning()
        .get().id;
    const cards = {
      draftQa: add(cardRun.id, "card", "qa", {
        front: "O que é uma célula?",
        back: "A unidade básica da vida.",
      }),
      draftTopic: add(
        cardRun.id,
        "card",
        "qa",
        { front: "Onde nasce a energia?", back: "Na mitocôndria." },
        { topicId: 1 },
      ),
      draftCloze: add(cardRun.id, "card", "cloze", {
        front: "A {{c1::mitocôndria}} produz ATP.",
        back: "",
      }),
      draftTrueFalse: add(cardRun.id, "card", "true_false", {
        front: "A osmose move água.",
        back: "Verdadeiro. Pela membrana.",
      }),
      approvedQa: add(
        cardRun.id,
        "card",
        "qa",
        { front: "Qual organela guarda o DNA?", back: "O núcleo." },
        { status: "approved", approvedAt: stamp },
      ),
      discardedWasApproved: add(
        cardRun.id,
        "card",
        "qa",
        { front: "O que são ribossomos?", back: "Montam proteínas." },
        { status: "discarded", approvedAt: stamp },
      ),
      discardedWasDraft: add(
        cardRun.id,
        "card",
        "qa",
        { front: "O que é a membrana?", back: "Controla a entrada." },
        { status: "discarded" },
      ),
      noSource: add(
        cardRun.id,
        "card",
        "qa",
        { front: "Sem origem?", back: "Sem trecho." },
        { chunkId: null, sourcePage: null, quote: "", sourceTitle: "" },
      ),
    };
    const questions = {
      draftMc: add(
        questionRun.id,
        "question",
        "multiple_choice",
        question("Questão A", ["A", "B", "C", "D"], "B"),
      ),
      draftCertoErrado: add(questionRun.id, "question", "certo_errado", {
        statement: "A osmose depende de membrana.",
        options: [
          { key: "C", text: "Certo", why: "Depende." },
          { key: "E", text: "Errado", why: "Não depende." },
        ],
        answer: "C",
        explanation: "Comentário certo ou errado.",
      }),
      draftNotes: add(
        questionRun.id,
        "question",
        "multiple_choice",
        question("Questão de notas", ["A", "B", "C"], "A"),
        { chunkId: 15, sourceTitle: "Notas de geologia", sourcePage: null },
      ),
      draftPicture: add(
        questionRun.id,
        "question",
        "multiple_choice",
        question("Questão com imagem", ["A", "B"], "A", {
          images: { statement: [{ hash: "a".repeat(64) }] },
        }),
      ),
      approvedMc: add(
        questionRun.id,
        "question",
        "multiple_choice",
        question("Questão aprovada", ["A", "B", "C", "D"], "C"),
        { status: "approved", approvedAt: stamp },
      ),
    };
    return {
      cardRun: cardRun.id,
      questionRun: questionRun.id,
      emptyRun: emptyRun.id,
      cards,
      questions,
    };
  } finally {
    void session.close();
  }
}

type Call = (
  channel: string,
  input: Record<string, unknown>,
  note: string,
  rows?: boolean,
) => Promise<void>;

async function run(
  source: string,
  body: (call: Call, ids: ReviewSeeded) => Promise<void>,
  ids: ReviewSeeded,
) {
  return scenario(
    source,
    0,
    async (session) => {
      const steps: Step[] = [];
      let minutes = 0;
      const call: Call = async (channel, input, note, rows = false) => {
        minutes += 1;
        const at = new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString();
        steps.push(
          await record(session, at, 0, channel, input, {
            note,
            ...(rows ? { rows: reviewRows } : {}),
          }),
        );
      };
      await body(call, ids);
      return steps;
    },
    REVIEW_FOLDER,
  );
}

function readingScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      await call("generation:list", w, "the generations a person can review, newest first");
      await call("review:list", { ...w, runId: 999 }, "a generation that does not exist");
      await call("review:list", { ...w, runId: id.cardRun }, "every item of the card generation");
      await call("review:list", { ...w, runId: id.cardRun, status: "draft" }, "only the drafts");
      await call(
        "review:list",
        { ...w, runId: id.questionRun, status: "approved" },
        "only the approved questions",
      );
      await call(
        "review:list",
        { ...w, runId: id.questionRun, status: "discarded" },
        "no discarded questions",
      );
      await call("review:list", { ...w, runId: id.emptyRun }, "a generation with no items");
      await call("review:get", { ...w, itemId: 99999 }, "an item that does not exist");
      await call(
        "review:get",
        { ...w, itemId: id.cards.draftQa },
        "an item of a PDF, with the text of its chunk",
      );
      await call(
        "review:get",
        { ...w, itemId: id.questions.draftNotes },
        "an item of a text material",
      );
      await call("review:get", { ...w, itemId: id.cards.noSource }, "an item with no chunk");
      await call(
        "review:get",
        { ...w, itemId: id.questions.draftPicture },
        "a question that carries a picture",
      );
    },
    ids,
  );
}

function decidingScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      const c = id.cards;
      await call(
        "review:approve",
        { ...w, ids: [c.draftQa, c.approvedQa, 99999, c.draftQa] },
        "a draft, an approved item, a missing one and a repeat",
        true,
      );
      await call(
        "review:discard",
        { ...w, ids: [c.draftTopic, c.draftQa, c.discardedWasDraft] },
        "a draft, an approved and a discarded",
        true,
      );
      await call(
        "review:approveAll",
        { ...w, runId: id.cardRun },
        "every draft left of the card generation",
        true,
      );
      await call(
        "review:approveAll",
        { ...w, runId: id.emptyRun },
        "a generation with nothing to approve",
        true,
      );
      await call("review:approveAll", { ...w, runId: 999 }, "a generation that does not exist");
      await call("review:discardApproved", { ...w, itemId: 99999 }, "an item that does not exist");
      await call(
        "review:discardApproved",
        { ...w, itemId: c.draftCloze },
        "an item that is not approved",
        true,
      );
      await call(
        "review:discardApproved",
        { ...w, itemId: c.approvedQa },
        "an approved item",
        true,
      );
      await call("review:restore", { ...w, itemId: 99999 }, "an item that does not exist");
      await call(
        "review:restore",
        { ...w, itemId: c.draftTrueFalse },
        "an item that is not discarded",
        true,
      );
      await call(
        "review:restore",
        { ...w, itemId: c.discardedWasApproved },
        "one that had been approved",
        true,
      );
      await call(
        "review:restore",
        { ...w, itemId: c.discardedWasDraft },
        "one that had been a draft",
        true,
      );
    },
    ids,
  );
}

function editingScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      const c = id.cards;
      const q = id.questions;
      await call(
        "review:edit",
        { ...w, itemId: 99999, front: "a", back: "b", topic: null },
        "an item that does not exist",
      );
      await call(
        "review:edit",
        { ...w, itemId: c.discardedWasDraft, front: "a", back: "b", topic: null },
        "a discarded item",
      );
      await call(
        "review:edit",
        { ...w, itemId: c.draftQa, front: "   ", back: "b", topic: null },
        "an empty front",
        true,
      );
      await call(
        "review:edit",
        { ...w, itemId: c.draftQa, front: "a", back: " ", topic: null },
        "an empty back",
        true,
      );
      await call(
        "review:edit",
        { ...w, itemId: c.draftCloze, front: "Sem lacuna", back: "", topic: null },
        "a cloze without a gap",
        true,
      );
      await call(
        "review:edit",
        { ...w, itemId: c.draftTrueFalse, front: "Afirmação", back: "Talvez", topic: null },
        "a true or false without a verdict",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: c.draftQa,
          front: "O que é uma célula?",
          back: "A unidade básica da vida.",
          topic: null,
        },
        "nothing changed",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: c.draftQa,
          front: "  O que é   uma célula viva?  ",
          back: " A unidade da vida. ",
          topic: "  Citologia  ",
        },
        "new text and a new topic",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: c.draftTopic,
          front: "Onde nasce a energia?",
          back: "Na mitocôndria.",
          topic: "citologia",
        },
        "a topic that exists with other letters",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: c.draftTopic,
          front: "Onde nasce a energia?",
          back: "Na mitocôndria.",
          topic: "",
        },
        "an empty topic removes it",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: c.draftTrueFalse,
          front: "A osmose move água.",
          back: "Falso. Pela membrana.",
          topic: null,
        },
        "a verdict that changes",
        true,
      );
      const options = (keys: string[], texts?: string[]) =>
        keys.map((key, index) => ({
          key,
          text: texts?.[index] ?? `Nova ${key}`,
          why: `Por quê ${key}`,
        }));
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftMc,
          front: "Questão A",
          back: "Comentário",
          topic: null,
          options: options(["A", "B", "D", "C"]),
        },
        "options with other letters",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftMc,
          front: "Questão A",
          back: "Comentário",
          topic: null,
          options: options(["A", "B", "C", "D"], ["x", "", "z", "w"]),
        },
        "an empty option",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftMc,
          front: "Questão A",
          back: "Comentário",
          topic: null,
          options: options(["A", "B", "C", "D"], ["x", "X ", "z", "w"]),
        },
        "two equal options",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftMc,
          front: "Questão A",
          back: "Comentário",
          topic: null,
          options: [{ key: "A", text: "x", why: " " }, ...options(["B", "C", "D"])],
        },
        "an empty justification",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftMc,
          front: "Questão A",
          back: "Comentário",
          topic: null,
          answer: "Z",
        },
        "an answer that is not an option",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftMc,
          front: "Questão reescrita",
          back: "Novo comentário",
          topic: "Citologia",
          options: options(["A", "B", "C", "D"]),
          answer: "D",
        },
        "everything rewritten",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.draftCertoErrado,
          front: "A osmose depende de membrana.",
          back: "Comentário certo ou errado.",
          topic: null,
          options: [
            { key: "C", text: "Mudou", why: "x" },
            { key: "E", text: "Mudou", why: "y" },
          ],
          answer: "E",
        },
        "true or false options do not change, the verdict does",
        true,
      );
      await call(
        "review:edit",
        { ...w, itemId: q.draftPicture, front: "", back: "Comentário", topic: null },
        "a statement that is only a picture",
        true,
      );
      await call(
        "review:edit",
        {
          ...w,
          itemId: q.approvedMc,
          front: "Aprovada e editada",
          back: "Comentário",
          topic: null,
        },
        "an approved item",
        true,
      );
    },
    ids,
  );
}

function bulkScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      const c = id.cards;
      const q = id.questions;
      await call(
        "items:bulk",
        {
          ...w,
          ids: [c.draftQa, c.draftTopic, 99999, c.draftQa],
          action: "topic",
          topic: "Citologia",
        },
        "a topic for many, a missing one and a repeat",
        true,
      );
      await call(
        "items:bulk",
        { ...w, ids: [c.draftQa], action: "topic", topic: null },
        "null removes the topic",
        true,
      );
      await call(
        "items:bulk",
        { ...w, ids: [c.draftQa], action: "topic", topic: "   " },
        "a blank topic removes it too",
        true,
      );
      await call(
        "items:bulk",
        { ...w, ids: [c.draftCloze, c.approvedQa, c.discardedWasDraft], action: "approve" },
        "a draft, an approved and a discarded",
        true,
      );
      await call(
        "items:bulk",
        { ...w, ids: [c.draftTrueFalse, c.draftCloze, q.approvedMc, q.draftMc], action: "discard" },
        "drafts and approved ones",
        true,
      );
      await call(
        "items:bulk",
        {
          ...w,
          ids: [c.draftTrueFalse, c.discardedWasApproved, c.discardedWasDraft, c.approvedQa],
          action: "restore",
        },
        "discarded ones and one that is not",
        true,
      );
    },
    ids,
  );
}

export interface ReviewBuild {
  manifest: Record<string, unknown>;
  scenarios: Record<string, unknown>;
}

/** Builds `db/review` from the library workspace and records the review steps. */
export async function buildReview(outDir: string, libraryDir: string): Promise<ReviewBuild> {
  const work = mkdtempSync(join(tmpdir(), "mind-review-"));
  try {
    cpSync(libraryDir, work, { recursive: true });
    const seeded = seedReview(work);
    const stage = mkdtempSync(join(tmpdir(), "mind-review-out-"));
    mkdirSync(join(stage, "workspaces", REVIEW_FOLDER), { recursive: true });
    finalize(
      join(work, "workspaces", FOLDER, "workspace.db"),
      join(stage, "workspaces", REVIEW_FOLDER, "workspace.db"),
      () => undefined,
    );
    finalize(join(work, "app.db"), join(stage, "app.db"), () => undefined);
    for (const leftover of ["workspace.db-wal", "workspace.db-shm"]) {
      rmSync(join(stage, "workspaces", REVIEW_FOLDER, leftover), { force: true });
    }
    const target = join(outDir, "db", "review");
    rmSync(target, { recursive: true, force: true });
    mkdirSync(join(outDir, "db"), { recursive: true });
    cpSync(stage, target, { recursive: true });
    rmSync(stage, { recursive: true, force: true });

    const check = new Database(join(target, "workspaces", REVIEW_FOLDER, "workspace.db"), {
      readonly: true,
    });
    const counts = {
      items: (check.prepare("SELECT COUNT(*) AS n FROM item").get() as { n: number }).n,
      runs: (check.prepare("SELECT COUNT(*) AS n FROM generation_run").get() as { n: number }).n,
    };
    check.close();

    const scenarios = {
      reading: await readingScenario(target, seeded),
      deciding: await decidingScenario(target, seeded),
      editing: await editingScenario(target, seeded),
      bulk: await bulkScenario(target, seeded),
    };
    return {
      manifest: {
        workspace: { id: 1, name: "Study workspace", folder: REVIEW_FOLDER },
        now: STUDY_NOW,
        seeded,
        migrations: {
          app: appMigrations.map((migration) => migration.id),
          workspace: workspaceMigrations.map((migration) => migration.id),
        },
        counts,
        files: {
          "app.db": sha256(join(target, "app.db")),
          [`workspaces/${REVIEW_FOLDER}/workspace.db`]: sha256(
            join(target, "workspaces", REVIEW_FOLDER, "workspace.db"),
          ),
        },
      },
      scenarios,
    };
  } finally {
    rmSync(work, { recursive: true, force: true });
  }
}
