# Bıçak ve glint kaynak paketlerini üretir (derlemeden önce çalışır).
import json, math, os, shutil, struct, sys, zlib

SP = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(SP, "..", "src", "main", "resources", "resourcepacks")
SWORDS = ["wooden", "stone", "iron", "golden", "diamond", "netherite", "copper"]
MCMETA = {"pack": {"pack_format": 75, "min_format": 75, "max_format": 75, "description": ""}}

def png(path, w, h, px):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        for x in range(w):
            raw += bytes(px(x, y))
    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    data += chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "wb").write(data)

def wjson(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    json.dump(obj, open(path, "w"), indent=1)

def clamp(v): return max(0, min(255, int(v)))
def mix(a, b, t): return tuple(a[i] * (1 - t) + b[i] * t for i in range(3))
def mul(c, k): return tuple(clamp(v * k) for v in c)
def fract(v): return v - math.floor(v)

FRAMES = 8

# ------------------------------------------------------------------ dokular (16x16 kare, 4 bölge)
# TL (0,0)-(8,8) bıçak, TR (8,0)-(16,8) sap, BL (0,8)-(8,16) siper, BR (8,8)-(16,16) halka/sırt
def style_px(style, f, x, y):
    t = f / FRAMES
    rx, ry = x % 8, y % 8
    reg = (0 if x < 8 else 1) + (0 if y < 8 else 2)  # 0 TL, 1 TR, 2 BL, 3 BR
    tau = 2 * math.pi
    if style == 0:  # Karambit Gece
        if reg == 0:
            c = (14, 18, 42)
            if (rx + 2 * ry) % 6 == 0:
                c = mix(c, (40, 110, 255), 0.55 + 0.45 * math.sin(tau * t + rx * 0.6))
            if rx == 7 or ry == 0: c = mix(c, (110, 140, 220), 0.5)
            return c
        if reg == 1:
            c = (10, 10, 18)
            if (rx + ry) % 4 == 0: c = (26, 28, 50)
            if (rx * 3 + ry * 5) % 11 == 0: c = mix(c, (50, 120, 255), 0.5 + 0.5 * math.sin(tau * t + ry))
            return c
        if reg == 2:
            return mul((70, 78, 110), 0.7 + 0.3 * (ry / 7))
        return mix((18, 22, 50), (50, 120, 255), 0.25 + 0.25 * math.sin(tau * t + rx))
    if style == 1:  # Karambit Fade
        pal = [(110, 40, 210), (230, 60, 160), (255, 140, 40), (255, 230, 90), (110, 40, 210)]
        def fade(v):
            v = fract(v) * 4
            i = int(v)
            return mix(pal[i], pal[i + 1], v - i)
        if reg == 0:
            c = fade(ry / 8 * 0.9 + rx / 8 * 0.15 + t)
            if rx == 7 or ry == 0: c = mul(c, 1.25)
            return tuple(clamp(v) for v in c)
        if reg == 1:
            c = mul(fade(ry / 8 * 0.5 + t), 0.35)
            if (rx + ry) % 4 == 0: c = mul(c, 1.5)
            return tuple(clamp(v) for v in c)
        if reg == 2:
            return mul((200, 140, 70), 0.7 + 0.3 * (ry / 7))
        return mul(fade(rx / 8 + t), 0.8)
    if style == 2:  # Kelebek Alev
        if reg == 0:
            h = fract(ry / 8 + 0.12 * math.sin(tau * (t * 2) + rx * 1.3))
            c = mix((150, 15, 10), (255, 150, 20), h)
            if h > 0.8: c = mix(c, (255, 240, 120), (h - 0.8) * 4)
            if rx == 7 or ry == 0: c = mul(c, 1.2)
            return tuple(clamp(v) for v in c)
        if reg == 1:
            c = (30, 10, 10)
            if (rx + ry) % 4 == 0: c = (60, 20, 14)
            if (rx * 5 + ry * 3) % 9 == 0: c = mix(c, (255, 120, 20), 0.5 + 0.5 * math.sin(tau * t * 2 + rx))
            return c
        if reg == 2:
            return mul((120, 60, 25), 0.7 + 0.3 * (ry / 7))
        return mix((120, 25, 10), (255, 110, 20), 0.5 + 0.5 * math.sin(tau * t + ry))
    # Kelebek Buz
    if reg == 0:
        c = mix((120, 190, 245), (225, 245, 255), ry / 8)
        if (rx * 7 + ry * 13 + f * 5) % 23 == 0: c = (255, 255, 255)
        if rx == 7 or ry == 0: c = mul(c, 0.82)
        return tuple(clamp(v) for v in c)
    if reg == 1:
        c = (16, 24, 54)
        if (rx + ry) % 4 == 0: c = (28, 44, 90)
        if (rx * 2 + ry * 3 + f) % 8 == 0: c = mix(c, (90, 230, 255), 0.8)
        return c
    if reg == 2:
        return mul((205, 230, 255), 0.75 + 0.25 * (ry / 7))
    return mix((40, 90, 160), (130, 240, 255), 0.5 + 0.5 * math.sin(tau * t + rx))

NAMES = ["Denezo Karambit Gece", "Denezo Karambit Fade", "Denezo Kelebek Alev", "Denezo Kelebek Buz"]

# ------------------------------------------------------------------ modeller
def faces(uv):
    return {k: {"uv": uv, "texture": "#0"} for k in ("north", "south", "east", "west", "up", "down")}

UV_BLADE, UV_HANDLE, UV_GUARD, UV_RING = [0, 0, 8, 8], [8, 0, 16, 8], [0, 8, 8, 16], [8, 8, 16, 16]

def box(a, b, uv):
    return {"from": a, "to": b, "faces": faces(uv)}

def butterfly():
    return [
        box([6.2, 0, 7.1], [7.3, 6.6, 8.9], UV_HANDLE),
        box([8.7, 0, 7.1], [9.8, 6.6, 8.9], UV_HANDLE),
        box([6.2, -0.4, 7.3], [7.3, 0, 8.7], UV_RING),
        box([8.7, -0.4, 7.3], [9.8, 0, 8.7], UV_RING),
        box([6.2, 6.0, 7.2], [9.8, 7.2, 8.8], UV_GUARD),
        box([6.0, 6.2, 7.6], [6.3, 6.9, 8.4], UV_RING),
        box([9.7, 6.2, 7.6], [10.0, 6.9, 8.4], UV_RING),
        box([7.3, 7.2, 7.65], [8.7, 12.4, 8.35], UV_BLADE),
        box([7.5, 12.4, 7.7], [8.6, 14.4, 8.3], UV_BLADE),
        box([7.9, 14.4, 7.8], [8.5, 15.8, 8.2], UV_BLADE),
        box([8.5, 7.2, 7.55], [8.8, 13.4, 8.45], UV_RING),
    ]

def model(style):
    base = json.load(open(SP + "/karambit_base.json"))
    elements = butterfly() if style >= 2 else base["elements"]
    tex = "denezoesp:item/knife_%d" % style
    return {"textures": {"0": tex, "particle": tex}, "elements": elements, "display": base["display"]}

def write_style(i):
    d = "%s/knife_%d" % (ROOT, i)
    if os.path.isdir(d): shutil.rmtree(d)
    m = json.loads(json.dumps(MCMETA)); m["pack"]["description"] = NAMES[i]
    wjson(d + "/pack.mcmeta", m)
    for s in SWORDS:
        wjson("%s/assets/minecraft/items/%s_sword.json" % (d, s),
              {"model": {"type": "minecraft:model", "model": "denezoesp:item/knife_%d" % i}})
    wjson("%s/assets/denezoesp/models/item/knife_%d.json" % (d, i), model(i))
    tex = "%s/assets/denezoesp/textures/item/knife_%d.png" % (d, i)
    png(tex, 16, 16 * FRAMES, lambda x, y: (*[clamp(v) for v in style_px(i, y // 16, x, y % 16)], 255))
    wjson(tex + ".mcmeta", {"animation": {"frametime": 4, "interpolate": True}})

# ------------------------------------------------------------------ glint
GLINT = {1: (60, 220, 255), 2: (255, 60, 60), 3: (60, 255, 110), 4: (255, 200, 60), 5: (255, 90, 200)}

def glint_px(col):
    def f(x, y):
        i = ((x + y) % 32) / 32.0
        j = ((x - y) % 16) / 16.0
        a = max(0.0, 1 - abs(i - 0.5) * 5) * 0.9 + max(0.0, 1 - abs(j - 0.5) * 8) * 0.35
        a = min(1.0, a)
        return (clamp(col[0] * a), clamp(col[1] * a), clamp(col[2] * a), clamp(255 * a))
    return f

def write_glint(i):
    d = "%s/glint_%d" % (ROOT, i)
    if os.path.isdir(d): shutil.rmtree(d)
    m = json.loads(json.dumps(MCMETA)); m["pack"]["description"] = "Denezo Glint %d" % i
    wjson(d + "/pack.mcmeta", m)
    for n in ("enchanted_glint_item", "enchanted_glint_entity"):
        png("%s/assets/minecraft/textures/misc/%s.png" % (d, n), 64, 64, glint_px(GLINT[i]))

if __name__ == "__main__":
    shutil.rmtree(ROOT + "/karambit", ignore_errors=True)
    for i in range(4): write_style(i)
    for i in GLINT: write_glint(i)
    print(sorted(os.listdir(ROOT)))
