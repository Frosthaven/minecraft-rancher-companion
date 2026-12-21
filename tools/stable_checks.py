"""Checks on the Drekki Stable's blueprints (tools/stable_blueprints.py runs them on every level before it writes a file;
any failure stops the run).

- palette: only vanilla blocks, this mod's blocks, MineColonies' rack and Structurize's keep-the-world placeholder
  (Shane, 2026-12-07: no block a player cannot get without another mod)
- ground: no air in the ground row y -1 (air there dug a trench under the eaves: spec, Part 2 review fixes, finding 7)
- stacks: no hay bale or barrel on another one with room to stand on top (a builder takes such a top for its place to
  work from and never climbs up: the level 4 upgrade stuck for good, 2026-12-07)
- dark: no walkable cell under a roof, nor in the fenced yard, at block light 0 (a monster spawns there at night;
  Shane, 2026-12-07); the game's own reading is the colony GameTest StableLightTests.upgradesLeaveNoDarkCellAndNoItem
- upgrades: from each level to the next, no lantern, straw bedding or footprints loses the block it hangs or stands on
  (the builder removed it and the block dropped as an item in the new level: level 3's front eave lanterns lay inside
  the level 4 barn, 2026-12-07)
- reach: a walk from outside the footprint (flat ground all round) to a spot beside the hut, each rack, each trough, the
  mailbox and the board, and to each marked spot (the loft, the board's reading spots); every floor spot at y 0 inside
  the footprint reachable (no closed pocket)
- fixtures: from level 3 one mailbox (tagged "mailbox"), from level 4 one Drekki Adventure Board (six parts whose
  numbers fit their cells, the master tagged "adventure_board"); each stays in the same cells with the same state at
  every later level (an upgrade that changes one removes it: the mailbox's owner and courier, the board's links)
- fronts: the cells in front of a board, 1 to 3 blocks out across its width and up to 3 high, let a player through (a
  reader stands 2 to 3 blocks back)

The walk is a simple model of a citizen: a spot is walkable when its block and the one above let an entity through and
the block below holds it (a fence, gate or lantern does not); a step goes to a side neighbor on the same level, one up
(with room for the head) or one down. MineColonies' own path search is the GameTest's (StableBuilderTests).
"""
from collections import deque

NS = "rancher_companion"
AIR = "minecraft:air"
KEEP = "structurize:blocksubstitution"
ALLOWED = {"minecolonies:blockminecoloniesrack", KEEP}
THROUGH = {AIR, f"{NS}:drekki_footprints", f"{NS}:straw_bedding"}  # an entity walks through (carpet, prints)
MAILBOX, BOARD = f"{NS}:mailbox", f"{NS}:drekki_adventure_board"
# too tall or too small to stand on (a mailbox's box and a board's panel have no full top: nothing spawns there)
NO_FLOOR = {f"{NS}:rancher_fence", f"{NS}:rancher_fence_gate", "minecraft:lantern", MAILBOX, BOARD}


def palette(level, blocks):
    """the blocks of a level that are neither vanilla, ours, the rack nor the placeholder"""
    names = {s[0] for s in blocks.values()}
    return sorted(f"level {level}: {n}" for n in names if not (n.startswith("minecraft:") or n.startswith(NS + ":") or n in ALLOWED))


def ground(level, blocks):
    return sorted(f"level {level}: air in the ground row at {q}" for q, s in blocks.items() if q[1] == -1 and s[0] == AIR)


STACKED = {"minecraft:hay_block", "minecraft:barrel"}


def stacks(level, blocks):
    """decor stacked two high with two free blocks above: a top no citizen climbs onto"""
    out = []
    for (x, y, z), st in blocks.items():
        below = blocks.get((x, y - 1, z))
        if st[0] in STACKED and below and below[0] in STACKED \
                and all(blocks.get((x, y + k, z), (AIR,))[0] in THROUGH for k in (1, 2)):
            out.append(f"level {level}: {st[0]} stacked two high at {(x, y, z)}")
    return sorted(out)


