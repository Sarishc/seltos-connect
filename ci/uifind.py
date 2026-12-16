#!/usr/bin/env python3
"""Print the centre "x y" of the first on-screen node whose text or content-desc matches a regex
(case-insensitive) in a uiautomator dump. Exit 1 if none.
Usage: uifind.py dump.xml REGEX [--lowest] [--class]
  --lowest: the match nearest the bottom, e.g. the nav bar
  --class:  match the node's class (e.g. EditText) instead of its text"""
import re
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(2)
pat = re.compile(sys.argv[2], re.I)
lowest = "--lowest" in sys.argv
by_class = "--class" in sys.argv
hits = []
for n in root.iter("node"):
    label = n.get("class", "") if by_class else (n.get("text") or n.get("content-desc") or "")
    if not label or not pat.search(label):
        continue
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if not hits:
    sys.exit(1)
x, y = max(hits, key=lambda h: h[1]) if lowest else hits[0]
print(x, y)
