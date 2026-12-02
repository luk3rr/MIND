/*
 * Filename: ingest.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { record, scenario } from "./study.js";
import type { Rows, Session, Step } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const w = { workspaceId: 1 };

const paragraph = (index: number, size: number): string =>
  `Bloco ${index} fotossíntese ${"z".repeat(size)}`;

/** Files the import is tried with: the text, the bytes and the base name the person sees. */
const FILES: { name: string; bytes: Buffer }[] = [
  {
    name: "bio.md",
    bytes: Buffer.from(
      [
        "# Biologia",
        "",
        "Texto solto antes das seções.",
        "",
        "## Célula",
        "A célula é a unidade da vida.",
        "Toda célula vem de outra célula.",
        "",
        "```",
        "# isto não é título",
        "```",
        "",
        "### Organelas",
        "A mitocôndria produz ATP.",
        "",
        "## Núcleo",
        "Guarda o material genético.",
        "",
      ].join("\n"),
    ),
  },
  {
    name: "notes.txt",
    bytes: Buffer.from("Primeira linha.\nSegunda linha.\n\n# não é título\nTerceira.\r\n"),
  },
  {
    name: "long.txt",
    bytes: Buffer.from(Array.from({ length: 9 }, (_, i) => paragraph(i, 700)).join("\n\n")),
  },
  { name: "huge-paragraph.txt", bytes: Buffer.from(`${"Frase curta. ".repeat(300)}`) },
  {
    name: "Resumo: célula?.md",
    bytes: Buffer.concat([Buffer.from([0xef, 0xbb, 0xbf]), Buffer.from("## Só seção\nCom BOM.\n")]),
  },
  { name: "latin1.txt", bytes: Buffer.from([0x63, 0x61, 0x66, 0xe9, 0x0a]) },
  { name: "empty.md", bytes: Buffer.from("  \n\n  \n") },
  { name: "setext.md", bytes: Buffer.from("# Um\n## Dois\n# Três\nTexto.\n") },
  { name: "photo.exe", bytes: Buffer.from("MZ") },
  { name: "noext", bytes: Buffer.from("texto") },
];

