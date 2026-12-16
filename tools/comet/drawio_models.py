"""Mermaid class, state and entity-relationship diagram conversion."""
from __future__ import annotations

import re

from drawio_common import Drawing, Edge, Group, Node, emit_group, layout_group

CLASS_REL = re.compile(
    r"^([A-Za-z_][A-Za-z0-9_]*(?:<[^>]+>)?)\s*(?:\"([^\"]*)\"\s*)?"
    r"([<|*o.\->]+)\s*(?:\"([^\"]*)\"\s*)?"
    r"([A-Za-z_][A-Za-z0-9_]*(?:<[^>]+>)?)\s*(?::\s*(.*))?$"
)


def all_groups(group: Group):
    yield group
    for child in group.groups:
        yield from all_groups(child)


def build_class(draw: Drawing, text: str) -> tuple[float, float]:
    root = Group("root")
    stack = [root]
    nodes: dict[str, Node] = {}
    edges: list[Edge] = []

    def ensure(key: str) -> Node:
        if key not in nodes:
            node = Node(key, key, "class", 250, 60)
            nodes[key] = node
            stack[-1].add_node(node)
        return nodes[key]

    current_class = None
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("%%") or line.startswith(("classDiagram", "direction ")):
            continue
        if line.startswith("namespace "):
            name = line[len("namespace "):].rstrip("{").strip()
            group = Group(name, name, stack[-1])
            stack[-1].add_group(group)
            stack.append(group)
            continue
        if line.startswith("class "):
            rest = line[len("class "):]
            block = rest.endswith("{")
            name = rest[:-1].strip() if block else rest.strip()
            name = re.sub(r"\s*<<.*>>", "", name).strip()
            node = ensure(name)
            current_class = node if block else None
            continue
        if line == "}":
            if current_class is not None:
                current_class = None
            elif len(stack) > 1:
                stack.pop()
            continue
        if current_class is not None:
            match = re.match(r"<<(.+)>>", line)
            if match:
                current_class.stereotype = match.group(1)
            else:
                current_class.body = (current_class.body + "<br>" if current_class.body else "") + line
                current_class.h = 48 + 18 * (current_class.body.count("<br>") + 1)
            continue
        match = re.match(r"^([A-Za-z_][A-Za-z0-9_]*)\s*:\s*(.+)$", line)
        if match:
            node = ensure(match.group(1))
            node.body = (node.body + "<br>" if node.body else "") + match.group(2)
            node.h = 48 + 18 * (node.body.count("<br>") + 1)
            continue
        rel = CLASS_REL.match(line)
        if rel:
            left, lcard, token, rcard, right, label = rel.groups()
            ensure(left)
            ensure(right)
            if "<|" in token or "|>" in token:
                source, target = (right, left) if token.startswith("<") else (left, right)
                kind = "inherit"
            elif token.startswith("*") or token.endswith("*"):
                source, target, kind = left, right, "compose"
            elif token.startswith("o") or token.endswith("o"):
                source, target, kind = left, right, "aggregate"
            elif "." in token:
                source, target = (right, left) if token.startswith("<") else (left, right)
                kind = "dependency"
            elif token.startswith("<"):
                source, target, kind = right, left, "association"
            else:
                source, target, kind = left, right, "association"
            bits = [card for card in (lcard, rcard) if card]
            card = " .. ".join(bits)
            full = (card + (": " if card and label else "") + (label or "")).strip()
            edges.append(Edge(source, target, full, kind))
    for node in nodes.values():
        node.h = max(54, node.h)
    layout_group(root, [])
    emit_group(draw, root)
    for edge in edges:
        css = "edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;"
        if edge.kind == "inherit":
            css += "endArrow=block;endFill=0;"
        elif edge.kind == "compose":
            css += "startArrow=diamondThin;startFill=1;endArrow=none;"
        elif edge.kind == "aggregate":
            css += "startArrow=diamondThin;startFill=0;endArrow=none;"
        elif edge.kind == "dependency":
            css += "dashed=1;endArrow=open;endFill=0;"
        else:
            css += "endArrow=open;endFill=0;"
        draw.edge(draw.nid("e"), edge.label, css, nodes[edge.source].cid, nodes[edge.target].cid)
    return root.w, root.h


