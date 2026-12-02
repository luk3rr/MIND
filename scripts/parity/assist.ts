/*
 * Filename: assist.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { join } from "node:path";
import Database from "better-sqlite3";
import { buildAssistMessages } from "../../src/core/assist/prompts.js";
import type { AssistAction } from "../../src/core/assist/prompts.js";
import type { ItemDraft } from "../../src/core/authoring/validate.js";
import { SEED } from "./settings.js";
import { record, scenario } from "./study.js";
import type { Step } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const w = { workspaceId: 1 };

const card = (front: string, back: string, subtype = "qa") => ({
  kind: "card",
  subtype,
  front,
  back,
});

const multiple = {
  kind: "question",
  subtype: "multiple_choice",
  statement: "Qual organela produz energia?",
  options: [
    { key: "A", text: "Mitocôndria", why: "Produz ATP." },
    { key: "B", text: "Ribossomo", why: "Faz proteínas." },
  ],
  answer: "A",
  explanation: "A respiração celular acontece nela.",
};

const certoErrado = {
  kind: "question",
  subtype: "certo_errado",
  statement: "O núcleo faz a respiração celular.",
  options: [],
  answer: "E",
  explanation: "Quem faz é a mitocôndria.",
};

/** Records `assist:improve` with the scripted provider, with the clock frozen like the settings scenario does. */
export async function buildAssist(reviewDir: string): Promise<Step[]> {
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
        const call = async (channel: string, input: Record<string, unknown>, note: string) => {
          minutes += 1;
          const at = new RealDate(RealDate.parse(NOW) + minutes * 60_000).toISOString();
          steps.push(await record(session, at, 0, channel, input, { note }));
        };
        const improve = (draft: object, note: string, extra: Record<string, unknown> = {}) =>
          call("assist:improve", { ...w, action: "improve", draft, ...extra }, note);
        await improve(card("O que é uma célula?", "A unidade da vida."), "a card");
        await improve(card("A {{c1::mitocôndria}} produz ATP.", "", "cloze"), "a cloze card");
        await improve(
          card("O sol é uma estrela", "Verdadeiro. Pela massa.", "true_false"),
          "a true or false card",
          { topic: "Astronomia", quote: "O Sol é uma estrela de tipo G." },
        );
        await improve(multiple, "a multiple choice question");
        await improve(certoErrado, "a certo ou errado question");
        await call(
          "assist:improve",
          { ...w, action: "fix", draft: card("Fronte com erro", "Resposta") },
          "fixing a card",
        );
        await call(
          "assist:improve",
          {
            ...w,
            action: "adjust",
            instruction: "Deixe mais curto",
            draft: card("Pergunta longa?", "Resposta longa."),
          },
          "adjusting with a request",
        );
        await call(
          "assist:improve",
          { ...w, action: "adjust", draft: card("Pergunta?", "Resposta.") },
          "adjusting without a request",
        );
        await call(
          "assist:improve",
          { ...w, action: "adjust", instruction: "   ", draft: card("Pergunta?", "Resposta.") },
          "adjusting with a blank request",
        );
        await improve(card("", "   "), "a card with no text");
        await improve({ ...multiple, statement: "  " }, "a question with no statement");
        await improve(
          card("Afirmação", "Talvez", "true_false"),
          "a true or false card the model cannot make valid",
        );
        await call("settings:save", { monthlyLimitUsd: 1 }, "a limit below what was spent");
        await improve(card("O que é uma célula?", "A unidade da vida."), "the limit is reached");
        await call("settings:save", { monthlyLimitUsd: 5 }, "the limit goes back");
        await improve(card("O que é uma célula?", "A unidade da vida."), "and it works again");
        return steps;
      },
      "study",
    );
  } finally {
    globalThis.Date = RealDate;
  }
}

/** What goes to the model for a few requests: the text of both messages. */
export function assistPrompts(): unknown[] {
  const requests: {
    action: AssistAction;
    instruction?: string;
    draft: object;
    topic?: string | null;
    quote?: string;
  }[] = [
    { action: "improve", draft: card("O que é uma célula?", "A unidade da vida.") },
    {
      action: "fix",
      draft: card("A {{c1::mitocôndria}} produz ATP.", "", "cloze"),
      topic: "Biologia",
    },
    {
      action: "adjust",
      instruction: "  Deixe mais curto  ",
      draft: card("O sol é uma estrela", "Verdadeiro. Pela massa.", "true_false"),
      quote: "  O Sol é uma estrela de tipo G.  ",
    },
    { action: "improve", draft: card("Mitose vs meiose", "Tabela.", "compare"), topic: null },
    {
      action: "improve",
      draft: multiple,
      topic: "Biologia celular",
      quote: "A mitocôndria produz ATP.",
    },
    { action: "adjust", instruction: "Mais difícil", draft: certoErrado },
  ];
  return requests.map((request) => ({
    request,
    messages: buildAssistMessages({ ...request, draft: request.draft as ItemDraft }),
  }));
}
