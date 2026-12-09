"""The mailbox (spec, Mail): a ranch mailbox on a beam post, one block tall, its door to the front (north; the blockstate
turns it with the block's facing), a flag on its east side that lies along the box (no new mail) or stands up (new mail),
and the envelope marker that floats over a mailbox with new mail (the mood icons' bubble, 12 x 12). Only this mod's
textures; the red flag's texture is painted here with the mod's pixel grain.

The placed block's model has no flag (block/mailbox_body, both FLAG values): each player sees the flag up or down by their
own unread mail, drawn by client/MailMarker from the standalone flag models block/mailbox_flag_up and
block/mailbox_flag_down (spec, "Every mailbox is everyone's"). The item keeps block/mailbox (body and the flag down).

Run: uv run --with pillow python -I tools/mailbox_model.py   (writes the blockstate, the body, item and flag models, the
loot table, the recipe, the flag texture and the marker)
"""
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from block_data import A, D, DYES, NS, el, put, t  # noqa: E402

TEX = {"planks": t("rancher_planks"), "beam": t("rancher_beam_side"), "steel": t("style_steel"), "steel_dark": t("style_steel_dark"),
       "wood": t("style_wood"), "rivet": t("style_rivet"), "flag": t("mailbox_flag"), "band": t("style_feather_light"),
       "leather": t("style_leather"), "leather_light": t("style_leather_light"), "particle": t("rancher_planks")}


def post():
    """the beam post on a small plank foot, and the plank bracket the box sits on"""
    return [el((5, 0, 5), (11, 1, 11), "planks"), el((6.5, 1, 6.5), (9.5, 8, 9.5), "beam"),
            el((4.5, 8, 3.5), (11.5, 9, 12.5), "planks"),
            el((7, 6, 9.5), (9, 8, 11), "beam")]  # a brace under the back of the bracket


def box():
    """the box: plank walls, a stepped leather roof (a barrel top) and two leather bands in the drekki blocks' purple,
    dyed as a hatchery or trough is (tintindex 0, the block's COLOR); the door proud of the front with an iron knob and
    iron hinges (the undyed metal trim)"""
    return [el((4, 9, 3), (12, 14, 13), "planks"),
            el((3.75, 14, 2.75), (12.25, 15, 13.25), "leather_light", tint=True), el((5, 15, 2.75), (11, 16, 13.25), "leather", tint=True),
            el((4.5, 9.5, 2.5), (11.5, 14.5, 3), "wood"), el((7.5, 11.25, 2), (8.5, 12.25, 2.5), "rivet"),
            el((4.75, 10, 2.25), (5.75, 11, 2.5), "steel_dark"), el((4.75, 13, 2.25), (5.75, 14, 2.5), "steel_dark"),
            el((3.75, 9, 6), (12.25, 14, 6.5), "leather", tint=True), el((3.75, 9, 10), (12.25, 14, 10.5), "leather", tint=True)]


def flag(up):
    """the flag on the east wall: a pivot rivet, its arm and the red plate; down it lies back along the box, up it stands
    with the plate out from the box"""
    e = [el((12.25, 10.5, 4.5), (12.75, 12, 6), "rivet")]
    if up:
        # up: a plate 3 wide, 3.5 tall and 2 deep on the arm's top, standing out from the box, so it reads from the front,
        # the back and the side alike
        # a cream band on its top edge: the flag reads on a red-dyed box too
        e += [el((12.5, 11, 5), (13, 18, 6), "steel_dark"), el((13, 14.5, 4.75), (16, 17.25, 6.75), "flag"),
              el((13, 17.25, 4.75), (16, 18, 6.75), "band")]
    else:
        e += [el((12.5, 11, 5), (13, 12, 12), "steel_dark"), el((12.75, 9.5, 9), (13.25, 12.25, 12.5), "flag"),
              el((12.75, 12.25, 9), (13.25, 13, 12.5), "band")]
    return e


def flag_texture():
    """a painted red with the pixel grain the style textures carry, a lighter rim at the top"""
    rnd = random.Random(7)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            k = rnd.uniform(-0.08, 0.08) + (0.12 if y < 2 else 0)
            r, g, b = (int(max(0, min(255, c * (1 + k)))) for c in (0xb8, 0x35, 0x2b))
            img.putpixel((x, y), (r, g, b, 255))
    out = A / "textures/block/mailbox_flag.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)


