/*
 * Filename: study-contract.ts
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { CONTRACT_VERSION } from "../../src/core/contracts/index.js";
import type { ChannelName } from "../../src/core/contracts/index.js";
import { invalid, without } from "./contract.js";
import type { Case, ChannelFixture, InvalidCase } from "./contract.js";

/** The scenarios of the study workspace (see `study.ts`); only the recorded calls matter here. */
export type StudyScenarios = Record<string, unknown>;

interface Recorded {
  channel: string;
  input: Record<string, unknown>;
  ok: boolean;
  output?: unknown;
}

/** Every call recorded in the scenarios, in the order of the file. */
function recorded(value: unknown, found: Recorded[] = []): Recorded[] {
  if (Array.isArray(value)) {
    for (const entry of value) recorded(entry, found);
  } else if (value !== null && typeof value === "object") {
    const record = value as Record<string, unknown>;
    if (typeof record.channel === "string" && "input" in record && "ok" in record) {
      found.push(record as unknown as Recorded);
    } else {
      for (const entry of Object.values(record)) recorded(entry, found);
    }
  }
  return found;
}

/** At most `limit` distinct values, spread over the list (the first, the last and some in between). */
function spread<T>(values: T[], limit: number): T[] {
  const distinct = [...new Map(values.map((entry) => [JSON.stringify(entry), entry])).values()];
  if (distinct.length <= limit) return distinct;
  return Array.from(
    { length: limit },
    (_, index) => distinct[Math.round((index * (distinct.length - 1)) / (limit - 1))] as T,
  );
}

/** More valid inputs for `study:next`: the filters, the mix and the other options the scenarios use. */
export function studyNextInputs(scenarios: StudyScenarios): Case[] {
  const inputs = recorded(scenarios)
    .filter((call) => call.channel === "study:next" && call.ok)
    .map((call) => call.input);
  return spread(inputs, 8).map((payload, index) => ({ id: `scenario-${index + 1}`, payload }));
}

/** Inputs the schemas must refuse, per channel, besides a missing, zero or extra `workspaceId`. */
const REFUSED: Record<string, [string, Record<string, unknown>, string][]> = {
  "study:today": [["topic-zero", { workspaceId: 1, filter: { topicId: 0 } }, "ids start at 1"]],
  "study:rate": [
    ["rating-five", { workspaceId: 1, itemId: 1, rating: 5 }, "ratings are 1 to 4"],
    ["rating-zero", { workspaceId: 1, itemId: 1, rating: 0 }, "ratings are 1 to 4"],
    ["item-zero", { workspaceId: 1, itemId: 0, rating: 3 }, "ids start at 1"],
    [
      "negative-duration",
      { workspaceId: 1, itemId: 1, rating: 3, durationMs: -1 },
      "no negative time",
    ],
    [
      "duration-over-a-day",
      { workspaceId: 1, itemId: 1, rating: 3, durationMs: 86_400_001 },
      "at most a day",
    ],
  ],
  "study:saveSettings": [
    [
      "steps-too-long",
      { workspaceId: 1, learningSteps: "1m ".repeat(30) },
      "at most 80 characters",
    ],
    ["fuzz-as-text", { workspaceId: 1, enableFuzz: "yes" }, "enableFuzz is a boolean"],
  ],
  "time:start": [["topic-zero", { workspaceId: 1, topicId: 0 }, "ids start at 1"]],
  "time:activity": [
    ["manual-source", { workspaceId: 1, source: "manual" }, "manual is not an activity"],
    ["unknown-source", { workspaceId: 1, source: "chat" }, "an unknown source"],
    ["missing-source", { workspaceId: 1 }, "the source is needed"],
  ],
  "time:saveSettings": [
    ["idle-as-text", { workspaceId: 1, idleSeconds: "60" }, "idleSeconds is a number"],
  ],
  "time:stats": [
    ["fourteen-days", { workspaceId: 1, days: 14 }, "days is 7 or 30"],
    ["missing-days", { workspaceId: 1 }, "days is needed"],
  ],
  "time:sessions": [
    ["limit-zero", { workspaceId: 1, limit: 0 }, "limit is 1 to 200"],
    ["limit-over", { workspaceId: 1, limit: 201 }, "limit is 1 to 200"],
  ],
  "time:deleteSession": [
    ["id-zero", { workspaceId: 1, id: 0 }, "ids start at 1"],
    ["missing-id", { workspaceId: 1 }, "the id is needed"],
  ],
  "stats:calibration": [
    ["days-zero", { workspaceId: 1, days: 0 }, "days is 1 to 365"],
    ["days-over", { workspaceId: 1, days: 366 }, "days is 1 to 365"],
  ],
};

