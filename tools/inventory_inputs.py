#!/usr/bin/env python3
"""Read-only inventory of the two reverse-engineering inputs."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile


def digest(path):
    result = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(block)
    return result.hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workspace", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    source = args.workspace / "base-re/out_java/sources"
    jars = args.workspace / "qianji-reborn/app/libs"
    report = {"jadx": {}, "jars": {}}
    java_files = list(source.rglob("*.java"))
    business_files = list((source / "com/mutangtech/qianji").rglob("*.java"))
    missing = []
    for path in business_files:
        for line_number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            if 'throw new UnsupportedOperationException("Method not decompiled:' in line:
                missing.append({"path": path.relative_to(source).as_posix(), "line": line_number})
    report["jadx"] = {
        "java_files": len(java_files),
        "qianji_java_files": len(business_files),
        "unimplemented_methods": missing,
    }
    class_sets = {}
    for name in ("classes.jar", "classes2.jar", "full-classes.jar", "full-classes2.jar",
                 "classes3.jar", "classes4.jar", "classes5.jar"):
        path = jars / name
        with ZipFile(path) as archive:
            names = {entry.filename for entry in archive.infolist() if entry.filename.endswith(".class")}
        class_sets[name] = names
        report["jars"][name] = {
            "bytes": path.stat().st_size,
            "sha256": digest(path),
            "classes": len(names),
            "qianji_classes": sum(n.startswith("com/mutangtech/qianji/") for n in names),
        }
    for name, full in (("classes.jar", "full-classes.jar"), ("classes2.jar", "full-classes2.jar")):
        report["jars"][full]["classes_added_vs_partial"] = len(class_sets[full] - class_sets[name])
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