# the envelope marker in the mood icons' bubble (tools/mood_icons.py): blue, so it never reads as a mood
MARKER = ['.KKKKKKKKKK.', 'KCCCCCCCCCCK', 'KCKKKKKKKKCK', 'KCKWWWWWWKCK', 'KCKWKWWKWKCK', 'KCKWWKKWWKCK',
          'KCKWWWRWWKCK', 'KCKKKKKKKKCK', 'KCCCCCCCCCCK', '.KKKKKKKKKK.', '....KKK.....', '....KK......']
MARKER_PAL = {'K': '#15161a', 'C': '#6ac0ff', 'W': '#ece8e0', 'R': '#b8352b'}  # a face with its tongue out, on purpose (Shane, 2026-12-08)


def marker():
    img = Image.new("RGBA", (12, 12), (0, 0, 0, 0))
    for y, row in enumerate(MARKER):
        for x, ch in enumerate(row):
            if ch in MARKER_PAL:
                h = MARKER_PAL[ch]
                img.putpixel((x, y), (int(h[1:3], 16), int(h[3:5], 16), int(h[5:7], 16), 255))
    out = A / "textures/entity/mail/marker.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)


DISPLAY = {  # the box sits high on its post: lifted and enlarged so a slot shows the box, not a small dot
    "gui": {"rotation": [30, 225, 0], "translation": [0, -1.5, 0], "scale": [0.85, 0.85, 0.85]},
    "ground": {"translation": [0, 3, 0], "scale": [0.35, 0.35, 0.35]},
    "fixed": {"translation": [0, -1, 0], "scale": [0.75, 0.75, 0.75]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 0], "scale": [0.45, 0.45, 0.45]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
}


def main():
    def model(name, elements):
        put(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                             "render_type": "minecraft:solid", "textures": TEX, "elements": elements})
    model("mailbox_body", post() + box())
    model("mailbox", post() + box() + flag(False))  # the item's look
    model("mailbox_flag_up", flag(True))
    model("mailbox_flag_down", flag(False))
    old = A / "models/block/mailbox_flag.json"  # 0.11.0's whole model with the flag up
    if old.exists():
        old.unlink()
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}
    # FLAG stays in the block state (block state ids match 0.11.2) but no longer changes the placed model
    put(A / "blockstates/mailbox.json", {"variants": {f"facing={f},flag={str(up).lower()}": {"model": f"{NS}:block/mailbox_body", "y": y}
                                                      for f, y in turn.items() for up in (False, True)}})
    put(A / "models/item/mailbox.json", {"parent": f"{NS}:block/mailbox", "display": DISPLAY})
    put(D / NS / "loot_table/blocks/mailbox.json", {"type": "minecraft:block", "random_sequence": f"{NS}:blocks/mailbox", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:mailbox", "functions": [
            {"function": "minecraft:copy_state", "block": f"{NS}:mailbox", "properties": ["color"]}]}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    for i, dye in enumerate(DYES):  # as the hatchery and trough: the mailbox with a dye, shapeless, the color in its block state
        put(D / NS / f"recipe/dye_mailbox_{dye}.json", {"type": "minecraft:crafting_shapeless", "category": "building", "group": "mailbox_dye",
            "ingredients": [{"item": f"{NS}:mailbox"}, {"item": f"minecraft:{dye}_dye"}],
            "result": {"id": f"{NS}:mailbox", "count": 1, "components": {"minecraft:block_state": {"color": str(i + 1)}}}})
    put(D / NS / "recipe/mailbox.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["PIP", "PCP", " S "],
                                          "key": {"P": {"item": f"{NS}:rancher_planks"}, "I": {"item": "minecraft:iron_ingot"},
                                                  "C": {"item": "minecraft:chest"}, "S": {"item": "minecraft:stick"}},
                                          "result": {"id": f"{NS}:mailbox", "count": 1}})
    flag_texture()
    marker()
    print("mailbox: models, blockstate, item, loot, recipe, flag texture, marker")


if __name__ == "__main__":
    main()
