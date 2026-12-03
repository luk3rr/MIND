/*
 * Filename: make-parity-fixtures.ts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { createHash } from "node:crypto";
import { copyFileSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { pathToFileURL } from "node:url";
import { workspaceMigrations, appMigrations } from "../src/core/db/migrations.js";
import { probeImage } from "../src/core/images/probe.js";
import { catalogMarkdown, channelCatalog, eventCatalog, readCatalogMap } from "./parity/catalog.js";
import { contractFixtures, errorFixture } from "./parity/contract.js";
import {
  libraryContractFixtures,
  practiceContractFixtures,
  reviewContractFixtures,
  settingsContractFixtures,
  assistContractFixtures,
} from "./parity/study-contract.js";
import { fsrsVectors } from "./parity/fsrs.js";
import { writeJson } from "./parity/json.js";
import { assistPrompts, buildAssist } from "./parity/assist.js";
import { buildIngest } from "./parity/ingest.js";
import { buildWeb, webAddresses } from "./parity/web.js";
import { buildDocuments, reflowVectors } from "./parity/documents.js";
import { buildAnalysis, classifyPrompts } from "./parity/analysis.js";
import { buildChat, chatSchema } from "./parity/chat.js";
import { buildSelection } from "./parity/selection.js";
import { buildUpdate } from "./parity/update.js";
import { buildReader } from "./parity/reader.js";
import { buildGeneration, generationRules } from "./parity/generation.js";
import { buildBackup } from "./parity/backup.js";
import { buildImporting } from "./parity/importing.js";
import { buildLibrary } from "./parity/library.js";
import { SEED as SETTINGS_SEED, buildSettings, writeKeyFiles } from "./parity/settings.js";
import { buildPractice } from "./parity/practice.js";
import { buildReview } from "./parity/review.js";
import { buildSample } from "./parity/sample.js";
import { buildStudy } from "./parity/study.js";

/**
 * Writes the parity fixtures the multiplatform app tests against: FSRS vectors, contract payloads,
 * the known migrations, a sample workspace and the channel catalog. Everything is produced by the
 * current TypeScript core and is deterministic. Run `pnpm fixtures:parity` to regenerate; the
 * files are frozen references and are never edited by hand.
 */