const CHANNELS: ChannelName[] = [
  "study:today",
  "study:rate",
  "study:undo",
  "study:saveSettings",
  "today:summary",
  "time:state",
  "time:start",
  "time:pause",
  "time:resume",
  "time:stop",
  "time:activity",
  "time:blur",
  "time:getSettings",
  "time:saveSettings",
  "time:stats",
  "time:sessions",
  "time:deleteSession",
  "stats:overview",
  "stats:calibration",
  "stats:materials",
];

function commonRefusals(channel: string, valid: Record<string, unknown>): InvalidCase[] {
  if (!("workspaceId" in valid)) {
    return [invalid("extra-field", { ...valid, extra: 1 }, "unknown fields are rejected")];
  }
  const rest = Object.fromEntries(Object.entries(valid).filter(([key]) => key !== "workspaceId"));
  return [
    invalid("missing-workspace", rest, "workspaceId is needed"),
    invalid("workspace-zero", { ...valid, workspaceId: 0 }, "workspace ids start at 1"),
    invalid("workspace-as-text", { ...valid, workspaceId: "1" }, "workspaceId is a number"),
    invalid("extra-field", { ...valid, extra: 1 }, "unknown fields are rejected"),
  ];
}

/** Valid and invalid payloads of the channels of the study loop, from the calls the scenarios recorded. */
export function studyContractFixtures(scenarios: StudyScenarios): ChannelFixture[] {
  return contractFixturesFor(scenarios, CHANNELS, REFUSED);
}

/** The same for any list of channels, with the inputs its own schemas must refuse. */
export function contractFixturesFor(
  scenarios: StudyScenarios,
  channels: ChannelName[],
  refused: Record<string, [string, Record<string, unknown>, string][]>,
): ChannelFixture[] {
  const calls = recorded(scenarios);
  return channels.map((channel) => {
    const own = calls.filter((call) => call.channel === channel);
    const accepted = own.filter((call) => call.ok);
    if (accepted.length === 0) throw new Error(`no scenario calls ${channel}`);
    const inputs = spread(
      accepted.map((call) => call.input),
      4,
    );
    const outputs = spread(
      accepted.map((call) => call.output),
      4,
    );
    const first = inputs[0] as Record<string, unknown>;
    const sample = outputs[0] as Record<string, unknown>;
    const firstKey = Object.keys(sample)[0];
    const outputInvalid: InvalidCase[] = firstKey
      ? [invalid(`missing-${firstKey}`, without(sample, [firstKey]), `${firstKey} is needed`)]
      : [];
    return {
      channel,
      contractVersion: CONTRACT_VERSION,
      input: {
        valid: inputs.map((payload, index) => ({ id: `scenario-${index + 1}`, payload })),
        invalid: [
          ...commonRefusals(channel, first),
          ...(refused[channel] ?? []).map(([id, payload, note]) => invalid(id, payload, note)),
        ],
      },
      output: {
        valid: outputs.map((payload, index) => ({ id: `scenario-${index + 1}`, payload })),
        invalid: outputInvalid,
      },
    };
  });
}

const WS = { workspaceId: 1 };

