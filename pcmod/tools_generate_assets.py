#!/usr/bin/env python3
"""Generates every texture, model, blockstate, recipe, loot table, tag and lang file. Stdlib only."""
import json, os, random, struct, zlib

NS = "pcmod"
A = f"src/main/resources/assets/{NS}"
D = f"src/main/resources/data/{NS}"
COLORS = {"beige": (216, 210, 192), "black": (48, 48, 54), "white": (236, 236, 238)}

def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f: f.write(text)

def jwrite(path, obj): write(path, json.dumps(obj, indent=2))

def png(path, px):  # px[y][x] = (r,g,b,a)
    h, w = len(px), len(px[0])
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in px)
    def chunk(t, d): c = struct.pack(">I", len(d)) + t + d; return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "wb").write(data)

def blank(c=(0, 0, 0, 0)): return [[c for _ in range(16)] for _ in range(16)]
def clamp(v): return max(0, min(255, int(v)))
def shade(c, d): return (clamp(c[0] + d), clamp(c[1] + d), clamp(c[2] + d), 255)

rnd = random.Random(1337)

# ---- case textures
for name, base in COLORS.items():
    px = blank()
    for y in range(16):
        for x in range(16):
            d = rnd.randint(-5, 5)
            if x in (0, 15) or y in (0, 15): d -= 18
            elif x in (1, 14) or y in (1, 14): d += 6
            px[y][x] = shade(base, d)
    png(f"{A}/textures/block/case_{name}.png", px)

# ---- screens
off, on, kb = blank(), blank(), blank()
for y in range(16):
    for x in range(16):
        edge = x in (0, 15) or y in (0, 15)
        off[y][x] = (6, 8, 10, 255) if edge else (16 + (3 if (x + y) % 9 == 0 else 0), 20, 26, 255)
        if (x + y) in (7, 8, 9) and not edge: off[y][x] = (34, 40, 50, 255)           # glass glare
        if edge: on[y][x] = (6, 8, 10, 255)
        elif y >= 13: on[y][x] = (16, 18, 24, 255)                                   # taskbar
        else: on[y][x] = (24 + y * 3, 70 + y * 5, 150 + y * 4, 255)                  # desktop gradient
for (x0, y0) in ((3, 3), (3, 7), (8, 3)):                                            # desktop icons
    for y in range(y0, y0 + 3):
        for x in range(x0, x0 + 3): on[y][x] = (235, 235, 240, 255)
for x in range(2, 5): on[14][x] = (255, 211, 107, 255)                               # start button
png(f"{A}/textures/block/screen_off.png", off); png(f"{A}/textures/block/screen_on.png", on)
for y in range(16):
    for x in range(16):
        key = x % 3 != 0 and y % 3 != 0
        kb[y][x] = (70, 72, 80, 255) if key else (30, 30, 34, 255)
png(f"{A}/textures/block/keyboard.png", kb)

# ---- item textures
chip = blank()
for y in range(3, 13):
    for x in range(3, 13): chip[y][x] = (60, 64, 72, 255)
for y in range(5, 11):
    for x in range(5, 11): chip[y][x] = (28, 30, 36, 255)
for i in range(3, 13, 2):
    for (x, y) in ((i, 2), (i, 13), (2, i), (13, i)): chip[y][x] = (205, 127, 50, 255)   # copper pins
for i in range(6, 10): chip[i][i] = (255, 80, 60, 255)
png(f"{A}/textures/item/computer_processor.png", chip)
for nm, col in (("performance_upgrade", (220, 60, 50)), ("low_power_upgrade", (60, 190, 90))):
    px = blank()
    for y in range(2, 14):
        for x in range(4, 12): px[y][x] = (40, 44, 52, 255)
    for y in range(2, 14): px[y][4] = px[y][11] = (150, 150, 160, 255)
    for y in range(4, 12):
        for x in range(6, 10): px[y][x] = col + (255,)
    for y in range(6, 10): px[y][5] = px[y][10] = (205, 127, 50, 255)
    png(f"{A}/textures/item/{nm}.png", px)
    jwrite(f"{A}/models/item/{nm}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{nm}"}})
    jwrite(f"{A}/items/{nm}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{nm}"}})
jwrite(f"{A}/models/item/computer_processor.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/computer_processor"}})
jwrite(f"{A}/items/computer_processor.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/computer_processor"}})

