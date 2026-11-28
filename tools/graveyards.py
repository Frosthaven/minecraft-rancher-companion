"""Graveyard structures (spec, Tombstone: graveyards): three small graveyards, each in a plain and a hazardous version
(the hazardous one has a single pumpkin, the hint; digging its soul soil or a tombstone wakes its guardian). Layer y 0
replaces the ground's top block (the structure starts one block down); above it, air clears grass and flowers. Every
tombstone faces south with soul soil under it and in front of it (a lotus may be planted there). A tombstone's "Wild"
value is filled on its first tick (TombstoneBlockEntity): 1 a wild drekki's record, 2 decorative, 3 either.

Run: uv run --with nbtlib python -I tools/graveyards.py
Writes data/rancher_companion/structure/graveyard/{lone_grave,drekki_plot,ranchers_rest}{,_hazard}.nbt.
"""
from pathlib import Path

import nbtlib
from nbtlib.tag import Byte, Compound, Int, List, String

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/rancher_companion/structure/graveyard"
NS = "rancher_companion"
DATA_VERSION = 3955  # 1.21.1


class Template:
    def __init__(self, w, h, d):
        self.size = (w, h, d)
        self.blocks = {}
        self.nbt = {}
        for x in range(w):
            for z in range(d):
                for y in range(1, h):
                    self.set(x, y, z, "minecraft:air")

    def set(self, x, y, z, name, nbt=None, **props):
        self.blocks[(x, y, z)] = (name, tuple(sorted((k, str(v).lower()) for k, v in props.items())))
        if nbt is not None:
            self.nbt[(x, y, z)] = nbt
        else:
            self.nbt.pop((x, y, z), None)

    def tomb(self, x, z, wild):
        """a tombstone at (x, 1, z) facing south, soul soil under it and in front; wild: 1 active, 2 decorative, 3 either"""
        self.set(x, 1, z, f"{NS}:tombstone", nbt=Compound({"id": String(f"{NS}:tombstone"), "Wild": Int(wild)}),
                 facing="south", candle="unlit", cracked="false")
        self.set(x, 0, z, "minecraft:soul_soil")
        self.set(x, 0, z + 1, "minecraft:soul_soil")

    def save(self, name):
        palette, index, blocks = [], {}, []
        for pos, state in sorted(self.blocks.items()):
            if state not in index:
                index[state] = len(palette)
                entry = {"Name": String(state[0])}
                if state[1]:
                    entry["Properties"] = Compound({k: String(v) for k, v in state[1]})
                palette.append(Compound(entry))
            b = {"pos": List[Int]([Int(c) for c in pos]), "state": Int(index[state])}
            if pos in self.nbt:
                b["nbt"] = self.nbt[pos]
            blocks.append(Compound(b))
        root = Compound({"DataVersion": Int(DATA_VERSION), "size": List[Int]([Int(c) for c in self.size]),
                         "palette": List[Compound](palette), "blocks": List[Compound](blocks), "entities": List[Compound]([])})
        OUT.mkdir(parents=True, exist_ok=True)
        nbtlib.File(root, gzipped=True).save(OUT / f"{name}.nbt")


def floor(t, pattern):
    """layer 0 from rows of letters: c coarse dirt, p podzol, g gravel, m mossy cobblestone, r rooted dirt, d dirt path"""
    blocks = {"c": "minecraft:coarse_dirt", "p": "minecraft:podzol", "g": "minecraft:gravel", "m": "minecraft:mossy_cobblestone",
              "r": "minecraft:rooted_dirt", "d": "minecraft:dirt_path"}
    for z, row in enumerate(pattern):
        for x, ch in enumerate(row):
            if ch in blocks:
                t.set(x, 0, z, blocks[ch])


def prints(t, steps):
    """Drekki Footprints (layer 1) where the cell is still air: a short trail a drekki once walked. Only the hazardous
    graveyards and the stable have them (Shane, 2026-11-28: in a graveyard they are a second hint of its guardian).
    steps: (x, z, facing)"""
    for x, z, facing in steps:
        if t.blocks.get((x, 1, z), ("minecraft:air",))[0] == "minecraft:air":
            t.set(x, 1, z, f"{NS}:drekki_footprints", facing=facing)


def loot_chest(t, x, z, facing):
    """one loot chest (layer 1) with the drekki sites' table (Shane, 2026-11-28: one at every drekki site). Lootr, when
    installed, turns a structure's loot chest into its own per-player chest as the structure generates"""
    t.set(x, 1, z, "minecraft:chest", nbt=Compound({"id": String("minecraft:chest"), "LootTable": String(f"{NS}:chests/drekki_site")}),
          facing=facing, type="single", waterlogged="false")


