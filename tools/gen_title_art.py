#!/usr/bin/env python3
"""DenezoEsp ana menü resmi (orijinal çizim) -> title_art.txt (renk bloklari).
Cikti: src/main/resources/assets/denezoesp/title_art.txt
  P <idx> <rrggbb> <wavy 0/1>      palet
  R <x> <y> <w> <h> <idx>           sabit dikdortgen
  W <y> <x> <w> <idx>               dalgalanan sac (satir satir)
Calistirma: python3 tools/gen_title_art.py [onizleme.png]
"""
import sys, os
from PIL import Image, ImageDraw

W, H, SS = 384, 216, 6
PAL = [  # idx, hex, wavy
    (0, 'a79ae4', 0),   # arka plan (cizilmez, gradient elle)
    (1, 'b9aeee', 0),   # arka plan daire
    (2, 'f3c6c9', 0),   # ten
    (3, 'e3a9b4', 0),   # ten golge
    (4, '1d0f45', 1),   # arka sac koyu
    (5, '2e1a63', 1),   # arka sac orta
    (6, '4a2f8a', 1),   # sac parlak
    (7, '1d0f45', 0),   # on sac koyu
    (8, '2e1a63', 0),   # on sac orta
    (9, '140c2e', 0),   # tisort
    (10, '241647', 0),  # tisort ayrinti
    (11, '1b0c3d', 0),  # goz koyu
    (12, '5a37b8', 0),  # iris
    (13, 'ffffff', 0),  # parlama
    (14, 'eea0ae', 0),  # allik
    (15, 'd77f93', 0),  # dudak
    (16, 'ff7fb0', 0),  # toka
    (17, 'c9bff5', 0),  # arka plan parlak nokta
]

def spline(pts, n=14, closed=True):
    out = []
    m = len(pts)
    rng = range(m) if closed else range(m - 1)
    for i in rng:
        p0, p1, p2, p3 = pts[(i - 1) % m], pts[i], pts[(i + 1) % m], pts[(i + 2) % m]
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * ((2 * p1[j]) + (-p0[j] + p2[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t * t + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * t ** 3) for j in range(2)))
    return out

def build():
    im = Image.new('P', (W * SS, H * SS), 0)
    pal = []
    for _, h, _w in PAL: pal += [int(h[i:i + 2], 16) for i in (0, 2, 4)]
    im.putpalette(pal + [0] * (768 - len(pal)))
    d = ImageDraw.Draw(im)
    S = lambda pts: [(x * SS, y * SS) for x, y in pts]
    poly = lambda pts, c, sm=True: d.polygon(S(spline(pts) if sm else pts), fill=c)
    ell = lambda cx, cy, rx, ry, c: d.ellipse([(cx - rx) * SS, (cy - ry) * SS, (cx + rx) * SS, (cy + ry) * SS], fill=c)

    ell(268, 112, 100, 100, 1)                                  # arka daire
    for cx, cy, r in [(60, 40, 3), (110, 150, 2), (40, 120, 2), (170, 60, 2), (150, 180, 3), (95, 90, 2)]:
        ell(cx, cy, r, r, 17)
    # arka sac (dalgalanacak)
    poly([(228, 52), (262, 32), (302, 40), (330, 68), (344, 112), (338, 152), (322, 176), (310, 164), (298, 170), (286, 150), (250, 150), (226, 142), (212, 108), (214, 76)], 4)
    poly([(306, 120), (330, 118), (338, 152), (322, 176), (310, 164), (298, 170), (290, 150), (300, 136)], 5)
    poly([(214, 112), (226, 142), (206, 168), (196, 150), (204, 126)], 5)
    d.polygon(S(spline([(236, 42), (262, 33), (292, 38), (314, 54), (292, 50), (262, 46), (240, 54)])), fill=6)
    # govde
    poly([(190, 216), (204, 182), (236, 164), (262, 160), (292, 164), (324, 178), (352, 176), (384, 188), (384, 216)], 9)
    poly([(236, 164), (262, 160), (292, 164), (274, 180), (250, 178)], 10)
    # boyun
    poly([(250, 140), (284, 140), (290, 164), (262, 174), (242, 164)], 3)
    poly([(250, 140), (284, 140), (282, 152), (254, 154)], 3)
    # yuz
    poly([(238, 70), (262, 62), (290, 70), (302, 98), (297, 126), (279, 146), (258, 151), (240, 142), (231, 118), (231, 92)], 2)
    ell(246, 120, 8, 4, 14); ell(288, 122, 8, 4, 14)
    # gozler
    for cx, cy, sc in [(248, 102, 1.0), (284, 104, 0.92)]:
        ell(cx, cy, 8 * sc, 10.5 * sc, 11)
        ell(cx, cy + 1, 6 * sc, 8.5 * sc, 12)
        ell(cx, cy + 2, 3 * sc, 5 * sc, 11)
        ell(cx - 2.4 * sc, cy - 3 * sc, 2.2 * sc, 2.6 * sc, 13)
        ell(cx + 2.2 * sc, cy + 5 * sc, 1.1 * sc, 1.1 * sc, 13)
    d.line(S([(236, 90), (246, 87), (258, 90)]), fill=7, width=int(1.6 * SS))
    d.line(S([(272, 91), (284, 88), (296, 92)]), fill=7, width=int(1.6 * SS))
    ell(268, 118, 1.2, 1.2, 3)
    d.arc([260 * SS, 124 * SS, 276 * SS, 134 * SS], 20, 160, fill=15, width=int(1.6 * SS))
    # on sac: kakul
    poly([(226, 76), (232, 52), (262, 42), (296, 50), (306, 78), (298, 72), (290, 90), (280, 70), (268, 88), (256, 68), (246, 88), (240, 72), (234, 90), (230, 84)], 7, False)
    poly([(250, 46), (276, 46), (296, 52), (284, 60), (262, 56)], 8)
    poly([(226, 76), (234, 92), (232, 124), (222, 146), (206, 112), (214, 84)], 7)
    poly([(306, 78), (302, 98), (306, 130), (320, 152), (326, 112), (318, 86)], 7)
    poly([(222, 100), (228, 100), (226, 130), (222, 140)], 8, False)
    ell(300, 58, 4, 3, 16); ell(300, 58, 1.5, 1.2, 13)           # toka
    return im

