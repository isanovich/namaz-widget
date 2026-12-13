#!/usr/bin/env node
// Makes fixed dark and light copies of the widget resources. Run by build.sh before the resources are compiled.
// Port of dom-phone's tools/make_themes.py (Node, so that it also runs on the owner's PC, where there is no Python).
//
// Colours live in res/values (light) and res/values-night (dark); a colour is "themed" when values-night overrides it.
// For every drawable or layout that uses a themed colour (directly or through another themed drawable) this writes
// two copies with fixed colours: name_d (dark) and name_l (light), plus values/colors_themes.xml with name_d / name_l
// colours. Render.t() picks a copy by the suffix. Nothing written here is kept in the sources: edit the plain files only.
//
// Usage: node make_themes.mjs <path to res>
import { readFileSync, writeFileSync, readdirSync, existsSync } from "node:fs";
import { join } from "node:path";

const res = process.argv[2];
if (!res) {
  console.error("usage: make_themes.mjs <res>");
  process.exit(2);
}

const read = (p) => readFileSync(p, "utf8");
const colors = (p) => Object.fromEntries([...read(p).matchAll(/<color name="([^"]+)">([^<]+)<\/color>/g)].map((m) => [m[1], m[2]]));
const esc = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");

const light = colors(join(res, "values", "colors.xml"));
const dark = colors(join(res, "values-night", "colors.xml"));
const themedColors = Object.keys(dark).sort();
const missing = themedColors.filter((n) => !(n in light));
if (missing.length) {
  console.error("colors without a light value: " + missing.join(", "));
  process.exit(1);
}
const colorRef = new RegExp("@color/(" + themedColors.map(esc).join("|") + ")(?![A-Za-z0-9_])", "g");

// drawables and layouts, without earlier copies
const files = new Map(); // "folder/stem" -> text
for (const folder of ["drawable", "layout"]) {
  const dir = join(res, folder);
  if (!existsSync(dir)) continue;
  for (const name of readdirSync(dir).sort()) {
    const stem = name.slice(0, -4);
    if (name.endsWith(".xml") && !stem.endsWith("_d") && !stem.endsWith("_l")) files.set(folder + "/" + stem, read(join(dir, name)));
  }
}
const uses = (text, re) => {
  re.lastIndex = 0;
  return re.test(text);
};
const themed = new Set([...files].filter(([, text]) => uses(text, colorRef)).map(([key]) => key));
for (let changed = true; changed; ) {
  changed = false;
  const names = new Set([...themed].filter((k) => k.startsWith("drawable/")).map((k) => k.slice(9)));
  for (const [key, text] of files) {
    if (themed.has(key)) continue;
    if ([...text.matchAll(/@drawable\/([A-Za-z0-9_]+)/g)].some((m) => names.has(m[1]))) {
      themed.add(key);
      changed = true;
    }
  }
}
const themedDrawables = new Set([...themed].filter((k) => k.startsWith("drawable/")).map((k) => k.slice(9)));

for (const key of [...themed].sort()) {
  const [folder, stem] = key.split("/");
  for (const suffix of ["_d", "_l"]) {
    let text = files.get(key).replace(colorRef, (m, name) => "@color/" + name + suffix);
    text = text.replace(/@drawable\/([A-Za-z0-9_]+)/g, (m, name) => "@drawable/" + name + (themedDrawables.has(name) ? suffix : ""));
    writeFileSync(join(res, folder, stem + suffix + ".xml"), text);
  }
}

let out = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n';
for (const name of themedColors) {
  out += `    <color name="${name}_d">${dark[name]}</color>\n`;
  out += `    <color name="${name}_l">${light[name]}</color>\n`;
}
writeFileSync(join(res, "values", "colors_themes.xml"), out + "</resources>\n");

console.log(`themes: ${themedColors.length} colors, ${themed.size} resources copied twice`);
