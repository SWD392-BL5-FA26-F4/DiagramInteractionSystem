# -*- coding: utf-8 -*-
"""Builder .drawio cho DICS — palette & helpers dùng chung (theo mẫu ProjectAssReport)."""
import os
import xml.etree.ElementTree as ET
from xml.sax.saxutils import escape

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # diagrams/
REPO = os.path.dirname(ROOT)

# Palette theo mẫu: actor vàng nhạt, boundary xanh dương, control xanh lá,
# entity hồng/cam/tím, external xám đứt nét, cảnh báo vàng, lỗi hồng.
C = {
    "title": "none",
    "actor": ("#fff2cc", "#d6b656"),
    "actor_base": ("#dae8fc", "#6c8ebf"),
    "boundary": ("#dae8fc", "#6c8ebf"),
    "control": ("#d5e8d4", "#82b366"),
    "control_main": ("#d5e8d4", "#82b366"),
    "entity_user": ("#dae8fc", "#6c8ebf"),
    "entity_diagram": ("#ffe6cc", "#d79b00"),
    "entity_version": ("#d5e8d4", "#82b366"),
    "entity_session": ("#e1d5e7", "#9673a6"),
    "entity_participant": ("#f8cecc", "#b85450"),
    "entity_access": ("#ffe6cc", "#d79b00"),
    "external": ("#f5f5f5", "#666666"),
    "channel": ("#e1d5e7", "#9673a6"),
    "action": ("#dae8fc", "#6c8ebf"),
    "decision": ("#fff2cc", "#d6b656"),
    "warn": ("#fff2cc", "#d6b656"),
    "err": ("#f8cecc", "#b85450"),
    "ok": ("#d5e8d4", "#82b366"),
    "note": ("none", "#666666"),
    "white": ("#ffffff", "#000000"),
    "dark": ("#9673a6", "#000000"),
}

ENTITY_COLORS = {
    "User": C["entity_user"],
    "Diagram": C["entity_diagram"],
    "DiagramVersion": C["entity_version"],
    "DiagramSession": C["entity_session"],
    "SessionParticipant": C["entity_participant"],
    "DiagramAccess": C["entity_access"],
}


def esc(s):
    return escape(str(s), {'"': "&quot;"})