def reach(level, blocks, targets, spots):
    """targets: (name, block position), reached from a side neighbor at its height; spots: (name, walkable position).
    Returns what cannot be reached."""
    xs = [q[0] for q in blocks]; ys = [q[1] for q in blocks]; zs = [q[2] for q in blocks]
    lo, hi = (min(xs), min(ys), min(zs)), (max(xs), max(ys), max(zs))

    def name(x, y, z):
        if lo[0] <= x <= hi[0] and lo[2] <= z <= hi[2]:
            s = blocks.get((x, y, z))
            return s[0] if s else (KEEP if y < 0 else AIR)
        return KEEP if y < 0 else AIR  # outside: flat ground

    def through(x, y, z):
        return name(x, y, z) in THROUGH

    def stand(x, y, z):
        below = name(x, y - 1, z)
        return through(x, y, z) and through(x, y + 1, z) and below not in THROUGH and below not in NO_FLOOR

    def inside(x, z):
        return lo[0] <= x <= hi[0] and lo[2] <= z <= hi[2]

    start = [(x, 0, z) for x in range(lo[0] - 1, hi[0] + 2) for z in range(lo[2] - 1, hi[2] + 2)
             if not inside(x, z) and stand(x, 0, z)]
    seen, todo = set(start), deque(start)
    while todo:
        x, y, z = todo.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, nz = x + dx, z + dz
            if not (lo[0] - 1 <= nx <= hi[0] + 1 and lo[2] - 1 <= nz <= hi[2] + 1):
                continue
            for dy in (0, 1, -1):
                ny = y + dy
                if not (0 <= ny <= hi[1] + 1) or (nx, ny, nz) in seen or not stand(nx, ny, nz):
                    continue
                if dy == 1 and not through(x, y + 2, z):
                    continue  # no room for the head on the step up
                if dy == -1 and not through(nx, y + 1, nz):
                    continue
                seen.add((nx, ny, nz))
                todo.append((nx, ny, nz))
    out = []
    for n, (x, y, z) in targets:
        if not any((x + dx, y, z + dz) in seen for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            out.append(f"level {level}: no walk to the {n} at {(x, y, z)}")
    for n, q in spots:
        if q not in seen:
            out.append(f"level {level}: no walk to the {n} at {q}")
    pockets = [(x, 0, z) for x in range(lo[0], hi[0] + 1) for z in range(lo[2], hi[2] + 1) if stand(x, 0, z) and (x, 0, z) not in seen]
    if pockets:
        more = f" and {len(pockets) - 8} more" if len(pockets) > 8 else ""
        out.append(f"level {level}: closed floor spots (a pit or pocket) at {pockets[:8]}{more}")
    return out


# ---- block light (the game's rule: 15 at a lantern, 1 less per step; a full opaque block stops it; slabs and stairs
# stop it where the two faces between the cells together cover the whole face) ----

EMITS = {"minecraft:lantern": 15}
CLEAR = THROUGH | NO_FLOOR | {f"{NS}:hatchery", f"{NS}:trough", "minecraft:water_cauldron", "minecraft:composter",
                              "minecolonies:blockminecoloniesrack", f"{NS}:blockhutdrekkistable"}  # not full: light passes
# (MAILBOX and BOARD are in NO_FLOOR, so in CLEAR: both are noOcclusion)
SIDES = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0)}
DIRS = list(SIDES.values()) + [(0, 1, 0), (0, -1, 0)]


def _face(st, d):
    """the quarters (a 2x2 grid in world axes) a slab's or stair's face covers toward direction d; None: not shaped"""
    name, props = st[0], dict(st[1])
    full = {(0, 0), (0, 1), (1, 0), (1, 1)}
    if name.endswith("_slab"):
        t = props.get("type", "bottom")
        if t == "double":
            return full
        if d[1] != 0:
            return full if (d[1] < 0) == (t == "bottom") else set()
        return {(0, 0), (1, 0)} if t == "bottom" else {(0, 1), (1, 1)}  # (along, height): the lower or upper half
    if name.endswith("_stairs"):
        bottom = props.get("half", "bottom") == "bottom"
        f = SIDES[props["facing"]]
        low = 0 if bottom else 1  # the slab half's height row
        if d[1] != 0:  # up or down: the slab side is full, the other the step's half on the facing side
            if (d[1] < 0) == bottom:
                return full
            return {(a, b) for a in (0, 1) for b in (0, 1) if (f[0] and a == (f[0] > 0)) or (f[2] and b == (f[2] > 0))}
        if d == f:
            return full
        if d == tuple(-c for c in f):
            return {(0, low), (1, low)}
        # a side face: the slab half and the step's quarter on the facing side (along the face: x for north/south faces,
        # z for east/west faces)
        along = (f[0] > 0) if d[2] != 0 else (f[2] > 0)
        return {(0, low), (1, low), (int(along), 1 - low)}
    return None


