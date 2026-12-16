"""Shared draw.io XML writer and grouped layout for the Mermaid converter."""
from __future__ import annotations

from html import escape
import re

HEADER = 34
PAD = 28


def label_html(text: str) -> str:
    text = str(text)
    text = text.replace("&laquo;", "\u00ab").replace("&raquo;", "\u00bb")
    text = text.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    text = re.sub(r"<br\s*/?>", "\n", text, flags=re.I)
    text = re.sub(r"</?(?:b|i|u)>", "", text, flags=re.I)
    return escape(text, quote=True).replace("\n", "&lt;br&gt;")


def style(text: str) -> str:
    return escape(text, quote=True)


def unquote(text: str) -> str:
    text = text.strip()
    if len(text) >= 2 and text[0] == text[-1] and text[0] in "\"'":
        return text[1:-1]
    return text


class Drawing:
    def __init__(self, name: str):
        self.name = name
        self.cells: list[str] = []
        self.counter = 0

    def nid(self, prefix: str = "n") -> str:
        self.counter += 1
        return f"{prefix}{self.counter}"

    def vertex(self, cid: str, value: str, css: str, x: float, y: float,
               w: float, h: float, parent: str = "1") -> str:
        self.cells.append(
            f'<mxCell id="{cid}" value="{label_html(value)}" style="{style(css)}" '
            f'vertex="1" parent="{parent}"><mxGeometry x="{x:.0f}" y="{y:.0f}" '
            f'width="{w:.0f}" height="{h:.0f}" as="geometry"/></mxCell>'
        )
        return cid

    def edge(self, cid: str, value: str, css: str, source: str, target: str,
             points: list[tuple[float, float]] | None = None) -> str:
        geometry = '<mxGeometry relative="1" as="geometry">'
        if points:
            geometry += '<Array as="points">' + ''.join(
                f'<mxPoint x="{x:.0f}" y="{y:.0f}"/>' for x, y in points
            ) + '</Array>'
        geometry += '</mxGeometry>'
        self.cells.append(
            f'<mxCell id="{cid}" value="{label_html(value)}" style="{style(css)}" '
            f'edge="1" parent="1" source="{source}" target="{target}">{geometry}</mxCell>'
        )
        return cid

    def xml(self, width: float, height: float) -> str:
        body = "".join(self.cells)
        return (
            '<mxfile host="app.diagrams.net" agent="mermaid_to_drawio" version="24.0.0">'
            f'<diagram id="d1" name="{label_html(self.name)}">'
            f'<mxGraphModel dx="1000" dy="800" grid="1" gridSize="10" guides="1" '
            f'tooltips="1" connect="1" arrows="1" fold="1" page="1" pageScale="1" '
            f'pageWidth="{max(850, width):.0f}" pageHeight="{max(700, height):.0f}" '
            f'math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>'
            f'{body}</root></mxGraphModel></diagram></mxfile>'
        )


class Group:
    def __init__(self, key: str, label: str = "", parent: "Group | None" = None):
        self.key = key
        self.label = label
        self.parent = parent
        self.groups: list[Group] = []
        self.nodes: list[Node] = []
        self.direction = "TB"
        self.x = self.y = 0.0
        self.w = self.h = 0.0
        self.cid = ""

    def add_group(self, group: "Group") -> None:
        group.parent = self
        self.groups.append(group)

    def add_node(self, node: "Node") -> None:
        node.group = self
        self.nodes.append(node)

    def all_nodes(self) -> list["Node"]:
        result = list(self.nodes)
        for child in self.groups:
            result.extend(child.all_nodes())
        return result


class Node:
    def __init__(self, key: str, label: str, shape: str = "box", w: float = 220,
                 h: float = 70, body: str = "", stereotype: str = ""):
        self.key = key
        self.label = label
        self.shape = shape
        self.w = w
        self.h = h
        self.body = body
        self.stereotype = stereotype
        self.group: Group | None = None
        self.x = self.y = 0.0
        self.cid = ""
        self.extra: dict = {}


class Edge:
    def __init__(self, source: str, target: str, label: str = "", kind: str = "flow"):
        self.source = source
        self.target = target
        self.label = label
        self.kind = kind


def level_map(nodes: list[Node], edges: list[Edge]) -> dict[str, int]:
    keys = {node.key for node in nodes}
    local = [edge for edge in edges if edge.source in keys and edge.target in keys]
    outgoing: dict[str, list[str]] = {key: [] for key in keys}
    indegree = {key: 0 for key in keys}
    for edge in local:
        if edge.target not in outgoing[edge.source]:
            outgoing[edge.source].append(edge.target)
            indegree[edge.target] += 1
    levels = {key: 0 for key in keys}
    queue = [node.key for node in nodes if indegree[node.key] == 0]
    seen: set[str] = set()
    while queue:
        key = queue.pop(0)
        if key in seen:
            continue
        seen.add(key)
        for target in outgoing[key]:
            levels[target] = max(levels[target], levels[key] + 1)
            indegree[target] -= 1
            if indegree[target] == 0:
                queue.append(target)
    return levels


