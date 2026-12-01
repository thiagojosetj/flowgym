#!/usr/bin/env python3
"""Renders the muscle map as one SVG sheet, for reviewing the artwork.

    python3 tools/preview_musclemap.py [saida.svg]
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import musclemap as m

BODY_COLOR = "#6F7977"
HIGHLIGHT = "#006B5A"
SCALE = 0.56
COLUMNS = 7


def figure(x, y, side, region_paths, paired, label):
    hint = m.FRONT_HINT if side == "front" else m.BACK_HINT
    out = [f'<g transform="translate({x},{y}) scale({SCALE})">']
    out += [f'<path d="{p}" fill="{BODY_COLOR}" fill-opacity="0.22"/>' for p in m.SILHOUETTE_PATHS]
    out += [f'<path d="{p}" fill="none" stroke="{BODY_COLOR}" stroke-opacity="0.72" '
            f'stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"/>'
            for p in m.BODY_OUTLINES]
    out += [f'<path d="{p}" fill="none" stroke="{BODY_COLOR}" stroke-opacity="0.48" '
            f'stroke-width="1.0" stroke-linecap="round"/>' for p in hint]
    for path, is_paired in zip(region_paths, paired):
        out.append(f'<path d="{path}" fill="{HIGHLIGHT}" fill-opacity="0.90" '
                   f'stroke="{HIGHLIGHT}" stroke-width="0.7" stroke-linejoin="round"/>')
        if is_paired:
            out.append(f'<g transform="translate({m.VIEW_W},0) scale(-1,1)">'
                       f'<path d="{path}" fill="{HIGHLIGHT}" fill-opacity="0.90" '
                       f'stroke="{HIGHLIGHT}" stroke-width="0.7" stroke-linejoin="round"/></g>')
    out.append("</g>")
    cx = x + (m.VIEW_W * SCALE) / 2
    base = y + m.VIEW_H * SCALE
    out.append(f'<text x="{cx}" y="{base + 16}" text-anchor="middle" '
               f'font-family="system-ui,sans-serif" font-size="11" fill="#444">{label}</text>')
    out.append(f'<text x="{cx}" y="{base + 29}" text-anchor="middle" '
               f'font-family="system-ui,sans-serif" font-size="9" fill="#888">'
               f'{"frente" if side == "front" else "costas"}</text>')
    return out


def main(destination):
    cells = [("front", [], [], "silhueta (frente)"), ("back", [], [], "silhueta (costas)")]
    for code in sorted(m.GROUP_SIDE):
        side, paths, paired = m.group_region(code)
        cells.append((side, paths, paired, f"[grupo] {code}"))
    cells += [(side, paths, [is_paired] * len(paths), code)
              for code, (side, paths, is_paired) in sorted(m.REGIONS.items())]

    cell_w = m.VIEW_W * SCALE + 26
    cell_h = m.VIEW_H * SCALE + 42
    rows = (len(cells) + COLUMNS - 1) // COLUMNS
    width = COLUMNS * cell_w + 20
    height = rows * cell_h + 50

    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
           f'viewBox="0 0 {width} {height}">',
           f'<rect width="{width}" height="{height}" fill="#FBFBFD"/>',
           f'<text x="16" y="26" font-family="system-ui,sans-serif" font-size="14" fill="#222" '
           f'font-weight="600">FlowGym — mapa muscular: {len(m.GROUP_SIDE)} grupos + '
           f'{len(m.REGIONS)} subgrupos</text>']
    for index, (side, paths, paired, label) in enumerate(cells):
        row, column = divmod(index, COLUMNS)
        svg += figure(20 + column * cell_w, 42 + row * cell_h, side, paths, paired, label)
    svg.append("</svg>")

    with open(destination, "w", encoding="utf-8") as handle:
        handle.write("\n".join(svg))
    print(f"{destination}: {len(m.GROUP_SIDE)} grupos + {len(m.REGIONS)} subgrupos, "
          f"{os.path.getsize(destination)} bytes")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "musclemap-preview.svg")