/** Inputs the schemas of the practice, pre-test, notebook, topic and workspace channels must refuse. */
const PRACTICE_REFUSED: Record<string, [string, Record<string, unknown>, string][]> = {
  "practice:next": [
    ["exclude-zero", { ...WS, exclude: [0] }, "ids start at 1"],
    [
      "exclude-too-many",
      { ...WS, exclude: Array.from({ length: 1001 }, (_, i) => i + 1) },
      "at most 1000 ids",
    ],
    ["mix-unknown", { ...WS, mix: { by: "year", afterKey: null } }, "mix by topic or material"],
    ["redo-as-text", { ...WS, redo: "yes" }, "redo is a boolean"],
  ],
  "practice:answer": [
    ["item-zero", { ...WS, itemId: 0, answer: "A" }, "ids start at 1"],
    ["answer-too-long", { ...WS, itemId: 1, answer: "ABCDEFGHI" }, "at most 8 characters"],
    ["negative-seconds", { ...WS, itemId: 1, answer: "A", seconds: -1 }, "no negative time"],
    ["seconds-over-a-day", { ...WS, itemId: 1, answer: "A", seconds: 86_401 }, "at most a day"],
    ["confidence-four", { ...WS, itemId: 1, answer: "A", confidence: 4 }, "confidence is 1 to 3"],
    ["confidence-zero", { ...WS, itemId: 1, answer: "A", confidence: 0 }, "confidence is 1 to 3"],
    ["missing-answer", { ...WS, itemId: 1 }, "the answer is needed"],
  ],
  "practice:counts": [["topic-zero", { ...WS, filter: { topicId: 0 } }, "ids start at 1"]],
  "practice:saveSettings": [
    ["unknown-mode", { ...WS, feedback: "weekly" }, "an unknown feedback mode"],
    ["confidence-as-text", { ...WS, confidence: "yes" }, "confidence is a boolean"],
    ["interleave-as-number", { ...WS, interleave: 1 }, "interleave is a boolean"],
  ],
  "practice:openFeedback": [
    ["limit-zero", { ...WS, limit: 0 }, "limit is 1 to 200"],
    ["limit-over", { ...WS, limit: 201 }, "limit is 1 to 200"],
  ],
  "practice:releaseBlock": [
    ["empty-block", { ...WS, attemptIds: [] }, "at least one answer"],
    ["id-zero", { ...WS, attemptIds: [0] }, "ids start at 1"],
    [
      "block-too-big",
      { ...WS, attemptIds: Array.from({ length: 101 }, (_, i) => i + 1) },
      "at most 100 answers",
    ],
  ],
  "pretest:start": [
    ["material-zero", { ...WS, materialId: 0, count: 3 }, "ids start at 1"],
    ["count-as-text", { ...WS, materialId: 1, count: "3" }, "count is a number"],
    ["count-fraction", { ...WS, materialId: 1, count: 2.5 }, "count is an integer"],
  ],
  "pretest:answer": [
    ["empty-round", { ...WS, roundId: "", itemId: 1, answer: "A" }, "the round id is needed"],
    ["round-too-long", { ...WS, roundId: "x".repeat(65), itemId: 1, answer: "A" }, "at most 64"],
    ["confidence-four", { ...WS, roundId: "r", itemId: 1, answer: "A", confidence: 4 }, "1 to 3"],
  ],
  "pretest:summary": [["empty-round", { ...WS, roundId: "" }, "the round id is needed"]],
  "pretest:history": [["material-zero", { ...WS, materialId: 0 }, "ids start at 1"]],
  "errors:list": [["topic-zero", { ...WS, topicId: 0 }, "ids start at 1"]],
  "errors:makeCard": [["question-zero", { ...WS, questionId: 0 }, "ids start at 1"]],
  "topics:rename": [
    ["topic-zero", { ...WS, topicId: 0, name: "x" }, "ids start at 1"],
    ["name-too-long", { ...WS, topicId: 1, name: "x".repeat(201) }, "at most 200 characters"],
    ["missing-name", { ...WS, topicId: 1 }, "the name is needed"],
  ],
  "topics:merge": [
    ["source-zero", { ...WS, sourceId: 0, targetId: 1 }, "ids start at 1"],
    ["missing-target", { ...WS, sourceId: 1 }, "the target is needed"],
  ],
  "topics:delete": [["topic-zero", { ...WS, topicId: 0 }, "ids start at 1"]],
  "workspace:create": [
    ["name-too-long", { name: "x".repeat(501) }, "at most 500 characters"],
    ["missing-name", {}, "the name is needed"],
    ["name-as-number", { name: 1 }, "the name is text"],
  ],
  "workspace:rename": [
    ["id-zero", { id: 0, name: "x" }, "ids start at 1"],
    ["missing-name", { id: 1 }, "the name is needed"],
  ],
  "workspace:delete": [
    ["id-zero", { id: 0 }, "ids start at 1"],
    ["missing-id", {}, "the id is needed"],
  ],
};