def build_state(draw: Drawing, text: str) -> tuple[float, float]:
    root = Group("root")
    group_by_key: dict[str, Group] = {}
    nodes: dict[str, Node] = {}
    edges: list[tuple[str, str, str]] = []

    # Pass 1: establish composite-state containers so transitions can target them.
    stack = [root]
    for raw in text.splitlines():
        line = raw.strip()
        if line.startswith("state ") and line.endswith("{"):
            name = line[len("state "):-1].strip()
            group = Group(name, name, stack[-1])
            stack[-1].add_group(group)
            group_by_key[name] = group
            stack.append(group)
        elif line == "}" and len(stack) > 1:
            stack.pop()

    def endpoint(name: str, scope: Group, outgoing: bool) -> str:
        if name == "[*]":
            kind = "start" if outgoing else "end"
            key = f"[*]:{kind}:{scope.key}"
            if key not in nodes:
                node = Node(key, "", "initial" if kind == "start" else "final", 24, 24)
                nodes[key] = node
                scope.add_node(node)
            return key
        if name in group_by_key:
            return name
        if name not in nodes:
            node = Node(name, name, "state", 180, 60)
            nodes[name] = node
            scope.add_node(node)
        return name

    aliases = {}
    stack = [root]
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("%%") or line.startswith(("stateDiagram", "direction ")):
            continue
        alias = re.match(r'state\s+"([^"]+)"\s+as\s+([A-Za-z0-9_]+)$', line)
        if alias:
            aliases[alias.group(2)] = alias.group(1)
            continue
        if line.startswith("state ") and line.endswith("{"):
            stack.append(group_by_key[line[len("state "):-1].strip()])
            continue
        if line == "}":
            if len(stack) > 1:
                stack.pop()
            continue
        if line.startswith("note"):
            continue
        match = re.match(r"^(.+?)\s*-->\s*(.+?)(?:\s*:\s*(.*))?$", line)
        if match:
            src, dst, label = match.groups()
            src, dst = src.strip(), dst.strip()
            source = endpoint(src, stack[-1], True)
            target = endpoint(dst, stack[-1], False)
            edges.append((source, target, label or ""))
            continue
        desc = re.match(r"^([A-Za-z0-9_]+)\s*:\s*(.+)$", line)
        if desc:
            key = endpoint(desc.group(1), stack[-1], True)
            if key in nodes:
                nodes[key].body = desc.group(2)
                nodes[key].h = 72
    for key, label in aliases.items():
        if key in nodes:
            nodes[key].label = label
    layout_group(root, [])
    emit_group(draw, root)
    endpoint_cid = {node.key: node.cid for node in nodes.values()}
    endpoint_cid.update({group.key: group.cid for group in group_by_key.values()})
    for source, target, label in edges:
        if source in endpoint_cid and target in endpoint_cid:
            draw.edge(draw.nid("e"), label,
                      "edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=open;endFill=0;",
                      endpoint_cid[source], endpoint_cid[target])
    return root.w, root.h


def er_arrow(token: str) -> str:
    return {"||": "ERmandOne", "o|": "ERzeroToOne", "}|": "ERone", "}o": "ERzeroToMany"}.get(token, "ERone")


def build_er(draw: Drawing, text: str) -> tuple[float, float]:
    entities: dict[str, list] = {}
    relations = []
    current = None
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("%%") or line == "erDiagram":
            continue
        if line.endswith("{") and not re.match(r"^\w+\s+[|o}{]+--", line):
            current = line[:-1].strip()
            entities.setdefault(current, [])
            continue
        if line == "}":
            current = None
            continue
        if current:
            parts = line.split(None, 2)
            if len(parts) >= 2:
                entities[current].append((parts[0], parts[1], parts[2] if len(parts) > 2 else ""))
            continue
        rel = re.match(r"^(\w+)\s+([|o}{]+)(--|\.\.)([|o}{]+)\s+(\w+)\s*:\s*(.*)$", line)
        if rel:
            left, lcard, token, rcard, right, label = rel.groups()
            entities.setdefault(left, [])
            entities.setdefault(right, [])
            relations.append((left, right, lcard, rcard, label, token))
    root = Group("root")
    for name, attrs in entities.items():
        rows = []
        for attr_type, attr_name, rest in attrs:
            suffix = ""
            marker = re.search(r"\b(PK|FK|UK)\b", rest)
            if marker:
                suffix += f" [{marker.group(1)}]"
            comment = re.search(r'"([^"]*)"', rest)
            if comment:
                suffix += " " + comment.group(1)
            rows.append(f"{attr_name} : {attr_type}{suffix}")
        node = Node(name, name, "table", 270, 44 + 18 * max(1, len(rows)),
                    body="<br>".join(rows))
        root.add_node(node)
    layout_group(root, [])
    emit_group(draw, root)
    node_map = {node.key: node for node in root.all_nodes()}
    for left, right, lcard, rcard, label, token in relations:
        css = ("edgeStyle=entityRelationEdgeStyle;html=1;endArrow=none;"
               f"startArrow={er_arrow(lcard)};startFill=0;"
               f"endArrow={er_arrow(rcard)};endFill=0;"
               + ("dashed=1;" if token == ".." else ""))
        draw.edge(draw.nid("e"), label, css, node_map[left].cid, node_map[right].cid)
    return root.w, root.h