export async function generateParityFixtures(outDir: string, root: string): Promise<void> {
  for (const folder of [
    "fsrs",
    "contract",
    "migrations",
    "db",
    "catalog",
    "study",
    "practice",
    "library",
    "review",
    "images",
    "importing",
    "backup",
    "settings",
    "assist",
    "ingest",
    "analysis",
    "generation",
    "chat",
    "reader",
    "selection",
    "update",
    "documents",
    "web",
  ]) {
    rmSync(join(outDir, folder), { recursive: true, force: true });
  }
  mkdirSync(outDir, { recursive: true });

  writeJson(join(outDir, "fsrs", "vectors.json"), fsrsVectors(root));

  const sample = await buildSample(outDir);
  writeJson(join(outDir, "db", "sample", "manifest.json"), sample.manifest);

  const study = await buildStudy(outDir, join(outDir, "db", "sample"));
  writeJson(join(outDir, "db", "study", "manifest.json"), study.manifest);
  const files: Record<string, string> = {
    rateUndo: "rate-undo.json",
    queue: "queue.json",
    settings: "settings.json",
    time: "time.json",
    stats: "stats.json",
  };
  for (const [key, file] of Object.entries(files)) {
    writeJson(join(outDir, "study", file), study.scenarios[key]);
  }

  const practice = await buildPractice(outDir, join(outDir, "db", "study"));
  writeJson(join(outDir, "db", "practice", "manifest.json"), practice.manifest);
  const practiceFiles: Record<string, string> = {
    practice: "practice.json",
    pretest: "pretest.json",
    notebook: "notebook.json",
    topics: "topics.json",
    workspaces: "workspaces.json",
  };
  for (const [key, file] of Object.entries(practiceFiles)) {
    writeJson(join(outDir, "practice", file), practice.scenarios[key]);
  }

  const library = await buildLibrary(outDir, join(outDir, "db", "practice"));
  writeJson(join(outDir, "db", "library", "manifest.json"), library.manifest);
  for (const [key, steps] of Object.entries(library.scenarios)) {
    writeJson(join(outDir, "library", `${key}.json`), steps);
  }

  const review = await buildReview(outDir, join(outDir, "db", "library"));
  writeJson(join(outDir, "db", "review", "manifest.json"), review.manifest);
  for (const [key, steps] of Object.entries(review.scenarios)) {
    writeJson(join(outDir, "review", `${key}.json`), steps);
  }

  await buildImporting(outDir, join(outDir, "db", "review"));
  await buildBackup(outDir, join(outDir, "db", "review"));
  const settingsSteps = await buildSettings(join(outDir, "db", "review"));
  writeJson(join(outDir, "settings", "settings.json"), settingsSteps);
  writeJson(join(outDir, "settings", "seed.json"), SETTINGS_SEED);
  writeKeyFiles(outDir);
  const assistSteps = await buildAssist(join(outDir, "db", "review"));
  writeJson(join(outDir, "assist", "assist.json"), assistSteps);
  writeJson(join(outDir, "assist", "prompts.json"), assistPrompts());
  writeJson(join(outDir, "ingest", "text.json"), await buildIngest(join(outDir, "db", "review")));
  writeJson(
    join(outDir, "documents", "documents.json"),
    await buildDocuments(join(outDir, "db", "review")),
  );
  writeJson(join(outDir, "documents", "reflow.json"), reflowVectors());
  writeJson(join(outDir, "web", "web.json"), await buildWeb(join(outDir, "db", "review")));
  writeJson(join(outDir, "web", "addresses.json"), webAddresses());
  writeJson(
    join(outDir, "analysis", "analysis.json"),
    await buildAnalysis(join(outDir, "db", "review")),
  );
  writeJson(join(outDir, "analysis", "prompts.json"), classifyPrompts());
  const generation = await buildGeneration(join(outDir, "db", "review"));
  writeJson(join(outDir, "generation", "generation.json"), generation.steps);
  writeJson(join(outDir, "generation", "calls.json"), generation.calls);
  writeJson(join(outDir, "generation", "rules.json"), generationRules());
  const chat = await buildChat(join(outDir, "db", "review"));
  writeJson(join(outDir, "chat", "chat.json"), chat.steps);
  writeJson(join(outDir, "chat", "calls.json"), chat.calls);
  writeJson(join(outDir, "chat", "schema.json"), chatSchema());
  const selection = await buildSelection(join(outDir, "db", "review"));
  writeJson(join(outDir, "selection", "selection.json"), selection.steps);
  writeJson(join(outDir, "selection", "calls.json"), selection.calls);
  writeJson(join(outDir, "update", "update.json"), await buildUpdate(join(outDir, "db", "review")));
  writeJson(join(outDir, "reader", "reader.json"), await buildReader(join(outDir, "db", "study")));
  writeProbeVectors(root, outDir);

  const practiceScenarios = practice.scenarios;
  for (const fixture of [
    ...contractFixtures(sample, study.scenarios),
    ...practiceContractFixtures(practiceScenarios),
    ...libraryContractFixtures(library.scenarios),
    ...reviewContractFixtures(review.scenarios),
    ...settingsContractFixtures({ settings: settingsSteps }),
    ...assistContractFixtures({ assist: assistSteps }),
  ]) {
    writeJson(join(outDir, "contract", `${fixture.channel.replace(":", "-")}.json`), fixture);
  }
  writeJson(join(outDir, "contract", "errors.json"), errorFixture());

  writeJson(join(outDir, "migrations", "known.json"), {
    app: appMigrations.map((migration) => migration.id),
    workspace: workspaceMigrations.map((migration) => migration.id),
  });

  const map = readCatalogMap(root);
  const catalog = channelCatalog(map);
  const events = eventCatalog(map);
  writeJson(join(outDir, "catalog", "channels.json"), { channels: catalog, events });
  mkdirSync(join(outDir, "catalog"), { recursive: true });
  writeFileSync(
    join(outDir, "catalog", "channel-catalog.md"),
    catalogMarkdown(catalog, events, map),
  );
}

/** What `probeImage` says about each picture file of the tests, so the multiplatform probe can be held to it. */
function writeProbeVectors(root: string, outDir: string): void {
  const source = join(root, "src", "core", "images", "fixtures");
  const target = join(outDir, "images");
  mkdirSync(join(target, "files"), { recursive: true });
  const vectors = readdirSync(source)
    .sort()
    .map((name) => {
      const bytes = readFileSync(join(source, name));
      copyFileSync(join(source, name), join(target, "files", name));
      return {
        file: name,
        sha256: createHash("sha256").update(bytes).digest("hex"),
        probe: probeImage(bytes),
      };
    });
  writeJson(join(target, "probe.json"), vectors);
}

/** `--items N --out DIR` writes only a large sample workspace (for performance tests), not the fixtures. */
function argument(name: string): string | undefined {
  const index = process.argv.indexOf(name);
  return index >= 0 ? process.argv[index + 1] : undefined;
}

async function main(): Promise<void> {
  const root = join(import.meta.dirname, "..");
  const items = Number(argument("--items") ?? 0);
  if (items > 0) {
    const out = argument("--out");
    if (!out) throw new Error("--items needs --out <folder>");
    await buildSample(out, { extraItems: items });
    console.log(`Sample workspace with ${items} extra items written to ${out}/db/sample/`);
    return;
  }
  await generateParityFixtures(join(root, "fixtures", "parity"), root);
  console.log("Parity fixtures written to fixtures/parity/");
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href) {
  main().catch((error: unknown) => {
    console.error(error);
    process.exit(1);
  });
}
