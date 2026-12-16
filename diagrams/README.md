# DIS Diagram Artifacts

Mỗi sơ đồ có ba artifact cùng tên:

- `.mmd`: nguồn Mermaid, sinh từ model COMET trong `tools/comet/`.
- `.drawio`: bản XML Draw.io chỉnh sửa được, chuyển từ Mermaid.
- `.png`: ảnh xuất từ Mermaid, được nhúng trong `docs/` bằng caption và dòng `[Open image](...)`.

## Cấu trúc

| Nhóm | Số lượng | Nội dung |
|---|---:|---|
| `requirements/` | 2 | Use case diagram, business process BPMN |
| `analysis/` (static) | 4 | Context, entity classes, boundary classes, control hierarchy |
| `analysis/sequence/` | 16 | Sequence diagram cho UC-01..UC-16 |
| `analysis/communication/` | 16 | Communication diagram cho UC-01..UC-16 |
| `analysis/state/` | 4 | DiagramSession, SessionParticipant, Synchronization, FlushScheduler |
| `analysis/activity/` | 4 | Creation, joining, collaborative editing, restoration |
| `design/` | 13 | Architecture, components, packages, classes, design sequences, deployment, ERD |

Tổng: **59 sơ đồ**.

Các artifact cũ trước đợt tái cấu trúc COMET được giữ nguyên tại `diagrams/_legacy_pre_comet/`, không bị xóa.

## Tái sinh

Yêu cầu Node.js và Python 3. Cài Mermaid CLI tạm thời trong workspace:

```powershell
npm install --no-audit --no-fund @mermaid-js/mermaid-cli
```

Sinh Mermaid, chuyển Draw.io, xuất PNG và kiểm tra:

```powershell
python tools/comet/build_all_mermaid.py
python tools/comet/mermaid_to_drawio.py
python tools/comet/render_png.py
python tools/comet/validate_drawio.py
python tools/comet/check_docs.py
```

`tools/comet/puppeteer-config.json` chứa cấu hình Chromium không sandbox dùng cho môi trường CI/Windows hiện tại.