import { test } from "node:test";
import assert from "node:assert/strict";
import { systemPrompt, validateRequest, MAX_MESSAGES } from "./prompt.mjs";

test("system prompt follows the chosen language and name", () => {
  assert.match(systemPrompt({ language: "fil", alias: "Lola Nena" }), /Filipino \(Tagalog\)/);
  assert.match(systemPrompt({ language: "fil", alias: "Lola Nena" }), /Lola Nena/);
  assert.match(systemPrompt({ language: "en", alias: null }), /simple, clear English/);
});

test("valid conversation passes and leading assistant turns are dropped", () => {
  const { messages, error } = validateRequest({
    messages: [
      { role: "assistant", content: "Hello!" },
      { role: "user", content: "Kumusta?" },
    ],
  });
  assert.equal(error, undefined);
  assert.deepEqual(messages, [{ role: "user", content: "Kumusta?" }]);
});

test("rejects bad input", () => {
  assert.ok(validateRequest(null).error);
  assert.ok(validateRequest({ messages: [] }).error);
  assert.ok(validateRequest({ messages: [{ role: "system", content: "x" }] }).error);
  assert.ok(validateRequest({ messages: [{ role: "user", content: "hi" }, { role: "assistant", content: "yo" }] }).error);
});

test("long histories are trimmed", () => {
  const many = Array.from({ length: 50 }, (_, i) => ({ role: i % 2 ? "assistant" : "user", content: `m${i}` }));
  many.push({ role: "user", content: "last" });
  const { messages } = validateRequest({ messages: many });
  assert.ok(messages.length <= MAX_MESSAGES);
  assert.equal(messages.at(-1).content, "last");
});
