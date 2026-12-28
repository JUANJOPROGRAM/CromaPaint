// Análisis de la foto, capas y recetas fuera del hilo de la interfaz.
import { createWheel, recipe } from './color.js';
import { analyze, renderView } from './guide.js';
import { buildStages, prepareStudio, shrink } from './studio.js';

const LONG = [1, 2, 3, 4, 6, 8, 12, 20, 32];
let content;
let wheel;
const studios = new Map(); // 'foto' y 'muestra'
const cache = new Map();

function recipeFor(hex, set) {
  const key = `${set}${hex}`;
  if (!cache.has(key)) {
    const paints = set === 'basicas' ? content.paints.filter((p) => p.basic) : content.paints;
    let best = recipe(hex, paints);
    // Con pocos tubos, un tono claro necesita mucho más blanco y a veces los cuatro.
    if (best.error > 4 && set === 'basicas') { const longer = recipe(hex, paints, 4, LONG); if (longer.error < best.error - 1) best = longer; }
    const { items, hex: result, error } = best;
    cache.set(key, { hex: result, error, items: items.map((i) => ({ id: i.paint.id, name: i.paint.name, parts: i.parts })) });
  }
  return cache.get(key);
}

const jobs = {
  analyze({ rgba, width, height, data, key }) {
    content = data;
    wheel ??= createWheel(content.wheel);
    const small = shrink(rgba, width, height, 480);
    const analysis = analyze(small.rgba, small.width, small.height, wheel, content);
    const studio = prepareStudio(analysis, { rgba, width, height }, wheel);
    studios.set(key, studio);
    return {
      width, height, steps: analysis.steps,
      values: { width: small.width, height: small.height, pixels: renderView(analysis, 'values') },
      palette: studio.zones.map((k) => studio.palette[k]).map(({ hex, name, share }) => ({ hex, name, share })).sort((a, b) => b.share - a.share),
    };
  },
  stages: ({ key, technique, surface }) => ({ technique, surface, ...buildStages(studios.get(key), technique, surface) }),
  recipes: ({ colors, set }) => colors.map((hex) => recipeFor(hex, set)),
};

self.onmessage = ({ data: { id, type, payload } }) => {
  try {
    const result = jobs[type](payload);
    const pixels = result.phases ? [result.drawing, ...result.phases.flatMap((p) => [p.image, p.owner, p.isle])] : result.palette ? [result.values.pixels] : [];
    self.postMessage({ id, result }, pixels.map((v) => v.buffer));
  } catch (error) {
    self.postMessage({ id, error: String(error?.message ?? error) });
  }
};
