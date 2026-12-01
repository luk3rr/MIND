/*
 * Filename: library.ts
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { cpSync, mkdirSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { appMigrations, workspaceMigrations } from "../../src/core/db/migrations.js";
import { chunk, job, material } from "../../src/core/db/workspace-schema.js";
import { finalize } from "./sample.js";
import { DAY, FOLDER, MINUTE, STUDY_NOW, openSession, record, scenario, sha256 } from "./study.js";
import type { Rows, Step } from "./study.js";

const LIBRARY_FOLDER = "study";
const w = { workspaceId: 1 };

const ROLES = ["concept", "example", "exam_question", "motivating_text", "commentary", "other"];

/** The text of the chunks of the analyzed material: invented, with accents so the search has something to fold. */
const CELL_TEXT = [
  "A célula é a unidade básica da vida. Toda célula vem de outra célula.",
  "A mitocôndria produz energia na forma de ATP por respiração celular.",
  "Exemplo: uma célula muscular tem muitas mitocôndrias porque gasta muita energia.",
  "Questão 1. Qual organela produz ATP? (A) núcleo (B) mitocôndria (C) ribossomo",
  "O núcleo guarda o material genético e controla a atividade da célula.",
  "Os ribossomos montam proteínas a partir do RNA mensageiro.",
  "Comentário: a membrana plasmática controla a entrada e a saída de substâncias.",
  "Motivação: por que algumas células vivem anos e outras apenas dias?",
  "A osmose é a passagem de água por uma membrana semipermeável.",
  "Exemplo: uma hemácia em água pura incha e pode estourar.",
  "Questão 2. O que acontece com uma hemácia em solução muito salgada?",
  "Resumo do capítulo: célula, membrana, núcleo e organelas.",
];

const NOTES_TEXT = [
  "As rochas ígneas nascem do resfriamento do magma.",
  "As rochas sedimentares se formam pelo acúmulo de sedimentos.",
  "As rochas metamórficas vêm da transformação de outras rochas por calor e pressão.",
  "O ciclo das rochas liga os três tipos entre si.",
  "A erosão desgasta o relevo e leva sedimentos para as bacias.",
  "Um vulcão é uma abertura por onde o magma chega à superfície.",
];

export interface LibrarySeeded {
  analyzed: number;
  notes: number;
  failed: number;
  analyzing: number;
}

/** What the material rows hold after a write step. */
const materialRows: Rows = (db) => ({
  kind: "library-materials",
  material: db
    .prepare(
      `SELECT id, title, subject_user AS subjectUser, subject_inferred AS subjectInferred, analyzed_at AS analyzedAt
         FROM material ORDER BY id`,
    )
    .all(),
  chunkCount: (db.prepare("SELECT COUNT(*) AS n FROM chunk").get() as { n: number }).n,
  sourceTitles: db
    .prepare("SELECT id, source_title AS sourceTitle FROM item ORDER BY id LIMIT 8")
    .all(),
});

const chunkRows =
  (materialId: number): Rows =>
  (db) => ({
    kind: "library-chunks",
    materialId,
    chunks: db
      .prepare(
        `SELECT id, ordinal, role, starts_unit AS startsUnit, unit FROM chunk
          WHERE material_id = ? ORDER BY ordinal`,
      )
      .all(materialId),
  });

/**
 * Adds to a copy of the practice workspace what the library scenarios need: an analyzed material with twelve
 * chunks (roles and units), a plain text one with six chunks that was never analyzed, one whose import failed
 * and one whose analysis is running. Everything is invented.
 */
