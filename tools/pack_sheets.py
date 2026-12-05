#!/usr/bin/env python3
"""
Empaqueta los frames f000.png... de cada animacion en hojas (sheet_00.png...) de 10 frames
(2 columnas x 5 filas) a 640x360 con transparencia y paleta de 256 colores, y borra los frames sueltos.
Uso (despues de render_animation.py / render_momento.py):   python3 tools/pack_sheets.py
Si cambias estas constantes, cambialas igual en client/ClientAnimation.java.
"""
import glob, os
from PIL import Image

FW, FH = 640, 360
COLS, ROWS = 2, 5
PER = COLS * ROWS
BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources",
                    "assets", "skullguardian", "textures")

for name in ("anim", "anim2"):
    d = os.path.join(BASE, name)
    files = sorted(glob.glob(os.path.join(d, "f[0-9][0-9][0-9].png")))
    if not files:
        print(name, ": no hay frames sueltos, nada que hacer")
        continue
    for s in range(0, len(files), PER):
        sheet = Image.new("RGBA", (FW * COLS, FH * ROWS), (0, 0, 0, 0))
        for k, f in enumerate(files[s:s + PER]):
            im = Image.open(f).convert("RGBA")
            if im.size != (FW, FH):
                im = im.resize((FW, FH), Image.LANCZOS)
            sheet.paste(im, ((k % COLS) * FW, (k // COLS) * FH))
        q = sheet.quantize(colors=256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.FLOYDSTEINBERG)
        q.save(os.path.join(d, "sheet_%02d.png" % (s // PER)), optimize=True)
    for f in files:
        os.remove(f)
    print(name, ":", len(files), "frames ->", (len(files) + PER - 1) // PER, "hojas")
