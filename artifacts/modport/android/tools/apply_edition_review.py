#!/usr/bin/env python3
"""Apply visually checked, console-specific replacements to the pinned cover data."""
import argparse
import hashlib
import json
import pathlib
import shutil

parser = argparse.ArgumentParser()
parser.add_argument("review", type=pathlib.Path)
parser.add_argument("registry", type=pathlib.Path)
parser.add_argument("--fixtures", type=pathlib.Path, required=True)
parser.add_argument("--remove", default="")
args = parser.parse_args()
records = json.loads(args.review.read_text())
if any(not item["ok"] for item in records):
    raise SystemExit("Review contains unavailable images; do not approve them.")
updates = {item["id"]: item["url"] for item in records}
removed = set(filter(None, args.remove.split(",")))
lines = args.registry.read_text().splitlines()
result = []
for line in lines:
    key = line.split("=", 1)[0]
    if key in removed:
        continue
    if key in updates:
        result.append(key + "=" + updates.pop(key))
    else:
        result.append(line)
result.extend(key + "=" + url for key, url in updates.items())
args.registry.write_text("\n".join(result) + "\n")
args.fixtures.mkdir(parents=True, exist_ok=True)
for item in records:
    name = hashlib.sha256(item["url"].encode()).hexdigest() + ".image"
    shutil.copyfile(item["path"], args.fixtures / name)
print("Applied", len(records), "reviewed original-edition covers.")