# ---- block model: tower, monitor, stand, keyboard, mouse (front faces NORTH)
def el(frm, to, faces): return {"from": frm, "to": to, "faces": {f: {"texture": t} for f, t in faces.items()}}
def all_faces(t): return {f: t for f in ("north", "south", "east", "west", "up", "down")}
def model(color, powered):
    elements = [
        el([0.5, 0, 7], [4.5, 11, 14], all_faces("#case")),                                             # tower
        el([3.4, 8.6, 6.9], [4.0, 9.2, 7.0], {"north": "#led"}),                                        # power LED
        el([7.5, 0, 8.5], [13.5, 1, 12.5], all_faces("#case")),                                         # stand base
        el([9.5, 1, 10.3], [11.5, 6, 11.2], all_faces("#case")),                                        # neck
        el([5.5, 6, 10], [15.5, 14, 11.5], {**all_faces("#case"), "north": "#screen"}),                 # monitor
        el([5.5, 0, 3], [13.5, 0.9, 6.5], {**all_faces("#case"), "up": "#keyboard"}),                   # keyboard
        el([14, 0, 4], [15.5, 1, 6], all_faces("#case")),                                               # mouse
    ]
    return {
        "textures": {"particle": "#case", "case": f"{NS}:block/case_{color}", "keyboard": f"{NS}:block/keyboard",
                     "screen": f"{NS}:block/screen_{'on' if powered else 'off'}", "led": f"{NS}:block/screen_{'on' if powered else 'off'}"},
        "elements": elements,
        "display": {
            "gui": {"rotation": [30, 225, 0], "scale": 0.62, "translation": [0, -1, 0]},
            "ground": {"scale": 0.4, "translation": [0, 3, 0]},
            "fixed": {"scale": 0.55},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "scale": 0.4, "translation": [0, 2.5, 0]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "scale": 0.4},
        },
    }

for color in COLORS:
    for powered in (False, True):
        jwrite(f"{A}/models/block/computer_{color}_{'on' if powered else 'off'}.json", model(color, powered))
    variants = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for on_ in ("false", "true"):
            v = {"model": f"{NS}:block/computer_{color}_{'on' if on_ == 'true' else 'off'}"}
            if y: v["y"] = y
            variants[f"facing={facing},on={on_}"] = v
    jwrite(f"{A}/blockstates/computer_{color}.json", {"variants": variants})
    jwrite(f"{A}/items/computer_{color}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/computer_{color}_off"}})

    # loot: drop itself
    jwrite(f"{D}/loot_table/blocks/computer_{color}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:item", "name": f"{NS}:computer_{color}"}]}]})

# ---- recipes
def shaped(pattern, key, result, count=1):
    return {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": pattern, "key": key,
            "result": {"id": result, "count": count}}
I, G, C, R = "minecraft:iron_ingot", "minecraft:glass_pane", "minecraft:copper_ingot", "minecraft:redstone"
jwrite(f"{D}/recipe/computer_processor.json", shaped(["CRC", "RGR", "CRC"], {"C": C, "R": R, "G": "minecraft:gold_ingot"}, f"{NS}:computer_processor"))
jwrite(f"{D}/recipe/computer_beige.json", shaped(["IGI", "CPC", "IRI"],
    {"I": I, "G": G, "C": C, "R": R, "P": f"{NS}:computer_processor"}, f"{NS}:computer_beige"))
for color, dye in (("black", "minecraft:black_dye"), ("white", "minecraft:white_dye"), ("beige", "minecraft:sand")):
    for src in COLORS:
        if src == color: continue
        jwrite(f"{D}/recipe/computer_{color}_from_{src}.json", {
            "type": "minecraft:crafting_shapeless", "category": "redstone",
            "ingredients": [f"{NS}:computer_{src}", dye], "result": {"id": f"{NS}:computer_{color}", "count": 1}})
jwrite(f"{D}/recipe/performance_upgrade.json", shaped(["DPD", "RCR", "III"],
    {"D": "minecraft:diamond", "P": f"{NS}:computer_processor", "R": R, "C": C, "I": I}, f"{NS}:performance_upgrade"))
jwrite(f"{D}/recipe/low_power_upgrade.json", shaped(["CPC", "RGR", "III"],
    {"C": C, "P": f"{NS}:computer_processor", "R": R, "G": "minecraft:green_dye", "I": I}, f"{NS}:low_power_upgrade"))

# ---- tags + lang
jwrite("src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json",
       {"replace": False, "values": [f"{NS}:computer_{c}" for c in COLORS]})
lang = {f"block.{NS}.computer_{c}": f"{c.capitalize()} Desktop Computer" for c in COLORS}
lang.update({f"item.{NS}.computer_processor": "Computer Processor",
             f"item.{NS}.performance_upgrade": "High-Performance Upgrade",
             f"item.{NS}.low_power_upgrade": "Low-Power Upgrade"})
jwrite(f"{A}/lang/en_us.json", lang)
print("assets generated")
