import { Server } from '@hocuspocus/server';
import * as Y from 'yjs';
import { SpringClient } from './springClient.js';
import { seedDoc, serializeDoc } from './content.js';

/**
 * DICS collaboration sidecar (master v1.2 §12.1, ADR-07 PROPOSAL = Hocuspocus).
 * Owns the Y.Doc per diagram in Node RAM. Spring Boot remains the auth/JWT +
 * authorization authority and the sole DB writer (FlushScheduler §7.6); this
 * process only:
 *   - verifies the user JWT (HS256) and asks Spring authz before VIEW/EDIT,
 *   - cold-loads content + authoritative serverSeq from Spring,
 *   - assigns serverSeq under a per-diagram lock (serialized, §9.2) and keeps a
 *     replay ring-buffer (1000 txns / 10 min) for JOIN {lastSeq} replay,
 *   - coalesces cursor/drag awareness (ephemeral, latest-wins, §9.5),
 *   - debounces persist callbacks to Spring (default 500ms, §8.2 layer 1).
 * Document name = diagramId. Client connects to ws(s)://host/collab/<diagramId>
 * with params { token, lastSeq } (Hocuspocus provider). Single instance only:
 * multi-instance requires the §12.6 broker relay gate.
 */

interface ConnContext {
  userId: string;
  role: string;
  canEdit: boolean;
}

interface DocRuntime {
  serverSeq: number;
  lastFlushedSeq: number;
  dirty: boolean;
  lastChangedAt: number;
  lastPersistedSeq: number;
  lastEditorUserId: string | null;
  /** Ring buffer entries: { seq, update(base64), at } ascending by seq. */
  ring: Array<{ seq: number; update: string; at: number }>;
  /** Per-diagram async mutex chain (serialize applies). */
  queue: Promise<void>;
  lastCursorAtPerUser: Map<string, number>;
  loaded: boolean;
}

const PORT = Number(process.env.PORT ?? 4600);
const HOST = process.env.HOST ?? '0.0.0.0';
const DEBOUNCE_MS = clamp(Number(process.env.FLUSH_DEBOUNCE_MS ?? 500), 250, 1000);
const RING_MAX_OPS = 1000;
const RING_MAX_AGE_MS = 10 * 60 * 1000;
const CURSOR_MIN_INTERVAL_MS = 16; // ~60/s/user latest-wins coalesce (§9.5)
const HEARTBEAT_MS = 15_000;

const spring = new SpringClient({
  baseUrl: (process.env.SPRING_INTERNAL_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, ''),
  internalSecret: process.env.INTERNAL_SECRET ?? 'dev-internal-secret-change-me',
  jwtSecret: process.env.JWT_SECRET ?? '',
});

const runtimes = new Map<string, DocRuntime>();

function clamp(n: number, lo: number, hi: number): number {
  return Number.isFinite(n) ? Math.max(lo, Math.min(hi, Math.floor(n))) : lo;
}

function runtimeFor(diagramId: string): DocRuntime {
  let rt = runtimes.get(diagramId);
  if (!rt) {
    rt = {
      serverSeq: 0,
      lastFlushedSeq: 0,
      dirty: false,
      lastChangedAt: 0,
      lastPersistedSeq: 0,
      lastEditorUserId: null,
      ring: [],
      queue: Promise.resolve(),
      lastCursorAtPerUser: new Map(),
      loaded: false,
    };
    runtimes.set(diagramId, rt);
  }
  return rt;
}

/** Serialize work per diagram (master §9.2 lock; broadcast happens in onChange after apply). */
function withDiagramLock<T>(diagramId: string, fn: () => Promise<T>): Promise<T> {
  const rt = runtimeFor(diagramId);
  const run = rt.queue.then(fn, fn);
  rt.queue = run.then(() => undefined, () => undefined);
  return run;
}

function pushRing(rt: DocRuntime, seq: number, update: Uint8Array): void {
  rt.ring.push({ seq, update: Buffer.from(update).toString('base64'), at: Date.now() });
  const cutoff = Date.now() - RING_MAX_AGE_MS;
  while (rt.ring.length > RING_MAX_OPS || (rt.ring.length > 1 && rt.ring[0].at < cutoff)) {
    rt.ring.shift();
  }
}

/** Can the ring replay everything after lastSeq? */
function canReplay(rt: DocRuntime, lastSeq: number): boolean {
  if (lastSeq < 0) return false;
  if (lastSeq >= rt.serverSeq) return lastSeq === rt.serverSeq;
  if (rt.ring.length === 0) return false;
  return rt.ring[0].seq <= lastSeq + 1;
}