function seedLibrary(dataDir: string): LibrarySeeded {
  const session = openSession(dataDir, { ms: Date.parse(STUDY_NOW) - DAY, tz: 0 });
  try {
    const { connection } = session.core.registry.open(1);
    const db = connection.db;
    const stamp = new Date(Date.parse(STUDY_NOW) - 3 * DAY).toISOString();
    const makeJob = (state: string, progress: number, errorCode: string | null = null) =>
      db
        .insert(job)
        .values({
          type: "analysis",
          state,
          progress,
          createdAt: stamp,
          message: "",
          errorCode,
          errorDetail: errorCode ? "Detalhe do erro." : null,
        })
        .returning()
        .get();
    // A running job would be marked as interrupted when the core opens, so the states a person can see are made directly.
    const analysisJob = makeJob("done", 1);
    const runningJob = makeJob("failed", 0.4, "INTERRUPTED");
    const pausedJob = makeJob("failed", 0.5, "MONTHLY_LIMIT_REACHED");
    const cancelledJob = makeJob("cancelled", 0.2);
    const analyzed = db
      .insert(material)
      .values({
        title: "Biologia celular",
        kind: "pdf",
        filename: "biologia-celular.pdf",
        storedPath: "files/biologia-celular/original.pdf",
        status: "indexed",
        pageCount: 12,
        charCount: CELL_TEXT.join("").length,
        subjectInferred: "Biologia",
        analysisJobId: analysisJob.id,
        analyzedAt: stamp,
        createdAt: stamp,
      })
      .returning()
      .get();
    const roles = [
      "concept",
      "concept",
      "example",
      "exam_question",
      "concept",
      "concept",
      "commentary",
      "motivating_text",
      "concept",
      "example",
      "exam_question",
      "other",
    ];
    let unit = 0;
    CELL_TEXT.forEach((text, index) => {
      const opens = index === 0 || roles[index] !== "example";
      if (opens) unit += 1;
      db.insert(chunk)
        .values({
          materialId: analyzed.id,
          ordinal: index + 1,
          page: Math.floor(index / 2) + 1,
          section: index < 6 ? "A célula" : "Membrana e osmose",
          text,
          role: roles[index] as string,
          startsUnit: opens ? 1 : 0,
          unit,
        })
        .run();
    });
    const notes = db
      .insert(material)
      .values({
        title: "Notas de geologia",
        kind: "markdown",
        filename: "geologia.md",
        storedPath: "files/geologia/original.md",
        status: "indexed",
        charCount: NOTES_TEXT.join("").length,
        subjectUser: "Geologia geral",
        createdAt: new Date(Date.parse(stamp) + MINUTE).toISOString(),
      })
      .returning()
      .get();
    NOTES_TEXT.forEach((text, index) => {
      db.insert(chunk)
        .values({ materialId: notes.id, ordinal: index + 1, page: null, section: null, text })
        .run();
    });
    const failed = db
      .insert(material)
      .values({
        title: "Arquivo corrompido",
        kind: "pdf",
        filename: "quebrado.pdf",
        storedPath: "files/quebrado/original.pdf",
        status: "failed",
        errorCode: "EXTRACTION_FAILED",
        errorDetail: "Não foi possível ler o arquivo.",
        createdAt: new Date(Date.parse(stamp) + 2 * MINUTE).toISOString(),
      })
      .returning()
      .get();
    const analyzing = db
      .insert(material)
      .values({
        title: "Apostila em análise",
        kind: "text",
        filename: "apostila.txt",
        storedPath: "files/apostila/original.txt",
        status: "indexed",
        analysisJobId: runningJob.id,
        createdAt: new Date(Date.parse(stamp) + 3 * MINUTE).toISOString(),
      })
      .returning()
      .get();
    for (const [title, jobId] of [
      ["Apostila pausada", pausedJob.id],
      ["Apostila cancelada", cancelledJob.id],
    ] as const) {
      db.insert(material)
        .values({
          title,
          kind: "text",
          filename: `${title}.txt`,
          storedPath: `files/${title}/original.txt`,
          status: "indexed",
          analysisJobId: jobId,
          createdAt: new Date(Date.parse(stamp) + 4 * MINUTE).toISOString(),
        })
        .run();
    }
    db.insert(chunk)
      .values({
        materialId: analyzing.id,
        ordinal: 1,
        page: 1,
        section: null,
        text: "Texto da apostila em análise.",
      })
      .run();
    return { analyzed: analyzed.id, notes: notes.id, failed: failed.id, analyzing: analyzing.id };
  } finally {
    void session.close();
  }
}

const at = (minutes: number): string =>
  new Date(Date.parse(STUDY_NOW) + minutes * MINUTE).toISOString();

type Call = (
  channel: string,
  input: Record<string, unknown>,
  note: string,
  rows?: Rows,
) => Promise<void>;

async function run(
  source: string,
  body: (call: Call, ids: LibrarySeeded) => Promise<void>,
  ids: LibrarySeeded,
): Promise<Step[]> {
  return scenario(
    source,
    0,
    async (session) => {
      const steps: Step[] = [];
      let minutes = 0;
      const call: Call = async (channel, input, note, rows) => {
        minutes += 1;
        steps.push(
          await record(session, at(minutes), 0, channel, input, {
            note,
            ...(rows ? { rows } : {}),
          }),
        );
      };
      await body(call, ids);
      return steps;
    },
    LIBRARY_FOLDER,
  );
}