def block_light(blocks, name):
    """the block light of every cell in the blueprint's box (with a ring of air round it); name(x, y, z) is the block
    there as stable_checks.reach sees the world"""
    xs = [q[0] for q in blocks]; ys = [q[1] for q in blocks]; zs = [q[2] for q in blocks]
    lo, hi = (min(xs) - 1, min(ys), min(zs) - 1), (max(xs) + 1, max(ys) + 2, max(zs) + 1)
    light = {}
    todo = deque()
    for q, s in blocks.items():
        if s[0] in EMITS:
            light[q] = EMITS[s[0]]
            todo.append(q)

    def state(q):
        return blocks.get(q) or (name(*q),)

    while todo:
        q = todo.popleft()
        here = light[q]
        if here <= 1:
            continue
        a = state(q)
        for d in DIRS:
            n = (q[0] + d[0], q[1] + d[1], q[2] + d[2])
            if not all(lo[i] <= n[i] <= hi[i] for i in range(3)) or light.get(n, 0) >= here - 1:
                continue
            b = state(n)
            if b[0] not in CLEAR and not b[0].endswith(("_slab", "_stairs")):
                continue  # a full opaque block
            fa = _face(a, d) if len(a) > 1 else None
            fb = _face(b, tuple(-c for c in d)) if len(b) > 1 else None
            if (fa or set()) | (fb or set()) >= {(0, 0), (0, 1), (1, 0), (1, 1)}:
                continue
            light[n] = here - 1
            todo.append(n)
    return light


def dark(level, blocks, yard=None):
    """walkable cells under a roof (any block above, up to the blueprint's top) and the yard's floor ((x0, z0), (x1, z1)
    at y 0) with block light 0: a monster spawns there at night. Returns (failures, lowest roofed light, cells)"""
    def name(x, y, z):
        s = blocks.get((x, y, z))
        return s[0] if s else (KEEP if y < 0 else AIR)

    light = block_light(blocks, name)
    cells = roofed(blocks)
    if yard:
        (x0, z0), (x1, z1) = yard
        cells += [q for q in walkable(blocks) if q[1] == 0 and x0 <= q[0] <= x1 and z0 <= q[2] <= z1 and q not in cells]
    bad = sorted(q for q in cells if light.get(q, 0) == 0)
    out = [f"level {level}: {len(bad)} dark walkable cells (block light 0, roofed or in the yard) at {bad[:10]}{' ...' if len(bad) > 10 else ''}"] if bad else []
    return out, min((light.get(q, 0) for q in cells), default=15), len(cells)


def walkable(blocks):
    """cells inside the blueprint's box an entity can stand in (its block and the one above let it through; the block
    below holds it)"""
    xs = [q[0] for q in blocks]; ys = [q[1] for q in blocks]; zs = [q[2] for q in blocks]
    lo, hi = (min(xs), min(ys), min(zs)), (max(xs), max(ys), max(zs))

    def name(x, y, z):
        s = blocks.get((x, y, z))
        return s[0] if s else (KEEP if y < 0 else AIR)

    return [(x, y, z) for x in range(lo[0], hi[0] + 1) for y in range(0, hi[1] + 1) for z in range(lo[2], hi[2] + 1)
            if name(x, y, z) in THROUGH and name(x, y + 1, z) in THROUGH and name(x, y - 1, z) not in THROUGH | NO_FLOOR]


# ---- upgrades: blocks that need a support (MineColonies' upgrade order, 1.1.1368: BUILD_SOLID bottom up, then
# CLEAR_NON_SOLIDS top down sets air where the new level has air, then DECORATE; a different block in the world is
# removed first (Structurize's StructurePlacer: removeBlock, then the new state), the same block only changes state) ----

LANTERN, BEDDING_ID, PRINTS_ID = "minecraft:lantern", f"{NS}:straw_bedding", f"{NS}:drekki_footprints"
NEEDS_SUPPORT = {LANTERN, BEDDING_ID, PRINTS_ID}


def support_of(pos, st):
    """the cell a support-dependent block stands or hangs on: a hanging lantern's block above, else the one below"""
    up = st[0] == LANTERN and dict(st[1]).get("hanging") == "true"
    return (pos[0], pos[1] + (1 if up else -1), pos[2]), up


def holds(st, up):
    """does this block hold a lantern hanging under it (up) or standing on it, or (for a carpet or prints) anything
    resting on it: a full block, a fence post, a slab or stair with its full face toward the lantern"""
    name, props = st[0], dict(st[1])
    if name in (AIR, KEEP):
        return name == KEEP  # the world's own ground
    if name in NEEDS_SUPPORT:
        return False
    if name.endswith("_slab"):
        return props.get("type") == "double" or props.get("type") == ("bottom" if up else "top")
    if name.endswith("_stairs"):
        return props.get("half") == ("bottom" if up else "top")
    return name.endswith("_fence") or name not in CLEAR


