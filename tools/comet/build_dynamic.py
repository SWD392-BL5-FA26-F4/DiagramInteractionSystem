"""Generate sequence and communication diagrams for every DIS use case."""
from pathlib import Path
import re

from uc_data import UCS

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "diagrams"

MSG_RE = re.compile(
    r"^\s*([A-Za-z][A-Za-z0-9_]*)\s*(->>|-->>|->|-->|--x|-\)|--\))\s*"
    r"([A-Za-z][A-Za-z0-9_]*)\s*:\s*(.+)$"
)


def participants(seq):
    names = []
    for line in seq.strip().splitlines():
        match = MSG_RE.match(line)
        if not match:
            continue
        for name in (match.group(1), match.group(3)):
            if name not in names:
                names.append(name)
    return names


def sequence_mmd(uc):
    lines = ["sequenceDiagram", "    autonumber"]
    for name in participants(uc["seq"]):
        keyword = "actor" if name.endswith("Actor") else "participant"
        lines.append(f"    {keyword} {name}")
    for raw in uc["seq"].strip().splitlines():
        text = raw.strip()
        if not text:
            continue
        if text.startswith(("alt ", "else ", "else", "end", "Note ")):
            lines.append("    " + text)
            continue
        match = MSG_RE.match(text)
        if not match:
            raise ValueError(f'{uc["id"]}: unsupported sequence row: {text}')
        lines.append("    " + text)
    return "\n".join(lines) + "\n"


def communication_mmd(uc):
    lines = ["flowchart LR"]
    for name in participants(uc["seq"]):
        if name.endswith("Actor"):
            label = f'&laquo;actor&raquo;<br/>{name}'
        else:
            label = f'&laquo;object&raquo;<br/>{name}'
        lines.append(f'    {name}["{label}"]')
    branch = ""
    number = 0
    for raw in uc["seq"].strip().splitlines():
        text = raw.strip()
        if text.startswith("alt "):
            branch = text[4:].strip()
            continue
        if text.startswith("else"):
            branch = text[4:].strip() or "else"
            continue
        if text == "end":
            branch = ""
            continue
        match = MSG_RE.match(text)
        if not match:
            continue
        src, arrow, dst, message = match.groups()
        number += 1
        suffix = f" [{branch}]" if branch else ""
        label = f'{number}: {message}{suffix}'.replace('"', "'")
        style = "-.->" if "--" in arrow else "-->"
        lines.append(f'    {src} {style}|"{label}"| {dst}')
    return "\n".join(lines) + "\n"


def build():
    outputs = []
    for uc in UCS:
        seq_dir = OUT / "analysis" / "sequence"
        com_dir = OUT / "analysis" / "communication"
        seq_dir.mkdir(parents=True, exist_ok=True)
        com_dir.mkdir(parents=True, exist_ok=True)
        seq_path = seq_dir / f'{uc["id"]}-{uc["slug"]}.mmd'
        com_path = com_dir / f'{uc["id"]}-{uc["slug"]}.mmd'
        seq_path.write_text(sequence_mmd(uc), encoding="utf-8")
        com_path.write_text(communication_mmd(uc), encoding="utf-8")
        outputs.extend((seq_path, com_path))
    return outputs


if __name__ == "__main__":
    for path in build():
        print(path.relative_to(ROOT))