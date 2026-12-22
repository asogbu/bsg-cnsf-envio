#!/usr/bin/env python3
"""Generates assets/icon.png (1024x1024): Bienseguro emblem + padlock + "CNSF". Uses headless Chrome."""
import subprocess, sys
from pathlib import Path
HERE = Path(__file__).resolve().parent
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
ROJO, ROJO_OSC = "#A82A20", "#7A1710"
html = f"""<!doctype html><html><head><meta charset="utf-8"><style>html,body{{margin:0;background:transparent}}</style></head><body>
<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">
 <defs>
  <clipPath id="t"><rect x="100" y="100" width="824" height="824" rx="190"/></clipPath>
  <linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{ROJO}"/><stop offset="1" stop-color="{ROJO_OSC}"/></linearGradient>
  <filter id="s" x="-10%" y="-10%" width="120%" height="125%"><feDropShadow dx="0" dy="16" stdDeviation="18" flood-color="#000" flood-opacity="0.28"/></filter>
 </defs>
 <rect x="100" y="100" width="824" height="824" rx="190" fill="#fff" filter="url(#s)"/>
 <g clip-path="url(#t)">
  <rect x="100" y="100" width="824" height="824" fill="#fff"/>
  <image href="emblem.png" x="292" y="130" width="440" height="440"/>
  <rect x="100" y="590" width="824" height="334" fill="url(#g)"/>
  <!-- padlock -->
  <g transform="translate(167 665)">
   <path d="M30 70 V42 a50 50 0 0 1 100 0 V70" fill="none" stroke="#fff" stroke-width="26" stroke-linecap="round"/>
   <rect x="0" y="62" width="160" height="124" rx="26" fill="#fff"/>
   <circle cx="80" cy="112" r="16" fill="{ROJO_OSC}"/><rect x="73" y="118" width="14" height="38" rx="6" fill="{ROJO_OSC}"/>
  </g>
  <text x="364" y="826" font-family="Helvetica Neue, Arial, sans-serif" font-weight="800" font-size="180" fill="#fff" letter-spacing="2">CNSF</text>
 </g>
</svg></body></html>"""
h = HERE / "_icon.html"
h.write_text(html, encoding="utf-8")
out = HERE / "icon.png"
r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--default-background-color=00000000",
                    "--window-size=1024,1024", f"--screenshot={out}", h.as_uri()], capture_output=True, text=True)
h.unlink()
if not out.is_file():
    sys.exit(r.stderr)
print(out)
