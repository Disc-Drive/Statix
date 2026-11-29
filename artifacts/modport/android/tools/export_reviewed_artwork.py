#!/usr/bin/env python3
"""Export a completed manual contact-sheet review as pinned Android resources.

Run only after inspecting every sheet. Rejected indices refer to that manifest,
not live catalog positions. The app never treats unseen catalog URLs as approved.
"""
import argparse
import json
import os
import pathlib
import shutil

parser = argparse.ArgumentParser()
parser.add_argument("manifest", type=pathlib.Path)
parser.add_argument("output", type=pathlib.Path)
parser.add_argument("--reject-indices", required=True)
parser.add_argument("--fixtures", type=pathlib.Path)
args = parser.parse_args()
rejected = {int(value) for value in args.reject_indices.split(",") if value.strip()}
entries = json.loads(args.manifest.read_text())
approved = [entry for i, entry in enumerate(entries) if i not in rejected and entry["ok"]]
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_text(
    "# Manually reviewed English covers; exact image URLs, not regional defaults.\n"
    "# Regenerate only after reviewing the complete contact-sheet manifest.\n"
    + "".join(entry["id"] + "=" + entry["url"] + "\n" for entry in approved)
)
if args.fixtures:
    args.fixtures.mkdir(parents=True, exist_ok=True)
    for entry in approved:
        source = pathlib.Path(entry["path"])
        destination = args.fixtures / source.name
        if not destination.exists():
            try:
                os.link(source, destination)
            except OSError:
                shutil.copyfile(source, destination)
print("Exported", len(approved), "reviewed English covers;", len(rejected), "excluded.")
