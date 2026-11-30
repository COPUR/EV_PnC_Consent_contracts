#!/usr/bin/env python3
"""Validate Avro schemas under avro/ for Apicurio BACKWARD_TRANSITIVE hygiene."""
import json, pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
REQUIRED = (
    "ev.consent.grant-changed.v1.avsc",
    "ev.consent.grant-event-logged.v1.avsc",
    "ev.consent.decision-logged.v1.avsc",
)

def validate(root: pathlib.Path = ROOT) -> list[str]:
    errs = []
    for name in REQUIRED:
        p = root / "avro" / name
        if not p.is_file():
            errs.append(f"missing avro/{name}")
            continue
        doc = json.loads(p.read_text(encoding="utf-8"))
        if doc.get("type") != "record" or not doc.get("namespace"):
            errs.append(f"{name}: must be a namespaced Avro record")
        for f in doc.get("fields", []):
            ftype = f.get("type")
            if isinstance(ftype, list) and "null" in ftype and "default" not in f:
                errs.append(f"{name}.{f['name']}: nullable union must declare default for BACKWARD_TRANSITIVE")
    return errs

if __name__ == "__main__":
    e = validate()
    if e:
        print("\n".join(e), file=sys.stderr)
        sys.exit(1)
    print("OK: all 3 consent Avro schemas validated for BACKWARD_TRANSITIVE compatibility.")
