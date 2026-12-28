// Valores de referencia del motor web. Android los usa para comprobar que su copia da lo mismo.
import { readFile, writeFile } from 'node:fs/promises';
import { createWheel, describe, difference, glaze, hexToLab, inkFor, mix, recipe } from '../app/js/color.js';
import { analyze, renderView, underpaint } from '../app/js/guide.js';
import { samplePhoto } from '../test/sample.js';

const content = JSON.parse(await readFile(new URL('../app/data/content.json', import.meta.url), 'utf8'));
const wheel = createWheel(content.wheel);
const hexes = content.wheel.map((c) => c.hex);
const extra = ['#000000', '#ffffff', '#808080', '#c89a7c', '#4a6b3a', '#87a9c9', '#2a2320', '#e8d9c0', '#7a3a1e'];
const golden = { color: [], mix: [], glaze: [], recipe: [] };
for (const hex of [...hexes, ...extra]) {
  golden.color.push({ hex, lab: hexToLab(hex), position: wheel.position(hex), complement: wheel.complement(hex), name: describe(hex, wheel), ink: inkFor(hex) });
}
for (let i = 0; i < 12; i++) for (const [step, a, b] of [[6, 1, 1], [1, 1, 1], [4, 3, 1], [8, 1, 4]]) {
  const paints = [{ hex: hexes[i], parts: a }, { hex: hexes[(i + step) % 12], parts: b }];
  golden.mix.push({ paints, hex: mix(paints) });
}
golden.mix.push({ paints: [0, 4, 8].map((i) => ({ hex: hexes[i], parts: 1 })), hex: mix([0, 4, 8].map((i) => ({ hex: hexes[i], parts: 1 }))) });
for (const i of [0, 4, 8]) for (const thickness of [0, 0.2, 0.8, 2, 6]) {
  golden.glaze.push({ base: hexes[i], top: hexes[(i + 6) % 12], thickness, hex: glaze(hexes[i], hexes[(i + 6) % 12], thickness) });
}
for (const target of extra) for (const basic of [true, false]) {
  const r = recipe(target, content.paints.filter((p) => !basic || p.basic), 3);
  golden.recipe.push({ target, basic, hex: r.hex, error: r.error, items: r.items.map((i) => [i.paint.id, i.parts]) });
}
const photo = samplePhoto();
const a = analyze(photo.data, photo.width, photo.height, wheel, content);
golden.guide = {
  width: photo.width, height: photo.height, harmony: a.harmony.id, temperature: a.temperature, contrast: a.contrast,
  palette: a.palette.map((c) => ({ hex: c.hex, share: c.share, name: c.name, complement: c.complement, underpaint: underpaint(c) })),
  dominant: a.dominant.hex, accent: a.accent.hex, shadow: a.shadow.hex, how: a.steps.map((s) => s.how),
  views: Object.fromEntries(['values', 'underpaint', 'masses', 'shadows', 'accents'].map((v) => {
    const out = renderView(a, v);
    return [v, [[10, 10], [80, 60], [120, 95], [40, 100], [118, 30]].map(([x, y]) => [...out.slice((y * photo.width + x) * 4, (y * photo.width + x) * 4 + 3)])];
  })),
};
const target = new URL('../test/golden.json', import.meta.url);
await writeFile(target, JSON.stringify(golden, null, 1));
console.log(`golden.json: ${golden.mix.length} mezclas, ${golden.recipe.length} recetas; diferencia de ejemplo ${difference(hexes[0], hexes[1]).toFixed(1)}`);
