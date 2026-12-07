"""Checks on the Drekki Stable's blueprints (tools/stable_blueprints.py runs them on every level before it writes a file;
any failure stops the run).

- palette: only vanilla blocks, this mod's blocks, MineColonies' rack and Structurize's keep-the-world placeholder
  (Shane, 2026-12-07: no block a player cannot get without another mod)
- ground: no air in the ground row y -1 (air there dug a trench under the eaves: spec, Part 2 review fixes, finding 7)
- stacks: no hay bale or barrel on another one with room to stand on top (a builder takes such a top for its place to
  work from and never climbs up: the level 4 upgrade stuck for good, 2026-12-07)
- reach: a walk from outside the footprint (flat ground all round) to a spot beside the hut, each rack and each trough,
  and to each marked spot (the loft); every floor spot at y 0 inside the footprint reachable (no closed pocket)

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
NO_FLOOR = {f"{NS}:rancher_fence", f"{NS}:rancher_fence_gate", "minecraft:lantern"}  # too tall or too small to stand on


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