const PRACTICE_CHANNELS: ChannelName[] = [
  "practice:next",
  "practice:answer",
  "practice:counts",
  "practice:facets",
  "practice:settings",
  "practice:saveSettings",
  "practice:pendingCount",
  "practice:openFeedback",
  "practice:releaseBlock",
  "practice:releaseAbandoned",
  "pretest:start",
  "pretest:answer",
  "pretest:summary",
  "pretest:history",
  "errors:list",
  "errors:makeCard",
  "topics:list",
  "topics:rename",
  "topics:merge",
  "topics:delete",
  "workspace:create",
  "workspace:rename",
  "workspace:delete",
];

/** Valid and invalid payloads of the practice, pre-test, notebook, topic and workspace channels. */
export function practiceContractFixtures(scenarios: StudyScenarios): ChannelFixture[] {
  return contractFixturesFor(scenarios, PRACTICE_CHANNELS, PRACTICE_REFUSED);
}

/** Inputs the schemas of the library channels must refuse. */
const LIBRARY_REFUSED: Record<string, [string, Record<string, unknown>, string][]> = {
  "material:rename": [
    ["id-zero", { ...WS, id: 0, title: "x" }, "ids start at 1"],
    ["title-too-long", { ...WS, id: 1, title: "x".repeat(1001) }, "at most 1000 characters"],
    ["missing-title", { ...WS, id: 1 }, "the title is needed"],
  ],
  "material:setSubject": [
    ["id-zero", { ...WS, id: 0, subject: "x" }, "ids start at 1"],
    ["subject-too-long", { ...WS, id: 1, subject: "x".repeat(201) }, "at most 200 characters"],
    ["subject-missing", { ...WS, id: 1 }, "the subject may be null but is needed"],
  ],
  "material:setChunkLabel": [
    ["chunk-zero", { ...WS, chunkId: 0, role: "concept" }, "ids start at 1"],
    ["unknown-role", { ...WS, chunkId: 1, role: "poem" }, "an unknown role"],
    ["starts-as-text", { ...WS, chunkId: 1, startsUnit: "yes" }, "startsUnit is a boolean"],
  ],
  "material:delete": [["id-zero", { ...WS, id: 0 }, "ids start at 1"]],
  "material:chunks": [
    ["material-zero", { ...WS, materialId: 0 }, "ids start at 1"],
    ["limit-zero", { ...WS, materialId: 1, limit: 0 }, "limit is 1 to 200"],
    ["limit-over", { ...WS, materialId: 1, limit: 201 }, "limit is 1 to 200"],
    ["negative-offset", { ...WS, materialId: 1, offset: -1 }, "no negative offset"],
    ["unknown-role", { ...WS, materialId: 1, role: "poem" }, "an unknown role"],
  ],
  "material:search": [
    ["query-too-long", { ...WS, query: "x".repeat(501) }, "at most 500 characters"],
    ["limit-zero", { ...WS, query: "a", limit: 0 }, "limit is 1 to 100"],
    ["limit-over", { ...WS, query: "a", limit: 101 }, "limit is 1 to 100"],
    ["missing-query", { ...WS }, "the query is needed"],
  ],
};

