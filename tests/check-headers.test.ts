/*
 * Filename: check-headers.test.ts
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { spawnSync } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { afterEach, beforeEach, describe, expect, it } from "vitest";

const SCRIPT = join(import.meta.dirname, "..", "scripts", "check-headers.mjs");
const HEADER = "/*\n * Filename: X\n * Created on: November 28, 2026\n * Author: Someone\n */\n";

let work = "";

function put(relative: string, content: string): void {
  const path = join(work, relative);
  mkdirSync(dirname(path), { recursive: true });
  writeFileSync(path, content);
}

function run(): { status: number | null; stderr: string } {
  const result = spawnSync(process.execPath, [SCRIPT], { cwd: work, encoding: "utf8" });
  return { status: result.status, stderr: result.stderr };
}

beforeEach(() => {
  work = mkdtempSync(join(tmpdir(), "mind-headers-"));
  put("eslint.config.js", HEADER);
  put("vitest.config.ts", HEADER);
});

afterEach(() => {
  rmSync(work, { recursive: true, force: true });
});

describe("check-headers", () => {
  it("passes when every Kotlin file under kmp has the header", () => {
    put("kmp/core/src/A.kt", `${HEADER}\nclass A\n`);
    put("kmp/build.gradle.kts", `${HEADER}\nplugins {}\n`);
    expect(run().status).toBe(0);
  });

  it("fails and names a Kotlin file without the header", () => {
    put("kmp/core/src/A.kt", "class A\n");
    const result = run();
    expect(result.status).toBe(1);
    expect(result.stderr).toContain("kmp/core/src/A.kt");
  });

  it("ignores generated Gradle output", () => {
    put("kmp/core/build/generated/B.kt", "class B\n");
    put("kmp/.gradle/C.kt", "class C\n");
    expect(run().status).toBe(0);
  });
});
