// Minimal Spring stub for the smoke test: implements the internal callback
// contract (authz / state / persist) with in-memory content.
// Usage: node test/spring-stub.mjs  (listens on 18080)
import http from 'node:http';

const PORT = Number(process.env.STUB_PORT ?? 18080);
const store = new Map(); // diagramId -> { content, serverSeq, lastFlushedSeq }

function envelope(data) {
  return JSON.stringify({ success: true, data, message: null });
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url, `http://localhost:${PORT}`);
  const secret = req.headers['x-internal-secret'];
  if (secret !== (process.env.INTERNAL_SECRET ?? 'dev-internal-secret-change-me')) {
    res.writeHead(401, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ success: false, data: null, message: 'bad secret' }));
    return;
  }
  res.setHeader('Content-Type', 'application/json');

  if (url.pathname.endsWith('/authz')) {
    const userId = url.searchParams.get('userId') ?? '';
    const action = (url.searchParams.get('action') ?? 'EDIT').toUpperCase();
    const isSmoke = userId.startsWith('smoke-user');
    const allowed = isSmoke && (action === 'VIEW' || action === 'EDIT');
    const diagramId = url.pathname.split('/')[4];
    const current = store.get(diagramId);
    res.end(envelope({ allowed, role: allowed ? 'EDITOR' : null, serverSeq: current?.serverSeq ?? 0 }));
    return;
  }

  if (url.pathname.endsWith('/state')) {
    const diagramId = url.pathname.split('/')[4];
    if (!store.has(diagramId)) {
      store.set(diagramId, {
        content: JSON.stringify({
          schemaVersion: 1,
          diagramType: 'GENERAL',
          objects: [],
          viewport: { x: 0, y: 0, zoom: 1 },
        }),
        serverSeq: 0,
        lastFlushedSeq: 0,
      });
    }
    const s = store.get(diagramId);
    res.end(envelope({ diagramId, content: s.content, serverSeq: s.serverSeq, lastFlushedSeq: s.lastFlushedSeq }));
    return;
  }

  if (url.pathname.endsWith('/persist') && req.method === 'POST') {
    let body = '';
    req.on('data', (c) => (body += c));
    req.on('end', () => {
      const diagramId = url.pathname.split('/')[4];
      const parsed = JSON.parse(body);
      const prev = store.get(diagramId) ?? { serverSeq: 0, lastFlushedSeq: 0, content: null };
      if (parsed.serverSeq > prev.serverSeq) {
        prev.content = parsed.content;
        prev.serverSeq = parsed.serverSeq;
      }
      prev.lastFlushedSeq = prev.serverSeq;
      store.set(diagramId, prev);
      console.log(`[stub] persist diagram=${diagramId} seq=${parsed.serverSeq} editor=${parsed.editorUserId}`);
      res.end(envelope({ flushed: true, serverSeq: prev.serverSeq }));
    });
    return;
  }

  res.writeHead(404);
  res.end(envelope(null));
});

server.listen(PORT, () => console.log(`[stub] Spring stub on ${PORT}`));
