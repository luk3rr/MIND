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
  const calls = recorded(scenarios);
  return CHANNELS.map((channel) => {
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
          ...(REFUSED[channel] ?? []).map(([id, payload, note]) => invalid(id, payload, note)),
        ],
      },
      output: {
        valid: outputs.map((payload, index) => ({ id: `scenario-${index + 1}`, payload })),
        invalid: outputInvalid,
      },
    };
  });
}
