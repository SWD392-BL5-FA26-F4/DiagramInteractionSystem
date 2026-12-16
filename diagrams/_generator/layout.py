# -*- coding: utf-8 -*-
"""Layout helpers cho CD / SEQ / ACT / STD theo chuẩn mẫu ProjectAssReport."""
from build_lib import C, Page, title

EDGE = ("edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=classic;startArrow=none;"
        "fontSize=11;labelBackgroundColor=#ffffff;fontFamily=Helvetica;")
EDGE_DASH = EDGE + "dashed=1;"
EDGE_ASSOC = ("edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=none;startArrow=none;"
              "fontSize=12;fontFamily=Helvetica;labelBackgroundColor=#ffffff;")
EDGE_GEN = ("edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=empty;startArrow=none;"
            "fontSize=11;fontFamily=Helvetica;")

KIND_LABEL = {
    "actor": ("actor", "«actor»"),
    "boundary": ("boundary", "«boundary»"),
    "control": ("control", "«control»"),
    "entity": ("entity_diagram", "«entity»"),
    "external": ("external", "«external»"),
    "channel": ("channel", "«channel»"),
    "runtime": ("channel", "«runtime»"),
}

ENTITY_KIND = {
    "User": "entity_user", "Diagram": "entity_diagram", "DiagramVersion": "entity_version",
    "DiagramSession": "entity_session", "SessionParticipant": "entity_participant",
    "DiagramAccess": "entity_access",
}


def part_label(p):
    kind = p.get("kind", "control")
    stereo = p.get("stereo", KIND_LABEL.get(kind, ("white", ""))[1])
    return f"{stereo}<br/><b>{p['name']}</b>" + (f"<br/>({p['sub']})" if p.get("sub") else "")


def part_kind(p):
    if p.get("kind") == "entity" and p["name"] in ENTITY_KIND:
        return ENTITY_KIND[p["name"]]
    return KIND_LABEL.get(p.get("kind", "control"), ("white", ""))[0]


def part_width(p):
    if "w" in p:
        return p["w"]
    return max(170, min(290, 40 + max(len(p["name"]), len(p.get("sub", ""))) * 6))


def row_width(parts, x0=40, gap=30):
    return x0 + sum(part_width(p) for p in parts) + gap * max(0, len(parts) - 1) + 40