/** Listing, renaming, naming the subject and deleting materials. */
function materialsScenario(source: string, ids: LibrarySeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      await call("material:list", w, "the materials, newest first");
      await call(
        "material:rename",
        { ...w, id: id.notes, title: "   " },
        "an empty title",
        materialRows,
      );
      await call(
        "material:rename",
        { ...w, id: id.notes, title: "x".repeat(201) },
        "a very long title",
        materialRows,
      );
      await call(
        "material:rename",
        { ...w, id: 999, title: "Qualquer" },
        "a material that does not exist",
      );
      await call(
        "material:rename",
        { ...w, id: id.analyzed, title: "  Biologia   celular  II " },
        "spaces are collapsed and the titles of the items follow",
        materialRows,
      );
      await call(
        "material:setSubject",
        { ...w, id: id.notes, subject: "x".repeat(201) },
        "a subject that is too long",
        materialRows,
      );
      await call(
        "material:setSubject",
        { ...w, id: id.analyzed, subject: "  Citologia   geral " },
        "a subject the person names",
        materialRows,
      );
      await call(
        "material:setSubject",
        { ...w, id: id.notes, subject: "" },
        "an empty subject goes back to the title",
        materialRows,
      );
      await call(
        "material:setSubject",
        { ...w, id: id.analyzed, subject: null },
        "null goes back to the inferred subject",
        materialRows,
      );
      await call(
        "material:setSubject",
        { ...w, id: 999, subject: "Nada" },
        "a material that does not exist",
      );
      await call("material:delete", { ...w, id: 999 }, "deleting a material that does not exist");
      await call(
        "material:delete",
        { ...w, id: id.failed },
        "deleting a material with no chunks",
        materialRows,
      );
      await call(
        "material:delete",
        { ...w, id: id.notes },
        "deleting a material with chunks",
        materialRows,
      );
      await call(
        "material:search",
        { ...w, query: "geologia" },
        "nothing of the deleted material is found",
      );
      await call("material:list", w, "what is left");
    },
    ids,
  );
}

/** Reading the chunks of a material in pages, by role and around a chunk. */
function chunksScenario(source: string, ids: LibrarySeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed },
        "the first page with the default size",
      );
      await call("material:chunks", { ...w, materialId: id.analyzed, limit: 5 }, "five chunks");
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 5, offset: 5 },
        "the next five",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 5, offset: 10 },
        "the last page, shorter",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 5, offset: 99 },
        "an offset past the end",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 5, chunkId: 9 },
        "the page that holds a chunk",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 5, chunkId: 1 },
        "a chunk of another material",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, role: "concept" },
        "only the concepts",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, role: "exam_question", limit: 1 },
        "exam questions one at a time",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.notes, role: "none" },
        "the chunks with no role",
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzing },
        "a material being analyzed",
      );
      await call("material:chunks", { ...w, materialId: id.failed }, "a material with no chunks");
      await call("material:chunks", { ...w, materialId: 999 }, "a material that does not exist");
    },
    ids,
  );
}

/** Correcting the role and the unit of a chunk. */
function labelsScenario(source: string, ids: LibrarySeeded): Promise<Step[]> {
  return run(
    source,
    async (call, id) => {
      const first = 3; // the first chunk of the analyzed material has the lowest id after the practice ones
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 12 },
        "the chunks before any correction",
      );
      await call(
        "material:setChunkLabel",
        { ...w, chunkId: 999, role: "concept" },
        "a chunk that does not exist",
      );
      await call("material:setChunkLabel", { ...w, chunkId: first }, "no role and no unit given");
      await call(
        "material:setChunkLabel",
        { ...w, chunkId: 15 + 1, role: "concept" },
        "a chunk of a material never analyzed",
      );
      await call(
        "material:setChunkLabel",
        { ...w, chunkId: first + 2, role: "concept" },
        "another role",
        chunkRows(id.analyzed),
      );
      await call(
        "material:setChunkLabel",
        { ...w, chunkId: first + 4, startsUnit: false },
        "a chunk stops opening a unit",
        chunkRows(id.analyzed),
      );
      await call(
        "material:setChunkLabel",
        { ...w, chunkId: first, startsUnit: false },
        "the first chunk always opens a unit",
        chunkRows(id.analyzed),
      );
      await call(
        "material:setChunkLabel",
        { ...w, chunkId: first + 6, role: "other", startsUnit: true },
        "both at once",
        chunkRows(id.analyzed),
      );
      await call(
        "material:chunks",
        { ...w, materialId: id.analyzed, limit: 12 },
        "the chunks after the corrections",
      );
    },
    ids,
  );
}

