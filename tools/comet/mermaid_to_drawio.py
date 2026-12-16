"""Convert DIS Mermaid sources to editable draw.io XML."""
from __future__ import annotations

from pathlib import Path
import sys

from drawio_common import Drawing
from drawio_flow import build_flow, build_sequence
from drawio_models import build_class, build_er, build_state

ROOT = Path(__file__).resolve().parents[2]


def convert(path: Path) -> Path:
    text = path.read_text(encoding="utf-8")
    first = next((line.strip() for line in text.splitlines() if line.strip()), "")
    draw = Drawing(path.stem)
    if first.startswith(("flowchart", "graph")):
        width, height = build_flow(draw, text)
    elif first.startswith("sequenceDiagram"):
        width, height = build_sequence(draw, text)
    elif first.startswith("classDiagram"):
        width, height = build_class(draw, text)
    elif first.startswith("stateDiagram"):
        width, height = build_state(draw, text)
    elif first.startswith("erDiagram"):
        width, height = build_er(draw, text)
    else:
        raise ValueError(f"Unsupported Mermaid family in {path}: {first}")
    target = path.with_suffix(".drawio")
    target.write_text(draw.xml(width, height), encoding="utf-8")
    return target


def main(argv: list[str]) -> int:
    sources = [Path(item).resolve() for item in argv[1:]] if len(argv) > 1 else sorted(p for p in (ROOT / "diagrams").rglob("*.mmd") if "_legacy_pre_comet" not in p.parts)
    failures = []
    for source in sources:
        try:
            target = convert(source)
            print("OK  ", target.relative_to(ROOT))
        except Exception as exc:
            failures.append((source, exc))
            print("FAIL", source.relative_to(ROOT), exc)
    print(f"\nConverted {len(sources) - len(failures)}/{len(sources)}")
    for source, exc in failures:
        print("FAILED:", source.relative_to(ROOT), exc)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))