def layout_group(group: Group, edges: list[Edge]) -> tuple[float, float]:
    for child in group.groups:
        layout_group(child, edges)
    header = HEADER if group.key != "root" else 0
    if group.groups:
        cursor = PAD
        width = 0.0
        for child in group.groups:
            child.x = PAD
            child.y = cursor
            cursor += child.h + 22
            width = max(width, child.w)
        width += 2 * PAD
        height = cursor + PAD
        if group.nodes:
            for index, node in enumerate(group.nodes):
                node.x = PAD + (index % 2) * 270
                node.y = cursor + (index // 2) * 110
            height = cursor + ((len(group.nodes) + 1) // 2) * 110 + PAD
            width = max(width, 2 * 270 + PAD)
        group.w, group.h = width, height + header
        return group.w, group.h
    nodes = group.nodes
    if not nodes:
        group.w, group.h = 240 + 2 * PAD, 100 + header
        return group.w, group.h
    levels = level_map(nodes, edges)
    by_level: dict[int, list[Node]] = {}
    for node in nodes:
        by_level.setdefault(levels[node.key], []).append(node)
    horizontal = group.direction in ("LR", "RL")
    max_x = max_y = 0.0
    for level in sorted(by_level):
        for index, node in enumerate(by_level[level]):
            if horizontal:
                node.x = PAD + level * 300
                node.y = PAD + index * 120
            else:
                node.x = PAD + index * 290
                node.y = PAD + level * 130
            max_x = max(max_x, node.x + node.w)
            max_y = max(max_y, node.y + node.h)
    group.w, group.h = max_x + PAD, max_y + PAD + header
    return group.w, group.h


SHAPES = {
    "box": "rounded=0;whiteSpace=wrap;html=1;fillColor=#dae8fc;strokeColor=#6c8ebf;",
    "rounded": "rounded=1;arcSize=20;whiteSpace=wrap;html=1;fillColor=#dae8fc;strokeColor=#6c8ebf;",
    "stadium": "rounded=1;arcSize=50;whiteSpace=wrap;html=1;fillColor=#dae8fc;strokeColor=#6c8ebf;",
    "ellipse": "ellipse;whiteSpace=wrap;html=1;fillColor=#e1d5e7;strokeColor=#9673a6;",
    "diamond": "rhombus;whiteSpace=wrap;html=1;fillColor=#ffe6cc;strokeColor=#d79b00;",
    "subroutine": "shape=process;whiteSpace=wrap;html=1;backgroundOutline=1;fillColor=#d5e8d4;strokeColor=#82b366;",
    "cylinder": "shape=cylinder3;whiteSpace=wrap;html=1;boundedLbl=1;backgroundOutline=1;size=12;fillColor=#f5f5f5;strokeColor=#666666;",
    "hexagon": "shape=hexagon;perimeter=hexagonPerimeter2;whiteSpace=wrap;html=1;fillColor=#fff2cc;strokeColor=#d6b656;",
    "class": "swimlane;fontStyle=1;align=center;verticalAlign=top;startSize=30;horizontalStack=0;collapsible=0;marginBottom=0;whiteSpace=wrap;html=1;fillColor=#f8fafc;strokeColor=#475569;",
    "state": "rounded=1;arcSize=20;whiteSpace=wrap;html=1;fillColor=#fff2cc;strokeColor=#d6b656;",
    "initial": "ellipse;aspect=fixed;fillColor=#000000;strokeColor=#000000;",
    "final": "shape=endState;aspect=fixed;fillColor=#000000;strokeColor=#000000;",
    "table": "swimlane;html=1;startSize=30;horizontal=1;collapsible=0;fillColor=#f8fafc;strokeColor=#475569;fontStyle=1;",
}


def emit_group(draw: Drawing, group: Group, parent_cid: str = "1") -> None:
    for child in group.groups:
        child.cid = draw.nid("g")
        css = ("swimlane;horizontal=0;html=1;startSize=34;collapsible=0;"
               "fillColor=#f8fafc;strokeColor=#475569;fontStyle=1;")
        draw.vertex(child.cid, child.label, css, child.x, child.y, child.w, child.h,
                    parent=parent_cid)
        emit_group(draw, child, child.cid)
    for node in group.nodes:
        emit_node(draw, node)


def emit_node(draw: Drawing, node: Node) -> None:
    if not node.cid:
        node.cid = draw.nid("n")
    parent = node.group.cid if node.group and node.group.key != "root" else "1"
    value = node.label
    if node.stereotype:
        value = f"\u00ab{node.stereotype}\u00bb<br>{value}"
    css = SHAPES.get(node.shape, SHAPES["box"]) + node.extra.get("style", "")
    draw.vertex(node.cid, value, css, node.x, node.y, node.w, node.h, parent=parent)
    if node.shape in ("class", "table"):
        body_css = ("text;html=1;strokeColor=none;fillColor=none;align=left;"
                    "verticalAlign=top;spacingLeft=8;spacingTop=4;whiteSpace=wrap;")
        draw.vertex(draw.nid("t"), node.body, body_css, 0, 30, node.w, node.h - 30,
                    parent=node.cid)


def emit_edges(draw: Drawing, edges: list[Edge], nodes: dict[str, Node]) -> None:
    for edge in edges:
        if edge.source not in nodes or edge.target not in nodes:
            continue
        base = "edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;"
        if edge.kind == "dashed":
            base += "dashed=1;"
        if edge.kind == "both":
            base += "startArrow=block;startFill=1;endArrow=block;endFill=1;"
        elif edge.kind != "line":
            base += "endArrow=open;endFill=0;"
        draw.edge(draw.nid("e"), edge.label, base, nodes[edge.source].cid, nodes[edge.target].cid)