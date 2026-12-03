/*
 * Filename: selection.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { AppError } from "../../src/core/contracts/errors.js";
import type { Message } from "../../src/core/llm/types.js";
import { classifyAnswer } from "./analysis.js";
import { SEED } from "./settings.js";
import { record, scenario } from "./study.js";
import type { Session, Step } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const w = { workspaceId: 1 };

const TEXT = [
  "A osmose é a passagem de solvente por uma membrana semipermeável, do meio diluído ao concentrado.",
  "A difusão é o espalhamento de um soluto do meio mais concentrado para o menos concentrado.",
].join(" ");
const A = "a passagem de solvente por uma membrana semipermeável";
const B = "o espalhamento de um soluto do meio mais concentrado";

const card = (front: string, extra: object = {}) => ({
  subtype: "qa",
  front,
  back: " Resposta. ",
  topic: "  Química   geral ",
  quote: ` ${A} `,
  ...extra,
});

const option = (key: string) => ({ key, text: `Texto ${key}`, why: `Motivo ${key}` });
const question = (statement: string, extra: object = {}) => ({
  subtype: "multiple_choice",
  statement,
  options: ["A", "B", "C", "D"].map(option),
  answer: "A",
  explanation: " Porque sim. ",
  topic: "Química",
  quote: B,
  ...extra,
});

function cardAnswer(prompt: string): unknown {
  if (prompt.includes("QUEBRA")) {
    throw new AppError("PROVIDER_ERROR", "O provedor não respondeu: HTTP 503.");
  }
  return {
    cards: [
      card("O que é a osmose?"),
      card("o que É   a osmose?"),
      card("Pergunta já escrita?"),
      card("O que é a difusão?", { topic: null, quote: B.toUpperCase() }),
      card("Citação inventada?", { quote: "uma frase que o trecho não tem" }),
      card("Citação curta?", { quote: "membrana" }),
      card("Citação longa demais?", { quote: `${TEXT} ${TEXT}` }),
      card("Sem lacuna?", { subtype: "cloze" }),
      card("A {{c1::osmose}} move o solvente.", { subtype: "cloze", back: "", topic: "" }),
      card("Segundo o texto acima, o que se move?"),
      card("Qual alternativa a está certa?"),
      card("   "),
      card("Quarta pergunta válida?"),
    ],
  };
}

function questionAnswer(): unknown {
  return {
    questions: [
      question("Para onde vai o soluto na difusão?"),
      question("Com cinco alternativas, qual é a certa?", {
        options: ["A", "B", "C", "D", "E"].map(option),
      }),
      question("Resposta fora das alternativas?", { answer: "Z" }),
      question("Sem explicação?", { explanation: "  " }),
      question("A difusão espalha o soluto.", { subtype: "certo_errado", answer: "C" }),
      question("A osmose move o soluto.", {
        subtype: "certo_errado",
        answer: "E",
        options: undefined,
        topic: undefined,
      }),
    ],
  };
}

export interface Recorded {
  steps: Step[];
  /** Every question asked of the model during the steps, with what it answered. */
  calls: unknown[];
}

/** Records the generation from a passage, with every call to the model, with the clock frozen. */
export async function buildSelection(reviewDir: string): Promise<Recorded> {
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
  const folder = mkdtempSync(join(tmpdir(), "mind-selection-"));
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
        for (const schemaName of ["SelectionCards", "SelectionQuestions"]) {
          provider.script(schemaName, (messages: readonly Message[], model: string) => {
            const call = { schemaName, model, messages };
            try {
              const answer =
                schemaName === "SelectionCards"
                  ? cardAnswer(messages.at(-1)?.content ?? "")
                  : questionAnswer();
              calls.push({ ...call, answer: JSON.parse(JSON.stringify(answer)) });
              return answer;
            } catch (error) {
              const { code, message } = error as AppError;
              calls.push({ ...call, error: { code, message } });
              throw error;
            }
          });
        }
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
  const steps: Step[] = [];
  const call = async (channel: string, input: Record<string, unknown>, note: string) => {
    steps.push(await record(session, NOW, 0, channel, input, { note }));
  };

  const name = "quimica.txt";
  const path = join(folder, name);
  writeFileSync(path, TEXT);
  session.picked.splice(0, session.picked.length, path);
  const taken = await record(session, NOW, 0, "material:import", w, { note: `import ${name}` });
  const db = new Database(join(session.dataDir, "workspaces", session.folder, "workspace.db"), {
    readonly: true,
  });
  const jobs = db.prepare("SELECT id FROM job ORDER BY id").all() as { id: number }[];
  for (const { id } of jobs) await session.core.queue.wait(1, id);
  const materialId = (db.prepare("SELECT max(id) AS id FROM material").get() as { id: number }).id;
  db.close();
  steps.push({ ...taken, files: [{ name, base64: Buffer.from(TEXT).toString("base64") }] } as Step);

  const base = { ...w, materialId, page: null, text: `  ${TEXT}\n`, kind: "card" };
  const ask = (change: object, note: string) =>
    call("selection:generate", { ...base, ...change }, note);
  const price = (change: object, note: string) =>
    call("selection:estimate", { ...base, ...change }, note);

  await call(
    "items:create",
    {
      ...w,
      draft: { kind: "card", subtype: "qa", front: "Pergunta já  escrita?", back: "x" },
      topic: null,
      origin: "manual",
    },
    "an item the model will repeat",
  );
  await price({}, "the model decides how many cards");
  await price(
    { kind: "question", quantity: 20, subject: " osmose ", instructions: "só definições" },
    "twenty questions about a subject",
  );
  await price({ text: "curto" }, "a passage that is too short");
  await price({ materialId: 999 }, "no such material");
  await price({ subtype: "certo_errado" }, "a question type for cards");
  await ask({}, "the model chooses everything");
  await ask({ quantity: 2, subject: "  Transporte   na célula " }, "two cards about a subject");
  await ask(
    { subtype: "cloze", instructions: "  uma lacuna sobre a osmose  " },
    "only cloze cards, with a request in words",
  );
  await ask({ kind: "question" }, "questions of any type");
  await ask({ kind: "question", subtype: "multiple_choice_5" }, "five alternatives");
  await ask({ kind: "question", subtype: "multiple_choice_4", quantity: 3 }, "four alternatives");
  await ask({ kind: "question", subtype: "certo_errado" }, "only true or false");
  await ask({ kind: "question", subtype: "qa" }, "a card type for questions");
  await ask({ text: "              " }, "a blank passage");
  await ask({ materialId: 999 }, "no such material");
  await ask({ subject: "QUEBRA" }, "the provider fails");
  await call("settings:get", {}, "what the requests cost");
  await call("settings:save", { monthlyLimitUsd: 1 }, "no money left");
  await ask({}, "asked with the limit reached");
  await price({}, "an estimate needs no money");
  return steps;
}
