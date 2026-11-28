// Offline check of pinned bytes and generated prompts; Node.js 24+, no upstream module imports.
import assert from "node:assert/strict";
import fs from "node:fs";
import { createHash } from "node:crypto";
import { stripTypeScriptTypes } from "node:module";
import { runInNewContext } from "node:vm";
import { fileURLToPath } from "node:url";

const root = fileURLToPath(new URL("../app/src/main/assets/", import.meta.url));
const read = (path) => fs.readFileSync(root + "learnharness/" + path, "utf8");
// Evaluate only the pinned prompt declarations, not agents, stores or module initialization.
const evaluate = (source, expression) => runInNewContext(
  stripTypeScriptTypes(source).replace(/^export\s+/gm, "") + "\n" + expression,
  Object.create(null), { timeout: 1000 },
);
const sources = read("SOURCE.sha256").trim().split(/\r?\n/);
assert.equal(sources.length, 40);
for (const line of sources) {
  const [hash, path] = line.split("  ");
  assert.equal(createHash("sha256").update(fs.readFileSync(root + "learnharness/" + path)).digest("hex"), hash, path);
}
console.log("PASS: 40 vendored source hashes");

const extraction = read("src/agent/subagents/extraction.ts");
const declarations = extraction.slice(extraction.indexOf("export const SESSION_MESSAGE_ID_RULE ="),
  extraction.indexOf("// ── the same-source digest"));
const prompts = {
  extractor: evaluate(declarations, "EXTRACTOR_INSTRUCTIONS"),
  auditor: evaluate(extraction.match(/const AUDITOR_INSTRUCTIONS = `[\s\S]*?`;/)[0], "AUDITOR_INSTRUCTIONS"),
};
for (const role of ["researcher", "visual-maker"]) {
  const declaration = read(`src/agent/subagents/${role}.ts`).match(/const INSTRUCTIONS = `[\s\S]*?`;/)[0];
  prompts[role] = evaluate(declaration, "INSTRUCTIONS");
}
const compaction = read("src/core/compaction.ts");
prompts.compaction = evaluate(compaction.slice(compaction.indexOf("export function buildCompactionPrompt(")),
  'buildCompactionPrompt({spanText:"{{TRANSCRIPT}}",planTreeText:"{{PLAN}}",kind:"teach"})');
for (const [name, expected] of Object.entries(prompts)) {
  assert.equal(fs.readFileSync(root + `agents/${name}.md`, "utf8"), expected + "\n", name);
  console.log(`PASS: ${name} projection equals upstream prompt evaluation`);
}
