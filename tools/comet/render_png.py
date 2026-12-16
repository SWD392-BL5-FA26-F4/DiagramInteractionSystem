"""Render every Mermaid source under diagrams/ to a sibling PNG."""
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
CONFIG = Path(__file__).with_name("puppeteer-config.json")
SOURCES = sorted(p for p in (ROOT / "diagrams").rglob("*.mmd") if "_legacy_pre_comet" not in p.parts)


def main():
    failures = []
    for index, source in enumerate(SOURCES, 1):
        target = source.with_suffix(".png")
        command = ["npx.cmd", "mmdc", "-p", str(CONFIG), "-i", str(source),
                   "-o", str(target), "-b", "white", "-s", "2"]
        result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True)
        if result.returncode:
            failures.append(source)
            print(f"FAIL {source.relative_to(ROOT)}", flush=True)
            print((result.stderr or result.stdout).strip()[:1200], flush=True)
        else:
            print(f"OK   {index:02d}/{len(SOURCES)} {source.relative_to(ROOT)}", flush=True)
    print(f"\nRendered {len(SOURCES) - len(failures)}/{len(SOURCES)}", flush=True)
    for source in failures:
        print("FAILED:", source.relative_to(ROOT))
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())