const rowsAfter: Rows = (db) => ({
  kind: "ingest",
  material: (
    db
      .prepare(
        `SELECT id, title, kind, filename, stored_path AS storedPath, status, page_count AS pageCount,
                char_count AS charCount, ocr_confidence AS ocrConfidence, job_id AS jobId,
                error_code AS errorCode, error_detail AS errorDetail, source_url AS sourceUrl,
                created_at AS createdAt
           FROM material ORDER BY id`,
      )
      .all() as { storedPath: string }[]
  ).map((row) => ({
    ...row,
    storedPath: row.storedPath.replace(/files\/[0-9a-f]{32}\//, "files/<id>/"),
  })),
  job: db
    .prepare(
      `SELECT id, type, state, progress, error_code AS errorCode, error_detail AS errorDetail,
              created_at AS createdAt, started_at AS startedAt, finished_at AS finishedAt
         FROM job ORDER BY id`,
    )
    .all(),
  chunks: db
    .prepare(
      "SELECT id, material_id AS materialId, ordinal, page, section, text FROM chunk ORDER BY id",
    )
    .all(),
});

export interface PickedFile {
  name: string;
  bytes: Buffer;
}

/** What a scenario does with the files: import some of them, or record any other step. */
export interface Importer {
  importFiles(names: string[], note: string): Promise<void>;
  chunksOf(materialId: number): Promise<void>;
  /** Records `material:importUrl`; the step carries what each address answers. */
  importUrl(url: string, note: string, pages?: Record<string, Page>): Promise<void>;
  session: Session;
  steps: Step[];
}

/** What an address answers when the app downloads it; `error` is a failure of the network. */
export interface Page {
  status?: number;
  type?: string;
  location?: string;
  body?: string;
  error?: "network" | "timeout";
}

function answer(page: Page | undefined): Promise<Response> {
  if (!page || page.error === "network") return Promise.reject(new TypeError("fetch failed"));
  if (page.error === "timeout") {
    return Promise.reject(new DOMException("slow", "TimeoutError"));
  }
  const headers: Record<string, string> = {};
  if (page.type) headers["content-type"] = page.type;
  if (page.location) headers["location"] = page.location;
  const status = page.status ?? 200;
  return Promise.resolve(
    new Response(page.body === undefined ? null : Buffer.from(page.body), { status, headers }),
  );
}

/** Records `material:import` with the clock frozen; the files come with the step. */
export async function recordImports(
  reviewDir: string,
  available: PickedFile[],
  script: (importer: Importer) => Promise<void>,
): Promise<Step[]> {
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
  const folder = mkdtempSync(join(tmpdir(), "mind-ingest-"));
  let served: Record<string, Page> = {};
  try {
    return await scenario(
      reviewDir,
      0,
      async (session: Session) => {
        const steps: Step[] = [];
        const fileOf = (name: string): PickedFile => {
          const file = available.find((entry) => entry.name === name);
          if (!file) throw new Error(name);
          return file;
        };
        const importFiles = async (names: string[], note: string) => {
          const picked = names.map((name) => {
            const dir = join(folder, String(steps.length));
            mkdirSync(dir, { recursive: true });
            const path = join(dir, name);
            writeFileSync(path, fileOf(name).bytes);
            return path;
          });
          session.picked.splice(0, session.picked.length, ...picked);
          const step = await record(session, NOW, 0, "material:import", w, { note });
          const files = names.map((name) => ({
            name,
            base64: fileOf(name).bytes.toString("base64"),
          }));
          const out = step.output as { materials: { jobId: number }[] } | undefined;
          for (const entry of out?.materials ?? []) await session.core.queue.wait(1, entry.jobId);
          const after = await record(session, NOW, 0, "material:list", w, { rows: rowsAfter });
          steps.push({ ...step, files } as Step, { ...after, note: `${note}: afterwards` });
        };
        const chunksOf = async (id: number) => {
          steps.push(
            await record(session, NOW, 0, "material:chunks", { ...w, materialId: id, limit: 50 }),
          );
        };
        const importUrl = async (url: string, note: string, pages: Record<string, Page> = {}) => {
          served = pages;
          const step = await record(session, NOW, 0, "material:importUrl", { ...w, url }, { note });
          const out = step.output as { jobId: number } | undefined;
          if (out) await session.core.queue.wait(1, out.jobId);
          const after = await record(session, NOW, 0, "material:list", w, { rows: rowsAfter });
          steps.push({ ...step, pages } as Step, { ...after, note: `${note}: afterwards` });
        };
        await script({ importFiles, importUrl, chunksOf, session, steps });
        return steps;
      },
      "study",
      // A provider that needs the consent keeps the analysis of a new material from starting by itself.
      (provider) => Object.defineProperty(provider, "requiresConsent", { value: true }),
      (url) => answer(served[url]),
    );
  } finally {
    globalThis.Date = RealDate;
    rmSync(folder, { recursive: true, force: true });
  }
}

/** Records `material:import` for text files. */
export async function buildIngest(reviewDir: string): Promise<Step[]> {
  return recordImports(reviewDir, FILES, async ({ importFiles, chunksOf, session, steps }) => {
    await importFiles(["bio.md"], "a Markdown file with sections");
    await importFiles(["notes.txt", "setext.md"], "plain text is not split by headings");
    await importFiles(["long.txt", "huge-paragraph.txt"], "long text becomes several chunks");
    await importFiles(["Resumo: célula?.md"], "a name with unsafe characters and a BOM");
    await importFiles(["latin1.txt", "empty.md"], "files that cannot be read");
    await importFiles(["photo.exe", "noext", "bio.md"], "a mix of refused and accepted files");
    for (const id of [10, 11, 12, 13, 14, 15, 18]) await chunksOf(id);
    steps.push(
      await record(session, NOW, 0, "material:delete", { ...w, id: 10 }, { rows: rowsAfter }),
    );
  });
}
