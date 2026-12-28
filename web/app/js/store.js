// Guardado local que nunca rompe la app (modo privado, almacenamiento lleno o bloqueado).
const PREFIX = 'cromapaint:';
const memory = new Map();

export function load(key, fallback) {
  if (memory.has(key)) return memory.get(key);
  try {
    const raw = localStorage.getItem(PREFIX + key);
    if (raw !== null) return JSON.parse(raw);
  } catch { /* se usa el valor de partida */ }
  return fallback;
}

export function save(key, value) {
  memory.set(key, value);
  try { localStorage.setItem(PREFIX + key, JSON.stringify(value)); } catch { /* queda en memoria */ }
}
