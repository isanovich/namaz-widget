#!/usr/bin/env node
// Static checks of the Android sources that need neither the SDK nor Java (Node only), so they also run on the
// owner's PC. build.sh runs them first. They catch what would otherwise only show on a phone as
// "Problem loading widget": a view id that a widget's Render method touches but its layout lacks, a view class
// RemoteViews does not allow, a resource reference that does not resolve, a broken XML file or timetable.
//
// Usage: node tools/check.mjs <android dir>
import { readFileSync, readdirSync, existsSync, statSync } from "node:fs";
import { join, basename } from "node:path";

const root = process.argv[2] || ".";
const errors = [];
const err = (m) => errors.push(m);
const read = (p) => readFileSync(p, "utf8");
const walk = (dir) =>
  readdirSync(dir).flatMap((n) => (statSync(join(dir, n)).isDirectory() ? walk(join(dir, n)) : [join(dir, n)]));

// ---------- XML well-formedness (enough for resource files: tags, quoted attributes, nesting) ----------
function parseXml(path) {
  let s = read(path).replace(/<\?xml[\s\S]*?\?>/, "").replace(/<!--[\s\S]*?-->/g, (m) => m.replace(/[^\n]/g, " "));
  const tag = /<(\/?)([A-Za-z_][\w:.-]*)((?:\s+[\w:.-]+\s*=\s*"[^"]*")*)\s*(\/?)>/y;
  const stack = [];
  const elements = [];
  let i = 0;
  while (i < s.length) {
    const lt = s.indexOf("<", i);
    if (lt < 0) break;
    tag.lastIndex = lt;
    const m = tag.exec(s);
    const line = s.slice(0, lt).split("\n").length;
    if (!m) {
      err(`${path}:${line}: malformed tag`);
      return elements;
    }
    const [, close, name, attrText, selfClose] = m;
    if (close) {
      const open = stack.pop();
      if (!open || open !== name) err(`${path}:${line}: </${name}> closes <${open}>`);
    } else {
      const attrs = {};
      for (const a of attrText.matchAll(/([\w:.-]+)\s*=\s*"([^"]*)"/g)) {
        if (a[1] in attrs) err(`${path}:${line}: attribute ${a[1]} twice`);
        attrs[a[1]] = a[2];
      }
      elements.push({ name, attrs, line });
      if (!selfClose) stack.push(name);
    }
    i = tag.lastIndex;
  }
  if (stack.length) err(`${path}: unclosed <${stack.join("> <")}>`);
  return elements;
}

// ---------- resources ----------
const resDir = join(root, "res");
const have = { drawable: new Set(), layout: new Set(), xml: new Set(), raw: new Set(), mipmap: new Set(), color: new Set(), string: new Set(), dimen: new Set(), id: new Set() };
const xmlFiles = [];
const layoutIds = {}; // layout name -> Set of ids
for (const dir of readdirSync(resDir)) {
  const type = dir.split("-")[0];
  for (const f of readdirSync(join(resDir, dir))) {
    const path = join(resDir, dir, f);
    const name = f.replace(/\..*$/, "");
    if (type !== "values") {
      if (!have[type]) err(`${path}: unknown resource folder`);
      else have[type].add(name);
      if (!/^[a-z][a-z0-9_]*$/.test(name)) err(`${path}: resource names must be lower case letters, digits and _`);
    }
    if (f.endsWith(".xml")) xmlFiles.push({ path, type, name });
  }
}
const parsed = new Map();
for (const x of xmlFiles) {
  const els = parseXml(x.path);
  parsed.set(x.path, els);
  if (x.type === "values") {
    for (const e of els) if (e.attrs.name && have[e.name]) have[e.name].add(e.attrs.name);
  }
  if (x.type === "layout") {
    const ids = new Set();
    for (const e of els) {
      const id = e.attrs["android:id"];
      if (id && id.startsWith("@+id/")) {
        if (ids.has(id.slice(5))) err(`${x.path}:${e.line}: id ${id} twice`);
        ids.add(id.slice(5));
        have.id.add(id.slice(5));
      }
    }
    layoutIds[x.name] = ids;
  }
}
const manifestPath = join(root, "AndroidManifest.xml");
const manifest = parseXml(manifestPath);

// every @type/name in resources and the manifest resolves
for (const [path, els] of [...parsed, [manifestPath, manifest]]) {
  for (const e of els) {
    for (const v of Object.values(e.attrs)) {
      const m = /^@(\w+)\/(\w+)$/.exec(v);
      if (!m) continue;
      const [, type, name] = m;
      if (!have[type]) err(`${path}:${e.line}: unknown reference type ${v}`);
      else if (!have[type].has(name)) err(`${path}:${e.line}: ${v} does not exist`);
    }
  }
}

// widget layouts: only the views RemoteViews allows before Android 12 (minSdk is 24)
const REMOTE = new Set(["FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "AnalogClock", "Button", "Chronometer",
  "ImageButton", "ImageView", "ProgressBar", "TextView", "ViewFlipper", "ListView", "GridView", "StackView", "AdapterViewFlipper",
  "TextClock", "ViewStub"]);
for (const x of xmlFiles.filter((x) => x.type === "layout" && x.name.startsWith("widget_"))) {
  for (const e of parsed.get(x.path)) if (!REMOTE.has(e.name)) err(`${x.path}:${e.line}: <${e.name}> is not allowed in a widget`);
}

