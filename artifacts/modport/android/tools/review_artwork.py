#!/usr/bin/env python3
"""Make numbered contact sheets for human review; never auto-approve artwork."""
import concurrent.futures
import hashlib
import json
import pathlib
import subprocess
import sys
import urllib.request

catalog = pathlib.Path(sys.argv[1])
output = pathlib.Path(sys.argv[2])
output.mkdir(parents=True, exist_ok=True)
ports = json.loads(catalog.read_text())["ports"]
entries = [
    {"id": p["id"], "name": p["game"], "url": p["art"]["igdb_cover"]}
    for p in ports if p.get("art", {}).get("igdb_cover")
]


def download(item):
    path = output / (hashlib.sha256(item["url"].encode()).hexdigest() + ".image")
    item["path"] = str(path)
    try:
        if not path.exists():
            request = urllib.request.Request(item["url"], headers={"User-Agent": "Modport/0.8.3"})
            with urllib.request.urlopen(request, timeout=20) as response:
                path.write_bytes(response.read(6 * 1024 * 1024))
        item["ok"] = True
    except Exception as error:
        item["ok"] = False
        item["error"] = str(error)
    return item


with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
    entries = list(pool.map(download, entries))
(output / "manifest.json").write_text(json.dumps(entries, indent=2))
print("Downloaded", sum(e["ok"] for e in entries), "of", len(entries), flush=True)
for offset in range(0, len(entries), 48):
    tiles = []
    for index, item in enumerate(entries[offset:offset + 48], offset):
        if not item["ok"]:
            continue
        tile = output / (str(index) + "-tile.jpg")
        subprocess.run([
            "magick", item["path"], "-thumbnail", "142x188", "-background", "#141922",
            "-gravity", "center", "-extent", "154x192", "-gravity", "south", "-splice", "0x32",
            "-font", "DejaVu-Sans", "-fill", "white", "-pointsize", "10",
            "-annotate", "+0+15", str(index) + " " + item["id"][:22],
            "-annotate", "+0+3", item["name"][:25], str(tile)
        ], check=True)
        tiles.append(str(tile))
    if tiles:
        sheet = output / ("sheet-%02d.jpg" % (offset // 48))
        subprocess.run(["montage", "-font", "DejaVu-Sans", *tiles, "-tile", "6x", "-geometry", "+2+2",
                        "-background", "#141922", str(sheet)], check=True)
        print(sheet, flush=True)
