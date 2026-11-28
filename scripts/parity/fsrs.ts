/*
 * Filename: fsrs.ts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { readFileSync } from "node:fs";
import { join } from "node:path";
import { Rating, Scheduler } from "../../src/core/study/scheduler.js";
import type { CardSchedule, SchedulerOptions } from "../../src/core/study/scheduler.js";

interface ParamSet {
  desiredRetention: number;
  enableFuzz: boolean;
  options: SchedulerOptions;
}

/**
 * Most sets keep the fuzz off. The `fuzz-default` set turns it on like the app does: the fuzz of
 * ts-fsrs is seeded by the review time, the repetition and the memory state, so it is deterministic.
 */
const PARAM_SETS: Record<string, ParamSet> = {
  "fuzz-default": { desiredRetention: 0.9, enableFuzz: true, options: {} },
  default: { desiredRetention: 0.9, enableFuzz: false, options: {} },
  "retention-85": {
    desiredRetention: 0.85,
    enableFuzz: false,
    options: { maximumInterval: 365 },
  },
  "custom-steps": {
    desiredRetention: 0.95,
    enableFuzz: false,
    options: { learningSteps: ["5m", "30m", "1h"], relearningSteps: ["15m"] },
  },
};

interface Trajectory {
  id: string;
  params: string;
  start: string;
  ratings: number[];
  /** Days after the due date at which each review happens (0 reviews exactly when due). */
  lateDays?: number;
}

const TRAJECTORIES: Trajectory[] = [
  {
    id: "steady-good",
    params: "default",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [3, 3, 3, 3, 3],
  },
  {
    id: "forget-and-recover",
    params: "default",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [3, 3, 1, 3, 3, 1, 2],
  },
  {
    id: "hard-then-easy",
    params: "default",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [2, 2, 3, 4, 4],
  },
  { id: "all-easy", params: "retention-85", start: "2026-01-10T09:00:00.000Z", ratings: [4, 4, 4] },
  {
    id: "custom-steps-path",
    params: "custom-steps",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [1, 2, 3, 3, 3],
  },
  {
    id: "late-reviews",
    params: "default",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [3, 3, 3],
    lateDays: 3,
  },
  {
    id: "millisecond-dates",
    params: "default",
    start: "2026-01-10T09:00:00.500Z",
    ratings: [3, 2, 3],
  },
  {
    id: "fuzz-steady",
    params: "fuzz-default",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [3, 3, 3, 3, 3, 3, 4],
  },
  {
    id: "fuzz-recover",
    params: "fuzz-default",
    start: "2026-02-01T21:30:15.250Z",
    ratings: [4, 3, 3, 1, 3, 4, 4, 2],
  },
  {
    id: "fuzz-late",
    params: "fuzz-default",
    start: "2026-01-10T09:00:00.000Z",
    ratings: [3, 3, 3, 3],
    lateDays: 5,
  },
];

const DAY = 86_400_000;

function previewsOf(milliseconds: Record<Rating, number>): Record<string, number> {
  return {
    "1": milliseconds[Rating.AGAIN],
    "2": milliseconds[Rating.HARD],
    "3": milliseconds[Rating.GOOD],
    "4": milliseconds[Rating.EASY],
  };
}

export interface FsrsVectors {
  tsFsrsVersion: string;
  scheduler: string;
  params: Record<string, unknown>;
  cases: Record<string, unknown>[];
}

/** Scheduling vectors produced by the scheduler the app uses today. */
export function fsrsVectors(root: string): FsrsVectors {
  const manifest = JSON.parse(
    readFileSync(join(root, "node_modules", "ts-fsrs", "package.json"), "utf8"),
  ) as { version: string };
  const cases: Record<string, unknown>[] = [];
  for (const trajectory of TRAJECTORIES) {
    const params = PARAM_SETS[trajectory.params];
    if (!params) throw new Error(`Unknown parameter set ${trajectory.params}`);
    const scheduler = new Scheduler(params.desiredRetention, params.enableFuzz, params.options);
    let now = new Date(trajectory.start);
    let state: CardSchedule | null = null;
    trajectory.ratings.forEach((rating, index) => {
      const after = scheduler.review(state, rating as Rating, now);
      cases.push({
        id: `${trajectory.id}-${index + 1}`,
        params: trajectory.params,
        now: now.toISOString(),
        before: state,
        rating,
        after,
        previews: previewsOf(scheduler.preview(state, now)),
      });
      state = after;
      now = new Date(Date.parse(after.due) + (trajectory.lateDays ?? 0) * DAY);
    });
  }
  return {
    tsFsrsVersion: manifest.version,
    scheduler: "src/core/study/scheduler.ts",
    params: PARAM_SETS,
    cases,
  };
}
