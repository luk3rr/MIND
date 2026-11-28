/*
 * Filename: contract.ts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { CONTRACT_VERSION, ERROR_CODES, channels } from "../../src/core/contracts/index.js";
import type { ChannelName } from "../../src/core/contracts/index.js";
import type { Sample } from "./sample.js";
import { studyContractFixtures, studyNextInputs } from "./study-contract.js";
import type { StudyScenarios } from "./study-contract.js";

export interface Case {
  id: string;
  payload: unknown;
  note?: string;
}

export interface InvalidCase extends Case {
  /** The code the router answers for a payload that breaks the schema. */
  code: "VALIDATION_ERROR";
}

export interface Side {
  valid: Case[];
  invalid: InvalidCase[];
}

export interface ChannelFixture {
  channel: ChannelName;
  contractVersion: number;
  input: Side;
  output: Side;
}

export function invalid(id: string, payload: unknown, note: string): InvalidCase {
  return { id, payload, note, code: "VALIDATION_ERROR" };
}

/** Throws when a case does not behave as the zod schema says, so a stale fixture never ships. */
export function verify(channel: ChannelName, side: "input" | "output", fixture: Side): void {
  const schema = channels[channel][side];
  for (const entry of fixture.valid) {
    if (!schema.safeParse(entry.payload).success) {
      throw new Error(`${channel} ${side} ${entry.id} should be valid`);
    }
  }
  for (const entry of fixture.invalid) {
    if (schema.safeParse(entry.payload).success) {
      throw new Error(`${channel} ${side} ${entry.id} should be invalid`);
    }
  }
}

export function without(value: unknown, path: (string | number)[]): unknown {
  const copy = structuredClone(value) as Record<string, unknown>;
  let cursor: Record<string, unknown> = copy;
  for (const key of path.slice(0, -1)) cursor = cursor[key] as Record<string, unknown>;
  const last = path[path.length - 1];
  if (last === undefined) throw new Error("empty path");
  Reflect.deleteProperty(cursor, String(last));
  return copy;
}

export function changed(value: unknown, path: (string | number)[], next: unknown): unknown {
  const copy = structuredClone(value) as Record<string, unknown>;
  let cursor: Record<string, unknown> = copy;
  for (const key of path.slice(0, -1)) cursor = cursor[key] as Record<string, unknown>;
  const last = path[path.length - 1];
  if (last === undefined) throw new Error("empty path");
  cursor[String(last)] = next;
  return copy;
}

/** Valid and invalid payloads of the channels the multiplatform skeleton uses. */
export function contractFixtures(sample: Sample, scenarios: StudyScenarios): ChannelFixture[] {
  const workspaceList = sample.golden.workspaceList;
  const itemsList = sample.golden.itemsList;
  const studyNext = sample.golden.studyNext;
  const reviewed = studyNext["1"];
  const fresh = studyNext["3"];

  const fixtures: ChannelFixture[] = [
    {
      channel: "workspace:list",
      contractVersion: CONTRACT_VERSION,
      input: {
        valid: [{ id: "empty", payload: {} }],
        invalid: [invalid("extra-field", { extra: 1 }, "unknown fields are rejected")],
      },
      output: {
        valid: [
          { id: "golden-sample", payload: workspaceList, note: "answered by the real handler" },
        ],
        invalid: [
          invalid(
            "id-as-text",
            changed(workspaceList, ["workspaces", 0, "id"], "1"),
            "id must be a number",
          ),
          invalid(
            "missing-name",
            without(workspaceList, ["workspaces", 0, "name"]),
            "name is required",
          ),
        ],
      },
    },
    {
      channel: "items:list",
      contractVersion: CONTRACT_VERSION,
      input: {
        valid: [{ id: "workspace-1", payload: { workspaceId: 1 } }],
        invalid: [
          invalid("zero-id", { workspaceId: 0 }, "ids start at 1"),
          invalid("missing-id", {}, "workspaceId is required"),
          invalid("extra-field", { workspaceId: 1, extra: true }, "unknown fields are rejected"),
        ],
      },
      output: {
        valid: [{ id: "golden-sample", payload: itemsList, note: "answered by the real handler" }],
        invalid: [
          invalid(
            "missing-origin",
            without(itemsList, ["items", 0, "origin"]),
            "origin is required",
          ),
          invalid("id-as-text", changed(itemsList, ["items", 0, "id"], "1"), "id must be a number"),
        ],
      },
    },
    {
      channel: "study:next",
      contractVersion: CONTRACT_VERSION,
      input: {
        valid: [
          { id: "one-card", payload: { workspaceId: 1, itemId: 3 } },
          { id: "queue", payload: { workspaceId: 1 } },
        ],
        invalid: [
          invalid("early-as-text", { workspaceId: 1, early: "yes" }, "early is a boolean"),
          invalid("negative-extra", { workspaceId: 1, extraNew: -1 }, "extraNew is not negative"),
        ],
      },
      output: {
        valid: [
          { id: "golden-reviewed-card", payload: reviewed, note: "a card with a schedule" },
          { id: "golden-new-card", payload: fresh, note: "a card never studied" },
          { id: "golden-card-2", payload: studyNext["2"], note: "a card reviewed twice" },
          { id: "golden-card-4", payload: studyNext["4"], note: "a card forgotten once" },
        ],
        invalid: [
          invalid(
            "missing-preview",
            without(reviewed, ["card", "previews", "4"]),
            "four previews are needed",
          ),
          invalid(
            "front-as-text",
            changed(reviewed, ["card", "front"], "text"),
            "front is a list of pieces",
          ),
        ],
      },
    },
  ];
  const queue = fixtures.find((fixture) => fixture.channel === "study:next");
  queue?.input.valid.push(...studyNextInputs(scenarios));
  fixtures.push(...studyContractFixtures(scenarios));
  for (const fixture of fixtures) {
    verify(fixture.channel, "input", fixture.input);
    verify(fixture.channel, "output", fixture.output);
  }
  return fixtures;
}

/** The stable error codes both apps must answer with. */
export function errorFixture(): { contractVersion: number; codes: readonly string[] } {
  return { contractVersion: CONTRACT_VERSION, codes: ERROR_CODES };
}