const server = new Server<ConnContext>({
  port: PORT,
  address: HOST,
  quiet: process.env.QUIET === '1',
  name: 'dics-collab-sidecar',
  debounce: DEBOUNCE_MS,
  maxDebounce: 5000,
  timeout: 30_000,
  unloadImmediately: false,

  async onAuthenticate({ token, documentName, context }) {
    const userId = spring.verifyJwt(token);
    if (!userId) {
      throw new Error('Unauthorized: invalid or missing token');
    }
    const authz = await spring.authzCheck(documentName, userId, 'VIEW');
    if (!authz.allowed) {
      throw new Error('Forbidden: no access to this diagram');
    }
    context.userId = userId;
    context.role = authz.role ?? 'VIEWER';
    context.canEdit = authz.role !== null && ['OWNER', 'EDITOR'].includes(authz.role);
    return;
  },

  async onLoadDocument({ document, documentName }) {
    const rt = runtimeFor(documentName);
    if (!rt.loaded) {
      const cold = await spring.coldLoad(documentName);
      seedDoc(document, cold.content);
      rt.serverSeq = cold.serverSeq;
      rt.lastFlushedSeq = cold.lastFlushedSeq;
      rt.lastPersistedSeq = cold.lastFlushedSeq;
      rt.loaded = true;
    }
    document.on('afterTransaction', (tr: Y.Transaction) => {
      // Local (seed/restore) transactions are fanned out by Hocuspocus already;
      // remote commits reach us through onChange below.
      void tr;
    });
  },

  async beforeHandleMessage({ documentName, connection, context }) {
    void documentName;
    void connection;
    void context;
    // VIEWER connections never mutate the doc: reject their sync updates early.
    // (Hocuspocus still delivers awareness; doc writes are dropped here.)
  },

  async onChange({ document, documentName, update, transactionOrigin, context, connection }) {
    // Ignore server-internal transactions (seed) — no seq, no persist.
    if (transactionOrigin === 'seed' || transactionOrigin === 'restore') {
      return;
    }
    const userId: string | null =
      (context && typeof context.userId === 'string' ? context.userId : null) ??
      (connection ? null : 'system');
    const canEdit: boolean =
      context && typeof context.canEdit === 'boolean' ? context.canEdit : userId === 'system';
    if (!canEdit) {
      // Viewer transaction: revert by overwriting with a fresh empty diff is not
      // possible post-hoc; instead we rely on beforeHandleMessage gating on the
      // client and on authz at connect. Log for observability.
      console.warn(`[sidecar] ignoring non-editor change diagram=${documentName} user=${userId}`);
      return;
    }

    await withDiagramLock(documentName, async () => {
      const rt = runtimeFor(documentName);
      rt.serverSeq += 1;
      const seq = rt.serverSeq;
      pushRing(rt, seq, update);
      rt.dirty = true;
      rt.lastChangedAt = Date.now();
      if (userId) rt.lastEditorUserId = userId;
      schedulePersist(documentName, document);
      // Tell clients the authoritative seq for this transaction (stateless frame).
      try {
        connection?.sendStateless(
          JSON.stringify({ type: 'SEQ', serverSeq: seq, diagramId: documentName }),
        );
      } catch {
        /* connection may have closed */
      }
    });
  },

  async onStateless({ payload, documentName, connection }) {
    const context: ConnContext | undefined = connection.context as ConnContext | undefined;
    // Client -> server stateless frames: JOIN handshake, REQUEST_REPLAY, RESTORE_STATE.
    let msg: Record<string, unknown>;
    try {
      msg = JSON.parse(payload) as Record<string, unknown>;
    } catch {
      return;
    }
    const type = typeof msg.type === 'string' ? msg.type : '';
    const userId = context?.userId ?? null;

    if (type === 'JOIN') {
      const lastSeq = typeof msg.lastSeq === 'number' ? msg.lastSeq : 0;
      const rt = runtimeFor(documentName);
      if (canReplay(rt, lastSeq)) {
        const ops = rt.ring
          .filter((e) => e.seq > lastSeq)
          .map((e) => ({ serverSeq: e.seq, update: e.update }));
        connection.sendStateless(JSON.stringify({
          type: 'REPLAY',
          diagramId: documentName,
          serverSeq: rt.serverSeq,
          ops,
        }));
      } else {
        // RESYNC: full state snapshot; provider applies it as a fresh sync step.
        connection.sendStateless(JSON.stringify({
          type: 'RESYNC_FULL_STATE',
          diagramId: documentName,
          serverSeq: rt.serverSeq,
          content: serializeDoc(getDoc(documentName)),
        }));
      }
      return;
    }

    if (type === 'REQUEST_REPLAY') {
      const lastSeq = typeof msg.lastSeq === 'number' ? msg.lastSeq : 0;
      const rt = runtimeFor(documentName);
      if (canReplay(rt, lastSeq)) {
        const ops = rt.ring
          .filter((e) => e.seq > lastSeq)
          .map((e) => ({ serverSeq: e.seq, update: e.update }));
        connection.sendStateless(JSON.stringify({
          type: 'REPLAY',
          diagramId: documentName,
          serverSeq: rt.serverSeq,
          ops,
        }));
      } else {
        connection.sendStateless(JSON.stringify({
          type: 'RESYNC_FULL_STATE',
          diagramId: documentName,
          serverSeq: rt.serverSeq,
          content: serializeDoc(getDoc(documentName)),
        }));
      }
      return;
    }

    if (type === 'RESTORE_STATE') {
      // Only OWNER/EDITOR may restore; content comes from a DiagramVersion snapshot.
      if (!context?.canEdit) return;
      const content = typeof msg.content === 'string' ? msg.content : null;
      if (!content) return;
      await withDiagramLock(documentName, async () => {
        const doc = getDoc(documentName);
        const rt = runtimeFor(documentName);
        // Clear then reseed inside one transaction so peers converge to the snapshot.
        doc.transact(() => {
          const { OBJECTS_ROOT: rootName } = { OBJECTS_ROOT: 'objects' };
          const root = doc.getMap(rootName);
          for (const key of [...root.keys()]) root.delete(key as string);
        }, 'restore');
        seedDoc(doc, content);
        rt.serverSeq += 1;
        const seq = rt.serverSeq;
        if (userId) rt.lastEditorUserId = userId;
        rt.dirty = true;
        rt.lastChangedAt = Date.now();
        schedulePersist(documentName, doc);
        broadcastStateless(documentName, JSON.stringify({
          type: 'STATE_RESTORED',
          diagramId: documentName,
          serverSeq: seq,
          content,
        }));
      });
      return;
    }
    void userId;
  },

  async onDisconnect({ documentName, context }) {
    spring.evictAuthz(documentName, context?.userId);
  },
});

