/** Actualizaciones de la app de Windows. La ventana hace el trabajo; aquí solo se enseña cómo va. */
import { el } from './ui.js';

/** Devuelve { section, notice } o null fuera de la app de Windows. */
export function createUpdates() {
  const host = window.chrome?.webview;
  if (!host) return null;
  const send = (text) => host.postMessage(text);
  const status = el('p', { class: 'muted', role: 'status' });
  const bar = el('progress', { max: 100, hidden: true, 'aria-label': 'Descarga' });
  const check = el('button', { type: 'button', class: 'button', text: 'Buscar actualizaciones', onclick: () => send('update:check') });
  const go = el('button', { type: 'button', class: 'button primary', text: 'Actualizar ahora', hidden: true, onclick: () => send('update:install') });
  const section = el('section', { class: 'updates' }, el('h3', { text: 'Actualizaciones' }), status, bar, go, check);

  const line = el('span');
  const notice = el('div', { class: 'update-notice', role: 'status', hidden: true }, line,
    el('button', { type: 'button', class: 'button primary', text: 'Actualizar', onclick: () => send('update:install') }),
    el('button', { type: 'button', class: 'button plain', text: 'Ahora no', onclick: () => { notice.hidden = true; } }));
  document.body.append(notice);

  host.addEventListener('message', ({ data }) => {
    if (data?.type !== 'update') return;
    const { state, current, version, percent } = data;
    const words = {
      idle: `Tienes la versión ${current}.`,
      checking: 'Buscando…',
      latest: `Tienes la última versión, la ${current}.`,
      available: `Hay una versión nueva: la ${version}. Tienes la ${current}.`,
      downloading: `Descargando la versión ${version}: ${percent} %`,
      installing: 'Instalando. CromaPaint se cerrará y volverá a abrirse.',
      offline: 'No se ha podido buscar. Comprueba la conexión y vuelve a intentarlo.',
      failed: 'No se ha podido actualizar. No se ha cambiado nada: vuelve a intentarlo.',
    };
    const busy = state === 'downloading' || state === 'installing';
    status.textContent = words[state] ?? '';
    line.textContent = state === 'available' ? `Hay una versión nueva: la ${version}.` : words[state] ?? '';
    bar.hidden = state !== 'downloading';
    bar.value = percent ?? 0;
    go.hidden = state !== 'available' && !(state === 'failed' && version);
    check.hidden = busy || !go.hidden;
    check.disabled = state === 'checking';
    if (data.announce) notice.hidden = false;
    notice.classList.toggle('busy', busy);
    if (state === 'latest' || state === 'idle') notice.hidden = true;
  });
  send('update:hello');
  return { section, notice };
}
