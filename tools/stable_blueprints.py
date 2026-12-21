"""The Drekki Stable's blueprints (spec, Part 2: the Drekki Stable): levels 1 to 5 of the MineColonies hut in one pack of
our own, "Drekki Rancher", built from this mod's blocks (rancher planks, beams, shingles, tufted leather, straw
bedding, footprints, the rancher fence) and vanilla blocks, in the style of the maintainer's stable. Only vanilla
blocks, ours, MineColonies' rack and Structurize's keep-the-world placeholder (Shane, 2026-12-07); stable_checks.py
refuses anything else.

Fixed in every level (an upgrade keeps them; compat/minecolonies/stable/StablePlacement never replaces them): the hut
block, the hatchery (tag "hatchery") and four troughs (tag "trough"), each trough its own line (a beam between), so
drekki of up to four diets eat there. Frame: the hatchery at x 0, y 0, z 0, facing south (the stable opens south);
y -1 is the foundation (tag "groundlevel"), which replaces the ground's top block. Each level contains the last (the
stall and yard, closed sides and racks, a tack room, then a barn roof with a hay loft and a bedding barn, then a
cupola and a gate arch); levels 3 to 5 are 22 wide and grow in depth and height. From level 3 a mailbox (tag
"mailbox") and from level 4 a Drekki Adventure Board (tag "adventure_board" on its master) stand inside the yard's east
fence, facing the yard (the board's front clear for a reader 2 to 3 blocks back). Each level adds vanilla barn decor
(hay, barrels, a water cauldron, a composter, a fence tack rail). Every opening is 3 wide and 2 or more high with no
door or gate to close (a closed gate kept the colony's rancher out), the loft's edge is railed, and stable_checks.py
walks from outside to the hut, every rack, every trough and the loft, and refuses closed pockets and air in the ground row.

The blueprints carry no data of our blocks (the builder loads a blueprint's block entity data onto what it places);
only the hut's own block entity data (MineColonies' schematic name, corners and tags).

Run: uv run --with nbtlib python -I tools/stable_blueprints.py
Writes src/main/resources/blueprints/rancher_companion/haven_drekki_ranch/{pack.json,icon.png,stable/drekkistable1..5.blueprint}.
"""
import gzip
import io
import json
import shutil
from pathlib import Path

import sys

import nbtlib
from nbtlib.tag import Byte, Compound, Int, IntArray, List, Short, String

sys.path.insert(0, str(Path(__file__).resolve().parent))  # python -I leaves the script's folder out
import stable_checks  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "src/main/resources/blueprints/rancher_companion/haven_drekki_ranch"
NS = "rancher_companion"
PACK_NAME = "Drekki Rancher"
DATA_VERSION = 3955  # 1.21.1
HUT = f"{NS}:blockhutdrekkistable"
HUT_AT = (-5, 0, 3)  # the hut block, relative to the hatchery, in every level
TROUGHS = [(-4, 0, 0), (-2, 0, 0), (2, 0, 0), (4, 0, 0)]


def st(name, **props):
    """a block state: its id and its properties as text"""
    return (name if ":" in name else f"{NS}:{name}", tuple(sorted((k, str(v).lower()) for k, v in props.items())))


AIR = st("minecraft:air")
PLANKS, BEAM_Y = st("rancher_planks"), st("rancher_beam", axis="y")
SHINGLES, BEDDING, LEATHER = st("rancher_shingles"), st("straw_bedding"), st("tufted_leather")
GRASS, PATH, STONE = st("minecraft:grass_block", snowy=False), st("minecraft:dirt_path"), st("minecraft:cobblestone")
SMOOTH = st("minecraft:smooth_stone")
HAY = st("minecraft:hay_block", axis="y")
BARREL = st("minecraft:barrel", facing="up", open=False)
CAULDRON = st("minecraft:water_cauldron", level=3)
COMPOSTER = st("minecraft:composter", level=0)
LANTERN_BEAM = st("rancher_beam", axis="y")  # a beam end in the stall's roof (levels 1 to 3) and loft floor (4, 5)
TIE_Y, TIE_Z = 7, 5  # the barn's tie beam (levels 4 and 5)
PRINTS_Z = 10  # the footprint rows of levels 3 and 4 stay in the yard at every later level (their dirt path too)
# the post corner on the inside of the yard's east fence, the same cells at every level that has it (spec, "Drekki
# Adventure Board": blueprint blocks): the mailbox from level 3 beside the fence lantern, the Drekki Adventure Board from
# level 4 just south of it, both facing west into the yard; a visitor coming in at the gate turns right along the fence,
# and the yard's open middle is the board's reading room (stable_checks.fixtures)
MAILBOX_AT = (6, 0, PRINTS_Z)
BOARD_AT = (6, 0, PRINTS_Z + 2)  # the board's master (part 1, bottom middle); parts 0..5 from AdventureBoardBlock.part
FIXTURE_FACING = "west"
# Structurize's placeholder: the builder leaves the world's block there (the ground under the eaves, outside the yard)
KEEP = st("structurize:blocksubstitution")