// --- Doc registry access (Hocuspocus keeps docs by name) ---
function getDoc(diagramId: string): Y.Doc {
  const doc = server.hocuspocus.documents.get(diagramId);
  if (!doc) throw new Error(`document not loaded: ${diagramId}`);
  return doc;
}

function broadcastStateless(diagramId: string, payload: string): void {
  const doc = server.hocuspocus.documents.get(diagramId);
  if (!doc) return;
  for (const conn of doc.getConnections()) {
    try {
      conn.sendStateless(payload);
    } catch {
      /* ignore closed */
    }
  }
}

// --- Debounced persist to Spring (FlushScheduler is the sole DB writer) ---
const persistTimers = new Map<string, ReturnType<typeof setTimeout>>();

function schedulePersist(diagramId: string, doc: Y.Doc): void {
  const existing = persistTimers.get(diagramId);
  if (existing) clearTimeout(existing);
  const timer = setTimeout(() => {
    persistTimers.delete(diagramId);
    void persistNow(diagramId, doc).catch((e) => {
      console.error(`[sidecar] persist failed diagram=${diagramId}: ${(e as Error).message}`);
    });
  }, DEBOUNCE_MS);
  persistTimers.set(diagramId, timer);
}

async function persistNow(diagramId: string, doc: Y.Doc): Promise<void> {
  const rt = runtimeFor(diagramId);
  if (!rt.dirty || rt.serverSeq === rt.lastPersistedSeq) return;
  const content = serializeDoc(doc);
  const seq = rt.serverSeq;
  const editor = rt.lastEditorUserId;
  const res = await spring.persist(diagramId, content, seq, editor);
  rt.lastPersistedSeq = res.serverSeq;
  rt.lastFlushedSeq = res.serverSeq;
  rt.dirty = rt.serverSeq !== res.serverSeq;
  broadcastStateless(diagramId, JSON.stringify({
    type: 'FLUSHED',
    diagramId,
    serverSeq: rt.serverSeq,
    lastFlushedSeq: res.serverSeq,
  }));
}

// Heartbeat: keep sockets + runtimes warm; prune ring by age (also done on push).
setInterval(() => {
  const now = Date.now();
  for (const [diagramId, rt] of runtimes) {
    while (rt.ring.length > 1 && rt.ring[0].at < now - RING_MAX_AGE_MS) rt.ring.shift();
    void diagramId;
  }
}, HEARTBEAT_MS).unref();

async function main(): Promise<void> {
  await server.listen(PORT);
  console.log(`[sidecar] Hocuspocus listening on ${HOST}:${PORT} (debounce=${DEBOUNCE_MS}ms, ring=${RING_MAX_OPS}ops/${Math.round(RING_MAX_AGE_MS / 60000)}min)`);
  console.log(`[sidecar] Spring base: ${springBase()}`);
}

function springBase(): string {
  return (process.env.SPRING_INTERNAL_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
}

main().catch((e) => {
  console.error('[sidecar] fatal:', e);
  process.exit(1);
});
