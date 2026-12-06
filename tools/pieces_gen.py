#!/usr/bin/env python3
"""Генератор набора фигур Argus: SVG (для просмотра) и Android VectorDrawable (для приложения).
Сетка 45×45, основание фигур на y≈39."""
import os, sys

def circle(cx, cy, r):
    return f"M{cx-r},{cy} a{r},{r} 0 1,0 {2*r},0 a{r},{r} 0 1,0 {-2*r},0 Z"

def rrect(x, y, w, h, r):
    return (f"M{x+r},{y} H{x+w-r} A{r},{r} 0 0 1 {x+w},{y+r} V{y+h-r} A{r},{r} 0 0 1 {x+w-r},{y+h} "
            f"H{x+r} A{r},{r} 0 0 1 {x},{y+h-r} V{y+r} A{r},{r} 0 0 1 {x+r},{y} Z")

BASE = rrect(9.5, 35, 26, 4.5, 1.8)
PLINTH = rrect(12, 31.5, 21, 3.8, 1.2)

# Каждая фигура: список слоёв (path, роль). Роли: body — основная заливка, shade — тень, detail — линия-деталь, dot — точка
PIECES = {
    "p": [
        ("M15.5,33.5 C16.5,28.5 19,25.5 19.6,22.5 H25.4 C26,25.5 28.5,28.5 29.5,33.5 Z", "body"),
        (rrect(16.5, 19.6, 12, 3.4, 1.6), "body"),
        (circle(22.5, 14.2, 5.8), "body"),
        (rrect(11, 33, 23, 6, 2.2), "body"),
    ],
    "r": [
        (BASE, "body"),
        (PLINTH, "body"),
        ("M15,31.5 L15.8,17.5 H29.2 L30,31.5 Z", "body"),
        (rrect(13, 13.6, 19, 3.9, 1), "body"),
        ("M13,13.6 V7.5 H17.3 V10.3 H20.6 V7.5 H24.4 V10.3 H27.7 V7.5 H32 V13.6 Z", "body"),
        ("M17,21.5 H28", "detail"),
    ],
    "n": [
        (BASE, "body"),
        ("M14.5,35 C14.2,30 16.5,27 19.8,24.6 C17.4,24.6 14.6,25.6 12.6,27.6 C11,29.1 8.6,28.7 8,26.7 "
         "C7.5,24.9 8.3,23.2 9.8,21.7 C12.6,18.9 14.6,15.8 16,12.8 C16.8,11.1 17.6,9.8 18.7,8.9 L19,5.2 "
         "L21.7,7.6 C28,8.1 33.4,13 35,19.8 C36.2,25.2 35.6,30.4 34.6,35 Z", "body"),
        ("M22,8.2 C27.5,9.8 31.3,14.3 32.6,20.6 C33.5,25 33.2,29.5 32.4,33.5", "detail"),
        (circle(16.6, 15.6, 1.15), "dot"),
        (circle(9.9, 25.2, 0.8), "dot"),
    ],
    "b": [
        (BASE, "body"),
        ("M17.2,32.6 L15.8,35 H29.2 L27.8,32.6 Z", "body"),
        (rrect(15.2, 29.6, 14.6, 3.2, 1.5), "body"),
        ("M22.5,9.6 C17.3,13.4 14.8,18.4 14.8,22.8 C14.8,27.2 17.8,29.7 22.5,29.7 C27.2,29.7 30.2,27.2 30.2,22.8 "
         "C30.2,18.4 27.7,13.4 22.5,9.6 Z", "body"),
        (circle(22.5, 7.4, 2.4), "body"),
        ("M26.2,15.2 L21.4,21.8", "detail"),
    ],
    "q": [
        (BASE, "body"),
        ("M12.3,35 L10.6,20.8 L16.6,27.2 L16.2,16.6 L21.1,26 L22.5,14.4 L23.9,26 L28.8,16.6 L28.4,27.2 "
         "L34.4,20.8 L32.7,35 Z", "body"),
        (rrect(12.3, 30.6, 20.4, 4.4, 1.2), "body"),
        (circle(10.6, 19.2, 2.1), "body"),
        (circle(16.2, 14.9, 2.1), "body"),
        (circle(22.5, 12.6, 2.2), "body"),
        (circle(28.8, 14.9, 2.1), "body"),
        (circle(34.4, 19.2, 2.1), "body"),
    ],
    "k": [
        (BASE, "body"),
        ("M12.3,35 C11.2,29.5 9.3,24.6 11.8,20.9 C14.8,16.7 19.6,18.4 22.5,22.8 C25.4,18.4 30.2,16.7 33.2,20.9 "
         "C35.7,24.6 33.8,29.5 32.7,35 Z", "body"),
        ("M22.5,22.8 C21.2,20.4 20.4,18.4 20.4,16.6 C20.4,15 21.3,14 22.5,13.4 C23.7,14 24.6,15 24.6,16.6 "
         "C24.6,18.4 23.8,20.4 22.5,22.8 Z", "body"),
        (rrect(12.3, 30.6, 20.4, 4.4, 1.2), "body"),
        ("M21.2,4.8 H23.8 V7.4 H26.4 V10 H23.8 V13.4 H21.2 V10 H18.6 V7.4 H21.2 Z", "body"),
    ],
}