SIDES = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}
CLOCKWISE = {"north": "east", "east": "south", "south": "west", "west": "north"}


def board_parts(master, facing):
    """a board's six cells by part, as AdventureBoardBlock.part places them"""
    side = SIDES[CLOCKWISE[facing]]
    return {part: (master[0] + side[0] * (part % 3 - 1), master[1] + part // 3, master[2] + side[2] * (part % 3 - 1)) for part in range(6)}


def slab(name, half="bottom"):
    return st(f"{name}_slab", type=half, waterlogged=False)


def stairs(name, facing, half="bottom"):
    return st(f"{name}_stairs", facing=facing, half=half, shape="straight", waterlogged=False)


class Plan:
    """one level: blocks by position in the hatchery's frame"""

    def __init__(self, level):
        self.level = level
        self.blocks = {}
        self.tags = {}
        self.targets = []  # (name, position): a block the rancher must walk up to (the hut, racks, troughs)
        self.spots = []  # (name, position): a spot a citizen must walk to (the loft)
        self.yard_box = None  # the fenced yard's floor, ((x0, z0), (x1, z1)): no dark cell there either
        self.boards = []  # (master, facing) of each Drekki Adventure Board (stable_checks.fixtures reads its front)

    def set(self, p, s):
        self.blocks[p] = s

    def box(self, a, b, s):
        for x in range(min(a[0], b[0]), max(a[0], b[0]) + 1):
            for y in range(min(a[1], b[1]), max(a[1], b[1]) + 1):
                for z in range(min(a[2], b[2]), max(a[2], b[2]) + 1):
                    self.set((x, y, z), s)

    def tag(self, p, name):
        self.tags.setdefault(p, []).append(name)

    # ---- the parts ----

    def ground(self, x0, x1, z0, z1, s=GRASS):
        self.box((x0, -1, z0), (x1, -1, z1), s)

    def fence_line(self, a, b):
        self.box(a, b, st("rancher_fence"))

    def lantern(self, p, hanging=True):
        self.set(p, st("minecraft:lantern", hanging=hanging, waterlogged=False))

    def troughs_and_hatchery(self):
        self.set((0, 0, 0), st("hatchery", facing="south", color=0))
        self.tag((0, 0, 0), "hatchery")
        for p in TROUGHS:
            self.set(p, st("trough", facing="south", left=False, right=False, diet=0, color=0))
            self.tag(p, "trough")
            self.targets.append(("trough", p))
        for x in (-3, 3):  # a beam between each pair: four lines of one trough
            self.box((x, 0, 0), (x, 3, 0), BEAM_Y)
        for x in (-1, 1):
            self.set((x, 0, 0), BEDDING)

    def stall(self, half, depth, enclosed, loft=False):
        """the stall: plank foundation, bedding floor, back wall (planks low, tufted leather high), beams at the
        corners, side walls (half height in level 1, full from level 2), the open front with a 3-wide way in"""
        w = half + 1
        self.ground(-w, w, -1, depth + 1, PLANKS)
        self.box((-half, 0, 1), (half, 0, depth), AIR)
        for x in range(-half, half + 1):
            for z in range(1, depth + 1):
                self.set((x, 0, z), BEDDING)  # a straw floor, as the maintainer's stable
        self.box((-w, 0, -1), (w, 1, -1), PLANKS)
        self.box((-w, 2, -1), (w, 3, -1), LEATHER)
        for x in (-w, w):
            self.box((x, 0, -1), (x, 3, -1), BEAM_Y)
            self.box((x, 0, depth + 1), (x, 3, depth + 1), BEAM_Y)
            self.box((x, 0, 0), (x, 1, depth), PLANKS)
            if enclosed:
                self.box((x, 2, 0), (x, 3, depth), LEATHER)
        # a side way in on the east, near the stall's back (z 1..3): a citizen coming from behind the stall walks in
        # without going round to the yard (MineColonies' path search gave up at the back wall: Part 2 review, finding 7)
        self.box((w, 0, 1), (w, 2, 3), AIR)
        # the front: fence either side of a 3-wide opening at x -1..1
        for x in range(-half, half + 1):
            self.set((x, 0, depth + 1), st("rancher_fence") if abs(x) > 1 else AIR)
        self.ground(-1, 1, depth + 1, depth + 1, PATH)
        top = None
        if loft:
            top = self.barn_roof(half, depth)
        else:  # the roof at y 4: shingles over planks, eaves of slabs; the hatchery's 3x3 is covered, its column below clear
            self.box((-w - 1, 4, -2), (w + 1, 4, depth + 2), slab("rancher_shingles"))
            self.box((-w, 4, -1), (w, 4, depth + 1), SHINGLES)
        for x in (-2, 2):  # the stall's own two, each under a beam end that every level keeps (the roof, then the loft floor)
            self.set((x, 4, 2), LANTERN_BEAM)
            self.lantern((x, 3, 2))
        return top

    def barn_roof(self, half, depth):
        """levels 4 and 5: the stall's walls rise to a pitched roof (ridge east to west, eaves at y 6) over a hay loft
        at y 4 on the back half (the hatchery's cover), stairs up the east wall, a fence rail on the loft's edge"""
        w = half + 1
        top = lambda z: 6 + min(z + 2, depth + 2 - z)  # the roof's height over row z
        for z in range(-2, depth + 3):
            y, up, down = top(z), z + 2, depth + 2 - z
            self.box((-w - 1, y, z), (w + 1, y, z), SHINGLES if up == down else stairs("rancher_shingles", "south" if up < down else "north"))
            if z < -1 or z > depth + 1:
                continue
            for x in range(-w, w + 1):
                wall = x in (-w, w) or z in (-1, depth + 1)
                self.box((x, 4, z), (x, y - 1, z), PLANKS if wall else AIR)
            if z in (-1, depth + 1):
                for x in (-w, w):
                    self.box((x, 4, z), (x, y - 1, z), BEAM_Y)
        edge = depth - 3  # the loft's railed row; the stairs end beside it
        self.box((-half, 4, 0), (half - 1, 4, edge), PLANKS)
        self.box((half, 4, 0), (half, 4, edge - 1), PLANKS)
        self.box((-half, 5, edge), (half - 1, 5, edge), st("rancher_fence"))
        for i in range(4):
            self.set((half, i, depth - i), stairs("rancher_planks", "north"))
        self.spots.append(("hay loft", (0, 5, edge - 1)))
        # a tie beam across the barn in front of the loft, above any head, the same row at levels 4 and 5: two lanterns
        # hang from it (a lantern under the roof itself lost its stair when level 5's roof grew, and dropped)
        self.box((-half, TIE_Y, TIE_Z), (half, TIE_Y, TIE_Z), st("rancher_beam", axis="x"))
        for x in (-3, 3):
            self.lantern((x, TIE_Y - 1, TIE_Z))
        # the back eave's slab row stays under the barn's eave as a pent roof: the back lanterns of levels 1 to 3 keep
        # their support (stable_checks.upgrades)
        self.box((-w - 1, 4, -2), (w + 1, 4, -2), slab("rancher_shingles"))
        # under the stairs: a barrel and hay (no low gap to crawl into)
        self.set((half, 0, depth - 1), BARREL)
        self.box((half, 0, depth - 2), (half, 1, depth - 2), HAY)
        # hay along the loft's back wall
        self.box((-half, 5, 0), (2, 5, 0), HAY)
        return top

    def yard(self, half, z0, z1, gate_z):
        """the fenced yard in front: grass, a dirt path from the stall's way in to the yard's, rancher fence all round,
        a 3-wide way in (no gate: a rancher coming from the colony walks in, as the drekki walk out to its path)"""
        w = half + 1
        self.ground(-w, w, z0, z1)
        self.box((-half, 0, z0), (half, 2, z1 - 1), AIR)
        for z in range(z0, z1):
            self.set((0, -1, z), PATH)
        for x in (-w, w):
            self.fence_line((x, 0, z0), (x, 0, z1))
        self.fence_line((-w, 0, gate_z), (w, 0, gate_z))
        self.box((-1, 0, gate_z), (1, 2, gate_z), AIR)  # a 3-wide way in with no gate: citizens and drekki pass, nothing to close
        self.set((0, -1, gate_z), PATH)
        for x in (-1, 1):
            self.set((x, -1, gate_z), PATH)

    def racks(self, spots):
        for p, facing in spots:
            self.set(p, st("minecolonies:blockminecoloniesrack", facing=facing, variant="blockrackemptysingle"))
            self.targets.append(("rack", p))

    def wing(self, x0, x1, z0, z1, door_z, side, inside, outer=None):
        """a side room: plank and leather walls, a shingle roof at y 4, a 3-wide way in from the stall (no door block:
        nothing to close on a drekki), the given floor inside"""
        self.ground(x0, x1, z0, z1, PLANKS)
        self.box((x0, 0, z0), (x1, 3, z1), PLANKS)
        self.box((x0, 2, z0), (x1, 3, z1), LEATHER)
        self.box((x0 + 1, 0, z0 + 1), (x1 - 1, 3, z1 - 1), AIR)
        for x in range(x0 + 1, x1):
            for z in range(z0 + 1, z1):
                self.set((x, 0, z), inside)
        for x, z in ((x0, z0), (x0, z1), (x1, z0), (x1, z1)):
            self.box((x, 0, z), (x, 3, z), BEAM_Y)
        wall = x1 if side < 0 else x0
        self.box((wall, 0, door_z - 1), (wall, 2, door_z + 1), AIR)  # the way in, 3 wide and 3 high
        if outer is not None:  # a way in from outside too, on the far wall (the stall's side way in leads into this room)
            far = x0 if side < 0 else x1
            self.box((far, 0, outer - 1), (far, 2, outer + 1), AIR)
        # the roof: no eaves on the inner side (the stall or the yard), and the edge only where no wall stands higher
        for x in range(x0 - 1 if side < 0 else x0, (x1 if side < 0 else x1 + 1) + 1):
            for z in range(z0 - 1, z1 + 2):
                had = self.blocks.get((x, 4, z))
                if x0 < x < x1 and z0 < z < z1 or x0 <= x <= x1 and z0 <= z <= z1 and (had is None or had[0].endswith("_slab")):
                    self.set((x, 4, z), SHINGLES)  # over a neighbor's eave too
                elif had is None:
                    self.set((x, 4, z), slab("rancher_shingles"))
        self.lantern(((x0 + x1) // 2, 3, (z0 + z1) // 2))

    def mailbox(self, p, facing):
        """a mailbox, its door toward facing, tagged "mailbox" (the stable gives it to the colony's owner: StableSite)"""
        self.set(p, st("mailbox", facing=facing, flag=False, color=0))
        self.tag(p, "mailbox")
        self.targets.append(("mailbox", p))

    def board(self, master, facing):
        """a Drekki Adventure Board, 3 wide and 2 high, its front toward facing: part (dx + 1) + 3 * dy with dx along
        facing's clockwise turn (AdventureBoardBlock.part); the master tagged "adventure_board" (made ownerless: a
        colony board, StableSite)"""
        for part, q in board_parts(master, facing).items():
            self.set(q, st("drekki_adventure_board", facing=facing, part=part, color=0, status="idle"))
        self.tag(master, "adventure_board")
        self.targets.append(("adventure board", master))
        self.boards.append((master, facing))

    def prints(self, xs, z):
        """a short trail of Drekki Footprints on dirt path (the yard's walk; spec, Trails)"""
        for x in xs:
            self.set((x, -1, z), PATH)
            self.set((x, 0, z), st("drekki_footprints", facing="east"))


def level_plan(level):
    """the design of one level (sizes grow; each adds a feature and some barn decor). Levels 4 and 5 keep level 3's
    width (22) and grow in depth and height: the barn roof and hay loft, the bedding barn beside the yard."""
    half = {1: 5, 2: 6, 3: 6, 4: 6, 5: 6}[level]
    depth = {1: 3, 2: 4, 3: 4, 4: 6, 5: 7}[level]
    yard = {1: 4, 2: 5, 3: 6, 4: 7, 5: 9}[level]
    p = Plan(level)
    gate_z = depth + 2 + yard
    p.yard(half, depth + 2, gate_z, gate_z)
    top = p.stall(half, depth, enclosed=level >= 2, loft=level >= 4)
    p.troughs_and_hatchery()
    # by the stalls: hay east of the troughs; a water cauldron in the yard (every level)
    p.set((5, 0, 0), HAY)  # one high: a builder takes the top of a two-high stack for a place to stand and never gets up there
    p.set((-half, 0, depth + 2), CAULDRON)
    if level >= 2:  # stock: racks against the back wall, west of the troughs; a barrel, a composter
        p.racks([((x, 0, 0), "south") for x in range(-half, -4)])
        p.set((6, 0, 0), BARREL)
        p.set((half, 0, depth + 2), COMPOSTER)
    if level >= 3:  # the tack room on the west side, more racks, a fence tack rail, barrels; hay by the yard's gate
        x1 = -half - 1
        p.wing(x1 - 5, x1, -1, depth + 1, depth - 1, -1, AIR)  # a plank floor (the ground row)
        p.racks([((x1 - 4, 0, 0), "east"), ((x1 - 4, 0, 1), "east"), ((x1 - 4, 0, 3), "east")])
        p.fence_line((x1 - 2, 0, 0), (x1 - 1, 0, 0))
        for z in (2, 4):
            p.set((x1 - 4, 0, z), BARREL)
        p.set((half, 0, gate_z - 1), HAY)
        p.set((-half, 0, gate_z - 1), HAY)
        p.prints(range(-half + 1, -1), PRINTS_Z)
    if level >= 4:  # the bedding barn west of the yard, behind the tack room: hay, a barrel, a composter
        x0, x1, z0 = -half - 6, -half - 1, depth + 1
        p.wing(x0, x1, z0, z0 + 6, z0 + 3, -1, BEDDING, outer=z0 + 3)
        p.set((x0 + 1, 0, z0 + 1), HAY)
        p.set((x0 + 2, 0, z0 + 1), HAY)
        p.set((x0 + 1, 0, z0 + 5), BARREL)
        p.set((x1 - 1, 0, z0 + 5), COMPOSTER)
        p.prints(range(2, half), PRINTS_Z)
    if level >= 5:  # the gate arch, a cupola on the ridge, a fuller loft, hay and barrels at the gate
        for x in (-2, 2):
            p.box((x, 0, gate_z), (x, 3, gate_z), BEAM_Y)
        p.box((-3, 4, gate_z - 1), (3, 4, gate_z + 1), slab("rancher_shingles"))
        p.box((-2, 4, gate_z), (2, 4, gate_z), SHINGLES)
        p.lantern((0, 3, gate_z))
        p.prints(range(-half + 1, half), depth + 7)
        ridge = top(3) + 1
        for x in (-1, 1):
            for z in (3, 4):
                p.box((x, ridge, z), (x, ridge + 1, z), BEAM_Y)
        p.box((-2, ridge + 2, 2), (2, ridge + 2, 5), slab("rancher_shingles"))
        p.box((-1, ridge + 2, 3), (1, ridge + 2, 4), SHINGLES)
        p.lantern((0, ridge + 1, 3))
        p.box((-half, 5, 1), (-3, 5, 1), HAY)
        p.set((-half + 1, 0, gate_z - 1), HAY)
        for x in (-3, 3):
            p.set((x, 0, gate_z + 1), BARREL)
    if level >= 3:
        p.mailbox(MAILBOX_AT, FIXTURE_FACING)
    if level >= 4:
        p.board(BOARD_AT, FIXTURE_FACING)
    eave_lights(p, level, half, depth, gate_z, top)
    p.yard_box = ((-half, depth + 2), (half, gate_z - 1))
    p.set(HUT_AT, st(HUT, facing="south"))
    p.targets.append(("hut", HUT_AT))
    p.tag((0, -1, 0), "groundlevel")
    return p


def eave_lights(p, level, half, depth, gate_z, top):
    """lanterns outside the walls, where a barn hangs them (spec, "The stable's lighting"), each on a block that every
    later level keeps unchanged (an upgrade that takes a lantern's support away drops the lantern as an item:
    stable_checks.upgrades): two under the back eave (its slab row stays under the barn's eave from level 4), one behind
    the tack room and one under its west eave from level 3; from level 2 one standing on the yard's east fence (the post at z 10 stays a fence at
    every level); from level 4 one under the barn's west eave over the tack room's roof, two over the loft and one
    under the bedding barn's west eave. Each hangs above any head (stable_checks.dark fails a level with a dark roofed or
    yard cell)"""
    for x in (-4, 4):
        p.lantern((x, 3, -2))
    if level >= 2:
        p.lantern((half + 1, 1, PRINTS_Z), hanging=False)
    if level >= 3:
        p.lantern((-half - 4, 3, -2))
        p.lantern((-half - 7, 3, 4))  # under the tack room's west eave (its south eave moves out at level 4)
    if level >= 4:
        p.lantern((-half - 2, top(1) - 1, 1))
        p.lantern((-half - 7, 3, PRINTS_Z))  # under the bedding barn's west eave
        for x in (-4, 4):
            p.lantern((x, top(2) - 1, 2))


def fence_joins(p):
    """fences and walls join their neighbours as the game would (the builder places states as written)"""
    fence = {f"{NS}:rancher_fence"}
    joins = {f"{NS}:rancher_fence", f"{NS}:rancher_fence_gate", f"{NS}:rancher_planks", f"{NS}:rancher_beam", f"{NS}:tufted_leather"}
    for pos, (name, props) in list(p.blocks.items()):
        if name not in fence:
            continue
        x, y, z = pos
        d = {}
        for k, (dx, dz) in {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.items():
            n = p.blocks.get((x + dx, y, z + dz))
            d[k] = n is not None and n[0] in joins
        p.blocks[pos] = st("rancher_fence", waterlogged=False, **d)


def bounds(p):
    """a level's own box: its blocks and one layer of air over the roof (min and max corner, inclusive)"""
    xs = [q[0] for q in p.blocks]; ys = [q[1] for q in p.blocks]; zs = [q[2] for q in p.blocks]
    return (min(xs), min(ys), min(zs)), (max(xs), max(ys) + 1, max(zs))


def footprint(plans):
    """the box every level is written at: all levels' boxes together (level 5's), so the Build Tool's preview of level 1
    already shows the space the stable grows into, as MineColonies' own huts do (each of their levels has the size and
    anchor of the last)"""
    boxes = [bounds(p) for p in plans]
    return tuple(min(b[0][i] for b in boxes) for i in range(3)), tuple(max(b[1][i] for b in boxes) for i in range(3))


def write(p, box):
    lo, hi = box
    size = tuple(hi[i] - lo[i] + 1 for i in range(3))
    palette, index = [AIR], {AIR: 0}
    cells = []
    for y in range(size[1]):
        for z in range(size[2]):
            for x in range(size[0]):
                # air over the ground (as in MineColonies' padded huts: Structurize draws its placeholder in a preview,
                # so a footprint of placeholders hid the stable); the ground row keeps the world's blocks (no trench)
                s = p.blocks.get((x + lo[0], y + lo[1], z + lo[2]), KEEP if y + lo[1] < 0 else AIR)
                if s not in index:
                    index[s] = len(palette)
                    palette.append(s)
                cells.append(index[s])
    if len(cells) % 2:
        cells.append(0)
    ints = [((cells[i] << 16) | cells[i + 1]) - (1 << 32 if cells[i] >= 0x8000 else 0) for i in range(0, len(cells), 2)]
    anchor = tuple(HUT_AT[i] - lo[i] for i in range(3))
    name = f"drekkistable{p.level}"
    rel = lambda q: Compound({"x": Int(q[0] - HUT_AT[0]), "y": Int(q[1] - HUT_AT[1]), "z": Int(q[2] - HUT_AT[2])})
    tags = List[Compound]([Compound({"tagPos": rel(q), "tagNameList": List[Compound]([Compound({"tagName": String(n)}) for n in names])})
                           for q, names in sorted(p.tags.items())])
    hut_te = Compound({
        "id": String("minecolonies:colonybuilding"),
        "x": Short(anchor[0]), "y": Short(anchor[1]), "z": Short(anchor[2]),
        "mirror": Byte(0), "style": String(""), "type": String("minecraft:"),
        "blueprintDataProvider": Compound({
            "schematicName": String(name),
            "corner1": Compound({"x": Int(-anchor[0]), "y": Int(-anchor[1]), "z": Int(-anchor[2])}),
            "corner2": Compound({"x": Int(size[0] - 1 - anchor[0]), "y": Int(size[1] - 1 - anchor[1]), "z": Int(size[2] - 1 - anchor[2])}),
            "posTagMap": tags,
        }),
    })
    root = Compound({
        "version": Byte(1),
        "size_x": Short(size[0]), "size_y": Short(size[1]), "size_z": Short(size[2]),
        "palette": List[Compound]([Compound({"Name": String(n), **({"Properties": Compound({k: String(v) for k, v in pr})} if pr else {})})
                                   for n, pr in palette]),
        "blocks": IntArray(ints),
        "tile_entities": List[Compound]([hut_te]),
        "entities": List[Compound]([]),
        "required_mods": List[String]([String("minecolonies"), String(NS)]),
        "name": String(name),
        "architects": List[String]([String("Frosthaven")]),
        "mcversion": Int(DATA_VERSION),
        "optional_data": Compound({"structurize": Compound({"primary_offset": Compound({"x": Int(anchor[0]), "y": Int(anchor[1]), "z": Int(anchor[2])})})}),
    })
    out = PACK / "stable" / f"{name}.blueprint"
    out.parent.mkdir(parents=True, exist_ok=True)
    buf = io.BytesIO()
    nbtlib.File(root).write(buf)
    out.write_bytes(gzip.compress(buf.getvalue(), mtime=0))
    print(f"{out.relative_to(ROOT)}: {size[0]}x{size[1]}x{size[2]}, {len(palette)} states, anchor {anchor}")


def check(plans):
    """the palette, the ground row and the walks of every level; exits with the list of failures"""
    bad = []
    for p in plans:
        bad += stable_checks.palette(p.level, p.blocks) + stable_checks.ground(p.level, p.blocks) + stable_checks.stacks(p.level, p.blocks)
        bad += stable_checks.reach(p.level, p.blocks, p.targets, p.spots + stable_checks.readers(p.boards))
        bad += stable_checks.fronts(p.level, p.blocks, p.boards)
        dark, low, n = stable_checks.dark(p.level, p.blocks, p.yard_box)
        bad += dark
        print(f"level {p.level}: {n} roofed or yard cells, lowest block light {low}")
    bad += stable_checks.upgrades([(p.level, p.blocks) for p in plans])
    bad += stable_checks.fixtures([(p.level, p.blocks, p.tags) for p in plans])
    if bad:
        sys.exit("stable blueprints refused:\n  " + "\n  ".join(bad))


def main():
    plans = [level_plan(level) for level in range(1, 6)]
    for p in plans:
        fence_joins(p)
    check(plans)
    PACK.mkdir(parents=True, exist_ok=True)
    (PACK / "pack.json").write_text(json.dumps({
        "name": PACK_NAME,
        "icon": "icon.png",
        "authors": ["Frosthaven"],
        "desc": "The Drekki Stable, in the Haven style: a stall of rancher planks and tufted leather with its hatchery and "
                "troughs, a fenced yard, then a tack room, a barn roof with a hay loft, a bedding barn and a gate arch.",
        "mods": ["structurize", "minecolonies", NS],
        "version": "1",
        "pack-format": "1",
    }, indent=2) + "\n")
    shutil.copyfile(ROOT / "src/main/resources/assets/rancher_companion/textures/item/intriguing_egg.png", PACK / "icon.png")
    box = footprint(plans)
    for p in plans:
        write(p, box)


if __name__ == "__main__":
    main()