def fence_ring(t, w, d, gate_x):
    """our rancher fence around the edge (layer 1), its sides set (a template's fences are not joined when placed), a gate south"""
    for x in range(w):
        for z in range(d):
            if 0 < x < w - 1 and 0 < z < d - 1:
                continue
            if z == d - 1 and x == gate_x:
                t.set(x, 1, z, f"{NS}:rancher_fence_gate", facing="south", open="false", in_wall="false", powered="false")
                continue
            sides = {"north": z > 0 and (x == 0 or x == w - 1), "south": z < d - 1 and (x == 0 or x == w - 1),
                     "west": x > 0 and (z == 0 or z == d - 1), "east": x < w - 1 and (z == 0 or z == d - 1)}
            t.set(x, 1, z, f"{NS}:rancher_fence", waterlogged="false", **sides)


# Drekki tombs (Shane, 2026-11-28): a plain graveyard has 1 to 2 (one active stone and one either), a hazardous one 3 to 4
# (three active and one either). A = 1 active, E = 3 either, D = 2 decorative.
A, D, E = 1, 2, 3


def lone_grave(hazard):
    """two stones by a mossy wall stub with a candle and a dead bush; hazardous: four, in two rows"""
    t = Template(7, 3, 5)
    floor(t, ["cpcpcpc", "pcccccp", "ccccccc", "pcrcrcp", "cpcpcpc"])
    t.set(0, 1, 0, "minecraft:mossy_cobblestone_wall", up="true", north="none", south="none", east="none", west="none", waterlogged="false")
    t.set(0, 2, 0, "minecraft:candle", candles=1, lit="false", waterlogged="false")
    if hazard:
        t.tomb(2, 1, A)
        t.tomb(4, 1, A)
        t.tomb(1, 3, A)
        t.tomb(5, 3, E)
        t.set(6, 1, 0, "minecraft:pumpkin")
    else:
        t.tomb(2, 1, A)
        t.tomb(4, 1, E)
        t.set(6, 1, 3, "minecraft:dead_bush")
    if hazard:
        prints(t, [(3, 4, "north"), (3, 3, "north"), (3, 2, "north")])
    loot_chest(t, 0, 4, "east")
    t.save("lone_grave_hazard" if hazard else "lone_grave")


def drekki_plot(hazard):
    """a small plot in our rancher fence: two stones and a leather bench; hazardous: four stones, no bench"""
    t = Template(7, 3, 6)
    floor(t, ["ppcpcpp", "pcccccp", "ccccccc", "pcdddcp", "ccddccc", "ppcdcpp"])
    fence_ring(t, 7, 6, 3)
    if hazard:
        t.tomb(1, 1, A)
        t.tomb(3, 1, A)
        t.tomb(5, 1, A)
        t.tomb(3, 3, E)
        t.set(5, 1, 3, "minecraft:pumpkin")
    else:
        t.tomb(2, 1, A)
        t.tomb(4, 1, E)
        for x in (2, 3):
            t.set(x, 1, 3, f"{NS}:brown_tufted_leather_slab", type="bottom", waterlogged="false")
    if hazard:
        prints(t, [(2, 4, "north"), (2, 3, "north"), (2, 2, "north")])
    loot_chest(t, 1, 4, "north")
    t.save("drekki_plot_hazard" if hazard else "drekki_plot")


def ranchers_rest(hazard):
    """a broken stone ring with candles on its posts, a bench and cobwebs: three stones (one blank); hazardous:
    four drekki stones"""
    t = Template(7, 4, 7)
    floor(t, ["mggcggm", "gcccccg", "ccccccc", "gcgdgcg", "gcddcdg", "mcdddcm", "mggdggm"])
    ring = {(0, 0): 2, (6, 0): 2, (0, 6): 1, (6, 6): 2, (2, 0): 1, (4, 0): 1, (0, 3): 1, (6, 3): 1, (2, 6): 1, (4, 6): 1}
    for (x, z), h in ring.items():
        for y in range(1, h + 1):
            t.set(x, y, z, "minecraft:cracked_stone_bricks" if (x + z + y) % 2 else "minecraft:mossy_stone_bricks")
    for x, z in ((0, 0), (6, 0), (6, 6)):
        t.set(x, 3, z, "minecraft:candle", candles=2, lit="false", waterlogged="false")
    if hazard:
        t.tomb(1, 1, A)
        t.tomb(3, 1, A)
        t.tomb(5, 1, A)
        t.tomb(3, 3, E)
        t.set(5, 1, 5, "minecraft:pumpkin")
    else:
        t.tomb(1, 1, A)
        t.tomb(3, 1, E)
        t.tomb(5, 1, D)
    for x in (2, 4) if hazard else (2, 3, 4):
        t.set(x, 1, 5, f"{NS}:brown_tufted_leather_slab", type="bottom", waterlogged="false")
    t.set(1, 1, 4, "minecraft:cobweb")
    t.set(5, 1, 0, "minecraft:cobweb")
    if hazard:
        prints(t, [(3, 6, "north"), (3, 5, "north"), (3, 4, "north")])
    loot_chest(t, 5, 4, "west")
    t.save("ranchers_rest_hazard" if hazard else "ranchers_rest")


