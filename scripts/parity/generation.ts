/*
 * Filename: generation.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import Database from "better-sqlite3";
import { z } from "zod";
import { AppError } from "../../src/core/contracts/errors.js";
import { numbersIn, evaluate, formatNumber } from "../../src/core/generation/calc.js";
import {
  cardBatchSchema,
  judgeBatchSchema,
  questionBatchSchema,
  relevanceBatchSchema,
} from "../../src/core/generation/schemas.js";
import { dependsOnSource } from "../../src/core/generation/self-contained.js";
import { topicWords } from "../../src/core/generation/topics.js";
import type { Message } from "../../src/core/llm/types.js";
import { classifyAnswer } from "./analysis.js";
import { SEED } from "./settings.js";
import { record, scenario } from "./study.js";
import type { Rows, Session, Step } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const w = { workspaceId: 1 };

const SENTENCE = "A membrana controla a passagem de substâncias entre os meios. ";

/** One paragraph long enough to be a chunk of its own; its length decides the role the analysis gives it. */
function paragraph(index: number, mark: string, length: number): string {
  const start = `Bloco ${index} ${mark}: `;
  return (start + SENTENCE.repeat(40)).slice(0, length - 1) + ".";
}

/** Lengths whose remainder by 6 names the role: 0 concept, 1 example, 2 exam question... */
const lengthFor = (role: number): number => 1200 + role;

const material = (marks: string[], roles: number[]): string =>
  roles.map((role, i) => paragraph(i, marks[i] ?? "comum", lengthFor(role))).join("\n\n");

const FILES: Record<string, string> = {
  "celulas.txt": material([], [0, 0, 3, 2, 4, 5, 1, 0, 0, 3, 2, 4, 1, 0, 0, 0, 5, 5, 0, 1]),
  "sem-analise.txt": material(
    [
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "comum",
      "FALHA",
    ],
    Array.from({ length: 16 }, () => 0),
  ),
  "provas.txt": material([], [2]),
  "quebra.txt": material(
    ["comum", "comum", "comum", "comum", "comum", "QUEBRA"],
    [0, 0, 0, 0, 0, 0, 0, 0],
  ),
  "vazia.md": "\n",
};

interface Excerpt {
  id: number;
  context: boolean;
  text: string;
}

function excerptsOf(prompt: string): Excerpt[] {
  const pattern =
    /\[(excerpt|context) (\d+) \| [^\]]*\]\n([\s\S]*?)(?=\n\n\[(?:excerpt|context) \d+ \||\n\nItems that already|\n\nWrite new VARIATIONS|\n\nExtra instructions|\n\nTopic labels that|$)/g;
  return [...prompt.matchAll(pattern)].map((m) => ({
    context: m[1] === "context",
    id: Number(m[2]),
    text: m[3] as string,
  }));
}

const TOPICS = [
  "Membrana celular",
  "membranas  celulares",
  "Celular: membrana",
  "Transporte",
  null,
  "Transporte ativo na membrana",
  "Membrana celular externa",
];

const blockOf = (excerpt: Excerpt): string => excerpt.text.split(":")[0] as string;

function broken(prompt: string): void {
  if (excerptsOf(prompt).some((e) => e.text.includes(" QUEBRA:"))) {
    throw new AppError("PROVIDER_ERROR", "O provedor não respondeu: HTTP 503.");
  }
}

