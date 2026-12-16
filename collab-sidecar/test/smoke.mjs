// Smoke test: two Hocuspocus providers converge on shared Y.Doc edits and a
// late joiner receives RESYNC/REPLAY. Requires the sidecar running with a
// Spring stub (see test/spring-stub.mjs) or a real backend.
// Usage: SIDECAR_URL=ws://localhost:4600 node test/smoke.mjs
import * as Y from 'yjs';
import { HocuspocusProvider } from '@hocuspocus/provider';
import { createHmac } from 'node:crypto';

const SIDECAR_URL = process.env.SIDECAR_URL ?? 'ws://localhost:4600';
const JWT_SECRET = process.env.JWT_SECRET ?? 'dev-only-change-me-in-production-0123456789abcdef';
const DIAGRAM_ID = process.env.SMOKE_DIAGRAM_ID ?? 'smoke-diagram-1';

function makeToken(userId) {
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(
    JSON.stringify({ sub: userId, iat: Math.floor(Date.now() / 1000), exp: Math.floor(Date.now() / 1000) + 3600 }),
  ).toString('base64url');
  const sig = createHmac('sha256', Buffer.from(JWT_SECRET, 'utf8')).update(`${header}.${payload}`).digest('base64url');
  return `${header}.${payload}.${sig}`;
}

function waitForSynced(provider, timeoutMs = 8000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('sync timeout')), timeoutMs);
    if (provider.isSynced) {
      clearTimeout(timer);
      resolve();
      return;
    }
    const onSync = () => {
      clearTimeout(timer);
      provider.off('synced', onSync);
      resolve();
    };
    provider.on('synced', onSync);
  });
}

function objectsMap(doc) {
  return doc.getMap('objects');
}

function getObjects(doc) {
  const out = {};
  objectsMap(doc).forEach((map, id) => {
    const obj = { id };
    map.forEach((v, k) => {
      if (k.startsWith('style.')) {
        obj.style = { ...(obj.style ?? {}), [k.slice(6)]: v };
      } else if (k !== 'id') {
        obj[k] = v;
      }
    });
    out[id] = obj;
  });
  return out;
}

async function main() {
  const tokenA = makeToken('smoke-user-a');
  const tokenB = makeToken('smoke-user-b');

  const docA = new Y.Doc();
  const providerA = new HocuspocusProvider({
    url: SIDECAR_URL,
    name: DIAGRAM_ID,
    document: docA,
    token: tokenA,
  });
  await waitForSynced(providerA);
  console.log('[smoke] A synced');

  // A creates an object.
  docA.transact(() => {
    const map = new Y.Map();
    map.set('id', 'obj-1');
    map.set('kind', 'SHAPE');
    map.set('shapeType', 'RECTANGLE');
    map.set('x', 10);
    map.set('y', 20);
    map.set('width', 160);
    map.set('height', 80);
    map.set('text', 'hello');
    map.set('style.fill', '#ffffff');
    objectsMap(docA).set('obj-1', map);
  });
  console.log('[smoke] A created obj-1');

  const docB = new Y.Doc();
  const providerB = new HocuspocusProvider({
    url: SIDECAR_URL,
    name: DIAGRAM_ID,
    document: docB,
    token: tokenB,
  });
  await waitForSynced(providerB);
  console.log('[smoke] B synced');

  // Wait until B sees obj-1.
  const deadline = Date.now() + 8000;
  while (Date.now() < deadline) {
    if (getObjects(docB)['obj-1']) break;
    await new Promise((r) => setTimeout(r, 100));
  }
  const bObj = getObjects(docB)['obj-1'];
  if (!bObj) throw new Error('FAIL: B did not receive obj-1');
  if (bObj.style?.fill !== '#ffffff') throw new Error(`FAIL: B style.fill=${bObj.style?.fill}`);
  console.log('[smoke] B received obj-1 with style.fill');

  // B moves it (field-level x/y only).
  docB.transact(() => {
    const map = objectsMap(docB).get('obj-1');
    map.set('x', 110);
    map.set('y', 120);
  });

  const deadline2 = Date.now() + 8000;
  while (Date.now() < deadline2) {
    const aObj = getObjects(docA)['obj-1'];
    if (aObj && aObj.x === 110 && aObj.y === 120) break;
    await new Promise((r) => setTimeout(r, 100));
  }
  const aObj = getObjects(docA)['obj-1'];
  if (!aObj || aObj.x !== 110 || aObj.y !== 120) {
    throw new Error(`FAIL: A did not converge move, got x=${aObj?.x} y=${aObj?.y}`);
  }
  console.log('[smoke] A converged on B move');

  providerA.destroy();
  providerB.destroy();
  docA.destroy();
  docB.destroy();
  console.log('[smoke] PASS');
}

main().catch((e) => {
  console.error('[smoke] FAIL:', e);
  process.exit(1);
});