def upgrades(levels):
    """levels: [(level, blocks)] in order. For each upgrade N to N+1, every lantern, straw bedding and footprints of
    level N whose support block is not the same block (still holding it) in level N+1 fails, unless it is a hanging
    lantern whose own cell gets a block of level N+1 (placed bottom up before its support above changes; a lantern
    standing on a changed support goes first: the support is removed below it). Air at the cell is no such block: the
    builder clears top down, so a support above goes before the lantern under it."""
    out = []
    for (n, a), (_, b) in zip(levels, levels[1:]):
        for pos, st in sorted(a.items()):
            if st[0] not in NEEDS_SUPPORT:
                continue
            sup, up = support_of(pos, st)
            was = a.get(sup) or ((KEEP,) if sup[1] < 0 else (AIR,))
            now = b.get(sup) or ((KEEP,) if sup[1] < 0 else (AIR,))
            if now[0] == was[0] and holds(now if len(now) > 1 else (now[0], ()), up):
                continue
            cell = b.get(pos, (AIR,))
            if up and cell[0] not in NEEDS_SUPPORT and cell[0] != AIR:
                continue
            out.append(f"level {n} to {n + 1}: the {st[0]} at {pos} loses its support at {sup} ({was[0]} -> {now[0]}; "
                       f"the cell becomes {cell[0]})")
    return out


def roofed(blocks):
    """the walkable cells with a block above them (the roof's rule: any block up to the blueprint's top)"""
    hi = max(q[1] for q in blocks)
    return [q for q in walkable(blocks) if any(blocks.get((q[0], y, q[2]), (AIR,))[0] != AIR for y in range(q[1] + 1, hi + 1))]


# ---- the post corner: the mailbox and the Drekki Adventure Board ----

SIDES_XZ = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
CLOCKWISE = {"north": "east", "east": "south", "south": "west", "west": "north"}


def board_part(master, facing, part):
    """the cell of a board's part (AdventureBoardBlock.part: dx along facing's clockwise turn, dy up)"""
    sx, sz = SIDES_XZ[CLOCKWISE[facing]]
    d = part % 3 - 1
    return (master[0] + sx * d, master[1] + part // 3, master[2] + sz * d)


def readers(boards):
    """the spots a player reads each board from: 2 and 3 blocks in front of its master, on the ground row"""
    out = []
    for master, facing in boards:
        fx, fz = SIDES_XZ[facing]
        out += [(f"board reading spot {k} out", (master[0] + fx * k, master[1], master[2] + fz * k)) for k in (2, 3)]
    return out


def fronts(level, blocks, boards):
    """a board whose front (1 to 3 blocks out, across its width, rows 0 to 2 over its base) holds a block a player cannot
    pass through"""
    out = []
    for master, facing in boards:
        fx, fz = SIDES_XZ[facing]
        for part in (0, 1, 2):
            x, y, z = board_part(master, facing, part)
            for k in (1, 2, 3):
                for dy in (0, 1, 2):
                    q = (x + fx * k, y + dy, z + fz * k)
                    n = blocks.get(q, (AIR,))[0]
                    if n not in THROUGH:
                        out.append(f"level {level}: the board at {master} has {n} in front of it at {q}")
    return out


def fixtures(levels):
    """levels: [(level, blocks, tags)] in order. One mailbox from level 3 and one board from level 4, whole, tagged, each
    kept in the same cells with the same state at every later level; none below those levels"""
    out = []
    for n, blocks, tags in levels:
        mail = sorted(q for q, s in blocks.items() if s[0] == MAILBOX)
        parts = {q: dict(s[1]) for q, s in blocks.items() if s[0] == BOARD}
        masters = sorted(q for q, pr in parts.items() if pr["part"] == "1")
        if len(mail) != (1 if n >= 3 else 0):
            out.append(f"level {n}: {len(mail)} mailboxes at {mail} ({1 if n >= 3 else 0} wanted)")
        if len(masters) != (1 if n >= 4 else 0) or len(parts) != 6 * len(masters):
            out.append(f"level {n}: {len(masters)} boards of {len(parts)} parts ({1 if n >= 4 else 0} wanted, six parts each)")
        for q in mail:
            if "mailbox" not in tags.get(q, []):
                out.append(f"level {n}: the mailbox at {q} has no \"mailbox\" tag")
        for m in masters:
            facing = parts[m]["facing"]
            for part in range(6):
                c = board_part(m, facing, part)
                pr = parts.get(c)
                if pr is None or pr["part"] != str(part) or pr["facing"] != facing:
                    out.append(f"level {n}: the board at {m} lacks part {part} at {c} (has {pr})")
            if "adventure_board" not in tags.get(m, []):
                out.append(f"level {n}: the board's master at {m} has no \"adventure_board\" tag")
    for (n, a, _), (_, b, _) in zip(levels, levels[1:]):
        for q, s in sorted(a.items()):
            if s[0] in (MAILBOX, BOARD) and b.get(q) != s:
                out.append(f"level {n} to {n + 1}: the {s[0]} at {q} becomes {b.get(q, (AIR,))[0]} (it must stay as it is)")
    return out