function cardAnswer(prompt: string): unknown {
  broken(prompt);
  const subtype = /`subtype` = "(\w+)"/.exec(prompt)?.[1] as string;
  const count = Number(/Create up to (\d+)/.exec(prompt)?.[1]);
  const excerpts = excerptsOf(prompt);
  const sources = excerpts.filter((e) => !e.context);
  const quote = (e: Excerpt) => `  ${e.text.slice(0, 40)}  `;
  const card = (e: Excerpt, n: number, extra: Record<string, unknown> = {}) => {
    const name = blockOf(e);
    const front =
      subtype === "cloze"
        ? ` A {{c1::membrana}} do ${name} controla a passagem ${n}. `
        : ` O que o ${name} diz sobre a passagem ${n}? `;
    const back =
      subtype === "true_false" ? "Verdadeiro, pois controla." : ` A membrana controla (${n}). `;
    return {
      subtype,
      front,
      back,
      topic: TOPICS[(e.id + n) % TOPICS.length],
      source: { chunk_id: e.id, quote: quote(e) },
      ...extra,
    };
  };
  const valid = sources.slice(0, Math.min(count, 2)).map((e, i) => card(e, i));
  const first = sources[0] as Excerpt;
  const context = excerpts.find((e) => e.context);
  return {
    cards: [
      ...valid,
      card(first, 10, { subtype: subtype === "qa" ? "cloze" : "qa" }),
      card(first, 11, { front: "   " }),
      card(first, 12, subtype === "cloze" ? { front: "Sem lacuna" } : { back: " " }),
      card(first, 13, { source: { chunk_id: 9999, quote: quote(first) } }),
      card(first, 14, { source: { chunk_id: first.id, quote: "A  membrana" } }),
      card(first, 15, {
        source: { chunk_id: first.id, quote: "um trecho que o material não tem" },
      }),
      card(first, 16, {
        front: "Segundo o texto, o que a membrana faz? {{c1::x}}",
        back: "Falso.",
      }),
      card(first, 17, {
        front: "O que diz a alternativa B sobre {{c1::membranas}}?",
        back: "Falso.",
      }),
      card(first, 18, { front: "Pergunta FORA do assunto {{c1::x}}?", back: "Falso. Não é." }),
      card(first, 19, { front: "Pergunta SEMVOTO sobre {{c1::y}}?", back: "Falso. Talvez." }),
      ...(valid[0] ? [{ ...valid[0] }] : []),
      ...(context ? [card(context, 20)] : []),
    ],
  };
}

const money = (value: number) => `R$ ${formatNumber(value, 2)}`;

function questionAnswer(prompt: string): unknown {
  broken(prompt);
  const count = Number(/Create up to (\d+)/.exec(prompt)?.[1]);
  const right = prompt.includes('Question type "certo_errado"');
  const calculation = prompt.includes('Question type "calculation"');
  const size = prompt.includes("exactly 5 options") ? 5 : 4;
  const sources = excerptsOf(prompt).filter((e) => !e.context);
  const keys = ["A", "B", "C", "D", "E"].slice(0, size);
  const question = (e: Excerpt, n: number, extra: Record<string, unknown> = {}) => {
    const principal = 1000 + e.id * 7 + n;
    const result = principal * 1.05 ** 2;
    const options = right
      ? []
      : keys.map((key, i) => {
          const value = Math.round((result + i * 10) * 100) / 100;
          return calculation
            ? { key, text: ` ${money(value)} `, why: " conta ", value }
            : { key, text: ` Opção ${key} do ${blockOf(e)} `, why: " porque sim " };
        });
    return {
      subtype: right ? "certo_errado" : "multiple_choice",
      statement: ` No ${blockOf(e)}, quanto passa pela membrana no caso ${n} de ${principal}? `,
      options,
      answer: right ? (n % 2 ? "E" : "C") : "A",
      explanation: " A membrana controla. ",
      topic: TOPICS[(e.id + n) % TOPICS.length],
      source: { chunk_id: e.id, quote: e.text.slice(0, 60) },
      ...(calculation
        ? {
            calculation: {
              expression: ` ${principal} * (1 + 0.05)^2 `,
              decimals: 2,
              unit: n % 2 ? " R$ " : null,
            },
          }
        : {}),
      ...extra,
    };
  };
  const valid = sources.slice(0, Math.min(count, 2)).map((e, i) => question(e, i));
  const first = sources[0] as Excerpt;
  const withOptions = (change: (options: Record<string, unknown>[]) => unknown[], n: number) => ({
    ...question(first, n),
    options: change(
      (question(first, n) as unknown as { options: Record<string, unknown>[] }).options,
    ),
  });
  const faults = right
    ? [question(first, 31, { answer: "A" })]
    : [
        withOptions((o) => o.slice(1), 31),
        withOptions((o) => [...o].reverse(), 32),
        withOptions((o) => o.map((x, i) => (i === 1 ? { ...x, why: " " } : x)), 33),
        withOptions((o) => o.map((x, i) => (i === 1 ? { ...x, text: o[0]?.["text"] } : x)), 34),
        question(first, 35, { answer: "Z" }),
      ];
  const sums = calculation
    ? [
        question(first, 36, { calculation: null }),
        question(first, 37, { calculation: { expression: "juros(2)", decimals: 2 } }),
        withOptions((o) => o.map((x, i) => (i === 2 ? { ...x, value: null } : x)), 38),
        withOptions((o) => o.map((x, i) => (i === 2 ? { ...x, value: o[1]?.["value"] } : x)), 39),
        question(first, 40, { answer: "B" }),
        withOptions((o) => o.map((x, i) => (i === 0 ? { ...x, text: "R$ 1,00" } : x)), 41),
        withOptions(
          (o) =>
            o.map((x, i) => (i === 1 ? { ...x, text: `${String(o[0]?.["text"])} aprox.` } : x)),
          42,
        ),
      ]
    : [];
  return {
    questions: [
      ...valid,
      question(first, 50, { subtype: right ? "multiple_choice" : "certo_errado" }),
      question(first, 51, { statement: "  " }),
      question(first, 52, { statement: "Com base no trecho, o que passa?" }),
      question(first, 53, { explanation: " " }),
      ...faults,
      ...sums,
      question(first, 54, { source: { chunk_id: 9999, quote: first.text.slice(0, 60) } }),
      question(first, 55, {
        source: { chunk_id: first.id, quote: "um trecho que o material não tem" },
      }),
      question(first, 56, { statement: "Isto REPROVA no revisor, de fato?" }),
      question(first, 57, { statement: "Isto está FORA do assunto, certo?" }),
      question(first, 58, { statement: "Isto fica SEMVOTO do revisor, certo?" }),
      ...(valid[0] ? [{ ...valid[0] }] : []),
    ],
  };
}

