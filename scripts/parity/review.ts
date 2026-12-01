/*
 * Filename: review.ts
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { cpSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { createHash } from "node:crypto";
import { crc32, deflateSync } from "node:zlib";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { appMigrations, workspaceMigrations } from "../../src/core/db/migrations.js";
import { generationRun, image, item } from "../../src/core/db/workspace-schema.js";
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
      `SELECT id, run_id AS runId, kind, subtype, status, edited, topic_id AS topicId, approved_at AS approvedAt,
         payload_json AS payloadJson, chunk_id AS chunkId, source_title AS sourceTitle, source_page AS sourcePage,
         quote, origin FROM item WHERE run_id IN (SELECT id FROM generation_run WHERE id >= 5) ORDER BY id`,
    )
    .all(),
  runs: db
    .prepare(
      `SELECT id, kind, subtype, material_id AS materialId, model, status, approved,
         approved_unedited AS approvedUnedited, discarded_review AS discardedReview
         FROM generation_run WHERE id >= 5 ORDER BY id`,
    )
    .all(),
  topics: db.prepare("SELECT id, name FROM topic ORDER BY id").all(),
  images: db
    .prepare("SELECT hash, ext, mime, bytes, width, height, animated FROM image ORDER BY hash")
    .all(),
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

/** A 32 by 32 picture of two colours: the one picture the review database stores. */
export const PICTURE_PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAQ0lEQVR42u3UMREAIAwDQIRVCYoRgRdwUAaO68APGXP5KW1GrCzRR5rbfgMAACgHvB449QEAAOoBnhAAAMATAgB8D9hd+WCIq5kpzwAAAABJRU5ErkJggg==",
  "base64",
);
export const PICTURE_HASH = createHash("sha256").update(PICTURE_PNG).digest("hex");

/** A plain PNG of one colour, made here so the second picture is a real file too. */
function solidPng(size: number, [r, g, b]: [number, number, number]): Buffer {
  const chunk = (type: string, data: Buffer) => {
    const head = Buffer.alloc(4);
    head.writeUInt32BE(data.length);
    const body = Buffer.concat([Buffer.from(type, "latin1"), data]);
    const tail = Buffer.alloc(4);
    tail.writeUInt32BE(crc32(body));
    return Buffer.concat([head, body, tail]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(size, 0);
  header.writeUInt32BE(size, 4);
  header.set([8, 2, 0, 0, 0], 8);
  const row = Buffer.concat([Buffer.from([0]), Buffer.from(Array(size).fill([r, g, b]).flat())]);
  const raw = Buffer.concat(Array(size).fill(row));
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", header),
    chunk("IDAT", deflateSync(raw)),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

/** A second picture file with no row in `image`: `image:stats` gives it one. */
const SPARE = solidPng(16, [40, 160, 80]);
export const SPARE_HASH = createHash("sha256").update(SPARE).digest("hex");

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
    const imagesDir = join(dataDir, "workspaces", FOLDER, "files", "images");
    mkdirSync(imagesDir, { recursive: true });
    writeFileSync(join(imagesDir, `${PICTURE_HASH}.png`), PICTURE_PNG);
    writeFileSync(join(imagesDir, `${SPARE_HASH}.png`), SPARE);
    db.insert(image)
      .values({
        hash: PICTURE_HASH,
        ext: "png",
        mime: "image/png",
        bytes: PICTURE_PNG.length,
        width: 32,
        height: 32,
        animated: false,
        createdAt: stamp,
      })
      .run();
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
          images: { statement: [{ hash: PICTURE_HASH, alt: "Xadrez vermelho e azul" }] },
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

const sourceCard = (front: string) => ({ kind: "card", subtype: "qa", front, back: "b" });

function imagesScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call) => {
      await call("image:get", { ...w, hash: PICTURE_HASH }, "a stored picture");
      await call("image:get", { ...w, hash: "b".repeat(64) }, "a picture that is not stored");
      await call(
        "review:get",
        { ...w, itemId: ids.questions.draftPicture },
        "an item that points to the stored picture",
      );
      await call("image:stats", w, "a file with no row gets one, and nothing is used twice", true);
      await call("image:sweep", w, "nothing old enough to remove", true);
      await call(
        "image:sweep",
        { ...w, now: true },
        "removing every unused picture right now",
        true,
      );
    },
    ids,
  );
}

function picturesScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call) => {
      const ref = { hash: PICTURE_HASH, alt: "Xadrez" };
      const card = (name: string) => ids.cards[name] as number;
      const asked = (name: string) => ids.questions[name] as number;
      const edit = (
        itemId: number,
        front: string,
        back: string,
        extra: object,
        note: string,
        rows = false,
      ) => call("review:edit", { ...w, itemId, front, back, topic: null, ...extra }, note, rows);
      await edit(
        card("draftQa"),
        "O que é?",
        "Uma célula.",
        { images: { front: [ref] } },
        "a picture on the front",
        true,
      );
      await edit(
        card("draftQa"),
        "O que é?",
        "Uma célula.",
        { images: { front: [{ hash: "c".repeat(64) }] } },
        "a picture that is not stored",
      );
      await edit(
        card("draftQa"),
        "",
        "Uma célula.",
        { images: { front: [ref] } },
        "a front that is only a picture",
        true,
      );
      await edit(
        card("draftQa"),
        "",
        "Uma célula.",
        { images: {} },
        "taking the picture out leaves an empty front",
      );
      await edit(
        card("draftQa"),
        "Voltou",
        "Uma célula.",
        { images: {} },
        "taking every picture out",
        true,
      );
      await edit(
        card("draftTopic"),
        "Onde nasce a energia?",
        "Na mitocôndria.",
        {},
        "no change to the pictures keeps them",
        true,
      );
      await edit(
        asked("draftPicture"),
        "Questão com imagem",
        "Comentário",
        {},
        "a question keeps its picture",
        true,
      );
      await edit(
        asked("draftMc"),
        "Questão A",
        "Comentário de Questão A",
        {
          options: [
            { key: "A", text: "", why: "a" },
            { key: "B", text: "", why: "b" },
            { key: "C", text: "c", why: "c" },
            { key: "D", text: "d", why: "d" },
          ],
          images: { "option.A": [ref], "option.B": [{ hash: SPARE_HASH }] },
        },
        "options that are only pictures",
        true,
      );
      await edit(
        asked("draftMc"),
        "Questão A",
        "Comentário de Questão A",
        {
          options: [
            { key: "A", text: "", why: "a" },
            { key: "B", text: "", why: "b" },
            { key: "C", text: "c", why: "c" },
            { key: "D", text: "d", why: "d" },
          ],
          images: { "option.A": [ref], "option.B": [ref] },
        },
        "two options with the same picture",
      );
      const create = (draft: object, note: string, rows = false) =>
        call("items:create", { ...w, draft, topic: null, origin: "manual" }, note, rows);
      await create(
        { kind: "card", subtype: "qa", front: "", back: "Resposta", images: { front: [ref] } },
        "a card whose front is a picture",
        true,
      );
      await create(
        {
          kind: "card",
          subtype: "qa",
          front: "a",
          back: "b",
          images: { back: [{ hash: "d".repeat(64) }] },
        },
        "a card with a picture that is not stored",
      );
      await create(
        {
          kind: "question",
          subtype: "multiple_choice",
          statement: "Qual figura?",
          options: [
            { key: "A", text: "", why: "a" },
            { key: "B", text: "outra", why: "b" },
          ],
          answer: "A",
          explanation: "",
          // keys in alphabetical order: the recorded input is stored sorted, and the order is kept as given
          images: { explanation: [ref], "option.A": [ref], statement: [ref] },
        },
        "a question with pictures on the statement, an option and the comment",
        true,
      );
    },
    ids,
  );
}

