/*
 * Filename: backup.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdirSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import Database from "better-sqlite3";
import { AppError } from "../../src/core/contracts/errors.js";
import { workspaceMigrations } from "../../src/core/db/migrations.js";
import {
  downloadName,
  exportWorkspace,
  importWorkspace,
} from "../../src/core/workspaces/archive.js";
import { zip } from "./importing.js";
import { writeJson } from "./json.js";
import { scenario } from "./study.js";

const EXPORTED_AT = new Date("2026-03-10T15:00:00.000Z");

function manifest(overrides: Record<string, unknown> = {}): Buffer {
  return Buffer.from(
    JSON.stringify(
      {
        format: "mind-workspace",
        format_version: 1,
        app_version: "1.2.3",
        schema_revision: workspaceMigrations.at(-1)?.id ?? "",
        workspace_name: "Backup de teste",
        exported_at: EXPORTED_AT.toISOString(),
        ...overrides,
      },
      null,
      2,
    ),
  );
}

/** A workspace database the archive can hold: the review one, which has items, topics and a picture. */
function database(reviewDir: string): Buffer {
  return readFileSync(join(reviewDir, "workspaces", "study", "workspace.db"));
}

const failed = (error: unknown) => {
  if (error instanceof AppError) return { error: { code: error.code, message: error.message } };
  throw error;
};

/** The names a workspace gets when the same backup is imported twice (the first name is taken). */
const SPEC = [
  { name: "not-a-zip", build: () => Buffer.from("isto não é um zip") },
  {
    name: "no-manifest",
    build: (db: Buffer) => zip([{ name: "workspace.db", data: db, deflate: true }]),
  },
  {
    name: "bad-manifest",
    build: (db: Buffer) =>
      zip([
        { name: "manifest.json", data: Buffer.from("{ não é json"), deflate: true },
        { name: "workspace.db", data: db, deflate: true },
      ]),
  },
  {
    name: "wrong-format",
    build: (db: Buffer) =>
      zip([
        { name: "manifest.json", data: manifest({ format: "outro" }), deflate: true },
        { name: "workspace.db", data: db, deflate: true },
      ]),
  },
  {
    name: "newer-version",
    build: (db: Buffer) =>
      zip([
        { name: "manifest.json", data: manifest({ format_version: 2 }), deflate: true },
        { name: "workspace.db", data: db, deflate: true },
      ]),
  },
  {
    name: "unknown-revision",
    build: (db: Buffer) =>
      zip([
        {
          name: "manifest.json",
          data: manifest({ schema_revision: "9999_future" }),
          deflate: true,
        },
        { name: "workspace.db", data: db, deflate: true },
      ]),
  },
  {
    name: "no-database",
    build: () => zip([{ name: "manifest.json", data: manifest(), deflate: true }]),
  },
  {
    name: "foreign-member",
    build: (db: Buffer) =>
      zip([
        { name: "manifest.json", data: manifest(), deflate: true },
        { name: "workspace.db", data: db, deflate: true },
        { name: "outra/coisa.txt", data: Buffer.from("x") },
      ]),
  },
  {
    name: "unsafe-path",
    build: (db: Buffer) =>
      zip([
        { name: "manifest.json", data: manifest(), deflate: true },
        { name: "workspace.db", data: db, deflate: true },
        { name: "files/../fora.txt", data: Buffer.from("x") },
      ]),
  },
  {
    name: "handmade",
    build: (db: Buffer) =>
      zip([
        { name: "manifest.json", data: manifest({ workspace_name: "  " }), deflate: true },
        { name: "workspace.db", data: db, deflate: true },
        { name: "files/images/a.png", data: Buffer.from("bytes") },
        { name: "files/pdf/livro/original.pdf", data: Buffer.from("pdf") },
      ]),
  },
];

/** Records what the TypeScript archive code says about each backup file and writes the real export too. */
export async function buildBackup(outDir: string, reviewDir: string): Promise<void> {
  const target = join(outDir, "backup");
  rmSync(target, { recursive: true, force: true });
  mkdirSync(join(target, "files"), { recursive: true });
  const db = database(reviewDir);
  const vectors: unknown[] = [];

  const exported = join(target, "files", "exported.zip");
  await scenario(
    reviewDir,
    0,
    async (session) => {
      await exportWorkspace(session.core.registry, 1, exported, {
        appVersion: "1.2.3",
        now: EXPORTED_AT,
      });
      return [] as never;
    },
    "study",
  );

  const cases = [{ name: "exported", file: "exported.zip" }];
  for (const one of SPEC) {
    writeFileSync(join(target, "files", `${one.name}.zip`), one.build(db));
    cases.push({ name: one.name, file: `${one.name}.zip` });
  }
  for (const one of cases) {
    const path = join(target, "files", one.file);
    const result = await scenario(
      reviewDir,
      0,
      async (session) => {
        const sqlite = (folder: string) =>
          new Database(join(session.dataDir, "workspaces", folder, "workspace.db"), {
            readonly: true,
          });
        try {
          const first = await importWorkspace(session.core.registry, path);
          const second = await importWorkspace(session.core.registry, path);
          const app = new Database(join(session.dataDir, "app.db"), { readonly: true });
          const row = app.prepare("SELECT folder FROM workspace WHERE id = ?").get(first.id) as {
            folder: string;
          };
          app.close();
          const imported = sqlite(row.folder);
          const counts = {
            items: (imported.prepare("SELECT COUNT(*) AS n FROM item").get() as { n: number }).n,
            topics: (imported.prepare("SELECT COUNT(*) AS n FROM topic").get() as { n: number }).n,
            migrations: (
              imported.prepare("SELECT COUNT(*) AS n FROM _migrations").get() as { n: number }
            ).n,
          };
          imported.close();
          const files = listFiles(join(session.dataDir, "workspaces", row.folder, "files"));
          return [{ names: [first.name, second.name], counts, files }] as never;
        } catch (error) {
          return [failed(error)] as never;
        }
      },
      "study",
    );
    vectors.push({ ...one, ...(result as unknown as Record<string, unknown>[])[0] });
  }
  writeJson(join(target, "vectors.json"), vectors);

  const now = new Date("2026-03-10T15:00:00.000Z");
  const names = [
    "Biologia",
    "  Física & Química  ",
    "Cálculo 2",
    "!!!",
    "日本語 notes",
    "a".repeat(10),
  ];
  writeJson(
    join(target, "names.json"),
    names.map((name) => ({
      name,
      file: downloadName({ id: 1, name, createdAt: "" }, now),
    })),
  );
}

function listFiles(folder: string, prefix = ""): string[] {
  const found: string[] = [];
  for (const name of readdirSync(folder).sort()) {
    const path = join(folder, name);
    const relative = prefix ? `${prefix}/${name}` : name;
    if (statSync(path).isDirectory()) found.push(...listFiles(path, relative));
    else found.push(relative);
  }
  return found;
}
