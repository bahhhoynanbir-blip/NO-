#!/usr/bin/env python3
"""Kullanicinin verdigi resimden ana menu dokularini uretir.
  python3 tools/gen_title_photo.py kaynak.png
Cikti (src/main/resources/assets/denezoesp/):
  textures/gui/title_girl.png (+ .mcmeta)   temizlenmis resim (2x)
  textures/gui/title_hair.png (+ .mcmeta)   sadece sac katmani (saydam arka plan)
  title_hair.txt                            satir seritleri: S <seg> <seritNo> <x0> <x1>
"""
import sys, os, json
import numpy as np, cv2
from PIL import Image

STRIP = 4
src = sys.argv[1] if len(sys.argv) > 1 else '/mnt/user-data/uploads/7472480e-image.png'
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
res = os.path.join(root, 'src/main/resources/assets/denezoesp')
os.makedirs(os.path.join(res, 'textures/gui'), exist_ok=True)

im = np.array(Image.open(src).convert('RGB'))
H0, W0, _ = im.shape
gray = (abs(im[:, :, 0].astype(int) - 45) < 12) & (abs(im[:, :, 1].astype(int) - 49) < 12) & (abs(im[:, :, 2].astype(int) - 55) < 12)
im = im[6:, :]; gray = gray[6:, :]
H = im.shape[0]
mask = np.zeros((H, W0), np.uint8)
for cx in (28, 914):                      # tarayici oklari
    cv2.circle(mask, (cx, 277 - 6), 28, 255, -1)
mask |= cv2.dilate(gray.astype(np.uint8) * 255, np.ones((3, 3), np.uint8))
for x0, x1 in ((0, 14), (W0 - 14, W0)):
    sub = im[0:14, x0:x1]
    m = (sub.sum(axis=2) < 80) | (sub.sum(axis=2) > 740)
    mask[0:14, x0:x1] |= m.astype(np.uint8) * 255
out = cv2.inpaint(cv2.cvtColor(im, cv2.COLOR_RGB2BGR), mask, 6, cv2.INPAINT_TELEA)
out = cv2.resize(out, None, fx=2, fy=2, interpolation=cv2.INTER_LANCZOS4)
TH, TW = out.shape[:2]
TH -= TH % STRIP; out = out[:TH]
rgb = cv2.cvtColor(out, cv2.COLOR_BGR2RGB)
Image.fromarray(rgb).save(os.path.join(res, 'textures/gui/title_girl.png'), optimize=True)

lum = (0.299 * rgb[:, :, 0] + 0.587 * rgb[:, :, 1] + 0.114 * rgb[:, :, 2])
alpha = np.clip((115 - lum) / 30.0, 0, 1)
yy, xx = np.mgrid[0:TH, 0:TW]
face = (xx >= 1090) & (xx <= 1700) & (yy >= 290) & (yy <= 720)   # yuz: sac katmanina girmez
shirt = (yy > 800) & (xx > 1300)
alpha[face | shirt] = 0
alpha = cv2.GaussianBlur(alpha.astype(np.float32), (0, 0), 0.8)
a8 = (alpha * 255).astype(np.uint8)
rgba = np.dstack([rgb, a8])
Image.fromarray(rgba, 'RGBA').save(os.path.join(res, 'textures/gui/title_hair.png'), optimize=True)
for n in ('title_girl', 'title_hair'):
    json.dump({'texture': {'blur': True, 'clamp': True}}, open(os.path.join(res, f'textures/gui/{n}.png.mcmeta'), 'w'))

SEG = 1100
lines = [f'# sac seritleri {TW}x{TH}, serit {STRIP}', f'T {TW} {TH} {STRIP} {SEG}']
for s in range(TH // STRIP):
    blk = a8[s * STRIP:(s + 1) * STRIP]
    for seg, (c0, c1) in enumerate(((0, SEG), (SEG, TW))):
        cols = np.where(blk[:, c0:c1].max(axis=0) > 6)[0]
        if len(cols): lines.append(f'S {seg} {s} {c0 + int(cols[0])} {c0 + int(cols[-1]) + 1}')
open(os.path.join(res, 'title_hair.txt'), 'w').write('\n'.join(lines) + '\n')
print('boyut', TW, TH, 'serit satiri', len(lines) - 2)
