"""Mermaid flowchart and sequence diagram conversion."""
from __future__ import annotations

import re

from drawio_common import Drawing, Edge, Group, Node, emit_edges, emit_group, layout_group, unquote

EDGE_OP = re.compile(r"^(-\.->|<-->|==>|-->|---|--x|--o|<--)")
SEQ_MSG = re.compile(
    r"^([A-Za-z][A-Za-z0-9_]*)\s*(->>|-->>|->|-->|--x|-\)|--\))\s*"
    r"([A-Za-z][A-Za-z0-9_]*)\s*:\s*(.+)$"
)


def parse_flow_node(text: str, pos: int):
    while pos < len(text) and text[pos].isspace():
        pos += 1
    match = re.match(r"[A-Za-z_][A-Za-z0-9_-]*", text[pos:])
    if not match:
        return None
    key = match.group(0)
    pos += len(key)
    while pos < len(text) and text[pos].isspace():
        pos += 1
    shape, label = "box", key
    pairs = {"[[": ("]]", "subroutine"), "[(": (")]", "cylinder"),
             "((": ("))", "ellipse"), "{{": ("}}", "hexagon"),
             "[": ("]", "box"), "(": (")", "rounded"), "{": ("}", "diamond")}
    for opener, (closer, kind) in pairs.items():
        if text.startswith(opener, pos):
            start = pos + len(opener)
            index = start
            quoted = False
            while index < len(text):
                char = text[index]
                if char == '"':
                    quoted = not quoted
                if not quoted and text.startswith(closer, index):
                    break
                index += 1
            label = unquote(text[start:index])
            pos = index + len(closer)
            shape = kind
            break
    return key, shape, label, pos


def parse_flow(text: str) -> tuple[Group, list[Edge]]:
    root = Group("root")
    stack = [root]
    edges: list[Edge] = []
    nodes: dict[str, Node] = {}
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("%%") or line.startswith(("flowchart", "graph")):
            continue
        if line.startswith("subgraph "):
            rest = line[len("subgraph "):].strip()
            match = re.match(r'([A-Za-z0-9_]+)\s*\[(.*)\]$', rest)
            if match:
                key, label = match.group(1), unquote(match.group(2))
            else:
                key, label = f"sg{len(nodes) + len(stack)}", unquote(rest)
            group = Group(key, label, stack[-1])
            stack[-1].add_group(group)
            stack.append(group)
            continue
        if line == "end":
            if len(stack) > 1:
                stack.pop()
            continue
        if line.startswith("direction "):
            stack[-1].direction = line.split()[1]
            continue
        if line.startswith(("classDef", "class ", "style ", "linkStyle")):
            continue
        parsed = parse_flow_node(line, 0)
        if not parsed:
            continue
        key, shape, label, pos = parsed
        if key not in nodes:
            node = Node(key, label, shape)
            nodes[key] = node
            stack[-1].add_node(node)
        while True:
            while pos < len(line) and line[pos].isspace():
                pos += 1
            op_match = EDGE_OP.match(line, pos)
            if not op_match:
                break
            operator = op_match.group(1)
            pos = op_match.end()
            while pos < len(line) and line[pos].isspace():
                pos += 1
            edge_label = ""
            if pos < len(line) and line[pos] == "|":
                close = line.find("|", pos + 1)
                if close != -1:
                    edge_label = unquote(line[pos + 1:close])
                    pos = close + 1
            target = parse_flow_node(line, pos)
            if not target:
                break
            tkey, tshape, tlabel, pos = target
            if tkey not in nodes:
                node = Node(tkey, tlabel, tshape)
                nodes[tkey] = node
                stack[-1].add_node(node)
            kind = "line"
            if operator == "<-->":
                kind = "both"
            elif operator == "-.->":
                kind = "dashed"
            edges.append(Edge(key, tkey, edge_label, kind))
            key = tkey
    return root, edges


def build_flow(draw: Drawing, text: str) -> tuple[float, float]:
    root, edges = parse_flow(text)
    layout_group(root, edges)
    emit_group(draw, root)
    emit_edges(draw, edges, {node.key: node for node in root.all_nodes()})
    return root.w, root.h


