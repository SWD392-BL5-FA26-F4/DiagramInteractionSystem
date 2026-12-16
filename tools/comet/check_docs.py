"""Check local Markdown links/anchors and the Mermaid/Draw.io/PNG triad."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
LINK = re.compile(r"!?\[[^\]]*\]\(([^)]+)\)")


def slug(text: str) -> str:
    text = text.strip().lower()
    text = re.sub(r"[^\w\s-]", "", text, flags=re.UNICODE)
    return re.sub(r"\s+", "-", text)


def anchors(path: Path) -> set[str]:
    result = set()
    for line in path.read_text(encoding="utf-8").splitlines():
        match = re.match(r"^#{1,6}\s+(.+)$", line)
        if match:
            result.add(slug(match.group(1)))
    return result


def main() -> int:
    errors = []
    docs = sorted((ROOT / "docs").rglob("*.md"))
    for doc in docs:
        for raw in LINK.findall(doc.read_text(encoding="utf-8")):
            target = raw.strip().split(" ", 1)[0]
            if target.startswith(("http://", "https://", "mailto:")):
                continue
            file_part, _, anchor = target.partition("#")
            path = (doc.parent / file_part).resolve() if file_part else doc
            if not path.exists():
                errors.append(f"{doc.relative_to(ROOT)}: missing target {target}")
                continue
            if anchor and path.suffix == ".md" and anchor not in anchors(path):
                errors.append(f"{doc.relative_to(ROOT)}: missing anchor {target}")
    diagrams = [p for p in (ROOT / "diagrams").rglob("*.mmd") if "_legacy_pre_comet" not in p.parts]
    for source in diagrams:
        for suffix in (".drawio", ".png"):
            target = source.with_suffix(suffix)
            if not target.exists():
                errors.append(f"{source.relative_to(ROOT)}: missing {suffix}")
    print(f"Checked {len(docs)} docs and {len(diagrams)} diagrams")
    for error in errors:
        print("ERROR", error)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())