COLORS = {
    "w": {"fill": "#FFFFFF", "stroke": "#312E2B", "detail": "#312E2B", "dot": "#312E2B"},
    "b": {"fill": "#45423E", "stroke": "#191816", "detail": "#9A968F", "dot": "#E8E6E1"},
}
STROKE_W = 1.5

def svg_piece(color, kind, x=0, y=0, scale=1.0):
    c = COLORS[color]
    out = [f'<g transform="translate({x},{y}) scale({scale})">']
    for d, role in PIECES[kind]:
        if role == "body":
            out.append(f'<path d="{d}" fill="{c["fill"]}" stroke="{c["stroke"]}" stroke-width="{STROKE_W}" stroke-linejoin="round" stroke-linecap="round"/>')
        elif role == "detail":
            out.append(f'<path d="{d}" fill="none" stroke="{c["detail"]}" stroke-width="1.3" stroke-linecap="round"/>')
        else:
            out.append(f'<path d="{d}" fill="{c["dot"]}"/>')
    out.append("</g>")
    return "\n".join(out)

def android_xml(color, kind):
    c = COLORS[color]
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             f'<!-- Фигура Argus: {color}{kind}. Сгенерировано pieces/gen.py -->',
             '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             '    android:width="45dp" android:height="45dp"',
             '    android:viewportWidth="45" android:viewportHeight="45">']
    for d, role in PIECES[kind]:
        if role == "body":
            lines.append(f'    <path android:fillColor="{c["fill"]}" android:strokeColor="{c["stroke"]}" '
                         f'android:strokeWidth="{STROKE_W}" android:strokeLineJoin="round" android:strokeLineCap="round" '
                         f'android:pathData="{d}" />')
        elif role == "detail":
            lines.append(f'    <path android:fillColor="#00000000" android:strokeColor="{c["detail"]}" '
                         f'android:strokeWidth="1.3" android:strokeLineCap="round" android:pathData="{d}" />')
        else:
            lines.append(f'    <path android:fillColor="{c["dot"]}" android:pathData="{d}" />')
    lines.append('</vector>')
    return "\n".join(lines) + "\n"

if __name__ == "__main__":
    res_dir = sys.argv[1]
    for color in "wb":
        for kind in "prnbqk":
            with open(os.path.join(res_dir, f"piece_{color}{kind}.xml"), "w") as f:
                f.write(android_xml(color, kind))
    # фрагмент SVG для холста: два ряда фигур на доске
    order = "kqrbnp"
    cells = []
    sq = 90
    for row, color in enumerate("wb"):
        for col, kind in enumerate(order):
            light = (row + col) % 2 == 0
            x, y = col * sq, row * sq
            cells.append(f'<rect x="{x}" y="{y}" width="{sq}" height="{sq}" fill="{"#EEEED2" if light else "#769656"}"/>')
            cells.append(svg_piece(color, kind, x + 2, y + 2, (sq - 4) / 45))
    with open(os.path.join(os.path.dirname(__file__), "board.svg"), "w") as f:
        f.write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {6*sq} {2*sq}" width="{6*sq}" height="{2*sq}">\n' + "\n".join(cells) + "\n</svg>\n")
    print("ok")