def export(im, out):
    px = im.load()
    rows = [[px[x * SS + SS // 2, y * SS + SS // 2] for x in range(W)] for y in range(H)]
    # downsample: cogunluk (daha yumusak kenar)
    small = im.resize((W, H), Image.LANCZOS)
    pal = im.getpalette()
    def nearest(rgb):
        best, bi = 10 ** 9, 0
        for i, (_, h, _w) in enumerate(PAL):
            c = tuple(int(h[k:k + 2], 16) for k in (0, 2, 4))
            dd = sum((a - b) ** 2 for a, b in zip(rgb, c))
            if dd < best: best, bi = dd, i
        return bi
    # AA'li kucultme icin once RGB kopya
    rgb = im.convert('RGB').resize((W, H), Image.LANCZOS)
    rp = rgb.load()
    grid = [[nearest(rp[x, y]) for x in range(W)] for y in range(H)]
    wavy = {i for i, _h, w in PAL if w}
    lines = ['# DenezoEsp ana menu resmi (tools/gen_title_art.py)', f'S {W} {H}']
    for i, h, w in PAL: lines.append(f'P {i} {h} {w}')
    # sabit: arka plan(0) disindaki her sey, dikey birlestirme
    open_r = {}
    rects = []
    for y in range(H):
        cur = {}
        x = 0
        while x < W:
            c = grid[y][x]
            if c == 0: x += 1; continue
            x0 = x
            while x < W and grid[y][x] == c: x += 1
            cur[(x0, x - x0, c)] = True
        for k in list(open_r):
            if k not in cur:
                rects.append((k[0], open_r[k], k[1], y - open_r[k], k[2])); del open_r[k]
        for k in cur:
            if k not in open_r: open_r[k] = y
    for k, y0 in open_r.items(): rects.append((k[0], y0, k[1], H - y0, k[2]))
    for r in rects: lines.append('R %d %d %d %d %d' % r)
    nw = 0
    for y in range(H):
        x = 0
        while x < W:
            c = grid[y][x]
            if c not in wavy: x += 1; continue
            x0 = x
            while x < W and grid[y][x] == c: x += 1
            lines.append(f'W {y} {x0} {x - x0} {c}'); nw += 1
    open(out, 'w').write('\n'.join(lines) + '\n')
    prev = Image.new('RGB', (W, H), (0xa7, 0x9a, 0xe4))
    pp = prev.load()
    for y in range(H):
        for x in range(W):
            c = grid[y][x]
            if c: pp[x, y] = tuple(int(PAL[c][1][k:k + 2], 16) for k in (0, 2, 4))
    return len(rects), nw, prev

if __name__ == '__main__':
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out = os.path.join(root, 'src/main/resources/assets/denezoesp/title_art.txt')
    n, nw, prev = export(build(), out)
    print('dikdortgen', n, 'sac satiri', nw)
    prev.resize((W * 3, H * 3), Image.NEAREST).save(sys.argv[1] if len(sys.argv) > 1 else '/tmp/art/preview.png')