function verdicts(blocks: [number, string][], flag: "supported" | "in_scope"): unknown {
  return {
    verdicts: [
      ...blocks
        .filter(([, text]) => !text.includes("SEMVOTO"))
        .map(([index, text]) => {
          const out = text.includes("FORA");
          const refused = out || text.includes("REPROVA");
          const reason = out
            ? "out_of_scope: outro assunto"
            : refused
              ? "a resposta não está no trecho"
              : index % 2
                ? ""
                : "ok";
          return { index, [flag]: !refused, reason };
        }),
      { index: 99, [flag]: true, reason: "sobra" },
      { index: 0, [flag]: false, reason: "repetido" },
    ],
  };
}

const judgeAnswer = (prompt: string): unknown =>
  verdicts(
    [...prompt.matchAll(/\[question (\d+)\][\s\S]*?\nStatement: (.*)/g)].map((m) => [
      Number(m[1]),
      m[2] as string,
    ]),
    "supported",
  );

const relevanceAnswer = (prompt: string): unknown =>
  verdicts(
    [...prompt.matchAll(/\[card (\d+)\]\nExcerpt:\n[\s\S]*?\n\nCard:\n(.*)/g)].map((m) => [
      Number(m[1]),
      m[2] as string,
    ]),
    "in_scope",
  );

const ANSWERS: Record<string, (prompt: string) => unknown> = {
  CardBatch: cardAnswer,
  QuestionBatch: questionAnswer,
  JudgeBatch: judgeAnswer,
  RelevanceBatch: relevanceAnswer,
};

const rowsAfter: Rows = (db) => ({
  kind: "generation",
  run: db
    .prepare(
      "SELECT * FROM generation_run WHERE id >= (SELECT MAX(id) - 1 FROM generation_run) ORDER BY id",
    )
    .all(),
  item: db
    .prepare(
      `SELECT * FROM item WHERE run_id IN (SELECT id FROM generation_run
         WHERE id >= (SELECT MAX(id) - 1 FROM generation_run)) ORDER BY id`,
    )
    .all(),
  topic: db.prepare("SELECT * FROM topic ORDER BY id").all(),
  job: db
    .prepare(
      `SELECT id, type, state, CASE state WHEN 'done' THEN progress END AS progress, error_code AS errorCode,
              error_detail AS errorDetail, created_at AS createdAt, started_at AS startedAt,
              finished_at AS finishedAt
         FROM job ORDER BY id`,
    )
    .all(),
});

export interface Recorded {
  steps: Step[];
  /** Every question asked of the model during the steps, with what it answered. */
  calls: unknown[];
}

