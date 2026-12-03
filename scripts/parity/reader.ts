/*
 * Filename: reader.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { copyFileSync, mkdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { material } from "../../src/core/db/workspace-schema.js";
import { scenario, STUDY_NOW } from "./study.js";
import type { Step } from "./study.js";

const PDFS = join(import.meta.dirname, "..", "..", "fixtures", "pdfs");
const FILES = ["three-pages.pdf", "long.pdf", "locked.pdf", "notes.txt"] as const;

export interface ReaderFixture {
  materials: { id: number; file: string; kind: string }[];
  steps: Step[];
  meta: unknown[];
}

/** The picture of a page or a region is drawn by another engine: only what describes it is kept. */
function comparable(channel: string, data: unknown): unknown {
  if (channel === "reader:page") {
    const { width, height } = data as { width: number; height: number };
    return { width, height };
  }
  if (channel === "reader:cropRegion") {
    const { info } = data as { info: { mime: string; width: number; height: number } };
    return { mime: info.mime, width: info.width, height: info.height };
  }
  return data;
}

/** What the reader channels answer about the example PDFs. */
export async function buildReader(source: string): Promise<ReaderFixture> {
  const fixture: ReaderFixture = { materials: [], steps: [], meta: [] };
  await scenario(source, 0, async (session, db) => {
    const workspace = session.core.registry.open(1);
    for (const [index, file] of FILES.entries()) {
      const folder = `files/reader${index}`;
      mkdirSync(join(workspace.root, folder), { recursive: true });
      const target = join(workspace.root, folder, file);
      if (file.endsWith(".pdf")) copyFileSync(join(PDFS, file), target);
      else writeFileSync(target, "Texto simples.\n");
      const kind = file.endsWith(".pdf") ? "pdf" : "text";
      const { id } = workspace.connection.db
        .insert(material)
        .values({ title: file, kind, filename: file, storedPath: `${folder}/${file}` })
        .returning({ id: material.id })
        .get();
      fixture.materials.push({ id, file, kind });
    }
    const [three, long, locked, notes] = fixture.materials.map((m) => m.id) as [
      number,
      number,
      number,
      number,
    ];
    const call = async (channel: string, input: Record<string, unknown>): Promise<void> => {
      const result = await session.call(channel, { workspaceId: 1, ...input });
      const step = { at: STUDY_NOW, tzOffset: 0, channel, input };
      fixture.steps.push(
        result.ok
          ? { ...step, ok: true, output: comparable(channel, result.data) }
          : { ...step, ok: false, error: { code: result.code, message: result.message } },
      );
    };
    for (const materialId of [three, long, locked, notes, 9999]) {
      await call("reader:info", { materialId });
    }
    for (const scale of [1, 1.5, 0.25]) {
      await call("reader:page", { materialId: three, page: 1, scale });
    }
    await call("reader:page", { materialId: three, page: 9, scale: 1 });
    for (const page of [1, 2, 3, 9]) await call("reader:text", { materialId: three, page });
    await call("reader:text", { materialId: long, page: 1 });
    for (const query of ["função", "FUNCAO", "página", "  primeira \n página ", "xyzzy"]) {
      await call("reader:search", { materialId: three, query });
    }
    await call("reader:search", { materialId: long, query: "a" });
    for (const quote of [
      "Primeira página",
      "PRIMEIRA  PAGINA",
      "Primeira página um trecho que não existe em lugar nenhum",
      "Primeira página com um trecho que não existe",
      "nada disso",
    ]) {
      await call("reader:locate", { materialId: three, page: 1, quote });
    }
    await call("reader:savePosition", { materialId: three, page: 3 });
    await call("reader:info", { materialId: three });
    await call("reader:savePosition", { materialId: three, page: 2 });
    await call("reader:savePosition", { materialId: long, page: 99 });
    await call("reader:info", { materialId: three });
    await call("reader:info", { materialId: long });
    await call("reader:savePosition", { materialId: notes, page: 1 });
    await call("reader:savePosition", { materialId: 9999, page: 1 });
    for (const rect of [
      { x: 0, y: 0, width: 0.5, height: 0.25 },
      { x: 0.9, y: 0.9, width: 0.5, height: 0.5 },
    ]) {
      await call("reader:cropRegion", { materialId: three, page: 1, rect });
    }
    fixture.meta = db
      .prepare("SELECT key, value FROM meta WHERE key LIKE 'reader.%' ORDER BY key")
      .all();
    return [];
  });
  return fixture;
}