class Page:
    def __init__(self, name, w=1700, h=1000):
        self.name = name
        self.w, self.h = w, h
        self.cells = []  # (id, vertex, edge, style, value, geo, source, target, parent)
        self._id = 1

    def nid(self):
        self._id += 1
        return str(self._id)

    def vertex(self, value, x, y, w, h, style, parent="1"):
        cid = self.nid()
        self.cells.append((cid, "1", None, style, value, (x, y, w, h), None, None, parent))
        return cid

    def edge(self, src, dst, value="", style=None, parent="1"):
        if style is None:
            style = ("edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=classic;"
                     "startArrow=none;fontSize=11;labelBackgroundColor=#ffffff;")
        cid = self.nid()
        self.cells.append((cid, None, "1", style, value, None, src, dst, parent))
        return cid

    def text(self, value, x, y, w, h, size=20, bold=True, align="left"):
        st = (f"text;html=1;strokeColor=none;fillColor=none;align={align};verticalAlign=top;"
              f"whiteSpace=wrap;fontSize={size};{'fontStyle=1;' if bold else ''}fontFamily=Helvetica;")
        return self.vertex(value, x, y, w, h, st)

    def box(self, value, x, y, w, h, kind="white", dashed=False, size=12, align="center",
            extra="", stroke_width=None):
        fill, stroke = C.get(kind, C["white"])
        st = (f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};"
              f"fontSize={size};align={align};verticalAlign=middle;fontFamily=Helvetica;")
        if dashed:
            st += "dashed=1;"
        if stroke_width:
            st += f"strokeWidth={stroke_width};"
        st += extra
        return self.vertex(value, x, y, w, h, st)

    def rbox(self, value, x, y, w, h, kind="action", size=12, align="center", extra=""):
        fill, stroke = C.get(kind, C["white"])
        st = (f"rounded=1;arcSize=18;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};"
              f"fontSize={size};align={align};verticalAlign=middle;fontFamily=Helvetica;{extra}")
        return self.vertex(value, x, y, w, h, st)

    def note(self, value, x, y, w, h, kind="warn", size=11):
        fill, stroke = C.get(kind, C["note"])
        st = (f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};"
              f"fontSize={size};align=left;verticalAlign=top;fontFamily=Helvetica;")
        if kind == "note":
            st += "dashed=1;"
        return self.vertex(value, x, y, w, h, st)

    def container(self, value, x, y, w, h, dashed=True, size=14, fill="none"):
        st = (f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor=#000000;"
              f"verticalAlign=top;fontSize={size};fontStyle=1;align=left;fontFamily=Helvetica;")
        if dashed:
            st += "dashed=1;"
        return self.vertex(value, x, y, w, h, st)

    def actor_stick(self, label, x, y, kind="actor", w=90, h=118):
        """Actor que theo mẫu: đầu tròn + thân/tay/chân bằng 3 đoạn thẳng + nhãn dưới.
        Trả về id của shape vô hình bao quanh để có thể nối edge."""
        cx = x + w // 2
        wrapper = self.vertex("", x, y, w, h,
                              "rounded=0;whiteSpace=wrap;html=1;fillColor=none;strokeColor=none;")
        # đầu
        self.vertex("", cx - 13, y, 26, 26,
                    "ellipse;whiteSpace=wrap;html=1;fillColor=none;strokeColor=#000000;strokeWidth=2;")
        seg = "rounded=0;whiteSpace=wrap;html=1;fillColor=none;strokeColor=#000000;strokeWidth=2;"
        self.vertex("", cx - 1, y + 26, 2, 34, seg)          # thân
        self.vertex("", cx - 24, y + 40, 48, 2, seg)          # tay
        self.vertex("", cx - 20, y + 60, 2, 28, seg)          # chân trái
        self.vertex("", cx + 18, y + 60, 2, 28, seg)          # chân phải
        self.text(label, x - 30, y + 90, w + 60, 44, size=12, align="center")
        return wrapper

    def rhombus(self, value, x, y, w, h, kind="decision", size=12):
        fill, stroke = C.get(kind, C["decision"])
        st = (f"rhombus;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};"
              f"fontSize={size};fontFamily=Helvetica;")
        return self.vertex(value, x, y, w, h, st)

    def ellipse(self, value, x, y, w, h, fill="#000000", stroke="#000000", extra=""):
        st = f"ellipse;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};{extra}"
        return self.vertex(value, x, y, w, h, st)

    def to_xml(self):
        model = ET.Element("mxGraphModel", {
            "dx": "1400", "dy": "900", "grid": "1", "gridSize": "10", "guides": "1",
            "tooltips": "1", "connect": "1", "arrows": "1", "fold": "1", "page": "1",
            "pageScale": "1", "pageWidth": str(self.w), "pageHeight": str(self.h),
            "math": "0", "shadow": "0",
        })
        root = ET.SubElement(model, "root")
        ET.SubElement(root, "mxCell", {"id": "0"})
        ET.SubElement(root, "mxCell", {"id": "1", "parent": "0"})
        for cid, vert, edge, style, value, geo, src, dst, parent in self.cells:
            attrs = {"id": cid, "style": style, "value": value, "parent": parent}
            if vert:
                attrs["vertex"] = "1"
            if edge:
                attrs["edge"] = "1"
                if src:
                    attrs["source"] = src
                if dst:
                    attrs["target"] = dst
            cell = ET.SubElement(root, "mxCell", attrs)
            if geo:
                x, y, w, h = geo
                ET.SubElement(cell, "mxGeometry", {
                    "x": str(x), "y": str(y), "width": str(w), "height": str(h), "as": "geometry"})
            else:
                g = ET.SubElement(cell, "mxGeometry", {"relative": "1", "as": "geometry"})
                ET.SubElement(g, "mxPoint", {"as": "offset"})
        return model


def save_file(rel_path, pages):
    path = os.path.join(ROOT, rel_path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    mxfile = ET.Element("mxfile", {
        "host": "app.diagrams.net", "modified": "2026-12-16T00:00:00.000Z",
        "agent": "DICS-COMET", "version": "24.0.0",
    })
    for pg in pages:
        d = ET.SubElement(mxfile, "diagram", {"id": esc(pg.name)[:60], "name": pg.name})
        d.append(pg.to_xml())
    tree = ET.ElementTree(mxfile)
    ET.indent(tree, space="  ")
    tree.write(path, encoding="utf-8", xml_declaration=True)
    return path


def title(page, text, sub=""):
    v = text + (("<br>" + sub) if sub else "")
    page.text(v, 40, 16, page.w - 80, 64, size=20)


def legend(page, items, x=None, y=None, w=560):
    """items: list of (kind, label)."""
    if x is None:
        x = page.w - w - 40
    if y is None:
        y = 16
    h = 34 + 24 * len(items)
    page.box("&lt;b&gt;Legend / Chú thích&lt;/b&gt;", x, y, w, h, kind="warn", size=11, align="left",
             extra="verticalAlign=top;")
    for i, (kind, label) in enumerate(items):
        cx = x + 14
        cy = y + 36 + i * 24
        if kind in ("decision",):
            page.rhombus("", cx, cy, 22, 18, kind=kind)
        elif kind == "ellipse":
            page.ellipse("", cx, cy, 18, 18)
        else:
            page.box("", cx, cy + 2, 24, 16, kind=kind)
        page.text(label, cx + 34, cy, w - 48, 22, size=11, bold=False)


def numbered_msgs(msgs):
    """Chuyển list ('1.1', 'text') thành chuỗi có <br>."""
    return "<br/>".join(f"<b>{n}:</b> {t}" for n, t in msgs)
