import { useId, useRef } from 'react'
import type { RefObject } from 'react'
import type { DiagramContent, DiagramObject } from './types'

/**
 * Shared drag session (master v1.2 BR-27): the page mutates `originX/originY`
 * to rebase an in-progress drag when a remote op touches the dragged object,
 * and sets `cancelled` when the object was remotely deleted. The canvas reads
 * the origin on every pointermove, so local delta is preserved on the new base.
 */
export interface DragSession {
  objectId: string
  originX: number
  originY: number
  offsetX: number
  offsetY: number
  cancelled: boolean
}

export interface DiagramCanvasProps {
  content: DiagramContent
  editable: boolean
  selectedId: string | null
  onSelect: (id: string | null) => void
  onObjectChange: (obj: DiagramObject) => void
  onObjectDragMove?: (obj: DiagramObject) => void
  /** Drag lifecycle for ephemeral ghost streaming + rebase (BR-27/35). */
  onDragStart?: (obj: DiagramObject) => void
  onDragGhost?: (obj: DiagramObject) => void
  onDragEnd?: (obj: DiagramObject) => void
  dragSessionRef?: React.MutableRefObject<DragSession | null>
  onCanvasClick?: (pos: { x: number; y: number }) => void
  connectMode?: boolean
  onConnectPick?: (id: string) => void
  svgRef?: RefObject<SVGSVGElement | null>
  /** Optional extra (parent throttles): pointer position in content coords. */
  onCursorMove?: (pos: { x: number; y: number }) => void
}

function centerOf(o: DiagramObject): { cx: number; cy: number } {
  return { cx: o.x + o.width / 2, cy: o.y + o.height / 2 }
}

function toSvgPoint(svg: SVGSVGElement | null, evt: { clientX: number; clientY: number }): { x: number; y: number } | null {
  if (!svg) return null
  const ctm = svg.getScreenCTM()
  if (!ctm) return null
  const pt = new DOMPoint(evt.clientX, evt.clientY).matrixTransform(ctm.inverse())
  return { x: pt.x, y: pt.y }
}

function ShapeText({ obj }: { obj: DiagramObject }) {
  const { cx, cy } = centerOf(obj)
  if (!obj.text) return null
  const lines = obj.text.split('\n')
  const fs = obj.style.fontSize || 14
  const startDy = -(lines.length - 1) * (fs / 2)
  return (
    <text
      x={cx}
      y={cy}
      textAnchor="middle"
      dominantBaseline="central"
      fontSize={fs}
      fill="#0f172a"
      pointerEvents="none"
    >
      {lines.map((line, i) => (
        <tspan key={i} x={cx} dy={i === 0 ? startDy : fs}>
          {line}
        </tspan>
      ))}
    </text>
  )
}

