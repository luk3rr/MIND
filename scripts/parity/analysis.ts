/*
 * Filename: analysis.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { ROLES, buildClassifyMessages } from "../../src/core/analysis/classifier.js";
import { AppError } from "../../src/core/contracts/errors.js";
import { SEED } from "./settings.js";
import { record, scenario } from "./study.js";
import type { Rows, Session, Step } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const w = { workspaceId: 1 };

/** Paragraphs long enough to be one chunk each, with a length that changes from one to the next. */
function manyParagraphs(count: number, marks: Record<number, string>): string {
  return Array.from(
    { length: count },
    (_, i) => `Bloco ${i} ${marks[i] ?? "comum"} ${"x".repeat(1180 + i)}`,
  ).join("\n\n");
}

const FILES: Record<string, string> = {
  "aula.txt": manyParagraphs(26, { 3: "ESTRANHO" }),
  "falha.txt": manyParagraphs(30, { 25: "FALHA" }),
  "curta.md": "# Tema\n\nUm parágrafo curto.\n",
  "vazia.md": "\n",
  "depois.txt": "Texto importado com o limite estourado.",
};

/**
 * What the scripted model says about a window: a role and the start of a unit that depend on the length of each
 * excerpt, plus invalid entries for the excerpt marked ESTRANHO. A window with the mark FALHA is refused.
 */
export function classifyAnswer(prompt: string): unknown {
  const number = Number(/Window (\d+) of/.exec(prompt)?.[1] ?? 1);
  const excerpts = [
    ...prompt.matchAll(/\[excerpt (\d+)\]\n([\s\S]*?)(?=\n\n\[excerpt \d+\]\n|$)/g),
  ].map((match) => match[2] as string);
  if (excerpts.some((text) => text.includes(" FALHA "))) {
    throw new AppError("PROVIDER_ERROR", "O provedor não respondeu: HTTP 503.");
  }
  const chunks = excerpts.map((text, index) => ({
    index,
    role: ROLES[text.length % ROLES.length],
    starts_unit: text.length % 3 !== 0,
  }));
  if (excerpts.some((text) => text.includes(" ESTRANHO "))) {
    chunks.push({ index: 99, role: "other", starts_unit: true });
    chunks.push({ index: 0, role: "other", starts_unit: true });
  }
  return { subject: number === 1 ? "  Biologia:\n   células  " : "ignorada", chunks };
}

const rowsAfter: Rows = (db) => ({
  kind: "analysis",
  material: db
    .prepare(
      `SELECT id, status, analyzed_at AS analyzedAt, analysis_job_id AS analysisJobId,
              subject_inferred AS subjectInferred
         FROM material WHERE id >= 10 ORDER BY id`,
    )
    .all(),
  job: db
    .prepare(
      `SELECT id, type, state, CASE state WHEN 'done' THEN progress END AS progress, error_code AS errorCode,
              error_detail AS errorDetail, created_at AS createdAt, started_at AS startedAt,
              finished_at AS finishedAt
         FROM job ORDER BY id`,
    )
    .all(),
  chunks: db
    .prepare(
      `SELECT material_id AS materialId, ordinal, role, starts_unit AS startsUnit, unit
         FROM chunk WHERE material_id >= 10 ORDER BY id`,
    )
    .all(),
});

/** Records the analysis of materials, by itself after an import and asked for, with the clock frozen. */
export async function buildAnalysis(reviewDir: string): Promise<Step[]> {
  const RealDate = Date;
  const frozen = class extends RealDate {
    constructor(...args: unknown[]) {
      if (args.length === 0) super(NOW);
      else super(...(args as [string]));
    }
    static override now() {
      return RealDate.parse(NOW);
    }
  };
  globalThis.Date = frozen as DateConstructor;
  const folder = mkdtempSync(join(tmpdir(), "mind-analysis-"));
  try {
    return await scenario(
      reviewDir,
      0,
      async (session: Session) => {
        const app = new Database(join(session.dataDir, "app.db"));
        for (const statement of SEED) app.exec(statement);
        app.close();
        const steps: Step[] = [];
        const settle = async () => {
          const db = new Database(
            join(session.dataDir, "workspaces", session.folder, "workspace.db"),
          );
          const ids = db.prepare("SELECT id FROM job ORDER BY id").all() as { id: number }[];
          db.close();
          for (const { id } of ids) await session.core.queue.wait(1, id);
        };
        const step = async (
          channel: string,
          input: Record<string, unknown>,
          note: string,
          extra: Record<string, unknown> = {},
        ) => {
          const taken = await record(session, NOW, 0, channel, input, { note });
          await settle();
          const after = await record(session, NOW, 0, "material:list", w, {
            note: `${note}: afterwards`,
            rows: rowsAfter,
          });
          steps.push({ ...taken, ...extra } as Step, after);
        };
        const importFile = async (name: string, note: string) => {
          const path = join(folder, name);
          writeFileSync(path, FILES[name] as string);
          session.picked.splice(0, session.picked.length, path);
          await step("material:import", w, note, {
            files: [{ name, base64: Buffer.from(FILES[name] as string).toString("base64") }],
          });
        };
        await importFile("aula.txt", "a new material is analyzed by itself");
        await step("material:analyze", { ...w, id: 10 }, "asked again: only the first window");
        await importFile("falha.txt", "a window the model cannot answer fails the analysis");
        await step("material:analyze", { ...w, id: 11 }, "asked again: only what is left");
        await importFile("curta.md", "a short material");
        await importFile("vazia.md", "a material that was not indexed");
        await step(
          "material:analyze",
          { ...w, id: 13 },
          "analyzing a material that failed to import",
        );
        await step(
          "material:analyze",
          { ...w, id: 999 },
          "analyzing a material that does not exist",
        );
        await step(
          "material:chunks",
          { ...w, materialId: 10, limit: 50 },
          "the roles of the chunks",
        );
        await step("settings:get", {}, "what the analyses cost");
        await step("settings:save", { monthlyLimitUsd: 1 }, "a limit below what was spent");
        await step("material:analyze", { ...w, id: 12 }, "asked for with the limit reached");
        await importFile("depois.txt", "no analysis by itself with the limit reached");
        return steps;
      },
      "study",
      (provider) =>
        provider.script("ClassifyBatch", (messages: readonly { content: string }[]) =>
          classifyAnswer(messages.at(-1)?.content ?? ""),
        ),
    );
  } finally {
    globalThis.Date = RealDate;
    rmSync(folder, { recursive: true, force: true });
  }
}

/** What goes to the model for a window: the text of both messages. */
export function classifyPrompts(): unknown[] {
  return [
    { excerpts: ["Um trecho."], window: { number: 1, of: 1 } },
    { excerpts: ["Primeiro\n\ncom parágrafos.", "Segundo."], window: { number: 2, of: 3 } },
  ].map((request) => ({
    ...request,
    messages: buildClassifyMessages(request.excerpts, request.window),
  }));
}
