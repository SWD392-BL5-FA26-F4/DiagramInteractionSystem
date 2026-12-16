"""Regenerate every DIS Mermaid source from the COMET model definitions."""
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import build_activity
import build_business_process
import build_design
import build_dynamic
import build_static


def main():
    modules = (build_dynamic, build_static, build_activity, build_business_process, build_design)
    outputs = []
    for module in modules:
        outputs.extend(module.build())
    for path in outputs:
        print(path)
    print(f"\nGenerated {len(outputs)} Mermaid sources")


if __name__ == "__main__":
    main()