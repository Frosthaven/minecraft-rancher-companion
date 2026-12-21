"""The Drekki Adventure Board (spec, "Drekki Adventure Board"): a ranch quest billboard 3 blocks wide and 2 high. Two beam
posts with leather wraps and caps, a plank panel in a beam frame under a header beam and a small shingle roof, paper
notices on red pins; idle it has a few notices and an unlit lantern, active a pinned route map (a dashed red path to a
red cross) and the lantern lit (its glass drawn full bright). The leather is the drekki blocks' dyed trim (tintindex 0, the
block's COLOR; BlockClient). The back: the panel's planks on two beam battens.

The whole board is modeled once in board space (x -16..32 as the front sees it from the north: part 0's cell is x -16..0,
part 1's 0..16, part 2's 16..32; y 0..32; the front faces north), then cut into the six parts' models (part = (dx + 1) + 3 dy,
the master is part 1). The item model is the whole board (its coordinates fit a model's -16..32 range).

Run: uv run --with pillow python -I tools/board_model.py   (writes the blockstate, the 12 part models, the item model and
the board's own textures: notices, the route map, the lantern's glass)
"""
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from block_data import A, NS, put, t, uv  # noqa: E402

TEX = {"planks": t("rancher_planks"), "beam": t("rancher_beam_side"), "beam_end": t("rancher_beam_end"), "shingles": t("rancher_shingles"),
       "leather": t("style_leather"), "leather_light": t("style_leather_light"), "steel": t("style_steel_dark"), "rivet": t("style_rivet"),
       "pin": t("mailbox_flag"), "wood": t("style_wood"), "notice_a": t("board_notice_a"), "notice_b": t("board_notice_b"),
       "notice_c": t("board_notice_c"), "notice_d": t("board_notice_d"), "map": t("board_map"), "glow": t("board_glow"),
       "glass": t("board_glass"), "particle": t("rancher_planks")}

FACES = ["down", "up", "north", "south", "west", "east"]


def box(f, to, tex, tint=False, glow=False, faces=None):
    """an element in board space; faces' uv come later from its part-local position (tiling textures)"""
    return {"f": list(f), "to": list(to), "tex": tex, "tint": tint, "glow": glow, "faces": faces or FACES, "uv": None}


def decal(x0, y0, w, h, z, tex):
    """a flat paper on the panel's front, its art in the texture's top left w x h (seen from the north: its left is +x)"""
    return {"f": [x0, y0, z], "to": [x0 + w, y0 + h, z], "tex": tex, "tint": False, "glow": False, "faces": ["north"], "uv": [0, 0, w, h]}


PANEL_Z = 13   # the panel's front face
DECAL_Z = 12.75


def frame():
    e = []
    for x0 in (-16, 29):  # the posts on plank feet; two leather wraps and a leather cap each (the trim)
        e.append(box((x0, 0, 10), (x0 + 3, 1, 16), "planks"))
        e.append(box((x0 + 0.5, 1, 11), (x0 + 2.5, 29, 15), "beam"))
        for y in (8, 20):
            e.append(box((x0 + 0.25, y, 10.75), (x0 + 2.75, y + 1.5, 15.25), "leather", tint=True))
        e.append(box((x0 + 0.25, 27, 10.75), (x0 + 2.75, 29, 15.25), "leather_light", tint=True))
    e.append(box((-13.5, 4, PANEL_Z), (29.5, 26, 15), "planks"))            # the panel
    e.append(box((-13.5, 3, 12), (29.5, 5, 15), "beam"))                    # the frame's bottom
    e.append(box((-16, 26, 11), (32, 29, 15), "beam"))                      # the header beam
    e.append(box((-12, 25, 11.5), (28, 26, 12.5), "leather", tint=True))    # a leather valance under it (the trim)
    for x in (-10, -2, 6, 14, 22):                                          # its rivets
        e.append(box((x, 25.25, 11.25), (x + 1, 26.25, 11.5), "rivet"))
    e.append(box((-16, 29, 7), (32, 30, 16), "planks"))                     # the roof board
    e.append(box((-16, 30, 8), (32, 31, 16), "shingles"))                   # and its shingles, stepped
    e.append(box((-16, 31, 11), (32, 32, 16), "shingles"))
    for y in (8, 20):                                                       # the back: two battens
        e.append(box((-13, y, 15), (29, y + 2, 16), "beam"))
    return e


def lantern(lit):
    """hanging from the roof board in front of the west post: a chain, a cap, the glass (lit: full bright), a foot"""
    x, z = -15, 7.5  # 3 x 4 x 3 of glass: a point of light from afar
    e = [box((x + 1.25, 26.5, z + 1.25), (x + 1.75, 29, z + 1.75), "steel"),
         box((x - 0.5, 25.5, z - 0.5), (x + 3.5, 26.5, z + 3.5), "steel"),
         box((x, 21.5, z), (x + 3, 25.5, z + 3), "glow" if lit else "glass", glow=lit),
         box((x - 0.5, 20.5, z - 0.5), (x + 3.5, 21.5, z + 3.5), "steel")]
    return e