/** Records the generation of cards and questions, with every call to the model, with the clock frozen. */
export async function buildGeneration(reviewDir: string): Promise<Recorded> {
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
  const folder = mkdtempSync(join(tmpdir(), "mind-generation-"));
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
        for (const [schemaName, answer] of Object.entries(ANSWERS)) {
          provider.script(schemaName, (messages: readonly Message[], model: string) => {
            const call = { schemaName, model, messages };
            try {
              const value = answer(messages.at(-1)?.content ?? "");
              calls.push({ ...call, answer: value });
              return value;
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
  const workspace = () =>
    new Database(join(session.dataDir, "workspaces", session.folder, "workspace.db"), {
      readonly: true,
    });
  const query = <T>(sql: string): T[] => {
    const db = workspace();
    try {
      return db.prepare(sql).all() as T[];
    } finally {
      db.close();
    }
  };
  const steps: Step[] = [];
  const settle = async () => {
    for (const { id } of query<{ id: number }>("SELECT id FROM job ORDER BY id")) {
      await session.core.queue.wait(1, id);
    }
  };
  const call = async (channel: string, input: Record<string, unknown>, note: string) => {
    steps.push(await record(session, NOW, 0, channel, input, { note }));
    await settle();
  };
  const start = async (input: Record<string, unknown>, note: string) => {
    await call("generation:start", { ...w, ...input }, note);
    steps.push(
      await record(session, NOW, 0, "generation:list", w, {
        note: `${note}: afterwards`,
        rows: rowsAfter,
      }),
    );
  };
  const importFile = async (name: string) => {
    const path = join(folder, name);
    writeFileSync(path, FILES[name] as string);
    session.picked.splice(0, session.picked.length, path);
    const taken = await record(session, NOW, 0, "material:import", w, { note: `import ${name}` });
    await settle();
    steps.push({
      ...taken,
      files: [{ name, base64: Buffer.from(FILES[name] as string).toString("base64") }],
    } as Step);
  };
  for (const name of Object.keys(FILES)) await importFile(name);
  const [cells, plain, exams, breaks, empty] = [10, 11, 12, 13, 14];
  const card = { materialId: cells, kind: "card", subtype: "qa", quantity: 8 };
  const exam = { materialId: cells, kind: "question", subtype: "multiple_choice_4", quantity: 6 };

  await call("generation:estimate", { ...w, ...card }, "cards of an analyzed material");
  await call("generation:estimate", { ...w, ...exam }, "questions of an analyzed material");
  await call(
    "generation:estimate",
    { ...w, ...card, materialId: plain, quantity: 60, instructions: "  Foque nos exemplos.  " },
    "a material that was not analyzed, with instructions",
  );
  await call("generation:estimate", { ...w, ...exam, materialId: exams }, "only exam questions");
  const refused: [string, Record<string, unknown>][] = [
    ["only exam questions cannot make cards", { ...card, materialId: exams }],
    ["no material and no topic", { kind: "card", subtype: "qa", quantity: 5 }],
    ["a question profile asked as a card", { ...card, subtype: "certo_errado" }],
    ["a card type asked as a question", { ...exam, subtype: "qa", quantity: 31 }],
    ["too many cards", { ...card, quantity: 61 }],
    ["pages upside down", { ...card, pageFrom: 3, pageTo: 2 }],
    ["instructions too long", { ...card, instructions: "a".repeat(501) }],
    ["a material that does not exist", { ...card, materialId: 999 }],
    ["a material that was not indexed", { ...card, materialId: empty }],
    ["a page range with no text", { ...card, pageFrom: 5 }],
    ["a topic that does not exist", { kind: "card", subtype: "qa", quantity: 5, topicId: 999 }],
  ];
  for (const [note, input] of refused) await call("generation:estimate", { ...w, ...input }, note);
  await call(
    "generation:start",
    { ...w, ...card, variations: true },
    "variations with nothing approved yet",
  );

  await start(card, "cards of an analyzed material");
  await start(
    { ...card, subtype: "cloze", quantity: 30 },
    "more cards than the model gives: two rounds",
  );
  await start(
    {
      ...card,
      subtype: "true_false",
      quantity: 1,
      topicName: "  membrana   CELULAR ",
      instructions: "Só o essencial.",
    },
    "into a named topic, taking only what was asked",
  );
  await start(
    { ...card, subtype: "compare", quantity: 6, materialId: plain },
    "by size, with no analysis",
  );
  await start({ ...exam, subtype: "certo_errado", quantity: 4 }, "right or wrong");
  await start({ ...exam, subtype: "multiple_choice_5", quantity: 3 }, "five options");
  await start({ ...exam, subtype: "calculation_4", quantity: 4 }, "calculation questions");
  await start({ ...card, materialId: breaks, quantity: 20 }, "a batch the provider fails");

  const first = query<{ id: number }>(
    "SELECT MIN(run_id) AS id FROM item WHERE chunk_id IN (SELECT id FROM chunk WHERE material_id = 10)",
  )[0]?.id as number;
  await call("review:approveAll", { ...w, runId: first }, "approve the first cards");
  await start({ ...card, quantity: 4, variations: true }, "variations of the approved cards");

  const approved = query<{ id: number; topic: number }>(
    `SELECT id, topic_id AS topic FROM item WHERE run_id = ${first} AND status = 'approved' ORDER BY id`,
  );
  const target = approved[1] as { id: number; topic: number };
  await call("study:rate", { ...w, itemId: target.id, rating: 1 }, "a card the person fails");
  await call(
    "generation:estimate",
    { ...w, topicId: target.topic, kind: "card", subtype: "qa", quantity: 5 },
    "training a topic",
  );
  await start(
    { topicId: target.topic, kind: "card", subtype: "qa", quantity: 3 },
    "training a topic",
  );
  await start(
    {
      topicId: target.topic,
      kind: "question",
      subtype: "multiple_choice_4",
      quantity: 3,
      variations: false,
    },
    "training a topic with questions",
  );

  const last = query<{ id: number }>("SELECT MAX(id) AS id FROM generation_run")[0]?.id as number;
  await call("generation:get", { ...w, runId: last }, "one run");
  await call("generation:get", { ...w, runId: 9999 }, "a run that does not exist");
  await call("generation:cancel", { ...w, runId: last }, "cancel a run that already ended");
  await call("generation:cancel", { ...w, runId: 9999 }, "cancel a run that does not exist");
  await call("settings:get", {}, "what the generations cost");
  await call("settings:save", { generationModel: "someone/unpriced" }, "a model with no price");
  await call("generation:estimate", { ...w, ...card }, "no price, no estimate");
  await call("settings:save", { monthlyLimitUsd: 1 }, "a limit below what was spent");
  await call("generation:start", { ...w, ...card }, "asked for with the limit reached");
  return steps;
}

/** The schemas of the answers and the pure rules, over texts picked to exercise them. */
export function generationRules(): unknown {
  const expressions = [
    "1000 * (1 + 0.05)^2",
    "10 / 4",
    "2 ^ 3 ^ 2",
    "-2^2",
    "sqrt(16) + ln(e) + log10(1000)",
    "abs(-3) × 2 ÷ 4 − 1",
    "pi * 2",
    "1e3 + 2.5E-1",
    "1/0",
    "2 +",
    "(2",
    "juros(2)",
    "2 2",
    "",
    "1,5 + 1",
    "exp(1)",
    "--3",
    "+4",
  ];
  const texts = [
    "R$ 1.234,56",
    "1,234.56",
    "12.345.678",
    "1.5",
    "0,25%",
    "−3 graus",
    "- 7",
    "1.234",
    "1234.5678",
    "nada",
    "1,2,3",
  ];
  const formats: [number, number][] = [
    [1.005, 2],
    [2.675, 2],
    [0.5, 0],
    [1.5, 0],
    [-0.001, 2],
    [1234567.891, 2],
    [999.995, 2],
    [1e21, 0],
    [1e-7, 6],
    [100, 0],
    [0, 3],
    [-1234.5, 1],
    [1102.5, 6],
    [0.1 + 0.2, 6],
  ];
  const sentences = [
    "Segundo o texto, o que é?",
    "De acordo com a figura, quanto vale?",
    "O trecho a seguir trata de quê?",
    "Nesta questão, qual é a regra?",
    "O que diz o comentário?",
    "Qual é a regra da crase?",
    "O que é um texto?",
    "A alternativa B está certa?",
    "Com base na apostila, responda.",
    "Qual a função da membrana?",
    "Baseando-se nos quadros, calcule.",
  ];
  const labels = [
    "Elasticidade-renda real",
    "As Funções do 2º grau",
    "Ação e reação",
    "os Gases",
    "e de",
    "Bis",
  ];
  return {
    schemas: {
      CardBatch: z.toJSONSchema(cardBatchSchema),
      QuestionBatch: z.toJSONSchema(questionBatchSchema),
      JudgeBatch: z.toJSONSchema(judgeBatchSchema),
      RelevanceBatch: z.toJSONSchema(relevanceBatchSchema),
    },
    evaluate: expressions.map((text) => ({ text, value: evaluate(text) })),
    numbers: texts.map((text) => ({ text, values: numbersIn(text) })),
    format: formats.map(([value, decimals]) => ({
      value,
      decimals,
      text: formatNumber(value, decimals),
      fixed: Number(value.toFixed(decimals)),
    })),
    dependsOnSource: sentences.map((text) => ({
      text,
      front: dependsOnSource(text, true),
      statement: dependsOnSource(text),
    })),
    topicWords: labels.map((text) => ({ text, words: topicWords(text) })),
  };
}
