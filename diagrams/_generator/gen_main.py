# -*- coding: utf-8 -*-
"""Sinh lại toàn bộ 50 file .drawio theo plan.md (master v1.2) + chuẩn mẫu ProjectAss."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_lib import Page, save_file, title, C
from layout import build_cd, build_seq, build_activity, build_state, EDGE, EDGE_DASH, EDGE_ASSOC, EDGE_GEN

OUT = []
def out(rel, pages):
    save_file(rel, pages); OUT.append(rel)

# ---------------------------------------------------------------- helpers
def P(name, kind="control", sub=None, w=None):
    d = {"name": name, "kind": kind}
    if sub: d["sub"] = sub
    if w: d["w"] = w
    return d

def E(name, sub=None):
    d = {"name": name, "kind": "entity"}
    if sub: d["sub"] = sub
    return d

def cd_seq(rel, actor, uc, cd_title, cd_parts, cd_links, alt, state, note,
           seq_parts, seq_msgs, seq_footer, wraps=True, cd_parts2=None, frames=None, acts=None):
    a = {"name": actor, "kind": "actor"}
    parts = [a] + cd_parts
    spec_cd = {
        "page_name": f"{uc} Communication v2 — {cd_title}",
        "title": f"DICS — {uc} Communication Diagram v2: {cd_title}",
        "sub": "PIM — tên trung lập; kiểm quyền phía server (BR-19). Master v1.2.",
        "parts": parts, "parts2": cd_parts2 or [], "links": cd_links,
        "alt": alt, "state": state, "note": note,
    }
    pages = [build_cd(spec_cd)]
    if wraps:
        spec_seq = {
            "page_name": f"{uc} Sequence companion — {cd_title}",
            "title": f"DICS — {uc} Sequence Diagram (companion của {uc}): {cd_title}",
            "sub": "Trình tự thời gian; Communication Diagram vẫn là deliverable bắt buộc (7.b.1).",
            "parts": [a] + seq_parts, "messages": seq_msgs, "footer": seq_footer,
            "frames": frames or [], "acts": acts or [],
        }
        pages.append(build_seq(spec_seq))
    out(rel, pages)

# ================================================================ 00 SystemWide
# ---- UC-01 Use-Case (A boundary + 4 actor xếp chồng + 25 ellipse theo nhóm module)
def gen_uc():
    page = Page("UC-01 Use-Case Diagram", w=1990, h=1620)
    title(page, "DICS — UC-01 Use-Case Diagram (Item 3)",
          "4 actor, 25 use case gắn role THẤP NHẤT — không nhân bản lên role cao hơn (BR-05/06). Generalization: Owner —▷ Editor —▷ Viewer —▷ User.")
    bx, by, bw, bh = 430, 130, 1420, 1380
    page.box("<b>Diagram Interaction and Collaboration System (DICS)</b>", bx, by, bw, bh,
             kind="white", size=15, extra="verticalAlign=top;strokeWidth=2;")
    actors = [("Owner", 1170, "actor"), ("Editor", 790, "actor"), ("Viewer", 420, "actor"), ("User", 120, "actor_base")]
    aids = {}
    for name, y, kind in actors:
        aids[name] = page.actor_stick(f"<b>{name}</b>", 190, y, kind=kind, w=110, h=118)
    for hi, lo in [("Owner", "Editor"), ("Editor", "Viewer"), ("Viewer", "User")]:
        page.edge(aids[hi], aids[lo], "«generalize»", style=EDGE_GEN)
    groups = [
        ("Account & Discovery (UC-01..06)", "actor_base", [
            ("UC-01", "Manage Basic Account & Session*"), ("UC-02", "View Accessible Workspace/List"),
            ("UC-03", "Search Diagrams"), ("UC-04", "Create New Diagram"),
            ("UC-05", "Open Diagram"), ("UC-06", "View Shared Diagram Read-Only")]),
        ("Collaboration (UC-07..11, 13)", "control", [
            ("UC-07", "Follow Real-Time Updates"), ("UC-08", "View Participants, Presence & Cursors"),
            ("UC-09", "Join Collaboration Session"), ("UC-10", "Leave Collaboration Session"),
            ("UC-11", "Reconnect & Resynchronize State"), ("UC-13", "Participate in Real-Time Collaborative Editing")]),
        ("Editing & Storage (UC-12, 14..16)", "entity_diagram", [
            ("UC-12", "Edit Diagram Content"), ("UC-14", "Save Diagram Changes"),
            ("UC-15", "Import Diagram"), ("UC-16", "Export Diagram")]),
        ("Sharing & Version (UC-17..25)", "entity_version", [
            ("UC-17", "Create Version Snapshot"), ("UC-18", "Share — Invite & Grant Access"),
            ("UC-19", "Change or Revoke Access Permissions"), ("UC-20", "Delete Diagram"),
            ("UC-21", "Manage Diagram Settings"), ("UC-22", "Manage Collaboration Sessions & Participant Access"),
            ("UC-23", "View Version History & Details"), ("UC-24", "Compare Two Versions"),
            ("UC-25", "Restore Previous Version")]),
    ]
    actor_of = {"UC-01": "User", "UC-02": "User", "UC-03": "User", "UC-04": "User", "UC-05": "User"}
    for i in range(6, 12):
        actor_of[f"UC-{i:02d}"] = "Viewer"
    actor_of.update({"UC-12": "Editor", "UC-13": "Editor", "UC-14": "Editor", "UC-15": "Editor",
                     "UC-16": "Editor", "UC-17": "Editor", "UC-23": "Editor", "UC-24": "Editor",
                     "UC-18": "Owner", "UC-19": "Owner", "UC-20": "Owner", "UC-21": "Owner",
                     "UC-22": "Owner", "UC-25": "Owner"})
    uy = by + 46
    for gname, _k, ucs in groups:
        page.text(f"<b>{gname}</b>", bx + 24, uy, 600, 24, size=12, bold=False)
        uy += 28
        for uid, uname in ucs:
            w = 520
            x = bx + 40
            st = ("ellipse;whiteSpace=wrap;html=1;fillColor=#ffffff;strokeColor=#000000;"
                  "verticalAlign=middle;fontSize=12;fontFamily=Helvetica;")
            eid = page.vertex(f"{uid} {uname}", x, uy, w, 40, st)
            page.edge(aids[actor_of[uid]], eid, "", style=EDGE)
            uy += 47
        uy += 14
    page.note("*UC-01 là PROPOSAL (DEC-08). Mỗi UC đúng MỘT association → actor thấp nhất được phép; mũi tên generalization rỗng hướng actor chuyên biệt → tổng quát. AutoSave và «tạo version khi restore» là bước system-triggered bên trong UC-14/UC-25, không phải bubble độc lập.",
              40, 1540, 1820, 56, kind="warn", size=11)
    out("00_SystemWide_CrossCutting/DICS-A-UC-01.drawio", [page])

# ---- D2a-01 Context
def gen_context():
    page = Page("D2a-01 Context Diagram", w=1750, h=920)
    title(page, "DICS — D2a-01 Context Diagram (7.a.1)",
          "PIM: external dùng tên trung lập; «Collaboration Sidecar» giữ live document phía server (Master v1.2 §9.1).")
    sysbox = page.box("<b>Diagram Interaction and Collaboration System (DICS)</b>", 470, 120, 900, 620,
                      kind="white", size=15, extra="verticalAlign=top;strokeWidth=2;")
    subs = [("Diagram Editing<br/>Subsystem (M1)", "create / edit content"),
            ("Diagram Storage<br/>Subsystem (M2)", "save / load / search / delete"),
            ("Sharing &amp; Access<br/>Subsystem (M3)", "grant / revoke DiagramAccess, share link"),
            ("Real-Time Collaboration<br/>Subsystem (M4)", "join / leave, presence, sync, reconnect"),
            ("Version Management<br/>Subsystem (M5)", "snapshot / history / compare / restore")]
    sids = []
    for i, (n, _f) in enumerate(subs):
        col, row = i % 3, i // 3
        sids.append(page.box(f"<b>{n}</b>", 500 + col * 300, 210 + row * 190, 270, 130, kind="white", size=13))
    actor = page.actor_stick("<b>User</b><br/>Viewer / Editor / Owner specialize", 120, 300, kind="actor_base", w=130, h=140)
    exts = [("Persistence Store", 1430, 170), ("Collaboration Sidecar", 1430, 360),
            ("File / Object Storage (nếu có)", 1430, 550)]
    eids = []
    for n, x, y in exts:
        eids.append(page.box(f"<b>{n}</b><br/>(external, dashed)", x, y, 280, 80, kind="external", dashed=True, size=12))
    page.edge(actor, sysbox, "uses hệ thống (lowest authorized role)", style=EDGE)
    for i, (_n, flow) in enumerate(subs):
        page.edge(actor, sids[i], flow, style=EDGE_DASH)
    page.edge(sids[1], eids[0], "flush Diagram.content (server-side, 1 writer)", style=EDGE_DASH)
    page.edge(sids[3], eids[1], "live document + Yjs sync / Awareness", style=EDGE_DASH)
    page.edge(sids[4], eids[2], "snapshot/export (ADR-03, Phase C)", style=EDGE_DASH)
    page.note("Cấm tên sản phẩm (MySQL/Socket.IO/…) trên biểu đồ PIM này (Mục 8.6). Chi tiết Spring ↔ sidecar là PSM ở Phase C (§8.2/ADR-02). Không nội dung lớp học ở bất kỳ đâu.",
              40, 790, 1670, 60, kind="warn", size=11)
    out("00_SystemWide_CrossCutting/DICS-B-D2a-01.drawio", [page])

# ---- D2a-03 Entity Class (khái niệm, DEC-10)
def ent_box(page, name, attrs, x, y, w=300, h=190, center=False):
    kind = {"User": "entity_user", "Diagram": "entity_diagram", "DiagramVersion": "entity_version",
            "DiagramSession": "entity_session", "SessionParticipant": "entity_participant",
            "DiagramAccess": "entity_access"}[name]
    fill, stroke = C[kind]
    fc = "#ffffff" if center else "#000000"
    sw = "strokeWidth=3;" if center else ""
    extra = f"fontColor={fc};" if center else ""
    body = "<br/>".join(f"— {a}" for a in attrs)
    lab = f"«entity»<br/><b>{name}</b>" + (" (center)" if center else "") + f"<br/>{body}"
    return page.vertex(lab, x, y, w, h,
                       f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};"
                       f"{sw}align=left;verticalAlign=top;fontSize=12;fontFamily=Helvetica;{extra}")

def gen_entity():
    page = Page("D2a-03 Entity Class Diagram", w=1750, h=1000)
    title(page, "DICS — D2a-03 Entity Class Diagram (7.a.2) — CONCEPTUAL, no FK in boxes (DEC-10)",
          "Đúng 6 entity lõi; Diagram ở trung tâm. FK chỉ nằm ở footnote → ERD-01; ownerId/currentVersionId vẽ nghiêng (ngoại lệ DEC-10).")
    d = ent_box(page, "Diagram", ["diagramId", "<i>ownerId</i> →User", "name", "description", "diagramType",
                                 "content (JSON)", "<i>currentVersionId</i> →DiagramVersion", "createdAt", "updatedAt"], 640, 340, w=340, h=230, center=True)
    u = ent_box(page, "User", ["userId", "fullName", "email", "passwordHash", "createdAt"], 60, 340)
    v = ent_box(page, "DiagramVersion", ["versionId", "versionNumber", "snapshot", "createdBy", "description", "createdAt"], 1260, 150)
    s = ent_box(page, "DiagramSession", ["sessionId", "status", "startedAt", "endedAt"], 1260, 470)
    sp = ent_box(page, "SessionParticipant", ["participantId", "role (snapshot, DEC-09)", "joinedAt", "leftAt", "connectionStatus"], 640, 700, w=340)
    da = ent_box(page, "DiagramAccess", ["accessId", "permission (Viewer/Editor)", "grantedAt"], 60, 700)
    page.text("<b>Diagram (trung tâm)</b>", 640, 300, 340, 24, size=13)
    for a, b, lab, ms, me in [(u, d, "owns", "1", "0..*"), (d, v, "has (versions)", "1", "0..*"),
                              (d, s, "has (sessions)", "1", "0..*"), (s, sp, "contains", "1", "0..*"),
                              (u, sp, "participates-in", "1", "0..*"), (d, da, "grants", "1", "0..*"),
                              (u, da, "receives", "1", "0..*"), (u, v, "creates", "1", "0..*")]:
        page.edge(a, b, f"{lab}\n{ms} — {me}", style=EDGE_ASSOC)
    page.note("«exactly one owner» tại đầu Diagram của owns (BR-01). Owner dùng ownerId, KHÔNG có dòng DiagramAccess thừa (§5.6).<br/>"
              "Association FK (cho ERD-01): Diagram.ownerId→User · Diagram.currentVersionId→DiagramVersion · DiagramVersion.diagramId/createdBy→Diagram/User · DiagramSession.diagramId→Diagram · SessionParticipant.sessionId/userId · DiagramAccess.diagramId/userId.<br/>"
              "Cột v1.2 (chỉ footnote, xem §3.1/§6.1/ERD-01): Diagram{serverSeq,lastFlushedSeq,flushedAt,objectVersion} · DiagramSession{tempSnapshot,…} · DiagramVersion{source∈MANUAL/FINAL_FLUSH/RESTORE}",
              40, 850, 1670, 110, kind="warn", size=11)
    out("00_SystemWide_CrossCutting/DICS-B-D2a-03.drawio", [page])

# ---- D2a-02 Boundary (groups)
def gen_boundary():
    page = Page("D2a-02 External and Boundary", w=1750, h=1050)
    title(page, "DICS — D2a-02 External & Boundary Class Diagram (7.a.1)",
          "Boundary CHỈ hiển thị/nhập liệu; mọi logic nghiệp vụ nằm ở control. «*» = UC-01 PROPOSAL (DEC-08).")
    ext = page.container("«external»", 40, 110, 520, 330, size=14)
    actor = page.actor_stick("<b>User</b><br/>Viewer / Editor / Owner", 90, 180, kind="actor_base", w=140, h=140)
    for i, n in enumerate(["Web Browser Client", "Persistence Store", "Collaboration Sidecar", "File / Object Storage (nếu có)"]):
        page.box(f"<b>{n}</b>", 280, 165 + i * 68, 250, 48, kind="external", dashed=True, size=12)
    bnd = page.container("«boundary» — 13 boundary classes", 600, 110, 1100, 740, size=14)
    bounds = [("LoginSessionPage", "UC-01*"), ("DiagramListWorkspacePage", "UC-02/03"),
              ("DiagramEditorPage", "UC-04/05/06/12/14"), ("DiagramTypeSelectorUI", "UC-04"),
              ("ShareAccessSettingsUI", "UC-18"), ("GrantAccessDialog", "UC-18/19"),
              ("CollaborationSessionUI", "UC-09/10/22"), ("PresencePanelUI", "UC-08"),
              ("ParticipantCursorLayer", "UC-07/08"), ("AutoSaveStatusIndicator", "UC-14"),
              ("VersionHistoryUI", "UC-23"), ("VersionCompareUI", "UC-24"), ("RestoreVersionDialog", "UC-25")]
    for i, (n, uc) in enumerate(bounds):
        col, row = i % 3, i // 3
        page.box(f"<b>{n}</b><br/>[{uc}]", 640 + col * 360, 180 + row * 150, 320, 90, kind="boundary", size=12)
    page.note("<b>ParticipantCursorLayer</b> render remote cursor bằng DOM transform + rAF, NGOÀI React state/SVG (BR-36); cursor là ephemeral: 0 DB query, chỉ commit khi thả chuột. "
              "<b>AutoSaveStatusIndicator</b> phản ánh server-side flush (Clean/Dirty/Flushing/Failed — STD-04), không phản ánh ghi toàn bộ từ client.<br/>"
              "Association: actor →boundary «uses»; boundary →control «invokes» (chiều boundary→control). Ánh xạ UI: UI-04→DiagramEditorPage+ParticipantCursorLayer; UI-05→CollaborationSessionUI+PresencePanelUI; UI-07→VersionHistoryUI+VersionCompareUI+RestoreVersionDialog.",
              40, 890, 1670, 120, kind="warn", size=11)
    out("00_SystemWide_CrossCutting/DICS-B-D2a-02.drawio", [page])

# ---- D2a-04 Control tree
def gen_control_tree():
    page = Page("D2a-04 Control Hierarchy Tree", w=1900, h=1100)
    title(page, "DICS — D2a-04 Control Classes Hierarchy Tree (7.a.3)",
          "Canonical catalogue duy nhất (§6.3). * = state-dependent → STD. Tên bị bãi bỏ (bị cấm): AccessController, CollaborationController, SynchronizationController, VersionController, AutoSaveController.")
    root = page.box("<b>DICS Control Layer</b><br/>«control» (root)", 760, 110, 380, 70, kind="actor_base", size=13, extra="strokeWidth=2;")
    mods = [
        ("M1 Editing", "entity_diagram", [("DiagramEditorController", "", False), ("CanvasController", "field-set ops; MOVE chỉ x,y", False),
                                          ("DiagramTypeRegistry", "typeId→shapes/rules", False), ("DiagramObjectController", "", False)]),
        ("M2 Storage", "entity_access", [("DiagramStorageService", "save/load/search/delete", False), ("PersistenceGateway", "PIM: Persistence Store", False)]),
        ("M3 Sharing/Access", "entity_version", [("AccessService", "share/grant/revoke; evict khi revoke", False),
                                                 ("PermissionChecker", "resolveEffectiveRole (BR-19)", False), ("DiagramAccessController", "", False)]),
        ("M4 Collaboration", "entity_session", [("CollaborationService*", "grace 2 phút (DEC-06)", True),
                                                ("SessionParticipantService*", "", True),
                                                ("SynchronizationService*", "lock→serverSeq→broadcast", True),
                                                ("PresenceService", "ephemeral Awareness", False)]),
        ("M5 Version", "entity_participant", [("VersionService*", "4 đường DEC-07", True),
                                              ("AutoSaveService*", "delegate server-side flush", True)]),
        ("Cắt ngang", "external", [("AuthenticationController", "UC-01*", False), ("DiagramControllerFacade", "luôn qua PermissionChecker", False)]),
    ]
    for ci, (mname, kind, leaves) in enumerate(mods):
        col = ci % 3
        row = ci // 3
        mx = 60 + col * 620
        my = 260 + row * 380
        mid = page.box(f"<b>{mname}</b><br/>«control»", mx, my, 260, 56, kind=kind, size=13)
        page.edge(root, mid, "", style=EDGE_ASSOC)
        for li, (ln, sub, _s) in enumerate(leaves):
            ly = my + 84 + li * 72
            lab = f"<b>{ln}</b>" + (f"<br/>({sub})" if sub else "")
            lid = page.box(lab, mx + 20, ly, 540, 58, kind="control", size=11)
            page.edge(mid, lid, "", style=EDGE_ASSOC)
    page.note("AutoSaveService (canonical Phase B) delegate TOÀN BỘ việc ghi xuống server-side flush single-writer; không tồn tại writer thứ hai ghi Diagram.content/tempSnapshot (BR-20/24). Tên runtime Phase C chỉ xuất hiện tại §8.2/DCD-01.",
              40, 1000, 1820, 60, kind="warn", size=11)
    out("00_SystemWide_CrossCutting/DICS-B-D2a-04.drawio", [page])

# ================================================================ CD + SEQ từng UC
BM01 = "BM01_UserAccess_Discovery"
BM02 = "BM02_DiagramCreation_Editing_Storage"
BM03 = "BM03_DiagramSharing_AccessManagement"
BM04 = "BM04_RealtimeCollaboration_SessionManagement"
BM05 = "BM05_DiagramVersion_LifecycleManagement"
SW = "00_SystemWide_CrossCutting"

def gen_cd02():
    cd_seq(f"{BM01}/DICS-B-CD-02.drawio", "User", "CD-02", "List & Search Diagrams (UC-02/03)",
        [P("DiagramListWorkspacePage", "boundary"), P("DiagramControllerFacade", "control"), P("PermissionChecker", "control"),
         P("DiagramStorageService", "control"), E("Diagram"), P("PersistenceGateway", "external", "«external»")],
        [("User", "DiagramListWorkspacePage", "1: openWorkspace()", EDGE),
         ("DiagramListWorkspacePage", "DiagramControllerFacade", "1.1: listAccessible()", EDGE),
         ("DiagramControllerFacade", "PermissionChecker", "1.1.1: resolveOwnedAndGranted(user)", EDGE),
         ("PermissionChecker", "DiagramStorageService", "1.1.2: phạm vi owned+granted (DEC-05)", EDGE_DASH),
         ("DiagramStorageService", "Diagram", "1.1.3: queryByOwner(user) ∪ queryByAccess(user)", EDGE),
         ("Diagram", "DiagramListWorkspacePage", "1.2: list + badge role từng diagram →", EDGE_DASH)],
        "alt [không có quyền sở hữu/grant]: danh sách rỗng — KHÔNG tồn tại kết quả public (DEC-05).\nalt [search rỗng]: hiển thị trạng thái rỗng, không lỗi.",
        "— (không đổi trạng thái)",
        "Phạm vi discoverable = owned + granted (DEC-05).",
        [P("DiagramListWorkspacePage", "boundary"), P("DiagramControllerFacade", "control"), P("PermissionChecker", "control"),
         P("DiagramStorageService", "control"), E("Diagram")],
        [(0, 1, "openWorkspace()"), (1, 2, "listAccessible()"), (2, 3, "resolveOwnedAndGranted(user)"),
         (3, 4, "query owned ∪ granted"), (4, 0, "list + badge role", True)],
        "SEQ-02: không có đường public access ở v1 (DEC-05).")

def gen_cd20():
    cd_seq(f"{BM01}/DICS-B-CD-20.drawio", "User", "CD-20", "Basic Account & Application Session (UC-01)",
        [P("LoginSessionPage", "boundary"), P("AuthenticationController", "control"), E("User")],
        [("User", "LoginSessionPage", "1: submitCredentials(email, password)", EDGE),
         ("LoginSessionPage", "AuthenticationController", "1.1: login(email, passwordHash)", EDGE),
         ("AuthenticationController", "User", "1.1.1: findByEmail + verify passwordHash", EDGE),
         ("User", "LoginSessionPage", "1.2: session token →", EDGE_DASH)],
        "alt [đăng nhập sai]: từ chối, không tạo session. Không OAuth/social trong phạm vi (DEC-08: UC-01 là PROPOSAL).",
        "—", "",
        [P("LoginSessionPage", "boundary"), P("AuthenticationController", "control"), E("User")],
        [(0, 1, "submitCredentials(email, password)"), (1, 2, "findByEmail + verify"),
         (2, 1, "matched user", True), (1, 0, "session token / error", True)],
        "SEQ-20: nhánh lỗi trả error tường minh.")

def gen_cd03():
    cd_seq(f"{BM01}/DICS-B-CD-03.drawio", "User", "CD-03", "Open Diagram & View Read-Only (UC-05/06)",
        [P("DiagramEditorPage", "boundary"), P("DiagramControllerFacade", "control"), P("PermissionChecker", "control"),
         P("DiagramAccess", "entity"), E("Diagram"), P("PersistenceGateway", "external", "«external»")],
        [("User", "DiagramEditorPage", "1: openDiagram(diagramId)", EDGE),
         ("DiagramEditorPage", "DiagramControllerFacade", "1.1: open(diagramId)", EDGE),
         ("DiagramControllerFacade", "PermissionChecker", "1.1.1: assertCanOpen(user, diagram) [BR-04/19]", EDGE),
         ("PermissionChecker", "DiagramAccess", "1.1.2: effectiveRole = Owner/Editor/Viewer?", EDGE_DASH),
         ("DiagramControllerFacade", "Diagram", "1.1.3: cold-load content + overlay tempSnapshot iff lastSnapshotSeq&gt;lastFlushedSeq", EDGE),
         ("Diagram", "DiagramEditorPage", "1.2: content (flushed) + seed serverSeq →", EDGE_DASH)],
        "alt [không quyền]: server từ chối (BR-04) — không chỉ ẩn UI.",
        "STD-03: seed serverSeq từ Diagram.serverSeq khi tạo live document (tại join CD-07). Chưa join (UC-05/06) KHÔNG tạo live document.",
        "UC-06 (Viewer): read-only nhưng vẫn bị chặn sửa phía server.",
        [P("DiagramEditorPage", "boundary"), P("DiagramControllerFacade", "control"), P("PermissionChecker", "control"), E("Diagram")],
        [(0, 1, "openDiagram(diagramId)"), (1, 2, "assertCanOpen [BR-19]"), (2, 3, "effectiveRole?"),
         (3, 1, "role + content + overlay tempSnapshot nếu newer (cold-load)", True), (1, 0, "render (read-only nếu Viewer)", True)],
        "SEQ-03: DISPLAY = flushed content ∪ temp snapshot mới hơn; seed serverSeq từ Diagram.serverSeq.")

def gen_cd01():
    cd_seq(f"{BM02}/DICS-B-CD-01.drawio", "User", "CD-01", "Create Diagram (UC-04)",
        [P("DiagramTypeSelectorUI", "boundary"), P("DiagramEditorController", "control"), P("DiagramTypeRegistry", "control"),
         P("DiagramStorageService", "control"), E("Diagram")],
        [("User", "DiagramTypeSelectorUI", "1: chọn diagramType + name/description", EDGE),
         ("DiagramTypeSelectorUI", "DiagramEditorController", "1.1: create(typeId, name, description)", EDGE),
         ("DiagramEditorController", "DiagramTypeRegistry", "1.1.1: getType(typeId) — extensible, không hardcode", EDGE),
         ("DiagramEditorController", "DiagramStorageService", "1.1.2: createDiagram(ownerId=creator) [BR-01]", EDGE),
         ("DiagramStorageService", "Diagram", "1.1.3: persist Diagram(currentVersionId=null)", EDGE)],
        "alt [typeId không hợp lệ]: Registry từ chối, chưa tạo Diagram.",
        "—", "Người tạo thành Owner (ownerId, không tạo dòng DiagramAccess cho Owner).",
        [P("DiagramTypeSelectorUI", "boundary"), P("DiagramEditorController", "control"), P("DiagramTypeRegistry", "control"),
         P("DiagramStorageService", "control"), E("Diagram")],
        [(0, 1, "submit(typeId, name, description)"), (1, 2, "getType(typeId)"), (2, 1, "type schema/rules", True),
         (1, 3, "createDiagram(ownerId=creator)"), (3, 4, "persist Diagram")],
        "SEQ-01: thêm type mới = đăng ký Registry (NFR-08), không sửa Editor.")

def gen_cd04():
    cd_seq(f"{BM02}/DICS-B-CD-04.drawio", "Editor", "CD-04", "Edit Diagram Content (UC-12)",
        [P("DiagramEditorPage", "boundary"), P("CanvasController", "control"), P("DiagramObjectController", "control"),
         P("PermissionChecker", "control"), P("SynchronizationService", "control"), E("Diagram")],
        [("Editor", "DiagramEditorPage", "1: thao tác object (add/move/resize/rotate/connect/style)", EDGE),
         ("DiagramEditorPage", "CanvasController", "1.1: applyLocal(op) — field-set: MOVE chỉ {x,y}", EDGE),
         ("CanvasController", "PermissionChecker", "1.1.1: canEdit(diagramId) [BR-08/19]", EDGE_DASH),
         ("PermissionChecker", "SynchronizationService", "1.1.2: delegate đường durable của CD-08 (khi session ACTIVE)", EDGE),
         ("SynchronizationService", "Diagram", "1.1.3: áp vào live document (serverSeq) → dirty flush @Version", EDGE),
         ("DiagramEditorPage", "CanvasController", "1.2: undo/redo = inverse transaction của chính client (seq mới)", EDGE_DASH)],
        "alt [Viewer tới được op]: canEdit=false → server từ chối (BR-08/09), không cấp serverSeq.\nalt [op từ xa chạm object đang kéo]: rebase drag-origin; object bị xóa từ xa → hủy kéo, không hồi sinh (BR-26).",
        "STD-03 (merge/rebase), STD-04 (Dirty → flush).",
        "Client KHÔNG ghi toàn bộ content; ghi bền qua server-side flush single-writer (BR-20/24).",
        [P("DiagramEditorPage", "boundary"), P("CanvasController", "control"), P("PermissionChecker", "control"),
         P("SynchronizationService", "control"), E("Diagram")],
        [(0, 1, "drag/edit → local field-set (MOVE chỉ {x,y})"), (1, 2, "canEdit()?"),
         (2, 3, "delegate CD-08 (lock→apply→serverSeq→broadcast)"), (3, 4, "áp live document; dirty → flush debounce"),
         (4, 0, "ack serverSeq; remote merge theo field", True)],
        "SEQ-04: undo = inverse transaction (transaction mới, serverSeq mới) — không snapshot cả mảng.")

def gen_cd17():
    cd_seq(f"{BM02}/DICS-B-CD-17.drawio", "Editor", "CD-17", "Import Diagram (UC-15)",
        [P("DiagramEditorPage", "boundary"), P("DiagramEditorController", "control"), P("DiagramTypeRegistry", "control"),
         P("SynchronizationService", "control"), E("Diagram")],
        [("Editor", "DiagramEditorPage", "1: importFile(content)", EDGE),
         ("DiagramEditorPage", "DiagramEditorController", "1.1: importDiagram(file)", EDGE),
         ("DiagramEditorController", "DiagramTypeRegistry", "1.1.1: validateAgainstRules(schema, type)", EDGE),
         ("DiagramEditorController", "SynchronizationService", "1.1.2: checkpoint toàn bộ kèm expectedVersion+expectedServerSeq", EDGE),
         ("SynchronizationService", "Diagram", "1.1.3: ghi qua đường flush có khóa — lệch → 409 [BR-24]", EDGE)],
        "alt [file sai schema/rule]: từ chối có thông báo.\nalt [expectedVersion/expectedServerSeq lệch (stale writer)]: 409 Conflict, không ghi đè.",
        "STD-04 Dirty→Flushing.",
        "Khi session ACTIVE: import phải qua cùng lock/seq — không có đường ghi thẳng Diagram.content.",
        [P("DiagramEditorPage", "boundary"), P("DiagramEditorController", "control"), P("DiagramTypeRegistry", "control"),
         P("SynchronizationService", "control"), E("Diagram")],
        [(0, 1, "importFile(content)"), (1, 2, "validateAgainstRules()"), (2, 1, "valid / invalid", True),
         (1, 3, "checkpoint(expectedVersion, expectedServerSeq)"), (3, 4, "flush có khóa hoặc 409 [BR-24]")],
        "SEQ-17: stale whole-document writer bị 409 (BR-24).")

def gen_cd18():
    cd_seq(f"{BM02}/DICS-B-CD-18.drawio", "Editor", "CD-18", "Export Diagram (UC-16)",
        [P("DiagramEditorPage", "boundary"), P("DiagramStorageService", "control"), P("PermissionChecker", "control"), E("Diagram")],
        [("Editor", "DiagramEditorPage", "1: export(format)", EDGE),
         ("DiagramEditorPage", "DiagramStorageService", "1.1: exportDiagram(diagramId, format)", EDGE),
         ("DiagramStorageService", "PermissionChecker", "1.1.1: canExport()? (mặc định Editor+)", EDGE_DASH),
         ("DiagramStorageService", "Diagram", "1.1.2: serialize flushed content (JSON; ảnh = PROPOSAL DEC-08)", EDGE)],
        "alt [Viewer export]: bị chặn theo DEC-08 (mặc định Editor+).",
        "—", "Export đọc nội dung ĐÃ FLUSH (Diagram.content), không đọc RAM live document trực tiếp.",
        [P("DiagramEditorPage", "boundary"), P("DiagramStorageService", "control"), P("PermissionChecker", "control"), E("Diagram")],
        [(0, 1, "exportDiagram(format)"), (1, 2, "canExport()?"), (2, 3, "serialize flushed content"), (3, 0, "file tải xuống", True)],
        "SEQ-18: định dạng hình ảnh là PROPOSAL (DEC-08).")

def gen_cd05():
    cd_seq(f"{BM03}/DICS-B-CD-05.drawio", "Owner", "CD-05", "Share, Grant & Redeem Share Link (UC-18)",
        [P("ShareAccessSettingsUI", "boundary"), P("GrantAccessDialog", "boundary"), P("AccessService", "control"),
         P("PermissionChecker", "control"), E("DiagramAccess"), P("User", "actor", "redeem link")],
        [("Owner", "ShareAccessSettingsUI", "1: invite / grantAccess(permission)", EDGE),
         ("ShareAccessSettingsUI", "GrantAccessDialog", "1.1: submit(user, Viewer|Editor)", EDGE),
         ("GrantAccessDialog", "AccessService", "1.1.1: grantAccess(diagramId, user, permission)", EDGE),
         ("AccessService", "PermissionChecker", "1.1.2: isOwner(user)? + resolveEffectiveRole", EDGE_DASH),
         ("AccessService", "DiagramAccess", "1.1.3: persist DiagramAccess (UNIQUE diagramId,userId)", EDGE),
         ("User", "AccessService", "1.2: redeemShareLink(token) — bắt buộc đăng nhập [DEC-04]", EDGE_DASH)],
        "alt [non-Owner gọi]: từ chối server-side.\nalt [link hết hạn/thu hồi/chưa đăng nhập]: redemption bị từ chối — không bao giờ cấp ẩn danh (BR-04).",
        "STD-02 (khi có participant bị ảnh hưởng bởi đổi quyền).", "",
        [P("GrantAccessDialog", "boundary"), P("AccessService", "control"), P("PermissionChecker", "control"), E("DiagramAccess")],
        [(0, 1, "grantAccess(diagramId, user, permission)"), (1, 2, "isOwner? resolveEffectiveRole()"),
         (2, 1, "authorized", True), (1, 3, "persist DiagramAccess"), (3, 1, "granted", True),
         (1, 0, "share link token (DEC-04) — redeem cần đăng nhập", True)],
        "SEQ-05: redeem link tạo đúng DiagramAccess như invite trực tiếp.")

def gen_cd06():
    cd_seq(f"{BM03}/DICS-B-CD-06.drawio", "Owner", "CD-06", "Change / Revoke Access (UC-19)",
        [P("GrantAccessDialog", "boundary"), P("AccessService", "control"), P("PermissionChecker", "control"),
         E("DiagramAccess"), P("CollaborationService", "control")],
        [("Owner", "GrantAccessDialog", "1: changePermission / revokeAccess(user)", EDGE),
         ("GrantAccessDialog", "AccessService", "1.1: changePermission(diagramId, user, newRole)", EDGE),
         ("AccessService", "PermissionChecker", "1.1.1: isOwner? + resolve", EDGE_DASH),
         ("AccessService", "DiagramAccess", "1.1.2: cập nhật/xóa DiagramAccess", EDGE),
         ("AccessService", "CollaborationService", "1.1.3: evict membership RAM cache + force-disconnect [BR-33]", EDGE),
         ("CollaborationService", "GrantAccessDialog", "1.2: participant bị hạ quyền bị buộc rời; giữ lịch sử →", EDGE_DASH)],
        "alt [participant không online]: chỉ cập nhật DiagramAccess, không có gì để evict.",
        "STD-02 forced-disconnect (Connected/Disconnected → Left).",
        "Revoke không xóa lịch sử SessionParticipant (DEC-09).",
        [P("GrantAccessDialog", "boundary"), P("AccessService", "control"), P("CollaborationService", "control"), E("DiagramAccess")],
        [(0, 1, "changePermission/revokeAccess"), (1, 3, "cập nhật DiagramAccess"),
         (1, 2, "evictMembership + forceDisconnect [BR-33]"), (2, 0, "participant bị buộc rời (nếu online)", True)],
        "SEQ-06: evict có hiệu lực ngay theo thời điểm evict, không chờ TTL.")

def gen_cd07():
    cd_seq(f"{BM04}/DICS-B-CD-07.drawio", "Viewer", "CD-07", "Join Collaboration Session (UC-09/08)",
        [P("CollaborationSessionUI", "boundary"), P("CollaborationService", "control"), P("PermissionChecker", "control"),
         E("DiagramSession"), P("SessionParticipantService", "control"), P("SynchronizationService", "control")],
        [("Viewer", "CollaborationSessionUI", "1: joinSession(diagramId)", EDGE),
         ("CollaborationSessionUI", "CollaborationService", "1.1: join(diagramId)", EDGE),
         ("CollaborationService", "PermissionChecker", "1.1.1: assertCanOpen + resolveEffectiveRole", EDGE_DASH),
         ("CollaborationService", "DiagramSession", "1.1.2: tái dùng session ACTIVE duy nhất — KỂ CẢ grace (DEC-06)", EDGE),
         ("DiagramSession", "SessionParticipantService", "1.1.3: tạo SessionParticipant(joinedAt, role snapshot DEC-09)", EDGE),
         ("SessionParticipantService", "SynchronizationService", "1.1.4: JOIN{clientId,lastSeq} → membership cache → REPLAY|RESYNC", EDGE)],
        "alt [không có quyền với diagram riêng (BR-04)]: từ chối.\nalt [race tạo session ACTIVE thứ hai]: generated activeDiagramId UNIQUE → duplicate-key → tái dùng session hiện có.",
        "STD-01 Created→Active (hoặc GraceWaiting→Active khi rejoin); STD-02 Joined→Connected sau handshake.",
        "Live document chỉ tạo/tái dùng tại đây (join kích hoạt session).",
        [P("CollaborationSessionUI", "boundary"), P("CollaborationService", "control"), P("PermissionChecker", "control"),
         E("DiagramSession"), P("SessionParticipantService", "control"), P("SynchronizationService", "control")],
        [(0, 1, "joinSession(diagramId)"), (1, 2, "assertCanOpen; resolveEffectiveRole"),
         (1, 3, "getOrCreateActiveSession — kể cả grace (DEC-06)"), (3, 4, "create SessionParticipant(joinedAt, role)"),
         (4, 5, "JOIN{clientId,lastSeq} → cache→ REPLAY|RESYNC"), (5, 0, "state + presence (sau handshake)", True)],
        "SEQ-07: chưa gửi op mới trước khi handshake xong (BR-30).")

def gen_cd08():
    parts_cd = [P("DiagramEditorPage", "boundary", "local"), P("CanvasController", "control"),
                P("SynchronizationService", "control", "«control»"), P("PermissionChecker", "control", "authz callback/cache"),
                P("CollaborationSidecar", "channel", "«external» Yjs"), P("PresenceService", "control")]
    parts2 = [P("DiagramEditorPage", "boundary", "remote peers")]
    links = [("Editor", "DiagramEditorPage", "1: field-set op (local apply ngay)", EDGE),
             ("DiagramEditorPage", "CanvasController", "1.1: sendOp(MOVE:{objectId,x,y} | PATCH field | CREATE)", EDGE),
             ("CanvasController", "SynchronizationService", "1.1.1: submitTransaction(op)", EDGE),
             ("SynchronizationService", "PermissionChecker", "1.1.2: authz callback — 1 lần/cache [BR-33]", EDGE_DASH),
             ("SynchronizationService", "CollaborationSidecar", "1.1.3: per-diagram lock → apply Y.Doc → assign serverSeq → ring-buffer → broadcast TRƯỚC nhả lock", EDGE),
             ("CollaborationSidecar", "DiagramEditorPage", "1.2: broadcast{serverSeq, clientId} cho participant đủ quyền →", EDGE_DASH),
             ("SynchronizationService", "PresenceService", "1.3: drag ghost ephemeral (30–60/s) — KHÔNG seq/DB", EDGE_DASH)]
    seq_parts = [P("DiagramEditorPage", "boundary", "local"), P("CanvasController", "control"),
                 P("SynchronizationService", "control"), P("PermissionChecker", "control", "authz callback"),
                 P("CollaborationSidecar", "channel", "«external» Yjs"), P("DiagramEditorPage", "boundary", "remote")]
    seq_msgs = [(0, 1, "edit local (field-set, MOVE chỉ {x,y})"),
                (1, 2, "submitTransaction(op)"),
                (2, 3, "authorizeOnce / cache check [BR-33]"),
                (3, 2, "allowed (cached)", True),
                (2, 4, "lock(diagramId) → apply Y.Doc → assign serverSeq → ring-buffer"),
                (4, 5, "broadcast{serverSeq,clientId} NGAY trong lock [BR-21/22]"),
                (5, 2, "ordered-buffer: seq=last+1? gap → REQUEST_REPLAY", True),
                (2, 4, "release lock; FlushScheduler debounce flush (async, ngoài lock)")]
    cd_seq(f"{BM04}/DICS-B-CD-08.drawio", "Editor", "CD-08", "Realtime Collaborative Editing & Sync (UC-13)",
        parts_cd, links,
        "alt [Viewer op / bị thu hồi]: authz fail → KHÔNG cấp serverSeq, KHÔNG broadcast, không đốt số (BR-22).\nalt [hai Editor cùng field]: Yjs merge theo field; serverSeq chỉ cho tổng thứ tự (BR-26).\nalt [object đang bị kéo bị op từ xa chạm]: rebase drag-origin; bị xóa → hủy kéo, không hồi sinh.",
        "STD-03 Synchronized→Syncing→Synchronized; STD-04 Clean→Dirty.",
        "afterCommit chỉ dành cho thông báo flush DB — KHÔNG dùng cho broadcast op. Diagram khác chạy song song (lock theo diagramId).",
        seq_parts, seq_msgs,
        "SEQ-08: chuỗi canonical authz→lock→apply Y.Doc→assign serverSeq→ring-buffer→broadcast-in-lock. NFR-02 đo p95 <500ms (Master §11.3).",
        cd_parts2=parts2,
        frames=[("alt [authz fail]", 430, 560)],
        acts=[(2, 340, 760), (4, 420, 700)])

def gen_cd09():
    parts_cd = [P("PresencePanelUI", "boundary"), P("ParticipantCursorLayer", "boundary", "DOM overlay, ngoài React/SVG"),
                P("PresenceService", "control"), P("CollaborationSidecar", "channel", "Awareness")]
    links = [("Viewer", "PresencePanelUI", "1: xem danh sách online (nguồn duy nhất = Awareness)", EDGE),
             ("ParticipantCursorLayer", "PresenceService", "1.1: cursor{userId,clientId,x,y,ts} qua rAF coalesce", EDGE_DASH),
             ("PresenceService", "CollaborationSidecar", "1.1.1: ephemeral (không seq/DB/replay) — drop: latest-wins", EDGE_DASH),
             ("CollaborationSidecar", "ParticipantCursorLayer", "1.2: drag ghost/objectId (remote vẽ ghost, không ghi Y.Doc) →", EDGE_DASH)]
    seq_parts = [P("ParticipantCursorLayer", "boundary", "local"), P("PresenceService", "control"),
                 P("CollaborationSidecar", "channel", "Awareness"), P("ParticipantCursorLayer", "boundary", "remote")]
    seq_msgs = [(0, 1, "pointermove → CursorStore (rAF)"),
                (1, 2, "cursor ephemeral 30–60/s (coalesce)"),
                (2, 3, "relay ghost (latest-wins, rớt gói OK)"),
                (0, 1, "dragging → streamDragGhost{objectId,x,y}"),
                (3, 0, "render overlay DOM transform (ngoài React/SVG) [BR-36]", True),
                (0, 1, "drop → duy nhất 1 transaction bền {x,y} (CD-08)")]
    cd_seq(f"{BM04}/DICS-B-CD-09.drawio", "Viewer", "CD-09", "Presence & Remote Cursor (UC-08/07)",
        parts_cd, links,
        "alt [participant rời]: cursor/presence bị gỡ, lịch sử giữ; cursor stale &gt;4s tự biến mất.\nalt [nghẽn kênh]: ephemeral bị drop/coalesce trước — kênh bền (sync) được ưu tiên.",
        "STD-02 (presence đổi theo Joined/Connected/Left — KHÔNG theo cursor).",
        "Handler cursor: 0 DB query. DB write chỉ ở session-events (join/leave/reconnect). Membership RAM cache là authz truth; Awareness là online-list truth (BR-34).",
        seq_parts, seq_msgs,
        "SEQ-09: ephemeral Awareness — không DB/serverSeq/flush/replay (BR-31).")

def gen_cd10():
    cd_seq(f"{BM04}/DICS-B-CD-10.drawio", "Viewer", "CD-10", "Leave Collaboration Session (UC-10)",
        [P("CollaborationSessionUI", "boundary"), P("CollaborationService", "control"),
         P("SessionParticipantService", "control"), E("SessionParticipant"), E("DiagramSession")],
        [("Viewer", "CollaborationSessionUI", "1: leaveSession()", EDGE),
         ("CollaborationSessionUI", "CollaborationService", "1.1: leave()", EDGE),
         ("CollaborationService", "SessionParticipantService", "1.1.1: markLeft(participantId)", EDGE),
         ("SessionParticipantService", "SessionParticipant", "1.1.2: ghi leftAt, connectionStatus=Left", EDGE),
         ("CollaborationService", "DiagramSession", "1.1.3: cập nhật lastActiveAt; last leave → BẮT ĐẦU grace 2 phút (vẫn ACTIVE)", EDGE)],
        "alt [leave hai lần]: idempotent/no-op.\nalt [rejoin trong grace]: hủy đóng phiên, dùng lại session + live document (CD-07).",
        "STD-02 →Left; STD-01 Active→GraceWaiting (KHÔNG Ended).",
        "Không đụng DiagramAccess (BR-15).",
        [P("CollaborationSessionUI", "boundary"), P("CollaborationService", "control"),
         P("SessionParticipantService", "control"), E("SessionParticipant"), E("DiagramSession")],
        [(0, 1, "leaveSession()"), (1, 2, "markLeft()"), (2, 3, "leftAt ghi; giữ lịch sử"),
         (1, 4, "lastActiveAt=now; nếu 0 participant → grace 2 phút"), (4, 0, "session vẫn ACTIVE (GraceWaiting substate)", True)],
        "SEQ-10: participant cuối rời ≠ kết thúc session — Ended chỉ qua grace/final flush (STD-01).")

def gen_cd11():
    cd_seq(f"{BM04}/DICS-B-CD-11.drawio", "Viewer", "CD-11", "Reconnect & State Resynchronization (UC-11)",
        [P("CollaborationSessionUI", "boundary"), P("SynchronizationService", "control"),
         P("SessionParticipantService", "control"), E("Diagram")],
        [("Viewer", "CollaborationSessionUI", "1: reconnect()", EDGE),
         ("CollaborationSessionUI", "SynchronizationService", "1.1: JOIN{clientId,lastSeq} (auto-reconnect + backoff)", EDGE),
         ("SynchronizationService", "SessionParticipantService", "1.1.1: Connected + lastActiveAt", EDGE_DASH),
         ("SynchronizationService", "Diagram", "1.1.2: REPLAY{lastSeq+1..} nếu còn trong ring-buffer, ngược lại RESYNC_FULL_STATE", EDGE),
         ("Diagram", "CollaborationSessionUI", "1.2: áp theo thứ tự serverSeq →", EDGE_DASH)],
        "alt [gap giữa phiên]: REQUEST_REPLAY (STD-03 Buffering→GapDetected→Replaying).\nalt [grace hết/session Ended/live doc evicted]: join lại theo DEC-06 (session mới + cold-load overlay CD-03).",
        "STD-02 Disconnected→Connected; STD-03 →Replaying|Resyncing→Synchronized.",
        "Transaction local xếp hàng chỉ gửi SAU handshake xong (BR-30).",
        [P("CollaborationSessionUI", "boundary"), P("SynchronizationService", "control"),
         P("SessionParticipantService", "control"), E("Diagram")],
        [(0, 1, "JOIN{clientId,lastSeq} (auto-reconnect, backoff)"), (1, 2, "mark Connected"),
         (1, 3, "lastSeq còn ring-buffer bound?"), (3, 1, "REPLAY tăng dần HOẶC RESYNC_FULL_STATE", True),
         (1, 0, "resync xong → gửi lại op xếp hàng offline", True)],
        "SEQ-11: ngưỡng REPLAY vs RESYNC = ring-buffer retention (PROPOSAL ADR-01: vd 1000 op/10 phút).")

def gen_cd21():
    cd_seq(f"{BM04}/DICS-B-CD-21.drawio", "Viewer", "CD-21", "Follow Real-Time Updates — Viewer (UC-07)",
        [P("DiagramEditorPage", "boundary", "read-only"), P("SynchronizationService", "control"),
         P("PresenceService", "control"), P("CollaborationSidecar", "channel", "Awareness")],
        [("Viewer", "DiagramEditorPage", "1: mở diagram read-only (đã join theo CD-07)", EDGE),
         ("SynchronizationService", "DiagramEditorPage", "1.1: durable stream broadcast CD-08 → áp theo serverSeq (ordered-buffer)", EDGE),
         ("CollaborationSidecar", "DiagramEditorPage", "1.2: cursor/ghost ephemeral Awareness (latest-wins) →", EDGE_DASH),
         ("PresenceService", "DiagramEditorPage", "1.3: presence list từ Awareness →", EDGE_DASH)],
        "alt [gap seq]: REQUEST_REPLAY như CD-08.\nalt [Viewer gửi op sửa]: chặn phía server (BR-08/09/19) — không có uplink sửa cho Viewer.",
        "STD-03 (receiver).",
        "Chuỗi durable CHỈ qua SynchronizationService; cursor đi kênh ephemeral riêng (BR-34).",
        [P("DiagramEditorPage", "boundary", "read-only"), P("SynchronizationService", "control")],
        [(1, 0, "broadcast{serverSeq, op} (CD-08)"), (0, 0, "seq=last+1? áp : buffer+REQUEST_REPLAY"),
         (0, 1, "REQUEST_REPLAY{lastSeq} nếu gap", True)],
        "SEQ-21: Viewer không có uplink sửa; mọi sửa bị chặn server-side.",
        wraps=False)

def gen_cd12():
    parts_cd = [P("AutoSaveStatusIndicator", "boundary"), P("AutoSaveService", "control", "delegate flush"),
                P("VersionService", "control"), P("FlushScheduler", "runtime", "«runtime» Phase C"),
                E("Diagram"), E("DiagramSession")]
    parts2 = [P("SessionGraceSweeper", "runtime", "«runtime» Phase C")]
    links = [("Editor", "AutoSaveStatusIndicator", "1: sửa nội dung (UC-14)", EDGE),
             ("AutoSaveStatusIndicator", "AutoSaveService", "1.1: trạng thái flush (Clean/Dirty/Flushing)", EDGE_DASH),
             ("AutoSaveService", "FlushScheduler", "1.1.1: delegate server-side flush single-writer [BR-20]", EDGE),
             ("FlushScheduler", "Diagram", "1.1.2 (A): dirty flush debounce 250–1000ms @Version+retry → Diagram.content", EDGE),
             ("FlushScheduler", "DiagramSession", "1.1.3 (B): temp snapshot 5s → cột tempSnapshot", EDGE),
             ("SessionGraceSweeper", "VersionService", "1.2 (C): grace hết → FINAL_FLUSH tối đa 1 [DEC-07(iv)]", EDGE_DASH),
             ("VersionService", "Diagram", "1.3 (D): snapshot thủ công/policy source=MANUAL → currentVersionId", EDGE)]
    seq_parts = [P("AutoSaveService", "control", "canonical Phase B"), P("FlushScheduler", "runtime", "single writer"),
                 E("Diagram"), E("DiagramSession"), P("VersionService", "control")]
    seq_msgs = [(0, 1, "notifyDirty(serverSeq mới nhất)"),
                (1, 2, "(A) sau debounce 250–1000ms: ghi Diagram.content @Version+bounded retry"),
                (1, 3, "(B) mỗi 5s nếu due: ghi tempSnapshot + lastSnapshotSeq (kể cả từ Clean)"),
                (1, 0, "flush ack → UI Clean (không version)", True),
                (4, 1, "(C) grace hết: runFinalFlush()"),
                (1, 2, "changed? (serverSeq ≠ mốc đầu phiên) → tạo FINAL_FLUSH tối đa 1 + xóa temp → Ended"),
                (4, 2, "(D) snapshot thủ công/policy source=MANUAL → DiagramVersion")]
    cd_seq(f"{BM05}/DICS-B-CD-12.drawio", "Editor", "CD-12", "AutoSave & Snapshot — 3 lớp flush (UC-14/17)",
        parts_cd, links,
        "alt [flush lỗi/hết retry @Version]: STD-04 Failed, giữ dirty trên RAM, retry giới hạn — KHÔNG rollback op đã broadcast.\n"
        "alt [FINAL_FLUSH khi không đổi nội dung]: bỏ qua, không tạo version rỗng; trùng sweeper → finalFlushSessionId UNIQUE chặn.\n"
        "alt [Editor snapshot khi policy tắt]: từ chối (DEC-03).",
        "STD-04 (Clean/Dirty/Flushing/SnapshotDue/FinalFlushing/Failed); STD-05 (tạo FINAL_FLUSH).",
        "Đường restore (source=RESTORE) thuộc CD-15 — CD-12 loại trừ tường minh. Dirty/temp KHÔNG BAO GIỜ tạo DiagramVersion (BR-17/32).",
        seq_parts, seq_msgs,
        "SEQ-12: một writer duy nhất (FlushScheduler ở Phase C; Phase B gọi AutoSaveService delegate). Temp snapshot ≠ DiagramVersion (BR-37).",
        cd_parts2=parts2)

def gen_cd13():
    cd_seq(f"{BM05}/DICS-B-CD-13.drawio", "Editor", "CD-13", "View Version History & Details (UC-23)",
        [P("VersionHistoryUI", "boundary"), P("VersionService", "control"), P("PermissionChecker", "control"), E("DiagramVersion")],
        [("Editor", "VersionHistoryUI", "1: openHistory(diagramId)", EDGE),
         ("VersionHistoryUI", "VersionService", "1.1: listHistory() — actor thấp nhất Editor (DEC-02)", EDGE),
         ("VersionService", "PermissionChecker", "1.1.1: assertEditorOrOwner()? [BR-19]", EDGE_DASH),
         ("VersionService", "DiagramVersion", "1.1.2: query theo versionNumber (UNIQUE/diagram)", EDGE),
         ("DiagramVersion", "VersionHistoryUI", "1.2: versionNumber/createdBy/createdAt/source →", EDGE_DASH)],
        "alt [Viewer mở history]: server từ chối (DEC-02). Temp snapshot KHÔNG xuất hiện trong history.",
        "STD-05 Idle→ViewingHistory→Idle.", "",
        [P("VersionHistoryUI", "boundary"), P("VersionService", "control"), P("PermissionChecker", "control"), E("DiagramVersion")],
        [(0, 1, "listHistory(diagramId)"), (1, 2, "assert ≥Editor [DEC-02]"), (2, 3, "query versions"),
         (3, 0, "history list (MANUAL/FINAL_FLUSH/RESTORE)", True)],
        "SEQ-13: chỉ version thật; temp snapshot (5s) không phải version.")

def gen_cd14():
    cd_seq(f"{BM05}/DICS-B-CD-14.drawio", "Editor", "CD-14", "Compare Two Versions (UC-24)",
        [P("VersionCompareUI", "boundary"), P("VersionService", "control"), E("DiagramVersion")],
        [("Editor", "VersionCompareUI", "1: compare(v1, v2)", EDGE),
         ("VersionCompareUI", "VersionService", "1.1: compare(v1, v2)", EDGE),
         ("VersionService", "DiagramVersion", "1.1.1: load snapshot v1 & v2", EDGE)],
        "alt [khác schema version]: diff theo rule của Content Schema (§8.5).\nalt [Viewer]: bị chặn (DEC-02).",
        "STD-05 Idle→Comparing→Idle.", "Nền: Diagram Content Schema §8.5.",
        [P("VersionCompareUI", "boundary"), P("VersionService", "control"), E("DiagramVersion")],
        [(0, 1, "compare(v1, v2)"), (1, 2, "load snapshots; check schema version"), (2, 1, "diff theo Content Schema", True), (1, 0, "kết quả diff", True)],
        "SEQ-14: so sánh theo schema đã chốt ở §8.5.")

def gen_cd15():
    parts_cd = [P("RestoreVersionDialog", "boundary"), P("VersionService", "control"), P("PermissionChecker", "control"),
                E("DiagramVersion"), P("SynchronizationService", "control"), P("PresenceService", "control")]
    links = [("Owner", "RestoreVersionDialog", "1: restore(versionN)", EDGE),
             ("RestoreVersionDialog", "VersionService", "1.1: restoreAsNewVersion(N)", EDGE),
             ("VersionService", "PermissionChecker", "1.1.1: canRestore()? guard DEC-03", EDGE_DASH),
             ("VersionService", "DiagramVersion", "1.1.2: tạo version MỚI M (source=RESTORE) [BR-18]", EDGE),
             ("VersionService", "SynchronizationService", "1.1.3: áp nội dung như transaction dưới per-diagram lock (serverSeq mới)", EDGE),
             ("SynchronizationService", "PresenceService", "1.1.4: broadcast trạng thái đã khôi phục trong lock →", EDGE_DASH),
             ("SynchronizationService", "DiagramVersion", "1.1.5: flush ghi Diagram.content/currentVersionId", EDGE)]
    seq_parts = [P("RestoreVersionDialog", "boundary"), P("VersionService", "control"), P("PermissionChecker", "control"),
                 E("DiagramVersion"), P("SynchronizationService", "control")]
    seq_msgs = [(0, 1, "restoreAsNewVersion(N)"), (1, 2, "canRestore()? [DEC-03]"),
                (1, 3, "load snapshot N → tạo version mới M (RESTORE)"), (1, 4, "lock → apply content txn (serverSeq mới) → broadcast in-lock"),
                (4, 3, "flush Diagram.content + currentVersionId=M"), (3, 0, "RestoreCompleted; V1..V4 giữ nguyên", True)]
    cd_seq(f"{BM05}/DICS-B-CD-15.drawio", "Owner", "CD-15", "Restore Version (UC-25)",
        parts_cd, links,
        "alt [Editor restore khi cờ tắt]: từ chối (DEC-03).\nalt [ghi đè version cũ]: CẤM tuyệt đối — kiểm chứng bằng postcondition; không ghi thẳng Diagram.content ngoài serverSeq/lock.",
        "STD-05 Idle→Restoring→RestoreCompleted→Idle; STD-03/04 nhận transaction restore.",
        "Đúng 6 bước §8.4: VD restore V2 thành V5; V3/V4 vẫn truy cập được (BR-11/18).",
        seq_parts, seq_msgs,
        "SEQ-15: restore dưới cùng lock như CD-08 (tạo version RESTORE → áp có seq → broadcast in-lock → flush).")

def gen_cd16():
    cd_seq(f"{BM05}/DICS-B-CD-16.drawio", "Owner", "CD-16", "Delete Diagram (UC-20)",
        [P("DiagramListWorkspacePage", "boundary"), P("DiagramStorageService", "control"), P("PermissionChecker", "control"),
         P("DiagramStorageService", "control", "force final flush"), E("Diagram"), E("DiagramSession")],
        [("Owner", "DiagramListWorkspacePage", "1: deleteDiagram() + xác nhận", EDGE),
         ("DiagramListWorkspacePage", "DiagramStorageService", "1.1: deleteDiagram(diagramId)", EDGE),
         ("DiagramStorageService", "PermissionChecker", "1.1.1: isOwner()? [BR-19]", EDGE_DASH),
         ("DiagramStorageService", "Diagram", "1.1.2: force final flush nếu ACTIVE/grace còn dirty → Ended + evict", EDGE),
         ("DiagramStorageService", "DiagramSession", "1.1.3: xử lý tường minh Version/Session/Access con (cascade trong UC-20)", EDGE)],
        "alt [non-Owner]: từ chối.",
        "STD-01 Active/GraceWaiting→Ended (qua force final flush).", "Không vẽ ngầm cascade — ghi trong mô tả UC-20.",
        [P("DiagramListWorkspacePage", "boundary"), P("DiagramStorageService", "control"), P("PermissionChecker", "control"), E("Diagram")],
        [(0, 1, "deleteDiagram(diagramId)"), (1, 2, "isOwner()?"), (2, 1, "owner only", True),
         (1, 3, "force final flush → Ended/evict → xóa Diagram + con (cascade tường minh)")],
        "SEQ-16: delete không để lại live document dirty bị evict (cấm evict khi chưa flush).")

def gen_cd19():
    cd_seq(f"{BM05}/DICS-B-CD-19.drawio", "Owner", "CD-19", "Settings & Session Admin (UC-21/22)",
        [P("ShareAccessSettingsUI", "boundary"), P("CollaborationSessionUI", "boundary"), P("AccessService", "control"),
         P("CollaborationService", "control"), E("Diagram")],
        [("Owner", "ShareAccessSettingsUI", "1: updateSettings(policy flags DEC-03)", EDGE),
         ("ShareAccessSettingsUI", "AccessService", "1.1: updateDiagramSettings()", EDGE),
         ("AccessService", "Diagram", "1.1.1: ghi cờ allowEditorSnapshot/allowEditorRestore", EDGE),
         ("Owner", "CollaborationSessionUI", "1.2: forceEndSession() (UC-22)", EDGE_DASH),
         ("CollaborationSessionUI", "CollaborationService", "1.2.1: forceEnd kèm force-flush [BR-32]", EDGE)],
        "alt [non-Owner]: từ chối mọi thay đổi.",
        "STD-01 (force-end kèm force-flush → Ended).", "",
        [P("ShareAccessSettingsUI", "boundary"), P("AccessService", "control"), P("CollaborationService", "control"), E("Diagram")],
        [(0, 1, "updateDiagramSettings()"), (1, 3, "persist policy flags"), (0, 2, "forceEndSession()"), (2, 1, "force-flush → Ended")],
        "SEQ-19: Owner force-end phải force-flush trước khi đóng (không mất op đã broadcast).")

# ---- STD
def gen_std01():
    page = build_state({
        "page_name": "STD-01 DiagramSession State Diagram",
        "title": "STD-01 — DiagramSession Lifecycle (qua CollaborationService)",
        "sub": "DEC-06 v1.2: participant cuối rời → GraceWaiting 2 phút (vẫn ACTIVE). Ended chỉ qua grace-hết/force-end/delete.",
        "states": [("init", "", 60, 250, 24, 24, "initial"),
                   ("created", "<b>Created</b>", 160, 230, 210, 64, "white"),
                   ("active", "<b>Active</b><br/>(incl. substate GraceWaiting)", 480, 220, 330, 84, "ok"),
                   ("ended", "<b>Ended</b><br/>(terminal)", 1080, 230, 220, 64, "terminal")],
        "transitions": [("init", "created", ""),
                        ("created", "active", "first valid join<br/>[guard: chưa có ACTIVE khác / diagramId]"),
                        ("active", "ended", "grace hết (final flush TRƯỚC) hoặc Owner force-end (force-flush) hoặc Diagram bị xóa (CD-16)"),
                        ("active", "active", "last leave → GraceWaiting 2 phút ⊂ Active; rejoin/activity → hủy đóng")],
        "notes_y": 420,
        "notes": [("<b>Entry action — session allocated on first join intent</b> (tái dùng đúng một ACTIVE kể cả grace; tạo/tái dùng live document tại đây).", "warn"),
                  ("<b>Forbidden transitions</b>: Active→Created · Ended→Active · «participant cuối rời → Ended» (bãi bỏ ở v1.2) · Ended khi live document còn dirty chưa flush.", "err"),
                  ("<b>Source CDs:</b> CD-07 Join · CD-10 Leave · CD-11 Reconnect · CD-16 Delete · CD-19 force-end. Guard thi hành: generated activeDiagramId UNIQUE ở ERD-01 (Phase C).", "note")],
    })
    out(f"{BM04}/DICS-B-STD-01.drawio", [page])

def gen_std02():
    page = build_state({
        "page_name": "STD-02 SessionParticipant State Diagram",
        "title": "STD-02 — SessionParticipant (qua SessionParticipantService)",
        "sub": "Left giữ leftAt + role snapshot (DEC-09); tham gia lại = bản ghi MỚI.",
        "states": [("init", "", 60, 250, 24, 24, "initial"),
                   ("joined", "<b>Joined</b><br/>(connecting)", 160, 230, 230, 64, "white"),
                   ("connected", "<b>Connected</b>", 520, 230, 220, 64, "ok"),
                   ("disconnected", "<b>Disconnected</b>", 880, 230, 240, 64, "warn"),
                   ("left", "<b>Left</b><br/>(terminal cho bản ghi này)", 1260, 230, 300, 64, "terminal")],
        "transitions": [("init", "joined", "create at CD-07"),
                        ("joined", "connected", "JOIN handshake OK (REPLAY|RESYNC)"),
                        ("connected", "disconnected", "mất kết nối"),
                        ("disconnected", "connected", "reconnect cùng session còn ACTIVE (kể cả GraceWaiting)"),
                        ("connected", "left", "leave chủ động / Owner đóng / BỊ BUỘC RỜI do revoke (CD-06)")],
        "notes_y": 420,
        "notes": [("DB write của STD-02 CHỈ ở các transition này (session-events) — cursor handler không ghi DB (CD-09).", "warn"),
                  ("Participant cuối chuyển Left KHÔNG kết thúc DiagramSession (xem STD-01 GraceWaiting).", "note")],
    })
    out(f"{BM04}/DICS-B-STD-02.drawio", [page])

def gen_std03():
    page = build_state({
        "page_name": "STD-03 Synchronization State Diagram",
        "title": "STD-03 — Synchronization (qua SynchronizationService)",
        "sub": "Ordered-buffer theo serverSeq; Yjs merge theo field; serverSeq chỉ cho tổng thứ tự.",
        "states": [("init", "", 60, 250, 24, 24, "initial"),
                   ("synced", "<b>Synchronized</b>", 150, 230, 240, 64, "ok"),
                   ("syncing", "<b>Syncing</b>", 500, 230, 200, 64, "white"),
                   ("buffering", "<b>Buffering</b>", 810, 230, 210, 64, "warn"),
                   ("gap", "<b>GapDetected</b>", 1130, 230, 230, 64, "err"),
                   ("conflict", "<b>ConflictResolving</b>", 500, 400, 280, 64, "entity_session"),
                   ("replaying", "<b>Replaying</b>", 810, 400, 210, 64, "entity_diagram"),
                   ("resyncing", "<b>Resyncing</b>", 1130, 400, 210, 64, "entity_access")],
        "transitions": [("init", "synced", ""), ("synced", "syncing", "field-set mới tới"),
                        ("syncing", "synced", "broadcast in-lock xong; receiver áp đúng seq"),
                        ("syncing", "buffering", "message lệch thứ tự (ordered-buffer, dedupe serverSeq)"),
                        ("buffering", "gap", "thiếu seq liền trước → REQUEST_REPLAY"),
                        ("gap", "replaying", "áp replay trong ring-buffer bound → Synchronized"),
                        ("syncing", "conflict", "2 Editor cùng field → Yjs merge + rebase drag → Synchronized"),
                        ("synced", "resyncing", "join không replay được → RESYNC_FULL_STATE (CD-11)"),
                        ("synced", "replaying", "join replay được (CD-11)")],
        "notes_y": 540,
        "notes": [("Ring-buffer bound (vd 1000 op / 10 phút) là PROPOSAL sizing tại ADR-01 — bound này định nghĩa ranh giới REPLAY vs RESYNC.", "warn"),
                  ("Mọi op bền qua authz callback/cache (BR-19/33); kênh ephemeral Awareness KHÔNG đi qua các state này.", "note")],
    })
    out(f"{BM04}/DICS-B-STD-03.drawio", [page])

def gen_std04():
    page = build_state({
        "page_name": "STD-04 AutoSave State Diagram",
        "title": "STD-04 — State of AutoSave (Phase B; chủ thể đổi tên FlushScheduler ở Phase C §8.2)",
        "sub": "Giữ ID + title Phase B; AutoSaveService delegate server-side flush single-writer. Dirty/temp KHÔNG tạo version (BR-17).",
        "states": [("init", "", 60, 250, 24, 24, "initial"),
                   ("clean", "<b>Clean</b>", 150, 230, 180, 64, "ok"),
                   ("dirty", "<b>Dirty</b>", 440, 230, 180, 64, "warn"),
                   ("flushing", "<b>Flushing</b>", 730, 230, 200, 64, "white"),
                   ("snapdue", "<b>SnapshotDue</b>", 1040, 230, 240, 64, "entity_session"),
                   ("final", "<b>FinalFlushing</b>", 1390, 230, 240, 64, "entity_version"),
                   ("failed", "<b>Failed</b>", 730, 400, 200, 64, "terminal")],
        "transitions": [("init", "clean", ""), ("clean", "dirty", "field-set đã broadcast chưa flushed"),
                        ("dirty", "flushing", "debounce 250–1000ms → ghi Diagram.content @Version+retry → Clean (KHÔNG version)"),
                        ("clean", "snapdue", "timer 5s bắn (kể cả từ Clean)"),
                        ("dirty", "snapdue", "timer 5s bắn khi đang dirty"),
                        ("snapdue", "flushing", "ghi tempSnapshot + lastSnapshotSeq (cột DB, KHÔNG version) → Clean/Dirty"),
                        ("dirty", "final", "GraceWaiting hết → flush lần cuối (tối đa 1 FINAL_FLUSH nếu đổi) → STD-01 Ended"),
                        ("flushing", "failed", "ghi lỗi / hết retry → giữ dirty → retry hoặc op mới")],
        "notes_y": 540,
        "notes": [("Ngoài FinalFlushing, KHÔNG transition nào sinh DiagramVersion; dirty/temp tuyệt đối không đụng DiagramVersion/currentVersionId (BR-17/32).", "err"),
                  ("Evict live document khi còn dirty là CẤM (Master §12.3).", "note")],
    })
    out(f"{BM02}/DICS-B-STD-04.drawio", [page])

def gen_std05():
    page = build_state({
        "page_name": "STD-05 Version/Restore State Diagram",
        "title": "STD-05 — Version / Restore (qua VersionService)",
        "sub": "4 đường tạo version (DEC-07); restore luôn tạo MỚI (BR-18).",
        "states": [("idle", "<b>Idle</b>", 150, 230, 200, 64, "ok"),
                   ("creating", "<b>CreatingSnapshot</b>", 470, 230, 300, 64, "entity_version"),
                   ("viewing", "<b>ViewingHistory</b>", 890, 230, 280, 64, "white"),
                   ("comparing", "<b>Comparing</b>", 1290, 230, 240, 64, "white"),
                   ("restoring", "<b>Restoring</b>", 470, 410, 260, 64, "entity_access"),
                   ("done", "<b>RestoreCompleted</b>", 890, 410, 320, 64, "ok")],
        "transitions": [("idle", "creating", "UC-17 MANUAL / policy MANUAL / FINAL_FLUSH grace-hết (createdBy theo DEC-07)"),
                        ("creating", "idle", "DiagramVersion ghi + (nếu có version) currentVersionId cập nhật"),
                        ("idle", "viewing", "UC-23"), ("viewing", "idle", "xong"),
                        ("idle", "comparing", "UC-24"), ("comparing", "idle", "xong"),
                        ("idle", "restoring", "UC-25 [guard DEC-03] → tạo version RESTORE mới"),
                        ("restoring", "done", "version mới tạo; content qua flush; broadcast in-lock → Idle")],
        "notes_y": 560,
        "notes": [("CẤM transition ghi đè version đã tồn tại. Dirty flush/temp snapshot KHÔNG đi qua STD-05.", "err")],
    })
    out(f"{BM05}/DICS-B-STD-05.drawio", [page])

# ---- ACT (swimlane theo mẫu)
ACT_LANES = ["User", "Client (DiagramEditorPage)", "Collaboration Sidecar", "Spring (authz/flush)"]

def gen_act01():
    page = build_activity({
        "page_name": "ACT-01 Diagram Creation", "lanes": ACT_LANES, "lane_w": 460, "h": 1150,
        "title": "DICS — ACT-01 Diagram Creation (UML Activity, tinh chế BP-1)",
        "sub": "Master §13.6. Individual Editing = live document 1 participant, cùng pipeline với cộng tác.",
        "nodes": [(0, 200, 140, 28, 28, "", "start"),
                  (0, 60, 200, 340, 76, "Nhập tên/mô tả; chọn diagramType từ Registry", "action"),
                  (2, 120, 200, 220, 96, "diagramType<br/>hợp lệ?", "decision"),
                  (0, 60, 330, 340, 64, "Báo lỗi validation", "action"),
                  (3, 110, 330, 240, 100, "Tạo Diagram<br/>ownerId = người tạo (BR-01)<br/>serverSeq = 0/seed", "action"),
                  (1, 60, 470, 340, 76, "Sửa nội dung (field-set)<br/>MOVE chỉ {x,y}; undo=inverse txn", "action"),
                  (3, 90, 580, 280, 110, "Server flush (debounce)<br/>ghi Diagram.content @Version<br/>KHÔNG tạo version (BR-17)", "action"),
                  (3, 120, 720, 220, 70, "Manual save /<br/>load / search?", "decision"),
                  (1, 60, 720, 340, 70, "Hiển thị kết quả / lỗi", "action"),
                  (1, 200, 830, 28, 28, "", "end")],
        "edges": [(0, 1, ""), (1, 2, "[submitted]"), (2, 3, "[invalid] → sửa lại"), (2, 4, "[valid]"),
                  (4, 5, ""), (5, 6, "field-set bền qua CD-08"), (6, 7, ""), (7, 8, ""), (6, 9, "[hoàn tất]"), (8, 9, "")],
        "footer": "Client KHÔNG ghi toàn bộ Diagram.content ở đường sửa realtime (BR-24).",
    })
    out(f"{BM02}/DICS-B-ACT-01.drawio", [page])

def gen_act02():
    page = build_activity({
        "page_name": "ACT-02 Joining Session", "lanes": ACT_LANES, "lane_w": 460, "h": 1320,
        "title": "DICS — ACT-02 Joining a Collaboration Session (từ BP-3/CD-07)",
        "sub": "Handshake JOIN{lastSeq} → REPLAY|RESYNC; session ACTIVE kể cả grace (DEC-06).",
        "nodes": [(0, 190, 140, 28, 28, "", "start"),
                  (0, 60, 200, 340, 72, "Chọn diagram & join (UC-09)", "action"),
                  (3, 110, 300, 240, 100, "Có quyền mở?<br/>(assertCanOpen BR-19)", "decision"),
                  (0, 60, 430, 340, 64, "Bị từ chối (BR-04)", "action"),
                  (3, 90, 430, 280, 110, "Tái dùng session ACTIVE<br/>(kể cả grace) + tạo participant<br/>+ nạp membership cache", "action"),
                  (2, 90, 570, 280, 110, "Tạo/tái dùng live document<br/>JOIN{clientId,lastSeq}", "action"),
                  (2, 110, 710, 240, 96, "lastSeq còn trong<br/>ring-buffer?", "decision"),
                  (1, 60, 840, 340, 70, "REPLAY tăng dần;<br/>áp ordered-buffer", "action"),
                  (2, 90, 840, 280, 90, "RESYNC_FULL_STATE<br/>(snapshot + serverSeq)", "action"),
                  (1, 150, 960, 34, 34, "", "merge"),
                  (1, 60, 1030, 340, 76, "Render editor + presence (Awareness)<br/>chỉ gửi op mới SAU handshake", "action"),
                  (1, 190, 1140, 28, 28, "", "end")],
        "edges": [(0, 1, ""), (1, 2, ""), (2, 3, "[no]"), (3, 10, ""), (2, 4, "[yes]"), (4, 5, ""),
                  (5, 6, ""), (6, 7, "[yes]"), (6, 8, "[no]"), (7, 9, ""), (8, 9, ""), (9, 10, ""), (10, 11, "")],
        "footer": "Backoff auto-reconnect: JOIN lại (không reload tay). Op offline xếp hàng, gửi sau handshake (BR-30).",
    })
    out(f"{BM04}/DICS-B-ACT-02.drawio", [page])

def gen_act03():
    page = build_activity({
        "page_name": "ACT-03 Collaborative Editing", "lanes": ACT_LANES, "lane_w": 460, "h": 1400,
        "title": "DICS — ACT-03 Collaborative Editing (từ BP-3/CD-08)",
        "sub": "Nhánh lock/seq/broadcast cho op bền; vòng ephemeral cho cursor/drag; nhánh gap cho receiver.",
        "nodes": [(0, 190, 140, 28, 28, "", "start"),
                  (1, 60, 200, 340, 80, "Editor sửa local (field-set)<br/>remote merge theo field", "action"),
                  (3, 100, 310, 260, 100, "Authz (callback/cache) OK?<br/>[BR-19/33]", "decision"),
                  (0, 60, 440, 340, 70, "Bị từ chối: không seq,<br/>không broadcast (BR-22)", "action"),
                  (2, 70, 440, 320, 130, "per-diagram lock → apply Y.Doc<br/>→ assign serverSeq → ring-buffer<br/>→ broadcast IN-LOCK", "action"),
                  (1, 60, 600, 340, 70, "Receiver: seq=last+1?<br/>áp/dedupe", "decision"),
                  (1, 60, 700, 340, 76, "Buffer + REQUEST_REPLAY<br/>(STD-03)", "action"),
                  (1, 60, 810, 340, 70, "Đang kéo object bị chạm?<br/>rebase / hủy nếu bị xóa", "decision"),
                  (2, 70, 810, 320, 90, "Frame ephemeral: drag ghost<br/>30–60/s; drop → 1 txn {x,y}", "action"),
                  (3, 90, 950, 280, 110, "Async: FlushScheduler<br/>dirty debounce / temp 5s<br/>(ngoài lock, ngoài DB-tx)", "action"),
                  (1, 150, 1090, 34, 34, "", "merge"),
                  (1, 190, 1160, 28, 28, "", "end")],
        "edges": [(0, 1, ""), (1, 2, "submit op bền"), (2, 3, "[no]"), (3, 1, "tiếp tục sửa"), (2, 4, "[yes]"),
                  (4, 5, "broadcast"), (5, 6, "[gap]"), (6, 5, "replay xong"), (5, 7, "[đúng thứ tự]"),
                  (7, 4, "tiếp tục"), (1, 8, "while dragging (ghost)"), (8, 4, "on drop: 1 txn"), (4, 9, "dirty"),
                  (9, 10, ""), (7, 10, "[hoàn tất]"), (10, 11, "")],
        "footer": "Ephemeral (cursor/drag) không qua DB/serverSeq/flush; op bền duy nhất qua lock/seq (BR-21/31/35).",
    })
    out(f"{BM04}/DICS-B-ACT-03.drawio", [page])

def gen_act04():
    page = build_activity({
        "page_name": "ACT-04 Version Restoration", "lanes": ACT_LANES, "lane_w": 460, "h": 1200,
        "title": "DICS — ACT-04 Version Restoration (từ BP-4/CD-15)",
        "sub": "6 bước §8.4 — restore LUÔN tạo version mới (BR-18).",
        "nodes": [(0, 190, 140, 28, 28, "", "start"),
                  (0, 60, 200, 340, 70, "Owner chọn version N để restore (UC-25)", "action"),
                  (3, 100, 300, 260, 100, "canRestore?<br/>[guard DEC-03]", "decision"),
                  (0, 60, 430, 340, 64, "Từ chối (Editor khi cờ tắt)", "action"),
                  (3, 80, 430, 300, 100, "Tạo version MỚI M<br/>source=RESTORE (BR-18)", "action"),
                  (2, 70, 560, 320, 120, "Dưới per-diagram lock: áp nội dung<br/>như transaction (serverSeq mới)<br/>→ broadcast in-lock", "action"),
                  (3, 90, 710, 280, 100, "Flush: Diagram.content<br/>+ currentVersionId = M", "action"),
                  (1, 60, 840, 340, 76, "Participant active nhận trạng thái mới;<br/>V1..V(N-1),V(N+1).. giữ nguyên", "action"),
                  (1, 190, 950, 28, 28, "", "end")],
        "edges": [(0, 1, ""), (1, 2, ""), (2, 3, "[no]"), (3, 7, ""), (2, 4, "[yes]"), (4, 5, ""),
                  (5, 6, ""), (6, 7, ""), (7, 8, "")],
        "footer": "VD: V1→V2→V3→V4, restore V2 thành V5; V3/V4 vẫn truy cập được.",
    })
    out(f"{BM05}/DICS-B-ACT-04.drawio", [page])

# ---- ERD (database design v1.2)
def erd_page():
    page = Page("ERD-01 Physical ERD", w=1980, h=1300)
    title(page, "DICS — ERD-01 Physical Data Model (Item 9, Master §13.7/§12.5)",
          "6 bảng; cột/generated-UNIQUE/index v1.2. MigrationFlyway: dedupe ACTIVE trước khi thêm UNIQUE. Nguồn: Master §5.x + §12.5.")
    def tbl(name, lines, x, y, w, h, kind="entity_user", footer=""):
        fill, stroke = C[kind]
        fc = "#ffffff" if kind == "dark" else "#000000"
        body = "<br/>".join(lines)
        if footer:
            body += f"<br/><font color=\"#b85450\"><b>{footer}</b></font>"
        return page.vertex(f"<b>{name}</b><br/>{body}", x, y, w, h,
                           f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};"
                           f"align=left;verticalAlign=top;fontSize=12;fontFamily=Helvetica;fontColor={fc};")
    u = tbl("users", ["<b>user_id PK</b>", "full_name", "email <b>UNIQUE</b> NOT NULL", "password_hash", "created_at"], 40, 120, 300, 170, "entity_user")
    d = tbl("diagrams ★ center", ["<b>diagram_id PK</b>", "owner_id FK→users NOT NULL", "name", "description", "diagram_type",
                                  "content TEXT/JSON (flushed)", "current_version_id FK→diagram_versions NULL",
                                  "server_seq BIGINT (authoritative)", "last_flushed_seq", "flushed_at", "object_version @Version",
                                  "created_at · updated_at"], 620, 110, 380, 330, "dark",
            footer="INDEX(owner_id, updated_at)")
    v = tbl("diagram_versions", ["<b>version_id PK</b>", "diagram_id FK NOT NULL", "version_number NOT NULL",
                                 "snapshot TEXT/JSON", "created_by FK→users NOT NULL", "description",
                                 "session_id FK NULL · server_seq", "source MANUAL|FINAL_FLUSH|RESTORE",
                                 "created_at"], 1280, 110, 400, 270, "entity_version",
            footer="UNIQUE(diagram_id, version_number)")
    s = tbl("diagram_sessions", ["<b>session_id PK</b>", "diagram_id FK NOT NULL", "status ACTIVE|ENDED",
                                 "started_at · ended_at NULL", "last_active_at (grace)", "temp_snapshot TEXT NULL",
                                 "last_snapshot_at · last_snapshot_seq", "flushed_seq · flushed_at",
                                 "active_diagram_id GENERATED ALWAYS AS (CASE WHEN status='ACTIVE' THEN diagram_id END) STORED",
                                 "final_flush_session_id GENERATED (UNIQUE)"], 620, 520, 480, 330, "entity_session",
            footer="UNIQUE(active_diagram_id) · IDX(diagram_id,status) · IDX(status,last_active_at)")
    sp = tbl("session_participants", ["<b>participant_id PK</b>", "session_id FK NOT NULL", "user_id FK NOT NULL",
                                      "role (snapshot DEC-09)", "joined_at · left_at NULL", "connection_status"],
             1180, 560, 360, 220, "entity_participant",
             footer="IDX(session_id,user_id) · IDX(session_id,left_at) · IDX(user_id,joined_at)")
    da = tbl("diagram_access", ["<b>access_id PK</b>", "diagram_id FK NOT NULL", "user_id FK NOT NULL",
                                "permission VIEWER|EDITOR", "granted_at"], 1620, 560, 330, 190, "entity_access",
             footer="UNIQUE(diagram_id,user_id) · IDX(user_id,diagram_id)")
    for a, b, lab in [(u, d, "1 owns 0..*"), (d, v, "1 has 0..*"), (d, s, "1 has 0..*"),
                      (s, sp, "1 contains 0..*"), (u, sp, "1 participates 0..*"),
                      (d, da, "1 grants 0..*"), (u, da, "1 receives 0..*"), (u, v, "1 creates 0..*"),
                      (v, d, "current_version_id 0..1"), (s, v, "session_id 0..1 (FINAL_FLUSH)")]:
        page.edge(a, b, lab, style=EDGE_ASSOC)
    page.note("<b>Migration bắt buộc theo thứ tự:</b> ① dedupe mọi diagram_id có &gt;1 session ACTIVE (giữ 1 dòng chuẩn theo tiêu chí ghi trong migration) "
              "② mới thêm cột generated active_diagram_id + UNIQUE(active_diagram_id) &nbsp;③ final_flush_session_id UNIQUE chống trùng FINAL_FLUSH.<br/>"
              "Tuyên bố: <b>ddl-auto không tự sinh/sửa</b> các cột generated/UNIQUE này (Flyway chính là nguồn DDL). LiveDocument/ring-buffer/membership-cache là RAM runtime — KHÔNG có bảng riêng (op-log chỉ qua đề xuất thực thể thứ 7 §14.20).",
              40, 1080, 1900, 96, kind="warn", size=11)
    return page

def gen_erd():
    out(f"{SW}/DICS-C-ERD-01.drawio", [erd_page()])

# ---- DCD-01
def gen_dcd():
    page = Page("DCD-01 Design Class Diagram", w=1980, h=1250)
    title(page, "DICS — DCD-01 Design Class Diagram (Item 9, Master §13.4)",
          "Group A: 6 entity lõi · Group B: service Phase B · Group C: runtime Phase C (KHÔNG phải entity). 5 design class §13.4 có justification §14.20.")
    ga = page.container("Group A — Domain entities (6 core, giữ nguyên §3.1)", 30, 100, 1920, 380, size=13)
    ents = [("User", "entity_user", ["userId : Id (PK)", "fullName", "email UNIQUE", "passwordHash", "createdAt"]),
            ("Diagram (center)", "dark", ["diagramId : Id (PK)", "ownerId FK", "content (flushed)", "serverSeq", "objectVersion @Version", "currentVersionId FK"]),
            ("DiagramVersion", "entity_version", ["versionId : Id (PK)", "diagramId FK", "versionNumber", "snapshot", "source", "sessionId? · serverSeq"]),
            ("DiagramSession", "entity_session", ["sessionId : Id (PK)", "diagramId FK", "status", "tempSnapshot?", "activeDiagramId (gen)", "finalFlushSessionId"]),
            ("SessionParticipant", "entity_participant", ["participantId : Id (PK)", "sessionId FK · userId FK", "role (snapshot)", "joinedAt/leftAt"]),
            ("DiagramAccess", "entity_access", ["accessId : Id (PK)", "diagramId FK · userId FK", "permission", "grantedAt"])]
    for i, (n, kind, attrs) in enumerate(ents):
        fill, stroke = C[kind]
        fc = "#ffffff" if kind == "dark" else "#000000"
        page.vertex(f"<b>«entity» {n}</b><br/>" + "<br/>".join("− " + a for a in attrs),
                    50 + i * 320, 150, 300, 170,
                    f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};align=left;verticalAlign=top;fontSize=11;fontFamily=Helvetica;fontColor={fc};")
    gb = page.container("Group B — Services & UI (canonical Phase B §6.3)", 30, 510, 1160, 560, size=13)
    svcs = [("CollaborationService", "+ getOrCreateActiveSession() (DEC-06 grace)\n+ join/leave · onGraceExpired()"),
            ("SynchronizationService", "+ applyFieldSetUnderLock() → assignServerSeq()\n+ broadcastInLock() · handleJoinHandshake()"),
            ("PresenceService", "+ updatePresence() · updateCursor()\n+ streamDragGhost() (0 DB)"),
            ("PermissionChecker", "+ resolveEffectiveRole() · canEdit/canShare/canRestore\n+ checkMembershipAtSubscribe()"),
            ("AccessService", "+ grantAccess/changePermission/revokeAccess\n+ evictMembership()/forceDisconnect()"),
            ("VersionService", "+ createSnapshot() · createPolicySnapshot()\n+ createFinalFlushVersionIfChanged() · restoreAsNewVersion()"),
            ("AutoSaveService", "+ delegateToServerSideFlush() [Phase B]\n(không ghi trực tiếp)"),
            ("DiagramStorageService", "+ save() · load() cold-load overlay\n+ searchOwnedAndGranted() · deleteDiagram()"),
            ("DiagramEditor / Canvas", "§13.4 design (+justification)\nfield-set editor; cursor overlay rAF")]
    for i, (n, ops) in enumerate(svcs):
        col, row = i % 3, i // 3
        fill, stroke = C["control"]
        fill2 = "#fff2cc" if i == 8 else fill
        page.vertex(f"<b>{n}</b><br/>" + ops.replace("\n", "<br/>"), 50 + col * 380, 570 + row * 170, 360, 140,
                    f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill2};strokeColor={stroke};align=left;verticalAlign=top;fontSize=11;fontFamily=Helvetica;")
    gc = page.container("Group C — Runtime (Master §13.4 — trạng thái RAM/coordinator, KHÔNG phải entity, không có trong ERD-01)", 1220, 510, 730, 560, size=13)
    rts = [("LiveDocumentStore", "registry + per-diagram lock + membership cache"),
           ("LiveDocument", "Y.Doc state + serverSeq + ring-buffer"),
           ("SequenceService", "assignSeq() 1/tx chấp nhận; persist Diagram.serverSeq"),
           ("FlushScheduler", "single writer: dirty debounce / temp 5s / final flush"),
           ("SnapshotScheduler", "chỉ mark due — không phải writer thứ 2"),
           ("SessionGraceSweeper", "hết grace → final flush → Ended (idempotent)")]
    for i, (n, d) in enumerate(rts):
        fill, stroke = C["channel"]
        page.vertex(f"<b>{n}</b><br/>({d})", 1250 + (i % 2) * 360, 570 + (i // 2) * 170, 340, 140,
                    f"rounded=0;whiteSpace=wrap;html=1;fillColor={fill};strokeColor={stroke};align=left;verticalAlign=top;fontSize=11;fontFamily=Helvetica;")
    page.note("5 design class đầu §13.4 (DiagramEditor, Canvas, DiagramObject, Shape, Connector) là bổ sung được phép kèm justification §14.20, không thay thế 6 entity. AutoSaveService → FlushScheduler đổi tên đúng MỘT lần tại bảng chuyển đổi §8.2 (Phase B không xuất hiện tên runtime).",
              30, 1090, 1920, 70, kind="warn", size=11)
    out(f"{SW}/DICS-C-DCD-01.drawio", [page])

# ---- ARCH / VP / EVAL / V2 / PIMPSM
def gen_arch():
    page = Page("ARCH-01 Preliminary Architecture", w=1850, h=1050)
    title(page, "DICS — ARCH-01 Preliminary Architecture (Item 8)",
          "PIM (Item 8): tên trung lập. PSM-note sau ADR: Spring giữ authz/REST/DB/flush + Node sidecar giữ Y.Doc, co-deployed, single-instance v1.")
    client = page.container("Client — Web Browser (boundary UI)", 40, 110, 420, 760, size=13)
    for i, n in enumerate(["DiagramEditorPage + Canvas", "ParticipantCursorLayer (DOM overlay, rAF)",
                           "PresencePanelUI (online-list từ Awareness)", "AutoSaveStatusIndicator (trạng thái flush)"]):
        page.box(f"<b>{n}</b>", 70, 180 + i * 130, 360, 90, kind="boundary", size=12)
    side = page.container("Collaboration Sidecar (Node.js/Yjs) — PSM Phase C", 520, 110, 560, 760, size=13)
    for i, n in enumerate(["LiveDocumentStore (RAM theo diagramId)", "Y.Doc — field-set merge",
                           "SequenceService (serverSeq) + ring-buffer", "Awareness relay (presence/cursor/drag ephemeral)"]):
        page.box(f"<b>{n}</b>", 550, 180 + i * 130, 500, 90, kind="channel", size=12)
    spring = page.container("<b>Spring Boot — modular monolith</b> (giữ authz, REST, DB, flush)", 1140, 110, 670, 760, size=13)
    for i, n in enumerate(["REST: CRUD / sharing / version (diagramId…)", "Authz callback + PermissionChecker + membership cache",
                           "FlushScheduler (single writer) + SnapshotScheduler", "SessionGraceSweeper + VersionService (FINAL_FLUSH)"]):
        page.box(f"<b>{n}</b>", 1170, 180 + i * 130, 610, 90, kind="control", size=12)
    page.box("<b>Persistence Store</b><br/>(Diagram.content đã flushed · tempSnapshot · versions)", 1420, 920, 390, 90, kind="external", dashed=True, size=12)
    page.edge(client, side, "binary WS: Yjs sync + Awareness (ephemeral)", style=EDGE)
    page.edge(client, spring, "REST + STOMP flush/status ONLY", style=EDGE)
    page.edge(side, spring, "callback: authz trước áp · flush sau nhận", style=EDGE)
    page.note("Topology v1: <b>single-instance</b> — scale-out đa instance bị cấm tới đủ 4 điều kiện Master §12.6 (broker relay, shared/leased serverSeq, ownership, shared membership) → ADR-09. "
              "PIM chỉ dùng: Collaboration Sidecar · Concurrent-State Synchronization · LiveDocument Store · Persistence Store. Cấm mô hình «Spring/JVM tự chạy Yjs» và từ «Socket.IO».",
              40, 920, 1350, 84, kind="warn", size=11)
    out(f"{SW}/DICS-C-ARCH-01.drawio", [page])

def gen_vp1():
    page = Page("VP1-LOG Logical Viewpoint", w=1850, h=1000)
    title(page, "DICS — VP1-LOG Logical Viewpoint (Item 11)",
          "DCD-01 v2 + ARCH v2; gồm boundary callback Spring ↔ sidecar (authz/flush).")
    cols = [("Client", "boundary", ["DiagramEditorPage", "CanvasController", "CursorStore (rAF)", "OrderedBuffer + gap detection"]),
            ("Collaboration Sidecar", "channel", ["LiveDocumentStore", "SequenceService", "Y.Doc merge", "Awareness relay"]),
            ("Spring Boot (app)", "control", ["PermissionChecker", "FlushScheduler", "SessionGraceSweeper", "VersionService", "AccessService"]),
            ("Data", "entity_session", ["Diagram (flushed)", "DiagramSession.tempSnapshot", "DiagramVersion", "SessionParticipant audit"])]
    for ci, (cn, kind, items) in enumerate(cols):
        cx = 40 + ci * 460
        page.container(f"<b>{cn}</b>", cx, 110, 430, 640, size=13)
        for i, n in enumerate(items):
            page.box(f"<b>{n}</b>", cx + 25, 180 + i * 110, 380, 80, kind=kind, size=12)
    page.note("Luồng structural chính: client→sidecar (Yjs sync) · sidecar→Spring (authz callback trước khi áp) · Spring→DB (FlushScheduler là writer duy nhất). "
              "Membership RAM cache ở Spring là authz truth; Awareness là online-list truth.", 40, 790, 1770, 80, kind="warn", size=11)
    out(f"{SW}/DICS-C-VP1-LOG.drawio", [page])

def gen_vp2():
    page = Page("VP2-PROC Process Viewpoint", w=1850, h=1050)
    title(page, "DICS — VP2-PROC Process/Concurrency Viewpoint (Item 11)",
          "Chuỗi canonical trong lock + handshake + 3 lớp flush + kênh ephemeral (theo CD v2/STD).")
    steps = ["① authz callback/cache [BR-33]", "② per-diagram lock(diagramId)", "③ apply vào Y.Doc (field-set)",
             "④ assign serverSeq (1/tx chấp nhận)", "⑤ ring-buffer append", "⑥ broadcast BEFORE release lock",
             "⑦ (async) FlushScheduler: dirty debounce 250–1000ms / temp 5s / final sau grace"]
    y = 140
    prev = None
    for s in steps:
        cur = page.rbox(f"<b>{s}</b>", 640, y, 560, 56, kind="action", size=12)
        if prev:
            page.edge(prev, cur, "", style=EDGE)
        prev = cur
        y += 86
    page.box("<b>JOIN{lastSeq}</b><br/>REPLAY / RESYNC_FULL_STATE<br/>gap → REQUEST_REPLAY", 80, 300, 400, 130, kind="channel", size=12)
    page.box("<b>Ephemeral Awareness</b><br/>cursor/drag 30–60/s · 0 DB<br/>commit chỉ khi drop", 1370, 300, 400, 130, kind="entity_version", size=12)
    page.box("<b>SessionGraceSweeper</b><br/>grace 2 phút từ lastActiveAt<br/>→ FINAL_FLUSH tối đa 1 → Ended", 1370, 560, 400, 130, kind="entity_session", size=12)
    page.note("Rejected transaction: KHÔNG seq, KHÔNG broadcast. afterCommit chỉ cho thông báo flush DB. SnapshotScheduler chỉ mark due (không phải writer thứ 2).",
              40, 930, 1770, 70, kind="warn", size=11)
    out(f"{BM04}/DICS-C-VP2-PROC.drawio", [page])

def gen_vp3():
    page = Page("VP3-DEP Deployment Viewpoint", w=1850, h=980)
    title(page, "DICS — VP3-DEP Deployment/Physical Viewpoint (Item 11) — PSM",
          "Single-instance v1: Spring + sidecar co-deployed; broker relay chỉ khi qua cổng ADR-09.")
    b_browser = page.box("<b>Browser Client</b><br/>React + TS (PROPOSAL ADR-05)", 60, 300, 320, 140, kind="boundary", size=13)
    b_sidecar = page.box("<b>Node.js Sidecar</b><br/>Hocuspocus | y-websocket (ADR-07 PROPOSAL)<br/>binary WS: Yjs sync + Awareness", 560, 190, 480, 170, kind="channel", size=12)
    b_spring = page.box("<b>Spring Boot</b><br/>REST + STOMP (flush/status only)<br/>authz callback · FlushScheduler", 560, 470, 480, 170, kind="control", size=12)
    b_mysql = page.box("<b>MySQL</b><br/>Flyway migrations (sole DDL source)", 1250, 330, 420, 150, kind="entity_session", size=13)
    page.box("<b>Broker relay (Redis/RabbitMQ)</b><br/>CHỈ khi đủ cổng scale-out ADR-09", 1250, 620, 420, 120, kind="external", dashed=True, size=12)
    page.edge(b_browser, b_sidecar, "WS nhị phân", style=EDGE)
    page.edge(b_sidecar, b_spring, "internal callback (authz/flush)", style=EDGE)
    page.edge(b_spring, b_mysql, "JDBC / Flyway", style=EDGE)
    page.note("Spring giữ auth/JWT + REST + DB + flush; sidecar giữ Y.Doc trên RAM. Diagram sống trên RAM của sidecar; DB nhận qua FlushScheduler. "
              "Nhiều instance bị cấm tới khi có: broker relay + shared/leased serverSeq + ownership theo diagram + shared membership.",
              40, 840, 1770, 76, kind="warn", size=11)
    out(f"{SW}/DICS-C-VP3-DEP.drawio", [page])

def gen_vp4():
    page = Page("VP4-DATA Data/Persistence Viewpoint", w=1850, h=980)
    title(page, "DICS — VP4-DATA Data/Persistence Viewpoint (Item 11, §13.7)",
          "ERD-01 v1.2 + single-writer flush. Temp snapshot là CỘT DB, không phải version/object storage.")
    page.box("<b>LiveDocument (RAM sidecar)</b><br/>trạng thái đang sống — KHÔNG có bảng DB", 60, 220, 440, 150, kind="channel", size=12)
    page.box("<b>FlushScheduler (single writer)</b><br/>dirty 250–1000ms → Diagram.content @Version<br/>temp 5s → DiagramSession.tempSnapshot<br/>final sau grace → FINAL_FLUSH tối đa 1", 600, 200, 520, 190, kind="control", size=12)
    page.box("<b>diagrams (flushed truth)</b><br/>content · server_seq · last_flushed_seq<br/>object_version @Version (bounded retry)", 1300, 170, 460, 150, kind="dark", size=12)
    page.box("<b>diagram_sessions</b><br/>temp_snapshot · last_snapshot_seq<br/>active_diagram_id GENERATED UNIQUE<br/>final_flush_session_id UNIQUE", 1300, 420, 460, 170, kind="entity_session", size=12)
    page.box("<b>diagram_versions</b><br/>source ∈ {MANUAL, FINAL_FLUSH, RESTORE}<br/>session_id? · server_seq<br/>UNIQUE(diagram_id, version_number)", 1300, 670, 460, 170, kind="entity_version", size=12)
    page.note("Crash-loss hữu hạn (Master §7.7): ≤ debounce window khi flush khỏe; ≤5s khi debounce hỏng nhưng temp snapshot OK; KHÔNG BAO GIỜ khẳng định mất 0 dữ liệu. Op-log/per-object chỉ qua cổng §14.20 (ADR-10).",
              40, 890, 1770, 64, kind="err", size=11)
    out(f"{BM05}/DICS-C-VP4-DATA.drawio", [page])

def gen_eval():
    page = Page("EVAL-01 Evaluation Matrix", w=1850, h=1100)
    title(page, "DICS — EVAL-01 Design Evaluation Matrix + Walkthrough (Item 10)",
          "Ma trận Q1..Q6 × NFR-01..10 × BR then chốt; bằng chứng đo Master §11.2–11.4 gắn vào T3-10-EVAL.")
    rows = [("Q1 Real-time Performance", "CD-08/SEQ-08 · p95 <500ms (chỉ bind p95)"),
            ("Q2 Security/Authorization", "BR-04/08/09/19 · CD-03/06/07 · evict tức thì"),
            ("Q3 Consistency & Integrity", "serverSeq/lock · FINAL_FLUSH idempotent · @Version retry"),
            ("Q4 Availability/Recoverability", "JOIN replay/resync · grace 2 phút · temp snapshot DB"),
            ("Q5 Extensibility", "Registry thêm type (walkthrough 6)"),
            ("Q6 Usability/Portability", "browser hiện đại · cursor overlay rAF")]
    for i, (a, b) in enumerate(rows):
        y = 150 + i * 92
        page.box(f"<b>{a}</b><br/>{b}", 60, y, 820, 72, kind="entity_version" if i % 2 == 0 else "entity_diagram", size=12)
        page.box("<b>Pass/Risk/Fail</b><br/>+ bằng chứng đo (log/metrics)", 930, y, 820, 72, kind="warn", size=12)
    page.note("<b>8 walkthrough:</b> ① realtime &lt;500ms (p95) + load 100 WS clients ② Viewer sửa bị chặn server ③ 2 Editor cùng vùng (merge/rebase/hủy kéo) "
              "④ restore không ghi đè ⑤ reconnect REPLAY vs RESYNC + đếm gap ⑥ thêm type qua Registry "
              "⑦ crash-trước-flush + grace/final-flush idempotent ⑧ gap replay + ephemeral 0 DB-query.<br/>"
              "«100» = quy mô load test WebSocket, KHÔNG phải cam kết số người của NFR-03.",
              40, 740, 1770, 110, kind="note", size=11)
    out(f"{SW}/DICS-C-EVAL-01.drawio", [page])

def gen_v2():
    page = Page("V2-01 Improved Design", w=1850, h=1000)
    title(page, "DICS — V2-01 Improved Design (Item 10)",
          "Thiết kế cải tiến từ findings của EVAL-01; biểu đồ đổi phát hành v2 kèm delta tiền/hậu.")
    page.box("<b>Design v1 (pre-evaluation)</b><br/>ARCH/DCD/ERD bản đầu<br/>CD v2 theo STD (L2)", 80, 250, 520, 200, kind="external", dashed=True, size=13)
    page.box("<b>Findings (Item 10)</b><br/>ma trận Q×NFR×BR · 8 walkthrough<br/>metrics/load/fault evidence", 700, 250, 520, 200, kind="warn", size=13)
    page.box("<b>Design v2 (Improved)</b><br/>VP1..VP4 · DCD gồm runtime Phase C<br/>ERD v1.2 + Flyway dedupe→UNIQUE", 1320, 250, 480, 200, kind="ok", size=13)
    page.note("Thay đổi v1.2 áp vào v2: sidecar + callback · lock/seq/broadcast-in-lock · flush 3 lớp 1 writer · grace sweeper · ephemeral Awareness · metrics §11.2. "
              "Mọi delta ghi trong change-list; bản pre-evaluation giữ làm bằng chứng cải tiến (không viết lại lặng lẽ).",
              40, 560, 1770, 90, kind="note", size=11)
    out(f"{SW}/DICS-C-V2-01.drawio", [page])

def gen_pimpsm():
    page = Page("PIMPSM-01 Register", w=1850, h=1050)
    title(page, "DICS — PIMPSM-01 PIM/PSM Grouping Register (Item 13)",
          "Mọi biểu đồ final đúng MỘT nhóm. Tên sản phẩm chỉ ở PSM; PIM dùng tên trung lập.")
    cols = [("PIM — platform-independent", "actor", ["UC-01 Use-Case", "BP-01..05 (khái niệm)", "D2a-01 Context (sidecar trung lập)",
                                                     "D2a-02 Boundary · D2a-03 Entity · D2a-04 Tree", "CD-01..21 + SEQ + STD + ACT", "T3-08-ARCH bản PIM đầu"]),
            ("PSM — platform-specific (sau ADR)", "channel", ["VP3-DEP (Spring/Node/MySQL/Flyway)", "ERD-01 vật lý (generated UNIQUE, index)",
                                                              "DCD-01 Group C runtime signatures", "PSM spec sidecar (ADR-07 Hocuspocus|y-websocket)",
                                                              "Báo cáo metrics/load/fault §11.2–11.4"])]
    for ci, (cn, kind, items) in enumerate(cols):
        cx = 60 + ci * 920
        page.container(f"<b>{cn}</b>", cx, 110, 860, 700, size=14)
        for i, n in enumerate(items):
            page.box(f"<b>{n}</b>", cx + 30, 190 + i * 110, 800, 84, kind=kind, size=12)
    page.note("Khái niệm live document/single-writer/serverSeq/khóa-theo-Diagram được phép ở PIM như cơ chế trung lập; "
              "tên class runtime gắn framework (FlushScheduler…) chỉ nằm trong DCD-01/PSM spec (§8.2/§8.5), không lên biểu đồ Phase A/B.",
              40, 850, 1770, 80, kind="warn", size=11)
    out(f"{SW}/DICS-C-PIMPSM-01.drawio", [page])

# ---- BP (BPMN dạng swimlane gọn — giữ tiêu đề BP-x)
def gen_bp(num, title_txt, lanes, nodes, edges, footer, rel):
    page = build_activity({"page_name": f"BP-0{num} {title_txt}", "title": f"DICS — BP-{num} {title_txt} (Item 2, BPMN)",
                           "sub": "Phase A. ACT-0x ở Phase B là bản tinh chế UML Activity của đúng flow này.",
                           "lanes": lanes, "lane_w": edges_w(lanes), "h": 1150, "nodes": nodes, "edges": edges, "footer": footer})
    out(rel, [page])

def edges_w(lanes):
    return 470

LANES3 = ["User (actor)", "DICS System", "Server flush / Sidecar"]

def gen_bps():
    # BP-1
    gen_bp(1, "Create–Edit–AutoSave (Individual)", LANES3,
        [(0, 200, 140, 28, 28, "", "start"),
         (0, 60, 200, 340, 76, "Tạo Diagram, chọn type (Registry)<br/>→ thành Owner (BR-01)", "action"),
         (0, 60, 310, 340, 80, "Sửa: add/move/resize/rotate/xóa,<br/>text/style/connector, undo=inverse txn", "action"),
         (2, 70, 310, 320, 110, "Live document (Individual = 1 participant)<br/>serverSeq → dirty flush @Version<br/>KHÔNG tạo version (BR-17)", "action"),
         (1, 70, 460, 320, 80, "Manual save / load / search", "action"),
         (1, 190, 580, 28, 28, "", "end")],
        [(0, 1, ""), (1, 2, ""), (2, 3, "field-set bền (CD-08)"), (3, 4, ""), (4, 5, "")],
        "Cấm mũi tên client→DB ghi trực tiếp ở đường sửa realtime (BR-24).", f"{BM02}/DICS-A-BP-01.drawio")
    # BP-2
    gen_bp(2, "Share & Access Control", LANES3,
        [(0, 200, 140, 28, 28, "", "start"),
         (0, 60, 200, 340, 80, "Owner share/invite (link DEC-04)", "action"),
         (1, 70, 200, 320, 90, "server kiểm quyền ở mọi truy cập (BR-19)<br/>grant Viewer/Editor via DiagramAccess", "action"),
         (0, 60, 340, 340, 70, "Người được grant mở diagram (BR-04)", "action"),
         (1, 70, 340, 320, 90, "Owner đổi/thu hồi quyền<br/>→ evict cache + force-disconnect", "decision"),
         (1, 190, 470, 28, 28, "", "end")],
        [(0, 1, ""), (1, 2, ""), (2, 3, ""), (3, 4, "đổi/thu hồi"), (4, 5, "")],
        "Rời session ≠ thu hồi quyền (BR-15).", f"{BM03}/DICS-A-BP-02.drawio")
    # BP-3
    gen_bp(3, "Join–Collaborate–Leave/Reconnect", LANES3,
        [(0, 200, 140, 28, 28, "", "start"),
         (2, 70, 200, 320, 110, "JOIN{lastSeq} → REPLAY|RESYNC<br/>membership 1 lần lúc subscribe<br/>ghi joinedAt/role (BR-13/14)", "action"),
         (0, 60, 200, 340, 80, "Presence/cursor/drag ephemeral<br/>(không seq/DB/flush)", "action"),
         (1, 70, 340, 320, 110, "Đồng bộ bền tới user đủ quyền (BR-16)<br/>Viewer bị chặn sửa server-side", "action"),
         (2, 70, 480, 320, 100, "disconnect → ordered-buffer/gap<br/>→ REQUEST_REPLAY (NFR-06)", "action"),
         (1, 70, 610, 320, 100, "Leave ghi leftAt (giữ quyền BR-15)<br/>cuối leave → grace 2 phút", "decision"),
         (1, 190, 750, 28, 28, "", "end")],
        [(0, 1, ""), (1, 3, ""), (2, 3, "ghost/stream"), (3, 4, "mất kết nối"), (4, 3, "reconnect trong grace"), (3, 5, "leave"), (5, 6, "[grace hết → final flush → Ended]")],
        "Rejoin trong grace hủy đóng cửa; grace hết → final flush → Ended (STD-01).", f"{BM04}/DICS-A-BP-03.drawio")
    # BP-4
    gen_bp(4, "Version Snapshot & Restore", LANES3,
        [(0, 200, 140, 28, 28, "", "start"),
         (0, 60, 200, 340, 80, "Snapshot thủ công/policy (DEC-07)<br/>source=MANUAL", "action"),
         (1, 70, 200, 320, 90, "Xem history / compare (Editor+)", "action"),
         (0, 60, 330, 340, 100, "Restore đúng 6 bước §8.4 (BR-11/18)<br/>áp qua lock/flush + broadcast", "action"),
         (2, 70, 330, 320, 110, "Nhánh hệ thống: grace hết → FINAL_FLUSH<br/>tối đa 1 nếu đổi; temp 5s KHÔNG hiện<br/>trong danh sách version", "action"),
         (1, 190, 480, 28, 28, "", "end")],
        [(0, 1, ""), (1, 2, ""), (2, 3, ""), (3, 4, "grace hết (system)"), (4, 5, "")],
        "Restore luôn tạo version mới; FINAL_FLUSH chỉ khi nội dung đổi.", f"{BM05}/DICS-A-BP-04.drawio")
    # BP-5
    gen_bp(5, "Discover/Open/Delete (hỗ trợ)", LANES3,
        [(0, 200, 140, 28, 28, "", "start"),
         (1, 70, 200, 320, 90, "Search trong owned+granted (DEC-05)<br/>→ open (cold-load + overlay temp)", "action"),
         (0, 60, 200, 340, 70, "Mở diagram (BR-04)", "action"),
         (1, 70, 330, 260, 100, "Xóa bởi Owner?<br/>(UC-20)", "decision"),
         (2, 70, 330, 320, 100, "Force final flush → Ended/evict<br/>→ xóa + con (cascade tường minh)", "action"),
         (1, 190, 470, 28, 28, "", "end")],
        [(0, 2, ""), (2, 1, ""), (1, 3, ""), (3, 4, "[Owner]"), (4, 5, "")],
        "Không public access ở v1 (DEC-05).", f"{BM01}/DICS-A-BP-05.drawio")

def main():
    gen_uc(); gen_context(); gen_entity(); gen_boundary(); gen_control_tree()
    gen_cd01(); gen_cd02(); gen_cd03(); gen_cd04(); gen_cd05(); gen_cd06(); gen_cd07(); gen_cd08()
    gen_cd09(); gen_cd10(); gen_cd11(); gen_cd12(); gen_cd13(); gen_cd14(); gen_cd15(); gen_cd16()
    gen_cd17(); gen_cd18(); gen_cd19(); gen_cd20(); gen_cd21()
    gen_std01(); gen_std02(); gen_std03(); gen_std04(); gen_std05()
    gen_act01(); gen_act02(); gen_act03(); gen_act04()
    gen_erd(); gen_dcd(); gen_arch(); gen_vp1(); gen_vp2(); gen_vp3(); gen_vp4(); gen_eval(); gen_v2(); gen_pimpsm()
    gen_bps()
    print(f"generated {len(OUT)} files")
    for f in OUT:
        print(" ", f)

if __name__ == "__main__":
    main()
