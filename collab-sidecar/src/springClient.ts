import { createHmac, timingSafeEqual } from 'node:crypto';

/**
 * Spring Boot internal callback client + JWT verification (master v1.2 §12.1).
 * Spring stays the auth/JWT + authorization authority and the sole DB writer
 * (FlushScheduler); the sidecar only calls back with the shared internal secret:
 *   GET  /internal/collab/diagrams/{id}/authz?userId=&action=VIEW|EDIT
 *   GET  /internal/collab/diagrams/{id}/state            (cold load)
 *   POST /internal/collab/diagrams/{id}/persist          (debounced flush sink)
 * JWTs are HS256, subject = userId (com.dics.auth.JwtService). If JWT_SECRET is
 * not configured the sidecar falls back to the authz callback for identity too.
 */

export interface SpringConfig {
  baseUrl: string;
  internalSecret: string;
  jwtSecret: string;
}

export interface AuthzResult {
  allowed: boolean;
  role: string | null;
  serverSeq: number;
}

export interface ColdLoadResult {
  diagramId: string;
  content: string | null;
  serverSeq: number;
  lastFlushedSeq: number;
}

interface ApiEnvelope<T> {
  success: boolean;
  data: T;
  message: string | null;
}

export class SpringClient {
  private readonly cfg: SpringConfig;
  private readonly authzCache = new Map<string, { result: AuthzResult; expiresAt: number }>();

  constructor(cfg: SpringConfig) {
    this.cfg = cfg;
  }

  private headers(): Record<string, string> {
    return {
      'X-Internal-Secret': this.cfg.internalSecret,
      'Content-Type': 'application/json',
    };
  }

  async authzCheck(diagramId: string, userId: string, action: 'VIEW' | 'EDIT'): Promise<AuthzResult> {
    const key = `${diagramId}:${userId}:${action}`;
    const now = Date.now();
    const cached = this.authzCache.get(key);
    if (cached && cached.expiresAt > now) return cached.result;

    const url = `${this.cfg.baseUrl}/internal/collab/diagrams/${encodeURIComponent(diagramId)}/authz?userId=${encodeURIComponent(userId)}&action=${action}`;
    const res = await fetch(url, { headers: this.headers() });
    if (!res.ok) throw new Error(`authz ${res.status}`);
    const env = (await res.json()) as ApiEnvelope<AuthzResult>;
    const result: AuthzResult = {
      allowed: !!env.data?.allowed,
      role: env.data?.role ?? null,
      serverSeq: typeof env.data?.serverSeq === 'number' ? env.data.serverSeq : 0,
    };
    // Short cache: role truth lives in Spring; eviction there invalidates within TTL.
    this.authzCache.set(key, { result, expiresAt: now + 5000 });
    return result;
  }

  evictAuthz(diagramId: string, userId?: string): void {
    for (const key of [...this.authzCache.keys()]) {
      if (key.startsWith(`${diagramId}:`) && (userId === undefined || key.split(':')[1] === userId)) {
        this.authzCache.delete(key);
      }
    }
  }

  async coldLoad(diagramId: string): Promise<ColdLoadResult> {
    const url = `${this.cfg.baseUrl}/internal/collab/diagrams/${encodeURIComponent(diagramId)}/state`;
    const res = await fetch(url, { headers: this.headers() });
    if (!res.ok) throw new Error(`coldLoad ${res.status}`);
    const env = (await res.json()) as ApiEnvelope<ColdLoadResult>;
    return {
      diagramId: env.data.diagramId,
      content: env.data.content ?? null,
      serverSeq: typeof env.data.serverSeq === 'number' ? env.data.serverSeq : 0,
      lastFlushedSeq: typeof env.data.lastFlushedSeq === 'number' ? env.data.lastFlushedSeq : 0,
    };
  }

  async persist(diagramId: string, content: string, serverSeq: number, editorUserId: string | null): Promise<{ flushed: boolean; serverSeq: number }> {
    const url = `${this.cfg.baseUrl}/internal/collab/diagrams/${encodeURIComponent(diagramId)}/persist`;
    const res = await fetch(url, {
      method: 'POST',
      headers: this.headers(),
      body: JSON.stringify({ content, serverSeq, editorUserId }),
    });
    if (!res.ok) throw new Error(`persist ${res.status}`);
    const env = (await res.json()) as ApiEnvelope<{ flushed: boolean; serverSeq: number }>;
    return { flushed: !!env.data?.flushed, serverSeq: env.data?.serverSeq ?? serverSeq };
  }

  /**
   * Verify an HS256 JWT locally (same secret as Spring). Returns the subject
   * (userId) when valid and unexpired, else null. Empty secret => callback mode.
   */
  verifyJwt(token: string | null | undefined): string | null {
    if (!token || !this.cfg.jwtSecret) return null;
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const [headerB64, payloadB64, signatureB64] = parts;
    const expected = createHmac('sha256', Buffer.from(this.cfg.jwtSecret, 'utf8'))
      .update(`${headerB64}.${payloadB64}`)
      .digest();
    let provided: Buffer;
    try {
      provided = Buffer.from(base64UrlToBuffer(signatureB64), 'base64');
    } catch {
      return null;
    }
    if (expected.length !== provided.length || !timingSafeEqual(expected, provided)) return null;
    try {
      const payload = JSON.parse(Buffer.from(base64UrlToBuffer(payloadB64), 'base64').toString('utf8')) as Record<string, unknown>;
      const exp = typeof payload['exp'] === 'number' ? (payload['exp'] as number) : null;
      if (exp !== null && exp * 1000 < Date.now()) return null;
      const sub = payload['sub'];
      return typeof sub === 'string' && sub.length > 0 ? sub : null;
    } catch {
      return null;
    }
  }
}

function base64UrlToBuffer(input: string): string {
  const b64 = input.replace(/-/g, '+').replace(/_/g, '/');
  const padded = b64 + '='.repeat((4 - (b64.length % 4)) % 4);
  return padded;
}
