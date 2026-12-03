/*
 * Filename: update.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { record, scenario } from "./study.js";
import type { Session, Step, UpdateSetup } from "./study.js";

const NOW = "2026-03-15T12:00:00.000Z";
const PAGE = "https://github.com/luk3rr/MIND/releases/tag/";

type Reply = { status: number; body: string } | { fail: true };

const release = (tag: string, extra: object = {}): Reply => ({
  status: 200,
  body: JSON.stringify({ tag_name: tag, html_url: PAGE + tag, name: "ignored", ...extra }),
});

export interface RecordedUpdate {
  appVersion: string;
  steps: Step[];
  /** Every request made, in order, with what it was answered. */
  requests: unknown[];
  /** The pages handed to the browser. */
  opened: string[];
}

/** Records the notice of new versions, with scripted answers in place of GitHub. */
export async function buildUpdate(reviewDir: string): Promise<RecordedUpdate> {
  const replies: Reply[] = [];
  const requests: unknown[] = [];
  const setup: UpdateSetup = {
    appVersion: "1.0.0",
    opened: [],
    fetch: (url, init) => {
      const reply = replies.shift();
      if (!reply) throw new Error("a request nobody expected");
      requests.push({ url, headers: init.headers, reply });
      if ("fail" in reply) return Promise.reject(new Error("offline"));
      return Promise.resolve(new Response(reply.body, { status: reply.status }));
    },
  };
  const steps = await scenario(
    reviewDir,
    0,
    async (session: Session) => {
      const done: Step[] = [];
      const call = async (channel: string, input: Record<string, unknown>, note: string) => {
        done.push(await record(session, NOW, 0, channel, input, { note }));
      };
      const check = async (reply: Reply, note: string) => {
        replies.push(reply);
        await call("update:check", {}, note);
      };
      const open = (note: string) => call("update:openRelease", {}, note);

      await call("update:state", {}, "before any check");
      await open("nothing to open yet");
      await check(release("v1.2.0"), "a newer release");
      await open("opens its page");
      await call("update:dismiss", { version: "1.2.0" }, "not now");
      await check(release("v1.2.0"), "the dismissed release still exists");
      await open("a dismissed release can still be opened");
      await check(release("v1.3.0"), "a later release is announced again");
      await check(release("v1.4.0", { draft: true }), "a draft");
      await open("a draft leaves nothing to open");
      await check(release("v1.4.0", { prerelease: true }), "a prerelease");
      await check(
        release("v1.4.0", { html_url: "https://example.org/mind" }),
        "a page outside the project",
      );
      await check(release("nightly"), "a tag that is not a version");
      await check(release("v1.0.0"), "the installed version");
      await check(release("v0.9.9"), "an older version");
      await check(release(" 01.0.1-rc.1+build "), "a suffix and leading zeros");
      await check(release("v10.0.0"), "numbers are compared as numbers");
      await check(release("v1.2"), "two parts");
      await check(release("v1.2.0"), "back to a newer one");
      await check({ status: 404, body: "{}" }, "not found");
      await check({ status: 200, body: "<html>" }, "not JSON");
      await check({ status: 200, body: '{"tag_name":"v2.0.0"}' }, "no page");
      await check({ status: 200, body: '{"tag_name":2,"html_url":"x"}' }, "a numeric tag");
      await check(release("v2.0.0", { draft: "yes" }), "a flag that is not a boolean");
      await check({ fail: true }, "no connection");
      await call("update:setEnabled", { enabled: false }, "turned off");
      await call("update:state", {}, "stays off");
      await check(release("v2.0.0"), "the person may still ask");
      await call("update:setEnabled", { enabled: true }, "turned on again");
      return done;
    },
    "study",
    undefined,
    undefined,
    setup,
  );
  return { appVersion: setup.appVersion, steps, requests, opened: setup.opened };
}
