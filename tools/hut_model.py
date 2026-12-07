"""The Drekki Stable's hut block (MineColonies), a rancher's work table in the style of MineColonies' own hut blocks:
a rancher-planks top on rancher-beam legs, a shelf with a straw bale, and on the top a straw nest holding an egg (cubes,
as the mod's 3D item models), a grooming brush, a ledger and a small feed trough with a scoop. Only this mod's textures,
every one opaque (solid render, no cut-out sprite). The front (the ledger and the brush) faces north, as the blockstate
turns it with the block's facing.

Run: python3 -I tools/hut_model.py   (writes the block and item model; uses tools/block_data.py's helpers)
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from block_data import A, NS, el, put, t  # noqa: E402

TEX = {"planks": t("rancher_planks"), "beam": t("rancher_beam_side"), "bale": t("straw_bedding"), "straw": t("style_straw"),
       "straw_light": t("style_straw_light"), "egg": t("style_feather_light"), "speck": t("style_greens"),
       "bristle": t("style_feather_dark"), "handle": t("carrier_wood"), "leather": t("carrier_leather"),
       "paper": t("style_feather_light"), "iron": t("carrier_iron"), "box": t("carrier_wood"), "particle": t("rancher_planks")}


def turned(e, origin, angle=22.5):
    e["rotation"] = {"origin": list(origin), "axis": "y", "angle": angle}
    return e


def table():
    e = [el((0, 12, 0), (16, 14, 16), "planks")]  # the top
    for x in (1, 13):
        for z in (1, 13):
            e.append(el((x, 0, z), (x + 2, 12, z + 2), "beam"))  # the legs
    e.append(el((1.5, 3, 1.5), (14.5, 4, 14.5), "planks"))  # the shelf
    e.append(el((3, 4, 7), (9, 8, 12.5), "bale"))  # a straw bale on it
    e.append(el((9.5, 4, 8), (12.5, 6.5, 12), "leather"))  # a feed sack beside it
    e.append(el((10, 6.5, 8.5), (12, 7, 11.5), "leather"))
    return e


def nest():
    """a straw nest at the back left, its rim raised, an egg in it with two specks"""
    e = [el((1, 14, 9), (7, 15, 15), "straw")]
    e += [el((1, 15, 9), (7, 16.5, 10), "straw_light"), el((1, 15, 14), (7, 16.5, 15), "straw_light"),
          el((1, 15, 10), (2, 16.5, 14), "straw_light"), el((6, 15, 10), (7, 16.5, 14), "straw_light")]
    e += [el((3, 15, 11), (5, 18.5, 13), "egg"), el((2.5, 15.5, 10.5), (5.5, 17.5, 13.5), "egg"),
          el((3.5, 18.5, 11.5), (4.5, 19, 12.5), "egg")]
    e += [el((2.25, 16.5, 11.5), (2.5, 17, 12.5), "speck", faces=["west", "up", "north", "south"]),
          el((4, 17.25, 13.5), (5, 17.75, 13.75), "speck", faces=["south", "up", "west", "east"])]
    return e


def ledger():
    """a closed ledger at the front right: two leather covers, the paper between them set back"""
    return [el((9, 14, 1.5), (15, 14.5, 6.5), "leather"), el((9.25, 14.5, 1.75), (14.75, 15, 6.25), "paper"),
            el((9, 15, 1.5), (15, 15.5, 6.5), "leather"), el((9, 14.5, 1.5), (9.5, 15, 6.5), "leather")]


def brush():
    """a grooming brush at the front left, turned on the table: a wooden back over dark bristles"""
    o = (4.5, 14, 3)
    return [turned(el((2.5, 14, 2.25), (6.5, 14.75, 3.75), "bristle"), o),
            turned(el((2, 14.75, 2), (7, 15.75, 4), "handle"), o)]


def trough():
    """a small feed trough at the back right with feed in it and an iron scoop resting on the feed"""
    e = [el((9, 14, 9), (15, 14.5, 14), "box"),
         el((9, 14.5, 9), (15, 16, 9.5), "box"), el((9, 14.5, 13.5), (15, 16, 14), "box"),
         el((9, 14.5, 9.5), (9.5, 16, 13.5), "box"), el((14.5, 14.5, 9.5), (15, 16, 13.5), "box"),
         el((9.5, 14.5, 9.5), (14.5, 15.5, 13.5), "straw_light"),
         el((10.25, 15.5, 10.25), (11.25, 15.75, 11.25), "speck"), el((13, 15.5, 12), (13.75, 15.75, 12.75), "speck")]
    o = (12, 15.5, 11.5)
    e += [turned(el((11.5, 15.75, 10.5), (13.5, 16.75, 12.5), "iron"), o, -22.5),
          turned(el((9.75, 16.25, 11.25), (11.5, 16.75, 11.75), "handle"), o, -22.5)]
    return e


DISPLAY = {  # MineColonies' hut items' transforms
    "thirdperson_righthand": {"rotation": [45, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "thirdperson_lefthand": {"rotation": [45, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 110, 0], "translation": [0, 1.25, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 110, 0], "translation": [0, 1.25, 0], "scale": [0.4, 0.4, 0.4]},
    "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0.5, 0], "scale": [0.78, 0.78, 0.78]},  # as large in a slot as MineColonies' huts
    "head": {"translation": [0, 1.75, -1.75]},
    "fixed": {"translation": [0, 0, -0.75], "scale": [0.55, 0.55, 0.55]},
}


def main():
    elements = table() + nest() + ledger() + brush() + trough()
    put(A / "models/block/blockhutdrekkistable.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                        "render_type": "minecraft:solid", "textures": TEX, "elements": elements})
    put(A / "models/item/blockhutdrekkistable.json", {"parent": f"{NS}:block/blockhutdrekkistable", "display": DISPLAY})
    print(f"{len(elements)} elements")


if __name__ == "__main__":
    main()
