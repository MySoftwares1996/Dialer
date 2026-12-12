"""Find a view in a uiautomator dump: prints "x y" of its centre, or (with --list) every label on screen."""
import re
import sys
import xml.etree.ElementTree as ET

path, want = sys.argv[1], sys.argv[2]
try:
    nodes = list(ET.parse(path).iter('node'))
except Exception:  # empty / partial dump while the screen is changing
    sys.exit(0)

if want == '--list':
    seen = []
    for n in nodes:
        for attr in ('content-desc', 'text'):
            v = (n.get(attr) or '').strip()
            if v and v not in seen:
                seen.append(v)
    print(' | '.join(seen)[:1500])
    sys.exit(0)

for attr in ('content-desc', 'text'):
    hit = next((n for n in nodes if (n.get(attr) or '').strip().lower() == want.lower()), None)
    if hit is not None:
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', hit.get('bounds')))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