def build_sequence(draw: Drawing, text: str) -> tuple[float, float]:
    participants: list[tuple[str, str]] = []
    seen: set[str] = set()
    events = []
    frames = []
    stack = []
    y = 120
    auto = False
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("%%"):
            continue
        if line == "autonumber":
            auto = True
            continue
        if line.startswith(("actor ", "participant ")):
            rest = line.split(" ", 1)[1]
            key, label = (rest.split(" as ", 1) if " as " in rest else (rest, rest))
            key, label = key.strip(), label.strip()
            if key not in seen:
                seen.add(key)
                participants.append((key, label))
            continue
        if line.startswith(("alt ", "loop ", "par ", "opt ", "critical ", "break ")):
            op = line.split(" ", 1)[0]
            stack.append({"op": op, "cond": line[len(op):].strip(), "top": y - 18,
                          "keys": set(), "ops": []})
            y += 22
            continue
        if line.startswith("else"):
            if stack:
                stack[-1]["ops"].append((line[4:].strip(), y - 8))
            y += 20
            continue
        if line == "end":
            if stack:
                frame = stack.pop()
                frame["bottom"] = y - 8
                frames.append(frame)
            continue
        if line.startswith("Note "):
            match = re.match(r'Note\s+(over|left of|right of)\s+([A-Za-z0-9_]+)(?:\s*,\s*([A-Za-z0-9_]+))?\s*:\s*(.+)', line)
            if match:
                events.append(("note", match.group(1), match.group(2), match.group(3), match.group(4), y))
                y += 60
            continue
        message = SEQ_MSG.match(line)
        if message:
            src, arrow, dst, label = message.groups()
            for key in (src, dst):
                if key not in seen:
                    seen.add(key)
                    participants.append((key, key))
            events.append(("message", src, arrow, dst, label, y))
            for frame in stack:
                frame["keys"].update((src, dst))
            y += 52
    index = {key: i for i, (key, _) in enumerate(participants)}
    spacing, head = 230, 170
    center = lambda key: 50 + index[key] * spacing + head / 2
    width = 80 + len(participants) * spacing
    height = y + 50
    lifelines = {}
    for key, label in participants:
        cid = draw.nid("l")
        lifelines[key] = cid
        draw.vertex(cid, label,
                    "shape=umlLifeline;perimeter=lifelinePerimeter;whiteSpace=wrap;html=1;"
                    "container=1;collapsible=0;recursiveResize=0;outlineConnect=0;size=40;"
                    "fillColor=#dae8fc;strokeColor=#6c8ebf;",
                    center(key) - head / 2, 30, head, height - 30)
    for frame in frames:
        keys = frame["keys"] or set(index)
        left = min(center(k) for k in keys) - head / 2 - 12
        right = max(center(k) for k in keys) + head / 2 + 12
        cid = draw.nid("f")
        draw.vertex(cid, frame["op"] + " " + frame["cond"],
                    "shape=umlFrame;whiteSpace=wrap;html=1;fillColor=none;",
                    left, frame["top"], right - left, frame["bottom"] - frame["top"])
        for cond, oy in frame["ops"]:
            draw.edge(draw.nid("o"), "[ " + cond + " ]", "dashed=1;endArrow=none;html=1;",
                      cid, cid, points=[(left + 8, oy), (right - 8, oy)])
    number = 0
    for event in events:
        if event[0] == "note":
            _, _pos, key, second, note, ey = event
            if second:
                x1, x2 = center(key), center(second)
                x, w = min(x1, x2) - 80, max(160, abs(x2 - x1) + 160)
            else:
                x, w = center(key) + 20, 240
            draw.vertex(draw.nid("note"), note,
                        "shape=note;size=12;whiteSpace=wrap;html=1;fillColor=#fff8e6;strokeColor=#b08a3e;",
                        x, ey - 10, w, 46)
            continue
        _, src, arrow, dst, label, ey = event
        number += 1
        text_label = f"{number}: {label}" if auto else label
        css = "html=1;verticalAlign=bottom;"
        css += "dashed=1;endArrow=open;" if "--" in arrow else "endArrow=block;endFill=1;"
        if src == dst:
            draw.edge(draw.nid("m"), text_label,
                      css + "align=left;verticalAlign=middle;spacingLeft=6;",
                      lifelines[src], lifelines[dst],
                      points=[(center(src) + 40, ey), (center(src) + 40, ey + 26)])
        else:
            draw.edge(draw.nid("m"), text_label, css, lifelines[src], lifelines[dst])
    return width, height