// ---------- Java ----------
const srcFiles = walk(join(root, "src")).filter((f) => f.endsWith(".java"));
const sources = Object.fromEntries(srcFiles.map((f) => [basename(f, ".java"), read(f)]));
// code without comments and string contents, for bracket balance
const bare = (t) =>
  t.replace(/\/\*[\s\S]*?\*\//g, " ").replace(/\/\/[^\n]*/g, " ").replace(/"(?:[^"\\\n]|\\.)*"/g, '""').replace(/'(?:[^'\\\n]|\\.)'/g, "' '");
for (const [cls, text] of Object.entries(sources)) {
  const b = bare(text);
  const pairs = { "(": ")", "[": "]", "{": "}" };
  const st = [];
  for (let i = 0; i < b.length; i++) {
    const ch = b[i];
    if (pairs[ch]) st.push([ch, i]);
    else if (")]}".includes(ch)) {
      const top = st.pop();
      if (!top || pairs[top[0]] !== ch) {
        err(`${cls}.java:${b.slice(0, i).split("\n").length}: unbalanced '${ch}'`);
        break;
      }
    }
  }
  if (st.length) err(`${cls}.java: unclosed '${st[st.length - 1][0]}' from line ${b.slice(0, st[st.length - 1][1]).split("\n").length}`);
  if (!new RegExp(`(class|interface)\\s+${cls}\\b`).test(b)) err(`${cls}.java: no class ${cls}`);
  for (const m of b.matchAll(/\bR\.(\w+)\.(\w+)/g)) {
    if (!have[m[1]]) err(`${cls}.java: unknown R.${m[1]}`);
    else if (!have[m[1]].has(m[2])) err(`${cls}.java: R.${m[1]}.${m[2]} does not exist`);
  }
}

// manifest classes exist
for (const e of manifest) {
  const n = e.attrs["android:name"];
  if (["activity", "receiver", "service", "provider"].includes(e.name) && n && n.startsWith(".") && !sources[n.slice(1)]) {
    err(`AndroidManifest.xml:${e.line}: class ${n} not in src`);
  }
}

// ids a Render method touches must be in that widget's layout (a missing one breaks the whole widget on the phone)
function body(text, signature) {
  const at = text.search(signature);
  if (at < 0) return null;
  let i = text.indexOf("{", at), depth = 0;
  for (let j = i; j < text.length; j++) {
    if (text[j] === "{") depth++;
    else if (text[j] === "}" && --depth === 0) return text.slice(i, j + 1);
  }
  return null;
}
const render = bare(sources.Render || "");
const part = (name) => body(render, new RegExp(`\\b(static\\s+)?\\w+\\s+${name}\\s*\\(`)) || (err(`Render.java: no method ${name}`), "");
const shared = { hero: part("hero"), badge: part("badge"), countdown: part("countdown") };
const uses = {
  widget_42: [part("w42"), shared.hero, shared.badge, shared.countdown],
  widget_43: [part("w43"), shared.hero, shared.countdown, render.match(/ROWS\s*=\s*\{[\s\S]*?\};/)?.[0] || ""],
  widget_22: [part("w22"), shared.badge, shared.countdown],
};
for (const [layout, parts] of Object.entries(uses)) {
  const ids = layoutIds[layout] || new Set();
  for (const p of parts) for (const m of p.matchAll(/\bR\.id\.(\w+)/g)) if (!ids.has(m[1])) err(`Render: R.id.${m[1]} is used for ${layout} but is not in it`);
}
// method names given as strings to RemoteViews must be remotable view methods
const REMOTABLE = new Set(["setBackgroundResource", "setBackgroundColor", "setColorFilter", "setAlpha", "setImageAlpha"]);
for (const m of (sources.Render || "").matchAll(/\.set(?:Int|Boolean|Float|Long|String|CharSequence)\(\s*[^,]+,\s*"(\w+)"/g)) {
  if (!REMOTABLE.has(m[1])) err(`Render.java: "${m[1]}" is not on the list of known remotable methods`);
}

// ---------- timetable ----------
for (const f of readdirSync(join(resDir, "raw")).filter((f) => /^namaz_\d{4}\.csv$/.test(f))) {
  const year = Number(f.slice(6, 10));
  const text = read(join(resDir, "raw", f));
  const lines = text.split(/\r?\n/).filter((l) => l.trim() && /^\d/.test(l));
  const days = (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0 ? 366 : 365;
  if (lines.length !== days) err(`${f}: ${lines.length} days, expected ${days}`);
  let prevDate = "";
  for (const l of lines) {
    const p = l.trim().split(",");
    if (p.length !== 7 || !p[0].startsWith(year + "-") || p.slice(1).some((t) => !/^\d\d:\d\d$/.test(t))) {
      err(`${f}: bad line "${l}"`);
      continue;
    }
    if (p[0] <= prevDate) err(`${f}: ${p[0]} out of order`);
    prevDate = p[0];
    const mins = p.slice(1).map((t) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3)));
    for (let k = 1; k < 6; k++) if (mins[k] <= mins[k - 1]) err(`${f}: ${p[0]} times not in order`);
  }
  const data = join(root, "..", "data", `namaz-${year}-simferopol.csv`);
  if (existsSync(data) && read(data).replace(/\r/g, "") !== text.replace(/\r/g, "")) err(`${f} differs from ${data}`);
}

if (errors.length) {
  console.error(errors.join("\n"));
  console.error(`check: ${errors.length} problem(s)`);
  process.exit(1);
}
console.log(`check: ok (${xmlFiles.length + 1} xml, ${srcFiles.length} java, ids of 3 widget layouts, timetable)`);