def layout_row(page, parts, y=140, x0=40, gap=30, h=74):
    pos = {}
    x = x0
    for p in parts:
        w = part_width(p)
        kind = part_kind(p)
        if p.get("kind") == "actor":
            pid = page.actor_stick(part_label(p), x, y, kind=kind, w=w, h=h + 34)
        elif p.get("kind") == "channel":
            pid = page.rbox(part_label(p), x, y, w, h, kind=kind, size=11)
        else:
            pid = page.box(part_label(p), x, y, w, h, kind=kind, size=11)
        pos[p["name"]] = (pid, x + w // 2, x, y, w, h)
        x += w + gap
    return pos


def build_cd(spec):
    w = max(spec.get("w", 0), row_width(spec["parts"]), row_width(spec.get("parts2", []) or []))
    # chiều cao trang tự thích ứng theo vị trí cuối của các hộp chú thích (tránh tràn trang)
    est = 0
    base = 118 + 74 + (120 + 74 if spec.get("parts2") else 0) + 34
    if spec.get("alt"):
        est += 34 + 19 * (spec["alt"].count("\n") + 1) + 14
    if spec.get("state"):
        est += 30 + 19 * (spec["state"].count("\n") + 1) + 14
    if spec.get("note"):
        est += 30 + 19 * (spec["note"].count("\n") + 1)
    h = max(spec.get("h", 980), base + est + 30)
    page = Page(spec.get("page_name", spec["title"]), w=w, h=h)
    title(page, spec["title"], spec.get("sub", ""))
    pos = layout_row(page, spec["parts"], y=118)
    if spec.get("parts2"):
        y2 = 118 + 74 + spec.get("row_gap", 120)
        pos.update(layout_row(page, spec["parts2"], y=y2, x0=spec.get("parts2_x0", 40)))
    for a, b, label, style in spec.get("links", []):
        page.edge(pos[a][0], pos[b][0], label, style=style or EDGE)
    # pos lưu (id, cx, x, y, w, h): đáy hàng = y + h; cộng dư cho actor stick (nhãn ở dưới)
    cur_y = max(v[3] + v[5] for v in pos.values()) + 84
    if spec.get("alt"):
        lines = spec["alt"].count("\n") + 1
        h = 34 + 19 * lines
        page.note("<b>Alt / exception flows</b><br/>" + spec["alt"].replace("\n", "<br/>"),
                  40, cur_y, page.w - 80, h, kind="note", size=11)
        cur_y += h + 14
    if spec.get("state"):
        lines = spec["state"].count("\n") + 1
        h = 30 + 19 * lines
        page.note("<b>State impact:</b> " + spec["state"].replace("\n", "<br/>"),
                  40, cur_y, page.w - 80, h, kind="err", size=11)
        cur_y += h + 14
    if spec.get("note"):
        lines = spec["note"].count("\n") + 1
        h = 30 + 19 * lines
        page.note(spec["note"].replace("\n", "<br/>"), 40, cur_y, page.w - 80, h, kind="warn", size=11)
    return page


def build_seq(spec):
    """Sequence: header + lifeline mỗi participant; message gắn vào lifeline tại exitY theo tỉ lệ.
    messages: (from_idx, to_idx, label[, dashed]) ; frames: (label, y0, y1); acts: (idx, y0, y1)."""
    parts = spec["parts"]
    w = max(spec.get("w", 0), row_width(parts))
    page = Page(spec.get("page_name", spec["title"]), w=w, h=spec.get("h", 1200))
    title(page, spec["title"], spec.get("sub", ""))
    pos = layout_row(page, parts, y=108, h=58)
    top, bottom = 170, page.h - 150
    lifeline = {}
    for p in parts:
        _, cx, x, y, pw, ph = pos[p["name"]]
        lifeline[p["name"]] = page.vertex(
            "", cx - 1, top, 3, bottom - top,
            "rounded=0;whiteSpace=wrap;html=1;fillColor=#000000;strokeColor=#000000;")
    for idx, y0, y1 in spec.get("acts", []):
        _, cx, *_ = pos[parts[idx]["name"]]
        page.vertex("", cx - 5, y0, 10, max(10, y1 - y0),
                    "rounded=0;whiteSpace=wrap;html=1;fillColor=#ffffff;strokeColor=#000000;")
    for label, y0, y1 in spec.get("frames", []):
        page.container(label, 28, y0, w - 56, y1 - y0, dashed=True, size=11)
    msgs = spec["messages"]
    span = max(1, bottom - top - 30)
    for i, m in enumerate(msgs):
        a, b, label = m[0], m[1], m[2]
        dashed = len(m) > 3 and m[3]
        y = top + 22 + i * (span / max(1, len(msgs)))
        frac = round((y - top) / float(bottom - top), 4)
        pa, pb = parts[a]["name"], parts[b]["name"]
        _, cxa, *_ = pos[pa]
        _, cxb, *_ = pos[pb]
        if a == b:
            st = (f"edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=classic;startArrow=none;"
                  f"fontSize=11;exitX=1;exitY={frac};entryX=1;entryY={min(0.99, frac + 0.03)};")
        else:
            ex = "1" if b > a else "0"
            en = "0" if b > a else "1"
            st = (f"edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=classic;startArrow=none;"
                  f"fontSize=11;exitX={ex};exitY={frac};entryX={en};entryY={frac};")
        if dashed:
            st += "dashed=1;"
        page.edge(lifeline[pa], lifeline[pb], "", style=st)
        lx = min(cxa, cxb) + 4
        lw = max(150, abs(cxb - cxa) - 8)
        align = "left" if a == b else "center"
        if a == b:
            lx = cxa + 10
            lw = 460
        page.text(f"{i+1}: {label}", lx, y - 20, lw, 34, size=11, bold=False, align=align)
    if spec.get("footer"):
        page.note(spec["footer"].replace("\n", "<br/>"), 40, page.h - 120, w - 80, 80, kind="note", size=11)
    return page


def build_activity(spec):
    lanes = spec["lanes"]
    lw = spec.get("lane_w", 560)
    w = 80 + len(lanes) * lw
    page = Page(spec.get("page_name", spec["title"]), w=w, h=spec.get("h", 1300))
    title(page, spec["title"], spec.get("sub", ""))
    for i, ln in enumerate(lanes):
        page.container(f"<b>{ln}</b>", 40 + i * lw, 104, lw, page.h - 300, dashed=True, size=13)
    ids = []
    for (lane, dx, y, nw, nh, text, kind) in spec["nodes"]:
        x = 40 + lane * lw + dx
        if kind == "start":
            ids.append(page.ellipse("", x, y, 26, 26))
        elif kind == "end":
            ids.append(page.ellipse("", x, y, 32, 32, fill="#ffffff", extra="strokeWidth=4;"))
            page.ellipse("", x + 9, y + 9, 14, 14)
        elif kind == "decision":
            ids.append(page.rhombus(text, x, y, nw, nh, kind="decision", size=11))
        elif kind == "merge":
            ids.append(page.rhombus("", x, y, 36, 36, kind="decision"))
        else:
            ids.append(page.rbox(text, x, y, nw, nh, kind="action", size=11))
    for a, b, label in spec["edges"]:
        page.edge(ids[a], ids[b], label, style=EDGE)
    if spec.get("footer"):
        page.note(spec["footer"].replace("\n", "<br/>"), 40, page.h - 176, w - 80, 92, kind="warn", size=11)
    return page


def build_state(spec):
    page = Page(spec.get("page_name", spec["title"]), w=spec.get("w", 1700), h=spec.get("h", 980))
    title(page, spec["title"], spec.get("sub", ""))
    ids = {}
    for sid, label, x, y, w, h, kind in spec["states"]:
        if kind == "initial":
            ids[sid] = page.ellipse("", x, y, 24, 24)
        elif kind == "terminal":
            ids[sid] = page.ellipse(label, x, y, w, h, fill="#f8cecc", extra="strokeWidth=2;fontSize=13;")
        elif kind == "substate_head":
            ids[sid] = page.rbox(label, x, y, w, h, kind="ok", size=13)
        else:
            ids[sid] = page.rbox(label, x, y, w, h, kind=kind or "white", size=13)
    for a, b, label in spec["transitions"]:
        page.edge(ids[a], ids[b], label, style=EDGE)
    y = spec.get("notes_y", 470)
    for text, kind in spec.get("notes", []):
        lines = text.count("\n") + 1
        h = 30 + 19 * lines
        page.note(text.replace("\n", "<br/>"), 40, y, page.w - 80, h, kind=kind, size=11)
        y += h + 14
    return page