export default function DiagramCanvas(props: DiagramCanvasProps) {
  const {
    content,
    editable,
    selectedId,
    onSelect,
    onObjectChange,
    onObjectDragMove,
    onDragStart,
    onDragGhost,
    onDragEnd,
    dragSessionRef,
    onCanvasClick,
    connectMode,
    onConnectPick,
    svgRef,
    onCursorMove,
  } = props

  const internalSvgRef = useRef<SVGSVGElement | null>(null)
  // Latest content for drag handlers (remote merges must not be clobbered).
  const contentRef = useRef(content)
  contentRef.current = content
  const uid = useId().replace(/[^a-zA-Z0-9]/g, '')
  const gridId = `grid-${uid}`
  const arrowId = `arrow-${uid}`

  const vp = content.viewport ?? { x: 0, y: 0, zoom: 1 }
  const zoom = vp.zoom && vp.zoom > 0 ? vp.zoom : 1
  const viewWidth = 1200 / zoom
  const viewHeight = 750 / zoom

  const byId = new Map<string, DiagramObject>()
  for (const o of content.objects) byId.set(o.id, o)

  const connectors = content.objects.filter((o) => o.kind === 'CONNECTOR')
  const shapes = content.objects.filter((o) => o.kind !== 'CONNECTOR')
  const selected = selectedId ? byId.get(selectedId) : undefined

  function getSvg(): SVGSVGElement | null {
    return svgRef?.current ?? internalSvgRef.current
  }

  function startDrag(evt: React.PointerEvent, obj: DiagramObject) {
    const svg = getSvg()
    const start = toSvgPoint(svg, evt)
    if (!start) return
    const orig = { ...obj }
    const session: DragSession = {
      objectId: obj.id,
      originX: obj.x,
      originY: obj.y,
      offsetX: start.x - obj.x,
      offsetY: start.y - obj.y,
      cancelled: false,
    }
    if (dragSessionRef) dragSessionRef.current = session
    onDragStart?.(obj)
    let last = obj
    let moved = false

    const onMove = (ev: PointerEvent) => {
      if (session.cancelled) return
      const p = toSvgPoint(svg, ev)
      if (!p) return
      moved = true
      // Rebase-safe: position = (possibly rebased) origin + grab offset delta.
      // width/height/text/style come from the CURRENT object so a remote
      // resize/text edit mid-drag is not clobbered on drop.
      const current = contentRef.current.objects.find((o) => o.id === obj.id) ?? orig
      last = {
        ...current,
        x: Math.round(session.originX + (p.x - start.x)),
        y: Math.round(session.originY + (p.y - start.y)),
      }
      onObjectDragMove?.(last)
      onDragGhost?.(last)
    }
    const onUp = () => {
      window.removeEventListener('pointermove', onMove)
      window.removeEventListener('pointerup', onUp)
      if (dragSessionRef && dragSessionRef.current === session) dragSessionRef.current = null
      if (session.cancelled) return // remotely deleted: no commit, no resurrection (BR-27)
      if (moved) {
        onDragEnd?.(last)
        onObjectChange(last)
      } else {
        onDragEnd?.(obj)
      }
    }
    window.addEventListener('pointermove', onMove)
    window.addEventListener('pointerup', onUp)
  }

  function startResize(evt: React.PointerEvent, obj: DiagramObject) {
    evt.stopPropagation()
    evt.preventDefault()
    const svg = getSvg()
    const start = toSvgPoint(svg, evt)
    if (!start) return
    const orig = { ...obj }
    let last = obj
    let moved = false
    const onMove = (ev: PointerEvent) => {
      const p = toSvgPoint(svg, ev)
      if (!p) return
      moved = true
      const current = contentRef.current.objects.find((o) => o.id === obj.id) ?? orig
      last = {
        ...current,
        width: Math.max(20, Math.round(orig.width + (p.x - start.x))),
        height: Math.max(20, Math.round(orig.height + (p.y - start.y))),
      }
      onObjectDragMove?.(last)
      onDragGhost?.(last)
    }
    const onUp = () => {
      window.removeEventListener('pointermove', onMove)
      window.removeEventListener('pointerup', onUp)
      if (moved) {
        onDragEnd?.(last)
        onObjectChange(last)
      }
    }
    window.addEventListener('pointermove', onMove)
    window.addEventListener('pointerup', onUp)
  }

  function handleShapePointerDown(evt: React.PointerEvent, obj: DiagramObject) {
    if (connectMode) {
      onSelect(obj.id)
      onConnectPick?.(obj.id)
      return
    }
    onSelect(obj.id)
    if (!editable) return
    evt.preventDefault()
    startDrag(evt, obj)
  }

  function handleBackgroundPointerDown(evt: React.PointerEvent) {
    const p = toSvgPoint(getSvg(), evt)
    onSelect(null)
    if (p) onCanvasClick?.({ x: Math.round(p.x), y: Math.round(p.y) })
  }

  function handlePointerMove(evt: React.PointerEvent) {
    if (!onCursorMove) return
    const p = toSvgPoint(getSvg(), evt)
    if (p) onCursorMove({ x: Math.round(p.x), y: Math.round(p.y) })
  }

  function renderShapeBody(obj: DiagramObject) {
    const fill = obj.style.fill || '#ffffff'
    const stroke = obj.style.stroke || '#334155'
    const sw = 1.5
    const { x, y, width: w, height: h } = obj
    switch (obj.shapeType) {
      case 'ROUNDED_RECTANGLE':
        return <rect x={x} y={y} width={w} height={h} rx={14} fill={fill} stroke={stroke} strokeWidth={sw} />
      case 'ELLIPSE':
        return (
          <ellipse
            cx={x + w / 2}
            cy={y + h / 2}
            rx={w / 2}
            ry={h / 2}
            fill={fill}
            stroke={stroke}
            strokeWidth={sw}
          />
        )
      case 'DIAMOND': {
        const pts = `${x + w / 2},${y} ${x + w},${y + h / 2} ${x + w / 2},${y + h} ${x},${y + h / 2}`
        return <polygon points={pts} fill={fill} stroke={stroke} strokeWidth={sw} />
      }
      case 'DOCUMENT':
        return (
          <g>
            <rect x={x} y={y} width={w} height={h} fill={fill} stroke={stroke} strokeWidth={sw} />
            <line x1={x + w * 0.65} y1={y} x2={x + w} y2={y + h * 0.3} stroke={stroke} strokeWidth={sw} />
            <line x1={x + w * 0.65} y1={y} x2={x + w * 0.65} y2={y + h * 0.3} stroke={stroke} strokeWidth={sw} />
          </g>
        )
      case 'DATABASE':
        return (
          <g>
            <rect x={x} y={y + h * 0.12} width={w} height={h * 0.76} fill={fill} stroke={stroke} strokeWidth={sw} />
            <ellipse cx={x + w / 2} cy={y + h * 0.12} rx={w / 2} ry={h * 0.12} fill={fill} stroke={stroke} strokeWidth={sw} />
            <ellipse cx={x + w / 2} cy={y + h * 0.88} rx={w / 2} ry={h * 0.12} fill={fill} stroke="none" strokeWidth={sw} />
          </g>
        )
      case 'ACTOR':
        return (
          <g>
            <circle cx={x + w / 2} cy={y + h * 0.18} r={Math.min(w, h) * 0.18} fill={fill} stroke={stroke} strokeWidth={sw} />
            <line x1={x + w / 2} y1={y + h * 0.36} x2={x + w / 2} y2={y + h * 0.65} stroke={stroke} strokeWidth={sw + 0.5} />
            <line x1={x} y1={y + h * 0.5} x2={x + w} y2={y + h * 0.5} stroke={stroke} strokeWidth={sw + 0.5} />
            <line x1={x + w / 2} y1={y + h * 0.65} x2={x + w * 0.2} y2={y + h} stroke={stroke} strokeWidth={sw + 0.5} />
            <line x1={x + w / 2} y1={y + h * 0.65} x2={x + w * 0.8} y2={y + h} stroke={stroke} strokeWidth={sw + 0.5} />
          </g>
        )
      case 'TEXT':
        return <rect x={x} y={y} width={w} height={h} fill="transparent" stroke="none" />
      case 'RECTANGLE':
      default:
        return <rect x={x} y={y} width={w} height={h} fill={fill} stroke={stroke} strokeWidth={sw} />
    }
  }

  return (
    <div className="relative w-full" style={{ background: '#f8fafc' }}>
      <svg
        ref={(node) => {
          internalSvgRef.current = node
          if (svgRef) (svgRef as React.MutableRefObject<SVGSVGElement | null>).current = node
        }}
        viewBox={`${vp.x} ${vp.y} ${viewWidth} ${viewHeight}`}
        preserveAspectRatio="xMinYMid meet"
        width="100%"
        height={620}
        xmlns="http://www.w3.org/2000/svg"
        onPointerMove={handlePointerMove}
        style={{ display: 'block', cursor: connectMode ? 'crosshair' : editable ? 'default' : 'default' }}
      >
        <defs>
          <pattern id={gridId} width={20} height={20} patternUnits="userSpaceOnUse">
            <path d="M 20 0 L 0 0 0 20" fill="none" stroke="#e2e8f0" strokeWidth={1} />
          </pattern>
          <marker id={arrowId} viewBox="0 0 10 10" refX={9} refY={5} markerWidth={7} markerHeight={7} orient="auto-start-reverse">
            <path d="M 0 0 L 10 5 L 0 10 z" fill="context-stroke" />
          </marker>
        </defs>

        {/* background */}
        <rect
          x={vp.x - 2000}
          y={vp.y - 2000}
          width={viewWidth + 4000}
          height={viewHeight + 4000}
          fill={`url(#${gridId})`}
          onPointerDown={handleBackgroundPointerDown}
        />

        {/* connectors first */}
        {connectors.map((o) => {
          const src = o.sourceId ? byId.get(o.sourceId) : undefined
          const tgt = o.targetId ? byId.get(o.targetId) : undefined
          if (!src || !tgt) return null
          const a = centerOf(src)
          const b = centerOf(tgt)
          const isLine = o.connectorKind === 'LINE' || o.connectorKind === 'UNDIRECTED'
          const stroke = o.style.stroke || '#334155'
          const selectedConn = o.id === selectedId
          const dash =
            o.connectorKind === 'DEPENDENCY'
              ? '6 4'
              : o.connectorKind === 'ASSOCIATION'
                ? '2 3'
                : undefined
          return (
            <g
              key={o.id}
              transform={o.rotation ? `rotate(${o.rotation} ${a.cx} ${a.cy})` : undefined}
              onPointerDown={(e) => {
                e.stopPropagation()
                onSelect(o.id)
              }}
              style={{ cursor: 'pointer' }}
            >
              <line
                x1={a.cx}
                y1={a.cy}
                x2={b.cx}
                y2={b.cy}
                stroke={selectedConn ? '#2563eb' : stroke}
                strokeWidth={selectedConn ? 2.5 : 1.5}
                strokeDasharray={dash}
                markerEnd={isLine ? undefined : `url(#${arrowId})`}
              />
              {o.text ? (
                <text
                  x={(a.cx + b.cx) / 2}
                  y={(a.cy + b.cy) / 2 - 6}
                  textAnchor="middle"
                  dominantBaseline="central"
                  fontSize={o.style.fontSize || 12}
                  fill="#0f172a"
                  pointerEvents="none"
                >
                  {o.text}
                </text>
              ) : null}
            </g>
          )
        })}

        {/* shapes */}
        {shapes.map((o) => {
          const { cx, cy } = centerOf(o)
          return (
            <g
              key={o.id}
              transform={o.rotation ? `rotate(${o.rotation} ${cx} ${cy})` : undefined}
              onPointerDown={(e) => handleShapePointerDown(e, o)}
              style={{ cursor: editable && !connectMode ? 'move' : 'pointer' }}
            >
              {renderShapeBody(o)}
              <ShapeText obj={o} />
            </g>
          )
        })}

        {/* selected outline */}
        {selected && selected.kind !== 'CONNECTOR' ? (
          <rect
            x={selected.x - 5}
            y={selected.y - 5}
            width={selected.width + 10}
            height={selected.height + 10}
            fill="none"
            stroke="#2563eb"
            strokeWidth={1.5}
            strokeDasharray="6 4"
            pointerEvents="none"
            transform={
              selected.rotation
                ? `rotate(${selected.rotation} ${selected.x + selected.width / 2} ${selected.y + selected.height / 2})`
                : undefined
            }
          />
        ) : null}

        {/* resize handle (after cursors so it stays on top) */}
        {selected && editable && selected.kind !== 'CONNECTOR' ? (
          <circle
            cx={selected.x + selected.width}
            cy={selected.y + selected.height}
            r={7}
            fill="#2563eb"
            stroke="#ffffff"
            strokeWidth={2}
            style={{ cursor: 'nwse-resize' }}
            onPointerDown={(e) => startResize(e, selected)}
          />
        ) : null}
      </svg>
      {connectMode ? (
        <div className="pointer-events-none absolute left-2 top-2 rounded bg-blue-600 px-2 py-1 text-xs font-medium text-white shadow">
          Connect mode: click source, then target shape
        </div>
      ) : null}
    </div>
  )
}