def notices(active):
    """paper on red pins; the route map takes the top middle while a party is away"""
    e = []
    papers = [(-10, 17.5, 7, 7, "notice_b"), (18.5, 18, 7, 7, "notice_c"), (1.5, 6.5, 6, 7, "notice_c"), (9, 6, 5, 6, "notice_d"),
              (-9.5, 6, 7, 7, "notice_a" if active else "notice_b"), (19, 7, 6, 7, "notice_d")]
    papers.append((1, 16.5, 14, 9, "map") if active else (3, 17, 10, 8, "notice_a"))
    for x0, y0, w, h, tex in papers:
        e.append(decal(x0, y0, w, h, DECAL_Z, tex))
        px = x0 + w / 2 - 0.5
        e.append(box((px, y0 + h - 1.5, DECAL_Z - 0.75), (px + 1, y0 + h - 0.5, DECAL_Z), "pin"))
    return e


def board(active):
    return frame() + lantern(active) + notices(active)


# ---- cutting the board into the six parts ----

def cell(part):
    return (part % 3 - 1) * 16, (part // 3) * 16


def clip(el, part):
    """the element's piece inside a part's cell, moved into 0..16, or None"""
    cx, cy = cell(part)
    f, to = el["f"], el["to"]
    lo = [max(f[0], cx), max(f[1], cy), f[2]]
    hi = [min(to[0], cx + 16), min(to[1], cy + 16), to[2]]
    flat_x, flat_y = f[0] == to[0], f[1] == to[1]
    if (hi[0] <= lo[0] and not flat_x) or (hi[1] <= lo[1] and not flat_y):
        return None
    if el["uv"] is not None:  # a decal stays whole in one cell
        assert lo[0] == f[0] and hi[0] == to[0] and lo[1] == f[1] and hi[1] == to[1], ("a decal crosses a cell", el)
    lf = [lo[0] - cx, lo[1] - cy, lo[2]]
    lt = [hi[0] - cx, hi[1] - cy, hi[2]]
    out = {"from": [round(v, 3) for v in lf], "to": [round(v, 3) for v in lt], "faces": {}}
    for face in el["faces"]:
        # a face on a cut edge inside the board is hidden by the next part: dropped
        if face == "west" and lo[0] > f[0] or face == "east" and hi[0] < to[0] or face == "down" and lo[1] > f[1] or face == "up" and hi[1] < to[1]:
            continue
        fc = {"uv": el["uv"] if el["uv"] is not None else uv(face, lf, lt), "texture": "#" + el["tex"]}
        if el["tint"]:
            fc["tintindex"] = 0
        out["faces"][face] = fc
    if el["glow"]:
        out["shade"] = False
        out["neoforge_data"] = {"block_light": 15, "sky_light": 15}
    return out


def whole(el):
    """the element as the item model has it: board space as is"""
    out = {"from": el["f"], "to": el["to"], "faces": {}}
    for face in el["faces"]:
        fc = {"uv": el["uv"] if el["uv"] is not None else uv(face, el["f"], el["to"]), "texture": "#" + el["tex"]}
        if el["tint"]:
            fc["tintindex"] = 0
        out["faces"][face] = fc
    if el["glow"]:
        out["shade"] = False
        out["neoforge_data"] = {"block_light": 15, "sky_light": 15}
    return out


def model(elements):
    return {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout", "textures": TEX, "elements": elements}


# ---- the board's own textures: paper with the style's pixel grain, the map, the lantern's glass ----

PAPER, PAPER_EDGE, INK, RED, MAP, MAP_EDGE, BLUE, GREEN = "e8dcb8", "b8a67c", "5a4630", "b8352b", "d8c08a", "9a7a4a", "4a7ab0", "6a8a4a"


def rgb(h, k=0.0):
    return tuple(int(max(0, min(255, int(h[i:i + 2], 16) * (1 + k)))) for i in (0, 2, 4)) + (255,)


def paper(w, h, seed, base=PAPER, edge=PAPER_EDGE):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(h):
        for x in range(w):
            e = x in (0, w - 1) or y in (0, h - 1)
            img.putpixel((x, y), rgb(edge if e else base, rnd.uniform(-0.05, 0.05)))
    return img


def lines(img, w, rows, x0=1, seed=0):
    """lines of writing: short dashes of ink with gaps"""
    rnd = random.Random(seed)
    for y in rows:
        x = x0
        while x < w - 2:
            n = rnd.randint(1, 3)
            for i in range(n):
                if x + i < w - 1:
                    img.putpixel((x + i, y), rgb(INK, rnd.uniform(-0.1, 0.1)))
            x += n + 1


def glyph(img, x0, y0, rows, color):
    for r, row in enumerate(rows):
        for c, ch in enumerate(row):
            if ch == "X":
                img.putpixel((x0 + c, y0 + r), rgb(color))


def textures():
    out = A / "textures/block"
    a = paper(10, 8, 1)  # the big notice: a header line in red, a paw, writing
    for x in range(2, 8):
        a.putpixel((x, 1), rgb(RED))
    glyph(a, 1, 3, ["X.X", ".X.", "XXX"], INK)
    lines(a, 10, [3, 5], x0=5, seed=2)
    lines(a, 10, [6], x0=1, seed=3)
    a.save(out / "board_notice_a.png")
    b = paper(7, 7, 4)  # a fight notice: a small sword
    glyph(b, 1, 1, ["...X", "..X.", "XX..", ".X.."], INK)
    lines(b, 7, [4, 5], seed=5)
    b.save(out / "board_notice_b.png")
    c = paper(6, 7, 6, base="f0e8d0")  # a plain one: writing
    lines(c, 6, [1, 3, 5], seed=7)
    c.save(out / "board_notice_c.png")
    d = paper(5, 6, 8, base="e0c8a0")  # an old, yellowed one with a red mark
    d.putpixel((2, 1), rgb(RED)); d.putpixel((2, 2), rgb(RED))
    lines(d, 5, [4], seed=9)
    d.save(out / "board_notice_d.png")
    m = paper(14, 9, 10, base=MAP, edge=MAP_EDGE)  # the route map: a river, green patches, a dashed red path, a red cross
    for x, y in ((2, 6), (3, 6), (4, 5), (5, 5), (6, 4), (7, 4), (8, 4), (9, 3)):
        m.putpixel((x, y), rgb(BLUE))
    for x, y in ((2, 2), (3, 2), (2, 3), (10, 6), (11, 6), (11, 7)):
        m.putpixel((x, y), rgb(GREEN))
    for x, y in ((1, 7), (3, 7), (5, 7), (6, 6), (7, 5), (9, 5), (10, 4)):
        m.putpixel((x, y), rgb(RED))
    glyph(m, 10, 1, ["X.X", ".X.", "X.X"], "8e1e1e")
    m.save(out / "board_map.png")
    g = Image.new("RGBA", (16, 16))
    rnd = random.Random(11)
    for y in range(16):
        for x in range(16):
            k = 0.25 - abs(x - 7.5) / 30 - abs(y - 7.5) / 30 + rnd.uniform(-0.05, 0.05)
            g.putpixel((x, y), rgb("ffc860", k))
    g.save(out / "board_glow.png")
    q = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            q.putpixel((x, y), rgb("3a3f4a", rnd.uniform(-0.08, 0.08)))
    q.save(out / "board_glass.png")


DISPLAY = {  # the whole board, its front to the viewer, small in a slot
    "gui": {"rotation": [15, 160, 0], "translation": [0, -2.5, 0], "scale": [0.32, 0.32, 0.32]},
    "ground": {"translation": [0, 2, 0], "scale": [0.15, 0.15, 0.15]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, -2.5, 0], "scale": [0.32, 0.32, 0.32]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.12, 0.12, 0.12]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.12, 0.12, 0.12]},
    "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [1, 2, 0], "scale": [0.12, 0.12, 0.12]},
    "firstperson_lefthand": {"rotation": [0, 160, 0], "translation": [1, 2, 0], "scale": [0.12, 0.12, 0.12]},
}


def main():
    textures()
    for status in ("idle", "active"):
        els = board(status == "active")
        for part in range(6):
            pieces = [c for c in (clip(e, part) for e in els) if c and c["faces"]]
            put(A / f"models/block/drekki_adventure_board/{status}_{part}.json", model(pieces))
    for old in ("drekki_adventure_board_idle", "drekki_adventure_board_active"):  # the placeholders
        p = A / f"models/block/{old}.json"
        if p.exists():
            p.unlink()
    put(A / "models/block/drekki_adventure_board/item.json", model([whole(e) for e in board(False)]))
    put(A / "models/item/drekki_adventure_board.json", {"parent": f"{NS}:block/drekki_adventure_board/item", "display": DISPLAY})
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}
    put(A / "blockstates/drekki_adventure_board.json", {"variants": {
        f"facing={f},part={p},status={s}": {"model": f"{NS}:block/drekki_adventure_board/{s}_{p}", "y": y}
        for f, y in turn.items() for p in range(6) for s in ("idle", "active")}})
    print("adventure board: 12 part models, the item model, the blockstate, 7 textures")


if __name__ == "__main__":
    main()
