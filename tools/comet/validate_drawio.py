"""Validate generated draw.io XML: unique ids and resolvable references."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]


def validate(path: Path) -> list[str]:
    try:
        tree = ET.parse(path)
    except ET.ParseError as exc:
        return [f"{path}: XML parse error: {exc}"]
    errors = []
    diagrams = tree.getroot().findall("diagram")
    if not diagrams:
        return [f"{path}: no diagram pages"]
    for diagram in diagrams:
        model = diagram.find("mxGraphModel")
        if model is None:
            errors.append(f"{path}: missing mxGraphModel")
            continue
        root = model.find("root")
        if root is None:
            errors.append(f"{path}: missing root")
            continue
        cells = list(root.iter("mxCell"))
        ids = [cell.get("id") for cell in cells]
        if None in ids or len(ids) != len(set(ids)):
            errors.append(f"{path}: duplicate or missing cell id")
        known = set(ids)
        if not {"0", "1"} <= known:
            errors.append(f"{path}: missing base cells 0/1")
        for cell in cells:
            for key in ("parent", "source", "target"):
                value = cell.get(key)
                if value is not None and value not in known:
                    errors.append(f"{path}: {cell.get('id')} unresolved {key}={value}")
    return errors


def main() -> int:
    files = sorted(p for p in (ROOT / "diagrams").rglob("*.drawio") if "_legacy_pre_comet" not in p.parts)
    errors = []
    for path in files:
        errors.extend(validate(path))
    print(f"Validated {len(files)} draw.io files")
    for error in errors:
        print("ERROR", error)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())