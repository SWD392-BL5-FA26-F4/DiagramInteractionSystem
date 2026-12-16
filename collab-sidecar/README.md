# DICS Collaboration Sidecar (Node.js / Yjs)

> ADR-07 PROPOSAL implementation: `@hocuspocus/server` 4.x owns the `Y.Doc` per
> diagram in RAM. Spring Boot remains the auth/JWT + authorization authority, the
> owner of the 6 domain entities, and the **sole DB writer** (`FlushScheduler`;
> master v1.2 §7.6, BR-20). "Spring Boot/JVM runs Yjs" stays banned.

## Role in the architecture

| Concern | Sidecar (this service) | Spring Boot |
|---|---|---|
| Live document | `Y.Doc` per diagramId in RAM | RAM `LiveDocument` mirror for STOMP fallback + flush |
| Ordering | Assigns `serverSeq` (+1 per accepted txn) under a per-diagram lock queue | Persists authoritative `serverSeq` on `Diagram` |
| AuthN | Verifies HS256 JWT locally (shared `JWT_SECRET`) | Issues JWTs (subject = userId) |
| AuthZ | Asks Spring `authz` (cached 5s), evicts on disconnect | Membership truth (RAM cache + DB fallback) |
| Persistence | Debounced `persist` callback (250–1000 ms, default 500 ms) | `FlushScheduler` writes DB with `@Version` retry |
| Presence/cursor | Yjs Awareness (ephemeral, coalesced) | STOMP `/presence` projection (compat) |

Single-instance only. Multi-instance is forbidden until the §12.6 gate
(broker relay + shared/leased `serverSeq` + LiveDocument ownership + shared
membership) is satisfied.

## Content model (shared with frontend + Spring)

Root maps in the `Y.Doc`:

- `objects`: `objectId -> Y.Map` of fields. Each diagram object is a `Y.Map`;
  fields are set per-field so `MOVE` touches only `x/y`, text/style/size are
  separate field-sets, only `CREATE` sets the whole new object (BR-26).
  Nested `style` is flattened: `style.fill`, `style.stroke`, `style.fontSize`.
- `viewport`: `x`, `y`, `zoom`.
- `meta`: `schemaVersion`, `diagramType`.

Serialization to the JSON content string (`Diagram.content`) is done by
`src/content.ts: serializeDoc`, stable-sorted by object id.

## Wire protocol

- Client ↔ sidecar: binary WebSocket via `@hocuspocus/provider`
  (`ws(s)://host/collab/<diagramId>?token=<JWT>`). Yjs sync + Awareness ride
  the same socket.
- Stateless JSON frames (client → server): `JOIN {lastSeq}`,
  `REQUEST_REPLAY {lastSeq}`, `RESTORE_STATE {content}` (Editor+ only).
- Stateless JSON frames (server → client): `SEQ {serverSeq}`,
  `REPLAY {serverSeq, ops:[{serverSeq, update(base64)}]}`,
  `RESYNC_FULL_STATE {serverSeq, content}`,
  `STATE_RESTORED {serverSeq, content}`,
  `FLUSHED {serverSeq, lastFlushedSeq}`.
- Client ↔ Spring: REST + STOMP for flush/status only (`/system` carries
  `FLUSHED`, `STATE_RESTORED`, `RESYNC_FULL_STATE` fallback).

JOIN handshake: on connect the client sends its `lastSeq`. If the ring-buffer
(1000 txns / 10 min) covers `lastSeq+1..serverSeq` the sidecar replies
`REPLAY`; otherwise `RESYNC_FULL_STATE`. Offline local ops are queued by the
provider and flushed only after sync (BR-30/31).

## Spring internal callbacks

Shared-secret header `X-Internal-Secret` (`INTERNAL_SECRET` env, same value
both sides). Endpoints implemented in Spring
`InternalCollaborationController`:

- `GET /internal/collab/diagrams/{id}/authz?userId=&action=VIEW|EDIT`
  → `{ allowed, role, serverSeq }`
- `GET /internal/collab/diagrams/{id}/state`
  → `{ diagramId, content, serverSeq, lastFlushedSeq }` (cold load; temp
  snapshot overlay is applied server-side)
- `POST /internal/collab/diagrams/{id}/persist { content, serverSeq, editorUserId }`
  → `{ flushed, serverSeq }`

## Environment

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `4600` | Listen port |
| `HOST` | `0.0.0.0` | Listen address |
| `SPRING_INTERNAL_BASE_URL` | `http://localhost:8080` | Spring base URL |
| `INTERNAL_SECRET` | `dev-internal-secret-change-me` | Shared secret (must match Spring) |
| `JWT_SECRET` | _(empty = callback-only auth)_ | HS256 secret (must match Spring) |
| `FLUSH_DEBOUNCE_MS` | `500` | Persist debounce, clamped 250–1000 |

## Run

```bash
npm install
npm run build
npm start            # node dist/server.js
npm run smoke        # build + two-client convergence test (needs stub/backend)
```

Smoke prerequisites: start `node test/spring-stub.mjs` (port 18080), then run
the sidecar with `SPRING_INTERNAL_BASE_URL=http://localhost:18080`, then
`npm run smoke`.