const LIBRARY_CHANNELS: ChannelName[] = [
  "material:list",
  "material:rename",
  "material:setSubject",
  "material:setChunkLabel",
  "material:delete",
  "material:chunks",
  "material:search",
];

/** Valid and invalid payloads of the library channels, from the calls the library scenarios recorded. */
export function libraryContractFixtures(scenarios: StudyScenarios): ChannelFixture[] {
  return contractFixturesFor(scenarios, LIBRARY_CHANNELS, LIBRARY_REFUSED);
}

/** Inputs the schemas of the review channels must refuse. */
const REVIEW_REFUSED: Record<string, [string, Record<string, unknown>, string][]> = {
  "review:list": [
    ["run-zero", { ...WS, runId: 0 }, "ids start at 1"],
    ["unknown-status", { ...WS, runId: 1, status: "old" }, "an unknown status"],
  ],
  "review:get": [["item-zero", { ...WS, itemId: 0 }, "ids start at 1"]],
  "review:approve": [
    ["no-ids", { ...WS, ids: [] }, "at least one id"],
    ["id-zero", { ...WS, ids: [0] }, "ids start at 1"],
    ["too-many", { ...WS, ids: Array.from({ length: 1001 }, (_, i) => i + 1) }, "at most 1000 ids"],
  ],
  "review:discard": [["no-ids", { ...WS, ids: [] }, "at least one id"]],
  "review:approveAll": [["run-zero", { ...WS, runId: 0 }, "ids start at 1"]],
  "review:edit": [
    ["item-zero", { ...WS, itemId: 0, front: "a", back: "b", topic: null }, "ids start at 1"],
    [
      "front-too-long",
      { ...WS, itemId: 1, front: "x".repeat(5001), back: "b", topic: null },
      "at most 5000",
    ],
    [
      "topic-too-long",
      { ...WS, itemId: 1, front: "a", back: "b", topic: "x".repeat(201) },
      "at most 200",
    ],
    [
      "topic-missing",
      { ...WS, itemId: 1, front: "a", back: "b" },
      "the topic may be null but is needed",
    ],
    [
      "too-many-options",
      {
        ...WS,
        itemId: 1,
        front: "a",
        back: "b",
        topic: null,
        options: Array.from({ length: 11 }, () => ({ key: "A", text: "x", why: "y" })),
      },
      "at most 10 options",
    ],
  ],
  "review:discardApproved": [["item-zero", { ...WS, itemId: 0 }, "ids start at 1"]],
  "review:restore": [["item-zero", { ...WS, itemId: 0 }, "ids start at 1"]],
  "image:get": [
    ["hash-short", { ...WS, hash: "abc" }, "a hash is 64 hex characters"],
    ["hash-upper", { ...WS, hash: "A".repeat(64) }, "lower-case hex only"],
  ],
  "image:sweep": [["now-text", { ...WS, now: "yes" }, "now is a boolean"]],
  "items:create": [
    [
      "origin-import",
      { ...WS, draft: { kind: "card", subtype: "qa", front: "a", back: "b" }, origin: "import" },
      "import is not a manual origin",
    ],
    [
      "unknown-kind",
      { ...WS, draft: { kind: "note" }, origin: "manual" },
      "an unknown kind of item",
    ],
    [
      "front-too-long",
      {
        ...WS,
        draft: { kind: "card", subtype: "qa", front: "x".repeat(5001), back: "b" },
        origin: "manual",
      },
      "at most 5000 characters",
    ],
    [
      "quote-empty",
      {
        ...WS,
        draft: { kind: "card", subtype: "qa", front: "a", back: "b" },
        origin: "manual",
        source: { materialId: 1, page: 1, quote: "" },
      },
      "a quote is needed",
    ],
  ],
  "source:resolve": [
    ["text-empty", { ...WS, materialId: 1, page: 1, text: "" }, "the text is needed"],
    ["page-zero", { ...WS, materialId: 1, page: 0, text: "a" }, "pages start at 1"],
    [
      "text-too-long",
      { ...WS, materialId: 1, page: 1, text: "x".repeat(8001) },
      "at most 8000 characters",
    ],
  ],
  "items:bulk": [
    ["no-ids", { ...WS, ids: [], action: "approve" }, "at least one id"],
    ["unknown-action", { ...WS, ids: [1], action: "burn" }, "an unknown action"],
    ["topic-too-long", { ...WS, ids: [1], action: "topic", topic: "x".repeat(201) }, "at most 200"],
  ],
};

