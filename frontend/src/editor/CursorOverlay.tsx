import { useEffect, useRef } from 'react'
import type { RemoteCursorPos, RemoteDragPos } from './yjsAdapter'

/**
 * DOM cursor/drag overlay (master v1.2 §9.5, BR-36): cursors live OUTSIDE
 * React state and outside the SVG. Positions arrive through a plain mutable
 * store, are coalesced with requestAnimationFrame, and are rendered as
 * absolutely-positioned divs moved via `transform: translate3d(...)` —
 * zero re-renders, zero SVG churn. Stale entries expire after 4s.
 */

export interface CursorStore {
  cursors: Map<string, RemoteCursorPos>
  drags: Map<string, RemoteDragPos>
}

export function createCursorStore(): CursorStore {
  return { cursors: new Map(), drags: new Map() }
}

const STALE_MS = 4000
const COLORS = ['#f59e0b', '#2563eb', '#059669', '#dc2626', '#7c3aed', '#0891b2']

function colorFor(userId: string): string {
  let h = 0
  for (let i = 0; i < userId.length; i++) h = (h * 31 + userId.charCodeAt(i)) >>> 0
  return COLORS[h % COLORS.length]
}

interface Props {
  /** Mutable store written by the collab adapter (never React state). */
  store: CursorStore
  /** SVG content coords -> screen px transform (canvas rect + viewBox). */
  toScreen: (x: number, y: number) => { x: number; y: number } | null
  /** Bumped when the viewport/zoom changes so positions remap next frame. */
  viewportKey: string
}

export default function CursorOverlay({ store, toScreen, viewportKey }: Props) {
  const hostRef = useRef<HTMLDivElement | null>(null)
  const elsRef = useRef(new Map<string, HTMLDivElement>())
  const rafRef = useRef<number | null>(null)
  const toScreenRef = useRef(toScreen)
  toScreenRef.current = toScreen

  useEffect(() => {
    let stopped = false
    const tick = () => {
      if (stopped) return
      rafRef.current = requestAnimationFrame(tick)
      const host = hostRef.current
      if (!host) return
      const now = Date.now()
      const seen = new Set<string>()
      const apply = (kind: string, key: string, x: number, y: number, label: string, ts: number) => {
        if (now - ts > STALE_MS) return
        const id = `${kind}:${key}`
        seen.add(id)
        let el = elsRef.current.get(id)
        if (!el) {
          el = document.createElement('div')
          el.className = 'absolute left-0 top-0'
          el.style.pointerEvents = 'none'
          el.style.willChange = 'transform'
          el.innerHTML =
            `<span style="display:block;width:10px;height:10px;border-radius:9999px;border:2px solid #fff;box-shadow:0 1px 3px rgba(0,0,0,.35);background:${colorFor(key)}"></span>` +
            `<span style="position:absolute;left:12px;top:-4px;white-space:nowrap;font-size:11px;font-weight:600;color:#334155;text-shadow:0 1px 0 #fff"></span>`
          host.appendChild(el)
          elsRef.current.set(id, el)
        }
        const pt = toScreenRef.current(x, y)
        if (!pt) return
        el.style.transform = `translate3d(${pt.x}px, ${pt.y}px, 0)`
        const labelEl = el.children[1] as HTMLElement | undefined
        if (labelEl && labelEl.textContent !== label) labelEl.textContent = label
      }
      store.cursors.forEach((c, userId) => apply('cursor', userId, c.x, c.y, c.name ?? userId.slice(0, 8), c.ts))
      store.drags.forEach((d, userId) =>
        apply('drag', userId, d.x, d.y, `${d.name ?? userId.slice(0, 8)} dragging`, d.ts),
      )
      elsRef.current.forEach((el, id) => {
        if (!seen.has(id)) {
          el.remove()
          elsRef.current.delete(id)
        }
      })
    }
    rafRef.current = requestAnimationFrame(tick)
    return () => {
      stopped = true
      if (rafRef.current !== null) cancelAnimationFrame(rafRef.current)
    }
  }, [store, viewportKey])

  return <div ref={hostRef} className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden />
}