function authoringScenario(source: string, ids: ReviewSeeded): Promise<Step[]> {
  return run(
    source,
    async (call) => {
      const mc = (over: Record<string, unknown> = {}) => ({
        kind: "question",
        subtype: "multiple_choice",
        statement: "Qual organela produz energia?",
        options: [
          { key: "A", text: "Mitocôndria", why: "Produz ATP." },
          { key: "B", text: "Ribossomo", why: "Faz proteínas." },
        ],
        answer: "A",
        explanation: "A mitocôndria faz a respiração celular.",
        ...over,
      });
      const bad = (draft: Record<string, unknown>, note: string) =>
        call("items:create", { ...w, draft, topic: null, origin: "manual" }, note);
      await call(
        "source:resolve",
        { ...w, materialId: 99999, page: 1, text: "x" },
        "a material that does not exist",
      );
      await call(
        "source:resolve",
        { ...w, materialId: 4, page: 1, text: "  a MITOCÔNDRIA   produz energia na forma de ATP " },
        "the whole text, with other spacing and case",
      );
      await call(
        "source:resolve",
        {
          ...w,
          materialId: 4,
          page: 1,
          text: "A mitocôndria produz energia na forma de ATP e também troca de cor.",
        },
        "only the beginning is in the chunk",
      );
      await call(
        "source:resolve",
        { ...w, materialId: 4, page: 1, text: "Nada disto está no material." },
        "text that is not in the material",
      );
      await call(
        "source:resolve",
        { ...w, materialId: 4, page: 3, text: "A mitocôndria produz energia na forma de ATP" },
        "the text is on another page",
      );
      await call(
        "source:resolve",
        {
          ...w,
          materialId: 5,
          page: null,
          text: "As rochas ígneas nascem do resfriamento do magma.",
        },
        "a material without pages",
      );
      await bad(sourceCard("   "), "an empty front");
      await bad({ ...sourceCard("a"), back: "" }, "an empty back");
      await bad({ ...sourceCard("sem lacuna"), subtype: "cloze", back: "" }, "a cloze with no gap");
      await bad(
        { ...sourceCard("Afirmação"), subtype: "true_false", back: "Talvez" },
        "no verdict",
      );
      await bad(mc({ statement: " " }), "an empty statement");
      await bad(mc({ options: [{ key: "A", text: "x", why: "y" }] }), "one option only");
      await bad(
        mc({
          options: [
            { key: "A", text: "x", why: "y" },
            { key: "C", text: "z", why: "w" },
          ],
        }),
        "letters out of order",
      );
      await bad(
        mc({
          options: [
            { key: "A", text: "Igual", why: "y" },
            { key: "B", text: " igual ", why: "w" },
          ],
        }),
        "two equal options",
      );
      await bad(
        mc({
          options: [
            { key: "A", text: "x", why: " " },
            { key: "B", text: "z", why: "w" },
          ],
        }),
        "an option with no reason",
      );
      await bad(mc({ answer: "D" }), "an answer that is not an option");
      await bad(mc({ explanation: "" }), "an empty explanation");
      await bad({ ...mc(), subtype: "certo_errado" }, "certo ou errado with alternatives");
      await bad(
        { ...mc({ options: [], answer: "X" }), subtype: "certo_errado" },
        "certo ou errado with a wrong verdict",
      );
      await call(
        "items:create",
        {
          ...w,
          draft: sourceCard("O que é uma célula?"),
          topic: " Citologia  básica ",
          origin: "manual",
        },
        "a card with a new topic",
        true,
      );
      await call(
        "items:create",
        {
          ...w,
          draft: { ...sourceCard("Onde nasce a energia?"), back: " Na mitocôndria. " },
          topic: "biology",
          origin: "manual",
          source: { materialId: 4, page: 1, quote: "A mitocôndria produz energia na forma de ATP" },
        },
        "a card with a source and a topic that exists",
        true,
      );
      await call(
        "items:create",
        {
          ...w,
          draft: sourceCard("Fonte que não casa"),
          topic: null,
          origin: "reader",
          source: { materialId: 4, page: 2, quote: "Texto que não está nesta página" },
        },
        "a source the material does not have",
        true,
      );
      await call(
        "items:create",
        {
          ...w,
          draft: sourceCard("Material inexistente"),
          topic: null,
          origin: "manual",
          source: { materialId: 99999, page: 1, quote: "x" },
        },
        "a source of a material that does not exist",
      );
      await call(
        "items:create",
        { ...w, draft: mc(), topic: "Mitocôndria", origin: "manual" },
        "a multiple choice question",
        true,
      );
      await call(
        "items:create",
        {
          ...w,
          draft: {
            kind: "question",
            subtype: "certo_errado",
            statement: "A célula é a unidade da vida.",
            options: [],
            answer: "C",
            explanation: "Sim.",
          },
          topic: null,
          origin: "reader",
        },
        "a certo ou errado question",
        true,
      );
      await call(
        "items:create",
        {
          ...w,
          draft: { ...sourceCard("Comparar A e B"), subtype: "compare" },
          topic: null,
          origin: "manual",
        },
        "a comparison card",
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
    cpSync(
      join(work, "workspaces", FOLDER, "files"),
      join(stage, "workspaces", REVIEW_FOLDER, "files"),
      { recursive: true },
    );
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
      authoring: await authoringScenario(target, seeded),
      images: await imagesScenario(target, seeded),
      pictures: await picturesScenario(target, seeded),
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
          [`workspaces/${REVIEW_FOLDER}/files/images/${PICTURE_HASH}.png`]: sha256(
            join(target, "workspaces", REVIEW_FOLDER, "files", "images", `${PICTURE_HASH}.png`),
          ),
          [`workspaces/${REVIEW_FOLDER}/files/images/${SPARE_HASH}.png`]: sha256(
            join(target, "workspaces", REVIEW_FOLDER, "files", "images", `${SPARE_HASH}.png`),
          ),
        },
      },
      scenarios,
    };
  } finally {
    rmSync(work, { recursive: true, force: true });
  }
}
