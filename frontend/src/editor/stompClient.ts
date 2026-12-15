export interface StompMessage {
  destination: string
  body: string
}

interface Frame {
  command: string
  headers: Record<string, string>
  body: string
}

/**
 * Minimal hand-rolled STOMP 1.2 client over native WebSocket.
 * Text frames from the browser arrive as whole strings, so the receive
 * buffer is a plain JS string; frame boundaries are `\0` terminated and
 * `content-length` (when present) is honoured in characters. For multibyte
 * safety on send, `content-length` is the UTF-8 byte length (TextEncoder).
 */
export class StompClient {
  onDisconnect?: (ev: CloseEvent) => void

  private readonly url: string
  private readonly token: string | null
  private ws: WebSocket | null = null
  private connectedFlag = false
  private buffer = ''
  private nextSubId = 1
  private heartbeatTimer: number | null = null
  private connectResolve: (() => void) | null = null
  private connectReject: ((err: Error) => void) | null = null
  private connectPromise: Promise<void> | null = null
  private readonly pendingSubs: { destination: string; cb: (msg: StompMessage) => void; id: string }[] = []
  private readonly handlers = new Map<string, (msg: StompMessage) => void>()
  private readonly subIdByDestination = new Map<string, string>()
  private intentionallyClosed = false

  constructor(url: string, token: string | null) {
    this.url = url
    this.token = token
  }

  isConnected(): boolean {
    return this.connectedFlag && this.ws !== null && this.ws.readyState === WebSocket.OPEN
  }

  connect(): Promise<void> {
    if (this.connectPromise && (this.connectedFlag || this.ws !== null)) return this.connectPromise
    this.intentionallyClosed = false
    this.connectPromise = new Promise<void>((resolve, reject) => {
      this.connectResolve = resolve
      this.connectReject = reject
    })
    const ws = new WebSocket(this.url)
    this.ws = ws
    ws.onopen = () => {
      const headers = [
        'accept-version:1.2',
        'heart-beat:10000,1000',
        ...(this.token ? [`Authorization:Bearer ${this.token}`] : []),
      ]
      ws.send(`CONNECT\n${headers.join('\n')}\n\n\0`)
    }
    ws.onmessage = (ev: MessageEvent) => {
      if (typeof ev.data === 'string') this.onData(ev.data)
    }
    ws.onerror = () => {
      // Let onclose settle the connect promise.
    }
    ws.onclose = (ev: CloseEvent) => {
      const wasConnected = this.connectedFlag
      this.connectedFlag = false
      this.stopHeartbeat()
      this.buffer = ''
      this.ws = null
      const reject = this.connectReject
      this.connectResolve = null
      this.connectReject = null
      this.connectPromise = null
      if (!wasConnected && reject && !this.intentionallyClosed) {
        reject(new Error(`WebSocket closed before CONNECTED (code ${ev.code})`))
      }
      if (!this.intentionallyClosed) this.onDisconnect?.(ev)
    }
    return this.connectPromise
  }

  subscribe(destination: string, cb: (msg: StompMessage) => void): void {
    if (this.subIdByDestination.has(destination)) {
      // Already subscribed (or queued): just replace handler.
      const id = this.subIdByDestination.get(destination) as string
      this.handlers.set(id, cb)
      return
    }
    const id = `sub-${this.nextSubId++}`
    this.subIdByDestination.set(destination, id)
    this.handlers.set(id, cb)
    if (this.isConnected()) {
      this.sendSubscribe(id, destination)
    } else {
      this.pendingSubs.push({ destination, cb, id })
    }
  }