def abandoned_stable():
    """an abandoned drekki stable in disarray (spec, Abandoned stables): a broken ring of our fence with its gate open, beam
    posts, half a shingle roof, patchy planks, bedding, a hay bale, a leather bench, cobwebs, and the trough whose "Wild"
    flag brings its one or two stray drekki on its first tick (TroughBlockEntity). The inside (9 x 7) is open ground to
    wander. Writes abandoned_stable.nbt."""
    t = Template(11, 5, 9)
    floor(t, ["cpcpdcdpcpc", "pdddcdcdddp", "cdccdddcddc", "ddcddcddcdd", "cddcdddcddc", "dcddcdcddcd", "cddddcdddcc", "pcdcddcdcdp", "cpcpcpcpcpc"])
    for z in range(9):  # planks over the dirt path rows, broken
        for x in range(11):
            if t.blocks.get((x, 0, z), ("",))[0] == "minecraft:dirt_path" and (x * 7 + z * 3) % 5:
                t.set(x, 0, z, f"{NS}:rancher_planks")
    gaps = {(0, 3), (10, 5), (4, 8), (7, 8), (2, 0), (9, 0)}
    for x in range(11):
        for z in range(9):
            edge = x in (0, 10) or z in (0, 8)
            if not edge or (x, z) in gaps or (x, z) in ((0, 0), (10, 0), (0, 8), (10, 8)):
                continue
            if z == 0 and x == 5:
                t.set(x, 1, z, f"{NS}:rancher_fence_gate", facing="south", open="true", in_wall="false", powered="false")
                continue
            along_x = z in (0, 8)
            prev, nxt = ((x - 1, z), (x + 1, z)) if along_x else ((x, z - 1), (x, z + 1))
            sides = {"north": False, "south": False, "east": False, "west": False}
            for (px, pz) in (prev, nxt):
                if (px, pz) in gaps or not (0 <= px <= 10 and 0 <= pz <= 8):
                    continue
                if along_x:
                    sides["west" if px < x else "east"] = True
                else:
                    sides["north" if pz < z else "south"] = True
            t.set(x, 1, z, f"{NS}:rancher_fence", waterlogged="false", **sides)
    for x, z, h in ((0, 0, 3), (10, 0, 2), (0, 8, 3), (10, 8, 3)):
        for y in range(1, h + 1):
            t.set(x, y, z, f"{NS}:rancher_beam", axis="y")
    for x in range(0, 11):  # half the roof, over the back, with holes
        for z in range(5, 9):
            if (x + z) % 4 and not (x in (4, 5) and z == 6):
                t.set(x, 4, z, f"{NS}:rancher_shingles_slab", type="bottom", waterlogged="false")
    t.set(5, 1, 6, f"{NS}:trough", nbt=Compound({"id": String(f"{NS}:trough"), "Wild": Byte(1)}),
          facing="north", left="false", right="false", diet=0, color=0)
    for x in (2, 3):
        t.set(x, 1, 6, f"{NS}:straw_bedding")
    t.set(2, 1, 7, "minecraft:hay_block", axis="y")
    for x in (7, 8):
        t.set(x, 1, 2, f"{NS}:brown_tufted_leather_slab", type="bottom", waterlogged="false")
    t.set(1, 3, 7, "minecraft:cobweb")
    t.set(9, 1, 1, "minecraft:cobweb")
    t.set(9, 3, 7, "minecraft:cobweb")
    prints(t, [(5, 1, "south"), (5, 2, "south"), (5, 4, "south"), (5, 5, "south"), (4, 5, "west"), (6, 4, "east"), (7, 4, "east")])
    loot_chest(t, 8, 7, "west")
    t.save("abandoned_stable")


if __name__ == "__main__":
    for h in (False, True):
        lone_grave(h)
        drekki_plot(h)
        ranchers_rest(h)
    abandoned_stable()
    print("written to", OUT)
