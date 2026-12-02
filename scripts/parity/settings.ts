/*
 * Filename: settings.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdirSync, rmSync } from "node:fs";
import { join } from "node:path";
import { SecretStore } from "../../src/core/secrets.js";
import Database from "better-sqlite3";
import { record, scenario } from "./study.js";
import type { Step } from "./study.js";

/** The instant the settings screen believes it is (it reads the real clock, so the script freezes `Date`). */
const NOW = "2026-03-15T12:00:00.000Z";
const FOLDER = "study";

/** Rows put in `app.db` before the calls: costs in three months and a few model prices. */
export const SEED = [
  `INSERT INTO cost_ledger (at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd) VALUES ('2026-02-28T23:59:59.999Z', 'openrouter', 'anthropic/claude-haiku-5.5', 'generation', 1000, 200, 0.5)`,
  `INSERT INTO cost_ledger (at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd) VALUES ('2026-03-01T00:00:00.000Z', 'openrouter', 'anthropic/claude-haiku-5.5', 'generation', 2000, 400, 0.25)`,
  `INSERT INTO cost_ledger (at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd) VALUES ('2026-03-10T10:00:00.000Z', 'openrouter', 'anthropic/claude-sonnet-5.5', 'judge', 3000, 100, 1.125)`,
  `INSERT INTO cost_ledger (at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd) VALUES ('2026-03-10T10:00:00.000Z', 'openrouter', 'anthropic/claude-haiku-5.5', 'analysis', 500, 50, 0.0625)`,
  `INSERT INTO cost_ledger (at, provider, model, purpose, prompt_tokens, completion_tokens, cost_usd) VALUES ('2026-04-01T00:00:00.000Z', 'openrouter', 'anthropic/claude-haiku-5.5', 'generation', 10, 10, 0.01)`,
  `INSERT INTO model_price (model, prompt_usd_per_token, completion_usd_per_token, fetched_at) VALUES ('openai/gpt-5', 0.000001, 0.000004, '2026-03-14T00:00:00.000Z')`,
  `INSERT INTO model_price (model, prompt_usd_per_token, completion_usd_per_token, fetched_at) VALUES ('anthropic/claude-haiku-5.5', 0.0000008, 0.000004, '2026-03-14T00:00:00.000Z')`,
  `INSERT INTO model_price (model, prompt_usd_per_token, completion_usd_per_token, fetched_at) VALUES ('anthropic/claude-sonnet-5.5', 0.000003, 0.000015, '2026-03-14T00:00:00.000Z')`,
];

const appRows = (dataDir: string) => {
  const db = new Database(join(dataDir, "app.db"), { readonly: true });
  try {
    return {
      kind: "settings",
      setting: db.prepare("SELECT key, value FROM setting ORDER BY key").all(),
      consent: db.prepare("SELECT provider, accepted_at AS acceptedAt FROM consent").all(),
    };
  } finally {
    db.close();
  }
};

/** Records the settings channels that need no network, over the review workspace with costs and prices seeded. */
export async function buildSettings(reviewDir: string): Promise<Step[]> {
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
  try {
    return await scenario(
      reviewDir,
      0,
      async (session) => {
        const app = new Database(join(session.dataDir, "app.db"));
        for (const statement of SEED) app.exec(statement);
        app.close();
        const steps: Step[] = [];
        let minutes = 0;
        const call = async (
          channel: string,
          input: Record<string, unknown>,
          note: string,
          rows = false,
        ) => {
          minutes += 1;
          const at = new RealDate(RealDate.parse(NOW) + minutes * 60_000).toISOString();
          const step = await record(session, at, 0, channel, input, { note });
          if (rows) step.rows = appRows(session.dataDir);
          steps.push(step);
        };
        await call("settings:get", {}, "the defaults, before anything is saved", true);
        await call(
          "settings:save",
          { generationModel: "dois nomes" },
          "a model that is not an identifier",
        );
        await call("settings:save", { monthlyLimitUsd: 0 }, "a limit of zero");
        await call("settings:save", { monthlyLimitUsd: 20000 }, "a limit above the ceiling");
        await call(
          "settings:save",
          { generationModel: "bad name", judgeModel: "", monthlyLimitUsd: -1 },
          "three fields wrong at once",
        );
        await call("settings:save", { apiKey: "uma chave com espaços" }, "a key with spaces", true);
        await call(
          "settings:save",
          {
            generationModel: " openai/gpt-5 ",
            judgeModel: "anthropic/claude-sonnet-5.5",
            analysisModel: "x-ai/grok:free",
            monthlyLimitUsd: 12.5,
          },
          "models and limit, with the spaces trimmed",
          true,
        );
        await call("settings:save", { apiKey: "  sk-or-teste-1234  " }, "a key, trimmed", true);
        await call("settings:get", {}, "the key is stored now", true);
        await call(
          "settings:save",
          { apiKey: "   " },
          "a blank key leaves the stored one alone",
          true,
        );
        await call("settings:setConsent", { given: true }, "the consent is given", true);
        await call("settings:get", {}, "with the consent", true);
        await call("settings:setConsent", { given: true }, "given twice changes nothing", true);
        await call("settings:setConsent", { given: false }, "the consent is taken back", true);
        await call(
          "settings:getCost",
          { year: 2026, month: 3 },
          "the costs of the month, newest first",
        );
        await call(
          "settings:getCost",
          { year: 2026, month: 2 },
          "the last day of the month before",
        );
        await call(
          "settings:getCost",
          { year: 2026, month: 4 },
          "the first instant of the next month",
        );
        await call("settings:getCost", { year: 2027, month: 1 }, "a month with no costs");
        await call("settings:clearKey", {}, "the stored key is removed", true);
        await call("settings:clearKey", {}, "removing it again changes nothing");
        await call("settings:get", {}, "back to no key", true);
        return steps;
      },
      FOLDER,
    );
  } finally {
    globalThis.Date = RealDate;
  }
}

/** The key files the Electron app writes, so the multiplatform app can be held to reading them. */
export const COMPAT_KEY = "sk-or-compat-key-1234";

export function writeKeyFiles(outDir: string): void {
  const target = join(outDir, "settings", "ai");
  rmSync(target, { recursive: true, force: true });
  mkdirSync(target, { recursive: true });
  new SecretStore(target, {}).save(COMPAT_KEY);
}
