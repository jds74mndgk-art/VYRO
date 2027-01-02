#!/usr/bin/env python3
"""Traces vyro_logo_original.jpeg into vyro_logo.svg, the Android vector and the launch animation.

Needs Pillow, numpy and opencv-python-headless. Pass a path to also write a PNG preview.
"""
import json
import sys

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

from make_brand_assets import RES, ROOT, load_mark

STOPS = 7


def contours(mask, epsilon):
    """Outlines grouped per shape: the outer contour followed by its holes."""
    found, tree = cv2.findContours(mask, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
    shapes = []
    for i, contour in enumerate(found):
        if tree[0][i][3] >= 0 or cv2.contourArea(contour) < 200:
            continue
        rings, child = [i], tree[0][i][2]
        while child >= 0:
            rings.append(child)
            child = tree[0][child][0]
        shapes.append([cv2.approxPolyDP(found[r], epsilon, True)[:, 0].astype(float) for r in rings])
    return shapes


def gradient(rgb, mask):
    """Fits a linear gradient to the colours inside mask: start, end and colour stops."""
    ys, xs = np.nonzero(mask)
    colours = rgb[ys, xs].astype(float)
    design = np.c_[xs, ys, np.ones(len(xs))]
    direction = np.linalg.lstsq(design, colours[:, 1], rcond=None)[0][:2]
    direction /= np.linalg.norm(direction)
    centre = np.array([xs.mean(), ys.mean()])
    t = (xs - centre[0]) * direction[0] + (ys - centre[1]) * direction[1]
    edges = np.linspace(t.min(), t.max(), STOPS + 1)
    stops = []
    for i in range(STOPS):
        inside = (t >= edges[i]) & (t <= edges[i + 1])
        if inside.any():
            stops.append((i / (STOPS - 1), np.median(colours[inside], axis=0).round().astype(int)))
    # Stops sit at the band centres.
    half = (edges[1] - edges[0]) / 2
    return centre + direction * (t.min() + half), centre + direction * (t.max() - half), stops


def trace():
    mark = load_mark()
    big = mark.resize((mark.width * 2, mark.height * 2), Image.LANCZOS)
    pixels = np.array(big)
    mask = (pixels[..., 3] > 127).astype(np.uint8) * 255
    areas = []
    for rings in contours(mask, 1.6):
        area = np.zeros_like(mask)
        cv2.fillPoly(area, [r.astype(np.int32) for r in rings], 255)
        areas.append((rings, area & mask))
    # The yellow swoosh on the largest shape does not fit that shape's gradient, so it is drawn on top.
    largest = max(areas, key=lambda a: np.count_nonzero(a[1]))[1]
    yellow = ((pixels[..., 1] > 135) & (largest > 0)).astype(np.uint8) * 255
    yellow = cv2.morphologyEx(yellow, cv2.MORPH_OPEN, np.ones((5, 5), np.uint8))
    shapes, overlays = [], []
    for rings, area in areas:
        shapes.append((rings, area & ~yellow))
    for rings in contours(yellow, 1.6):
        area = np.zeros_like(mask)
        cv2.fillPoly(area, [r.astype(np.int32) for r in rings], 255)
        if np.count_nonzero(area) > 2000:
            overlays.append((rings, area & yellow))
    shapes = [(rings, *gradient(pixels[..., :3], area)) for rings, area in shapes + overlays]
    shapes = [([r / 2 for r in rings], start / 2, end / 2, stops) for rings, start, end, stops in shapes]
    return shapes, mark.size


def path(rings, dx=0, dy=0):
    return "".join("M" + "L".join(f"{x + dx:.1f},{y + dy:.1f}" for x, y in ring) + "Z" for ring in rings)


def hexed(colour):
    return "#" + "".join(f"{c:02X}" for c in colour)


def write_svg(shapes, size):
    defs, body = "", ""
    for i, (rings, start, end, stops) in enumerate(shapes):
        colours = "".join(f'<stop offset="{o:.3f}" stop-color="{hexed(c)}"/>' for o, c in stops)
        defs += (f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="{start[0]:.1f}" y1="{start[1]:.1f}" '
                 f'x2="{end[0]:.1f}" y2="{end[1]:.1f}">{colours}</linearGradient>')
        body += f'<path fill="url(#g{i})" fill-rule="evenodd" d="{path(rings)}"/>'
    (ROOT / "assets/brand/vyro_logo.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size[0]} {size[1]}"><defs>{defs}</defs>{body}</svg>\n')


def write_vector(shapes, size):
    side = max(size)
    dx, dy = (side - size[0]) / 2, (side - size[1]) / 2
    out = ('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
           '    xmlns:aapt="http://schemas.android.com/aapt"\n    android:width="108dp" android:height="108dp"\n'
           f'    android:viewportWidth="{side}" android:viewportHeight="{side}">\n')
    for rings, start, end, stops in shapes:
        items = "".join(f'                <item android:offset="{o:.3f}" android:color="{hexed(c)}" />\n' for o, c in stops)
        out += (f'    <path android:fillType="evenOdd" android:pathData="{path(rings, dx, dy)}">\n'
                '        <aapt:attr name="android:fillColor">\n'
                f'            <gradient android:type="linear" android:startX="{start[0] + dx:.1f}" android:startY="{start[1] + dy:.1f}"\n'
                f'                android:endX="{end[0] + dx:.1f}" android:endY="{end[1] + dy:.1f}">\n{items}'
                '            </gradient>\n        </aapt:attr>\n    </path>\n')
    (RES / "drawable/vyro_logo.xml").write_text(out + "</vector>\n")


def still(value):
    return {"a": 0, "k": value}


def moving(*keys):
    ease = {"o": {"x": [0.42], "y": [0]}, "i": {"x": [0.58], "y": [1]}}
    return {"a": 1, "k": [{"t": t, "s": v if isinstance(v, list) else [v], **(ease if i + 1 < len(keys) else {})}
                          for i, (t, v) in enumerate(keys)]}


def outline(ring):
    zero = [[0, 0]] * len(ring)
    return {"ty": "sh", "ks": still({"c": True, "v": ring.round(1).tolist(), "i": zero, "o": zero})}


def group(items):
    transform = {"ty": "tr", "p": still([0, 0]), "a": still([0, 0]), "s": still([100, 100]), "r": still(0), "o": still(100)}
    return {"ty": "gr", "it": items + [transform]}


def layer(index, name, groups, anchor, position, scale, opacity):
    return {"ddd": 0, "ind": index, "ty": 4, "nm": name, "sr": 1, "ao": 0, "ip": 0, "op": 72, "st": 0, "bm": 0,
            "ks": {"a": still(anchor), "p": position, "s": scale, "o": opacity, "r": still(0)}, "shapes": groups}


def write_animation(shapes, size):
    mark = []
    for rings, start, end, stops in reversed(shapes):  # Lottie paints the first group on top
        ramp = [round(v, 4) for o, c in stops for v in (o, *(c / 255))]
        fill = {"ty": "gf", "o": still(100), "r": 2, "t": 1, "s": still(start.round(1).tolist()),
                "e": still(end.round(1).tolist()), "g": {"p": len(stops), "k": still(ramp)}}
        mark.append(group([outline(r) for r in rings] + [fill]))

    font = ImageFont.truetype(str(RES / "font/dm_sans_variable.ttf"), 400)
    font.set_variation_by_axes([14, 800])
    text = Image.new("L", (1600, 600))
    ImageDraw.Draw(text).text((100, 50), "VYRO", font=font, fill=255)
    text = text.crop(text.getbbox())
    padded = np.pad(np.array(text), 4)
    white = {"ty": "fl", "o": still(100), "r": 2, "c": still([0.961, 0.965, 0.98, 1])}
    letters = [group([outline(r) for r in rings] + [white])
               for rings in contours((padded > 127).astype(np.uint8) * 255, 0.8)]

    # On a 1000 unit canvas: starts at the system splash icon's size, then moves up to make room for the name.
    start, end = 682 / size[0] * 100, 420 / size[0] * 100
    name_scale = 380 / text.width * 100
    layers = [
        layer(1, "Mark", mark, [size[0] / 2, size[1] / 2], moving((0, [500, 500]), (30, [500, 400])),
              moving((0, [start, start]), (30, [end, end])), still(100)),
        layer(2, "VYRO", letters, [padded.shape[1] / 2, padded.shape[0] / 2], moving((26, [500, 670]), (48, [500, 640])),
              still([name_scale, name_scale]), moving((26, 0), (48, 100))),
    ]
    animation = {"v": "5.7.0", "fr": 60, "ip": 0, "op": 72, "w": 1000, "h": 1000, "nm": "VYRO launch",
                 "ddd": 0, "assets": [], "layers": layers}
    (RES / "raw/splash.json").write_text(json.dumps(animation, separators=(",", ":")))


def write_preview(shapes, size, target):
    """The traced shapes on the app background, for checking by eye."""
    height, width = size[1] + 160, size[0] + 160
    canvas = np.full((height, width, 3), (7, 8, 12), float)
    ys, xs = np.mgrid[0:height, 0:width]
    for rings, start, end, stops in shapes:
        area = np.zeros((height * 4, width * 4), np.uint8)
        cv2.fillPoly(area, [((r + 80) * 4).astype(np.int32) for r in rings], 255)
        alpha = cv2.resize(area, (width, height), interpolation=cv2.INTER_AREA)[..., None] / 255
        axis = end - start
        t = ((xs - 80 - start[0]) * axis[0] + (ys - 80 - start[1]) * axis[1]) / (axis @ axis)
        paint = np.stack([np.interp(t, [o for o, _ in stops], [c[i] for _, c in stops]) for i in range(3)], axis=-1)
        canvas = canvas * (1 - alpha) + paint * alpha
    Image.fromarray(canvas.round().astype(np.uint8)).save(target)


def main():
    shapes, size = trace()
    write_svg(shapes, size)
    write_vector(shapes, size)
    write_animation(shapes, size)
    if len(sys.argv) > 1:
        write_preview(shapes, size, sys.argv[1])


if __name__ == "__main__":
    main()