/** Searching the chunks: terms, accents, limits and the ranking. */
function searchScenario(source: string, ids: LibrarySeeded): Promise<Step[]> {
  return run(
    source,
    async (call) => {
      await call("material:search", { ...w, query: "mitocôndria" }, "one term");
      await call(
        "material:search",
        { ...w, query: "mitocondria" },
        "the same term without the accent",
      );
      await call("material:search", { ...w, query: "célula energia" }, "two terms joined by OR");
      await call("material:search", { ...w, query: "célula", limit: 2 }, "a limit");
      await call(
        "material:search",
        { ...w, query: "membrana semipermeável" },
        "terms from two chunks",
      );
      await call("material:search", { ...w, query: "magma" }, "a term of another material");
      await call("material:search", { ...w, query: "   " }, "a blank query");
      await call("material:search", { ...w, query: "?!..." }, "only punctuation");
      await call("material:search", { ...w, query: "inexistente" }, "no hits");
      await call(
        "material:search",
        { ...w, query: 'rochas "ígneas" OR' },
        "quotes and operators are only text",
      );
      await call("material:search", { ...w, query: "x".repeat(501) }, "a query that is too long");
      await call("material:search", { ...w, query: "A" }, "a one letter term");
      await call("material:search", { ...w, query: "ATP", limit: 100 }, "the largest limit");
      await call(
        "material:search",
        { ...w, query: "ATP", limit: 101 },
        "a limit that is too large",
      );
      void ids;
    },
    ids,
  );
}

export interface LibraryBuild {
  manifest: Record<string, unknown>;
  scenarios: Record<string, unknown>;
}

/** Builds `db/library` from the practice workspace and records the library steps. */
export async function buildLibrary(outDir: string, practiceDir: string): Promise<LibraryBuild> {
  const work = mkdtempSync(join(tmpdir(), "mind-library-"));
  try {
    cpSync(practiceDir, work, { recursive: true });
    const seeded = seedLibrary(work);
    const stage = mkdtempSync(join(tmpdir(), "mind-library-out-"));
    mkdirSync(join(stage, "workspaces", LIBRARY_FOLDER), { recursive: true });
    finalize(
      join(work, "workspaces", FOLDER, "workspace.db"),
      join(stage, "workspaces", LIBRARY_FOLDER, "workspace.db"),
      () => undefined,
    );
    finalize(join(work, "app.db"), join(stage, "app.db"), () => undefined);
    for (const leftover of ["workspace.db-wal", "workspace.db-shm"]) {
      rmSync(join(stage, "workspaces", LIBRARY_FOLDER, leftover), { force: true });
    }
    const target = join(outDir, "db", "library");
    rmSync(target, { recursive: true, force: true });
    mkdirSync(join(outDir, "db"), { recursive: true });
    cpSync(stage, target, { recursive: true });
    rmSync(stage, { recursive: true, force: true });

    const check = new Database(join(target, "workspaces", LIBRARY_FOLDER, "workspace.db"), {
      readonly: true,
    });
    const number = (sql: string): number => (check.prepare(sql).get() as { n: number }).n;
    const counts = {
      materials: number("SELECT COUNT(*) AS n FROM material"),
      chunks: number("SELECT COUNT(*) AS n FROM chunk"),
    };
    check.close();

    const scenarios = {
      materials: await materialsScenario(target, seeded),
      chunks: await chunksScenario(target, seeded),
      labels: await labelsScenario(target, seeded),
      search: await searchScenario(target, seeded),
    };
    return {
      manifest: {
        workspace: { id: 1, name: "Study workspace", folder: LIBRARY_FOLDER },
        now: STUDY_NOW,
        materials: seeded,
        roles: ROLES,
        migrations: {
          app: appMigrations.map((migration) => migration.id),
          workspace: workspaceMigrations.map((migration) => migration.id),
        },
        counts,
        files: {
          "app.db": sha256(join(target, "app.db")),
          [`workspaces/${LIBRARY_FOLDER}/workspace.db`]: sha256(
            join(target, "workspaces", LIBRARY_FOLDER, "workspace.db"),
          ),
        },
      },
      scenarios,
    };
  } finally {
    rmSync(work, { recursive: true, force: true });
  }
}