const REVIEW_CHANNELS: ChannelName[] = [
  "image:get",
  "image:stats",
  "image:sweep",
  "items:create",
  "source:resolve",
  "generation:list",
  "review:list",
  "review:get",
  "review:approve",
  "review:discard",
  "review:approveAll",
  "review:edit",
  "review:discardApproved",
  "review:restore",
  "items:bulk",
];

/** Valid and invalid payloads of the review channels, from the calls the review scenarios recorded. */
export function reviewContractFixtures(scenarios: StudyScenarios): ChannelFixture[] {
  return contractFixturesFor(scenarios, REVIEW_CHANNELS, REVIEW_REFUSED);
}

/** Inputs the schemas of the settings channels must refuse. */
const SETTINGS_REFUSED: Record<string, [string, Record<string, unknown>, string][]> = {
  "settings:save": [
    ["model-too-long", { generationModel: "x".repeat(201) }, "at most 200 characters"],
    ["key-too-long", { apiKey: "k".repeat(501) }, "at most 500 characters"],
    ["limit-text", { monthlyLimitUsd: "5" }, "the limit is a number"],
  ],
  "settings:setConsent": [["given-text", { given: "yes" }, "given is a boolean"]],
  "settings:getCost": [
    ["month-zero", { year: 2026, month: 0 }, "months are 1 to 12"],
    ["month-thirteen", { year: 2026, month: 13 }, "months are 1 to 12"],
    ["year-too-old", { year: 1999, month: 1 }, "years start at 2000"],
    ["missing-year", { month: 1 }, "the year is needed"],
  ],
};

const SETTINGS_CHANNELS: ChannelName[] = [
  "settings:get",
  "settings:save",
  "settings:clearKey",
  "settings:setConsent",
  "settings:getCost",
];

/** Valid and invalid payloads of the settings channels, from the calls the settings scenario recorded. */
export function settingsContractFixtures(scenarios: StudyScenarios): ChannelFixture[] {
  return contractFixturesFor(scenarios, SETTINGS_CHANNELS, SETTINGS_REFUSED);
}

/** Inputs the schema of `assist:improve` must refuse. */
const ASSIST_REFUSED: Record<string, [string, Record<string, unknown>, string][]> = {
  "assist:improve": [
    [
      "unknown-action",
      { ...WS, action: "rewrite", draft: { kind: "card", subtype: "qa", front: "a", back: "b" } },
      "an unknown action",
    ],
    [
      "instruction-too-long",
      {
        ...WS,
        action: "adjust",
        instruction: "x".repeat(501),
        draft: { kind: "card", subtype: "qa", front: "a", back: "b" },
      },
      "at most 500 characters",
    ],
    [
      "quote-too-long",
      {
        ...WS,
        action: "improve",
        quote: "x".repeat(2001),
        draft: { kind: "card", subtype: "qa", front: "a", back: "b" },
      },
      "at most 2000 characters",
    ],
    ["no-draft", { ...WS, action: "improve" }, "the item is needed"],
  ],
};

/** Valid and invalid payloads of `assist:improve`, from the calls the assist scenario recorded. */
export function assistContractFixtures(scenarios: StudyScenarios): ChannelFixture[] {
  return contractFixturesFor(scenarios, ["assist:improve"], ASSIST_REFUSED);
}