  send(destination: string, obj: unknown): void {
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN) return
    const body = typeof obj === 'string' ? obj : JSON.stringify(obj)
    const byteLen = new TextEncoder().encode(body).length
    const frame =
      `SEND\n` +
      `destination:${destination}\n` +
      `content-type:application/json\n` +
      `content-length:${byteLen}\n` +
      `\n${body}\0`
    this.ws.send(frame)
  }

  disconnect(): void {
    this.intentionallyClosed = true
    this.stopHeartbeat()
    const reject = this.connectReject
    this.connectReject = null
    this.connectResolve = null
    this.connectPromise = null
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      try {
        this.ws.send('DISCONNECT\n\n\0')
      } catch {
        /* ignore */
      }
    }
    if (this.ws) {
      try {
        this.ws.close()
      } catch {
        /* ignore */
      }
      this.ws = null
    }
    this.connectedFlag = false
    reject?.(new Error('Disconnected before CONNECTED'))
  }

  // -------------------------------------------------------------------------

  private sendSubscribe(id: string, destination: string): void {
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN) return
    this.ws.send(`SUBSCRIBE\nid:${id}\ndestination:${destination}\nack:auto\n\n\0`)
  }

  private flushPending(): void {
    if (this.pendingSubs.length === 0) return
    const queued = this.pendingSubs.splice(0, this.pendingSubs.length)
    for (const sub of queued) this.sendSubscribe(sub.id, sub.destination)
  }

  private startHeartbeat(): void {
    this.stopHeartbeat()
    this.heartbeatTimer = window.setInterval(() => {
      if (this.ws && this.ws.readyState === WebSocket.OPEN) this.ws.send('\n')
    }, 10000)
  }

  private stopHeartbeat(): void {
    if (this.heartbeatTimer !== null) {
      window.clearInterval(this.heartbeatTimer)
      this.heartbeatTimer = null
    }
  }

  private onData(data: string): void {
    this.buffer += data
    let frame: Frame | null
    // Consume as many complete frames as are buffered.
    while ((frame = this.tryParseFrame()) !== null) {
      this.handleFrame(frame)
    }
    // Strip leading heartbeat newlines left between frames.
    this.buffer = this.buffer.replace(/^\n+/, '')
  }

  /**
   * Try to parse one STOMP frame from the front of the buffer.
   * Returns null (consuming nothing, except leading heartbeats) when
   * a complete frame is not yet available.
   */
  private tryParseFrame(): Frame | null {
    let buf = this.buffer
    // Skip heartbeat newlines / stray separators at frame boundary.
    let skipped = 0
    while (skipped < buf.length && buf[skipped] === '\n') skipped++
    if (skipped > 0) {
      buf = buf.slice(skipped)
      this.buffer = buf
    }
    if (buf.length === 0) return null

    const headerEndDouble = buf.indexOf('\n\n')
    const headerEndCr = buf.indexOf('\r\n\r\n')
    let headerEnd = -1
    let headerSepLen = 0
    if (headerEndDouble !== -1 && (headerEndCr === -1 || headerEndDouble < headerEndCr)) {
      headerEnd = headerEndDouble
      headerSepLen = 2
    } else if (headerEndCr !== -1) {
      headerEnd = headerEndCr
      headerSepLen = 4
    }
    if (headerEnd === -1) return null // headers incomplete

    const headerBlock = buf.slice(0, headerEnd)
    const lines = headerBlock.split(/\r?\n/).filter((l) => l.length > 0)
    const command = lines[0] ?? ''
    if (!command) {
      // Malformed/empty header block: drop through the separator and retry.
      this.buffer = buf.slice(headerEnd + headerSepLen)
      return this.tryParseFrame()
    }
    const headers: Record<string, string> = {}
    for (let i = 1; i < lines.length; i++) {
      const colon = lines[i].indexOf(':')
      if (colon > 0) headers[lines[i].slice(0, colon).trim()] = lines[i].slice(colon + 1).trim()
    }

    const bodyStart = headerEnd + headerSepLen
    const contentLengthRaw = headers['content-length']
    const contentLength = contentLengthRaw !== undefined ? Number.parseInt(contentLengthRaw, 10) : NaN

    if (Number.isFinite(contentLength) && contentLength >= 0) {
      // content-length is in bytes on the wire. Our buffer is a JS string
      // (UTF-16 code units); for ASCII-heavy JSON this aligns, and for
      // multibyte bodies we additionally require the \0 terminator right
      // after the body so split frames aren't mis-parsed: fall back to
      // locating the terminator when char count != byte count by scanning.
      if (buf.length < bodyStart + contentLength) {
        // Char-wise we may actually already have the full body (multibyte
        // chars count once here but multiple bytes on the wire), so check
        // the terminator position before waiting forever.
        const nul = buf.indexOf('\0', bodyStart)
        if (nul === -1) return null
        const body = buf.slice(bodyStart, nul)
        if (new TextEncoder().encode(body).length < contentLength) return null
        this.buffer = buf.slice(nul + 1)
        return { command, headers, body }
      }
      const afterBody = bodyStart + contentLength
      if (buf.length <= afterBody) return null // need the \0 terminator
      if (buf[afterBody] === '\0') {
        const body = buf.slice(bodyStart, afterBody)
        this.buffer = buf.slice(afterBody + 1)
        return { command, headers, body }
      }
      // Byte length != char length (multibyte): use terminator scan.
      const nul = buf.indexOf('\0', bodyStart)
      if (nul === -1) return null
      const body = buf.slice(bodyStart, nul)
      this.buffer = buf.slice(nul + 1)
      return { command, headers, body }
    }

    const nul = buf.indexOf('\0', bodyStart)
    if (nul === -1) return null
    const body = buf.slice(bodyStart, nul)
    this.buffer = buf.slice(nul + 1)
    return { command, headers, body }
  }

  private handleFrame(frame: Frame): void {
    switch (frame.command) {
      case 'CONNECTED': {
        this.connectedFlag = true
        this.startHeartbeat()
        this.flushPending()
        const resolve = this.connectResolve
        this.connectResolve = null
        this.connectReject = null
        resolve?.()
        break
      }
      case 'MESSAGE': {
        const subId = frame.headers['subscription']
        const destination = frame.headers['destination'] ?? ''
        const cb = subId ? this.handlers.get(subId) : undefined
        if (cb) cb({ destination, body: frame.body })
        break
      }
      case 'ERROR': {
        const message = frame.headers['message'] || frame.body || 'STOMP error'
        const reject = this.connectReject
        if (reject && !this.connectedFlag) {
          this.connectReject = null
          this.connectResolve = null
          reject(new Error(message))
        }
        break
      }
      default:
        break
    }
  }
}
