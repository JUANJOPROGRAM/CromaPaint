// Sin conexión: se guarda todo. Con conexión manda la red, así nunca bloquea una actualización.
const CACHE = 'cromapaint-v1.8.0';
const FILES = [
  './', 'manifest.webmanifest', 'css/app.css', 'css/liquid-glass.css', 'data/content.json', 'data/tecnicas.json',
  'js/main.js', 'js/assistant.js', 'js/voice.js', 'js/store.js', 'js/ui.js', 'js/wheel-view.js', 'js/worker.js', 'js/painter.js', 'js/samples.js', 'js/sidebar.js', 'js/side-glass.js', 'js/studio.js', 'js/zoom.js', 'js/reveal.js', 'js/mirror-glass.js', 'js/color.js', 'js/compare.js', 'js/wet.js', 'js/updates.js', 'js/guide.js', 'js/liquid-glass.js',
  'js/screens/circulo.js', 'js/screens/comparar.js', 'js/screens/mezclar.js', 'js/screens/lienzo.js', 'js/screens/pintar.js', 'js/screens/aprender.js',
  'icons/icon.svg', 'icons/icon-180.png', 'icons/icon-192.png', 'icons/icon-512.png', 'icons/icon-maskable-512.png',
];

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE)
    .then((cache) => cache.addAll(FILES.map((file) => new Request(file, { cache: 'reload' }))))
    .then(() => self.skipWaiting()));
});

self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys()
    .then((keys) => Promise.all(keys.filter((k) => k.startsWith('cromapaint-') && k !== CACHE).map((k) => caches.delete(k))))
    .then(() => self.clients.claim()));
});

async function answer(request) {
  const cache = await caches.open(CACHE);
  const stored = () => cache.match(request, { ignoreSearch: true })
    .then((hit) => hit ?? (request.mode === 'navigate' ? cache.match('./') : undefined));
  const network = fetch(request.url, { cache: 'no-cache' }).then((response) => {
    if (response.ok) cache.put(request.url, response.clone());
    return response;
  });
  // Con una red muy lenta, lo guardado sale a los 3 segundos.
  const slow = new Promise((resolve) => setTimeout(resolve, 3000)).then(stored);
  try {
    return (await Promise.race([network, slow])) ?? (await network);
  } catch {
    return (await stored()) ?? Response.error();
  }
}

self.addEventListener('fetch', (event) => {
  const { request } = event;
  if (request.method !== 'GET' || !request.url.startsWith(self.registration.scope)) return;
  event.respondWith(answer(request));
});
