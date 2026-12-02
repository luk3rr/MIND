/*
 * Filename: chat.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { z } from "zod";
import { chatAnswerSchema } from "../../src/core/chat/schemas.js";
import { AppError } from "../../src/core/contracts/errors.js";
import type { Message } from "../../src/core/llm/types.js";
import { classifyAnswer } from "./analysis.js";
import { SEED } from "./settings.js";
import { record, scenario } from "./study.js";
import type { Rows, Session, Step } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const w = { workspaceId: 1 };

const FILES: Record<string, string> = {
  "quimica.txt": [
    "A osmose é a passagem de solvente por uma membrana semipermeável, do meio diluído ao concentrado.",
    "A difusão é o espalhamento de um soluto do meio mais concentrado para o menos concentrado.",
    "O transporte ativo gasta energia da célula para levar substâncias contra o gradiente.",
  ].join("\n\n"),
  "historia.md":
    "# Revoluções\n\nA revolução industrial começou na Inglaterra no século dezoito.\n",
};

interface Excerpt {
  id: number;
  text: string;
}

function excerptsOf(prompt: string): Excerpt[] {
  const pattern = /\[excerpt (\d+) \| [^\]]*\]\n([\s\S]*?)(?=\n\n\[excerpt \d+ \||\n\nQuestion: )/g;
  return [...prompt.matchAll(pattern)].map((m) => ({ id: Number(m[1]), text: m[2] as string }));
}

function chatAnswer(prompt: string): unknown {
  const question = prompt.slice(prompt.lastIndexOf("\n\nQuestion: ") + 12);
  const [first, second] = excerptsOf(prompt) as [Excerpt, Excerpt?];
  const quote = first.text.slice(0, 40);
  const good = { chunk_id: first.id, quote };
  if (question.includes("QUEBRA")) {
    throw new AppError("PROVIDER_ERROR", "O provedor não respondeu: HTTP 503.");
  }
  if (question.includes("NEGA")) {
    return { supported: false, answer: "Não está no material.", citations: [good] };
  }
  if (question.includes("INVENTA")) {
    return {
      supported: true,
      answer: "Resposta sem base.",
      citations: [{ chunk_id: first.id, quote: "um trecho que o material não tem" }],
    };
  }
  if (question.includes("VAZIA")) return { supported: true, answer: "  \n ", citations: [good] };
  return {
    supported: true,
    answer: "  A osmose é a passagem de solvente.\n\nVeja as fontes.  ",
    citations: [
      good,
      good,
      { chunk_id: first.id, quote: first.text.slice(0, 25).toUpperCase() },
      { chunk_id: first.id, quote: "curta" },
      { chunk_id: 9999, quote },
      ...(second ? [{ chunk_id: second.id, quote: second.text.slice(0, 30) }] : []),
      ...(second ? [{ chunk_id: second.id, quote }] : []),
    ],
  };
}

const rowsAfter: Rows = (db) => ({
  kind: "chat",
  chat: db.prepare("SELECT * FROM chat_message ORDER BY id").all(),
});

export interface Recorded {
  steps: Step[];
  /** Every question asked of the model during the steps, with what it answered. */
  calls: unknown[];
}

/** Records the chat over the material, with every call to the model, with the clock frozen. */
export async function buildChat(reviewDir: string): Promise<Recorded> {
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
  const folder = mkdtempSync(join(tmpdir(), "mind-chat-"));
  const calls: unknown[] = [];
  try {
    const steps = await scenario(
      reviewDir,
      0,
      (session: Session) => recordSteps(session, folder),
      "study",
      (provider) => {
        provider.script("ClassifyBatch", (messages: readonly Message[]) =>
          classifyAnswer(messages.at(-1)?.content ?? ""),
        );
        provider.script("ChatAnswer", (messages: readonly Message[], model: string) => {
          const call = { schemaName: "ChatAnswer", model, messages };
          try {
            const answer = chatAnswer(messages.at(-1)?.content ?? "");
            calls.push({ ...call, answer });
            return answer;
          } catch (error) {
            const { code, message } = error as AppError;
            calls.push({ ...call, error: { code, message } });
            throw error;
          }
        });
      },
    );
    return { steps, calls };
  } finally {
    globalThis.Date = RealDate;
    rmSync(folder, { recursive: true, force: true });
  }
}

async function recordSteps(session: Session, folder: string): Promise<Step[]> {
  const app = new Database(join(session.dataDir, "app.db"));
  for (const statement of SEED) app.exec(statement);
  app.close();
  const jobs = (): { id: number }[] => {
    const db = new Database(join(session.dataDir, "workspaces", session.folder, "workspace.db"), {
      readonly: true,
    });
    try {
      return db.prepare("SELECT id FROM job ORDER BY id").all() as { id: number }[];
    } finally {
      db.close();
    }
  };
  const steps: Step[] = [];
  const settle = async () => {
    for (const { id } of jobs()) await session.core.queue.wait(1, id);
  };
  const call = async (channel: string, input: Record<string, unknown>, note: string) => {
    steps.push(await record(session, NOW, 0, channel, input, { note }));
  };
  const ask = async (question: string, note: string) => {
    steps.push(
      await record(session, NOW, 0, "chat:ask", { ...w, question }, { note, rows: rowsAfter }),
    );
  };
  for (const [name, text] of Object.entries(FILES)) {
    const path = join(folder, name);
    writeFileSync(path, text);
    session.picked.splice(0, session.picked.length, path);
    const taken = await record(session, NOW, 0, "material:import", w, { note: `import ${name}` });
    await settle();
    steps.push({
      ...taken,
      files: [{ name, base64: Buffer.from(text).toString("base64") }],
    } as Step);
  }

  await call("chat:history", w, "nothing asked yet");
  await ask("   \n ", "a blank question");
  await ask("a".repeat(1001), "a question that is too long");
  await ask("xyzzy plugh", "nothing in the material: the model is not asked");
  await ask("?! ...", "no words to search for");
  await ask("  O que é   a osmose\ne a difusão pela membrana? ", "an answer with its citations");
  await ask("NEGA a osmose", "the model says the material does not answer");
  await ask("INVENTA a osmose", "no citation holds");
  await ask("VAZIA a osmose", "a blank answer");
  await ask("QUEBRA a osmose", "the provider fails");
  await ask("revolução industrial Inglaterra", "another material");
  await call("chat:history", w, "the oldest first");
  await call("settings:get", {}, "what the answers cost");
  await call("settings:save", { monthlyLimitUsd: 1 }, "no money left");
  await ask("a osmose", "asked with the limit reached");
  await ask("xyzzy", "nothing found needs no money");
  steps.push(await record(session, NOW, 0, "chat:clear", w, { note: "clear", rows: rowsAfter }));
  await call("chat:history", w, "empty again");
  await call("chat:clear", w, "nothing to clear");
  return steps;
}

export function chatSchema(): unknown {
  return z.toJSONSchema(chatAnswerSchema);
}
