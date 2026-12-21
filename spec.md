# Drekki Rancher

A NeoForge mod for Minecraft 1.21.1. The player gets a drekki (plural drekki), a companion animal that grows with
them over time, in the spirit of chocobo breeding (Final Fantasy) and Seikrets (Monster Hunter Wilds). In lore,
drekki come from The Faraway.

## Overview

1. Early game: the player buys an Intriguing Egg from the wandering trader.
2. The player builds a hatchery and puts the egg in it. After 3 in-game days the egg is ready, and the player
   hatches it with a click.
3. The drekki grows through three stages. Growth is driven by time spent traveling with the player.
4. Travel also shapes three affinities (astral, diet, biome). Each affinity changes the drekki's look, and each
   locks in permanently at a set point in its growth.
5. The drekki collects traits over time, from biomes and from other activities.

## Egg

- Lore: the egg comes from The Faraway.
- Source: the vanilla wandering trader, in the early game. Every trader carries exactly one Intriguing Egg: the
  offer is always in its list and has one use, so each trader sells one egg and no more.
- Price: 6 eggs (vanilla chicken eggs). No emeralds.
- Implementation: NeoForge's `WandererTradesEvent` only adds to the random pools, so the offer is appended when a
  player opens the trader (server side, if the offer list does not hold it yet). The cost is an `ItemCost` of
  6 `Items.EGG`. This also works when the `trade_rebalance` feature flag is on, which the event does not cover.
- Tooltip: "This peculiar egg seems ready to hatch. Maybe I can put together a hatchery of some sort..."
- Fur color: each egg gives the drekki a random muted fur color. Special colors come only from breeding (purity
  tiers, mixed hues, rare lines). Fur never changes after the hatch.

## Style

Proposal 2026-11-16 (design page, Blocks tab, Style). Every block, item and screen the mod adds: medieval fantasy in dark
tones. Each list runs shadow to highlight.

- Steel `#2b2e35 #41454e #5d636e #8d939e`: always dark and worn, never bright iron. Frames, bands, hinges, buckles,
  rivets.
- Leather `#2e1a33 #4a2a52 #64396e #8a5a92`: moody purple, for anything padded, strapped or stitched (cushions,
  straps, carriers, saddles, screen panels).
- Wood `#2a1e16 #3b2a1f #523b2a`: dark oak for bodies and crates.
- Straw `#7e6430 #b0903f #d4b665` and feather `#3a3344 #6a5d7a #d9cfbd`: only where a nest, bedding or a creature
  calls for them.
- Leather takes dye everywhere it appears (hatchery nest, Tufted Leather, screens): a dye darkens into the same moody
  range as the purple (crease, base, puff shades at -62%, -38%, -18%).
- Thread `#d8c79a` for text on leather; glow `#7ff0dc` only for magic states (ready egg, astral eyes, rare sheen).
- Screens: a riveted steel frame, a leather panel, slots sunk into dark leather, thread text, straw progress bars.
- Open: whether the existing items (hats, carriers, tonics, barding icons) move to this palette.

### Functional blocks

The blocks the game needs, in the style (design page, Blocks tab, Functional):

- Drekki Hatchery: see Hatchery below.
- Drekki Trough: holds food; a hungry drekki eats its own diet's food from it, hatchlings through the side opening,
  bigger stages from the top. The silhouette stays the feeder the feeding loops use (`TroughBlock`'s shape). Look: a
  dark oak box with dark steel corner posts and two riveted bands, a padded leather roll along the top of every wall
  (the dyeable part, right-click with a dye), a straw bed inside with the food on it (herbivore food on fresh greens).
  A dark steel plaque on the back and each end shows the diet it holds (below).
- Trough lines (proposal 2026-11-16):
  - A trough joins the trough beside it when both face the same way (side openings on the same side) and stand side
    by side along that face, at the same height. The walls between them drop away; floor, straw and rolls run on.
  - A trough joins only along the line of its own face, so a line is always straight: one placed around a corner
    faces another way and stays on its own. No L shapes.
  - At most 10 in a line; an 11th at either end stays a separate trough with its own walls.
  - A line acts as one trough: one diet on every plaque, and food anywhere in it feeds a drekki at any part.
- One diet per trough (decided 2026-11-16, replacing one family): a trough, or a line, holds one diet: Raw, Cooked,
  Seed or Root. The first food in sets it. Food of any other diet is refused with a message ("This trough holds Raw
  food"). Empty again, the plaques go blank and it takes any diet. Which diet a food is comes from the server food
  lists (see Diet affinity).
- Plaque: shows the one diet, centered: an uncooked porkchop (Raw), a browned drumstick (Cooked), wheat seeds (Seed)
  or a carrot (Root). Bare when empty. Cooked meat is drawn browned on the straw.
- Pipes and hoppers: the trough exposes an item handler and the same rule runs there. Only listed foods of its diet
  are valid (`isItemValid`); anything else is refused and returned whole, so a pipe keeps it or routes it elsewhere.
  Into an empty trough a simulated insert of any listed food succeeds without setting the diet; the first real insert
  sets it, so a second diet arriving in the same tick is refused. Food can be extracted from below like a chest, and
  the diet clears when the last item leaves. A line shares one handler, reachable through any of its troughs.
- Hatchlings: a stage 1 drekki has no diet yet. On Random (the default) what it eats most decides it; a trough holding
  one diet steers it there. To leave its diet open, use troughs of several diets or feed it by hand. Its owner (or a
  player with Breed) can instead pick its diet on its screen: it then eats only that diet and grows into it (see "Pup
  diet pick").
- Herbivore food lies on a bed of fresh greens in the trough, so a herbivore trough reads green from any side.
- Placing (proposal 2026-11-16): the open side faces the player, like a furnace's front; sneak-place flips it to face
  away. The facing decides joining. Open: whether a trough placed against the end of a line copies the line's facing.
- A trough whose open side is walled off cannot feed stages 1 and 2; they look elsewhere (see Feeding at troughs).
- Links (2026-12-06, Permissions Part 1b): each trough links to one hatchery of its owner, the nearest when placed or
  the one its item was tuned to (right-click a hatchery with troughs in hand; the item glows). It feeds that hatchery's
  drekki and opens to that hatchery's Care grant. See "Permissions, trough links and the Drekki Stable".

### Decor blocks

Proposal 2026-11-16 (design page, Blocks tab, Decor). Optional decoration in the style; nothing needs them.

| Block | For | Forms | Look |
|-------|-----|-------|------|
| Rancher Planks | Floors, walls, wainscot | Block, slab, stairs | Dark oak boards, staggered joints, steel nail heads |
| Rancher Beam | Posts, ceiling joists | Block on any axis (like a log), slab | Dark oak grain, a riveted steel band at each end; ends show rings in a steel rim. The slab has its own textures at half height (bands down both ends, a whole ring on each end), so no face shows a cropped band |
| Tufted Leather | Walls, stall dividers | Block, slab; undyed plus the 16 dyes, each its own block as wool is (a block and a dye in a crafting grid) | Leather tufted in diamonds, a steel stud at each tuft; undyed is the style's purple, a dye darkens into the same moody range |
| Rancher Shingles | Roofs, ceilings | Block, slab, stairs | Dark slate shingles in staggered rows: steel grey, one in five tinted purple, some nail heads (not straw: too close to a hay-bale roof) |
| Straw Bedding | Floor cover | 1 px layer, like a carpet | Loose straw; no collision box, so no ceiling |
| Rancher Fence | Pens, stall fronts, corner posts | Fence, fence gate | Beam posts with a dark steel cap, plank rails; joins neighbours like any fence, so a stack is a bare pole |

Straw Bedding's recipe: two Farmer's Delight straw side by side make 3 (its rope is two straw stacked, so no clash),
and two wheat side by side make 3 too, with or without Farmer's Delight (Shane, 2026-11-27). Checked against vanilla and
every Haven pack mod: no recipe of ours matches another recipe's grid.

Open: the other recipes (a draft on the page), and whether bedding does anything for checked-in drekki.

## Hatchery

A block the player builds. Requirements:

- A ceiling over the 3x3 centered on the hatchery. With this ceiling the hatchery counts as a stable. Proposal
  2026-11-16 (design page, Hatchery tab):
  - Revised 2026-11-16: above the hatchery there must be a 3x3 group of covered columns that includes the
    hatchery's own column; it need not be centered on it, so a hatchery in a corner needs no overhang. A column is
    covered by a block with a collision box (planks, glass, leaves, slabs; not torches or carpet) with 2 to 9 blocks
    of air between the hatchery's level and it: counting the hatchery's own block as the 1st, the 4th to 11th block
    up. Lower cover (a post, a wall) is fine but does not count as roof.
  - The two blocks directly above the hatchery are air (no collision box).
  - Code, with h the hatchery's y: some offset (ox, oz) in -2..0 x -2..0 such that for every dx, dz in 0..2, some y
    in h+3..h+10 at (x+ox+dx, z+oz+dz) has a non-empty collision shape; and (x, h+1), (x, h+2) have none.
  - The roof can be any size or shape, sloped or uneven, as long as such a 3x3 sits over the hatchery.
  - Beside the hatchery that leaves 3 blocks of air above the floor, which fits a standing stage 3 (1.725 tall since
    2026-11-20). A ridden stage 3 is about 2.7 tall.
- Light level above 0 on all sides of the block.

Look (proposal, design page): in the mod's style (see Style). A dark oak chest bound in dark steel (corner posts,
two riveted bands), a leather nest with a padded rim on top (the style's purple, or any of the 16 dyes: right-click
the hatchery with a dye; one block with a color state), filled with a bed of straw (to the rim, heaped
around the egg, spilling over the sides), a few feathers tucked in. About 12 px tall. The egg rests on the straw.

The player puts the egg in the hatchery. Incubation takes 3 in-game days; the egg sits still. Then the egg is Ready:
it rocks now and then, its teal speckles pulse, a crack shows and a few motes rise, with a tooltip line. It waits as
long as the player likes.

Before it is Ready, its owner (or a player granted Manage there, 2026-12-06) takes the egg back with an empty hand on the nest, or through the nest slot on the
hatchery screen (where an egg also goes in from the inventory) (decided 2026-11-27, Shane: to trade an
egg without breaking the hatchery); the egg keeps its incubation and, if bred, its parents.

Hatching is a player action: right-click the Ready egg. Every condition is checked at that moment, the ordinary ones
(light, ceiling) and any rare-line ones. A failed check leaves the egg Ready and tells the player what failed. The
hatchery screen also shows which conditions currently pass, so a player can line up a rare line without a wiki.

## Growth

In game the stages are named, never numbered (decided 2026-11-17): stage 1 is a **Pup**, stage 2 a **Fledgling**,
stage 3 **Mature**. The spec keeps the numbers.

The drekki grows with travel time: time out in the world with its owner. Time in a carrier counts for nothing, a ghost
does not age, and by default neither does a drekki at work or at its hatchery (decided 2026-11-26 for work; server
config `age_at_work` and `age_at_home`, both off, added 2026-11-27: on, that time ages it too; time at work then also
shapes its astral and biome as travel does, time at the stable never does, see Affinities, and a pup raised at home
kindles to the sky it is under at the half-stage mark).

### Carriers

Two craftable items:

- Small carrier, shaped: `S L S / L W L / S _ S` (4 sticks, 4 leather, 1 wool of any color). No iron, so a new
  player can make one right after the hatch.
- Large carrier, shaped: `I L I / L C L / I _ I` (4 iron ingots, 3 leather, 1 small carrier). An upgrade: a drekki
  in the small carrier stays inside.
- Their items are 3D models (2026-11-20; not placeable): a crate with leather sides, a grated door, feet and a handle,
  the small one framed in wood, the large one in iron with rivets.
- Small drekki carrier: holds a stage 1 drekki.
- Large drekki carrier: holds a stage 2 drekki.
- Stage 3 cannot use a carrier at all.
- Right click a drekki with an empty carrier of the right size to put it inside. The carrier is then an item in the
  inventory with the drekki in it. A name-tagged drekki keeps its name.
- Right click the ground with a full carrier to let the drekki out. The carrier is empty again (assumption).

### Stage 1

- Length: 6 game days of travel (revised 2026-11-20, was 7; server config). Eye lock-in at 3 days, 60 minutes of play.
- Size: very small, about a slime.
- Fits the small carrier.
- No attacks, no cooldown abilities.

### Stage 2

- Length: 6 game days of travel (revised 2026-11-20, was 7; server config).
- Size: about a wolf. Revised 2026-11-20: 75% of the page's pixel model (hitbox 0.6 wide since 2026-11-20, a wolf's width, so it fits an open door; 0.975 tall; was 1.0 x 1.3).
- Needs the large carrier.
- Has its diet's basic attack (Bite or Elemental ball), no cooldown ability.

### Stage 3

- Length: permanent (fully grown).
- Size: a horse, or slightly smaller. Revised 2026-11-20: 75% of the page's pixel model, about a player's height (hitbox
  0.6 wide since 2026-11-20 so it fits an open door, whose panel leaves 0.625 at the block's middle; was 1.125 by scale, 1.5 at full size; 1.725 tall). The page's pixel table and loops stay as they are; one scale per stage
  (1, 0.75, 0.75) sets the model, hitbox, shadow, particles, travel speeds and the room it needs in the world.
- Can be mounted and ridden like a horse.
- **Growth to Mature is on since 0.5.0** (Shane, 2026-11-23; breeding is not). A Fledgling grows up after its 6 days of
  travel. Travel kept counting while growth stopped at Fledgling, so a Fledgling with 12 days or more is a Mature the
  first time it is loaded on 0.5.0. Its Fledgling barding goes back to its owner; its stance stays. (Since 0.6.0 one
  barding fits both stages, so a growing drekki keeps its barding on.)
- **A new Fledgling starts Passive** (Shane, 2026-11-23): it does not fight until its owner picks a stance. Fledglings from
  before keep their stance.
- **Riding as built (0.5.0; Shane, 2026-11-23 where named; the rest Claude's starting numbers, to tune):**
  - The saddle slot (Shane): a Mature has a fourth equipment slot, under the accessory, that takes the game's saddle. A
    drekki shows a saddle only when it wears one, and only a saddled Mature is ridden. A tombstone holds it in a fourth
    slot. Taking the saddle off under a rider puts the rider down.
  - Mounting (Shane): its owner's click on a saddled Mature mounts it, with an empty hand or any item, but for an item
    with a use of its own on a drekki (a hat, a carrier, a name tag, a lead, food, the Drekki Potion of Horizons, a train
    schedule). An unsaddled one opens its screen as before. The screen of a saddled one: the inventory key while
    riding, as a horse, or a sneak click with an item in hand. Sneak dismounts. Only the owner rides. A ghost and an
    employed drekki are not ridden; taking a job puts its rider down. Only a checked-out drekki is ridden (Shane,
    2026-11-24): one that lives at a hatchery opens its screen at the click, and a check in puts its rider down.
  - Under a rider it does nothing of its own: no goals, no fights, no catch-up. Its rider's game moves it, as a horse.
  - The rider is drawn as the design page's (client/RiderSeat): hips on the saddle of the body as it is posed each
    frame, turning with it; arms 40 degrees forward and 8 in (the reins), legs 72 forward and 22 out. The pose is set
    after other mods' (Not Enough Animations let the arms hang). A swinging or item-using arm stays the game's.
  - Barding gives armor points beside its soak, as wolf armor does (Shane, 2026-11-24): by its durability against wolf
    armor's (64 durability, 11 armor), rounded, 3 at least and 20 at most, no toughness. Fledgling wood to netherite:
    4, 6, 8, 13, 15, 20, 20; Mature: 6, 8, 12, 18, 20, 20, 20. Nearly all damage that armor cuts is soaked by
    the barding first, so the points change little: of the damage that goes past barding, only thorns (and drying
    out) is cut by armor. Jade shows the points with its own armor icons. The mod adds no
    barding line to Jade (Shane, 2026-11-24): durability is for the pack's health bar, which reads the synced stack.
  - The barding stack itself (wear, enchantments) is synced to every game (2026-11-24): `bardingItem()` is the real
    stack on the client too, for other mods' displays (a health bar's durability). Sent only when the stack changes
    (put on, taken off, worn by a hit, mended), and only to the games that track that drekki; no timer.
  - For other mods' displays, read by reflection on the client: `DrekkiEntity.dashCooldown()` (0 ready, 1 just
    dashed) and `canDash()` (it holds Four Winds).
  - Speed 0.2 as the game's movement attribute (about 8.8 blocks a second; an average horse is 0.225). The Open Road
    adds 10%. The jump key jumps about 2 blocks at once (no charge).
  - Steps (Shane, 2026-11-24): it steps up a full block as a horse does, and steps down a ledge of a block or less in
    one tick (`RideMath.STEP_DOWN`), no fall and no float, at its ground speed. Its hitbox comes from its stage the
    moment the entity exists on either side: a game is sent only the values that differ from the defaults, stage 3 is
    the default, so a Mature's hitbox once stayed the entity type's 1.5 by 2.3 on a game against the server's 0.6 by
    1.725, and the server refused every step the rider's game took ("moved wrongly", carried back each tick).
  - In the air its pose is one blend, not a switch of loops (Shane, 2026-11-24; `DrekkiAnimations.rideAir`): from the
    ground loop into the launch (legs trailing, nose up, wings out, the tail already lifting), the reach at the top,
    and on into the fall (tail high), by its smoothed rise; the glide is eased over it after 8 ticks on its wings, and
    the wingbeat over the glide while it climbs or holds its height, one continuous beat. In the air the loop is the
    glide, the jump or the fall, never the walk or the run; the dash only for the dash's own hop (under 14 ticks up).
  - Cloud Stompers: one more jump in the air. Four Winds: the sprint key dashes (a camel's dash at twice the push:
    about 20 blocks), 55 ticks between dashes.
  - Wings of Hope: the jump key held in the air flies. A wingbeat every 12 ticks pushes for 5 of them along the
    rider's up direction; the climb eases out at 0.45 a tick. Level it climbs, looking down it flies forward (about 26
    blocks a second at 55 degrees). No hover, no glide, no fuel. The server does not count it as a floating vehicle.
  - Leap of Faith: past 3 blocks of fall it sinks at 0.18 a tick, and the landing hurts no one.
  - Falls: the server forgets a fall while the drekki sinks slower than 0.3 a tick over 5 ticks, so a landing under
    wings is no fall. A real fall is the rider's.
  - Liquids: a liquid 0.9 deep or more at its feet puts the rider down. Ocean Walker and Lava Walker stand on the
    liquid as a strider does (half a block into it) when it steps on or lands from 3 blocks or less. A ridden Lava
    Walker is lavaproof; without the trait lava burns a ridden drekki as before.
  - Predator's Eye: hostile mobs within 24 blocks of a ridden holder get Glowing (every player sees it).
  - Not built: riding through a portal (the rider gets down; the drekki follows by its catch-up).
- **A drekki never suffocates** (Shane, 2026-11-23; 0.5.0): no drowning (its air never runs out) and no damage from a
  block around its head, at any stage.
- Every ability. No built-in glide or slow fall: flight comes only from the Wings of Hope trait (while
  ridden; jetpack Vector style since 2026-11-23, see Biome affinity), so only a ridden stage 3 flies.

## Drekki screen

Right click the drekki at any stage to open its screen. It shows the drekki's inventory and a 3D model. Revised
2026-11-17 (design page, UI tab): the equipment slots the stage has and the model, then two tabs beside them, one
shown at a time, with the stance buttons (stage 2 and 3) at the foot of that column, level with the hearts and food, so they stay put
whichever tab is open. Details: the health hearts and food shanks on top, then bloodline, astral, diet, biome and the mood band (its name in its color; the value, effects
and reasons such as "Hungry: -2 a minute" in a hover tooltip). Traits: two columns of five (the most a drekki carries:
9 slots and Naturally Gifted), each with a hover tooltip saying what it does, the negative marked, inherited traits
named. Stance buttons: three icons (a sword for Aggressive, a shield for Reactive, a white flag for Passive), each with a
tooltip naming the stance and what it does. Then the pack from stage 2
(nothing in its place at stage 1). No learning progress is shown. The screen is vanilla's container width.
Revised 2026-11-16, laid out like a Sophisticated Backpacks screen: the drekki part on top (equipment slots: hat; saddle
and barding at stage 3; the model; details or traits, with Drekki and Traits tabs), then its pack, then the player's
inventory and hotbar, so items move between them by click and shift-click. Equipment slots take only their own item.
Equipment slots have no text label: an empty slot shows its item's icon, dimmed (the hat slot a straw hat). The astral
line reads "Astral: <name>". A pup's diet line is its diet pick instead (Pup diet pick): "Diet:" and five cells.

Health and food: at the top of the Details tab, as vanilla's HUD draws a player's: a row of hearts (full, half, empty; ten to a
row, so a stage 3 drekki's extra hearts wrap) and a row of ten drumstick shanks for the hunger meter. Max health:
10, 30 and 50 by stage (decided 2026-11-18; Fledgling and Mature raised 2026-11-20 from 20 and 30: a Fledgling at 20
had half a tamed wolf's 40 and barely won a fight with one skeleton).

Screen style (all the mod's screens), after the UI remix's Sophisticated Backpacks redesign (minecraft-create-ui-remix,
`backpack-art.js`): the top is the remix's own leather, the body of its generated
`sophisticatedcore:textures/gui/storage_background_9.png` (sort button painted out) as a 9-slice: the 17-row top band
stays whole, and the sides and bottom edge carry the seam. The texture's body below the band is one row repeated (the
remix averages it per column, `xOnly`, so Sophisticated can glue rows), so the mod's own screens paint the body with the
remix's leather recipe instead, without that averaging: #3a2619 with `TEX.grain` at 0.12 and `TEX.blotch` at 0.18 in
overlay (`material.js`), a tile that repeats both ways. Nothing is scaled sideways; screens are Sophisticated's 9-column width (176 logical px), with vanilla's 18 px slots and 7 px margins.
Slots on the leather are the remix's storage cell (`slots_background`): dark wells. The remix draws its grey layer only
through Dark Mode Everywhere: not installed, the cells stay dark; installed and off, the layer shows light grey
(vanilla-like); the darker shades bring it back toward the art. The mod should ship the same art (or draw from the same
source) rather than a lookalike. The title sits right on the leather, with plain slots and thin rules on it.
Tabs and buttons are the dyeable leather. The player's inventory hangs below in vanilla's design (light grey panel and
bevel, vanilla slot wells, the #404040 label). Dark Mode Everywhere (in the pack) cycles four shades; as in the remix,
only the plain greys follow it (the vanilla inventory, slot wells, meter tracks) while the leather keeps its look.
Rendered by default without dark mode: the game's own light greys. The model
shows the fur color and changes with the affinities below.

The screen shows:

- Mood
- Astral affinity
- Diet affinity
- Biome affinity
- Bloodline and purity tier (for example Slate, vivid), or the rare line's name
- A traits tab:
  - Slots: one icon per slot, 2/4/5 by stage (one more with the Drekki Potion of Horizons), filled first, the negative marked. Hover shows the trait's tooltip.
  - Naturally Gifted, when it has it, beside the slots as a free trait.
  - Inherited traits are active from the hatch, past the cap too (no sleeping traits since 2026-11-26).
  - Learning: a progress bar for each counted activity the drekki has started (for example 3/5 phantoms). One-off
    triggers stay hidden until learned.

Inventory by stage. Items stay in their slots when the drekki grows.

- Stage 1: no pack (the hat slot only, see Look).
- Revised 2026-11-20: a drekki gets no storage from growing. Storage comes from a bag in its accessory slot (stage 2 and 3;
  accessory, not bag: other accessories may come later),
  drawn on the drekki: two bags side by side on top of the back, either side of the spine, behind the saddle, with a
  strap over both (not on the flanks: the folded wings flare outward toward the back and would cut through them).
  - Drekki Satchel (stage 2 and 3): 9 slots; small pouches with a brass buckle.
  - Saddlebag (stage 3): 27 slots; tiers as Sophisticated Backpacks has them (the bag ringed by 8 ingots keeps its
    contents): iron 36, gold 45, diamond 54, netherite 63 (smithing table). The trim shows the tier.
  - With Sophisticated Backpacks installed, the satchel and saddlebags are registered as its backpack items (its
    storage and upgrades; upgrade slots 1, 1, 2, 3, 4, 6 from the satchel up). Slots and upgrade slots
    stay under Sophisticated's backpack of the same tier at every tier (satchel/leather 9+1 vs 27+1, saddlebag/copper
    27+1 vs 45+1, iron 36+2 vs 54+2, gold 45+3 vs 81+3, diamond 54+4 vs 108+5, netherite 63+6 vs 120+7); only these bags go in the accessory slot, never
    Sophisticated's own. Without it they are plain bags, their contents on the item as a shulker box keeps them.
    Opening the bag a drekki wears (2026-11-20): right-click it in the drekki screen's accessory slot (a left click
    still takes it), as a placed shulker box opens; with Sophisticated, also its own Open Backpack key (whatever it is
    bound to) while looking at one's own drekki, and over the bag in the drekki screen's accessory slot or in one's own
    inventory, as over a backpack. That screen is Sophisticated's own storage screen (its slots, upgrade slots, upgrade tabs and
    sorting) through Core's StorageContainerMenuBase, the base its storage-on-entities screens use (2026-11-20); only
    its settings screen stays with the held bag. The drekki ticks the bag's upgrades where it stands (magnet, pickup),
    except feeding: on a drekki a feeding upgrade feeds the drekki only (its pack meals), never players around it.
  - Placing (2026-11-20): sneak + right-click on a block places a bag, as a Sophisticated backpack is placed. With
    Sophisticated it becomes a block of ours drawn as the satchel or saddlebag (not a backpack), one per bag, that is
    Sophisticated's backpack block underneath (its block entity, added to their block entity type), so its screen,
    upgrades, Create contraptions and breaking work as for any backpack; the leather and trim take the bag's dyes and
    the metal its tier. Without it, a Drekki Bag
    block of its own: right-click opens it, breaking it gives the same bag back with what it holds and its dyes, as a
    shulker box (also in creative when it holds anything); pick-block gives the bag.
  - Packs in packs (2026-11-20): without Sophisticated a bag is a shulker box of its size (no bag or shulker box goes
    inside). With it, its own rule holds for every backpack, ours included, both ways: refused unless the outer one
    has an Inception upgrade and the inner one has none; whether a bag fits in shulker boxes and bundles is
    Sophisticated's setting.
  - Pack meals (2026-11-20): a drekki eats from its bag only when the bag has an enabled feeding upgrade, and only
    food that upgrade's filter allows; without Sophisticated the bags are storage only, like shulker boxes of their size. Our bags
    cannot be placed as a block or worn by a player. Sophisticated's dye recipe colors them, with the same column rule.
  - Unequipping a bag that holds items: the items stay in it (the bag carries them); it can go back on any drekki of
    the right stage, or be opened in hand with Sophisticated. A drekki that dies for good leaves its hat, barding and
    bag in its tombstone (see Tombstone).
  - Icons (2026-11-20): the bags' items are their 3D model (the placed bag's model, dyed), not flat icons.
  - Outgrown barding (barding a drekki no longer fits) goes to its owner's inventory, or drops. None since 0.6.0: both
    stages wear the same barding.
- Stage 2: an accessory slot and a barding slot. Stage 3: an accessory slot, a saddle slot (needed to ride) and a barding
  slot.
- One Drekki Barding per tier for both stages (Shane, 2026-11-25; 0.6.0). From 2026-11-20 to 0.5.x barding was split
  by stage (Fledgling barding `M _ M / M L M`, Mature barding the original ids and recipes). Now each tier is one item
  on the Mature's id and recipe, named "<Material> Drekki Barding", and Fledglings and Matures both wear it:
  - The item holds the Mature's durability. On a Fledgling each point of wear costs Mature/Fledgling durability (iron
    104/74), rounded at random so the expected cost is exact: it lasts as many hits as Fledgling barding did. (Armor points
    went by the wearer's stage until 0.11.0, which removed them: "Barding as armor".)
  - The old Fledgling ids stay registered for good as legacy items (`DrekkiItems.LEGACY_FLEDGLING_BARDING`): the same
    barding (both stages, same name), not in the creative tab, no recipe, hidden from recipe viewers. A dedicated server
    makes every stack under an old id the one barding as it is made (`mixin/LegacyBardingStackMixin`, the end of
    ItemStack's main constructor), so every saved copy converts when the server reads it: chests, barrels, backpacks
    and shulker boxes inside them, item frames, worn by a drekki, the Ranch roster. A client is left alone (a new client
    on a server one release behind keeps the server's items); there, and in single player, a stack converts when
    touched (put on a drekki, or ticking in a player's inventory). Every component is kept (both dye channels,
    enchantments, wear); the damage then counts against the
    Mature's durability, so an old Fledgling barding comes back a little less worn, never more. Not registry aliases: a
    game whose own registry lacks ids the server has is refused ("The server send registries with unknown keys",
    traintest rig 2026-11-25), and a pack update reaches players minutes before the server restarts on it.
  - A drekki that grows up keeps its barding on.
- Barding worked as wolf armor does from 2026-11-20 to 0.10.1 (every hit into its durability, none to health). Since
  0.11.0 it is armor: each hit is split, its tier's share into the barding and the rest to health ("Barding as armor").
  Damage in vanilla's `bypasses_wolf_armor` tag still skips it. It breaks when used up and is repaired with its material
  on an anvil.
  Durability (Fledgling 30 health, Mature 50; a wolf in wolf armor is 40 + 64 = 104):

  | Tier | Fledgling | Mature |
  |------|-----------|--------|
  | Wood | 24 | 34 |
  | Leather | 32 | 45 |
  | Stone | 48 | 67 |
  | Iron | 74 (30 + 74 = an armored wolf) | 104 (50 + 104 = 154, above it) |
  | Gold | 90 | 126 |
  | Diamond | 120 | 169 |
  | Netherite | 150 | 211 |

- Dyeing (2026-11-20), barding and bags alike, as Sophisticated Backpacks dyes: two colors, main (barding plates, bag
  leather) and trim (barding rims, bag flaps and strap). In the crafting grid only the column counts: dyes left of the
  item color the main, right of it the trim, in its column both. Each craft averages the dyes with the side's current
  color (one sample, however it was made; an undyed side does not count), vanilla's leather rule, so re-dyeing blends
  a step at a time. A water cauldron washes both. The bags' metal (clasps, tier strips) never takes dye.
  Washing and bleach (2026-11-20): every dyeable item of the mod (barding, bags with or without Sophisticated, the
  hatchery, the trough) uses one named cauldron action, `LeatherWash`, which the Haven pack's bleach runs by name, so
  bleach takes both dyes off all of them.
- Barding icons (2026-11-20): 3D, a pile of the pieces laid down: the chest piece lying flat (its rim along the front,
  two strapped buckles across it), two neck bands resting on it, overlapping and tilted over its sides at 22.5 degrees;
  a Mature pile is bigger with a face and a knee plate peeking out from under it. Plates show the main dye (or the tier's color) with the tier's material pattern, rims the trim dye.
- Barding: new craftable drekki armor in seven tiers, drawn on the rig as plates over the chest, neck, head, legs (a greave down the front of each
  shank and a sabaton wrapping the front half of the foot, from the ankle to just before the toes and talons) and tail (a ring on each segment but the tip).
  - Share of each hit it takes (0.11.0, replaces the armor values): wood 50%, leather 55%, stone 60%, iron 70%, gold 70%,
    diamond 80%, netherite 85%.
  - Recipe, shaped: `M _ M / M L M / M M _` (6 of the material, 1 leather in the middle; mirrored works too).
    Leather barding is 7 leather in the same shape. Every tier takes dye the way leather armor does (barding plus
    dyes in a crafting grid; dyes mix as vanilla, a water cauldron washes it): the dye becomes the plate color and
    the tier keeps only its material's texture (wood grain, cobble, brushed metal, diamond facets). Wood takes any planks
    (`#minecraft:planks`), stone any stone tool material (`#minecraft:stone_tool_materials`).
  - Later, not at launch: special barding where a dye colors only one trim part and the rest keeps its own look.
    So each barding names which of its parts take the dye (every part for the launch tiers), not a single color.
  - Netherite: diamond barding, a netherite upgrade template and a netherite ingot in a smithing table.
  - Checked against every vanilla 1.21.1 shaped recipe: no overlap with horse armor, wolf armor or anything else.

### Rails and tracks (Shane, 2026-11-28)

- Drekki keep off rails and train tracks (vanilla's rails, and every block in `create:tracks`: Create's, Steam 'n'
  Rails', Haven Compat's), so passing trains and carts do not push them about. A step on one costs as much as 16
  blocks of walking: they take a way under or over the line (a footprint trail under a raised track) or a detour, and
  cross only where nothing shorter goes. They are never placed on one (a teleport to their owner, a hatchery spawn).

### MineColonies jobs (Shane, 2026-11-28)

Drekki can be hired by a MineColonies colony as guards or couriers. They are not citizens: no housing, no colony food
from the restaurant, no citizen count. Everything runs through MineColonies' public API (no mixins); the jobs turn off
with one log line if a MineColonies update breaks the hook.

- **Where:** a Drekki tab on guard towers, barracks towers and warehouses (MineColonies' own module list, the tab icon
  is the drekki egg). It shows the colony's count ("Colony: 2 of 3 drekki hired"; hover: "One drekki per 5 built
  buildings (12 built). Build 3 more to hire another."), the hut's count, the drekki working there (A to Z, with owner
  and what each is doing, and Dismiss), and the drekki travelling with you within 5 blocks of the hut block with Hire,
  or why it cannot be hired.
- **Who:** any player whose colony rank may manage huts hires their own drekki and dismisses anyone's. Checked by
  rank only (an operator's bypass does not count), at the click and again every 5 seconds.
- **Colony limit:** one drekki per 5 built buildings (level 1 or more; postboxes and stashes do not count). Replaced on
  2026-12-06 by the Drekki Stables' job slots (Part 2 as built): only a drekki based at a stable of the colony is hired.
- **Hut limit:** half the hut's own capacity, rounded up: a guard tower 1; a barracks tower 1, 1, 2, 2, 3 by level; a
  warehouse its level (MineColonies gives it 2 couriers per level).
- **Guards:** Mature, with a nighttime eye (Lunar, Underworld or Deep), any of its eyes. **Couriers:** Fledgling or
  Mature, with a daytime eye (Solar, Aero or End) or Dormant eyes, any of its eyes. Pups and ghosts take no job. A drekki
  with one of each can take either job; its schedule follows the job.
- **Guards at work:** the hut's own settings, read through MineColonies' API: a rally banner first, then the task:
  patrol (as the hut's citizen guards patrol, see "Guard drekki patrol with their hut"; never past the hut's patrol
  range, 50 + 30 per level, nor off the colony's claimed land, into water or onto unloaded ground: before, any
  column top within range counted, open water and land outside the colony too), guard a spot, follow a player (6 or 15
  blocks, never into another dimension), or patrol the mine (a random finished node of the mine's current level, as a
  citizen guard does). Targets:
  MineColonies' monster list less the hut's ignore list, in sight (16 blocks plus the hut's vision bonus); a citizen
  attacked within 32 blocks is helped; never players, citizens, other drekki or colony members' pets and summons (its
  fireballs pass through them). Retreat below 20% health to the hut when the hut says so and the colony has the Retreat
  research, back to work at 50%. Dozing on duty: every 10 s with nothing to fight, 1 in 20, less with Sleep Less, for
  about 2 minutes; a hit, a hostile within 16 blocks or a raid wakes it. Never in a door or gate cell, nor while it holds
  open a door or gate its walk opened (final pass review, finding 4: a doze stops its walk where it is, and a gate stayed
  open for the whole doze); that roll is skipped and the next comes 10 s later.
- **Guard drekki patrol with their hut** (a player's report, 2026-12-20: "The guards that are part of the same barracks
  tower patrol together. The drekki I assigned to the barracks tower does not go with them"; Shane: a drekki guard
  patrols exactly as a citizen guard of that tower). MineColonies 1.1.1368 (`AbstractEntityAIGuard.patrol`,
  `AbstractBuildingGuards`):
  - A barracks tower, and a guard tower with manual points, give all their guards one point
    (`getNextPatrolTarget(false)`). Each guard walks there and reports its arrival. The first arrival starts a timer that
    ends at the next colony tick (at most 25 s); the point moves on when all the hut's citizens arrived or the timer runs out, and every
    5 colony ticks (125 s) in any case. The next point is the next manual point, else (automatic) a random spot 20 to
    40 blocks from the last one or a random building of level 1+, the hut if that is past the patrol range.
  - A drekki of such a hut goes to the same point and waits there with the group. Its arrival counts as a first
    arrival (the 25 s timer), as a citizen's does. MineColonies' "all arrived" check counts only its citizens, so a
    drekki that is still on its way does not hold the citizens (they wait for each other at most 25 s anyway).
  - A hut with no citizen guard keeps the same rules for its drekki: they share the point, the last drekki to arrive
    (or the 25 s timer) moves it on with MineColonies' own picker, every 125 s in any case. Two drekki of one tower walk
    together. A drekki that dozes, fights or is away counts as not arrived and holds the others at most 25 s.
  - A guard tower on automatic patrol has no shared point in MineColonies: each guard walks to a random spot within 20
    blocks of itself, and after each such walk, 2 times in 5, to a random building. Its drekki does the same; its
    random spot is ground from 4 above to 8 below its own height (a column's top is often a roof it cannot reach).
  - The mine patrol: each guard on its own, to a random finished node of the mine's current level (the mine's hut while
    it has none). When the mine is gone MineColonies sets the hut back to patrol; a drekki changes no setting and
    patrols.
  - Our limits stay: a point past the patrol range, off the colony's land, in water or in unloaded ground is not walked
    to; for a shared point the drekki counts as arrived where it stands. A point it cannot reach counts as arrived
    where it stops.
- **Couriers at work:** a warehouse gets two drekki courier services (deliveries and pickups) beside MineColonies' own;
  MineColonies gives each request to the best fit, so drekki and citizen couriers share the work, and a warehouse with no
  citizen courier still gets its deliveries done. An idle drekki courier wins the next request over the citizens' service
  (its fit is 3 per request in its queue, theirs at least 1), so it takes work from its first minute; a busy one leaves
  the next to the citizens. A courier needs a bag and carries in it: a Fledgling a satchel, a Mature a saddlebag of any
  tier (Shane, 2026-12-07; see "Courier bags by stage"); without the right one it cannot be hired; it is hired only with an empty bag, and keeps its bag and what is
  in it on and off the job (the bag opens as usual). The services take requests only while one of the warehouse's drekki
  couriers is at work (loaded, seen working within a minute, not stuck with a load the full warehouse refuses); with
  none at work, the queued requests go back to the colony's other couriers (as MineColonies fails an inactive courier's
  requests back). A warehouse built before this release gets the two services added on its first drekki courier hire,
  its own services and their requests untouched. A courier at work never fights. A courier takes its warehouse's best request (MineColonies' priority,
  nearer, older); a delivery is fetched from the rack the request names (or the warehouse) and put into the hut (what
  does not fit goes back to the warehouse); a pickup takes what the hut does not keep (MineColonies' own rule). It
  carries what its bag holds. A task not
  finished in 5 minutes goes back to the queue. At night it finishes the task in hand, empties its load and sleeps on
  the nearest free Straw Bedding within 50 blocks of the warehouse, inside the colony and outside any hatchery's pen,
  else by the warehouse.
- **Meals** (decided 2026-12-04; from 2026-11-28 it ate only from the colony's warehouses, and guards starved): a
  drekki at a colony job eats from its bag (a feeding upgrade) first, then from the hut it works at, as a citizen takes
  food from its work hut: a courier from its warehouse, a guard from its tower, a barracks tower's guard from the
  barracks too. From a hut it takes its diet only, never food the hut holds for its own needs or that a queued delivery
  will fetch. Last, as at any job, its hatchery's troughs while that hatchery is loaded. A courier with a feeding
  upgrade can eat food it carries: the upgrade's filter is the owner's control.
- **Mentoring:** a colony drekki whose base hatchery has a mentor grows as that hatchery's other drekki do.
- **Town hall:** the Citizens page has a People / Drekki toggle above the left page's title. Drekki: the colony's counts
  on the left; on the right the selected drekki's health, mood and food, its job, Dismiss, and the list of hired drekki.
- **Name tag:** at a colony job its name always shows, as a citizen's does (an unnamed one shows its bloodline); off the
  job, on hover only again. One tag at a time.
- **Citizens pet it:** a citizen within 6 blocks pets a colony drekki about once a day (drawn from half a day to a day
  and a half): hearts, the sound, Recently pet.
- **Happiness:** each citizen gets a "Drekki Companions" happiness line: 1.1 with one drekki at work in the colony, up
  0.1 per drekki to 1.3, at weight 1 (security's is 4, food's 3), so at most about +0.2 overall; none with no drekki.
  MineColonies sends only its own lines to the client, so the town hall's happiness list adds this one itself.
- **Leaving a job:** Dismiss (any manager), Return home, Check in or Check out (its owner), Release, death, and the job
  ending by itself all release it the same way (the roster does it on any move off the job): its requests go back to its warehouse's queue, or to the colony's other couriers when it was the
  last; its load goes into the warehouse, else to its owner (inventory, or at their feet when full), else waits for the owner's
  next login (kept with the world); it goes home to its
  hatchery, or to No hatchery when that is full or gone. Its owner hears why in chat (at once, or at their next login).
- **A job ends by itself** after 60 seconds of no longer holding (a hut picked up to move it is not dismissed at once):
  the colony deleted, the hut removed, the hirer's rank no longer allowed to manage huts, its eyes or stage no longer
  fitting the job, the colony or hut over its limit (the newest hires go first). Without MineColonies (taken out of the
  pack), every drekki at a colony job goes home at the server's start.
- **Restarts and unloading:** the queue of requests is saved with the colony by MineColonies; a courier that unloads
  mid-task leaves its request for the others; its load is in its bag, kept as any drekki's bag is (a load from before
  bags, kept on its record, goes into the warehouse first). A colony drekki cannot be put in a carrier.
- **Taking Drekki Rancher out later** (MineColonies staying): run `/minecolonies colony requestsystem-reset` on colonies
  whose warehouses had drekki couriers first: MineColonies saved the drekki courier services with them and cannot load
  them without this mod.

### JourneyMap (Shane, 2026-11-28)

- On JourneyMap's minimap and full map each drekki within 128 blocks shows as a front shot of its own model, head and
  shoulders (its coat, horns, hat, eyes and stage), 24 map pixels with a dark edge (Shane, 2026-11-29: bigger, not
  round). It is a marker of its own, moved twice a second: JourneyMap's radar draws every mob icon over a round backing
  and shrinks a custom one past 22 pixels to 16, so drekki are left off the radar. Each look is drawn once, offscreen
  on the client tick, and kept. The skin's crop JourneyMap used at first was too small to read.

### Drekki lists (Shane, 2026-11-28)

- Every list of drekki (the hatchery roster, the breeding picker, the MineColonies tabs and town hall list) sorts A to
  Z by the name shown, ignoring case and formatting codes; an unnamed drekki sorts by its coat's name.

### Mentoring (Shane, 2026-11-28)

- The roster's left well holds the egg in its top half and the mentor panel in its lower half: "Mentor", the mentor's
  name (or None) and one button, Set mentor (the selected drekki) or Cancel. Another hatchery's mentor is shown, not set.
  No rule between them (Shane, 2026-11-29). Under the egg, one row: Empty Nest; once the egg is Ready, Hatch in its
  place, or the first reason it cannot hatch (every reason on hover), or "Hatch it there" for another hatchery's egg.
- Only a Mature drekki checked in at the hatchery can mentor it, one at a time; setting another replaces it.
- A mentor shows "Mentoring" in the roster. It cannot be checked out or transferred (the reason says to cancel first).
  On its own screen, Stop mentoring takes Check out's place.
- While a hatchery has a mentor, every drekki checked in there (the mentor too) has time pass, more slowly than out
  with its owner: each stage takes two days more (stage days / (stage days + 2) of the time: 6/8 with the 6-day stage;
  Shane, 2026-11-28: it grows without its owner, but not as fast; one day until 0.11.1, two since 0.11.2). It grows and its astral counts (the hatchery's
  ground), while the hatchery is loaded. Its drekki away at a job (a Create seat, a MineColonies job) whose base is this
  hatchery do too (Shane, 2026-11-28). Eggs are unchanged: they hatch only when Hatch is pressed.
- Settings (Shane, 2026-11-29): a gear at the right of the panel's "Mentor" title opens "Mentor settings", "Automatically
  raise:" with a check box each for Drekki at this hatchery (the mentor too), Drekki employed by Create and Drekki employed
  by MineColonies (the last two only with that mod loaded). Any, all or none; all at first. A click takes effect at
  once. The settings are the hatchery's: they stay when the mentor stops or is replaced, and raise nobody while the
  hatchery has no mentor (the ticks show grey). Its owner and players granted Manage at the hatchery change them
  (2026-12-06; was the mentor's owner, and anyone with no mentor).
- The mentor lives on the hatchery's record. A mentor that no longer qualifies (released, a ghost, moved, the hatchery
  gone) is cleared the next time it is looked at.

### Return home and Check out on the drekki screen (Shane, 2026-11-28)

- Return home (replaces Recall from job): on any of its owner's drekki that is out or employed, in one fixed
  place at the foot of the info well, with Stay and Follow to its right when they show: off its job first if employed, then back to its hatchery (its base); with no hatchery, to No hatchery. A full
  hatchery refuses it.
- Check out: on a drekki at its hatchery, in that same place: it comes along; one already out goes home to its own
  hatchery first.
- The mood line's buffs gain Home terrain: a house in the eye's color while it stands where its astral belongs.
- The hatchery roster's rows have an "i" beside the pencil: a popup with the drekki's name, bloodline, a close model,
  its astral (eye icon, names on hover) and its traits with their tooltips; the slot a Potion of Horizons opened has
  the drekki screen's emerald.

### Stay and follow (decided 2026-11-21)

A checked-out drekki follows its owner (the default) or stays. Every stage, pups too.

- **Buttons.** Stay and Follow sit at the right of the stance row in the drekki screen, on every stage of a checked-out
  drekki. The chosen one has a 1 px green border (`Art.ON`), as the chosen stance has; nothing else marks it.
- **Stay.** It walks nowhere: no follow, no catch-up teleport, no stroll, no trip to a trough, no chase. It still bites
  what comes within its reach and shoots from where it stands; its traits work from there.
- **Drekki Whistle** (shapeless: bone, iron nugget, string; one per stack; a one second cooldown). It changes the
  owner's checked-out drekki between staying and following. A drekki that is not with its owner (another dimension, an
  unloaded chunk, or more than 30 blocks away) always comes to them and follows instead, whatever it was doing.
  Told to follow by the whistle it walks to its owner when it is within 20 blocks and a path reaches them; from
  further, or with no way to walk there, it jumps to them. With no safe spot around them (they fly) it lands on their
  own position, unless that is in lava or fire. One tone for stay; two short tones, the second
  higher, for follow.
- **Message** on the action bar, from the buttons and the whistle alike: "Your drekki is staying" or "Your drekki is
  following you", with its name when it has one.
- **Where it stays.** The roster keeps the spot (`Entry.stay`). While that chunk is loaded and the owner is online the
  drekki stands there; when the chunk unloads it goes with the chunk and comes back with it. When the owner logs out it
  leaves the world as any checked-out drekki does, and at login it is back at the same spot, still staying. A rider who
  gets off a staying drekki leaves it where it stands: that is its spot now (final pass review, finding 7; before, a
  relog put it back where it was told to Stay). A copy a
  chunk loads while the owner is offline, or away from the stay spot, is refused. Checking it in, carrying it or checking
  it out again makes it follow.
- **On a train** (Shane, 2026-11-25; built in 0.6.1). While its owner rides a Create contraption (a train carriage, a
  contraption cart), a following drekki waits until the ride is over: it leaves with a poof and the message "<name>
  waits until you get off", and comes back next to its owner within a second of getting off. Before, it ran beside the
  train and the train kept hitting it. Not for a drekki that stays, sits on a seat (also a train seat it was sent to by
  Go here), is on its way somewhere by Go here, or attacks.

### Go here (decided 2026-11-22)

Sneak and use the Drekki Whistle while looking at a block (up to 64 blocks away) to send the checked-out drekki there.

- **Where.** It stands on that very block (the middle of the block above the one looked at). With no room for it
  there, nothing happens and a message says so. Looked at a seat (Create's), it sits on it.
- **How** (decided 2026-11-23; was: summoned when it could not walk there). It walks as far as it can, at most 15
  blocks, so no drekki is sent across the world. With no path all the way it takes the way that gets it nearest. It
  stops after 15 blocks walked, at the end of a way that does not reach, or with no progress for 3 seconds (30 seconds
  at most), and the hold below starts where it stopped. Within 4 blocks of the spot a stop becomes a summon onto it (the
  step onto a train seat, a ledge). Not with its owner (another level, an unloaded chunk), it is called to them first
  and then sent.
- **Whistle tooltip** (decided 2026-11-23; built in 0.5.0). Holding Shift expands the tooltip, in the way the pack's other
  mods do ("Hold [Shift]"), to two lines: "Use: stay or follow" and "Sneak use: go to location or attack".
- **Attack** (decided 2026-11-23). Looked at a hostile mob (the red health bar's rule), Go here is an order to attack
  it, in every stance, Passive too, for a fledgling or older; a pup is too young to fight (a message says so). The
  order ends when the mob dies, gets more than 32 blocks away, or the drekki is disengaged: Passive, Stay, or a new Go
  here somewhere else (each drops all aggro).
- **Schedules** (decided 2026-11-23). A click on the drekki itself on a train seat reaches it: a train schedule makes it
  the conductor, an empty hand takes the schedule back (Create's own handling). At a Create job a plain click never
  opens its screen (a sneak click with an item in hand does). Recalled from the job, from its screen or its hatchery, the schedule of the train it
  drove goes back to its owner, into the inventory or at their feet when it is full, unless another conductor still
  drives that train; the roster keeps the train's id while it works, so this works with the drekki unloaded.
- **Clicks.** A click on the drekki itself on a train seat reaches the drekki.
  Create sits the player on a contraption seat at any use click, sneaking too, before the item is used:
  a sneak-use of the whistle on a contraption seat goes to the whistle instead (client, SeatGuardClient).
- **Then it holds there** (decided 2026-11-22; was: it stays): Go here does not tell it to stay. It holds the spot (or
  the seat, or where it stopped) for 2 seconds, and if it was not told to stay by then (the whistle, not sneaking, or the Stay button) it
  gets up and follows again. A job seat is different: there it is employed (below). The whistle (not sneaking) or the
  Follow button makes a staying drekki follow again and takes it off a seat.
- **Seats.** Create's seat blocks and the seats of a contraption (an assembled train). A drekki on a seat sits as any
  mob does, so Create gives it its role: a train's conductor, a stock keeper. Create's own rule for which mobs may sit
  (create:ignore_seat, which takes all of c:capturing_not_supported, where the drekki is) is not asked: the drekki is in
  that tag only to keep it out of capture items.
- **Employed.** On a job seat (a train's seat, or a seat beside a Stock Ticker) the drekki is employed: no longer with
  its owner, who may check out another. It stays in the world while its owner is offline (the train runs on), is set
  to Passive, and its stance and Stay/Follow buttons are locked ("... is employed. Recall it at a hatchery"). The
  hatchery screen lists it by its job's title, "Conductor", "Stock keeper", "Colony guard" or "Colony courier"
  ("Employed" when the role is not known, as for one employed before 0.4.13), its row dimmed as every row that cannot
  be checked out (employed, breeding, resting, mentoring; its pencil and info stay bright). Its own screen's Return home
  tooltip reads "Employed", the job's title in cyan, then what the button does; Check in with it selected recalls it to that hatchery, and Check out brings
  it to its owner. Off its seat for 2 seconds (the train taken apart, the seat broken) it goes home to its hatchery
  ("... lost its seat and went home"), or to No hatchery without one.
- **Recall from job** (decided 2026-11-22): while it is employed, the drekki screen shows a Recall from job button in
  place of Stay and Follow, right aligned where they stand; its tooltip names the job. It takes the drekki off its seat
  and it follows its owner again, checked out. With another drekki out it still works: the drekki goes home to its
  hatchery ("... left its job and went home to its hatchery"), or to No hatchery without one.
- **Opening its screen at work** (decided 2026-11-22; revised 2026-12-11, "Clicks at work match clicks off duty"):
  anyone's empty-hand sneak click pets it, its owner's too, and does nothing else. Its owner or a player with Handle on it
  opens its screen with a plain click (a mail courier, a colony guard or courier) or a sneak click with an item in hand
  (every job). At a Create job the plain click stays Create's: on a seat beside a Stock Ticker Create takes it for its
  order screen, for everyone. All are handled before Create's handler and any claim's cancel.
- **Facing** (decided 2026-11-22): on a seat block it looks around as it likes. On a moving contraption Create turns its
  riders toward where it goes; an employed drekki there does not look around, so the two do not fight.
- **A seat a drekki sits on is taken** (decided 2026-11-22): a player's click on it does nothing, on a seat block and
  on a train's seat alike (Create would throw the drekki off and sit the player there). Sneaking, the click works as
  usual (blocks placed against the seat).
- **Job hats.** Create's train hat and stock keeper hat are drawn on the drekki's crown at every stage, over its head
  crest, only when it wears no hat of its own (decided 2026-11-22: a hat it wears stays on).
- **Sit and stand** (decided 2026-11-22): told to stay, or on any seat, it sits: the legs fold under the body with the
  feet just under the belly, the body settles onto them, head up and awake. Told to follow, or off the seat, it stands
  back up. On a moving seat it plays no walk or run of its own (the train's speed is not its own).
- **Trains through portals** (2026-11-22): a crossing can drop it beside the portal (Immersive Portals moves the riding
  player across and the carriage's old entity is retired first). It is put back on its own seat of its train, in
  whichever level that carriage is now, before the lost-seat rule sends it home. Seated, a wall does not hurt it (an
  adult's head reaches past a carriage's roof into a tunnel).
- **Hunger at work** (revised 2026-11-27, was "no hunger at work" from 2026-11-22): an employed drekki gets hungry at
  the rate it would at home and eats as a drekki at home does, without leaving its seat: from its bag, else from its
  owner's troughs at its hatchery (its base) while that hatchery is loaded, with a meal's +5 mood. The trough is the
  one closest to the hatchery that holds its diet's food (Shane, 2026-11-28; it used to be whichever the chunk scan met
  first, often a far one). A driver that never
  ate never got a meal's mood and sat Miserable (Shane, 2026-11-27). At work it does not age by default (server config `age_at_work`, see Growth).
- **Back on its seat** (decided 2026-11-26): an employed drekki off its train seat (dropped at a portal) sits on that
  seat again; when that seat is not known (after a server restart) or gone (the train assembled again), it takes a
  free conductor seat of the nearest train carriage within 8 blocks. With neither it goes home after 2 seconds.
- **Mood at work** (decided 2026-11-26, revised 2026-11-27): an employed drekki's mood does not fall for being away from
  its owner, which a train driver always is. Otherwise mood runs as at home: hungry drains it, meals, petting and kills
  lift it. It keeps its hatchery's kinship; one employed before kinship existed (0.7.0) had no base and no kin: the
  roster gives such a drekki its owner's hatchery (the one most of their checked-in drekki live at) when it loads.

## Affinities

Each affinity changes in real time until it locks in. After lock-in it is permanent.

| Affinity | Driven by                    | Values               | Locks in            | Shows on the model                         |
|----------|------------------------------|----------------------|---------------------|--------------------------------------------|
| Astral   | Where stage 1 travel happens | Dormant, then Solar, Lunar, Aero, Underworld, Deep, End | 50% through stage 1 | Eye color |
| Diet     | What the drekki eats         | Carnivore raw or cooked, Herbivore seed or root | Start of stage 2 | Talons, wings, tail plumage |
| Biome    | Where the egg hatches (since 0.5.0; was time spent in each biome) | 15 biome categories | At the hatch | Nothing since 2026-11-26: feet, legs, chest patch, tail ring and horn bases are dark charcoal on every drekki ("always and forever for now"); the biome is still kept |

### Astral affinity

- Starts Dormant: matte brown eyes with no glow. The glow starts at lock-in.
- At lock-in the chat says "<name>'s eyes kindle: <affinity>" to its owner and every player within 30 blocks, as a
  learned trait does (2026-11-20; an unnamed drekki is "<owner>'s drekki" to the others). Growing up is shared the same
  way: "<name> is now a Fledgling!" and "<name> is now a Mature!".
- Gained in traveling mode only: a tick counts only when it also counts as travel time (see Growth), so time at
  the stable or near a bed shapes nothing. Each travel tick in the first half of stage 1 (revised 2026-11-18) counts toward one of
  six, by where the drekki is. At lock-in the largest count wins, and a tie is settled at random among the tied.
  Each tick counts for exactly one, by the first test that matches, so Solar and Lunar never overlap the
  others. Thresholds are a proposal:
  - Underworld: in the Nether.
  - End: in the End.
  - Deep: in the Overworld below y 0, the deepslate level. No sky check: y alone decides.
  - Aero: in the Overworld at y 128 or higher.
  - Lunar: in the Overworld from y 0 to y 127, at night.
  - Solar: in the Overworld from y 0 to y 127, by day.
- Eye color, all light emissive once locked: amber for Solar, cyan for Lunar, silver for Aero, red for Underworld,
  green for Deep, violet for End. Dormant is matte brown.
- Bred children of one bloodline: the astral comes from the parents, not from travel (see Breeding), and the eyes
  are lit from the hatch. They are never Dormant. Children of mixed bloodlines hatch Dormant and lock by travel,
  like a trader egg: mixing rerolls the astral as it rerolls the color.
- Home terrain: the place that locked the affinity, by the same six tests. While the drekki is in its home terrain
  it regenerates 1 health every 10 s, its mood is one band up (a lift like Recently pet, stacking with it; Shane,
  2026-11-26), and the cooldowns of its abilities are
  halved. The abilities are listed under Combat. Outside its home terrain nothing is lost.

### Diet affinity

Four diets, in two families. The family sets the look and the threat response. The diet inside it sets which
combat axis the drekki is built for:

| Family    | Diet   | Rule                                                        | Axis             |
|-----------|--------|-------------------------------------------------------------|------------------|
| Carnivore | Raw    | raw animal flesh, fish included                             | physical damage  |
| Carnivore | Cooked | cooked animal flesh, fish included                          | magical damage   |
| Herbivore | Seed   | plants grown from a separate seed or sapling item           | physical support |
| Herbivore | Root   | plants grown by planting the crop or the plant itself       | magical defense  |

Every vanilla item it eats, by diet. Anything not listed is not food for it:

- Raw: beef, porkchop, mutton, chicken, rabbit, cod, salmon, tropical fish, pufferfish, rotten flesh, spider eye.
- Cooked: steak, cooked porkchop, cooked mutton, cooked chicken, cooked rabbit, cooked cod, cooked salmon.
- Seed: wheat, wheat seeds, beetroot, beetroot seeds, melon slice, melon seeds, pumpkin, pumpkin seeds, apple.
- Root: potato, baked potato, poisonous potato, carrot, sweet berries, glow berries, kelp, dried kelp, cocoa
  beans, red mushroom, brown mushroom, chorus fruit, bamboo, cactus, sugar cane, crimson fungus, warped fungus,
  nether wart.
- Not food: anything crafted (rabbit stew, mushroom stew, suspicious stew, beetroot soup, pumpkin pie, cookie,
  cake, bread, hay bale, sugar), the golden foods (golden apple, enchanted golden apple, golden carrot), egg, milk
  bucket, honey bottle, torchflower seeds, pitcher pod, and every other item.

Rules behind the lists:

- Nothing crafted: no stews, soups, pie, cookie, cake, bread, hay bale or sugar. Smelted items stay: baked
  potato, dried kelp and the cooked meats.
- Apples are Seed because the tree grows from a sapling, a separate item. Berries are Root because the berry is
  what gets planted.
- Harmful foods (rotten flesh, spider eye, pufferfish, poisonous potato) count for their diet and do not hurt it
  (proposal).
- Eating meat makes the drekki a Carnivore. Eating plants makes it a Herbivore. The diet inside the family is
  whichever of its two foods it ate most during stage 1. A diet picked on its screen overrides this (Pup diet pick).
- Locks in the moment stage 2 starts.
- "Magical" means the vanilla magic damage types: potions, evoker fangs, dragon breath, guardian beams, wither,
  sonic boom. The exact tag list is TBD at build time.
- Look: horns are ivory until the diet locks at the start of stage 2. From then, physical diets (Raw, Seed) keep
  ivory horns and magical diets (Cooked, Root) turn them ebony. Talons match the horns. Fangs stay ivory
  (assumption).
- Position and abilities: see Combat.
- The ball and the breath are magenta. Open: their element. A live drekki's ball looks as the page's (2026-11-24): the
  mod's own cube, 0.34 of a block, shedding small cubes, two cube bursts where it ends; not the game's dust.
- Carnivore: talons, one fang on each side of the lip from stage 2, and leathery membrane wings. Herbivore: no
  talons, no fangs, feathered wings, and more plumage on the tail.
- Threat response: Carnivore is offensive. Herbivore is defensive.
- Default lists reviewed against every vanilla 1.21.1 food, crop and seed and against NeoForge's convention tags
  (2026-11-16). Read in this order:
  - `never` first (never food): `#c:foods/golden`, torchflower seeds, pitcher pod.
  - raw: the vanilla raw meats and fish, rotten flesh, spider eye, then `#c:foods/raw_meat`, `#c:foods/raw_fish`.
  - cooked: the vanilla cooked meats and fish, then `#c:foods/cooked_meat`, `#c:foods/cooked_fish`.
  - seed: the vanilla list plus the whole melon, then `#c:seeds` (every seed item).
  - root: the vanilla list, then `#c:foods/berry` (berries are planted themselves).
  - Last, the crop rule (`crops_by_seed_tags`, default on): every item in a `c:crops/<name>` tag is Seed when
    `c:seeds/<name>` has items (wheat, beetroot, melon, pumpkin: grown from a separate seed), else Root (cactus,
    carrot, cocoa, nether wart, potato, sugar cane: the crop itself is planted). Modded crops that follow the
    convention tags land correctly; anything a list already named keeps its diet.
  - Not used: `#c:foods/fruit` and `#c:foods/vegetable` mix diets (chorus fruit and golden apples, beetroot with carrots).
  - The server log prints one line with each diet's count whenever the map is built.
- Server food lists (2026-11-16): the server config holds four lists, `diet.raw`, `diet.cooked`, `diet.seed` and
  `diet.root`, which default to the lists above. Entries are item ids or item tags (`#c:foods/raw_meat`), so a server
  can add modded food or take vanilla food out. Read order is raw, cooked, seed, root, each list top to bottom, with a
  tag expanded in place. The first category an item is read into is its only one: a later list that names it again is
  skipped, and the server log warns with the item, the category it kept and the one skipped. Unknown ids are skipped
  with a warning. One resolved map drives everything that asks "which diet is this food": eating, the stage 1 diet
  count, the trough's diet and plaque, and tooltips; it is sent to clients on join and on config reload.

### Biome affinity

- Time spent in each biome category is counted until lock-in. At lock-in the category with the most time wins, and
  the drekki gets that category's trait (its negative too in the first design; negatives are removed for now, see
  Negative biome traits). Travel gives exactly one biome category.
- Cover every vanilla biome, including the Nether and other dimensions. Overworld time below y 0 counts as the Cave
  category, whatever the biome there (in 1.21.1 the surface biome reaches down to bedrock outside the three cave
  biomes).
- Traits per biome must be configurable, so modded biomes can be covered too. A full list of vanilla and modded
  biomes is needed.
- Foot tint comes from the biome affinity. The tint is muted. Tints are defined per biome, in the same config as
  the traits. The shank above the foot takes the wing's main color (dark membrane for carnivores, light feathers
  for herbivores). From stage 2 the light chest patch and a small trim ring near the tail tip also take the foot
  tint, and on stage 3 the base segment of each horn does too.
- The biome trait on the drekki screen and in the count (Shane, 2026-11-23, not built):
  - A biome trait does not count against the trait total: it has a row of its own beside the 2/4/5 slots, as the
    potion's slot has. That settles what happens to a Fledgling whose slots are full at the lock-in: nothing.
  - Its row has a globe icon where other traits have a bullet.
  - Until the drekki has its biome trait, that row shows, in the disabled text color, the name of the category of
    the biome it is standing in now (Shane: the biome it stands in, not the one in the lead by counted time). It
    changes as the drekki moves, at every stage, a pup's too.
  - Dropped the same day, before anything was built: a 20% damage cut for the drekki, its owner and its barding
    while in the trait's biome, with the globe lit or dim. There is no such bonus; the globe has one look.
- Wings of Hope (Shane, 2026-11-23; built in 0.5.0, see Stage 3): flight like Mekanism's jetpack in Vector mode, in place of the
  elytra-style flight of the first design. While ridden, holding jump pushes the drekki along its own up direction,
  which tilts with where the rider looks: level, it climbs; looking down, the push leans forward and it flies
  forward (read from Mekanism 10.7's `IJetpackItem`: `getUpVector` times the thrust, the vertical part eased as speed
  builds). What makes it a drekki and not a jetpack:
  - Wingbeats: the push comes with each beat of the wings, in a rhythm, with the flap and its sound, not as one
    steady burn.
  - It never runs out (Shane): no fuel and no stamina. (A flight stamina was proposed the same day and dropped.)
  - No hover: it cannot hang in place.
  - No glide: when the rider lets go, it falls. The fall never hurts the drekki and the rider takes it as their
    own, so Leap of Faith keeps its worth (Shane).
  - No dive for speed of its own: Vector steering already gives that (Shane).
- **Built in 0.5.0** (2026-11-23): all fifteen are learned from their activities; the nine that need no rider act
  (The Open Road, Homes & Gardens, Downstream, Frost Strider, Hibernation Plan, Natural Repellant, Hoglin Ward, Inverse
  Luminance, Draconic Vampirism), and the six ridden ones act on a ridden Mature (see Stage 3). As built: travel counts
  from the game's own statistics once a second, while the drekki follows within 48 blocks (Claude: a runner, a boat or a
  horse leaves it more than 10 behind between catch-ups); Homes & Gardens gives a crop that grew within 20 blocks one
  more step one time in four; Inverse Luminance is one of the game's light blocks at the drekki's head, 14 less the
  daylight that reaches it; Draconic Vampirism heals 10% of damage dealt, 2 health a second at most; Hoglin Ward
  reaches 8 blocks, Natural Repellant 6 (a creeper already after a player still swells, as with a cat).
- Training Day is learned from 6 levels gained (Shane, 2026-11-23; was 3).
- **Biome traits become activity traits (Shane, 2026-11-23).** The 15 traits of the biome categories are
  learned like any other trait, from an activity of the owner's, by the astral affinities listed, and take a trait
  slot like any other. This replaces learning by travel: there is no biome lock-in, no "one trait from the biome it
  grew up in", no biome row with a globe, and the text above about those is history. Claude spread them and chose
  the activities; Shane chose Wings of Hope's. Each affinity now learns 19 or 20 of 40 traits.
  - All six: The Open Road (sprint 2,000 blocks on foot), Homes & Gardens (harvest 64 fully grown crops),
    Downstream (swim 500 blocks).
  - Lunar, Aero: Frost Strider (walk 300 blocks on snow or ice). Lunar, Deep: Hibernation Plan (sleep through 5
    nights with the drekki beside you), Predator's Eye (look at 10 different hostile mobs through a spyglass).
    Solar, Lunar: Ocean Walker (travel 1,000 blocks by boat). Solar, Aero: Four Winds (ride a horse, donkey, mule or
    camel 1,000 blocks). Solar, End: Natural Repellant (kill 10 creepers). Solar, Underworld: Hoglin Ward (kill 5
    hoglins). Deep, Underworld: Lava Walker (ride a strider 300 blocks over lava), Inverse Luminance (place 64
    torches). Underworld, End: Draconic Vampirism (kill 10 hostile mobs while at 3 hearts or less; counted). Aero,
    End: Leap of Faith (land unhurt from a fall of 30 blocks or more, 25% each time), Wings of Hope (be hit by a
    shulker's bullet 10 times: the Levitation it gives is the lesson; counted at the hit, so Balm & Salve stopping
    the effect does not stop the count).
  - The foot tint is set at birth (Shane, 2026-11-23; built in 0.5.0: the design page's twelve tints over the 15
    categories, taiga as forest, coast as ocean, both Nether and both End categories alike; a drekki from before takes
    the biome of its hatchery at its first tick): the biome the egg hatches in gives the tint,
    by its biome category, for life. It is a look only and gives no trait. It covers what the biome tint covered
    before: the feet, from stage 2 the light chest patch and the ring near the tail tip, on stage 3 the base of
    each horn. It is not inherited: a child gets the tint of where it hatches. Until built, every drekki keeps
    the stand-in plains tint. To settle when built: the tint of a drekki hatched before then (Claude's suggestion:
    the biome of the hatchery it lives at). The counting of a Fledgling's biome time now feeds nothing and can go.
  - Still to decide: what becomes of "biome capstone traits".
  - Surface Tension still needs two affinities (Lava Walker is Deep or Underworld, Ocean Walker Solar or Lunar).
- Biome capstone traits: a spread of capstone traits that lock in at the start of stage 3.

## Traits

The drekki collects traits from three sources:

- Biome traits, from the biome affinity above.
- Biome capstone traits, a spread that locks in at the start of stage 3.
- Activity traits, learned from specific activities.

The trait list is the team's trait sheet (Activities, Biomes and Breeding tabs):
https://docs.google.com/spreadsheets/d/1X9WXM477EFGVopwLCk41VUD08IhGRFqoAZoE7ZHNA_g. The feasibility review of every
row is on the review page listed in `artifacts.md`. Rules, decided 2026-11-04:

- Checkout: a player has one drekki checked out at a time (see Checkout). Only the checked-out drekki learns, and
  only while within 10 blocks of its owner.
- Teacher: only the owner's activities teach the drekki.
- Learning chance: a one-off activity (catch fire, freeze, take fall damage, run out of air, cure with milk, break an item) teaches
  its trait only 25% of the times it happens. Counted activities (kill X mobs, catch X things, do something a set
  number of times) and death activities (survive with a totem) always teach it. Mood scales the
  25%: 50% at high mood, 12.5% at low mood (see Mood).
- Who benefits: every player within 10 blocks of the drekki gets the player half of its traits, like Steel edge.
  A row can narrow this, for example "only while mounted".
- No stacking: a player in range of several drekki with the same trait gets it once, the strongest copy. Training
  Day still drops XP from each drekki.
- Biome traits work everywhere once learned, not only in their biome.
- Rarity (Shane, 2026-11-23, not built): every trait has a color tier by how much it changes play. Claude ranked
  them; Shane set every capstone to epic. The sheet's Rarity column holds the list.
  - Epic, purple (10): Wings of Hope, Rewind, Lava Walker, Creature Comforts, Draconic Vampirism,
    and the other capstones Provoke, Fade, Live Wire, Point Break, Hide & Seek.
  - Rare, blue (10): Leap of Faith, Ocean Walker, Training Day, Hearty, Patchwork, Balm & Salve, Four Winds, Cloud
    Stompers, Soft Landing, Undertow.
  - Uncommon, green (19): Duck & Cover, Marked, Barbed Coat, The Fallen Emperor, Stamp Out, Huddle Up, Night Watch,
    Staring Contest, Web Cutter, Natural Repellant, Hoglin Ward, Predator's Eye, Inverse Luminance, Hibernation
    Plan, The Open Road, Homes & Gardens, Downstream, Frost Strider, Hook Line & Sinker.
  - Legendary, orange (Shane): every trait that only breeding gives. Today's list: Surface Tension, Thermostat,
    Triage, Launch Protocol. (The four poly traits were scrapped 2026-11-26 for two-eyed drekki.)
  - Where the color shows (Claude's design, on Shane's "lets solve the color"; not built):
    - A trait's name is in its tier color everywhere it is named: its row on the traits tab, the title of its
      tooltip, the [Trait] link in chat. Its bullet takes the same color.
    - The tooltip's second line names the tier in that color ("Epic"), as the game names an item's rarity.
    - Recharging: the name dims toward the panel, in its own hue, with the hourglass as today.
    - An offer no longer turns the name gold (gold and Legendary's orange are too close, and the tier would be
      hidden): the name keeps its tier color, the bullet becomes a gold "!" and the yes and no buttons stay. In
      chat the offer's link keeps the tier color and the sentence says it wants to learn it.
    - A free slot stays dim grey.
    - Colors, to tune on the screen: Uncommon `5fd17a`, Rare `5aa9ff`, Epic `c77dff`, Legendary `ff9d3c`.
- 0.5.0 as built (2026-11-23), where the code settles what the text above left open:
  - The update from 3/6/9 runs when a drekki's record is next loaded (its save has no "caps" mark), not as one walk
    over the roster; the result is the same, and a drekki hatched later is never marked.
  - A negative trait as an extra: no negative trait is in the game yet, so nothing counts them today.
  - The potion's slot is the last slot row on the traits tab, filled or free; the emerald is the game's own item icon.
    The two potions on the way to it read "A step toward the Drekki Potion of Horizons"; none of the three shows "No Effects".
    The bottle comes back empty into the owner's hand. The icons are a wrap of the game's potion model
    (`client/PotionModels`), not a replaced model file, so a resource pack's potion art still shows for other potions.
  - Provoke counts a hit that deals damage on the ordered mob, a different mob each time; the hold is checked twice a
    second and ends with the order. A Warden is angered at the drekki; a mob that keeps its target in a brain has that
    memory set.
  - Fade: "another target" is whoever hit the mob in the last 5 s, else the owner (not in creative or spectator)
    within the mob's follow range, else another of the owner's animals that is fighting it.
  - Barbed Coat also returns damage when the barding takes the hit. A player's hit returns nothing (no friendly fire).
  - Point Break's blast hurts and throws hostile mobs only (creepers too), power 3, no block damage.
  - Marked's 15% is on every damage source while the order holds; the glow is refreshed twice a second.
  - Live Wire: the nearest holder within 64 blocks across, under open sky, takes the bolt; its owner gets Night Vision
    when within 64 blocks in the same dimension. A Channeling trident's bolt goes the same way (not tried with a real
    trident). Storm-skittish is not in the game yet.
  - Rewind: the safe ground is remembered for every player (solid block under their feet). A drekki told to stay in
    chunks that are not loaded still saves its owner, from its saved record. Its learning needs a column with no block
    at all under the falling player, so in practice the End's void.
  - The void: a drekki goes back to the last solid ground it stood on in that dimension, else to its owner or home.
  - Spikes are the damage type tag `rancher_companion:spikes` plus a pufferfish's sting.
- Falls (Shane, 2026-11-23; built in 0.5.0, for when riding exists): a fall never hurts a drekki, ridden or not. A rider
  takes the fall as their own, the full distance. (Before, a ridden drekki took the fall too.) Leap of Faith, Soft
  Landing and the extra jumps are how a rider avoids it. Lava is unchanged: a ridden drekki is not lavaproof without
  Lava Walker.
- A ridden drekki in liquid (Shane, 2026-11-23; for the riding release, not built): going into any liquid dismounts
  the rider: water, lava and modded fluids alike, as a horse does in water. The drekki keeps its own protections (an
  unridden drekki floats and is lavaproof); the rider is on their own in the liquid. A drekki that walks on a liquid
  (Ocean Walker, Lava Walker, Surface Tension, the Teal line's Skimmer) is not in it, so its rider stays on. The
  walking holds only when it steps onto the liquid or lands on it from no higher than a fall that would not hurt (3
  blocks or less); from higher it plunges in, and the rider is dismounted like any other (Shane, 2026-11-23). The
  Bosun line's Deep diver (ridden underwater) is the exception to write when that line is built. To settle when
  built: how deep counts (a horse's rule is the rider's eyes under the surface; a puddle should not dismount).
- The void never kills a drekki (Shane, 2026-11-23; built in 0.5.0): any stage, any trait or none, checked out or not.
  Void damage to a drekki is cancelled. Proposed, to confirm: it is put back on the last safe ground it stood on,
  or brought to its owner when it is checked out.
- Affinity limits on learning (Shane, 2026-11-23; built in 0.5.0), to make breeding matter. An activity trait can be
  learned only by a drekki of a listed astral affinity; the sheet's "Learned by" column holds the list:
  - All six: Hearty, Training Day, Soft Landing, Balm & Salve, Hook Line & Sinker, Duck & Cover, Night
    Watch (phantoms rarely matter, so not a capstone).
  - One (the capstones): Provoke (Solar), Fade (Lunar), Live Wire (Aero), Point Break (Deep), Hide & Seek
    (Underworld; stronger than The Fallen Emperor), Rewind (End).
  - Two: Stamp Out (Solar, Underworld); Marked (Solar, Aero); Patchwork (Solar, End); Staring Contest (Deep, End; too weak for a capstone);
    Creature Comforts (Solar,
    Lunar); Huddle Up (Lunar, Aero); Web Cutter and Undertow (Lunar, Deep); Cloud Stompers (Aero, End); Barbed Coat
    (Deep, Underworld); The Fallen Emperor (Underworld, End).
  - Phoenix Heart and Patchwork swapped (Shane, 2026-11-26): players found a death save for two affinities only unfair,
    so Phoenix Heart is every affinity's and Patchwork (also a second chance, for gear) takes its place for Solar and End.
    Every affinity's count is unchanged; a drekki keeps a trait it already has.
  - Phoenix Heart removed (Shane, 2026-11-26): the tombstone and the Drekki Lotus are the way back now (see Tombstone).
    Every drekki that had it loses it on its next load (life tag revision 2).
  - So each affinity learns 12 or 13 of the 25 by itself. Thermostat (Stamp Out + Huddle Up) and a drekki with both
    Provoke and Fade (day and night) come only from a cross-affinity pair.
  - Inherited traits ignore the limit: a child keeps what passes, whatever its affinity. A two-eyed drekki learns
    as either of its astrals. A Dormant
    pup learns only the all-six traits. A drekki keeps the traits it had before this rule.
  - For a drekki of another affinity the activity is not a learning event at all: nothing counts, no roll, no
    message.
  - Biome traits have no affinity limit; the biome is their gate.
- Caps (Shane, 2026-11-23; built in 0.5.0; was 3/6/9): 2 traits at stage 1, 4 at stage 2, 5 at stage 3. A negative trait
  never takes a slot (Shane, 2026-11-23; it took one before): it is held as an extra, beside the slots.
  - Drekki Potion of Horizons: "Permanently unlocks an extra trait slot when fed to a drekki." Fed by hand, once per
    drekki, so 3/5/6. Brewed, not crafted (Shane, 2026-11-23; the 3x3 crafting recipe is dropped): Awkward
    Potion + ender pearl, then + popped chorus fruit, then + emerald. It is a registered potion type so the pack's
    other brewing methods can make it (Create's basin, Ars Nouveau's cauldron and jars, Iron's Spellbooks'
    cauldron; each to test in the pack). That brings splash, lingering and tipped-arrow versions and lets a
    player drink it; all of those do nothing. One ingredient brews three bottles. The two in-between potions do
    nothing: Potion of Distance (after the pearl) and Potion of Twilight (after the chorus fruit).
    Icons, the tonics' bottle filling up step by step (16x16, the tonics' outline `30303a`, glass `e8f0f4`/`ffffff`,
    shine `ffffff`, sparkle `fff4b0`; six liquid rows under the neck):
    - Potion of Distance: cork; all ender-pearl teal (`2a9a86`, shade `125e52` to the lower right).
    - Potion of Twilight: cork; three rows of popped-chorus purple (`b48ad0`, shade `8a62a8`) over three of teal.
    - Drekki Potion of Horizons (Shane's pick): an emerald stopper (`7df5a8`, `17c95c`); two rows of purple, one pale
      horizon row (`e6fff4`), two rows of teal, and the bottom row of the glass in emerald (`7df5a8`, `17c95c`,
      shade `0a8a3a`).
    A potion type draws as the game's potion bottle tinted in one color, so these icons need their own item model
    rule; a resource pack that restyles potions could override it, and the splash and lingering versions keep the
    tinted bottle unless drawn too. Fallback: the standard bottle in three tints (teal, purple, emerald green).
  - On the drekki screen's traits tab (Shane, 2026-11-23): the slot the potion unlocked has an emerald icon to
    its left where the other traits have a bullet. Hovering the emerald shows "Unlocked by a Drekki Potion of Horizons".
    A drekki that has not had the potion shows no extra slot. The yes/no is saved with the drekki's record.
  - Inherited traits beyond a child's slots (decided 2026-11-26): it keeps them all, active (see Inherited traits).
  - At the update, an existing drekki that holds more traits than the new cap for its stage is marked as having
    taken the potion and keeps what it has: a pup with 3 and a Fledgling with 5 fit exactly; a Fledgling with 6
    is one over until it matures and then sits on the final 6. No Mature and no bred drekki exist in the launched
    pack, so nothing can be further over. A drekki at or under the new cap is not marked and can take the potion.
- Inherited traits (decided 2026-11-26, replaces sleeping traits): a child keeps every inherited trait that passes, up
  to 5, all active, past its stage's cap too. It learns a new trait only while it holds fewer than its cap.
- Offers (decided 2026-11-19): a finished activity does not teach at once. Its owner alone gets "<name> wants to learn
  [<trait>]"; the link has the trait's tooltip, and a click opens the drekki screen on its Traits tab, only while the
  drekki is checked out, out of its carrier and within 10 blocks. The offer sits in its first free slot in gold, with a
  check (learn it) and a cross (pass). One offer at a time: a new one replaces the old, whose count stays full, so it
  comes back on its next count. A pass sets a counted trait's count to 0; a one-off trait can roll again on the next
  activity. An offer stays until it is answered or replaced (saved with the drekki).
- Learning message: when the owner says yes, its owner and every other player within 30 blocks of the drekki
  get a chat message, "<name> has learned [<trait>]!",
  where the trait name in brackets shows the trait's tooltip on hover (name and effect), the way advancement messages
  do. An unnamed drekki is "Your drekki" to
  its owner and "<owner>'s drekki" to everyone else.
- At the cap a drekki learns nothing new: activities count nothing, no offer is made, and nothing is said in chat.
- Inheritance: each parent passes each of its traits, positive or negative, at 33% (up to 5 kept; see Inherited traits). A trait
  both parents hold passes at 56% (1 - 0.67^2). Combos form from the traits that pass, and a combo replaces its
  parts: the child never holds a combo and one of its parts, and does not learn a part later that a held combo covers.
  An inherited biome positive is extra to the one that travel gives.
- One negative, ever: a drekki holds at most one negative trait. If several negatives pass, one is kept at random.
  If neither parent has a negative, the egg has a 33% chance of a breeding-only negative, picked at random from a pool:
  Late bloomer (grows through the stages 25% slower), Absent-minded (each activity trait it would learn has a 25%
  chance to be forgotten instead, "<name> almost learned something, but forgot."; biome and breeding traits are
  unaffected), Recessive (its traits pass to its children at half the chance, about 16%), Weak bite (its basic
  attack deals 15% less damage). If no negative passes or rolls, the child hatches with Naturally Gifted: a free trait
  (outside the cap, never inherited, earned only at birth) that blocks its biome's negative at lock-in. So a
  Naturally Gifted adult has no negative. A drekki that already has a negative gets only its biome's positive at
  lock-in. A trader egg is not bred, so it never has Naturally Gifted and always gains its biome's negative.
- Each biome category has a positive and a negative trait (see Negative biome traits).
- Two-eyed drekki (replaces the four poly traits, scrapped; Shane, 2026-11-26): a drekki can have a different astral in each eye, from breeding (see First breeding pass: eyes). Both
  astrals are its home terrain and both count for what it can learn. Which eye gets which color is random at the hatch
  and never changes.
  There are no astral penalties to remove.
- Trait details decided 2026-11-04 (the sheet holds the full wording):
  - Ocean Walker and Lava Walker: the drekki always stays on top and cannot dive.
  - Nether Forest teaches Hoglin Ward: hoglins avoid the drekki as they avoid warped fungus.
  - Stamp Out puts the fire out and keeps it out for 5 s (still in fire or lava, the player would light again), with 5 s of Fire Resistance; Huddle Up thaws the player and stops freezing for
    5 s. Both keep the 2-minute cooldown.
  - Patchwork (was Jerryrigging) covers every item with durability.
  - Hide & Seek: ghasts ignore every player within 10 blocks of the drekki; fireballs already fired still hit.
  - Mount controls: the jump key jumps, double jumps (Cloud Stompers) and third jumps (Launch Protocol); the sprint
    key or a double tap of forward dashes (Four Winds).
  - Creature Comforts stacks with Hero of the Village, not with other drekki.
  - Cloud Stompers is learned by bouncing on slime blocks 10 times.
  - The Fallen Emperor (changed 2026-11-18, was dying to a piglin): kill 10 piglins; brutes and zombified piglins
    count too. Piglins then treat its owner as if wearing gold.
  - Night Watch (added by the team): kill 5 phantoms. Phantoms cannot spawn within 30 blocks of the drekki
    horizontally, at any height.
  - Soft Landing (added by the team): learned from taking fall damage. When its owner, within 32 blocks across of the
    drekki at any height (it cannot follow into the sky; was 10 blocks), has fallen more than 6 blocks and is still
    falling fast with the ground about 5 ticks away, the drekki casts Slow Falling on them (Shane, 2026-11-28: it used
    to cast at 6 blocks, catching jetpack flyers about to brake). 2-minute cooldown. A fall over 6 blocks the cast
    misses (the last stretch and the landing arrive in one move) lands with no damage instead.
  - Undertow (added by the team as Deep Sea Diver): learned by running air down to the last bubble (25% each time).
    When a player within 10 blocks across of the drekki (any depth) takes drowning damage, a current lifts them fast to the surface
    like a soul sand bubble column, with Water Breathing while they rise. It cannot pull through a solid ceiling;
    with no open water above, they get 10 s of Water Breathing instead. 5-minute cooldown.
  - Hearty (added by the team): learned by healing the drekki 5 times with potions or spells (any heal from
    outside the mod: `LivingHealEvent`, so spell mods need no compat code). A heal counts only while the drekki is
    missing health, at most once per 30 s; home regeneration, fed healing, Draconic Vampirism and Rejuvenate do not count.
    Effect: +6 max health (3 hearts), and the drekki regenerates 1 health every 10 s everywhere, 1 every 5 s in its home
    terrain. Hunger still stops all regeneration; Blood-thirsty halves it.
  - Duck & Cover (added by the team, 2026-11-20): learned by blocking 10 arrows or tridents with a shield (counted).
    An arrow or trident (not the owner's own) about to hit its owner within 10 blocks bounces off as from a shield
    (the game's reverse deflection, with the shield sound). 6-second cooldown (3 s in its home terrain): about 1 in 3
    of a skeleton's arrows on Normal. Other projectiles (fireballs, potions, shulker bullets) are not stopped.
  - Provoke (added by the team as Come Get Me; decided 2026-11-23, built in 0.5.0). Learned by whistle attack orders (see
    Go here, Attack): the drekki lands a hit on 5 different mobs it was ordered to attack. Counted; a second hit on
    the same mob does not count, nor does a fight it picked itself. Effect: the mob it was ordered to attack, from
    the drekki's first hit on it, can only target the drekki. One mob at a time, for 8 s, then no new taunt until
    16 s after the taunt started. Every mob, bosses too (the Warden and mobs that pick targets by a brain need their
    own handling; the Ender Dragon has no target to change). It ends early when the mob or the drekki dies or is
    gone, the whistle sends the drekki elsewhere, or it is set to Passive.
  - Barbed Coat (added by the team as Reflecting Pain; decided 2026-11-23, built in 0.5.0). Learned when the owner is
    hurt by spikes, 25% each time: by damage type, so modded blocks count without compat code (cactus, sweet berry
    bush, thorns: a guardian's spikes, a pufferfish and a mob in Thorns armor, stalagmite and falling stalactite;
    checked 2026-11-23: Biomes O' Plenty's Bramble has its own type, `biomesoplenty:bramble`, so the list is the damage type tag
    `rancher_companion:spikes`, which names it as optional; Creeper Overhaul's creepers extend the game's Creeper). Effect: a mob that hits
    the drekki in melee takes 25% of that damage back, at least 1 (half a heart), as thorns damage, in every
    stance. Projectiles and explosions return nothing. On a Clay drekki it adds to the line's own Thorns.
  - Point Break (Shane, 2026-11-23; built in 0.5.0). Learned when a creeper's blast breaks the drekki's barding (creepers
    only: not TNT, beds, end crystals or fireballs; the pack's Creeper Overhaul creepers by a tag, to check when
    building). Always teaches; the barding is the cost, and a pup wears none. Effect: when its barding breaks, the
    drekki sets off a creeper's blast around itself (power 3, up to 43 damage at the center, knockback, the blast's
    particles and sound) that damages no blocks and does not hurt the drekki. 1-hour cooldown. Proposed, to confirm:
    it hurts hostile mobs only (not players, pets or villagers), and any break of the barding sets it off.
    Tooltip (Shane): "Barding explodes when broken, damaging enemies in an area."
  - Fade (Shane, 2026-11-23; built in 0.5.0): the inverse of Provoke. Learned when the drekki is attacked while at
    or under half health: the one-off chance, 25% each time, scaled by mood (the drekki teaches itself). Effect: the moment a mob targets the drekki while another target
    exists, mobs cannot target the drekki for 8 s; 16 s cooldown from the start. Another target exists when the mob
    was hit by someone else in the last few seconds, or a player or another fighting pet is in the mob's range, so
    it is not spent while only the drekki is fighting. With Provoke on the same drekki, the provoked mob stays on
    the drekki for its 8 s and every other mob is turned away. Tooltip (proposed): "Enemies that target the drekki
    turn to another target for 8 seconds."
  - Staring Contest (Shane, 2026-11-23; built in 0.5.0). Learned when the owner kills 5 endermen (counted). Endermen do
    not anger when the owner looks at them within 10 blocks, as with a carved pumpkin. The Lavender line's Ender
    calm does the same; on a Lavender drekki the trait adds nothing. Tooltip (proposed): "Endermen will not anger
    when its owner looks at them."
  - Web Cutter (Shane, 2026-11-23; built in 0.5.0). Learned when the owner kills 10 spiders (spiders and cave spiders,
    counted). Cobwebs do not slow the owner within 10 blocks or the drekki. Tooltip (proposed): "Cobwebs do not
    slow the drekki or its owner."
  - Marked (Shane, 2026-11-23; built in 0.5.0). Learned when the owner lands 10 arrow hits from 30 blocks or more
    (counted). The mob the drekki is ordered to attack with the whistle glows and takes 15% more damage from every
    source while the order holds. Pairs with Provoke. Tooltip (proposed): "Enemies attacked with the whistle glow
    and take 15% more damage."
  - Live Wire (Shane, 2026-11-23; built in 0.5.0). Learned when lightning strikes within 8 blocks of the owner, 25% each
    time (a lightning rod block in a storm, or a Channeling trident). Effect: in a thunderstorm the drekki acts as
    a lightning rod: it pulls strikes within 64 blocks and needs open sky above it (about one strike every 1.5
    minutes in a storm). The bolt drawn to it is visual only: no damage to it or anyone near, no fire, no villager
    or pig transformations. On a strike its attack speed doubles for 10 s and its owner gets Night Vision for 30 s
    (20 s steady, then the game's 10 s of blinking; Shane first gave 4 s and 8 s).
    Storm-skittish works as always: the strike still throws the rider. Proposed, to confirm: a Channeling trident
    thrown at it triggers the trait.
  - Rewind (Shane, 2026-11-23; built in 0.5.0): the End capstone, modelled on Ars Additions' Charm of Void's
    Salvation. Learned when the owner throws an ender pearl while falling with no ground under them and lands
    safely, 25% each time. Effect: when the owner takes void damage, the damage is cancelled and the owner is
    returned to the last safe ground they stood on (solid block, same rule as the charm), with the fall distance
    reset; the drekki comes with them. 5-minute cooldown. No block limit (Shane): it works whenever the drekki is
    travelling with its owner, that is checked out, at any distance and in any dimension (not at the hatchery,
    not employed). A drekki told to Stay counts, one inside a carrier does not.
    Tooltip (proposed): "Saves its owner from the void, returning them to safe ground."
  - Hibernation Plan slows both the player's hunger and the drekki's (see Hunger).

Effect numbers, written into the sheet's rows (starting points, to tune in testing). `snowy_beach` is in Snow & Ice only:

- Tooltip wording (Shane, 2026-11-23): a cooldown has its own line, so a description never states one; durations
  stay. No "within 10 blocks". Treatments read "... inflicted on its owner is treated"; walking traits read "When
  ridden, the drekki can walk on ...".
  - Provoke: "Using the whistle to attack an enemy will provoke them, making them target only the drekki for 8 seconds."
  - Barbed Coat: "25% of enemy melee damage is returned to the attacker. Will always do at least half a heart of damage."
  - Surface Tension: "When ridden, the drekki can walk on any liquid." Lava Walker: "... can walk on lava." Ocean
    Walker: "... can walk on water."
  - Thermostat: "Fire and freezing inflicted on its owner are treated."
  - Triage: "Fire, freezing, and harmful effects inflicted on the drekki or its owner are treated."
  - Stamp Out, Huddle Up and Balm & Salve are reworded the same way in the lang file.
- Breeding combos decided 2026-11-23 (not built; each replaces its parts and takes one slot):
  - Surface Tension (the sheet's Obsidian Walker): Lava Walker + Ocean Walker. The drekki and its rider stand, walk
    and run on any liquid, modded fluids too. The drekki is lavaproof, as with Lava Walker.
  - Thermostat (the sheet's Temperature Control): Stamp Out + Huddle Up. Both effects, each with its own cooldown.
  - Triage (the sheet's Field Medic): Thermostat + Balm & Salve. All three effects, each with its own cooldown, and
    they protect the drekki itself as well as players. Balm & Salve's rule already covers Wither and Hunger (every
    harmful effect milk cures). The first combo with a combo as a part: a combo can be a part of another combo, so
    this one takes two generations.
- Balm & Salve: only harmful effects that milk cures; beneficial effects are kept. Once it acts, every such effect is
  kept off for 5 s (2026-11-20: a lingering cloud or a wither rose applies its effect again every few ticks).
- Hook Line & Sinker: a 50% chance per tick of one extra countdown tick, about a third less waiting.
- The Open Road: +10% movement speed for the player and the ridden drekki. Since 2026-12-20 also the holder itself, every
  way it moves (see "The Open Road on its holder").
- Downstream: +25% swim speed, oxygen bonus 0.25 (air lasts exactly 1.25 times as long).
- Four Winds: the camel's dash at twice its speed, with the camel's 55-tick cooldown.
- Training Day: 18 XP every 12,000 ticks, 10 minutes (Shane, 2026-11-28; was 6,000), halved in its home terrain like
  every trait cooldown.
- Patchwork (was Jerryrigging): the 7 days are elapsed game time, 168,000 ticks, so sleeping does not shorten them.
- Inverse Luminance: light 14 minus the light where it stands, at most 14 (a torch).
- Draconic Vampirism: 10% of damage dealt, at most 2 health (1 heart) a second (2026-11-23, Claude's numbers, accepted by
  Shane; it was 15%, then 25%, with 2 hearts a second: at 25% a strong sword healed 4 a second, more than any Regeneration).
- Predator's Eye: 24 blocks, mobs in the monster category.
- Homes & Gardens: a 25% chance of one extra growth step after each natural one, 20 blocks as a sphere.

## Checkout

Decided 2026-11-04. A player has one drekki checked out at a time; the rest are checked in at hatcheries.

- Other players (2026-12-06, Permissions Part 1): a player the owner granted anything at a hatchery (or at No hatchery)
  opens its screen and sees the owner's drekki there ("<owner>'s drekki"), with the picker listing only the places their
  grants cover. Each button asks for its own group and is greyed with the reason; Check out, Check in (a call back) and
  Release say "Only <owner> can do this". A drekki they hatch is the owner's.

- Names (revised 2026-11-16): a hatchery is named with an anvil, like a chest; the name stays on the block and on the
  item when broken. The screen's title is the name, with "Drekki Hatchery" beside it; unnamed, the
  title is "Drekki Hatchery". No coordinates anywhere a player reads (Shane, 2026-11-24): they do not matter to players.
- The hatchery picker (Shane, 2026-11-28; 0.9.0, replaces the whole-roster list and the Move… proposal): the screen's
  title is a drop-down with a caret at its end. Closed, it names the place shown, this hatchery at first. Open, it lists
  this hatchery ("Here"), the player's other hatcheries by name (each one they placed or first used, and each one a drekki
  of theirs lives at or calls its base), and "No hatchery" last, only while a drekki of theirs is there; each with its
  count against the cap. Each place has its own Roster and Breeding tabs with only its drekki: at home there, or out,
  carried, employed or a ghost with that hatchery as its base (a ghost under a hatchery within 24 blocks of its tombstone
  first). Another place's nest is shown and cannot be used from here (its egg is not a slot; no Hatch), and its Breeding
  tab is shut ("Breed at that hatchery"; Shane, 2026-11-28): pairing, its tonic slot and Cancel are that hatchery's. On another
  place, one "Transfer drekki here" button takes Check out's and Check in's place: the drekki comes to live at the
  hatchery the screen is open at (one out is checked in, one employed comes off its job, one on a trail leaves it),
  disabled while this hatchery is full, while it breeds and for a ghost. Release there is refused, as before ("Lives at
  <name>: release it there"). A far hatchery's name, egg and breeding come from the server's saved copy (written at each
  change and load); nothing is loaded to show it.
- Names on the hatchery screen (Shane, 2026-11-28): each roster row has a pencil, bright on an unnamed drekki, and each of
  the player's hatcheries (or an unowned one) has a pencil in the picker; either opens the name popup over the screen (no
  name tag needed). Names take the game's formatting codes ("§" and a letter: colors, bold, italic, underline,
  strikethrough, obfuscated, plain), as signs and the anvil do with Unlocked Typing: the field shows each code dimmed and
  the text in its style, a line under it shows the name as it will look, and with Unlocked Typing loaded its "§" (copy the
  sign) and "?" (the list of codes) buttons sit at the popup's top right (only those, Shane's pick). A typed or pasted "§"
  goes in with or without that mod. Enter or Done keeps the name, Escape or Cancel drops it, an empty one clears it; at
  most 32 characters show. The server keeps the name as styled text (an unknown code goes with its sign, as the game
  hides it), so it shows in its colors on the roster, the picker, the name tag and in chat; a styled name opens with its
  codes to edit. A hatchery that is not loaded takes its new name when it next loads; the picker shows it at once.
- Network: the picker's list and actions are their own optional packets, so a game one release ahead still joins an
  older server (it shows the plain title and this hatchery's drekki) and an older game joins a newer server.
- Roster on the hatchery screen (proposal 2026-11-16, design page UI tab): one row per drekki of the player's filed under the place shown (the picker), with a
  portrait of its head rendered from its own model, face on (in the game: the entity renderer drawn into the row, as
  the inventory draws the player), its name, stage and bloodline, and where it is (Here, With you, or
  At <hatchery name>). Pick a row, then Check out (or Check in), Pair or Trade, plain labels. Pair only for a stage 3
  drekki that lives here; Trade not while it is checked out; Check out swaps with the one already out. A disabled
  action says why on hover. The hatchery screen has no player inventory: the egg goes in by right-clicking the
  hatchery with it.
  The list shows four rows and scrolls; its header counts the drekki living at this hatchery against its cap.
- Follow-up screens (proposal 2026-11-16, design page UI tab), each in the same panel with Back:
  - Move: the drekki's card, every hatchery (name, or "Drekki Hatchery", count against its cap; full and current ones
    disabled), then "Move to <name>".
  - Pair: the picked drekki plus a partner from the stage 3 drekki living here (resting or hungry ones disabled with
    the reason), the optional tonic slot, and a preview of the child by the breeding rules (fur tier or new hue, eyes,
    horns, trait odds, the 4-day rest). Pair needs an empty nest, since the egg goes into this hatchery.
  - Trade: nearby players (over 8 blocks disabled), both offers side by side as cards (traits, mood resetting to 50,
    equipment), each side switching between its drekki and Nothing (a swap, or a gift either way; both empty cannot
    be confirmed, and Trade opens from any row so a player can offer nothing and receive), Confirm on each side, and the rules (any change clears both, Confirm unlocks 3 s after it, the pack
    must be empty, 8 blocks or 60 s cancels).
- Hatchery cap (decided 2026-11-16): up to 20 drekki live at one hatchery (server config `hatchery_capacity`,
  default 20). A full hatchery takes no more: a plain check-in and a move into it are refused with a message naming
  the cap. The cap is checked on the result of an action, so a swap at the cap goes through (one out, one in).
- Hatching when full (decided 2026-11-16): refused, and the egg stays Ready in the nest as long as needed ("Paddock is
  full (20/20): move a drekki out or check one out to make room"). The hatchery screen lists it with the other hatch
  checks ("Room for the hatchling", with the count). Pairing stays allowed when full: the egg does not count, only
  the hatchling.
- Swaps (decided 2026-11-16): checking out a drekki while another is out swaps them in one step. The one that was out
  is checked in here by the Placement rule, pulled back from wherever it is (its rider is dismounted first); the new
  one comes out by the same rule and follows the player. Pack, saddle, barding and hat stay with each. With no room
  for either within 3 blocks nothing changes ("No room around the hatchery"): never two out, never none by accident.
- Checked-in drekki live at their hatchery and wander within 50 blocks of it. They are placed by the Placement rule below
  (within 3 blocks of the hatchery), so a fenced pen around it holds them.
- Spawning (proposal 2026-11-16): the owner's roster (saved data: each drekki's whole record and its hatchery) is the
  source of truth. Checked-in drekki are real entities while their hatchery's chunk is loaded; they save and unload
  with it like any mob. When the hatchery's chunk loads, and every so often after, the hatchery checks its roster
  against the drekki around it: a missing one (pushed out of range, removed by a command) is placed again from its
  record (see Placement), and a duplicate of the same drekki is removed.
- Wandering (proposal 2026-11-16, stricter than MineColonies' citizens): each checked-in drekki is leashed to its
  hatchery, 50 blocks out at most (25 until 2026-11-27), and never goes more than 3 blocks from an anchor block: a dirt path, Straw
  Bedding, or the hatchery itself. A pup anchors only to the hatchery and Straw Bedding, never a dirt path (decided 2026-11-27). The area it may use is every spot within 3 blocks of an anchor, inside the 50-block leash, that it can walk to
  from the hatchery (the top of a trough or a hatchery is no ground: Sandlight walked into a trough for good, 2026-11-28). Anchors chain (revised 2026-11-17): an anchor counts when it lies within 3 blocks of an anchor that
  counts, starting from the hatchery, and (revised 2026-11-27, Shane) when the walk reaches it: a fence or wall bounds
  the area, an open door or gate lets it through. Until then the area ran through fences, and walkers pressed against
  his pen's fence for a trail start behind it. So players draw the stable with paths and bedding; with none, a drekki keeps to
  3 blocks around the hatchery. Stage 1 the same (decided 2026-11-17, after two corrections): anchors chain, so a
  hatchling that reaches bedding may go on to a path within 3 blocks of it, and so on, inside the 50-block leash; with
  no anchors it keeps to 3 blocks around the hatchery. Bedding draws it: most of its strolls end on bedding, and at
  night it walks to a bedding spot and sleeps until morning (the sleep loop); with no bedding in reach it sleeps by the
  hatchery. Its pathfinding treats spots outside the area as blocked, and one found outside (after
  a block is broken) walks back in. The hatchery caches its anchors and refreshes them when a block in range changes.
  Spawn spots (above) must lie in the area too. It never wanders into unloaded chunks. Every age walks through an open door or gate; none opens a closed one (2026-11-20). Their area traits (Homes & Gardens, Creature
  Comforts and the like) work there, under the no-stacking rule.
- Checkout, check-in and swaps happen only at a hatchery screen, and only for drekki that live at that hatchery
  (revised 2026-11-16): one living elsewhere shows Check out, Pair and Trade disabled ("Lives at <name>: check it out
  there"); Move… brings it over first. A drekki with no hatchery can be checked out or moved from any hatchery.
- Placement (revised 2026-11-16), one rule for every time a drekki appears at a hatchery (check-out, check-in, a move,
  a hatch, the roster placing a missing one): within 3 blocks of the hatchery block, preferring right next to it. A spot
  fits when it stands on a solid block, out of liquid, with room for the stage's hitbox (stage 3 needs 1x2x1 clear since its narrower hitbox, 2026-11-20; stage 2, 1x1x1).
  Revised 2026-11-17: the search walks out from the hatchery (a flood fill in walking steps), stepping only between
  neighboring spots a drekki can walk between, so a fence, wall or closed gate stops it; it takes the first spot that
  fits, so spots inside a pen come first, nearest walk first. Only when none fits does it try the spots it could not
  walk to, ring by ring (distance 1, then 2, then 3). Cost: at most a 7x7 area a few blocks high, run only when a
  drekki appears; the wander area's walk from the hatchery shares the code and its cache. With no room within 3 blocks the
  action is refused with "No room around the hatchery" (a roster placement waits as data and the screen says so).
  A checked-out drekki then follows its owner (the baseline catch-up teleport); a checked-in one starts wandering.
- Breaking a hatchery (revised 2026-11-16): its drekki go to "No hatchery": kept as data with the owner, never lost,
  out of the world. From any hatchery screen the owner moves them to a hatchery or checks one out, at any time. The checked-out drekki is not affected: it is tied to
  no hatchery while out and checks in at any. An egg inside drops as its item and keeps its incubation progress.
  A hatchery taken away without breaking (Carry On picks a block up with its contents; decided 2026-11-26) counts the
  same, and at once (Shane, 2026-12-07; it waited for the owner's next hatchery screen before): every way a hatchery
  leaves its spot (a break, a builder, /setblock or another mod replacing it, Carry On) runs the one removal
  (`Ranch.hatcheryBroken`): the drekki at home there go to No hatchery, a drekki out with it as its base loses that base,
  colony jobs based there end, a breeding there ends, troughs near it linked to it take their owner's nearest other
  hatchery at once. A broken or replaced hatchery drops its egg, and a breeding's tonic (final pass review, finding 2:
  the tonic was lost); a carried one keeps the egg (and its name and incubation) and the tonic in the carried block and
  has them again where it is put down (a new hatchery there: its drekki are not filed back, they stay at No hatchery
  until moved; its breeding's parents are gone, so its next second ends the breeding and the tonic drops there, as for a
  parent that left). A base lost this way stays lost: a restart does not give the drekki another (final pass review,
  finding 3). The 0.7 load step that gives a drekki out with no base its owner's main hatchery skips it: the roster
  saves `baseCleared` on such a drekki (no `base` key), and only a drekki with neither key gets the step, which is every
  such drekki in a save from 0.9.7 or before, so those load exactly as they did. Filed or based again, the flag goes. A removal no call announces (a mod writing the chunk) is caught by
  a net every 5 s over the loaded spots where drekki are filed or a hatchery was last seen (`ranch/HatcheryGone`); an
  unloaded spot is checked once it loads. **For Shane to confirm:** a Create job (a seat) of a drekki whose hatchery
  goes keeps running, with its base cleared (no home until it is filed again); colony jobs end.
  Proposal: only the owner can break a hatchery.
- On logout, the checked-out drekki is saved with the player and appears beside them on the next login. It is never
  left in the world while its owner is offline.

## Sleep

- Bedtime (decided 2026-11-27, Shane): night, except for a drekki whose first eye is Lunar, Underworld or Deep: those
  are nocturnal, asleep by day and about at night. An odd-eyed drekki follows its first eye; a Dormant pup sleeps at
  night. In a level without day and night (the Nether, the End) no bedtime comes (Astral.restTime).
- Bedding (2026-11-27): each drekki claims a free Straw Bedding block and lies down on that block, not beside it (a path
  stops a block short, so it takes the last step itself). It prefers a block with no taken neighbour, so drekki spread
  out. A block it cannot get onto in about 3 s (at once when no path leads there) is given up for the night and another free one tried; a drekki asleep is not pushed off its bedding by another drekki (2026-11-28); with none free it
  sleeps where it stands, and wakes for a block that comes free and that it can reach (entity/Beds).

## Trails

Decided 2026-11-27 (Shane): Drekki Footprints, a path a drekki at a hatchery follows away from its pen.

- **The block:** Drekki Footprints, 1 px flat like a carpet, no collision box, clear but for two clawed prints (the right
  foot a stride ahead). It faces the way its placer faces. Recipe: dirt and a feather, shapeless, make 16 (4 until 2026-11-27) (no other
  two-item recipe in the Haven pack uses them, checked 2026-11-27). It breaks like a carpet when the block under it goes.
- **The graph:** each level keeps its prints and its Straw Bedding as saved data (trail/Trails), told by the blocks when
  placed or removed and checked against each chunk that loads, so a trail is known where no chunk is loaded (as
  Create's track graph). The next print from one is any print 1 or 2 blocks ahead of it (a step up or down too): the
  nearest ahead, one at random at a fork; with none ahead, one beside it (a trail that turns), never back toward the
  print before.
- **Who walks:** Fledglings and Matures that live at a hatchery (not pups, not ghosts), by day, with their food bar at
  half or more: now and then, in place of a stroll, from a print inside their wander area (the pen).
- **The walk:** stretches of up to 5 prints, a block to one side at times, a pause now and then, so it follows the trail
  loosely (its paths may use only spots within 3 blocks of a print, an anchor's reach; 2 until 2026-11-27). At a fork it takes a branch at
  random; at a trail's end it turns and walks the whole way back; a trail joined end to start is a loop. Back at the
  trail's start the walk ends and the pen's goals take over. No limit on length.
- **Night** (its bedtime, see Sleep): a walker turns for home and sleeps on the first free Straw Bedding within 3
  blocks of the trail on the way that it can get onto. Bedding with no way onto it (a fence between) is given up for
  the night within a few seconds and it walks on back (decided 2026-11-27, Shane: Finn stood at his pen's fence all
  night); back at the trail's start the pen's sleep takes over; on the trail with no headway home for 60 s (no print
  passed: blocked, lost), it sleeps where it is (revised 2026-11-28, Shane: Pom Pom slept on the trail a minute after
  dusk with its way home clear). A walker that stands still on its way for 2 s, or cannot get nearer its next print, is
  blocked: it turns back, and after three it goes home.
- **Meeting on a narrow trail** (decided 2026-11-28, Shane): two walkers that block each other (on their way, hardly
  moved in 1.5 s, another walker within about a block) stop pushing each other for 3 s and slip past. Only then: drekki
  never walk through each other otherwise (trail/Passing).
- **Unloaded ground** (as Create's trains): where the next print does not tick, the drekki is saved to the roster and
  removed, and its walk goes on as a record (trail/TrailWalks), print to print at 2 blocks a second, owner online or
  not. Where the record's print ticks again, the drekki appears there. The hatchery does not put a walking drekki back
  at home, and a copy a chunk loads is refused while it walks as a record. It stays on its hatchery's roster all along.
- Ponder: "Footprint trails" (Drekki Footprints, Hatchery). Tests: TrailTests (GameTests), selfTestTrails (real game).

## Trading

Proposal 2026-11-05 (the user asked for player-to-player trades and left the design open). A drekki changes owner only
through a trade at a hatchery, so nobody loses one by accident or to a trick.

- Start: at a hatchery screen the owner picks one of their checked-in drekki and chooses Trade, then a player within
  8 blocks. That player gets a trade window.
- The window shows each side's offer as the drekki's own card: name, bloodline and tier (or rare line), stage, astral,
  diet, traits with progress, mood, and its equipment. Each side offers one drekki or nothing, so a trade is a gift or
  a swap. Items are not part of it; players hand those over as usual.
- Both players must press Confirm. Any change to either offer clears both confirmations, and Confirm only works 3 s
  after the last change, so an offer cannot be swapped at the last moment. Closing the window, moving more than
  8 blocks apart or 60 s without both confirming cancels it.
- Equipment travels with the drekki: hat, saddle and barding. The pack must be empty before the drekki can be offered,
  so nobody gives away items by mistake.
- After the trade the drekki belongs to the new owner and joins their roster at their nearest hatchery, or is held as
  data until they place one (the same rule as a broken hatchery). It keeps everything it is: lineage, traits and their
  progress, astral, diet, biome, horns, stage and growth. Its mood resets to 50, the start of a new home, and owner-bound
  traits (Teacher and the like) now follow the new owner.
- A checked-out drekki cannot be offered (check it in first). A ghost can be traded; its traits stay asleep.
- A drekki in a carrier still belongs to its owner. A carrier can change hands like any item, but only the owner can let
  the drekki out: for anyone else using it does nothing, and its tooltip says "Belongs to <owner>. Only they can let it
  out." So a carrier is never a way around a trade.
- The owner can check a carried drekki in at the hatchery without the carrier (lost, destroyed, given away). The roster
  brings it home; each carry has its own code on the carrier and the roster, so that carrier, and any older one of the
  same drekki, reads "The carrier is empty." when used (decided 2026-11-18).
- Every trade is written to the server log (both players, both drekki). Server config `allow_trading`, default true.

## Hunger

Decided 2026-11-04, revised 2026-11-16: hunger has no penalties of its own. It lowers mood, and mood carries every
effect (see Mood), so other systems can soften or sharpen it later.

- Revised 2026-11-18: ten shanks. The meter drains wherever the drekki is live (at a hatchery, out with its owner),
  faster while it travels (the rates and the food values are below). Revised again 2026-11-18: hunger runs only while the drekki is live (its chunk loaded and ticking).
  Time it was not ticking (unloaded, in a carrier, its owner offline) costs nothing, so a player back after a week
  does not find every drekki starving; there is no catch-up and no simulated meals. Hungry is 0 shanks; it eats
  whenever it has room for a shank.
- While hungry, mood falls 2 a minute. Eating gives +5 mood and ends the drain. It never starves to death.
  Hibernation Plan makes the meter drain 33% slower.
- Food values and saturation (decided 2026-11-21, replaces "one diet food fills one shank"): a food gives its own
  nutrition (2 points to a shank) and its own saturation, as it gives a player; a diet food with no food values
  (wheat, seeds) gives one shank and 0.6 of a shank of saturation. Saturation is hidden, never above the shanks, and
  is spent before them. What does not fit in the bar is lost. It still eats only with room for a whole shank.
- Drain (revised 2026-11-27, 1.5x, on the user's word; was half a shank and one from 2026-11-22): 0.75 of a shank a game
  day, 1.5 while it travels (server config `shanks_per_day`, `travel_shanks_per_day`). Admins tune these in
  world/serverconfig/rancher_companion-server.toml (applied on save, no restart); a new default reaches a file only where the
  value is still the old default, once, by `config_version` (DrekkiConfig.upgrade): keys are never renamed for it.
- Fed healing (decided 2026-11-21), as a player's on its 20 point bar, from the drekki's own bar only: at 9 shanks or
  more a hurt drekki heals 1 health every 4 s; with a full bar and saturation, 1 every half second, paid from
  saturation only. Each health costs 0.75 of a shank (a player's 6 exhaustion). Mood does not stop it, and it is
  apart from the home terrain and Hearty regeneration. It does not count toward Hearty. A ghost does not heal this way.
- A food from its owner's hand (or the hand of a player granted Care; 2026-12-06) also heals 8 health at once (decided 2026-11-22), and a hurt drekki takes one even on
  a full bar (the food then adds saturation only). Its diet only, as ever. Trough and bag meals do not heal at once.
  It does not count toward Hearty.
- Food: the player's hand at any time. A checked-out drekki eats at a trough while its owner stands still, else
  from its bag. A drekki at home (checked in) goes to the troughs first, then its bag. Its bag feeds it only with a
  Sophisticated feeding upgrade (see Accessory: bags).

### Trough storage and pipes (decided 2026-11-22)

- Each trough holds one stack. The troughs of a line share their slots, one per trough, as a Create vault: food put
  into any trough of the line (by hand, in the screen, by a pipe) goes to the same food with room first, then to an
  empty slot. Breaking a trough drops only its own stack.
- A line is one inventory to pipes, funnels, chutes and hoppers, from any side of any of its troughs. It takes only
  food a drekki eats, of the line's diet (the first food sets it), where a slot has room. Anything else is refused,
  so it waits in the pipe and is never dropped. Pipes, chutes, funnels and hoppers can pull food out of any slot,
  as from a chest; the diet clears when the last food leaves the line.
- The screen shows the line's slots, up to five in a row, a longer line in two rows; the diet is beside the title.
- A trough saved before 0.4.9 held up to four stacks. On its first tick it keeps one; the rest go into the line's
  slots, and what does not fit drops on the trough. Nothing is lost.
- A drekki with a set diet uses only troughs of that diet, in a line or alone; a pup on Random uses any; a pup with a
  diet pick only troughs of its pick (Pup diet pick).

### Feeding at troughs (proposal 2026-11-16)

- A hungry drekki looks for a trough when it is not fighting, ridden or following its owner on the move.
- Search area: a checked-in drekki searches its hatchery's area (see Checkout, Wandering), not around itself, so every
  trough of the stable counts wherever it has wandered. A trough counts only if its eating spot lies inside the area,
  within 3 blocks of a path, bedding or the hatchery; place troughs along the paths. A checked-out drekki
  searches 16 blocks around itself, and only while its owner stands still.
- A trough counts when it is loaded, reachable and free. Reachable: stages 1 and 2 need a standing spot in front of
  the open side; stage 3 eats from the top at any side that is not blocked. Spots (decided 2026-11-18): each trough
  segment has a front spot (any stage; the only one stages 1 and 2 can use) and a back spot (stage 3 over the wall),
  and the two segments at a line's ends have an end spot each (stage 3). Each spot feeds one drekki at a time: a lone
  trough feeds up to 4, a line of 10 up to 22. A blocked spot feeds nobody. A drekki claims a spot, walks to it, eats,
  and releases it.
- Owner only (decided 2026-11-18): a trough records who placed it, and feeds only that player's drekki.
- Linked (2026-12-06, Permissions Part 1b): a drekki at a hatchery eats only at troughs linked to that hatchery (or
  unlinked ones); an employed one's meal from its base's troughs takes the same rule. A checked-out drekki eats at any
  trough of its owner. Other players open and fill a trough only with Care at its linked hatchery (No hatchery's grant
  for an unlinked trough).
- Choice (decided 2026-11-18): it picks a random trough among those it can use, not the nearest; separating diets is
  the player's job (the trough Ponder shows how). Before the diet locks (stage 1) a pup on Random counts any trough with
  food; each meal counts toward its diet. A pup with a diet pick counts only troughs of its pick. After the lock, only
  troughs holding its own diet count.
- A meal is one item. Then it releases the spot, strolls a few blocks off and waits a short pause before it can claim
  again, so a waiting drekki gets the spot.
- A path that fails for a few seconds marks that trough unreachable for about a minute; it tries the next. With no
  usable trough it eats from its bag (with a feeding upgrade); otherwise it stays hungry, and its mood shows it.

How a meal looks (decided 2026-11-21): the drekki walks to its spot, steps onto the middle of it and turns to face the
trough, then plays the eating part of the page's feed loop in full, 4.2 seconds: head down, chew, lift, chew, swallow.
The food leaves the trough at the swallow. Then it steps away. The loop's first 2 seconds, a walk up to the feeder, are
for the showcase only; a live drekki has made that walk itself. Before, the game played those 2 seconds in place of the
eating, and the food went in an instant.

## Mood

A value from 0 to 100. A new drekki starts at 50. Rates are a proposal. Revised 2026-11-16: mood carries every
effect, in bands.

| Mood | Band | Effects |
|------|------|---------|
| 85-100, a lift (Recently pet or home) and above half food | Thriving | One-off activities teach at 65% (the top; was 75% before 2026-11-26); each counted activity counts double |
| 75-100 | Happy | One-off activities teach at 45% (was 50% before 2026-11-26) |
| 50-74 | Content | Normal (one-off activities teach at 25%) |
| 25-49 | Uneasy | No home or Hearty regeneration; one-off activities teach at 12% (whole numbers, Shane, 2026-11-26) |
| 0-24 | Miserable | No home or Hearty regeneration, no one-off learning, 25% slower, no home terrain bonus |

- Rises: +5 each time it eats, +3 for each hostile mob killed within 10 blocks
  of it (by it or by a player).
- Falls: -2 a minute while hungry, -1 for each 2 health it loses, -1 a minute while checked out and more than
  30 blocks from its owner.
- Recently pet (decided 2026-11-18, changed 2026-11-20): petting gives a buff for 1 hour of real time (72,000 ticks)
  that lifts the band one step (Miserable to Uneasy, Uneasy to Content, Content to Happy); petting again resets it.
  Happy goes to Thriving only from 85 with above half food, else it stays Happy; without a lift a drekki is never
  Thriving. Being in its home terrain is a second lift of one band, stacking with this one (2026-11-26; it replaced
  +1 mood a minute at home); the mood tooltip names it ("In its home terrain"). The mood value itself does not change. It shows as a buff icon on the
  drekki screen. (Was +10 mood, which often left the band where it was.)
- Kinship (decided 2026-11-18): +25/9 mood (about 2.8) for each other drekki whose home is the same hatchery, checked
  out or not, up to 9 others (+25). With 9 kin its mood never falls below 25, so it is never Miserable. A buff icon
  shows the count.
- Counted and death activities always teach, whatever the mood (unchanged; open whether Miserable stops them too).
- Cue: an icon floats above the drekki's head only while Uneasy or Miserable, drawn the way MineColonies draws its
  citizens' status icons (a camera-facing sprite above the entity). Nothing shows while Content or Happy. The icons
  read by color and shape at a distance: Uneasy is a solid amber bubble with a bold frown, Miserable a dark red bubble
  with a rain cloud, both with a near-black outline. The drekki
  screen shows the band, the value and the reasons (for example Hungry), see the UI tab on the design page.

## Look

- Body plan: a bipedal bird mount, from the chocobo (Final Fantasy) and the Seikret (Monster Hunter Wilds).
- Legs: reverse-jointed like a chocobo's. The thigh swings from the hip, the hock folds backward and the foot
  comes through high. Movements on the design page, at every stage: walk, run, jump, fall, glide with the wings
  spread flat, dash (only with the Four Winds or Sunrunner trait), sleep curled up like a dog, and feeding at a one-block feeder (the adult from the
  top opening, stages 1 and 2 from the side opening). A jump leaves the ground at once, as vanilla jumps do: the legs curl back with the toes
  down through the arc and snap forward under the body on landing, where it squashes.
- Lean toward a dragon pup, by way of Toothless and the Deadly Nadder (How to Train Your Dragon): wide flat head,
  fanned ear flaps, swept horns, dorsal spines, folded wings, rudder fins at the tail tip. Not Yoshi.
- Eyes: Minecraft style, as the pack's animals draw them. White sclera, a colored iris ring, and a pupil in a
  darker shade of the same color. The iris carries the astral color and is light emissive, like spider eyes.
  Before lock-in the eyes are Dormant: matte brown, no glow.
- Fur: one random muted color per egg (see Egg).
- Horns: several styles (swept, curled, antler, bull, crown). The style is set when the egg hatches (random from
  a trader egg, inherited within a bloodline, see Breeding) and never changes. Every stage shows that style, and
  the horns grow with the drekki. Stage 3 horns are built from several tapering
  segments so the curve of each style shows.
- Fangs are ivory. Horns and talons are ivory through stage 1, then ivory on the physical diets and ebony on the
  magical diets.
- Models are built at 16 px per block with whole-pixel cubes. Thin parts (straps, feathers) are flat planes.
- Herbivore tail plumage: a short feather fan on the hatchling that grows into long arching sickle feathers, in
  the spirit of a chocobo tail.
- Wings: both diets share one folded-wing frame that covers the flank from the shoulder, with the tip rising past
  the rump. Carnivore dresses it in leathery membrane panels. Herbivore dresses it in stepped
  coverts, a rising primary bundle, and U-shaped sickle plumes.
- Snout (stage 3): the upper muzzle hooks down into a narrow point just below the lower jaw.
- Head crest and dorsal line (stages 2 and 3): dark fins on carnivores along the head, neck, back and tail;
  light feather tufts with dark tips on herbivores in the same places. On stage 3 each fin or tuft has a long low
  base that runs along the body, so little bare back shows between them.
- Hats: equippable cosmetics, not from the egg. Ideas so far: top hat, drinking hat, viking helmet, wizard hat,
  straw hat, crown, party cone, bucket, cowboy hat, chef toque, miner helmet, pirate tricorne, propeller beanie,
  flower crown, jester cap; since 0.4.13 (decided 2026-11-22) the conductor's cap and stock keeper's cap (Create's own
  train hat and stock keeper hat models, drawn from Create; offered only with Create installed), an aviator cap (leather, ear flaps, a short visor,
  goggles on the brow) and a satellite hat (a metal dome, an antenna with a dish on one side, a circuit board taped to
  the other with a lit LED). A hat hides the head crest; horns poke through it. A drekki in a Create job keeps the hat it
  wears; Create's job hat shows only on a bare head (spec, Go here: Job hats).
  - Every stage wears one: a hat slot on the drekki screen from stage 1, the hat scaled to the head. At stage 1 it
    is the only slot.
  - Crafted, shaped (rows split by `/`, `_` empty; checked against every vanilla 1.21.1 shaped recipe and each
    other, no overlaps):
    - Straw hat: `_ W _ / W W W` (wheat). Cowboy hat: the same shape in leather.
    - Chef toque: `W W W / W _ W` (white wool). Flower crown: the same shape in any small flowers.
    - Miner helmet: `I I I / I T I` (iron ingots, a torch).
    - Viking helmet: `B _ B / I I I / I _ I` (bones, iron ingots).
    - Party cone: `_ P _ / P D P` (paper, any dye).
    - Bucket: `S / B` (string over a bucket).
    - Drinking hat: `G H G` (glass bottles either side of a leather helmet).
  - Wandering trader only: crown, top hat, wizard hat, pirate tricorne, jester cap, propeller beanie, conductor's cap,
    stock keeper's cap, aviator cap, satellite hat. Each trader
    sells one of these at random, one use, for emeralds (price a proposal: 12).
- Previews: see artifacts.md in the repo root.

## Breeding (proposal)

Breeding two drekki gives an egg whose color is purer than the parents'.

- Every egg color is a bloodline (the nine muted colors). Each bloodline climbs toward its own pure color.
- Purity has four tiers: muted (a fresh egg), clear, vivid, pure. No tier carries a sheen.
- Sheen: only the rare lines glow. Their fur is partly lit from within in the line's own sheen color
  as on the design page. The purity tiers, pure included, have none. Every line adds the same amount of light (its
  strength is 0.06 over the glint color's linear luminance), so a pale gold glint and a dark violet one glow alike. The
  glow is added on top of the lit fur, as the page's emissive, the same by day and by night.
- Same bloodline: the child's tier is the lower parent tier plus one, capped at pure. Two pure parents give a pure
  child.
- Mixed bloodlines: the child's color is rolled from the whole hue wheel, any color at all, never one the
  player's stable already holds. Its tier is one below the lower parent's, never below muted: variety costs
  purity. No egg needs buying, so one stable breeds for purity (same line) or for variety (mixed). The child joins the nearest of the
  nine bloodlines for breeding purposes, so it can be purified like any other.
- Inherited within a bloodline: astral and horn style. Both parents the same gives the child that value,
  guaranteed. Different parents give one of the two at random. The child hatches with lit eyes, never Dormant.
- Mixed bloodlines reroll both: the child hatches Dormant and locks its astral by travel, like a trader egg, and
  its horn style is rolled at random.
- Not inherited: the diet and biome affinities (look and lock-in) come from how the child is raised. Biome traits
  pass like any other trait.
- Pure colors proposed per bloodline: Moss to green, Slate to sapphire, Rose to crimson, Sand to gold, Ash to
  silver, Clay to ember, Lavender to violet, Teal to teal, Soot to onyx with a cool glint.

### First breeding pass (built, decided with Shane 2026-11-26)

These rules replace the ones below where they differ; rare lines and tonics come later.

- The hatchery screen has two tabs, Roster and Breeding, over the player's inventory (the drekki screen's steel part,
  so Dark Mode Everywhere shades it alike).
- Breeding tab: two parent wells side by side. A click on one lists, in the right well, the drekki that may pair:
  Mature, living at this hatchery, not breeding or resting, not a ghost, not the other parent. Unfit drekki are not listed. Hunger
  does not matter. Under the parents: the tonic slot (it takes nothing until the tonics exist). The right well shows
  the child's preview: its pup model and line (a mixed pairing cycles every bloodline), horns, "Eyes: Dormant", the
  traits that may pass (each one's odds on hover).
- Pair needs an empty nest and the hatchery under its cap (20/20 refuses). Pair starts breeding (Shane, 2026-11-26):
  one Minecraft day, shown as a bar on the wood beside Cancel, no text, a few pixels filled from the start; Cancel (in Pair's place)
  ends it with no egg and no rest. While breeding, both parents read "Breeding" in the roster, stay home (no check out,
  no other pairing), and the nest is kept for their egg (an egg cannot be put in).
- When the day is out, the rolls are made and kept on the egg (`rancher_companion:bred`: line, horn, traits, parents'
  names; tooltip "Bred from <A> and <B>"), the egg goes into the nest and incubates 3 days like any egg, and both
  parents rest 4 in-game days (Shane, 2026-11-28; was 3: a day apart from the egg). The roster shows "Resting 4d", 3d, 2d, 1d in place of where it is; a resting drekki cannot
  pair and cannot be checked out.
- All of it runs on the clock (overworld day time: a slept night counts), not on loaded chunks: each parent's record
  holds "breeding until" and "resting until" from the start, so its status is right while its hatchery is unloaded;
  a hatchery that was unloaded when the day ran out lays the egg as it loads, already incubated for the time since.
  Incubation itself already counted unloaded time (the larger of game ticks and day time since the last count).
- Fur: the same bloodline gives that bloodline one tier above the lower parent (pure stays pure). Mixed bloodlines
  give a random one of the nine bloodlines at one tier below the lower parent, never below muted. Only the 36
  bloodline colors exist; no new hues.
- Fur with a rare line (Shane, 2026-12-08): a ghost parent first (always a Bakeneko); two of the same rare line, that
  line; a rare line with an ordinary bloodline of any tier, the rare line at 1/4 (`Breeding.RARE_CROSS`), else the
  ordinary parent's bloodline at that parent's own tier (no tier lost: Bakeneko x pure Slate, pure Slate); two
  different rare lines, one of the two at even odds. Horns: the shared horn or one of the two. Two ordinary bloodlines
  are unchanged. The hatch decides the coat, then rare blood, then the ranks (budget, top and S allowance from the
  pup's own coat and flag). No tonic acts on the coat: the Starlight Tonic (eyes), the Heirloom Tonic (a kept trait)
  and the stat tonics (ranks) leave it as is.
  - Bakeneko (always a carrier) x a non-carrier pure Slate:

    | Pup | Chance |
    |---|---|
    | Bakeneko (carries, awake) | 4/16 |
    | pure Slate, carrier (awake) | 3/16 (3/4 x 1/4) |
    | pure Slate, no rare blood | 9/16 |
  - How fast a rare line spreads: one rare-line drekki paired with any drekki gives its own line a quarter of the time
    (two of one line: always). Before this rule a rare line with anything else gave a random vivid bloodline, so a rare
    line only grew from pairs of the same line.
  - Breeding preview: both outcomes side by side (the rare one left), the coat line "Either" with both swatches; hover:
    both coat names in their colors and "Either parent's line". One star by the stricter state (the ordinary outcome's:
    the rare child always carries).
- Horns: same bloodline, the parents' shared horn or one of the two; mixed, random.
- Eyes (Shane, 2026-11-26; replaces "always Dormant" from earlier the same day): lit from the hatch, never Dormant. Each
  parent's astral set is its astral, or both astrals of a two-eyed drekki (which eye is which does not matter). The same
  set on both parents: the child gets it. Two two-eyed parents give a two-eyed child: two different astrals drawn at
  random from both parents' astrals together (Shane, 2026-11-26; the same pair on both gives that pair). Otherwise
  different sets give one of the parents' astrals at random. The Drekki Tonic of Starlight (brewed: Awkward Potion + amethyst shard;
  in the tonic slot, taken at Pair, given back on Cancel) gives one eye of each instead when they differ. The tonic slot
  is shut while a pairing runs at the hatchery (Shane, 2026-11-26).
- Tonics with Create (Shane, 2026-11-26): a heated Basin brews 1000 mB of Starlight or Heirloom fluid from 1000 mB of
  Awkward potion fluid and the ingredient; a Spout bottles 250 mB, an Item Drain empties a bottle. The Potion of
  Horizons is its own fluid too (mixin/CreatePotionFluidMixin: Create's brewing and Item Drain give it), so the three
  flow in the world (no bucket) with Create's potion fluid textures, each tinted the color of its icon's liquid. The preview's
  "Eyes:" shows each possible result as an eye icon ("/" between choices), the names on hover. The drekki screen's
  Details tab reads "Astral:" and the eye icon (9 x 7, the iris color with a darker rim and pupil); a two-eyed drekki's
  icon is split down the pupil, one half per astral, so every pair fits the one line; the names and effects on hover.
- Traits: every trait a parent holds (awake or sleeping) passes at 33%, 56% when both hold it; at most 5 are kept, a
  random 5 of those that passed. No negatives and no breeding-only traits in this pass. The child keeps every one it
  inherits, past its stage's cap too (Shane, 2026-11-26; no sleeping traits): its free slots are its cap less what it
  holds, so a pup born with 5 learns nothing until it holds fewer than its cap.

### Pairing and tonics

In structure chests (Shane, 2026-11-28; item/ChestLoot): every Drekki tonic and potion that a recipe makes (today the
Starlight and Heirloom tonics and the Potions of Distance, Twilight and Horizons; a future one joins once it has a
recipe, an unbuilt one stays out) can be found in structure chests: a chest roll gains one, picked at random, at 3.6%,
the rate Iron's Spells 3.16.3 gives its uncommon ink in an ordinary structure chest. A chest is any loot table of chest
type or with "chest" in its name, so every structure mod's chests count; a Lootr chest rolls for each player. The
chance, extra or excluded tables and the two in-between potions are data
(`data/rancher_companion/loot_modifiers/chest_tonics.json`). All five are brewed at the brewing stand and in a heated
Create Basin (the potions through Create's own brewing of our mixes).

Names (Shane, 2026-11-26): a potion used on a drekki is "Drekki Potion of ...", a tonic "Drekki Tonic of ...".

Decided 2026-11-04. Recipes are proposals.

- Pairing happens in the hatchery screen: pick two of your drekki that live at that hatchery and press Pair. Both
  must be stage 3 and not hungry. Each parent then rests 4 in-game days before it can pair again. The egg goes
  straight into that hatchery and incubates as usual.
- The pairing screen has one tonic slot. A tonic is optional, crafted at a crafting table, and used up on Pair. Only
  one tonic fits a pairing, so a player chooses which roll to push.

| Tonic | Recipe | Effect |
|-------|--------|--------|
| Drekki Tonic of Bloodline | glass bottle, golden apple, honey bottle | Positive traits pass at 50% instead of 33% |
| Drekki Tonic of Heirloom | brewed: Awkward Potion + book (2026-11-26; was crafted) | Pick one positive trait from either parent; it always passes. It still forms combos, and is kept past the cap like any other passed trait |
| Drekki Tonic of Clean Slate | glass bottle, milk bucket, sugar | Halves the negative odds: each negative passes at about 16%, and a clean pair's breeding-only roll drops to about 16% |
| Drekki Tonic of Starlight | brewed: Awkward Potion + amethyst shard (2026-11-26; was crafted) | Parents of different astrals give a child with one eye of each (two-eyed parents with the same pair pass it on without a tonic) |
| Drekki Tonic of Purity | glass bottle, glow ink sac, diamond | The purity step is +2 tiers instead of +1, so pure takes two generations |
| Drekki Tonic of Rarity | glass bottle, nether star, echo shard | A rare or ultra rare line takes on the first try (ultra rare is otherwise 1 in 16) |
| Drekki Tonic of Potential | brewed: Awkward Potion + lapis lazuli (2026-11-28) | After the child's traits are rolled, 2 of them are taken away at random (a kept or breed-only one too) |
| Drekki Tonic of Visions | brewed: Awkward Potion + eye of ender (2026-11-28) | The child hatches Dormant and kindles its own astral by its travels; a Dormant drekki of any age kindles after half a stage of counted travel |
| Drekki Tonic of Mind's Eye | brewed: Tonic of Visions + lapis, or Tonic of Potential + eye of ender (2026-11-28) | Visions and Potential together |
| Drekki Tonic of Unstable Knowledge | brewed: Potion of Horizons + shulker shell (2026-11-28; the End's power) | The child hatches with the Horizons extra slot and all 6 slots filled: its rolled traits, then random ones by rarity (never breed-only) |

Every brewed tonic also brews in a heated Create Basin from the same base fluid and ingredient (Spout and Item Drain too).
The four unbuilt tonics above (Bloodline, Clean Slate, Purity, Rarity) have no recipe yet and no effect.

### Rare lines (proposal)

Above pure. Pairing alone never reaches them: each needs a pure pair of the right line plus a hatch condition,
checked when the player hatches the Ready egg. The child carries a glowing sheen, which no purity tier has, and each line has its own
particle effect. The recipes constrain the parents only: the child is raised like any other, so its diet and biome
are its own, and its astral follows the parents. Every bloodline has at least one rare line (Moss, Slate and Rose
have two); the ultra rare lines are crosses of rare lines.

Each line needs its parents and a place to discover in the world (decided 2026-11-05). No line asks for an
astral: the child inherits its parents' eye color as usual. The ultra rare lines, all crosses, also
inherit one of the two parents' astral at random instead of hatching Dormant.

Detection: every structure place is a vanilla structure the world records at generation, so the check reads
`ServerLevel.structureManager()`: "inside" is `getStructureWithPieceAt` (the hatchery stands in one of its
pieces), "within N blocks" is a structure start in the nearby chunks whose bounding box, grown by N, holds the
hatchery. Structure tags (for example `rancher_companion:hatch/ruined_portal`, holding all seven ruined portal
variants) keep it open to modded structures. The record outlives the blocks, so a looted or broken structure still
counts; chunks generated before 1.21 have no trail ruins or trial chambers. Biome places read the biome at the
hatchery; the geode is a feature, not a structure, so it is checked by its blocks (budding amethyst), and so is the enchanting table (vanilla's own bookshelf check, all
15 in place).

- Glowberry (vivid green, pops warm orange-gold sparkles like glow berries): two pure Moss parents. The egg hatches in a lush caves biome, with moss blocks
  under the hatchery and a glow berry vine within 5 blocks.
- Drowned (deep sapphire, twinkles like stars): two pure Slate parents. The egg hatches within 16 blocks of ocean ruins (cold or
  warm).
- Pharaoh (radiant gold, white-hot glint, throws slow solar sparks): two pure Sand parents. The egg hatches within
  16 blocks of a desert pyramid, with sandstone or gold blocks under the hatchery.
- Bosun (deep ocean teal, wet shimmer, rises bubbles): two pure Teal parents. The hatchery is fully submerged (the block
  is waterlogged or has water touching it on all four sides; an air pocket does not count) within 16 blocks of a
  shipwreck.
- Amethyst (deep violet, pale crystal glint, drifts star-dust): two pure Lavender parents. The egg hatches inside a
  natural geode: budding amethyst within 5 blocks of the hatchery.
- Railwright (polished steel-silver all over, sheds tiny copper and silver flecks): two pure Ash parents. The egg hatches inside an abandoned mineshaft.
- Idol (sun-baked terracotta orange all over, like a clay temple idol, drifts tiny vine leaves): two pure Clay
  parents. The egg hatches within 16 blocks
  of a jungle temple.
- Ruin (obsidian black all over with a hint of purple, charcoal-black wings, sheds small fiery orange-red embers): two
  pure Soot parents. The egg
  hatches within 8 blocks of a ruined portal.
- Sakura (vivid blossom pink, soft pink glint, drifts falling cherry petals): two pure Rose parents. The egg hatches in a
  cherry grove.
- Brew (lime all over, small bubbles popping off it like a cauldron): two pure Moss parents.
  The egg hatches within 16 blocks of a witch hut.
- Summit (pale sky blue all over, white glint, drifts wisps of cloud): two pure Slate parents. The egg hatches at y 200 or
  higher in any peaks biome, with open sky above it.
- Prospector (brick red all over, sheds chips in several glaze colors): two pure Rose parents. The egg hatches within 16 blocks of trail ruins.

### Ultra rare lines (proposal)

Rule (decided 2026-11-05): every ultra rare line is a cross of two rare-line parents of different bloodlines, plus
its own place. Bakeneko is the one exception: a ghost drekki and any other drekki, no place, every time (2026-11-26). The design page shows
every ultra rare line's parents to all except Bakeneko's (a one-off); the place and the look stay behind the password.

Look rule (decided 2026-11-05): rare lines are single-tone, pure colors: body and trim are one color (the trim is the
body's own hue, a touch lighter). Ultra rare lines are twin-tone: a dark or a light body with a vivid trim in a second color. A line's
wing arms (the bones that join the wing) take the body color and the wing's large parts take the trim
(a carnivore's membranes and shanks, a herbivore's feathers), so the two tones show at every diet. The harder line
looks the harder.

The same rules as the rare lines, but the egg takes only one time in sixteen (the Drekki Tonic of Rarity guarantees it) Listed from easiest to find without knowing the recipe to hardest:

- Tome (deep lapis-blue body, vivid enchanting-glint violet trim, violet glint, enchanting glyphs drift up off it): Brew
  and Amethyst parents. The egg hatches within 4 blocks of an enchanting table with all 15 bookshelves.
- Bakeneko (pale white body, charcoal-gray trim like a cat spirit, trails white wisps; a steady 35% see-through, less than
  a ghost's 65%, without the ghost's blue tint): a ghost drekki (risen at its tombstone) and any other drekki, paired.
  Always takes (2026-11-26), no place rule. Legendary trait: Spirit Veil, its rider is invisible while riding.
- Vault (deep burnished-copper body, vivid verdigris-green trim, warm copper glint, sheds tiny copper and gold flecks): Railwright
  and Prospector parents. The egg hatches inside trial chambers.
- Deep (deep navy body, vivid electric-blue trim, slow blue motes drift around it like light in the deep): Drowned and
  Bosun parents. The egg hatches fully submerged on the floor of a deep ocean biome, at y 30 or below.
- Prismarine (deep prismarine-teal body, vivid sea-lantern aqua trim, prismarine-teal glint, sheds prismarine shards): Bosun and Summit parents.
  The egg hatches within 32 blocks of an ocean monument.
- Weeping (near-black crimson body, vivid weeping-vine red trim, sheds red and amber embers): Ruin and Sakura parents. The egg hatches in a crimson
  forest, with crimson nylium under the hatchery. No mobs are needed.
- Basalt (dark basalt-gray body, molten orange trim like lava glowing through cracks, sheds flickering embers): Idol and Pharaoh parents. The egg hatches in
  the basalt deltas biome, with magma blocks under the hatchery.
- Bastion (blackstone-black body, vivid gold trim like the piglin vaults, sheds glinting gold flecks): Ruin and Pharaoh
  parents. The egg hatches inside a bastion remnant.
- Echo (near-black sculk-teal body, glowing sculk-cyan trim, trails teal smoke): Amethyst and Glowberry parents. The egg hatches inside an
  ancient city, where the hatchery may sit at light level 0: the one exception to its light rule.
- Purpur (pale end-stone lilac body, vivid purpur-violet trim, sheen drifts through every hue, glitters pastel confetti): any two rare-line parents of
  different bloodlines (the open cross). The egg hatches within 16 blocks of an End city.
- Glitch (black body, FF06B5 magenta trim, flickers glitch squares and scanlines in red and magenta): Summit and Sakura
  parents. The hatchery sits at x 19, y 83, any z, in any dimension (1983, an easter egg). Both numbers are
  server config values (`glitch_x`, `glitch_y`) that default to 19 and 83, so a server can move the spot.

### Graveyards, wild tombstones and abandoned stables (Shane, 2026-11-28)

- Two world structures share one spawn slot (spacing 36, separation 10 chunks: one roll per 576 x 576 blocks, about 89% of villages' rolls (34); Shane, 2026-11-28: slightly less common than villages; land biomes: forests, taiga, savanna,
  plains, meadow, swamp, cherry grove, snowy plains), half each: the **Drekki Graveyard** and the **Abandoned Drekki
  Stable**. A structure compass (Explorer's Compass) lists just these two names.
- A Drekki Graveyard is one of six layouts (weights 12/4/6/2/3/1): Lone Grave, Drekki Plot (in our rancher fence),
  Old Rancher's Rest (a broken stone ring), each plain or hazardous. A plain one has 1 to 2 drekki tombstones (one
  sure, one either drekki or blank; the Rest a third, blank); a hazardous one 4 stones, 3 to 4 with a drekki,
  and a single pumpkin as its only hint. Every stone stands on soul soil with soul soil in front.
- Every graveyard and stable has one loot chest (Lootr turns it into its own per-player chest as the structure generates):
  its table `rancher_companion:chests/drekki_site` (3 to 6 rancher supplies, 30% one drekki gear piece) plus one whole
  roll of `minecraft:chests/simple_dungeon` (item/SiteLoot), so what other mods add to dungeon chests turns up there too,
  and the drekki tonics at their usual chance (Shane, 2026-11-28).
- A hazardous graveyard and the stable have a short trail of Drekki Footprints, a drekki's old path; a plain graveyard has
  none (Shane, 2026-11-28: with the pumpkin, the hint that a guardian sleeps there).
- A found tombstone fills itself on its first tick, its candle lit or not. Only one with a drekki has a name and dates,
  which is how a player tells them apart (Shane, 2026-11-28): a name from the 1000 pet names, born and died dates (died
  1995 to 2022, lived 25 to 35 years; the screen shows Born and Died). A blank stone holds no drekki. One with a drekki: a base
  bloodline of any color and tier (no rare line), any stage, lit eyes of any astral (two different ones 15% of the time; a
  stable's stray only Solar, Lunar or Deep: never Aero, Underworld or End in the overworld), 3 to 5 traits its eyes can learn,
  weighted by rarity (10/5/2/1; a stable's stray 1 to 3),
  never a breed-only one; old barding (wood to gold, worn) 25%, a hat 15%, a satchel 20% or a saddlebag 15%, all dyed
  in game dye colors main and trim; a lotus planted in front 35%. Never cracked. A blank stone is cracked or whole.
- A wild drekki's record has no owner. The first player to light its candle (blossom in, on soul soil) claims it, and its
  ghost rises then; a player who mines it in survival claims it too (lit or not; Shane, 2026-11-28), and the item keeps
  them as its owner. The rest of the way back is as for a death's tombstone.
- A tombstone's message (a stone without a drekki) takes formatting codes as names do: the same field, Unlocked Typing's
  "§" and "?" buttons beside it, shown styled in the item's tooltip and the Jade hover (Shane, 2026-11-28). The screen
  shows it styled too, with a pencil ("Edit message" on hover); a click on the message or the pencil opens the field with
  its codes, and Enter or a click elsewhere sends it and shows it styled again (0.11.12, Shane, 2026-12-12: a viewer saw
  the codes). Anyone may edit it, as before (a decorative stone has no owner).
- A tombstone that holds a drekki (found or a death's) opens its drekki's info from its dates: they light up on hover with
  "Click to view details", and a click opens the roster's info popup (Shane, 2026-11-28; was an "i" in the title bar), but the
  drekki as it was in life (never its ghost's look; the ritual's ghost is unchanged), its eyes as everywhere (two-eyed
  too), only how many traits it holds (not which), no mood, and a coat the viewer never had as the breeding preview's "?".
- Revived (any tombstone, found or a death's; Shane, 2026-11-28): it follows its reviver ("<name> has been brought back
  and is following you") unless they already have a drekki out; then it waits in their roster under No hatchery
  ("<name> is now available at the hatchery", green, the taming message), to be given a hatchery from any hatchery.
- A pillager patrol or raid leader killed by a player drops such a tombstone 20% of the time (no gear).
- Hazardous: the first dig of a hazardous graveyard's soul soil or a tombstone only stirs it ("Something is
  stirring..." in the chat of players within 48 blocks; Shane, 2026-11-28); the next dig wakes its Graveyard Guardian ("The Graveyard Guardian awakens!", to players within 48 blocks too), a hostile Mature
  Bakeneko (its own entity type, a hostile mob to every mod) with a random diet (bite or fireball), fighting survival
  players and their drekki. It leaves when it has nobody to fight for 10 s and is never saved with its chunk; the next
  dig stirs it again and the one after wakes it. Claiming a stone,
  reviving its drekki or taking its gear never stirs it: only digging does. Slain: 1 to 3 Drekki tonics or potions, 2 to 3 lotus blossoms and 2 to 3 seeds, half the time
  barding of iron to netherite (dyed); that graveyard never wakes another.
- An Abandoned Drekki Stable (broken rancher fence, beams, half a shingle roof, bedding, a hay bale, a bench, cobwebs)
  has one stray drekki, two a fifth of the time: base bloodline, any tier and stage, named from the list, wandering
  within 7 blocks of its trough. Neutral. Fed its diet, it becomes the feeder's: out with them but staying at its old
  stable, which it keeps wandering; its home is No hatchery until they give it one (Return home files it there; then
  Transfer here from a hatchery). The drekki they had out goes home to its own hatchery first.
- Tombstones and troughs turn with a rotated or mirrored structure or schematic.

### Tombstone

Decided 2026-11-20 (the pack has the Corpse mod; this mod does not depend on it):

- Every drekki that dies leaves a Drekki Tombstone where it fell (2026-11-26: always, no ghost roll), holding its worn
  gear: hat, barding, bag (the bag keeps what it holds) and saddle. The spot is the death spot or the nearest free one
  around and above it, on solid ground when it can be; with no free spot the gear drops as before. A death in a liquid
  (water, lava, any) puts it at the liquid's surface, as the Corpse mod's corpses float up (2026-11-26): never left at
  the bottom of a lava lake or the sea. A block takes no lava damage.
- A player mining it gets what it holds and the tombstone itself in their inventory, the rest at their feet, never
  where it stood (2026-11-26).
- Model: a headstone of our own on a plinth, a stepped round top, a creeper face engraved in its front's texture (no extra
  cubes; Shane, 2026-11-26) and a purple candle at its foot. Its item is the same 3D model.
- Right-click opens it in the mod's screen style: "Here lies <name>", its four gear slots and "Died <date>". Anyone may
  take the gear (as the pack's corpses).
- It keeps the drekki's record as it fell: look, life, traits and name, without the worn items. Never shown and never
  sent to clients; a mined tombstone item carries it and gives it back when placed.
- Mining is allowed at any time (2026-11-26): what it holds drops, the item keeps the name, date and record (tooltip and
  Jade show the name and date), and a running day is lost. A tombstone with a record never vanishes; an empty one
  without a record vanishes 30 s (600 ticks) after it is emptied, the Corpse mod's default.
- Automation (Shane, 2026-11-26): the tombstone is an item inventory to pipes, funnels, chutes and hoppers. They may
  push in a Drekki Lotus Blossom (it raises the ghost, as the owner's hand does; the candle still needs lighting) and pull out the
  gear. They never take the blossom out, never add a second one, and an inert tombstone takes none.
- Map marker: with JourneyMap installed, the owner gets a death waypoint where the tombstone stands, JourneyMap's death
  X in magenta ("<name> died"). An owner who is away gets it at the next login.

The way back (Shane, 2026-11-26; replaces Phoenix Heart and the ghost roll):

- Every rebirth function (the ghost, the candle, its day, Reclaim, and so the ghost's pairing) works only while the
  tombstone stands on soul soil; anywhere else it is decoration. With a blossom in and no soul soil the screen says "It
  must stand on soul soil." Soul soil taken away lays the ghost to rest and puts the candle out; put back, the ghost
  rises again.

- A Drekki Lotus Blossom in one of the tombstone's gear slots (one blossom; by hand only its owner, or by automation):
  - the drekki's ghost rises by the tombstone and stays within 3 blocks of it; a hatchery within 24 blocks lists it
    for breeding (see Ghost drekki);
  - the blossom's own 3D model lies small on the plinth's front lip, at an angle (front left; the candle is front right);
  - the screen says "The candle is ready to be lit." under the slots.
- The owner uses flint and steel on the tombstone (Shane, 2026-11-26): the candle lights and one Minecraft day starts
  on the clock (overworld day time, so it runs while the chunk is unloaded). It uses one point of the flint and steel's
  durability and sets no fire. Without a blossom, by another player, or with the candle already lit it does nothing
  (an action bar line says why).
  - the candle at its foot burns with soul fire: a real light source (light 3, a fifth of a torch, decorative or not), with cyan particles;
  - the screen shows the progress bar (no text).
- Taking the blossom out puts the candle out, stops the day and lays the ghost to rest; putting it back raises the
  ghost again, and the candle needs lighting again.
- Its owner can put the candle out with sneak + empty hand: the day stops (the ghost stays while the blossom is in) and
  the ghost's pairing at a hatchery, if any, is cancelled (its tonic back). Lighting it again starts a new day.
- Key hints (haven-create-ui-ux): "Pay Respects" with flint and steel while the candle is unlit; "Put out candle" on
  sneak + empty hand while it burns.
- When the day is done the candle is mostly melted and unlit, and the screen shows "Summon fallen drekki" (owner only; named Reclaim in the code).
  Reclaim uses up the blossom and brings the drekki back alive at its owner's side, travelling with them, at full
  health; the ghost leaves the world, and a harmless lightning bolt (no damage, no fire) strikes the tombstone. It is
  refused while the owner already has a drekki out, and while its ghost is breeding.
- While its ghost is breeding, the blossom stays in the tombstone and Reclaim waits ("Its ghost is breeding. Wait for
  the egg, or cancel at the hatchery."), so no pairing is lost. Mining the tombstone still works: the pairing ends with
  no egg and its tonic drops at the hatchery.
- Resurrection Fatigue (named Soulflame in the code; Shane, 2026-11-26): a reclaimed drekki's mood is two bands lower for one Minecraft day (on the clock), shown as a debuff icon
  next to the mood with a tooltip and the time left.
- The tombstone is then inert: decoration only, no record, no name, no date; it cannot be used for a rebirth again. It is
  cracked (Shane, 2026-11-26): one continuous crack from the top on one side, down the stone's front to the other side,
  across the plinth's top and down its front, and right through to the back. Its candle is whole again: anyone may light
  it with flint and steel (a light source, light 3; no cyan, no day) and put it out with sneak + empty hand. Mined, its
  item places it cracked again.
- Crafted tombstones (Shane, 2026-12-21: "JEI to show craftable version of the drekki tombstone (not active one, just
  crafted) - you can craft it by itself too to swap between cracked or not cracked models"):
  - Recipe (shaped, building): cobbled deepslate in the middle column's top two slots, any candle (`#minecraft:candles`)
    right of the lower one, three cobbled deepslate slabs on the bottom row. It gives one decorative tombstone, whole: no
    record, no name, no date, never usable for a rebirth (the inert state above; a blossom never goes in, by hand or by
    automation, and soul soil changes nothing). A player placed it, so it never vanishes when empty.
  - Crafted alone (one tombstone, nothing else in the grid) it comes out with the other look: whole to cracked, cracked to
    whole. Only the look changes (a decorative message stays). The look is the item's BLOCK_STATE component (`cracked`),
    as a used tombstone's: it places, mines and shows in the hand, the inventory and JEI the same (item model override
    `rancher_companion:other_look`). A tombstone with a record, a name or a date is never an input (no record wiped or
    copied). `item/LookSwapRecipe` (the recipe `look_swap`, one for every decorative block with two looks).
  - The creative tab and JEI list both looks. JEI shows the stone recipe and the swap each way as crafting recipes.
- One-time grace (life tag revision 2): every ghost and Phoenix egg that existed before this change comes back to life.

Drekki Lotus:

- Drekki Lotus Seeds: the wandering trader carries 5 (1 emerald each). They plant only on soul soil.
- The crop grows only in front of a drekki tombstone or behind it, not at its sides (Shane, 2026-11-26).
  Growth runs on the clock, so it grows while unloaded: one day from seed to bloom (three stages). Bone meal does nothing.
- Seeds' tooltip: "A strange, familiar scent." The blossom's: "I could decorate the tombstone with this..."
- A grown crop is a small 3D lotus (pads, a stem, a cup of pointed purple petals). A harvest always gives one seed back,
  and a purple Drekki Lotus Blossom too when it was grown.
  A right-click harvest (RightClickHarvest replants it in place) starts its day again: the clock follows the stage the
  crop shows, so a stage set from outside (a replant, a found tombstone's lotus) is where it grows on from (2026-11-30).
- JEI has an information page for the tombstone, the seeds and the blossom (the tombstone's page also says a crafted
  one is decoration and how to swap its look); Ponder has a collection of
  three scenes on the tombstone: the ghost and the candle, growing the lotus, and the reclaim.

### Ghost drekki

Decided 2026-11-05, revised 2026-11-26:

- A ghost exists only while a Drekki Lotus Blossom burns at its tombstone (see Tombstone). It stays within 3 blocks of
  the tombstone, the roster holds it there, and it goes back to rest when the blossom comes out or the drekki is
  reclaimed.
- It cannot be ridden, fights nothing, uses no abilities and gives no area traits. It wears nothing; nothing hurts it.
  Its screen shows no stance, Stay or Follow buttons and no mood (2026-11-26). It never sleeps, and never walks onto
  its tombstone.
- It keeps its own fur, see-through (65%). It sheds soul-fire particles only while its tombstone's candle burns.
- It has no mood (Shane, 2026-11-26): no mood bubble, no mood line on its screen, and its mood neither rises nor falls.
  In a pairing it adds no mood score: only the living parent's counts. Reclaimed, it has its mood again. It walks on the ground with the normal wander AI
  (no float; Shane, 2026-11-26).
- A ghost pairs only if it died Mature.
- No other way back: the old Weakness and golden apple revive is gone.
- Breeding: a ghost at a tombstone within 24 blocks of a hatchery can pair (see Breeding). A ghost parent always gives a
  Bakeneko child, with Bakeneko's legendary trait, Spirit Veil.

Other ways in, for later: a rare Peculiar Egg from the wandering trader that is already pure; a biome capstone
trait that unlocks a line; a named egg as an easter egg.

## Combat

Stances (decided 2026-11-17), for stage 2 and 3; stage 1 never fights and is never targeted. Set on the drekki
screen; a new stage 2 drekki starts Reactive.

No player hurts a drekki (decided 2026-11-21): not its owner, not another player, by hand, tool, arrow, spell (Ars
Nouveau, Iron's Spells) or a splash of a harmful potion, whatever the server's PvP or a mod's friendly fire setting. Any
damage whose source or direct entity is a player lands for no damage, so its push (knockback) still moves the drekki,
a pup too; it wears no barding, starts no fight and gives no kill credit. A harmful effect a player applies is refused. An owner's area
spells kept hitting her own drekki. Monsters and the rest of the world still hurt it.

Barding of every tier gives Hostile Knockback Immunity (decided 2026-11-21; its own blue line in the tooltip): a
mob's hit does not push a drekki that wears barding. A player's push still moves it.

Safety (decided 2026-11-21): with no rider, lava and falls never hurt a drekki, and lava does not set it on fire. No
Create machine hurts it either: a train running it over, a drill, a saw, crushing wheels, a roller, a fan's fire (every
damage type of Create and its addons, by the `create...` namespace, and of the Create addons named otherwise: Power
Grid's rotors, live wires and overloaded machines, TFMG's blast furnace and acid, Garnished's freezing fans and mulch,
Electro Energetics' wires; Shane, 2026-11-28: no machine, a saw turned up and crushing wheels included). It
keeps out of lava and fire all the same: with no rider it never walks into either, whatever the detour. A catch-up or the whistle lands it on any
spot that is not itself on fire or in lava: lava beside the spot or below it does not rule the spot out. The exception is a drekki lava cannot harm anyway (immune by nature, or under Fire
Resistance from a trait or a potion): it may walk and land there. One knocked into lava floats, to get out. Because a
fall cannot hurt it, it takes drops of up to 24 blocks to reach its owner (the game's mobs stop at 3).

- Aggressive: fights any hostile mob within 10 blocks, and everything Reactive answers. Hostile means the red health
  bar's mobs (Enemy); among them neutral ones (endermen, zombified piglins) only while they are angry. It leaves
  creepers alone, as wolves do. A checked-in drekki stays in its wander area, so it fights what comes into the stable.
- Reactive: fights whatever hits it or its owner, and whatever its owner attacks (the wolf rule).
- Passive: never deals damage in a fight. It still uses its defensive abilities: Rejuvenate, Steel edge, and
  defensive traits (Heal pulse, Arrow guard, Bubble, Phase ward, Thorns).
- Every stance, only hostile mobs (decided 2026-11-22): a mob without a red health bar (a village's guard or iron golem
  that turns on a player who hit a villager, a wolf, a bee) is never fought, even when it hits the drekki or its owner,
  and its hits do the drekki no harm.
- A stay command ends its fights the same way (decided 2026-11-22): the whistle, the Stay button, a spot it is sent to.
- The whistle in a fight (Shane, 2026-11-23: in Aggressive or Reactive it stayed in the fight after a whistle, and
  died). In a fight = it has a target, or a mob within 16 blocks has it as its target.
  - The plain use always means Follow, never Stay. Its fight ends, and it takes no target until 2 seconds after it is
    within 5 blocks of its owner (`DrekkiEntity.callOff`, `calm`).
  - The sneak use (Go here) sends it as always; it takes no target on the whole trip or in the 2-second hold at the
    end. This holds for every Go here trip, in a fight or not.
  - After that its stance applies again.
  - The exception: an attack order (the sneak use on a hostile mob) ends any such truce. It is an order to fight.
- Switching stance (decided 2026-11-22): to Passive, every fight ends at once: no target, it forgets who hit it, and
  mobs angry at it (a guard, a golem, a wolf) calm down toward it. Off Passive it starts fresh: only hits from then on,
  to it or its owner, and its owner's attacks from then on, start a fight.
- No player hurts a drekki (decided 2026-11-22, after an accidental hit snared one and set the player's familiar on
  it): a player's melee hit only pushes it (no hurt flash, no on-hit enchantment or spell, and it is not the player's
  last-hurt mob, which summons and pets attack). Harmful effects from a player, or a player's summon, pet, familiar or
  projectile, are refused, as are sourceless ones while a player's hit or spell lands on it (Ars Nouveau); beneficial
  ones (a healing spell) apply. A mob a player owns never takes a drekki as its target.
- Every stance: players only on a server with PvP on. A ridden drekki picks no fights; its rider steers it. A
  negative trait that forces a fight (Crimson temper) overrides the stance.

Diet picks the position (where it fights from) and the two abilities. Damage is relative to Bite until balancing:

- Raw (physical damage): stays in melee range and closes the distance with Pounce.
  - Bite: melee attack. It reaches as far as the game's melee mobs do (a zombie's rule), and a bite begun in reach
    lands 6 ticks later even if the drekki was knocked back meanwhile (decided 2026-11-21).
  - Pounce: jumping attack from up to 5 blocks away, also usable close up. 2x Bite damage. 15 s cooldown.
- Cooked (magical damage): stays at max range.
  - Elemental ball: ranged, slightly less damage than Bite. A target too close for a ball in flight is hit at once.
  - Elemental breath: a cone up to 4 blocks that hits everything in it, slightly more damage than the ball. 15 s cooldown.
- Seed (physical support): stays in melee range, goes to the player to use Steel edge.
  - Bite: melee attack.
  - Steel edge: +2 attack damage for every player within 10 blocks, for 5 s. 15 s cooldown. The drekki itself does
    not take it.
- Root (magical defense): stays at the ball's max range, goes to the player to use Rejuvenate.
  - Elemental ball: ranged, slightly less damage than Bite.
  - Rejuvenate: heals itself and every player within 10 blocks, and gives very slow regeneration for 5 s. 15 s
    cooldown.
- Abilities as built (0.5.0; numbers are starting values): one 15 s cooldown per drekki, half in its astral home.
  Pounce: a leap at a target within 5 blocks, 8 damage (twice a bite), with the barding's sword enchantments. Elemental
  breath: when its target is within 4 blocks, 4 magic damage to every hostile mob in a cone of about 45 degrees a side.
  Steel edge: when a player within 10 blocks hit or was hit in the last 5 s, +2 attack damage for every player within
  10 blocks, 5 s. Rejuvenate: when it or a player within 10 blocks is missing 4 health or more, heals 4 and gives
  Regeneration I for 5 s to itself and those players. Steel edge and Rejuvenate work in every stance; a ghost has none.
- A Mature attacks a third faster than a Fledgling, bite and ball alike (Shane, 2026-11-23): 3/4 of the wait between
  attacks (a bite every 18 ticks for 24, a ball every 30 for 40; surged 9 and 15).
- It faces its target before a breath or a ball (Shane, 2026-11-24): standing in range it turns its body to the target,
  30 degrees a tick at most, and breathes or throws only within 15 degrees of it; it keeps facing it while it stands,
  so the cone goes where it looks.
- An attack that ends, ends its loop (Shane, 2026-11-24): when the target dies, gets away or is no longer fair, the
  bite or ball loop stops at once (a breath already out too), not at the end of its fixed time, and the drekki is back
  to what it does: the next target if its stance fights, else its owner's side or its post. Under that, a drekki that
  travels faster than a block a second during a bite, ball or breath loop draws the walk or the run, so it never
  slides in a standing pose.
- The Pounce in the world (Shane, 2026-11-23; `look/LeapMath`): a 2-tick crouch, then the drekki itself leaps and
  lands at biting reach of its target (boxes 0.3 apart) 7 ticks later, as the bite lands. The launch speed comes from
  the game's own air physics, so it does not go past. On a live drekki the loop draws no leap of its own (the page's
  loop moves the model 4.2 blocks; drawn on top of the real leap it went twice as far, stood there, and snapped back
  when the loop ended). The loop is over 15 ticks in, and a bite can follow at once.
- Stage 1 has no attacks. Bite and Elemental ball start in stage 2. The cooldown abilities (Pounce, Elemental
  breath, Steel edge, Rejuvenate) only activate in stage 3.
- In its astral home terrain every cooldown is halved.

No trait sets anything on fire: a burning mob lights the player and the ground. Heat damage, knockback and smite
stand in. Traits use vanilla status effects wherever one fits.

Kept with its owner (Shane, 2026-11-23): once a second the server looks at every online owner's follower. One that is
gone, in another level or more than 32 blocks away is brought back (Ranch.keepUp). An owner in the air (flying, gliding,
falling: nothing to stand on within 4 blocks under them) has no spot for it, so it waits as data and is beside them
within a second of the landing. Before this, a catch-up that found no spot left it in a chunk that stopped ticking, and
only the whistle brought it back.

On claimed land (Shane, 2026-11-23): an owner's click on their own drekki and their whistle work on another player's
claim. Claim mods (FTB Chunks, MineColonies) cancel a visitor's clicks on every entity; the mod lets the owner's click
on their own unemployed drekki through again (entity/OwnClicks). Other players stay stopped.

Baseline for every drekki, no trait needed: one-block step like a horse, catch-up teleport when 16 blocks or more
behind, never nearer (decided 2026-11-23; the code had 12, this line said 24), and never while on a Go here, holding after
one or on an attack order (decided 2026-11-20, eased 2026-11-21: only to a spot with room and firm ground that is not itself in lava or fire,
unless fire cannot hurt it, as with Fire Resistance; with no such spot it stays put; it arrives unhurt, with no fall
carried over and no fire; the server then sends it to players as new, not as a move: owners saw no drekki after a
catch-up while other players did, 2026-11-21), comes along to another dimension with its owner (on the game's dimension change, and when the
owner joins another level, which catches portal mods that skip that event, as Immersive Portals in the Haven pack does;
no timer; 2026-11-20. After a level change it appears on a spot its owner stood on there, once they are 2 blocks
past it (decided 2026-11-21: a spot a player walked over is on the right side of the portal, in the open and in their
path; spots picked around the owner landed in the frame, behind it and out of sight). Until then it is kept as data. An
owner who does not walk within 3 seconds gets it by the catch-up rule. The server looks each tick only while an owner
waits. An owned drekki never goes through a portal itself and is never placed in a portal block: it
looks 2 to 3 blocks from its owner, then up to 6, first for a spot the owner can see (a clear line from their eyes), and while the owner still stands in the portal, only on the
owner's side of it: one landed behind the frame, walled off, 2026-11-21. One left on its owner's block, on the portal's surface, was carried
back through by Immersive Portals and stuck in the frame, 2026-11-21), jumps to its owner from any distance after 2 seconds with no way to walk to them, always when a catch-up put it there,
and otherwise when it is 3 blocks or more above or below them (a ledge, a pit, a cave under the floor; one that walked
up to a closed door on their level waits, so the door keeps it out; 2026-11-21), never tramples crops, and from stage 2 its pack picks up what the player cannot carry.

## Breed traits (proposal)

The pattern names below (Hunter, Brawler, Warden, Medic) predate the diet abilities. Hunter and Brawler map to
Raw and Cooked, Warden and Medic to Seed and Root, pending a rewrite.

Pure tier gives one bloodline trait, each with a travel half (with an aura for the player within about 8 blocks
while it follows) and a fight-or-fix half. Breed traits sit in their own slot.

- Moss, Treewalker: foliage never slows it or the player / Heal pulse: after combat, Regeneration I for the player
  and tamed animals nearby.
- Slate, Night stride: Speed at night, Night Vision after dark for both / Phantom ward: phantoms do not swoop near it.
- Rose, High step: two-block ledges without jumping, Jump Boost for the player / Cleave: its attacks hit every
  mob in a short arc.
- Sand, Sure-footed: no slowdown on sand, soul sand or gravel, Speed on open ground for both / Creeper sense: shoves
  creepers away from the player, Resistance against blasts for both.
- Ash, Snowstrider: powder snow, ice, no freezing, for both / Frost bite: its hits apply Slowness II; stray arrows
  give the player no Slowness.
- Clay, Cinder tread: magma and campfires harmless, fast on netherrack, short Fire Resistance when the player
  catches fire / Thorns: attackers take the damage back, no ignition.
- Lavender, Featherfall: no fall damage for either, Slow Falling for the player on drops over three blocks / Ender
  calm: endermen never aggro the player near it.
- Teal, Skimmer: runs on water while sprinting, rider dry, Dolphin's Grace for the player / Arrow guard:
  blocks arrows and tridents aimed at the player when beside them.
- Soot, Darkstalker: hostiles notice it at half range and the player at three-quarters in the dark, faster below
  light level 7 / Night guard: a mob that hits the player in the dark takes triple from its next bite.

Rare lines keep the parent bloodline's trait and add a travel passive plus one ability per diet,
each in a pattern:

- Glowberry, Canopy leap (extra jump for both). Hunter Pounce: leaps on the mob that hit the player from eight
  blocks, knocks it down, marks it Glowing. Medic Thicket: a ring around the player, Regeneration inside, Slowness
  and Weaving outside.
- Drowned, Moonstride (Night stride doubled, night glide, Speed and Night Vision aura after dark). Hunter
  Moonfang: at night Strength II on itself, bites apply Weakness. Medic Lullaby: at night, hostiles within eight
  blocks get Slowness IV and Weakness for a few seconds.
- Basalt, Lavawalker (walks on lava like a strider, both fireproof, Fire Resistance aura, lava within four blocks
  holds the player). Brawler Ember breath: a cone of heat damage, no ignition. Warden Heat shield: attackers that
  hit the player are knocked back and take a burst of heat damage, no ignition.
- Pharaoh, Sunrunner (fast in daylight, dash on command, Speed aura in daylight). Hunter Solar lance: smites
  undead with bonus damage in daylight, no burning. Medic Dawn flare: Blindness on mobs around the player, Instant
  Health for the player.
- Bosun, Deep diver (ridden underwater, Conduit Power aura). Hunter Riptide: lunges through water and drags the
  target under. Warden Bubble: an Absorption shell on the player that eats projectiles.
- Echo, Shade (both unseen below light level 7). Hunter Reprisal: whatever hits the player in the dark takes
  triple from its next bite and gets Darkness. Warden Veil: when the player is hit, Invisibility on them for a few
  seconds.
- Purpur, Prism (both parents' travel traits and auras, Luck for the player). Brawler Splinter: hits fork into three.
  Warden Refract: turns projectiles aimed at the player back at the shooter.
- Bakeneko, Drift (Levitation on command for lift, no fall damage, Slow Falling aura, floats up to meet the player).
  Hunter Haunt: attacks ignore armor and apply Weakness. Warden Phase ward: once a minute, lethal damage to the
  player becomes a burst of Absorption.
- Glitch, Surface clip (runs on water and lava alike, any liquid within four blocks holds the player). Brawler
  Afterimage: two glitch copies that bite for ten seconds. Warden Afterimage: two copies that taunt and burst into
  Nausea and a stun when killed.

## Negative biome traits

**Removed for now (Shane, 2026-11-23): "lets remove all negatives for now".** No drekki gets a negative trait: not its
biome's at lock-in, not a passed one, not the breeding-only roll. The list and rules below are kept as written for a
later decision, and are not to be built. Until then these have nothing to do, and need a decision when negatives come
back or are dropped for good: Naturally Gifted (the free trait that blocks a biome's negative), the Drekki Tonic of Clean Slate
(it only halves negative odds), "a negative is an extra beside the slots", and what Live Wire's text says about
Storm-skittish. The sheet's Negative Trait column is emptied; this section is the record.

Decided 2026-11-04; each biome category's drawback, in the sheet's Negative Trait column. A drekki holds at most
one negative trait; see the inheritance rule under Traits. Breeding clears negatives by chance: a bred child with no
negative gets Naturally Gifted and stays clean for life. A drekki that already holds one never gains its biome's
negative at lock-in.

- Snow & Ice, Burn-prone: takes 50% more fire damage.
- Plains, Claustrophobic: under a roof (no sky above) its attacks deal 20% less damage.
- Dry, Water-logged: after leaving water it cannot jump for 3 s.
- Forest, Fire-fearful: refuses to go within 4 blocks of fire, lava, campfires or lit furnaces.
- Taiga, Winded: after each dash it cannot jump for 2 s. Kept as is (decided 2026-11-05): a drekki that inherits
  it without a dash trait is not affected.
- Jungle, Cold-blooded: in snowy and cold biomes it cannot use its cooldown abilities.
- Wet, Bog-heavy: jumps 20% lower.
- Hills & Mountains, Thin-air lungs: runs out of breath underwater 25% sooner.
- Water & Coast, Salt-dry: in dry biomes its hunger meter drains 25% faster.
- Ocean, Storm-skittish: in thunderstorms each thunderclap or lightning strike throws its rider off.
- Cave, Sun-dazzled: in direct sunlight its attacks miss 15% of the time.
- Nether Forest, Crimson temper: when hurt it rages for 5 s, ignoring its owner and attacking whatever is nearest.
- Nether Barren, Ember-hungry: its hunger meter drains twice as fast in the Overworld and the End.
- End, Blood-thirsty: its natural regeneration is halved.
- End Exploration, Untapped Respiration: after 15 s of flight it must land and rest 10 s.

No negative is a plain slowdown: the user rejected those.

## Sound

A dragon pup: chirps and growls rather than roars, pitched up and lighter at stage 1 and 2 (pitch 1.7, 1.3, 1;
level 0.55, 0.8, 1). The design page and the mod play the same files on the same loop phases, one cell at a time on
the page and muted until asked. Cues marked "rendered" are the page's synthesizer rendered to files; the rest are the
game's own recordings.

- Walk, feed walk: a light step (rendered) each foot plant. Run: a mid step, a huff every other step.
- Dash: mid steps louder in the burst, a whoosh and a short growl at the burst, wind while it lasts.
- Jump: a grunt and an upward whoosh at take-off, one wing beat, a heavy step on landing.
- Fall: faint wind while it drops, a heavy step and a small yelp on landing.
- Glide: steady wind, a soft whoosh on each wing rock, a call every 3.5 s.
- Sleep: a light step as it lies down, a nose sigh, a panda nose exhale on each breath out, a snore every third.
- Feed: a sniff at the trough, the game's eating in time with the jaw, then softer chews. No swallow.
- Bite: the fox bite (bites 1 and 3) timed so the jaws meet as ours shut, and a trident pierce on the impact.
- Pounce: a leap whoosh, a wing beat and a push-off step, soft feet on landing, the bite and a pierce as the jaws hit.
- Elemental ball: the ghast fireball and fire ignite with a short breath burst on the spit; the explosion (cut to 1 s)
  with a long breath burst on impact.
- Elemental breath: an inhale, a growl, then a looping hiss with a low rumble that fades out.
- Steel edge: a heavy stomp with a shield block, iron armor going on and an amethyst chime, then waves of a chime and
  a chainmail rattle while the buff lasts.
- Rejuvenate: azalea leaves and bone meal with a high chime, then waves of two low chimes over softer leaves.

The game's sound engine cannot filter, plays pitch only from 0.5 to 2 and volume only up to 1. What the page needs
past that is baked into the mod's files (and the page plays the same files): the bite per stage at its speed and tone
(the bigger stages slower, duller and fuller), the chime two octaves up for high notes, the fire sounds an octave up.
The page caps each sound at the game's full volume and fires cues on 20 ticks a second, as the game does. Only the
game's distance falloff is not on the page.

## Extensibility

Decided 2026-11-05:

- Biome categories are biome tags, one per category (for example `rancher_companion:teaches/ocean`). The mod ships
  tags for every vanilla biome and may include common tags (`c:is_ocean`), so a datapack or mod adds a modded biome
  by adding it to a tag.
- Other developers must be able to code their own activity traits, affinities, biome traits (positive and
  negative) and rare line colors, through NeoForge custom registries and events:
  - Registries: `rancher_companion:trait` (activity, biome positive and negative, breed traits),
    `rancher_companion:affinity` and `rancher_companion:rare_line` (colors, sheen, particles, parents). A mod
    registers its own entries with a `DeferredRegister`, the NeoForge way.
  - Our own content registers through the same registries, so the API stays complete.
  - Activity triggers: a small public API, for example `DrekkiApi.progress(player, trait, amount)`, counts an
    activity for the player's checked-out drekki and applies the learning rules (checkout, range, mood, chance).
  - Events on the NeoForge bus so mods can react: trait learned, affinity lock-in, egg hatched.
  - The API lives in its own package so other mods can compile against it.

## Open questions

- Trader hats: the mod adds one offer (a random one of the six hats, one use, 12 emeralds) to the wandering trader's
  generic pool, so not every trader has one. The rule above wants one per trader: move it to the egg's way of adding
  its offer once that trade is built.
- Barding: first pass on the design page (Model tab, Barding): a breastplate with shoulder plates, two bands per
  neck segment with a throat plate, and a face and brow plate; each tier a plate color with a darker rim (wood,
  leather brown, stone, iron, gold, diamond, netherite). Review the shapes, then port them to the rig.
  Enchanted barding shows the enchantment glint (a violet shimmer across the plates; the page's Enchanted toggle):
  in the game it is the game's own glint, drawn on a plates-only copy of the model (built in 0.5.0).
- Barding enchantments (Shane, 2026-11-23: "all the same enchants as normal chest armor for players and swords for
  players", the rest by Claude's judgement; built in 0.5.0). Barding takes them at an enchanting table and on an
  anvil (the item tags `enchantable/chest_armor`, `sword` and the tags those enchantments ask for; enchantability by
  material: wood, leather and netherite 15, stone 5, iron 9, gold 25, diamond 10). A drekki does not wear barding in
  one of the game's equipment slots and barding soaks a hit into its durability, so each effect is the mod's own
  (`item/BardingEnchants`), kept to the game's numbers:
  - Protection: 4% a level off the durability a hit costs. Fire, Blast and Projectile Protection: 8% a level, for
    their kind of damage. Together 80% at most; a hit always costs at least 1.
  - Thorns: 15% a level that a mob's melee hit costs it 1 to 4 health and the barding 2 more durability. It adds to
    Barbed Coat.
  - Unbreaking: the game's own rule, as on armor.
  - Mending: experience its owner picks up within 10 blocks of it repairs the barding first, 2 durability a point;
    the owner gets what is left of the orb.
  - Curse of Binding: once on, it comes off only by breaking (a player in creative can take it off). Curse of
    Vanishing: it is gone with the drekki, not left in the tombstone.
  - Sharpness (+0.5 a level, +0.5), Smite and Bane of Arthropods (+2.5 a level against their kind): on every attack
    that deals damage, which today is the bite and the Elemental ball. Fire Aspect (4 s a level) and Looting (a
    kill's loot counts the level): both attacks too. Knockback (0.5 a level) and Sweeping Edge (the mobs within 1.5
    blocks of the target take level / (level + 1) of the hit): the bite only.
  - The pounce (the Mature's lunge) has an animation and deals no damage yet; when it does, it goes through the same
    strike (`BardingEnchants.strike`) and gets the same enchantments.
  - An enchantment from another mod that fits a chestplate or a sword can be put on barding and does nothing there.
  - Unbreaking and the protections make barding last longer, so Point Break (the blast when it breaks) comes less often.
- Effect numbers for every trait and ability.
- Two-eyed drekki: one color per eye on the design page (built in the mod 2026-11-26).
- Railwright, Idol, Ruin, Sakura, Brew, Summit, Prospector, Prismarine, Vault, Tome, Deep and Bastion: their travel passives and
  abilities (see Breed traits).
- Ghost drekki: port the design page's ghost look (65% see-through, pale-blue tint, bob, soul fire) to the mod.
  Bakeneko is a steady 35% see-through, without the tint; its rider and barding stay solid.

## Teaser release (0.2.0)

- Ships: every block with its recipe, the trough's food and dye behavior, the dyeable blocks, and the wandering
  trader's egg (6 eggs, one per trader visit). The hatchery is inert.
- The hats, barding, carriers and tonics stay registered (they show in the creative tab), but nothing makes them: their
  recipe files carry `"neoforge:conditions": [{"type": "neoforge:false"}]`, and the trader hat offer
  (`ItemHooks.addTraderHats`) is not registered. Remove the condition and restore the listener to bring them back.

## Pup release (0.3.0, decided 2026-11-17)

Hatch a first egg, keep the pup, carry it, name it, pet it. Growth and learning stay off: every drekki is stage 1.

- Hatching: the egg goes into the hatchery by right-clicking the hatchery with it. Incubation shows no progress in a
  screen; the egg item's tooltip says where it is (also on hover in the hatchery): up to 1 day "The egg is warm.", up
  to 2 days "The egg is making noises.", up to 3 days "The egg is really active!", after 3 days "The egg is ready to
  hatch!". A hatch places the pup in the world at once (Placement rule) and adds it to the owner's roster.
- Names: a hatchling has no name. Messages say "Your drekki"; the roster shows its bloodline. A name tag names it,
  in an anvil or with the pack's quick rename (ctrl + right-click).
- Creative eggs: "Creative Egg (Day 1..4)" stacks, the egg at that point of incubation, in the creative tab and JEI
  only (no recipe), for testing.
- Release: on the hatchery screen, a selected drekki can be released to the wild after a confirm step that names it.
  It poofs on the spot (smoke, no walk off) and drops its hat; its record is deleted from the roster.
- Small carrier only (the large one keeps `neoforge:false`). A drekki in a carrier does nothing and learns nothing.
  Out of the carrier, a checked-out pup follows its owner and teleports when too far.
- Stage 1 never attacks and mobs never target it. It takes no damage at all (players, mobs, explosions, falls, lava,
  fire, cactus, drowning), so it needs no healing; only the void and /kill reach it (decided 2026-11-18). A pup hurt
  before 0.3.2 heals to full.
- Drekki screen (0.3.x, built for review): its owner right-clicks it with an empty hand or any item that has no use of its own on a drekki (a weapon, a block, food; not a carrier, hat, name tag, lead or spawn egg). The hat slot (its hat: in
  puts it on, out takes it off; a dim straw hat when empty, no label), the model, the name with the stage beside it, then
  health hearts, bloodline, astral ("Astral: Dormant"), diet, the player's inventory below;
  pixel style like the hatchery and trough screens. A hat in hand still goes on with a click.
- Petting: sneak + right-click with an empty hand (the arm swings, as on any use). Since 2026-12-06 only its owner
  and players granted Care (Permissions). The drekki is in `#c:capturing_not_supported`, so Carry On (whose
  default blacklist reads that tag) and other capture mods leave it alone: the roster keeps it, nothing else carries it. A happy sound, hearts, a short lean-in. From 0.4.0 it gives Recently pet (see Mood).
- Screens (hatchery, trough): pixel art in the mod's palette after Create's own screens (frogport, stock link), not
  the leather look. The trough gets an inventory screen; the drekki has no hunger meter yet.
- Hats: no recipes; every wandering trader offers 2 different random hats (of all 15), 3 of each. Barding has its
  recipes back and takes dyes (vanilla's armor dye, fan dyeing and bleach). Tooltips name the kind under the item's
  name: Drekki Hat, Drekki Barding, Drekki Carrier, Drekki Tonic, Drekki Egg.
- JEI (optional): every barding tier with each dye shows as a crafting recipe (display only; real dyeing mixes).
- Ponder (optional, comes with Create): build guides. Hatchery: a stable (the roof rule, light, the egg, the hatch,
  the wander area: anchors, chaining, fences, 20 per hatchery). Trough: a line of 10 and the 11th apart, the four
  diets, and feeding (open side for stages 1 and 2, the top for stage 3, one drekki per trough at a time). Feeding
  itself comes with hunger, after this release; the guide shows the rules it will follow.

## Growth release (0.4.0, decided 2026-11-18)

Pups grow, eat, feel and learn; growth stops at stage 2 (Fledgling) until a later release.

- Growth: travel time counts (out of the carrier, checked out); 6 days per stage (was 7 until 2026-11-20), server config. Existing drekki
  start at 0, no head start. A stage 2 drekki does not grow further yet. Stage-up: a chat line to the owner ("Your
  drekki is now a Fledgling") and a particle burst.
- Astral: locks 50% through stage 1 (see Astral affinity). A chat line to the owner names it (hover for what it
  does), with a burst of its color and the amethyst chime.
- Diet: counted from every meal in stage 1, locked at stage 2 with its look.
- Hunger, troughs and mood: as in their sections. Jade (optional, `compat/jade`): a row of shanks under the hearts.
- Biome: stage 2 counts time per biome category from now on; the lock-in and its traits come later.
- Every biome counts (decided 2026-11-18): each category is a biome tag (`rancher_companion:teaches/<category>`, a
  datapack can move biomes). Modded biomes go to the category they look like (Haven's mods: Biomes O' Plenty, Ars
  Nouveau and Elemental, Climate Rivers, Create Abyss go by their look; Cave takes BOP's grottoes and nests, Ars
  Elemental's vexing caves and the abyss). Space by look, to revisit with mod support: Mars to Dry, Glacio to Snow &
  Ice, Venus and Mercury to Nether Barren, the Moon, orbit and open space to End Exploration. A biome in no tag falls
  back on its `c:` tags (snowy, desert, forest...), then on Plains (the rule for any biome nothing names), so no
  time is lost.
- Astral off the three vanilla dimensions (decided 2026-11-18): by look too, as dimension tags
  (`rancher_companion:astral/<name>`): Mars, Venus and Mercury Underworld, the Moon Lunar, Glacio Aero, orbit and
  space End; any other dimension uses the Overworld's height and day rules.
- Traits: a drekki learns at every stage, up to its stage cap: 3 as a pup, 6 as a Fledgling (decided 2026-11-18). A trait that needs riding or a
  later stage is learned now and works once that exists; its tooltip says so. Frost Strider: the drekki walks on
  powder snow too.
- Stage 2 (Fledgling): the large carrier's recipe, a 9-slot pack, the three stances (see Combat) with its diet's
  basic attack: Bite 4 damage, Elemental ball 3 (starting numbers, to tune). It takes damage.
- Death (stage 2 on): a red chat line to the owner and a tombstone where it fell (see Tombstone). No ghost roll and no
  Phoenix Heart since 2026-11-26.
- Ponder: the trough scenes show the spots (front, back, ends), owner-only troughs and diet planning (keep diets
  apart to steer a hatchling).
- Drekki screen (as built): the name over two tabs, Details and Traits (the name only since 2026-11-20: no stage, no ghost tag). Details: hearts (ten to a row), ten
  food shanks, bloodline, astral, diet, and the mood band in its color (hover: band name, effect, reasons; no number), then the buff
  icons, Recently pet (effect, gold Duration and red "Ends in" lines, as a trait's cooldown) and Kinship (kin and bonus). Traits: one line per slot of its stage, learned ones
  in green with their effect on hover, the offer in gold with a check and a cross, free ones dim; no learning progress. From stage 2 the three stance buttons sit
  at the foot of the info well (icons from the design page, tooltip each). The
  top is 220 wide so trait names fit Minecraft's font on one line; the pack and the inventory keep vanilla's 176, centered, and the pack row (9) over the inventory.
  A ghost's stage reads "Fledgling, ghost".
- Hand feeding: its owner right-clicks it with food it eats while it has room for it or is hurt; otherwise the screen opens.
  At a job too (2026-12-04): a plain click with food it eats now feeds it; any other plain click stays its job's.
  Petting with sneak + empty hand also starts Recently pet.
- Undertow reaches 10 blocks across at any depth (fixed 2026-11-18): a drekki stays at the surface while its owner
  dives, so a 10-block reach in all directions missed a dive deeper than about 10 blocks below it. It starts at the
  player's first drowning damage, not at 2 air bubbles (decided 2026-11-18: it gives Water Breathing, so it waits
  until the player is actually drowning).
- Cloud Stompers counts a slime landing from the player's tick too, once per landing: some pack mods take over slime
  landings and the game's fall event never fires (seen in the Haven pack).
- Traits help their owner only (decided 2026-11-18), within 10 blocks; Night Watch and Creature Comforts act on the
  drekki's surroundings (phantom spawns, villagers near it) and work for everyone there. The Fallen Emperor was
  owner-only already.
- Cooldowns are each trait's own number, halved in its astral home terrain (the astral tooltip's promise, now done).
  Tooltips show them as a gold line in real-world time ("Cooldown: 2h 20m" for Patchwork's 7 game days); a trait that
  is recharging shows dimmer with a small gold hourglass on the traits tab, and a red "Ready in 1m 12s" line.
- Trait and astral tooltips are one builder (trait/Tips) for the screen and chat; in chat the client draws them as the
  screen does (title, then wrapped to at most 4 rows). The details tab shows the astral name in its eye color with the
  same tooltip as the chat message when it settles.
- Food (fixed 2026-11-18): the shank bar rounds up to half a shank, so an empty shank shows exactly when it eats at a
  trough (a whole shank missing). Hand feeding works whenever the bar is not full (half a shank or more missing) or the drekki is hurt. Food it will not take says why on the
  action bar ("Not hungry", "Eats Seed food only") instead of opening the screen. Food of another diet is always "Eats
  ... food only", full or not (final pass review, finding 6: a full, hurt pup with a pick heard "Not hungry").
- Patchwork is learned when an item wears through (its durability runs out), not when the last item of a stack is
  used up (fixed 2026-11-18: the game's item-destroyed event fires for both).
- Tooltips on the mod's screens use the game's text size: a title line, then each line wrapped at the narrowest width
  from 170 px that keeps it to 4 rows (wider only when needed). Nothing is shortened.
- Ponder's stable scene is the design page's decor booth (Blocks tab), open toward the viewer, the hatchery in a back
  corner; each anchor's 3-block square is drawn on its own, so the area shows as their union.
- Hearty is learned by a Fledgling (a pup is never hurt): 5 heals from outside the mod while hurt, 30 s apart.
- Performance: trait hooks look only at the live drekki holding that trait (an index rebuilt when one joins, leaves or
  changes); kin are counted per hatchery as records change; the learner is found by its roster id.
- Tests: a smoke test of every learnable trait (its learning trigger and, where it works now, its effect), and
  screenshots of each changed screen, tooltip and Ponder scene.

## Permissions, trough links and the Drekki Stable (Shane, decided 2026-12-06)

Three parts, built in this order. Nothing here may make MineColonies a requirement: the plain hatchery stays complete.

### Part 1: hatchery permissions (no MineColonies needed)

- One question everywhere: "may this player do this action on this hatchery / this drekki?". A drekki follows the rules
  of its home hatchery. A drekki's owner always has every right over it.
- Grants are per player, no roles. The owner adds a player, picks a scope and ticks action groups. Grants are stored
  per owner (not on one block); a hatchery reads the grants that apply to it.
- Scopes: **All my hatcheries**, **This hatchery**, **No hatchery** (the owner's drekki with no home; example: "my
  partner, No hatchery, Manage" lets them check those drekki in to a hatchery of mine).
- Action groups, all grantable:
  - Care: open the trough, add food and take it out (0.11.2), hand feed, heal. Petting needs no group: anyone may pet
    any drekki (Shane, 2026-12-07; see "Anyone may pet").
  - Handle: command (sit, follow, stay), ride, change gear (bag, barding, hat), rename.
  - Manage: check in, transfer between hatcheries, set or cancel the mentor, hatch an egg, take eggs; since 0.11.2
    also lend a drekki and open its bag.
  - Breed: pick and start a breeding pair.
- Owner only, never granted, in every mode: check out, call a checked-out drekki back to its hatchery, release, edit
  permissions. (Theft rule: nothing a grant allows may move a drekki out of its owner's hatcheries.)
- Window (in the hatchery UI, existing design tokens and components): a list of players with a scope each and a tick
  per action group; an All and a None control per player row and per action column.
- At a Drekki Stable (part 2) the colony's ranks answer the same question in place of our grants (one list per
  building, never two). If MineColonies' action list cannot take new actions: Owner and Officer get all four groups,
  Friend gets Care, others nothing; the hut window shows that mapping.

### Part 1b: trough links

- Each trough links to one hatchery of its owner. A linked trough feeds that hatchery's drekki and follows that
  hatchery's grants (Care lets a player open and fill it).
- Default: the owner's nearest hatchery when the trough is placed.
- Override, as Create's stock links: with a trough item in hand, right-click a hatchery to tune the item to it. A tuned
  trough item glows (glint) in hand and inventory and links to that hatchery where it is placed. Crafting the trough
  alone clears the tuning. This is the only linking gesture: no other item, no click on a placed trough. To change a
  placed trough's link: break it, tune it, place it again.
- On placement the placing player gets a chat line "Trough linked to <hatchery name>"; the trough window shows the
  hatchery's name (or "Not linked").
- Existing troughs link to their owner's nearest hatchery when their chunk first loads after the update. No patch note
  warning needed (no player has more than one hatchery).
- A trough with no hatchery of its owner to link to stays unlinked, feeds its owner's drekki as before, and links when
  a hatchery exists. A checked-out drekki may eat at any trough of its owner.
- A broken trough's food drops as normal items, no special rule.
- Ponder: the trough scenes show the nearest-hatchery rule and the tuning gesture.

### Parts 1 and 1b as built (2026-12-06)

Where the decision above was silent, the build chose the simplest rule:

- One grant per player per owner (one row, one scope). This hatchery is the hatchery the scope was set at; another
  hatchery's window shows it as "Only <name>". A new player starts at This hatchery with nothing ticked. A player left
  with nothing ticked leaves the list the next time the owner opens a hatchery (None does not remove the row at once).
- Add player takes a name: a player online, or one the server's profile cache knows (has joined before).
- The permissions window opens from a button beside the picker, the owner's screen only; granted players do not see it.
- A granted player opens a hatchery's screen when they hold any group at that hatchery or at No hatchery; otherwise
  "This hatchery belongs to <owner>" as before. The picker lists only the places their grants cover.
- Group details: Breed also covers Cancel; Manage covers putting an egg in the nest, Hatch, the nest slot, the mentor
  and its settings, Transfer here (check in from No hatchery or another hatchery of the owner); Handle covers the drekki
  screen (gear slots, bag, stance, Stay and Follow), hats, riding and names (row pencil, name tag); Care covers hand
  feeding (which also heals); petting needs no group (2026-12-07). Stay and Follow from a granted player act on the owner's state (it stays where it
  is, or follows its owner), and the line goes to the owner.
- Owner only, beyond the four never-granted actions, as before: renaming a hatchery, carriers, the Potion of Horizons,
  answering a trait offer, hiring for a colony job, the whistle, tombstones. Return home on the drekki screen is a call
  back: owner only. Recall of an employed drekki is a call back: owner only.
- Trough links: tuning works only on a hatchery of the player's own; a trough links to the nearest hatchery of its owner
  in the same dimension; a tuned item whose hatchery is gone or not the placer's falls back to the nearest. The chat line
  comes only when a link is made. An unlinked trough follows No hatchery's grants. An unlinked trough looks for a
  hatchery when it loads and every 5 seconds; a link to a hatchery that is gone is dropped and redone the same way. Dye
  recipes also clear tuning (their result is a fresh item). A tuned item's tooltip names its hatchery.
- Review fixes (2026-12-06, decided by Claude for Shane): a bag's contents are its owner's only (the bag window, the
  Sophisticated backpack and the open-bag key); a guest with Handle may put a bag on and take one off only while it is
  empty, and the drekki screen says "Only <owner> can open its bag". Taking food out of a trough is its owner's (Care
  opens it and adds food). A cancelled breeding's tonic goes to the hatchery's owner (now, or at their next login),
  never to the granted player who cancelled. Trough lines join only troughs of the same owner and the same hatchery
  link. A lead goes on a drekki only from its owner, or from a player with Handle while it is out. A drekki away with
  no base hatchery is owner only (no scope covers it). On claimed land (FTB Chunks, MineColonies) a click on a drekki,
  hatchery or trough goes through when our own answer allows it, in every permission mode. Add player looks a name up
  off the server thread and accepts only a player who has joined this world.
- Network: grants travel in optional packets (GrantSync, GrantEdit); the trough window's hatchery line is read only when
  the server sends it. This does NOT make the release join-compatible with 0.9.7: the new data component type
  (`trough_tune`) and recipe serializer (`trough_untune`) are synced registry entries, so a 0.9.7 game cannot join a
  server with Parts 1 and 1b, nor the other way round (Part 1 review). Say so before shipping, as the Release notes in
  CLAUDE.md ask.

### Part 2: the Drekki Stable (MineColonies building, levels 1 to 5)

- A MineColonies hut with a rancher job. It gives the colony a hatchery and trough inside the building, handled by
  the colony. Players use that hatchery as any other (check in drekki from other hatcheries and so on).
- Code lives in this mod, isolated in `compat/minecolonies`, loaded only with MineColonies present.
- Unlock: no research. The hut block's recipe needs a drekki item (a hatchery), so the player already ranches drekki.
- Blueprints: one Haven style of our own, 5 levels, built from this mod's building blocks (reference: Shane's own
  hatchery on Haven). The hatchery and the trough stand at the same position in all 5 levels, and the stable's state
  (drekki list, eggs, stock) is also stored on the colony building, so an upgrade can never lose it.
- The rancher does chores only: fills the trough, collects eggs, tends hatchlings, heals. The player picks every
  breeding pair.
- The rancher fills the mentor role for the stable's hatchery (no drekki is locked as mentor). The mentor settings
  (who is raised) stay as they are. Since 0.11.2 the hatchery screen's mentor panel names the rancher colonist.
- Food: the rancher requests food through the colony's request system (warehouse, couriers). It asks first for the
  foods in the trough now (or the last foods the trough held when it is empty). When the colony does not have those it
  takes any other food of the matching diet. A trough that never held food has no filter: any food of each needed
  diet. The request stays open for the player only when the colony has no food of that diet at all.
- Capacity: the same limit as a hatchery, at every level.
- Space: the stable's drekki wander as at any hatchery (50 blocks, footprints and anchors unchanged) but never leave
  the colony's border. An employed drekki follows its job's own travel rules (guard patrol points, courier routes).
- Guard and courier jobs stay, but only for drekki that live at a Drekki Stable of that colony. Job slots per stable:
  2 at level 1, plus 1 per level (2, 3, 4, 5, 6). Drekki employed before the update keep their jobs until the player
  moves them.
- Raids: only guard drekki fight. All other stable drekki go home to the stable when a raid starts; raiders ignore
  them.
- Removal (deconstruct, move, colony deleted, block destroyed): the drekki go to No hatchery (as Carry On), their
  colony jobs end, eggs and food drop as items. The stable's hatchery alone leaving its spot (carried away with Carry
  On, broken; 2026-12-07) does the same at once for its drekki and jobs; the stable has no hatchery until one is back on
  its spot (it claims an unowned or colony-owned one there, as after a build), and the Stable tab shows "No hatchery".
  The stable's colony tick checks its spot as a second net.

### Part 3: extras

- From level 3 (level 1 since 0.10.1) the rancher repairs worn barding and requests the repair material (the barding tier's own) from the
  colony.
- Colonists pet drekki from time to time: a citizen near a drekki stops and pets it, visibly (the drekki's pet
  animation). The drekki gets its "Recently pet" buff and the citizen gets a happiness bonus.
- Follow-on: the hut's window (BlockUI, MineColonies' own look), key hints (minecraft-create-ui-remix), a Codex entry.

### Additions and resolved details (2026-12-06, after the first decisions)

Shane's later requests:
- **Color:** the player picks a color for a built stable (the hut's Settings tab). It recolors the building's tufted
  leather, hatchery and trough, and survives upgrades.
- **Crafters:** the Blacksmith hut can make drekki barding; the Fletcher hut can make satchels and saddlebags.
  (MineColonies' Blacksmith refuses recipes with leather: leather barding goes to the Fletcher.)
- **Rancher equips:** as the colony arms its guards, the rancher requests barding for the stable's guard drekki and a
  bag for its courier drekki and puts them on. It fills only an EMPTY gear slot, never removes or replaces gear a
  player put on, and equips only drekki that hold a colony job.
- **Combat balance:** investigation only (guard drekki per stage and barding tier against colony guards per tower
  level). No combat number changes and no colony-only modifier in this work; a report for a later polish round.
  (The numbers changed in 0.10.1: "Combat balance as built".)

Details decided by Claude while Shane was away (for Shane to confirm):
- Hiring stays at the tower or warehouse hut as today. The drekki's home hatchery must be a Drekki Stable of that
  colony; the stable's job slots (2 to 6 by level) replace the old colony limit (1 per 5 buildings). The per-hut limit
  stays. Drekki employed before the update keep their jobs.
- A stable's trough feeds every drekki checked in at that stable, whatever its owner.
- Colony ranks: Owner and Officer (any manager rank) get all four groups, Friend gets Care, every other rank nothing.
  (Narrowed by the Part 2 review, finding 6, see "Part 2 review fixes": managers get Care on any drekki and Manage of
  the hatchery only.)
  Owner-only actions stay with the drekki's own owner.
- In a raid, employed drekki (guards, couriers) follow their job; only unemployed stable drekki go home.
- "Command" in the Handle group means the real commands, Stay and Follow.
- The colonist happiness bonus is kept across restarts and shown in the citizen window (a small mixin on
  MineColonies' happiness read), since Shane asked for it to be visible.
- A moved or picked-up hut leaves no working hatchery behind: its hatchery and trough go to the Removal rule.

### Combat balance as built (0.10.1, Shane 2026-12-07)

From the investigation (`stable-shots/reports/combat-balance.md`); everywhere, no colony-only modifier.

- **Bonus by barding** (`item/Barding`, one table; none bare or after the barding breaks; blue tooltip lines at the
  bottom, "+N Bite and Pounce damage", "+N Ball and Breath damage"; wood shows neither. Since 0.11.11 the barding in a
  drekki's own barding slot shows only its family's line: Raw and Seed the bite line, Cooked and Root the ball line;
  an inventory, chest, tombstone, JEI or the creative tab shows both):

  | Barding | none | wood | leather | stone | iron | gold | diamond | netherite |
  |---|---|---|---|---|---|---|---|---|
  | Bite (base 4) | 4 | 4 | 5 | 6 | 8 | 9 | 10 | 11 |
  | Elemental ball (base 3 magic) | 3 | 3 | 4 | 4.5 | 5 | 5.5 | 6 | 6.5 |
  | Bites to kill a zombie (20 health, 2 armor) | 6 | 6 | 5 | 4 | 3 | 3 | 3 (2 with Sharpness I) | 2 |

  The bite bonus is added in `BardingEnchants.strike` (every bite; the Pounce, twice the base bite, gets it once); the
  ball's in `ElementalBall`. The breath is sized from the ball (`Abilities.breathTick`), so it grows with the ball bonus. A Mature bites 20/18 a second: diamond
  11.1 and netherite 12.2 damage a second, under a player's diamond (11.2) and netherite (12.8) sword.
- **Wear:** 5 durability per 8 damage absorbed in 0.10.1 (1 per 1 before); since 0.11.0 1 per 4 of the absorbed share
  ("Barding as armor"), times the Fledgling's wearScale; the fraction rounds at random; Thorns' 2 on top; never more
  than breaks it. Max durability unchanged.
- **Stable ladder:** level 1 leather, 2 stone, 3 iron, 4 diamond, 5 netherite (gold left it; the Blacksmith makes
  netherite barding from its level 4: diamond barding, a netherite ingot, 7 diamonds and netherrack, the template
  given back). The rancher repairs from level 1. An open gear request for an item no employed drekki wants any more
  (a gold barding asked before the change) is cancelled.
- **Ranged footwork** (Cooked, Root; `combat/RangedMoves`): in to 12 blocks, throws from 14. A target under 5 blocks:
  it backs off to a spot about 11 from it, until past 9, only by a walk that drops at most one block and crosses no
  liquid, fire or other harm, with the target in sight from it, inside its area (its pen when checked in; a pet within 14 of its leader; a colony guard
  within its hut's patrol range on its colony's land); never on Stay or ridden (a ridden drekki does not fight). No
  such spot: it holds and keeps attacking. A Cooked Mature with its breath ready dashes in from 8 blocks, breathes and
  stands until the breath lands, then backs off; not under 30% health or on Stay; given up after 3 s until the next
  cooldown, or at once when a moving target leaves no safe way in (`RangedMoves.DASH` switches the dash off). A
  search that finds nothing waits (a dash 1 s, a back-off 2 s). Its ball passes through anything it may not fight (its
  owner's other drekki and pets, villagers), as a colony guard's always did.

### Drekki stats (Shane, 2026-12-08; 0.11.0)

- Four stats (Shane, 2026-12-08; Spirit was a fifth the same day, removed), each a rank D, C, B, A, S: **Power** (bite,
  Pounce, Elemental ball and breath damage), **Speed** (walking, ridden and gliding speed), **Toughness** (max health),
  **Stamina** (how slowly it gets hungry, and every ability cooldown: Pounce, breath, Steel edge, Rejuvenate).
- Rank effect: D -10%, C -5%, B 0 (a drekki before 0.11.0), A +5%, S +10%. For cooldown and hunger "better" is shorter
  and slower by that share. Jobs have no work pace of their own (a courier's walk is Speed).
- Speed is pace in blocks a second (Shane, 2026-12-08). A mob's pace grows with the square of its speed value
  (`Mob.setSpeed` is also its forward input; measured 43.2 x s^2 blocks a second on flat ground), so the attribute takes
  the square root of the share (`Vitals.speedRank`): off duty 2.43 / 2.70 / 2.97 b/s at D / B / S (it was 2.19 / 2.70 /
  3.27, the share squared). Ridden and gliding speed read the rank once in `getRiddenSpeed`, linear (the rider's input
  is not the speed value). `test/PaceTests` measures every case on a lane.
- Colony pace (Shane, 2026-12-08): a drekki on a colony job walks at a NEW colonist's pace times its Speed share,
  Fledgling and Mature alike (`ColonyRules.COURIER_PACE` 0.33, `GUARD_PACE` 0.30, the sources in the comment; a
  modifier on the total while `job()` is a colony role, gone at once off duty). No run when far (the old x1.3 past 24
  blocks is gone for colony walks). A colonist veteran courier (skill 50) walks about 8.5 b/s; research and path blocks
  speed colonists further.

  | b/s at D / B / S | Before | After |
  |---|---|---|
  | Courier, short legs | 2.19 / 2.70 / 3.27 | 4.23 / 4.70 / 5.17 |
  | Courier, past 24 blocks | 3.70 / 4.56 / 5.52 | 4.23 / 4.70 / 5.17 |
  | Guard patrol and post | 2.19 / 2.70 / 3.27 | 3.50 / 3.89 / 4.27 |
  | Guard chase (x1.2) | 3.15 / 3.89 / 4.70 | 5.04 / 5.60 / 6.16 |
  | Guard dash (x1.25) | 3.42 / 4.22 / 5.11 | 5.47 / 6.07 / 6.68 |

  Combat keeps its factors on the on-duty base (chase 1.2, ranged stand 1.1, dash and back-off 1.25).
- Every walking-speed change is a share of pace (review, 2026-12-08): Miserable 0.75 (the root of 0.75 on the total;
  was a 44% slower walk), Open Road on a mob ally 1.10 (the root of 1.1; was +21%), on a player +10% on the attribute
  (a player's pace is linear in it: its input is its keys). Downstream's swim speed is linear for players and mobs
  alike (NeoForge's SWIM_SPEED scales the swim stroke), so +25% stays. No stage, tonic or job state changes the
  attribute otherwise. `PaceTests` measures Miserable and Open Road on a lane.
- Everywhere a drekki's details show (Shane, 2026-12-08): the drekki screen (its owner, a borrower, any viewer read
  only), the roster's "i" popup and a tombstone's popup (the same view drop-down, Details / Traits / Stats, read only,
  their own remembered pick; the shared coat line with rare blood's star, the Stats view with its hovers), the colony
  rows (the four letters and the star, `RankStrip`). A tombstone sends its record's ranks; one from before 0.11.0 shows
  the id-seeded one-time roll its revive gives. An undiscovered coat stays "Unknown" in every view (its star gray).
  Bloodline names read "Slate Pure" everywhere (`Lineage`).
- Every drekki model in a screen follows the pointer as the inventory's player does (`ModelView.follow`, one helper):
  the drekki screen's portrait, the roster rows, the breeding parents and child (both outcomes), the info popups. Each
  screen hands its pointer (or its self-test pointer) to `ModelView.pointer` in render.
- Rank points: D -2, C -1, B 0, A +1, S +2. A drekki's points sum to its budget, set by its coat (Shane, 2026-12-08,
  revised the same day): muted -2, clear -1, vivid +1, pure +3, a rare line +5 (rare blood, below), over the four stats. A
  muted or clear drekki is a little below all B on purpose.
- Top rank by coat (Shane, 2026-12-08): muted and clear drekki hold at most A in any stat; vivid, pure and every rare
  line can hold S (`Ranks.TOP`, beside the budgets). It holds wherever ranks are made: the parentless and one-time rolls
  (still seeded from the id), a rank taken from a parent (cut to the pup's top), both budget fits (a spare point never
  goes to a stat at the top) and the variance (an upward move at the top does nothing); a stat tonic only rearranges
  the values, so it holds there too. Every budget stays reachable: four stats at A are +4, at D -8.
- How many S a coat may hold (Shane, 2026-12-08): muted 0, clear 0, vivid 1, pure 1, any rare line 2 (`Ranks.S_COUNT`,
  `RARE_S`; a coat's budget, top and S allowance together are `Ranks.Coat`). Wherever ranks are made: ranks taken from
  the parents past the allowance keep the S both parents hold at S, else a random one, the others lowered to A; no fit
  or upward variance makes an S past the allowance (the point goes to the next stat that may rise); a stat tonic moves
  values, never adds an S. Reachable: vivid +1
  and pure +3 with one S (S A A A is +5), a rare line +5 with two (S S A B).

  | Coat | Budget | Top | Examples (Power, Speed, Toughness, Stamina in any order) |
  |---|---|---|---|
  | Muted | -2 | A | A B C D, B B C C, A C C C |
  | Clear | -1 | A | A B C C, A A C D, B B B C |
  | Vivid | +1 | S, one | S C B B, A B B B, S B C B |
  | Pure | +3 | S, one | S A B B, A A A B |
  | Pure, rare blood | +5 | S, two | S S A B, S A A A |
  | Rare line | +5 | S, two | S S A B, S A A A |
- Rare blood (Shane, 2026-12-08, "rare blood"): a flag in a drekki's Life (`rareBlood`, synced with its ranks; the
  roster rows carry it in bit 15 of `net/RowRanks`). Every rare-line drekki has it (from the hatch; an older one at its
  load or one-time roll). Passed on at the hatch from the egg's recorded parents (`BloodA`/`BloodB`): both carry, the
  pup carries; one, at 1/4 (`Ranks.CARRY`, Shane 2026-12-08: was 1/2); none, never. A parentless egg carries only as a rare line.
  - Awake only on a pure coat or a rare line: +5 and two S (`Ranks.coat(line, rareBlood)`, the one place budget, top
    and S allowance come from). On a vivid, clear or muted coat it is carried and passed on, nothing more. Reachable:
    +5 with ranks to S and two S is S S A B; the hatch math is otherwise the same.

    | Coat | Without | With rare blood |
    |---|---|---|
    | Muted | -2, top A, no S | the same (dormant) |
    | Clear | -1, top A, no S | the same (dormant) |
    | Vivid | +1, one S | the same (dormant) |
    | Pure | +3, one S | +5, two S |
    | Rare line | always carries | +5, two S |
  - Moving it into a pure line: pair a rare-line drekki with a pure one: 3/4 of the pups are that pure bloodline at
    its tier, and of those 1/4 carry (awake at once on the pure coat). Two carriers always pass it on: two pure
    carriers of one bloodline give only pure carriers.
  - Screens (Shane, 2026-12-08, final): a star before the swatch in the coat line (Details, Stats, the breeding
    preview), its own hover: yellow (awake) "Rare Blood" / "Stats are higher than normal."; gray (carried, dormant)
    "Rare Blood" / "Carrier of rare blood, which may activate on pure coat descendants." The same small star by a
    roster row's letters and in a breeding parent's panel corner (`client/screen/BloodStar`, one call each). The
    preview: both parents carry, the pup's own star; one carries, a hollow yellow star, "Possible."; none, no star.
    The preview's coat line leaves out "Coat:" (its panel is too narrow for "Slate Pure" with the star); a name past
    the room is cut with "..." (only Lavender's), whole on hover.
- Where ranks come from (Shane, 2026-12-08, final), a hatch with two known parents: (1) a stat both parents share is the
  pup's; one they differ in is one parent's at even odds; (2) the budget fit to the
  pup's own coat: spare points one at a time to a stat below S, first the stat both parents share at their highest
  shared rank (ties at random; none shared: a random stat); over the budget, one point at a time from the pup's highest
  stat (ties at random); (3) the variance: each stat has a 10% chance to move one rank up or down (D..S), then the fit
  again, so the sum is always the budget; (4) a stat tonic rearranges the four values (below). Identical parents give an identical pup about 78% of the time (measured over
  10,000 seeded hatches: a drift the fit takes back leaves the pup exact), never more than one rank off in a stat. An egg
  with no known parents (a trader or found egg, an egg laid before 0.11.0): all B, two random one-point moves from one
  stat to another, then the budget at random (under: a random stat below S up; over, a muted or clear coat: a random
  stat above D down). A drekki from before 0.11.0 gets the same roll once, when the world loads it (the roster's copies
  too), seeded from the drekki's id so any later roll of it gives the same ranks (an entity that never ticked takes its
  record's ranks when it joins the world, and a rank-less save never replaces a record's ranks), saved and never rolled
  again. Known limit: a rollback to 0.10.1 drops the saved ranks; a pre-0.11.0 drekki gets the same ranks again on
  re-upgrade (the id seed), but a drekki bred under 0.11.0 loses its inherited ranks and gets the one-time roll instead.
  Ranks are fixed for life; trades, lends and Take ownership keep them. The egg
  shows nothing of them.
- Stat tonics (Shane, 2026-12-08): "Tonic of Greater X" and "Tonic of Lesser X" for each of the four stats, in the
  hatchery's tonic slot like any breeding tonic (one a pairing, used up at Pair). Revised for 0.11.1 (Shane, 2026-12-08):
  the pup's ranks are made exactly as without a tonic (inheritance, the fit to its own coat, top rank and S allowance,
  the variance), then, as the last step, the four values are rearranged among the stats (`Ranks.rearrange`). Greater X:
  X gets the highest value; if X already holds a value equal to it nothing changes, else X swaps with the stat holding
  it (the first in stat order Power, Speed, Toughness, Stamina on a tie). Lesser X: the same with the lowest value. The
  other stats keep their values unless one must give way. A permutation of a valid spread, so the sum, top rank, S
  allowance and rare blood rules still hold (`Ranks.inherit` asserts them). The tonic no longer changes which parent rank
  is taken, adds no rank and steers no fit (0.11.0's +1 and fit preference are gone). An egg laid with a tonic under
  0.11.0 (its `Favor`) hatches under this rule. Brewed at a brewing
  stand or (Create) in a heated Basin: Greater X from an Awkward Potion and blaze rod (Power), feather (Speed), armadillo
  scute (Toughness) or honey bottle (Stamina) (blaze powder, sugar and a golden carrot are vanilla potions' already);
  Lesser X from Greater X and a fermented spider eye. Structure chests hold them as every tonic a recipe makes
  (`item/ChestLoot`). The pairing tab marks the stat on both parents (an arrow, up green or down red; hover "The pup
  favors Power" / "The pup neglects Power"), the tonic's tooltip says the same; the child preview shows no ranks.
- Not built: mentor influence on ranks.
- As built (0.11.0): `life/Ranks` (pure; budgets, inherit, fresh, Power's bite), saved as `ranks` in the drekki's Life
  (an int array, stat order); the screens read it from the synced trait view (`ranks`, packed) and the roster from the
  optional `net/RowRanks`. Each effect in one place: Toughness on the max health attribute's base with the stage's
  health (`Vitals.maxHealth`: stage x rank share, then Hearty's 6 added; a change keeps the health's fraction), Speed a
  modifier on the walking speed's base (`Vitals.speedRank`) and on the ridden speed (`getRiddenSpeed`: Open Road's
  tenth and the rank's share added; a glide's pace along is that speed), Stamina on the hunger rate
  (`Vitals.hungerShare`: Hibernation Plan's third and the rank's share added) and on the ability cooldown
  (`Abilities.cooldown`), Power on the Elemental ball (base and barding bonus, `ElementalBall.damage`), on the breath
  (sized from the ball) and on the bite and Pounce (`Ranks.bite` from `BardingEnchants.strike`: the base and barding
  bonus times the rank's share, before Sharpness and the other enchantments). No cap (Shane, 2026-12-08: "we don't want
  a meaningless S tier"): every rank moves every damage source by its share at every barding tier, so a barded Raw or
  Seed drekki at S Power out-damages the same-tier sword from iron up (table below). Damage and health are floats end
  to end: +5% of a bite of 4 is dealt as 4.2 (`StatTests.everyRankMattersAtEveryTier` guards every stat at every tier). A drekki with no ranks (a guardian) counts as all B.
- Damage a second as built (Mature, unarmored target; columns: all B / S Power / S Power + S Stamina / the same in home
  terrain; * above the same-tier sword). Raw: a bite every 18 ticks, the Pounce takes one bite's place on each cooldown
  (300 ticks, 150 at home, x0.9 at S Stamina). Cooked: a ball every 30 ticks, the breath worth 1.5 times the 75 ticks of
  balls it costs. Seed and Root have no damage ability (one value for S Power on).

  | Diet | Tier | B | S Power | S Pow + S Sta | + home | Sword |
  |---|---|---|---|---|---|---|
  | Raw | none | 4.76 | 5.23 | 5.27 | 5.65 | 6.4 |
  | Raw | wood | 4.76 | 5.23 | 5.27 | 5.65 | 6.4 |
  | Raw | leather | 5.88 | 6.47 | 6.50 | 6.90 | - |
  | Raw | stone | 7.00 | 7.70 | 7.74 | 8.15* | 8.0 |
  | Raw | iron | 9.24 | 10.17* | 10.21* | 10.65* | 9.6 |
  | Raw | gold | 10.37* | 11.40* | 11.45* | 11.90* | 6.4 |
  | Raw | diamond | 11.49* | 12.64* | 12.68* | 13.15* | 11.2 |
  | Raw | netherite | 12.61 | 13.87* | 13.92* | 14.40* | 12.8 |
  | Seed | none | 4.44 | 4.89 | 4.89 | 4.89 | 6.4 |
  | Seed | wood | 4.44 | 4.89 | 4.89 | 4.89 | 6.4 |
  | Seed | leather | 5.56 | 6.11 | 6.11 | 6.11 | - |
  | Seed | stone | 6.67 | 7.33 | 7.33 | 7.33 | 8.0 |
  | Seed | iron | 8.89 | 9.78* | 9.78* | 9.78* | 9.6 |
  | Seed | gold | 10.00* | 11.00* | 11.00* | 11.00* | 6.4 |
  | Seed | diamond | 11.11 | 12.22* | 12.22* | 12.22* | 11.2 |
  | Seed | netherite | 12.22 | 13.44* | 13.44* | 13.44* | 12.8 |
  | Cooked | none | 2.25 | 2.48 | 2.51 | 2.81 | 6.4 |
  | Cooked | wood | 2.25 | 2.48 | 2.51 | 2.81 | 6.4 |
  | Cooked | leather | 3.00 | 3.30 | 3.34 | 3.75 | - |
  | Cooked | stone | 3.38 | 3.71 | 3.76 | 4.22 | 8.0 |
  | Cooked | iron | 3.75 | 4.12 | 4.18 | 4.69 | 9.6 |
  | Cooked | gold | 4.12 | 4.54 | 4.59 | 5.15 | 6.4 |
  | Cooked | diamond | 4.50 | 4.95 | 5.01 | 5.62 | 11.2 |
  | Cooked | netherite | 4.88 | 5.36 | 5.43 | 6.09 | 12.8 |
  | Root | none | 2.00 | 2.20 | 2.20 | 2.20 | 6.4 |
  | Root | wood | 2.00 | 2.20 | 2.20 | 2.20 | 6.4 |
  | Root | leather | 2.67 | 2.93 | 2.93 | 2.93 | - |
  | Root | stone | 3.00 | 3.30 | 3.30 | 3.30 | 8.0 |
  | Root | iron | 3.33 | 3.67 | 3.67 | 3.67 | 9.6 |
  | Root | gold | 3.67 | 4.03 | 4.03 | 4.03 | 6.4 |
  | Root | diamond | 4.00 | 4.40 | 4.40 | 4.40 | 11.2 |
  | Root | netherite | 4.33 | 4.77 | 4.77 | 4.77 | 12.8 |

  References: MineColonies Knight by stable level 9.7 / 11.0 / 12.4 / 13.8 / 13.8 (its hit doubled by
  `MeleeCombatAI.getAttackDamage`), Ranger 2.7 to 3.0.
- Rolls on the GameTest server are fixed (`Ranks.pinned`: all B, the budget on Stamina then Speed), so older tests keep
  their numbers.

### The Elemental breath as a channel (Shane, 2026-12-08; 0.11.0)

- The breath hits 4 times, 10 ticks apart (ticks 10, 20, 30, 40 of it; the flame shows from tick 8 to 47), every fair
  target in the cone (4 blocks, about 45 degrees a side, in line of sight) at that tick: one that leaves stops taking
  hits, one that enters starts. Each target's hurt cooldown is cleared before a hit, so a ball just before eats nothing
  (no new damage type: a new registry entry would break joining across the release).
- Size (`Abilities.breathTick`): a full breath on one target is worth 1.5 (`BREATH_WORTH`) times the balls the drekki
  could have thrown in the time it costs (`BREATH_COST` 75 ticks, measured from the dash's start to its next throw: 62
  to 84, 74.7 on average; a Mature throws every 30). A hit is 0.9375 ball: the barding's ball bonus and Power go with it
  (iron 4.69 a hit, 18.75 a breath; netherite 6.09 and 24.4). Without a dash the numbers are the same.
- The drekki stands and turns to its target until the breath ends; it backs off and throws only after. Fledglings have no
  breath (the ability comes at Mature).
- Drekki screen: the name at the top left, a drop-down at the top right in the hatchery picker's style picks the view:
  **Details**, **Traits**, **Stats** (remembered for the game session; `client/screen/Dropdown`). Stats: the coat line
  on top, then four rows, an icon, the name, the rank letter large in its rank color (D grey, C green, B blue, A purple,
  S orange: the trait rarity colors); hover: the name in the rank color with the rank, what the stat changes, and the
  rank in words (Weak, Below average, Average, Strong, Exceptional). No numbers.
- The coat line (`CoatLine`, the same in Details, where it replaced the plain "Slate pure", and in Stats): "Coat:", a
  swatch of the fur rimmed in the trim, then the bloodline and tier ("Moss Pure") or a rare line's name ("Glowberry");
  hover: the coat in its fur color, then "Higher purity grants higher stats."
- Hatchery screen (Shane, 2026-12-08): the picker at the top left, and one drop-down at the top right (the same
  component) for Roster, Breeding and Permissions, in place of the two tabs and the people button. Breeding is shut on
  another place (hover: "Breed at that hatchery"); Permissions is listed only where the people button showed (the
  owner's screen, a member's). The picker takes the width up to the drop-down.
- Roster rows show the four letters small in stat order; the pairing tab shows both parents' ranks side by side, the
  shared ones underlined (hover "Both parents: A"); the child's preview shows no ranks. Pups show ranks from the hatch.

### Barding as armor (Shane, 2026-12-08; 0.11.0, replaces the wolf-armor model)

- While barding is worn each hit is split: the barding absorbs a share and the rest reaches health. Share: wood 50%,
  leather 55%, stone 60%, iron 70%, gold 70%, diamond 80%, netherite 85% (`item/Barding`, beside the bite and ball
  bonus). The tooltip shows "Absorbs N% of damage" (the one percentage a player sees) and no armor points: the armor
  attribute modifier is gone, so armor never cuts the health share twice.
- Wear is the absorbed part at 1 durability per 4 damage (armor's ratio; Shane, 2026-12-08, was 5 per 8), random
  rounding of the fraction (no minimum per hit), Thorns' 2 on top, the huge-hit clamp; max durability unchanged. The
  hit that breaks the barding costs its health share only, never the part the barding could not take.
- `bypasses_wolf_armor` damage skips the barding, as before.
- Protection, Fire, Blast and Projectile Protection cut the whole hit before the split (the game's numbers for one
  armor piece: 4% a level of Protection, 8% a level of the matching one, 80% at most); Protection also cuts a hit that
  bypasses the barding (as the game's Protection does magic), the specialized ones only on their type.
- Food healing pauses for 5 seconds after the drekki takes damage. Hearty's own regeneration keeps going (1 health per
  10 s, 2 at home); Rejuvenate unchanged. Draconic Vampirism heals the drekki at most 1 health per hit it lands.

### Allies: help reaches every friendly unit (Shane, 2026-12-08; 0.11.0)

"Anything that affects players should affect nearby guards, citizens, villagers, other drekki, iron golems the same way
as players", in a way that later traits and abilities follow without code of their own.
- One rule (`combat/Allies`): players: its owner for a trait, every living player in range for an ability, PvP on or
  off (as Steel edge and Rejuvenate always did); villagers and wandering traders, iron and snow golems, other owned drekki (not a
  guardian or stray), tame pets with an owner, tamed horses, MineColonies citizens and guards (a colony drekki: its own
  colony's). Never: the drekki itself, a mob it may fight (`CombatGoals.fair`), a drekki or pet of a player fighting this
  drekki or its owner now (a hit either way in the last 10 s), a mob whose target is its owner or the player it is out
  with, armor stands.
- One way to give help (`combat/AllyEffects`): an effect (heal, a mob effect, a timed attribute bonus with one id, so
  two drekki never stack it) and a trigger (an ally fighting, an ally hurt), given to every ally the rule returns.
  `Traits.near`/`ready` ask the same rule, so trait triggers come from allies too.
- Steel edge: +2 attack damage for a player, an eighth more (x1.125) for a mob ally: MineColonies' Knight reads the
  attribute once and doubles its hit (`MeleeCombatAI.getAttackDamage` adds `EnchantmentHelper.modifyDamage`, which returns
  the whole damage), so a flat 2 was +20% to +29%; the eighth is +12.5% at every tower level. Rangers, spear and axe
  Knights, villagers and drekki take nothing (their damage does not read the attribute).
- Rejuvenate: 4 health and 5 s of Regeneration I on every ally in 10 blocks, called by an ally hurt in the last 5 s (a
  player: any missing health, as before); a recipient takes the 4 at most once in 15 s from any number of drekki
  (Regeneration does not stack), so four Root drekki heal one ally at most about 0.27 a second by the 4s plus
  Regeneration I's 0.4. Steel edge goes on cooldown only when some ally took the bonus.
- Duck & Cover never turns an ally's own shot (the owner's, a colony Ranger's). Patchwork mends an ally's tools and
  weapons, never a drekki's barding. Web Cutter and Frost Strider: a mount a player steers is left to the rider's game
  (the server answers no for it, as the rider's game does). A breath ends when its drekki is told off (Passive, Stay) or
  mounted.
- Traits for every ally: Balm & Salve, Stamp Out, Huddle Up, Undertow, Duck & Cover (one deflection per drekki per 6 s,
  whoever it covers), Hide & Seek, Open Road and Downstream (mob allies: a 1.5 s aura renewed each second), Web Cutter,
  Frost Strider, Patchwork (an ally's tool or weapon), Creature Comforts, Draconic Vampirism (Shane, 2026-12-08: its owner
  and every ally near it heal a tenth of the damage each deals, from one allowance per drekki of 2 health a second shared
  by all of them, first come first served; a unit near two holders draws from the second when the first is spent; a
  unit at full health takes nothing; the drekki's own share from its own hits stays apart, 1 a hit and 2 a second). Soft Landing: a mob ally's landing damage is
  cancelled (the Slow Falling ahead of a landing stays a player's). Player-only by nature: Hook, Line & Sinker, Fallen
  Emperor, Staring Contest, Night Watch, Hibernation Plan, Rewind, Live Wire's Night Vision, the ridden traits, and the
  drekki's own combat and world traits.

### Permission modes per hatchery (Shane, 2026-12-06)

Each hatchery has a permission mode, chosen by its owner at the top of the Permissions window. A mode is offered
only where it makes sense:
- **Manual permissions** (default, always offered): the per-player grants of Part 1.
- **Follow colony permissions** (offered only while the hatchery stands inside a MineColonies colony): the colony's
  ranks answer, with the stable's mapping (managers: all four groups; Friend: Care; others nothing). A Drekki Stable is
  always in this mode and shows it fixed.
- **Follow chunk permissions** (offered only while the hatchery's chunk is claimed in FTB Chunks by its owner's team):
  the claim's team answers (Claude's mapping, for Shane to confirm): members of the owning FTB team get all four
  groups, the team's allies get Care, others nothing.
In every mode the owner-only actions stay with the drekki's own owner, and the "All my hatcheries" and "No hatchery"
grants (which belong to no one hatchery) keep working as manual grants. When a mode's condition ends (the colony is
deleted, the chunk is unclaimed) the hatchery falls back to Manual. In a follow mode the window shows the mapping in
place of the player list. FTB Chunks / FTB Teams and MineColonies stay optional: no hard dependency.

### Permission modes as built (2026-12-06)

- The mode is kept on the hatchery's record (Hatcheries.Site: mode, the colony id or claim team id it follows, fixed).
  The owner picks it in a box at the top of the permissions window; a click moves to the next offered mode. Follow
  colony permissions is offered while MineColonies' claim covers the hatchery's spot; Follow chunk permissions while
  FTB Chunks says the chunk is claimed by a team the owner belongs to. Without the mod, a saved follow mode reads as
  Manual (and is saved as Manual).
- "Keep working as manual grants" was read as: in a follow mode the owner's **All my hatcheries** grants still count at
  that hatchery (as well as the mapping); **This hatchery** grants do not; **No hatchery** grants work as before (they
  are about drekki with no home). A Drekki Stable (fixed) takes no grants at all: the colony's ranks are its only list.
- A condition that ends (the colony deleted, the hatchery no longer on its land, the chunk unclaimed or claimed by
  another team, the owner leaving the team) puts the hatchery back to Manual the next time its rules are asked; an
  unloaded colony spot keeps its mode (MineColonies' claim lookup loads chunks).
- The client grays the hatchery screen by the server's answer in a follow mode (a HatcheryModes packet with the
  viewer's groups there, sent with every hatchery view; optional); the reason reads "Your colony rank does not give
  <group> here" or "Only the claim's FTB team gives <group> here".
- Claim mods cancel a visitor's clicks: on the server our own answer lets a click on a drekki, hatchery or trough
  through in every mode; the client lets such clicks through and the server decides.
- The window's polish (Shane, 2026-12-06): the group columns carry their full names (Care, Handle, Manage, Breed, small
  text, the actions on hover); a column's All and None are the same small words as a row's, under each column; the
  window is 280 wide.

### Part 2 as built (2026-12-06)

Where the decision above was silent, the build chose the simplest rule:

- **Hut and recipe:** "Drekki Stable" (`rancher_companion:blockhutdrekkistable`, building `rancher_companion:drekkistable`,
  job `rancher_companion:rancher`). Recipe: rancher planks around MineColonies' build tool (top) and a hatchery
  (middle), as MineColonies' own huts are made. Only with MineColonies loaded (the recipe and loot table carry a
  mod_loaded condition). In our creative tab.
- **Blueprints:** pack "Drekki Rancher" (named "Haven Drekki Ranch" before 0.11.3; a stable saved with the old name is moved over on load) (`tools/stable_blueprints.py`): level 1 an open stall (hatchery, four troughs,
  straw floor, tufted leather back wall, shingle roof, lanterns) and a fenced yard with a 3-wide gate; level 2 closed
  tufted leather sides, racks; level 3 a tack room to the west, footprints; level 4 a barn roof over the stall (pitched,
  ridge east to west) with a hay loft over its back half (stairs up the east wall, a fence rail on the loft's edge), a
  bedding barn west of the yard behind the tack room, a bigger yard; level 5 a deeper stall and loft, a cupola on the
  ridge, a gate arch and a second footprint row. Sizes (width x depth x height): 15x12x7, 17x14x7, 22x15x7, 22x18x14,
  22x22x17 (Shane, 2026-12-07: level 5 was 32x20x7, too wide; levels 4 and 5 keep level 3's width and grow in depth and
  height). Vanilla barn decor, more each level: hay by the troughs and a water cauldron in the yard (1); a barrel and a
  composter (2); a fence tack rail and barrels in the tack room, hay by the gate (3); hay in the loft, a barrel and hay
  under the loft stairs, hay, a barrel and a composter in the bedding barn (4); more loft hay, hay inside the gate and
  barrels outside it (5). Only vanilla blocks, ours, MineColonies' rack and Structurize's placeholder (Shane,
  2026-12-07). Every opening is 3 wide with no door or gate to close (a closed yard gate kept the rancher out in the
  real game). The generator refuses a level (`tools/stable_checks.py`) with any other block, air in the ground row, a
  hut, rack, trough or the loft that a walk from outside cannot reach (2-high room, steps of one block), or a closed
  floor pocket.
- **Lighting (Shane, 2026-12-07):** no walkable cell under a roof (any block above it up to the building's top) and none
  in the fenced yard has block light 0, at every level (a monster spawns there at night; a real game's scan found 9 to
  32 per level, mostly in the row behind the back wall under the eave, on the tack room's roof under the barn eave and
  under the barn's front east eave). Lights are vanilla lanterns where a barn has them, each on a block that every later
  level keeps (see "Upgrades drop nothing"): two in the stall under a beam end (in the roof at levels 1 to 3, in the loft
  floor at 4 and 5); the wing rooms' own; two under the back eave (its slab row stays under the barn's eave as a pent
  roof from level 4); from level 2 one standing on the yard's east fence post at z 10; from level 3 one behind the tack
  room and one under its west eave; from level 4 one under the barn's west eave over the tack room's roof, two over the
  loft, one under the bedding barn's west eave and two hanging from a tie beam across the barn in front of the loft;
  level 5's cupola and gate arch. Level 3 puts hay in both yard corners at the gate (the west corner was the one dark
  cell left). Lowest block light on those cells in the game, levels 1 to 5: 3, 1, 1, 1, 2 (the model's numbers too).
  The generator fails on a dark cell (`tools/stable_checks.dark`, a flood of block light through the blueprint: 15 at
  a lantern, 1 less per step, full blocks stop it, slabs and stairs by their faces; it matched the game on all 1126
  cells); the colony GameTest `StableLightTests.upgradesLeaveNoDarkCellAndNoItem` reads the game's own light on each
  level built by the placer.
- **Upgrades drop nothing (2026-12-07):** an upgrade must not leave an item in the stable. MineColonies 1.1.1368
  upgrades in stages: solid blocks bottom up, then air top down where the new level has air, then the other blocks; a
  different block in the world is removed before the new one goes in (Structurize's placer), the same block only
  changes its state. So a lantern, straw bedding or footprints whose support became another block or air dropped as an
  item (level 3's front eave lanterns lay in the level 4 barn; the yard's gate post lanterns and the footprint rows'
  dirt path did it too: 22 items over levels 2 to 5 in the placer test). Every such block now stands or hangs on a block
  that the next level keeps as the same block; the footprint rows of levels 3 and 4 stay at z 10 with their path at
  every later level. `tools/stable_checks.upgrades` fails the generator on any level N block whose support is not the
  same block, still holding it, in level N+1 (the only exception: a hanging lantern whose own cell gets a block of the
  next level, placed bottom up before its support; no lantern uses it). The colony GameTest
  `StableLightTests.upgradesLeaveNoDarkCellAndNoItem` places levels 1 to 5 one after the other and fails on any item in
  the building after a level; the live scene (`runSelfTestStableLive`) checks for a lantern or footprints item after
  each real builder's upgrade (`live_level<N>_no_loose_lantern`; 2026-12-07: levels 1 to 5 built by a real builder, no
  item in the stable after any level, builder moved once at 1 to 2 and once at 4 to 5).
- **Four troughs, not one:** a trough line holds one diet, so a stable whose drekki eat different diets needs one per
  diet: four single troughs at fixed spots, a beam between each pair (no line), each its own filter. A trough serves
  the diet its line holds; an empty one takes a diet the stable needs that no trough serves. A pup on Random makes every
  diet needed (Pup diet pick, 2026-12-07; this replaced "a stable of pups alone asks for Seed food").
- **Ownership at a stable:** the hatchery and troughs belong to the colony's owner (kept in step each colony tick). The
  hatchery is shared: each player sees their own drekki on its screen and checks them in with Manage by rank; a drekki
  hatched there is the hatcher's; a pairing is one owner's two drekki; a cancelled breeding's tonic goes to the pair's
  owner. Mentor: none is set at a stable ("the rancher raises the drekki"), the mentor settings stay and apply while a
  rancher is hired.
- **State kept with the building:** the hatchery and trough positions, the color applied, the drekki checked in, the egg,
  each trough's food and its last foods (refreshed each colony tick). The placement rule keeps the blocks, so nothing is
  restored in practice; as a net, drekki the building last saw there that a broken hatchery sent to No hatchery come back
  after the next build. The egg and food are not restored (they dropped as items when broken: no duplicates).
- **Food requests:** one open request per diet ("Root food for the Drekki Stable's trough"), 32 at a time when a trough
  is below 32. The foods asked: the trough's filter while a warehouse holds any of them, else every food of that diet
  (FoodDiets' lists); MineColonies passes a request nobody can fill to the player.
- **Chores:** eggs left on the ground inside the stable go into the hut (the nest's egg too, when a breeding's day is out
  and waits for the nest); a hatchling below half food or any drekki more than one heart hurt gets a meal by hand from
  the hut (a meal heals), and a hatchling a pet.
- **Raids:** "go home" is for the drekki checked in at the stable: while the colony is raided they take no strolls, trails
  or fights and walk back within 5 blocks of the hatchery. A drekki out with its owner is the owner's.
- **Border:** the stable's pen leaves out chunks outside the colony; a drekki found outside (a trail, a push) is brought
  back to the hatchery once a second.
- **Job slots:** hiring asks that the drekki's base (the hatchery it is filed under while out) is a stable of that colony
  with a free slot (2 at level 1, one more per level). A stable that loses its slots or goes ends the newest hires after
  the 60 s grace. Drekki employed before the stables (based at a plain hatchery) keep their jobs; only the hut's cap
  applies to them. The Drekki tab and the town hall show the stables' slots; the refusal comes from the server.
- **Removal:** broken, picked up, moved or the colony deleted: the hatchery and troughs are broken with drops (the blocks,
  the egg, the food); a builder's deconstruction ends the jobs as it breaks the hatchery. Drekki go to No hatchery;
  colony jobs of drekki based there end the same moment.
- **Color:** a Settings tab value (Undyed and the 16 dyes, cycling as MineColonies' settings do); recolors tufted leather
  blocks and slabs, the hatchery and the troughs inside the building's bounds after each build and when changed.
- **Crafters:** the Blacksmith gets netherite barding only (smithing, as its netherite armor, from level 4): every other
  barding tier's own recipe has leather, which the Blacksmith does not take (MineColonies' rule; a pre-taught recipe
  would bypass it, if Shane wants the metal tiers there). The Fletcher gets leather barding, the satchel and every
  saddlebag (netherite from level 4). A colony-made saddlebag starts empty.
- **Not in this phase (hooks left):** barding repair from level 3 (RancherAI's TEND state is where it goes), equipping
  drekki (StableJobs.hired lists the stable's employed drekki), colonists petting stable drekki and the happiness bonus
  (ColonyJobs.citizenPet / happiness already exist for employed drekki), the combat investigation.

### Part 2 review fixes (2026-12-06)

An adversarial review of Part 2 found 16 problems; all are fixed (commits "Review fix:"). The ones that change rules:

- **Rank rights (finding 6, decided by Claude for Shane, the safe side; he may loosen it):** at a Drekki Stable and in
  both follow modes (Follow colony, Follow chunk), ranks and teams give **Care** on any drekki there and **Manage of the
  hatchery** (check in one's own drekki, the mentor settings, putting an egg in the nest). **Handle, Breed, Manage of a
  given drekki** (transfer, picking it as mentor) and **taking or hatching an egg** need that drekki's or egg's owner.
  Manual grants keep their full meaning (an owner gives them for the owner's own drekki; an All my hatcheries grant
  still counts in a follow mode that is not fixed). The nest records whose egg it holds at a stable (the player who put
  it in, or the owner of the pair that laid it); a hatched drekki belongs to the egg's owner, never to whoever clicked
  Hatch. Pairing at a stable asks Breed of the pair's two drekki only; cancelling needs the pair's owner. The windows'
  mapping texts say so.
- **A broken stable hatchery ends its jobs (findings 2, 3):** however it goes (a player, Carry On, a survival builder's
  deconstruction, which mines it without our placement handler), the colony jobs of drekki based there end at once; a
  builder's finished REMOVE work order also clears the building's state. The rebuild net never brings drekki back past
  the hatchery's cap.
- **Eggs and stock (finding 4):** the rancher takes the nest's egg only when a breeding waits for the nest, and sends it
  to its owner (now, or at their next login). Loose eggs are left alone. Food, gear and repair materials stay in the hut
  (MineColonies' keep list), so couriers do not carry them back to the warehouse. A full hut blocks no chore.
- **Reaching the hut (finding 7) and the real game's trench:** each level has a 3-wide way in on the stall's east side
  by the back, straight from outside (the bedding barn moved west of the yard on 2026-12-07). Blueprint cells the design
  leaves empty in the ground row are Structurize's placeholder, so the builder keeps the world's ground: air there dug a
  trench under the eaves, a hole into the void on the self test's platform, which kept the real game's rancher out. The
  rancher uses a trough or a drekki only standing within 2.5 blocks of it; a target it cannot reach in 30 seconds is
  left for a minute.
- **Not another player's blocks (findings 5, 14):** a stable claims only an unowned hatchery or trough on its spots, the
  colony owner's, or one it claimed before; another player's is left alone and the colony owner is told. The color goes
  only onto the stable's own hatchery and troughs and the tufted leather its blueprint places.
- **Smaller fixes:** the server start sends colony drekki home only without MineColonies (1); a click through a claim
  uses our block, never the held item, and dyeing a hatchery or trough is its owner's (8); Follow colony keeps the
  colony's id and center (9); trough food changes do not resend the hut's view (10); a stable removed while unloaded
  breaks its blocks when they load (12); an abandoned colony's stable keeps its last real owner (13); the Stable tab lists
  a viewer's own drekki and a count of all, with no owner names (16).

### The stable's mailbox and Drekki Adventure Board (Shane, 2026-12-20: "we can include the mailbox at level 3 and quest board at level 4 stables")

- **Where:** a post corner on the inside of the yard's east fence, the same cells at every level that has it, facing
  west into the yard: the mailbox from level 3 at (6, 0, 10) from the hatchery, beside the fence lantern; the board
  from level 4 just south of it, its master at (6, 0, 12) (parts at z 11 to 13, rows 0 and 1), against the fence. A
  visitor coming in at the gate turns right along the fence; the yard's open middle is the board's reading room (a
  player stands 2 to 3 blocks back on grass). Nothing in front of either: the dirt path, the troughs, the hatchery, the
  stall, the barns' ways in and the gate stay clear. Rows z 9 to 11 are yard at levels 3, 4 and 5 (the yard grows south
  with the gate), and level 3's gate hay at (6, 0, 11) gives way to the board at level 4, as the gate hay moves anyway.
- **Owners:** the blueprint carries no owner. After each build, upgrade and repair (StableSite.settle) the tagged
  mailbox becomes the colony owner's (on their mail list; a mailbox another player owns there is left alone) and the
  tagged board an ownerless colony board (7 quests for a member).
- **Trim color:** the stable's color (Settings tab) also dyes the mailbox's leather and the board's trim (the same COLOR
  property as the hatchery's and troughs'); a mailbox another player owns, or a board with an owner, keeps its own.
- **Builder:** the resource list asks for one mailbox and one board (StablePlacement: the board's master costs the item,
  the other five parts are placed from their own states for nothing; Structurize's own rule asked for six boards and
  called the board's setPlacedBy for every part, which set parts over the mailbox). Inside a stable both match by shape
  and facing, whatever their color, a mailbox's flag or a board's status: an upgrade never removes and re-places them
  (their owner, courier and links stay). A mirrored stable's board swaps its left and right parts (AdventureBoardBlock.
  mirror), so every part still finds its master.
- **Stables built before this:** nothing changes by itself (no block is placed without the builder). The next upgrade
  places what the new level's blueprint has: a level 3 stable going to 4 gets the mailbox and the board, a level 4 going
  to 5 gets both. A repair (the hut window's Repair button, at any level, also 5) places the missing ones and settles
  them the same way (MineColonies calls onUpgradeComplete only for a higher level; the construction event of a REPAIR
  work order runs StableSite.settle). A level 1 or 2 stable gets nothing until it reaches 3.
- **Checks:** `tools/stable_checks.py` `fixtures` (one mailbox from level 3, one whole board from 4, tagged, kept the same
  at every later level), `fronts` (the board's front clear 1 to 3 blocks out) and the reach walk to both and to the
  reading spots. GameTests `test/StableBoardTests` (colony run): levels 3 to 5, an old level 3 upgraded, an old level 3
  repaired, a mirrored level 4.

### Part 3 as built (2026-12-06)

- **Crafters (pre-taught `crafterrecipes`):** MineColonies' Blacksmith refuses a *taught* recipe with leather, but
  pre-taught JSON recipes skip that rule (`AbstractCraftingBuildingModule.checkForWorkerSpecificRecipes` adds them by
  `isValidForBuilding`, level and research only; the view keeps them through `isPreTaughtRecipe`). Blacksmith: stone
  barding (level 1; a recipe template over `minecraft:stone_tool_materials`), iron (2), gold (3), diamond (4), netherite
  (4, the smithing recipe plus the template's copy recipe, as MineColonies' own netherite armor). Fletcher: wood barding
  (level 1, a template over `minecraft:planks`), leather barding, the satchel and every saddlebag (netherite from 4).
  Stone went to the Blacksmith (no leather worker in the colony makes stone gear; the Blacksmith makes the colony's
  armor). Every recipe's inputs equal the game's recipe, counted (a GameTest compares them).
- **Equip (from level 1):** the rancher puts gear only into an EMPTY slot of a drekki at a colony job based at its
  stable; it never removes or replaces gear (a player's or its own). The ladder follows MineColonies' guard armor by
  tower level: guard barding at stable level 1 leather, 2 stone, 3 iron, 4 gold, 5 diamond (never netherite; since
  0.10.1: 4 diamond, 5 netherite, see "Combat balance as built"). Couriers:
  a satchel at stage 2; from stage 3 a saddlebag, iron from level 3, gold at 4, diamond at 5. It asks the colony for the
  exact item (warehouse, then the Blacksmith or Fletcher, then the player), fetches it from the hut and walks to the
  drekki. A bag from the colony starts empty.
- **Repair (from level 3; from level 1 since 0.10.1):** barding of the stable's drekki (at home or employed from it) with a quarter or more of its
  durability gone. The material is the barding's own repair item (planks, leather, stone materials, iron, gold,
  diamond, netherite ingot); each piece gives back a quarter of the durability, as an anvil does; the rancher asks for
  as many pieces as a full repair takes.
- **Colonists pet drekki:** a citizen in MineColonies' IDLE state (no work now, not eating, sleeping or sick) with a
  drekki of a Drekki Stable (at home there) or a drekki at a colony job within 16 blocks walks to it and pets it (swing,
  look, the drekki's hearts, sound, lean-in and Recently pet). Rate: a citizen looks again 0.25 to 0.75 of a day after a
  pet (30 seconds after finding none); a drekki takes one citizen's pet per 2 minutes. MineColonies' own decision (work,
  food, sleep, a raid) takes a citizen off a pet at once. This replaces 0.9.x's pet from any citizen within 6 blocks
  (employed drekki only, no walk).
- **Happiness:** "Petted a drekki" (value 1.5 at weight 1 for 2 days; security weighs 4, food 3). MineColonies' read
  keeps only its own modifier ids, so a pseudo mixin (`compat/minecolonies/mixin/CitizenHappinessReadMixin`, its own
  optional config `rancher_companion.minecolonies.mixins.json`, `required: false`) loads ours after its read: the bonus
  and the older "Drekki Companions" line now survive a restart and show in the citizen's window. Without MineColonies
  the mod starts as before (the mixin's target is missing: one WARN line, as Create's optional mixin has).
- **Found in the real game (2026-12-07):** a courier drekki must wear a bag to be hired, so the rancher's bag equip
  only refills a courier whose bag its owner took off. A builder's deconstruction of a stable asks for a hoe (MineColonies
  treats straw bedding as a hoe block). The rancher job had no entry in MineColonies' voice table (its random sound threw
  on every try): it speaks with the farmer's voices. The color reads the blueprint of the level built (a builder's
  upgrade left the new level's leather undyed before).

### Owner decides how far access goes (Shane, 2026-12-06 late, and 2026-12-07)

Replaces "check out and call back are owner only, never granted" and "a stable takes no grants".

- **Six groups**, all grantable: Care, Handle, Manage, Breed, **Take out** (check out, call back: Check in of an out
  drekki, recall from a job, Return home; carriers), **Owner rights** (release, move or check in at any hatchery, the
  grantee's own too, take ownership). A row's All ticks all six: a full partner has no limit a real owner lacks.
- Still the owner's only: editing the permission list (the off switch). Starting a Lend was the owner's only until
  0.11.2; Manage may since (see "Permissions, lending and the stable mentor, 0.11.2").
- **The invariant:** nobody keeps, releases, moves away or takes ownership of a drekki without Owner rights or being
  its owner. A player with Take out and no Owner rights checks a drekki in only at a hatchery of its owner, at its own
  base, or at a Drekki Stable its owner uses; it goes home (its base hatchery, else its owner, else No hatchery) when
  that player logs off or loses Take out (a grant edit, a tier edit, a rank lost; checked each second).
- **Lend:** the owner lends one drekki to any player online, by name (no grant needed), from the hatchery or while it is
  out with them. One borrower per drekki; an owner may lend several. The borrower has Care and Handle on it, nothing
  else (no check in but at its base, no release, breeding, lending on, carrier or job). It comes home when the owner
  calls it back, the borrower sends it back (Return home on their screen), or the borrower logs off. An owner who goes
  offline leaves the loan running. The roster says "Lent to <player>"; the drekki's screen says "Lent to" / "Lent by".
- **Follow colony / Follow chunk:** the hatchery owner edits what each tier gets (Managers, Friends, Everyone else; or
  Team, Allies, Everyone else) across the six groups, in the permissions window. Defaults: first tier Care and Manage,
  second Care, third nothing. A tier's groups apply to the hatchery owner's own drekki and to the hatchery itself;
  another member's drekki there follow that member's own list (the tier gives only Care there).
- **Shared stable:** every member edits their own list for their own drekki there ("This hatchery" = the stable). Two
  partners who grant each other all six work both sets of drekki. A breeding pair is one owner's two drekki (the
  Breeding tab says "One owner's pair"); a pup belongs to the egg's owner as before.
- **No word dumps:** inside a window nothing longer than a label. The follow-mode mapping and the stable tab are the
  same tick grid as the player list; explanations are hover text (the info mark beside the mode box, each column head).
- **Trough lines:** a trough placed so it joins a line of its owner's takes the line's link, over the nearest hatchery
  and over a tuned item (the chat line names it). Another owner's trough never joins. Between two of the owner's lines
  with different links it joins the longer (a tie: the one it was placed against) and does not merge them (Claude's
  choice). An unlinked line leaves it unlinked. Lines stay at most 10 long; troughs already standing with different
  links are not merged.

### Owner decides how far access goes: as built (2026-12-07)

- **One question:** `ranch/Access` answers every group; `ranch/Keep` adds where a held drekki may be filed
  (`mayFile`), the forced return (`goHome`), the logout and grant checks (`onLogout`, `recheck`) and Take ownership.
  `Roster.Entry.holder` / `lent` record who a drekki is out with; `Roster.out(player)` is the drekki out with that
  player (own, taken out or borrowed). The entity's synced deal (holder, names, lent) drives its follow goal and the
  screens; everything a drekki does "for its owner" in the world (following, fighting beside, eating while they stand,
  the far-away mood drain) now follows the player it is out with.
- **Tiers** are stored per hatchery and follow mode (`Hatcheries.Site.tiers`); `AccessModes.Mode.tier` sorts a player.
  An egg is never a tier's to take or hatch (only its owner or a manual grant): the safe default of Part 2's review.
  Changed from Part 2's review: the default Manage tick now also covers Manage of the hatchery owner's own drekki
  (transfer between the owner's hatcheries, mentor pick) for the first tier, since the tier is one tick.
- **Choices where the brief was silent:** a borrower must have no drekki out (refused: "<player> already has a drekki
  with them"); a lend from a drekki in a carrier is refused (let it out first); a holder without Owner rights, or a
  borrower, cannot set it to a Create job seat (it sits there, no job); hiring for a colony job needs it out with its
  owner; Take ownership is refused while it breeds, mentors, works, is a ghost, or is out with someone else; Owner rights
  alone do not give the other groups. The six column heads read Care, Handle, Manage, Breed, Out, Owner (Out is Take out;
  the full names on hover). Lend and Take ownership sit on the drekki's screen (a fourth button at the foot of the info
  well); the roster shows the lent state.
- **At a Drekki Stable** its owner's window switches between the colony tiers and their own list ("Tiers" / "Your
  list" beside the title); both count there, This hatchery too (the stable is a shared place). A member's window shows
  only their own list. The borrower's Return home reads "Send back".
- **Fixed in the last check (2026-12-07):** the roster's index of who has which drekki out lost the owner's own drekki
  when a partner took out another of theirs (or a Lend started) while it was out: `move(OUT)` indexed by the owner
  before `hold` named the holder. The index no longer replaces another drekki out with the same player
  (`StableShareTests` checks both partners' entries). Lend and Take ownership sent the roster id, which only the server
  knows, so the buttons did nothing in a real game: `LendAct` carries the entity UUID and the server takes the record
  from the open drekki screen (`KeepTests` goes through that path). The Stable tab's Permissions button looked for the
  colony through a Drekki-tab hut only and did nothing at a stable (`StableShareTests` presses it). The deal label
  ("Lent to", "Lent by", "With") is a line under the mood, off the title bar's frame.
- **Blueprint fix (2026-12-07, live builder run):** the level 4 upgrade never finished: the builder took the top of a
  two-high hay stack (and a barrel with hay on it) against the back wall as its place to work on the raised wall from,
  and jumped beside it for good. Every hay or barrel stack is one high now (the loft hay one row), and the generator
  refuses a two-high one with room on top.
- **UI fixes:** the trough window has its own strip for the link line (the window 12 taller), a long name cut with an
  ellipsis and shown whole on hover; the hatchery screen's permissions button is 19 wide (the glyph centered), the
  picker gives up the width so the tabs stay.

### Part 3 review fixes (2026-12-07)

An adversarial review of Part 3 found 11 problems and errors in the combat report; all are fixed (commits "Review fix:";
finding 5, the tonic slot at a stable, under the six-group rules). The ones that change rules:

- **Colony gear stays in the colony (finding 2, Shane's decision):** barding and bags the rancher puts on carry a
  `colony_issued` data component (`item/DrekkiData.COLONY_ISSUED`: the stable's hut and colony, the drekki and its hire
  time; in stock: no drekki). When the job ends by any way (dismissed, sent home or checked in from the job, transferred,
  released, dead, the stable removed) the gear goes off the drekki into the stable's hut. A player never keeps it: an issued
  item in a player's inventory or on the cursor turns back into the hut on the next tick, a thrown or dropped one at once,
  and players cannot pick one up at the hut (where it waits when the hut is full). A bag's contents go to the drekki's
  owner (now or at the next login), never to the hut. A player who takes issued gear off a drekki opts that drekki out:
  the rancher does not equip it again until it is hired anew (kept on the building by hire time). When the stable is gone
  (the hut broken, the colony deleted) the mark is cleared and the gear is plain gear where it is (MineColonies drops a
  broken hut's inventory). Code: `compat/minecolonies/stable/IssuedGear` (through `ColonyJobs.release`, the
  `ColonyRules.onRelease` hook; no ranch code changed).
- **A stable's pen keeps to the building (finding 4):** bedding and wandering of a stable's drekki stay inside the
  building's corners as MineColonies keeps them (its blueprint's footprint, read from the building, so a blueprint of
  another size moves them; `ranch/Stables.penBox`). Straw Bedding outside the building is free for colony couriers.
- **Another player's hatchery on the stable's spot (finding 1):** the stable is known by its hatchery (border, raid hold,
  rancher, mentoring) only while the hatchery is its own (unowned, the colony owner's or claimed before); its removal,
  and the later breaks of unloaded blocks, leave another player's hatchery and troughs and their drekki alone.
- **The Stable tab (finding 6):** the building view every colony member gets carries only the counts; a viewer's own
  drekki come by an optional StableRows packet to that viewer alone.
- **Crafters (finding 3):** every barding and bag is in `minecolonies:reduceable_product_excluded`, so MineColonies'
  recipe improvement never makes colony gear cheaper than the player's recipe.
- **Smaller fixes:** the happiness read mixin catches a changed MineColonies API and logs once (7); each barding tier's
  repair items are found once, cleared on a tag reload (8); a color counts as applied only when every block was reached
  and the blueprint loaded, else it is tried again in 30 s (9); pending removed-stable spots are saved only when one goes
  (11).
- **Tests (finding 10):** the combat measurements are a logger (`test/CombatBalanceLog`, `required = false`); the level 2
  repair test needs the rancher seen working (it equips a guard) before "no repair" counts; new GameTests for the equip
  request flow (the rancher asks for the exact barding; the delivery is a stand-in for the courier), drekki happiness over
  a whole citizen reload through the mixin, a builder's REMOVE order, every way colony gear goes back, the opt-out, the
  pen's corners with a courier taking bedding outside them, and the view's privacy (`test/IssuedGearTests`,
  `test/StableReviewTests`, `ColonyJobTests.aCourierSleepsOnBeddingByTheWarehouseAtNight` without its wall). The self
  test's `hatch_refused_without_roof` passes only on the server's "needs a ceiling" refusal with the egg still in the nest.
- **Combat report:** corrected (the Knight's double count confirmed from source, the Ranger's flat +0.4, the damage that
  skips barding, Live Wire's surge) and its measured section rerun 8 times with the logs kept beside it.

### Partner pass review fixes (2026-12-07)

An adversarial review of the partner pass (Owner decides how far access goes) found 4 major and 8 minor problems; all are
fixed (commits "Review fix:"). The rules that change:

- **A base is home only when it is the owner's (finding 1):** a holder without Owner rights files a drekki at its base only
  when the base is its owner's hatchery or a shared stable; coming home (`Keep.goHome`) goes to such a base, else to its
  owner (online, nothing out), else to one of its owner's hatcheries with room, else No hatchery. A base at a grantee's own
  hatchery (filed there once with Owner rights) is not its home.
- **Return home on the roster (finding 2):** a row of a drekki out with someone else shows a house icon to its owner (and to
  Take out when it is not lent): it is called home as at its holder's logout. Transfer here on such a row does the same.
- **Take ownership on the roster (findings 3 and 10, Shane's decision on 10):** a key icon on another owner's row for a
  viewer with Owner rights (a grant or a tier; the viewer's groups per row come with `HatcheryModes`); the drekki screen
  opens with Owner rights alone, its gear locked without Handle. Taking ownership brings the drekki OUT to the taker (it
  leaves the old hatchery and frees its room); refused while the taker has another drekki out.
- **A borrower keeps the gear on (finding 5, Shane's decision):** barding, saddle, hat and bag stay on a lent drekki; the
  borrower rides, feeds, pets and commands it.
- **Colony gear never comes off by hand (finding 4):** the barding and bag slots refuse issued gear; a shift-click sends it
  straight back to its hut. The tick sweep also looks inside container items in the inventory (a backpack, a shulker box).
  Limit: a container worn in a Curios slot is not swept, and the hut's own MineColonies screen still lets a player take
  issued gear out (the sweep returns it on the same tick).
- **Holds after a crash (finding 6):** a crash sends no logout: at the server's start every loan, and every hold without
  Owner rights, whose holder is offline ends as the logout would have (`Keep.endOrphanHolds`).
- **Privacy (finding 7):** another owner's drekki at a hatchery are listed only to a player on that owner's own list with
  more than Care, and to the player it is out with; a tier (a Friend with Care) sees the count only.
- **The Stable tab's Permissions button (finding 8)** says "Too far from the stable's hatchery" beyond 8 blocks instead of
  a window that shuts at once; an unowned hatchery on a stable's hatchery spot (the builder's, before the stable settled)
  is not claimed by a player's click.
- **Trough bridges (finding 9):** a trough placed between two lines takes its diet from the line it joins, not from the
  line it let go of.
- **Labels (finding 12):** "Needs a bag", "Rank: no hiring", "Rancher: none", "Hatchery: not built", "Drekki: N (yours M)",
  each with its explanation on hover.
- **Tests (finding 11):** `test/PartnerReviewTests` goes through the server's packet handlers (`DrekkiNet.onAction`,
  `onEdit`, `onLend`, with their reach) and opens screens by the real click (`Ranch.openHatchery`, the drekki's
  interaction; `Ranch.TEST_SCREENS` puts the menu on a mock player without a packet), checking `stillValid` as the game's
  tick does; `IssuedGearTests` opens the screen by the sneak click; `StableShareTests.farPermissionsAndAnUnsettledHatchery`.
- **Network:** the roster row's note and owner flag (new in this release) travel in the optional `HatcheryModes` packet, not
  in `HatcheryView`, so a 0.10.0 game still reads a 0.9.7 server's hatchery screen.
- **Limit (no fix):** the blueprint checker cannot predict where MineColonies' builder stands for the cupola (y 12 to 14);
  the live builder scene is the proof for each blueprint change.
- **Default tiers (Shane, 2026-12-07):** in Follow colony and Follow chunk the second tier (Friends, Allies) gets Care and
  Manage by default, as the first, so two friends can raise drekki from one stable (each checks in their own drekki and
  eggs); everyone else gets nothing. A hatchery whose owner edited its tiers keeps its edit.
- **Everyone else never gets Take out or Owner rights:** those two boxes are grayed on that row (the reason on hover), its
  All ticks only the rest, and the server drops them from a TIER edit and from any saved open tier.
- **A builder that cannot reach its spot:** MineColonies 1.1.1368 sets a builder's work spot (`workFrom`) to the end node
  of its move-close path search; on a stable that end node was often the top of the level 1 plank wall or a roof edge
  that the walk then never got onto, and the builder jumped under it for good (the level 2 upgrade, 2026-12-07).
  `stable/BuilderUnstick`: a stable's builder placing blocks (BUILDING_STEP, no open requests, its citizen's own AI at
  work, all 10 s: fetching a tool, dumping at its hut, being sick, eating or asleep starts the count again; a sick builder
  keeps its job's BUILDING_STEP while it looks for a hospital and was moved back 30 times in one level 5 order,
  2026-12-07) that has neither moved
  1.5 blocks nor advanced its work order's progress spot for 10 s of game time (no block placed, however near its spot it
  stands; one working from 2 to 4 blocks away moves the progress on) is moved onto the spot when its hitbox fits there
  with ground under it, else onto the nearest such spot within 2 (the first move of a work order logs the level, the
  distances and where it went; later ones go to DEBUG and one line counts them when the order ends). It reads the worker AI field `workFrom` by reflection and turns itself off with one log
  line if that or the BUILDING_STEP state changes. Measured: a full five-level build on a fresh world took 1 move (level 1 to 2, the builder 1 block under its wall-top spot); the earlier distance rule took 2 to 6.

### Employed drekki walking, the stuck net and Recall (2026-12-07)

Released first as the hotfix **0.9.8** from `main` (0.9.7 plus this walking fix and "a drekki told to Stay stands when
mounted", backported in their 0.9.7 form, network and saves compatible with 0.9.7). `main` was merged into this branch
afterwards with this branch's code kept, so 0.10.0 is a fast-forward of `main`; its extra checks came along (the net
leaves a ridden guard, No path clears once a way opens, a hut manager recalls another player's drekki; the colony
scene's No path on a 14-high pillar and its label cleared after Recall).

Pom Pom on the live server (0.9.7, MineColonies 1.1.1368): "One big thing that seems to keep happening is the Drekki
getting stuck in the colony in places. It's like their pathing isn't working so well. My courier drekki has gotten stuck
in the corner in the building numerous times. And I had to make my guard drekki stand in place to guard instead of patrol
because she kept getting stuck behind fences she couldn't jump over. ... so far the colonists don't seem to have this
issue."

**Cause.** A drekki at a colony job walked with the pen navigation every drekki has: it never opens a closed door
(`setCanOpenDoors(false)`), and a closed fence gate is a fence to it (vanilla's evaluator). Its job walk (`ColonyGuards.walk`)
asked for a path once a second and walked whatever came back: a path that cannot reach is cut at the node nearest the
target, which is the near side of a fence, a closed door, a wall corner. It walked there, stood, and asked again: the
same dead end, forever. The search was also the pen's: 16 blocks and 256 nodes, short for a colony. Citizens open doors and
gates (`EntityAIInteractToggleAble`) and have a stuck handler that moves them in the end. The hitbox was not a cause: a
Fledgling and a Mature are 0.6 wide, as a citizen. Reproduced in GameTests (`test/JobWalkTests`; with the fix switched off
each fails with the drekki standing at the end of a path that does not reach): a guard behind a closed oak or Domum
Ornamentum gate, a guard whose gate is on the far side of a fence ring, a manual patrol through a gate, a Mature and a
Fledgling courier and a Domum Ornamentum door behind a closed door down a one-wide passage, and a courier inside
MineColonies' Medieval Oak warehouse (level 1, built by Structurize's placer) that never left the hall.

**Walking (employed drekki only: at a colony job, `entity/JobWalker`).**
- It opens wooden doors (any door a hand opens: vanilla's and Domum Ornamentum's) and fence gates on its path within 2
  blocks, and closes each once it is off its path and clear of it (not while someone stands in it). Only inside its
  colony's claimed land; elsewhere a closed door or gate stays shut to its path. Iron doors and MineColonies' big gates
  stay shut.
- It climbs ladders its hitbox fits (Shane, 2026-12-07: guard towers have ladders): up and down a ladder column, onto a
  ladder's top from beside it, off the top as off any ledge. It never places or breaks a block (unlike MineColonies' stuck
  handler) and never climbs vines or scaffolding.
- Its path search reaches 48 blocks with four times the nodes.
- Its walk (`compat/minecolonies/ColonyWalk.go`) never walks to a dead end: a path that cannot reach the target is
  taken only when it ends near enough to do the job from there (a guard 8 blocks: it sees and fights from there; a
  courier its reach of 4), or when the target is beyond one search (the path's first stretch). A dead end that would
  hang on a ladder (a Mature too tall for the room on a tower top) is cut back to the ladder's foot. Otherwise it stands
  where it is and the hut's Drekki tab shows "No path" (hover: what to do). A guard's patrol point it cannot reach is
  skipped for the next one.
- Nothing changes for a hatchery's drekki, a follower, a Create job (it sits on its seat and does not walk), a wild or a
  hostile one: no door, gate or ladder.

**The stuck net.** An employed drekki asked to walk that stays within 2 blocks of one spot for 30 s of game time is moved:
a courier that had a way, onto a free spot by its target; else to a free spot by its hut (the hatchery's placement
rule). One log line: `[drekki job] <name> was stuck at x,y,z for 30 s: moved to its hut` (or `target`). A courier with no
way to its target hands the request to the colony's other couriers (its own log line), so it does not take it again; a
drekki with no way that is by its hut already stays there with "No path". 30 s: MineColonies' citizens start their own
unstick steps after 5 s without progress and are moved to their goal only after 120 s or more; vanilla drops a path after
5 s without movement and the walk plans again every 5 s, so 30 s is six tries. It never counts while it is not asked to
walk (at its post, waiting at the hut, "guard position" mode), asleep or dozing, eating, fighting, ridden or riding, nor
across an unloaded spell (a gap of more than 2 s starts it over).

**Recall.** Each drekki on a hut's Drekki tab has Recall above Dismiss (hover: what it does). Who: whoever may Dismiss there
(a colony rank that manages huts) and the drekki's owner. It brings the drekki to a free spot by the hut at once and starts
its job over (a courier's task back in the queue, a guard's patrol and doze reset, "No path" cleared). The server checks
everything again; it is a new action of the optional `ColonyAct` packet. Against an older server the button is shown but
does not recall: that server reads it as a hire-or-dismiss check (an owner without a hut rank gets "Your colony rank
cannot manage huts", a manager gets no reply); a newer server sends "No path" as a status key an older game shows raw.
The permissions window falls back to the default tiers when a server sends none (an older server), which that server
does not apply. Not loaded, in
another dimension, or no room by the hut: a chat line says it cannot be recalled now.

**Tests.** `test/JobWalkTests` (the reproductions above, a guard up a ladder to its post, a Mature that does not fit the
tower top waiting at the ladder's foot without "No path" and without the net, only an employed drekki planning through a
gate and up a ladder), `test/JobNetTests` (the net moves a boxed guard at 30 s and not before, with "No path"; it leaves a
guard at its post, dozing, eating, fighting; a Mature courier with no way up hands its request back, a Fledgling climbs to
the low loft and delivers; Recall through the packet's codec and handler: a neutral stranger refused, the owner who
manages huts and a second owner without the rank allowed). Not covered by GameTests: a rider, the real window's button
and hover, the climb and the doors as players see them.

### MineColonies' path finder for colony jobs (0.11.6, 2026-12-09)

Seen on the live server (HiddenSpikeTrap's colony, courier Link, 2026-12-09): 17 stuck-net moves in two hours and three
requests handed back with "no path" (to her farmer hut, guard tower and cowboy hut, from 34 to 39 blocks away, once
from open ground with nothing around). The player found that a small push freed it.

**Cause.** The job walk's search (`JobWalker`) had 1024 nodes (four times a follow range of 16). Across her colony a
walk of 30 to 40 blocks ran out of nodes. A path that did not reach was kept only for a target more than 40 blocks away;
nearer, the search running out counted as a dead end: "No path", standing still, the net after 30 s. A push changed the
start and the next search went differently. Second: vanilla's evaluator calls the top of a fence ground, level with a
hay bale or a rack beside it. In her farm pen (hay and racks against the fence) the walk went up onto the fence and stood
there (two of the stuck spots).

**As built.** A drekki at a colony job walks with MineColonies' own path finder and movement
(`compat/minecolonies/ColonyNavigation`, a `MinecoloniesAdvancedPathNavigate`; MineColonies' raiders use the same class,
so it takes any mob), as its citizens walk. Only while MineColonies is loaded and only at a colony job (couriers, guards):
a hatchery's drekki, a follower, a Create job, a wild or hostile one keep their own navigation. The swap is
`DrekkiEntity.syncNavigation` (the drekki's own navigation and move control are kept and come back off the job; a
navigation that cannot be made leaves its own, with a warning).
- Plans: MineColonies' path job with the citizens' search range (100). Its plans are made off the server thread.
  A walked plan that stops short is planned again while each plan brings the drekki nearer (a long way is several
  plans); else it works from where it is when within its slack (a courier 5, a guard 8); else "No path" (searched again
  after 5, 10, 20 s), with one log line: `[drekki job] <name> no way to <target> from <spot> (...)`. MineColonies' own
  "the plan reaches" is not read (it is looser than a drekki's reach). A plan it was moved off (the net, Recall, a push)
  or one that is not its own is planned again, never read as no way.
- A courier hands over, takes and empties from 5 blocks (`CourierWork.WORK`, was 4), the same as its walk's slack, or
  anywhere inside that building's corners within 7 blocks of its hut block (MineColonies' own work-in-building distance,
  `WOKR_IN_BUILDING_DIST`; its citizens walk to a building with `walkCloseToXNearY`): her warehouse's hut block has no
  standing spot within 5, and the drekki stood there with "No path" and its load.
- When MineColonies makes no plan at all (a plan of one node), in this order, once a target: a step off the perch it
  stands on (free standing ground within 2 blocks across and up to 3 down, never up, nothing solid between, nearest the
  target; `stepOff`, logged `set down at`), as a player's push frees it (on her pen's fences and on Domum Ornamentum posts
  by a house wall MineColonies plans nothing); then by way of its own hut (MineColonies' plan, logged `by way of its
  hut`); last, one JobWalker search for a first stretch that brings it nearer, walked by MineColonies' movement (counted
  as the fallback). A drekki on a fence or a wall steps off before any plan.
- The swap happens at once on hire and dismiss (`setColonyWork`, `setStaying`) and on every tick after a load, so a drekki
  employed in an older save takes MineColonies' navigation when it loads; its job, bag, health and ranks are untouched
  (`test/ColonyNavTests`). A dismissed drekki gets its own navigation and move control back.
- Doors, fence gates, trapdoors over a ladder shaft: it opens and shuts them itself (JobWalker's Doors, inside its
  colony's land only), as before. Ladders: MineColonies' movement climbs them.
- Its stuck handler never breaks or places a block and never teleports; the drekki's own net (30 s) stays the last step.
  (0.11.7: not while it is settled where its job wants it; see "Colonists pet patrolling guards again".)
- On a fence, a wall or a fence gate with no plan from there: it is first set down on free ground beside it (a push).
- Fallback (`JobWalker`, the walk without MineColonies' navigation): 16 times the nodes (4096); a search that ran out of
  nodes and came nearer is a first stretch at any distance; never onto a fence, wall or gate top.

Changed expectations (JobWalker's walk did otherwise): a Mature too tall for a low loft now delivers from the ladder
within its reach of 5 (or hands the request back), never under the roof; a guard too tall for a tower top waits below
within a guard's reach of its post (not exactly at the ladder's foot). Tests of JobWalker's walk itself (gates and
ladders in its evaluator, a far target, a path's short end) set `ownWalkForTests` and keep testing the fallback.

**Tests.** `test/HavenColonyTests` (namespace `rancher_haven`, `./gradlew runGameTestServer -PhavenTests -Psprint` with
the colony jars): her colony's blocks (template `haven_colony`, from the server's region file, blocks of mods the test
server lacks replaced by vanilla ones of the same shape), every hut at its place. A courier does pickups at six huts,
20 loops each plus every live stuck spot three times, from random starts; a guard patrols six points round her huts,
20 loops with moved points. 0.11.5: courier 0 of 12 rounds, the three live "no path" spots all again; guard 8 points,
11 "No path". `test/JobWalkTests`: a courier through a closed gate, up a ladder (Mature, Fledgling), and out of a pen with
hay against its fence (never on the fence). `test/LayoutSceneTests` (same namespace): the same courier and guard loops
round MineColonies' Medieval Oak warehouse and on a hilly layout (stairs up a plateau, a house with a closed door, a pen
with a closed gate, a tower top only a ladder reaches), and a MineColonies citizen and a drekki guard sent to the same
hill points. Every scene and every colony-suite test fails when a working drekki walks without MineColonies' navigation
or the JobWalker fallback is used (`WalkTestKit.takeFallback`), except the tests of the fallback itself.

### Decorative MineColonies graves (Shane, 2026-12-21: "the same for minecolony tombstones - craftable and in jei")

MineColonies 1.1.1368 (read in its code) has two grave blocks, each with an item in its own creative tab (so in JEI) and no recipe:
`minecolonies:blockminecoloniesgrave` (a block entity with 54 slots, block state `variant` default or decayed) and
`minecolonies:blockminecoloniesnamedgrave` (a headstone whose block entity holds text lines, "Unknown Citizen" when none).
Neither has a loot table: mined, both drop nothing (a grave drops what it holds). A citizen's death in its colony places
a grave and lists it in the colony's grave manager; only listed graves decay (12000 per stage, 500 a colony tick: fresh,
decayed, then gone with its items) and only listed graves get a gravedigger's work. One placed by hand is listed nowhere:
it never decays and no gravedigger sees it, but it is a 54-slot storage, always fresh (placing sets the default look),
lost when mined, and a hand-placed named grave reads "Unknown Citizen". So the pack's own items are not good decoration.

As built (`compat/minecolonies/graves`, registered only with MineColonies loaded): our own blocks drawn with
MineColonies' models (referenced, not copied; one item model of our own for the decayed look, MineColonies' display
transforms over its decayed block model). No block entity and not MineColonies blocks, so no colony lists them, they
never decay, no gravedigger works on them, they hold nothing and stand anywhere, in a colony or not. Real graves are
untouched.
- Decorative Grave (`rancher_companion:colony_grave`): polished andesite above the left end of a row of three polished
  andesite slabs. Fresh or decayed (block state `decayed`, on the item as BLOCK_STATE), swapped by crafting it alone, as
  the crafted tombstone. Underfoot only its low floor (MineColonies' grave has no collision at all).
- Decorative Named Grave (`rancher_companion:colony_named_grave`): three polished andesite slabs, polished andesite in
  the middle, three slabs. One look. Its plaque (0.13.3, `NamedGraveBlock`, `NamedGraveBlockEntity`; our own block
  entity, not MineColonies') holds up to 2 lines of 20 characters, drawn as MineColonies 1.1.1368 draws its named grave
  (`client/GraveRenderer`: same offset per facing, scale, color 0xDCDCDC00, no shadow); an empty plaque stays blank. An
  anvil-named item places with its name, wrapped onto the two lines; mined, the item keeps the lines and shows them as
  its name (a new anvil name wins). A click by its placer, or by anyone the spot's claims let build there
  (`ranch/BuildRights`: adventure mode and spawn protection, FTB Chunks' block-edit answer, MineColonies' Place blocks
  right with colony protection on), opens a two-line text window in the name popup's look (`client/screen/GraveScreen`;
  Enter or Done keeps, Escape or Cancel drops); anyone else's click does nothing. The server checks reach and the right
  again, strips formatting codes and control characters and cuts each line (`GraveEdit`, `net/GraveText`: at most 2
  lines of 64 characters on the wire, optional, so older games join). Saved with the block (a chunk, Carry On and Create
  contraptions carry the tag); pistons leave it in place (a block entity); Create schematics print it without its text,
  as every other block entity of this mod. A grave placed before 0.13.3 has no block entity saved: the game makes an
  empty one, with no placer, on first use. Key hint: haven-create-ui-ux 1.7.11 shows Edit name where
  `NamedGraveBlockEntity.editHint` says so (its placer; anyone able to build on a grave no one placed): the client
  cannot see claims.
- Mined, each drops itself with its look. Both in the creative tab and JEI, with the recipes and the swap.
- GameTests `test/GraveTests` (namespace `rancher_graves`, `./gradlew runGameTestServer -PgraveTests` with the colony
  jars in `run/mods`): recipes, swap, placing and mining, and three days of game ticks at sprint speed in a colony with a
  graveyard and its undertaker beside a real grave from a citizen's death: ours stay as placed and are never listed.
  A GameTest colony has no member near, so it is inactive: that test runs MineColonies' grave tick itself. The live
  colony is `./gradlew runSelfTestCrafted` (`client/SelfTestCrafted`, JEI and the colony jars in `run/mods`): JEI's
  recipe views, both tombstone looks placed, and the graves in a colony 300 blocks off with a player near, its
  gravedigger and a real grave, through `tick sprint 72000` (three days on the clock). Measured 2026-12-21: 18 of 18
  steps, ours as placed and never listed, the real grave gone; no burial seen (a level 1 graveyard with no built
  structure).

### Colonists pet patrolling guards again (0.11.7, 2026-12-11)

Shane: colonists petted working drekki before; since 0.11.6 they seemed not to. The affected player: her courier is still
petted, her guards are not.

**Measured** (GameTest scenes, the same probe on 0.11.5 and 0.11.6, 20 ticks a second, idle citizens, the citizens' rest
after a pet cut to 10 s; each citizen finds, walks and pets on its own):
- her colony's blocks (`haven_colony`), a guard on her six manual patrol points, 24 citizens, 10 minutes: 0.11.5 23 walks,
  23 pets, 0 given up; 0.11.6 16 walks, 10 pets, 6 given up. Each give-up: the guard still walking, the citizen never
  nearer than 2.4 to 3.9 blocks in its 30 s (a pet needs 2.2). The guard stood still 33 % of the time on 0.11.5 (at
  patrol points about 5.5 s at a time, between points 5 or 10 s) and 2 % on 0.11.6 (longest 2 s).
- open flat ground (a guard with far patrol points, a courier on rounds, a stable's drekki at home): no difference
  (guard 19 of 19 against 22 of 22, courier 22 of 22 against 19 of 19, stable all petted); MineColonies' path thread
  was idle in every scene (not a cause).

**Cause.** A guard's patrol (`ColonyGuards`, unchanged) never waits at a point: within 3 blocks it takes the next one.
On 0.11.5 it stood still anyway, because its walk paused: a path was planned again only every 5 s, and a dead end
waited 5 or 10 s ("No path" back-off), which were also the stuck spells 0.11.6 removed. On MineColonies' navigation
(0.11.6) it walks without a pause, and a citizen walking to it (MineColonies' `walkToPos`, planned again each time the
guard moves to another block; 524 plans in 10 minutes) did not close the last blocks in her lanes. A courier stops at
every hut and at the warehouse, so it is still petted.

**As built.** A working drekki (courier or guard) waits for a citizen coming to pet it: from the moment that citizen sets
out (it looks within 16 blocks; the wait holds while it is within 18), its job walk stands (it looks at the citizen) for at most 10 s per pet; then it goes on whether or not the
pet happened (`CitizenPets.awaited`, checked in `ColonyWalk.go` before the walk counts as asked, so the stuck net does
not count the wait). It is the one walk every colony job uses, so it covers both colony roles (`ColonyRules.colonyRole`:
courier and guard; there are no others). Courier: its walks to a hut, back to the warehouse with its load, to the
warehouse when idle and to its bedding at night wait; the load stays in its bag and the hand-over follows. Guard: its
patrol, guard-position, follow and mine-patrol walks wait; never a retreat at low health or a rally
(`ColonyWalk.goUrgent`), never with an attack target, asleep or dozing (`CitizenPets.willing`); a citizen already on its
way to a drekki that starts a fight ends its walk without a pet. MineColonies' navigation stays.

**A guard at its post left it** (the player, 2026-12-11: her guard Rosey guards one spot, by her tower at 3702 70 -1904,
and is not petted either). Measured on her blocks (guard task GUARD, its guard position her spot, 24 idle citizens, 20
ticks a second, 5 minutes): 0.11.5 moved 1 % of the time, 12 block changes, always within 2 blocks of the spot; 0.11.6
moved 23 % (222 block changes; with the hut block as its guard position 55 %, 636), on straight walks of 20 to 40 blocks
north, east, south or west and back. Cause: MineColonies' stuck handler (`PathingStuckHandler`, on our navigation since
0.11.6) checks every 10 ticks while the navigation holds a plan; our plans set no safe destination, so its "near the
goal" reset never applied, and a drekki standing where its job wants it (with the finished plan, or nudged off its spot
by passing citizens and walked back) counted as stuck: after a few checks its "move away" step sent it 20 to 40 blocks
in a direction that turns each time. Pets in that 5-minute scene (citizens' rest cut to 10 s) were not lost (18 of 18),
so the lost pets at her post are inferred, not measured: a guard that is away or walking when a citizen looks (each
citizen looks 0.25 to 0.75 of a day apart) loses that chance. As built: MineColonies' stuck handler runs on a drekki as on
0.11.6 except while it is settled (`ColonyNavigation.DrekkiStuckHandler`): settled is where its job wants it (ColonyWalk
says THERE or NEAREST), a second in which its job does not ask it to walk (a courier handing over at a hut, a guard at
its post), or a wait for a pet; a settled drekki gets a fresh handler, so its stuck level starts over and the move-away
never starts from standing at its place. A walk that is THERE also drops MineColonies' finished plan. Walking, or standing
with No path, it is 0.11.6's handler: her courier's rounds need it (147 rounds: 0 stuck-net moves with it; 12 from round
45 on without it, or with only its first steps, or with it only while a plan is walked: from those starts MineColonies'
plans came back empty, and the handler's steps on a drekki with no plan are what moved it on). Then ColonyWalk's own
steps (step off a perch, by way of its hut, the fallback stretch) and the 30 s net, as before.

Standing cases, each with its pet pause and the stuck change: a guard at its guard position (GUARD), at its follow
distance (FOLLOW), at a patrol point (it takes the next one at once), a courier waiting by the warehouse (no request) or
working at a hut or the warehouse (within its reach), a courier at its bedding at night, a drekki dozing or eating (it
does not walk, no pause needed; a dozing one is not pettable). None of them has a MineColonies stuck step any more.

**A drekki a citizen cannot stand beside** (found by `citizensPetHerCourierOnRounds` on the final build): her courier
stood inside her warehouse, and the citizen's walk stopped 2.5 blocks from it for the whole 30 s (its path still
"following", the drekki standing): a pet needed 2.2. Since 0.11.7 a citizen also pets from where its walk stalled (no
nearer for 2 s) when that is within 3.5 blocks and it sees the drekki. A guard at its post by a wall or a courier in a
hut's corner is such a spot; this may be what her guard at its post met, but it is not measured there.

**The live measure** (0.11.7; her guard at a post was not reproduced as lost pets): INFO lines prefixed `[drekki pets]`
in the server log (logger `rancher_companion/colonies`). When a citizen sets out to pet a drekki of a stable or at a
colony job: the citizen (name, id, colony), the drekki (name, the first 8 characters of its DrekkiId, its role: courier,
guard or stable) and the distance. When the walk ends: petted (after how many seconds), given up (after 30 s: the
distance, the nearest it came, whether the drekki was walking, the citizen's AI state, its path result), stopped (the
drekki is gone, asleep or in a fight), or MineColonies took the citizen (its new AI state). And when a citizen looks and
finds such a drekki within 16 blocks that it may not pet: the reason (in a fight and its target, asleep or dozing, a
ghost, resting or another citizen on its way), once per drekki per 5 minutes. A citizen walks at most every 0.25 to 0.75
of a day, so a colony writes a few lines per citizen per day. Test: `ColonyJobTests.petWalksAreLogged`.

**Tests.** `HavenColonyTests` (rancher_haven): `citizensPetHerGuardOnPatrol` and `citizensPetHerCourierOnRounds` (24 idle
citizens along her lanes, 20 ticks a second, until 8 pets with at most one walk given up (a citizen whose own way is
blocked: one stood 4.9 blocks off a waiting courier); with the pause off the first give-ups came at once: the guard 4.5
blocks, the courier 2.2 blocks nearest, while the drekki walked on), `herGuardStaysAtItsGuardPosition` (task GUARD at
her spot, 24 citizens about, 5 minutes within 5 blocks (its reach of 3 and a nudge); 0.11.6's handler: 52 block changes, 21.3 blocks away, fails; with
the fix 7 block changes, 2.4 blocks), `herIdleCourierWaitsByTheWarehouse` (no request, within 7 of the warehouse hut;
passes on 0.11.6 too: 1 block change). `ColonyJobTests.aFightingGuardDoesNotWaitForAPet` (colony run): a citizen on its way
stops when the guard starts a fight, no pause, no pet.

### Haven Compat's enderman switches for drekki guards (0.11.7, 2026-12-11)

Haven Compat 0.52.0 (`guards/GuardEndermen`, `guards/EndermanRule`) splits MineColonies' Enderman row in the guard mob list
in two. The list is an ignore list: `minecraft:enderman` in it = "Enderman (Hostile)" off; the id
`haven_compat:enderman_unprovoked` in the same list = "Enderman (Unprovoked)" on (absent by default). A drekki guard
(`ColonyGuards.fair`) follows the same rule when the mod `haven_compat` is loaded (a ModList check and a plain id, no
dependency): a provoked enderman (a target, angry, creepy, or hit recently: `getLastHurtByMob`) is fair when Hostile is
on; a calm one only when Unprovoked is on; a fight it already has goes on when the enderman turns calm or provoked
(Haven Compat's `EndermanRule.attack`, copied). Without Haven Compat nothing changes (a calm enderman is fair when
`minecraft:enderman` is not ignored): nobody could turn the switch on. Its own attacker it fights as before. Test:
`ColonyJobTests.aGuardFollowsTheEndermanSwitches` (a test seam counts Haven Compat as loaded).

### Pup diet pick (Shane, 2026-12-07)

Asked: "diet selection should probably be a universal feature and not just for colony stable building ... it should
default to random", and for the stable: "If random we shouldn't just grab seeds." As built:

- **Who and when:** any pup (stage 1), at a hatchery, a Drekki Stable or out with its owner; no MineColonies needed. Its
  owner, or a player with **Breed** on it (`ranch/Access`, every permission mode), picks it. A loan gives Care and Handle
  only, so a borrower may not (a borrower who also holds a Breed grant from the owner may: the grant is the owner's
  choice). The pick can change, or go back to Random, any number of times until the pup grows; then the control is
  gone and the diet line reads "Diet: <name>" as before. A ghost pup has no control (its screen is read-only).
- **Random** (the default; every older save, and any value out of range): today's rules. Any trough with food, any food
  by hand, and what it eats most decides its diet when it grows (a tie at random, no meals at all a random diet).
- **A pick** (Raw, Cooked, Seed or Root; `look/Diet`): the pup eats only that diet's food. By hand other food is refused
  with the action bar's "Eats <diet> food only", as a grown drekki's refusal; at troughs it uses only troughs of that diet,
  as a grown drekki of that diet does (home, out with its owner, and an employed one's meal from its base). When it
  grows, its diet is the pick, whatever it ate before the pick (its meal counts are ignored), and the pick is cleared.
- **Trough choice is unchanged:** a hungry drekki lists every free eating spot of every trough it may use and takes one
  at random, all spots alike. A pup uses only the front spot, so each trough segment is one spot: on Random, the chance
  that a meal is a diet's is that diet's share of the free usable trough segments (two Raw troughs and one Seed trough:
  2 in 3 Raw). No diet is favoured by the mod; the layout of troughs and the food in them decide.
- **The screen** (`client/screen/DrekkiScreen`, `DietIcons`): on a pup's Details tab, in the diet line's place,
  "Diet:" then five 11 px cells: a die (Random, drawn in the mod's pixel style) and the four trough plaque foods
  (porkchop, cooked chicken, wheat seeds, carrot). The current choice has the green rim the stance buttons use; hover
  rims a cell in thread color and shows its name and one line of what it eats ("Eats only raw meat and fish. Raw is its
  diet when it grows"). A viewer who may not pick sees the cells dimmed and the reason in red on hover ("Picking its
  diet needs Breed", or for a borrower "Lent: only its owner picks its diet"). The client greys by the groups the server
  sent when the screen opened (`DrekkiMenu.viewerGroups`); the server decides.
- **The roster:** a pup's row shows its pick's icon (the die for Random) among the row's icons, its name and food on hover.
- **Network:** the pick is a `DrekkiMenu` button (vanilla's container button packet, ids 20 to 24): no new packet, and a
  server without the feature ignores the ids. The pup's screen reads the pick from the drekki's synced trait view (an
  extra key in an existing synced tag, which an older game ignores). The roster's marks come in a new optional packet
  (`net/PupDiets`), sent with every hatchery view; a game without it shows no marks. The screen shows the five cells only
  when its connection has that packet's channel (`DietPick.shown`): against an older server it shows the plain line
  "Diet: Open" (final pass review, finding 5: the cells were drawn there and did nothing).
- **Saved:** `dietPick` in the drekki's Life (absent = Random); no migration.
- **Drekki Stable** (`StableFood.needed`): a grown drekki counts for its diet, a pup with a pick for its pick, and a pup
  on Random makes every diet needed, so the rancher keeps all four troughs stocked, one diet each, by the usual trough
  filter rule (the trough's own foods first, then any food of that diet the colony has; the request stays open for the
  player only when the colony has none of that diet). A diet the colony lacks leaves its trough empty with its one open
  request; the other troughs fill as ever. The old rule "a stable of pups alone asks for Seed food" is gone.
- Tests: `test/PupDietTests` (the screen opened by the real click, the pick through the server's button packet handler,
  hand feeding by the real interaction, the trough filter; who may pick; an old save), `test/PupDietStableTests` (colony
  run: needed diets; the real rancher with no cooked food in the colony fills the other three troughs). In game:
  `./gradlew runSelfTestDiet` (`client/SelfTestDiet`).

### Courier bags by stage (Shane, 2026-12-07)

"Fledglings should be able to be couriers as long as they have a satchel. Mature need saddlebags to be couriers." As
built (`ranch/ColonyRules.courierBag`, asked by the hire, `ColonyJobs.whyNot`, and the hut's Drekki tab):

- A Fledgling courier needs a Drekki Satchel on; a Mature courier a Saddlebag (any tier). A Mature wearing a satchel is
  refused: the tab's label reads "Needs a saddlebag" (its hover says why), the refused click says it in chat. No bag:
  "Needs a bag", as before. The bag must still be empty at the hire.
- Only the hire asks. A Mature hired as a courier with a satchel before this rule keeps its job until it is dismissed
  (the colony's sweeps never asked about the bag), and a Fledgling courier that grows up at work keeps its satchel and
  its job; neither can be hired again that way.
- The rancher's equip ladder already matches (`stable/RancherGear.bagFor`): a satchel at Fledgling, a saddlebag at
  Mature (iron from stable level 3, gold at 4, diamond at 5). It fills only an empty bag slot of an employed courier.
- Other jobs: guards have no bag rule; Create's seat jobs (conductor, stock keeper's seat: `compat/create`) have none.
  Unchanged.
- Tests: `test/CourierBagTests` (colony run, through the hut window's hire path).

### Anyone may pet (Shane, 2026-12-07)

"Also anyone can pet a drekki without permissions." As built: the pet gesture (a sneak click with an empty main hand
on a live drekki that is not a ghost; `DrekkiInteract.petGesture`) asks no permission, for any drekki anywhere (home,
out, lent, at a plain hatchery or a Drekki Stable, in every permission mode). An employed drekki is petted by the same
sneak click, by every player (since 0.11.8; before, a player with Handle got its screen and could not pet it: Shane,
2026-12-11, "i cant pet a mail courrier drekki that is employed"). Screen or pet, never both (final pass review,
finding 1: `OwnClicks` let that click on to the drekki's interaction, a screen and a pet in one, and undid Create's
cancel on a seated worker). At work the pet is done in the first click event, before Create's handler
and any claim (`DrekkiInteract.onEntityInteractSpecific`); `OwnClicks` lets through only a click on a drekki with no job. Everything
else in Care still needs Care: hand feeding (which heals), opening and filling a trough. On claimed land (FTB Chunks,
MineColonies) `OwnClicks` lets that exact click through the claim's cancel for anyone, and nothing else: a click with
anything in hand, a plain click, a name tag or a lead stays cancelled. Recently pet only starts over (an hour from the
last pet), so many players petting add no more mood than one. Tests: `test/PetTests` (a stranger pets and does not
feed; a stand-in claim lets only the pet through; at work, by the server's packet handler: Handle opens the screen only,
a stranger pets only, with and without a stand-in Create seat cancel), `test/PetColonyTests` (a neutral player at a stable),
`FtbModeTests.aStrangerPetsOnAClaimedChunk` (FTB run: the real claim's cancel).


### Fixes from the Haven pack test, 2026-12-07 (as built)

- **E1, a guard wedged by a hut block at a gate:** MineColonies' hut blocks say they are pathfindable (for their
  citizens), so a job walker's path search took a hut block beside a gate for open ground and cut the corner past it;
  the guard stood wedged, the gate stayed open, and the tab showed no "No path" (the path still "reached"). Now, for a
  colony job's walker only (`JobWalker`, `DrekkiGoals.PenNodes`): a block the search calls open that stands taller than
  a step where the body passes is blocked; a diagonal step is kept only when both corner cells fit its hitbox, and never
  into or out of a door or gate cell (a gate is met straight on); a walk that cannot reach is never left standing in a
  door or gate (`ColonyWalk.offGate`); a door or gate it opened is closed once it stands beside it with no path left
  (before, standing within 0.3 of it kept it open). A post it truly cannot reach and that is beyond a guard's 8 block
  slack shows "No path" and is caught by the stuck net, as before (`JobNetTests`). Guards' random doze is off in the
  GameTests (`ColonyTestKit.clearStale`): it made the walk and net tests fail about one run in four; the doze tests doze
  on purpose. GameTests `JobWalkTests.aGuardPasses{AHutBlock,Stone}{North,South}OfTheGate`, `aGuardWithNoWayInLeavesTheGateClosed`.
- **E2, the hut tab's candidate line:** "Bring your drekki within 5 blocks of the hut block" (cut at the window edge, a
  sentence in a window) is now the label "No drekki near"; the distance is on its hover.
- **E3, the hatchery picker's name:** the default "Drekki Hatchery" and a 16-character name show whole: a name too wide
  for the button at the game's text size is drawn at the mod's small text size (`Art.nameFit`, as the permissions
  window's small text); only a name too wide even then ends in "...", with the full name on hover. The list's rows cut
  with "..." and show the full name on hover too.
- **C, the trough window's link line:** a label centered on the window's own wood (the strip keeps its height between
  the food well and the inventory; `tools/screen_textures.py` no longer draws a well there), "Linked to <name>" or "Not
  linked"; a long name ends in "..." and stays centered, the full name on hover.
- **B, the Drekki Stable's hut block:** a rancher's work table in the style of MineColonies' hut blocks
  (`tools/hut_model.py`): a rancher-planks top on rancher-beam legs, a shelf with a straw bale and a feed sack, and on
  the top a straw nest holding an egg (cubes), a grooming brush, a closed ledger and a small feed trough with an iron
  scoop. Only this mod's textures, all opaque (solid render: the old flat egg sprite drew a black square). It turns
  with the block's facing as before; the item uses MineColonies' hut item transforms.
- **G, mounting a sitting drekki (2026-12-07):** a drekki told to Stay kept its sit pose under a rider and slid along on
  folded legs (the pose rule was "told to stay or on a seat"; also in 0.9.7). Now it sits only with no player riding it
  (`DrekkiEntity.sitsDown`): mounted it stands and walks; the Stay order is not changed by riding, so off its back it
  sits again where it is left (its Stay spot moves there: "Where it stays"), and one on Follow follows. A sleeping drekki is woken by the mounting click (as before:
  the click ends its sleep loop) and is ridden standing. Riding speed and steering are the rider's game's and were not
  affected.
- **H, traits at jobs:** see `stable-shots/reports/traits-at-jobs.md` (no change in behavior): nothing is learned at a
  job; the drekki's own and area traits work there; owner-help traits only with the owner within 10 blocks; rider traits
  and the whistle-order traits (Provoke, Marked) do not. `test/GuardTraitTests` documents the fight traits.

### Final pass review fixes (2026-12-07, as built)

Each is described in its own section above; the GameTests go through the real path (the server's interaction packet
handler, the block's removal, the dismount event, the colony's guard tick, the roster's save and load):

1. An employed drekki's sneak click: screen or pet, never both (`PetTests.atWorkEveryJobPetsOnSneakAndOpensTheScreen`).
2. A broken or replaced breeding hatchery drops its tonic; a carried one keeps it until put down
   (`HatcheryGoneTests.a{Broken,Replaced}BreedingDropsItsTonic`, `aCarriedBreedingKeepsItsTonicUntilPutDown`; the carry
   tests now keep the carried save and put it down again, with a mentor in the setup).
3. A base a removal took stays cleared through a restart; a 0.9.7 save still migrates
   (`ReviewFixTests.aBaseARemovalTookStaysClearedAfterALoad`).
4. No doze in a gate (`LateReviewTests.aGuardDozesNeverInAGateItHolds`, colony run, every doze roll forced).
5. The diet pick only with a server that has it (`ReviewFixTests.theDietPickShowsOnlyWithAServerThatHasIt`).
6. The diet refusal before "Not hungry" (`ReviewFixTests.theWrongDietIsSaidBeforeNotHungry`).
7. Off a staying drekki: its Stay spot is where it stands (`ReviewFixTests.offAStayingDrekkiItStaysWhereItWasLeft`).

## Mail (Shane, 2026-12-08; 0.11.0)

Shane's decisions:
- A **courier drekki** carries the mail (required). One courier per mailbox, hired at the mailbox: a Fledgling with a
  satchel or a Mature with a saddlebag (the colony courier rule). While hired it is tied to the mailbox: no check out or
  other job until dismissed; it eats from the linked hatchery's troughs (since 0.11.2 its own home hatchery's: see "Every
  mailbox is everyone's").
- No limit on how many letters go out at once. Delivery time by the courier's Speed rank only, distance not counted:
  S 1, A 2, B 3, C 4, D 5 minutes.
- A **mailbox** links to the owner's nearest hatchery and is tuned as a trough is (hold the item, right-click a
  hatchery; glint; crafting it alone clears it). Removed in 0.11.2: no link, no tuning ("Every mailbox is everyone's").
- All of a player's mailboxes show that player's **one mail list**. Access: the owner, and a new **Mail** group in the
  Permissions window (a partner reads, collects and sends). Replaced in 0.11.2: every player reads their own mail at any
  mailbox, the Mail group is gone ("Every mailbox is everyone's").
- New mail: a marker floats over the mailbox in the mod's own style, and the model changes (the flag goes up). Chat:
  "<sender> sent you a letter" when it arrives while the recipient is online; on login one line with the unread count.
- A mail holds a letter and 3 item stacks. The sender can take back mail the recipient has not opened. Unopened mail
  goes back to its sender with its items after 7 real days.
- Sender's view: the courier runs off, fades to nothing, ends in a poof. Receiver's view: the sender's courier poofs in
  at the same distance, fades in while running to the mailbox, stays a moment, runs back and fades out.
- A received letter shows "Delivered by" and the courier: a click opens the read-only details popup (tombstones' one).
  Since 0.11.18 (Shane, 2026-12-20) no View button: "Delivered by" and the courier's mini model (the bar's own courier
  box, following the pointer); on hover its name and "Click to view", a click opens the popup. Delete and Reply sit at the
  bar's right edge.
- Lore: "The Benefactor" (who supplied the traders with eggs) writes once, when the player first places a mailbox. It is
  the only lore mail for now; the data keeps a sender id and a letter id (text from lang) for more later. Since 0.11.6 the Benefactor also writes the repopulation letters (see "The Benefactor's repopulation letters").
- Three views: **Inbox**, **Sent**, **Quest** (a filter: lore mail only). Inbox and Sent mail can be deleted once it
  holds no items. Lore mail is never deleted, only archived: out of the Inbox, still in Quest. Player mail cannot be
  archived.
- Job hat: a hired courier with no hat wears a new **News Cap**, as Create's job hats work. The cap joins the
  wandering trader's hats, and the trader stocks at most 2 of each hat (was 3).
- Not now: daily request pools, release rewards, the adventure board.

Decided by Claude where the design was silent (for Shane to confirm):
- **Addressing:** the compose view's "To" takes a name through the name popup Lend uses; a player online or one who has
  joined this world (Add player's rule). A player with no mailbox can be mailed: the mail waits in their list and shows
  when they place one (the To hover says "No mailbox yet"). The owner cannot mail themselves.
- **Sending** needs a hired courier at this mailbox (else Send is grayed, the reason on hover). A courier already out
  does not block another send: each mail has its own timer from the courier's Speed rank when sent. The run-off plays
  when the courier is at the mailbox; it comes back when the trip it left on ends.
- **Timers** count server game time (they pause while the server is down) and are saved with the mail and its items.
  A courier dismissed, dead or its mailbox broken while mail is in flight: the mail still arrives (the courier's look
  and name are copied onto the mail when it leaves).
- **Opened** = the recipient's side opened that letter in the window. Recall (Sent view) works until then: the letter
  comes back at once, into the sender's Inbox marked Returned, with its items. The 7 days count wall-clock time (a saved
  timestamp), also while the server is down; the returned letter lands in the sender's Inbox, unread. Returns go in even
  past the Inbox cap (items are never lost).
- **Capacity:** at most 54 mails in a player's Inbox (mail in flight to them counts; archived lore does not); full: Send is
  refused with a hover reason and nothing is taken. Text at most 256 characters, formatting codes removed (names are
  not filtered by the mod, so neither is mail). No subject line.
- **Attachments (0.13.1):** a player's letter holds 6 stacks (the compose slots; before 3). A lore sender's letter (a
  quest's or supply run's report, the Benefactor's, the D.A.G. invite) holds up to 27, the most a quest brings home at
  pay scale 1, so a report is one letter; more loot, more letters, numbered. Each letter saves its own slot count
  ("Slots", absent = 3: letters saved before load as they were). A game a release apart keeps 3 compose slots both ways:
  the server sends the count in the window's open data only when the client has the `mail_take_all` channel. The open
  letter shows up to 3 cells in one row as before; more in rows of six (18 px, an inventory's), two rows shown and the
  rest by the cells' own scroll bar and the wheel over them; "Delivered by" and the courier stay right of the bottom row,
  the text shows two lines fewer. A shift-click on a cell takes every stack (`MailTakeAll`, the same checks as a take).
  An Inbox row shows four small items, then "+N". A rollback to 0.13.0 keeps only the first 3 stacks of a bigger letter.
- **Packet sizes (0.13.2):** 0.13.1 sent every letter of the three views with its whole stacks in one list; 5 letters of
  six 100-page books disconnected their recipient at every open (the frame holds 2 MiB after compression), so the letters
  could not even be deleted. Now the list (`MailList`) carries per letter only who, the state, the slot count, the stack
  count and four light icons (item, count, damage, dye, custom model, potion color, trim, glint: never pages or contents);
  the text, courier and whole stacks of one letter come when it is opened (`MailAct.READ`, answered by `MailLetter` in parts
  of at most 1,000,000 bytes of stacks; a stack bigger than that goes alone when it compresses to 1.5 MiB or less, else as
  its icon). Hard maximums (`MailWire`, held by `MailSizeTests`): the list 500,214 bytes with all three views at 200
  letters, an opened letter's part 1,026,851 bytes. A game without these channels (0.13.0, 0.13.1) gets the old list,
  bounded (`MailSyncs.legacy`, 769,434 bytes at most): the newest 54 letters a view, stacks as item and count only (no
  glint, plain tooltips; taking gives the real item), a report's text over 512 characters as plain text. A placed bag and a
  tombstone send their bag without its contents to the clients near (a bag of 63 books did the same to every player who
  loaded its chunk).
- **Letter read cost (0.13.3):** 0.13.2 encoded every stack of an opened letter on the server thread to split it into
  parts: 831 to 922 ms a READ for 27 heavy stacks, 8 READs a second allowed. Now the server thread only copies the letter;
  one worker thread measures each stack once (kept for that stack) and splits the parts, and the server sends them when
  ready (`LetterSends`). Per window: one job at a time, no resend of the letter it already has, at most 8 MB a second of
  stacks on average (32 MB saved up; only a letter of tens of MB from before 0.13.3 waits). A player's letter may carry
  at most 1,000,000 encoded bytes (one part): Send refuses more with "Too heavy for one letter: send fewer books" and the
  items stay. Six full shulker boxes of ordinary items pass; six boxes of 100-page books (about 50 MB) do not.
- **A drekki's gear on the wire (0.13.3, `item/LightSync`):** the drekki screen's bag slot sent the whole bag (a bag of
  63 books of 100 heavy pages: 24 MB, a disconnect). Now the drekki screen's bag slot and a tombstone window's gear slots
  carry a bag with its contents as item and count only (`BagItem.light`; its tooltip still counts them); the bag's own
  window sends its slots one a packet, a bundle in it as item and count, the books whole (at most one stack a packet:
  about 310 kB for 100 pages a player signed). Entity data, equipment, roster rows, the board's and mail's drekki look and
  carriers never carried the bag's contents. GameTests `test/GearSizeTests` and `test/SophGearTests` (`[gear size]`).
  Not covered: a bag the player takes into their own inventory or cursor goes whole, as vanilla sends any held item
  (a shulker box of books alike); Sophisticated's own window sends its slots its own way, as for a backpack in hand.
- **Item safety:** the list is one per player in the server's saved data; every item move is a server transaction. The
  compose slots are a real menu (shift-click and number keys go through the menu's own rules; closing gives the items
  back); a letter's attachments are taken by a packet (letter id and slot) that empties the slot in the same tick and
  re-sends the list to every open viewer. The mailbox has no item handler (no hopper, funnel or pipe).
- **Permissions** (removed in 0.11.2, "Every mailbox is everyone's"): a seventh group, Mail (read, collect, send, recall, delete, archive), in the grid and the follow
  modes' tiers; off by default, and never for "Everyone else" (as Take out and Owner rights). It is asked at the
  mailbox's linked hatchery (No hatchery while unlinked). Mail alone does not open a hatchery screen. Hiring is the
  owner's, with their own drekki out with them (the colony hire rule); dismissing is a call back: the owner or Take
  out on the courier (as Recall from a job).
- **The courier** stays by its mailbox (told to stay: it sits there; since 0.11.2 on its own Straw Bedding, see "The
  courier's bedding"), shows "Mail courier" on the roster, eats as every
  employed drekki does, from where it sits (one chain, `EatGoal.packMeal`): first its bag, when the bag has a
  Sophisticated feeding upgrade (a plain bag never feeds it), then the troughs of the mailbox's linked hatchery while that
  hatchery is loaded; it never walks to a trough. Food from the hand works as for any drekki. With the linked hatchery
  unloaded and no feeding bag it goes hungry, as any worker away from home. Dismissed or its mailbox
  broken: home to its base hatchery when it has room, else No hatchery.
- **Animations** are client-side puppets driven by one optional packet, shown to players within 48 blocks: never an
  entity on the server, nothing to click, nothing left when a chunk unloads. The run-off is 8 blocks in the freest of
  the four directions from the mailbox (its front first). The real courier leaves the world while away (its record
  keeps it), and comes back at the mailbox after the run-in.
- **Marker and flag:** the flag (a blockstate) is up while the owner has unread mail, seen by everyone; the floating
  envelope marker only by the owner and Mail grantees. Since 0.11.2 both are per viewer ("Every mailbox is everyone's").
- **Breaking a mailbox** drops the plain mailbox; the mail list is untouched (it belongs to the player); the courier is
  dismissed.
- **News cap as a job hat:** Create's job hats are drawn on a bare head and never put in the hat slot; the cap does
  the same (no item is given or taken, so a player's hat is never touched). The item is sold by the trader.
- **Recipe:** Rancher Planks, an iron ingot, a chest and a stick (the post), shaped.
- **Network:** new registry entries (block, block entity, items, menu): 0.11.0 does not join 0.10.1 either way, as
  the stat tonics already did. The mail packets are optional.

### Mail as built (2026-12-08)

- A mail courier cannot be checked out or recalled onto its owner (Check out, Recall from job say "dismiss it at its
  mailbox first"); a call back to a hatchery (the roster's Check in) ends the job like Dismiss. Its death or a missing
  record frees the mailbox (the next look finds no courier).
- The mail window's own hired courier (portrait, name, Here or Away: one click target, "Click to view" on hover) opens the
  same details popup on a click (0.11.18),
  for a viewer the hatchery screen lists it to (`Access.anyOn`); other viewers get no ranks, rare blood or traits.
- Benefactor letters (0.11.18, Shane): delivered by Lucy, one fixed drekki (`mail/Lucy`): a Mature Glitch named Lucy in
  Diamond Drekki Barding and Diamond Saddlebags dyed full black, awake rare blood, ranks Power B, Speed S, Toughness A,
  Stamina S. Two eyes (Shane, 2026-12-20): the left Deep, the right Aero (`Astral`, `Astral2`; not the Glitch line's
  End); she has had the Potion of Horizons and holds six traits in this order: Spirit Veil (the bred legendary), Point
  Break (Deep capstone), Live Wire (Aero capstone), Lava Walker, Wings of Hope, Open Road. Never an entity, never on a
  roster, nobody's. Every Benefactor letter shows her (also letters saved before, with or without items: the letter keeps no copy), and she runs the visit to the mailbox as a player's courier does.
- A line's effect (the rare lines' sparkle) shows around the model in every screen that draws one (0.11.18,
  `client/screen/ScreenSparks`, the world's spawn math and envelopes), and around a mail run's display copy. Every line
  with a sparkle, the ghost-bred line too (Shane, 2026-12-20). Action and state particles (dust, wind, breath, guard,
  heal, bursts, a ghost's soul flame) stay out of screens: they are not part of how a line looks.
- The courier's details (its mini model by "Delivered by") show the courier in full (coat, rare blood's star, ranks,
  traits; the Potion of Horizons' slot with its emerald, as a drekki's own details mark it, 2026-12-20) even when the
  reader never had that coat: they saw it at their mailbox. Viewing marks no coat as discovered.
- The window always opens on the Inbox; a letter keeps the view it was opened from; writing shows "New letter" in the
  header. Lore letters without items give the cells' room to their text.
- The raised flag is a plate standing out from the box (3 wide, 2 deep), readable from the front, back and side; down
  it lies along the box.
- Tests: `test/MailTests`, `test/MailSecurityTests` (through `DrekkiNet.onMail`); the follow modes are covered with
  stand-in modes in the normal run (the colony and FTB runs do not have mail tests of their own).
- Shane's changes (2026-12-08, after the first pictures): the roof and bands are the drekki blocks' purple leather and take
  dye exactly as a hatchery or trough (dye in hand, owner only; the shapeless dye recipe per color, which Create
  Connected's fan dyeing also reads; the water cauldron's LeatherWash, which Haven Compat's bleaching recognizes by name;
  the color kept on the item); a Drekki Stable's color does not reach a mailbox (not part of its blueprint). The iron
  knob, hinges and flag arm stay undyed; a cream band keeps the red flag readable on any color. The delivery time hover
  is two lines: "Delivers a letter in N minutes" and "Speed:" with the rank letter in its color.
- The Benefactor writes once a player has both placed a mailbox and owns a living drekki (a ghost, an egg or a borrowed
  one does not count; checked at the placement, at login and once a second), and encloses a plain Drekki Whistle; lore
  mail is archived only once its items are taken and is never deleted.
- Review fixes (2026-12-08): a Sent view keeps at most 54 (when full the oldest copy with no items that its recipient
  opened or deleted is forgotten; else Send is refused); a window gets at most the newest 200 letters per view, so a
  list of any size opens; one sender may have at most 5 letters a recipient has not opened yet; arrival chat lines come
  at most once per sender per 10 seconds ("N letters from X"); names resolve only to players who joined this world, from
  the mod's own name map (filled at login, seeded at the start from this world's player files and the server's local
  cache; never a web request), at most 4 lookups or sends a second per player; one courier visit per delivery (the
  recipient's loaded mailbox nearest them, else the one they used last), at most 6 runs shown at once; a run carries no
  ranks, rare blood or traits; mail never loads a chunk; MailData keeps per-player and courier-trip indexes and forgets
  letters both sides deleted.
- A courier whose mailbox block entity vanished without a removal (Carry On lifts the block entity first) is sent home
  by a sweep every 5 seconds, and the spot leaves the list. A mailbox's owner data counts only when the server recorded
  that owner placing or claiming a mailbox at that spot: a carried, structure or schematic copy starts unowned with no
  link and no courier (its dye stays in its block state; the first real player who opens it claims it). Fake players (a
  Deployer) never claim, own or open a mailbox. Dismissed or called home mid-trip, a courier is home at once and can be
  hired again; its letter arrives on its own timer. A working courier cannot change owner (Take ownership refuses).
- Known limits: the dye recipes give a fresh mailbox (its tuning and name dropped), as the trough's already do: plain
  shapeless recipes carry no components. On a rollback to 0.10.1 a drekki wearing the News Cap item (hat 20) may fail
  there (its hat list stops at 19), and Mail ticks in grants are dropped (0.10.1 masks the group bits).

## Permissions, lending and the stable mentor (Shane, 2026-12-08; 0.11.2)

- **Manage lends** ("Manage permission should allow lending"): a player with Manage on a drekki (by its scope) starts a
  Lend from the drekki's screen, as its owner does. The drekki must be at home, or out with the lender (its owner's own;
  a Manage player's by Take out). The loan stays the owner's: the roster shows "@<borrower>" (hover: "Lent to
  <borrower>"), the owner gets a line "<lender> lent <drekki> to <borrower>". A Manage player cannot lend to themselves
  or to its owner; the usual rules hold (one borrower, online, no drekki out, not in a carrier, not mentoring, breeding,
  resting, at work or a ghost).
- **Who ends a loan** (Claude's choice, the brief's set): its owner (Return home on the roster or its screen), its
  borrower (Send back, or logging off), and the Manage player who lent it, while they still hold Manage on it (the
  roster's house icon shows to them; `Roster.Entry.lender`, saved; `Keep.mayEndLoan`). Another Manage player does not,
  and Take out alone no longer ends a loan through the drekki screen's Return home (the roster already refused it).
- **The 5-block rule:** Lend exists only on the drekki's screen (the hatchery screen has no Lend), so the borrower must
  stand within 5 blocks of the drekki, in the same world, when the lend is confirmed; else "<player> must be within 5
  blocks of <drekki>". The drekki must be in the world (its screen is open on it).
- **Bags** ("taking out inventory/viewing inventory. Manage needs that too"): Manage opens a drekki's bag (the bag
  window, Sophisticated's screen, the open-backpack key) to view, take and put items. A player with only Manage opens the
  drekki's screen (for Lend and the bag; gear stays on without Handle). The bag item comes off for a player with Handle
  only while empty, unless they may also open it (Manage): then a full bag comes off too (they could empty it anyway).
- **Borrowers** (Shane: "It's up to the lender to ensure there are no items they don't want taken in the inventory"):
  the borrower opens the bag (view, take, put) and takes the barding off and puts it back (to repair it); barding taken
  off is theirs to hold, no return. The hat, the bag itself and the saddle stay on. All of it ends with the loan (an open
  bag window closes).
- **Troughs** ("Care should allow taking food out"): Care takes food out of the owner's troughs, as it adds it.
- **Name suggestions** ("Lend and mail player inputs better have auto complete just like chat messages do"): the Lend
  popup and the mail's To popup suggest names as chat does: a list under the field (over it when the screen has no room
  below; rows cut to the room), names that start with the text first, then names that hold it, case ignored
  (`look/NameMatch`); Up and Down pick, Tab or a click completes, Escape closes the list first; Enter and Done keep the
  field as typed. Lend: the players online (the client's tab list). Mail: every player who joined this world (the mail's
  name map plus those online, sent by the optional `net/PlayerNames` when a mailbox window opens).
- **The loan line on the drekki screen** ("Lent by <player>", "Lent to <player>", "With <player>"): drawn small after the
  name on the title row (the name cut with "..." to make room; both in full on hover), every stage and every view. Below
  the mood (until 0.11.2) a Fledgling's or Mature's second row of hearts left it no room, so a borrower never saw who
  lent it.
- **Mentors take two extra days** ("Mentors should take 2 extra days instead of 1"): under a mentor (a drekki, or a
  Drekki Stable's rancher) time passes at stage days / (stage days + 2) of travel: 6/8 with the 6-day stage.
- **The stable's mentor is its rancher:** at a Drekki Stable the mentor panel names the rancher colonist at work (a
  person mark and its name, the name on hover), never a drekki: no Set mentor and no Cancel there (both refused by the
  server). No rancher at work: "None", nothing is raised. A new rancher is named with no player action. A drekki mentor
  saved at a stable before is cleared the first time it is asked. The settings gear works as at any hatchery. The panel
  comes by the optional `net/StableMentor` with each hatchery view; an older game shows the plain panel.
- **The mail marker:** the floating envelope lost its red seal pixel (it read as a face with its tongue out).
- Compatibility: the new packets (`PlayerNames`, `StableMentor`) are optional, the roster's lender flag is a new bit an
  older game ignores; the lender is a new saved value an older release drops (the loan then ends only by its owner,
  borrower or a logout).

### The courier's bedding (Shane, 2026-12-08; 0.11.2)

"drekki hired as a mail courier should sit on drekki bedding within 2 blocks of the mailbox and not be hirable if there
isnt drekki bedding within 2 blocks. it should also not be nudged or collide with other entities, nor should it turn its
head around. it should obey its sleep schedule unless its being sent out." Bedding gone: dismissed (Shane's decision).

- **Drekki bedding** is Straw Bedding. "Within 2 blocks" is Chebyshev distance: at most 2 blocks off the mailbox on each
  axis, up and down too (a 5 x 5 x 5 cube around it). The block must have room to sit: ground under it, nothing solid in
  it or over it.
- **Hire** is refused unless a free Straw Bedding lies in reach: "Place Straw Bedding within 2 blocks of the mailbox
  first", or, when every one in reach is another mail courier's, "Each courier needs its own Straw Bedding: place one
  more within 2 blocks of the mailbox". This is the first check after the owner's and the mailbox's own, so the Hire
  button's hover says it before the drekki's checks. The courier takes the nearest free one (then the one nearest the
  mailbox's front), and that block is its stay spot (saved in its roster record).
- **Each courier its own, reserved** (Shane, 2026-12-08): a bedding block that is a hired mail courier's stay spot (any
  mailbox, any owner) is reserved from the hire until the courier is dismissed, also while it is away on a trip and the
  block looks free. No other drekki takes it as a sleep or rest target: the pen's night sleep (day for night-owl eyes),
  the stroll's pull to bedding, a trail walker's rest stop, a colony courier's bed by its warehouse, and the hire at a
  second mailbox. A drekki on its way there, or already asleep on it when a courier is hired onto it, gets up and picks
  another (`MailCourier.reservedBy`, an index of the roster's couriers rebuilt at most once a second and at once on a hire,
  a move or a dismissal here; `entity/Beds.reservedOther`, asked by `Beds.pick` and `Beds.approach`). The block still
  counts as an anchor of the pen's area.
- **Waiting:** it sits on its bedding (told to stay), facing the way the mailbox faces (Shane, 2026-12-08; it used to face toward the mailbox). The
  rule: the mailbox block's FACING. No look goals; head, body and yaw are held each tick. It is not pushed and pushes nothing: players, mobs and
  other drekki pass into it, and hits give no knockback (`DrekkiEntity.atMailPost`, by the synced job, so both games
  agree). Anything that still moves it (a teleport, a block) is undone at the next second's check.
- **Sleep:** its own bedtime (night; day for a Lunar, Underworld or Deep first eye; none in the Nether or the End), on
  its bedding, set once a second by the mailbox. A send while it sleeps wakes it and it leaves at once; back from the
  trip it appears on its bedding and sleeps again if it is still its bedtime.
- **Bedding gone** (broken, replaced, covered so it cannot sit there, or moved out of reach): when another free Straw
  Bedding lies in reach it moves onto that one and stays hired; else it is dismissed as Dismiss does it (home to its
  hatchery when it has room, else No hatchery; a letter already on its way still arrives on its timer). Its owner gets
  "<name> was dismissed as mail courier: its Straw Bedding is gone." and where it went: in chat when online, else at the
  next login (ranch/Notices). Judged once a second while the mailbox and the bedding's spot are loaded, also while the
  courier is away on a trip.
- **Existing saves:** a courier hired under 0.11.0 or 0.11.1 has its spot beside the mailbox. On its mailbox's first check
  after the update it moves onto a free Straw Bedding in reach, or is dismissed with the same line.
- **Ponder:** the courier scene (`mailbox_courier`) shows the Straw Bedding in front of the mailbox before the hire, says a
  hire without free bedding in reach is refused, and shows the hired courier sitting on it facing the way the mailbox faces
  (`DrekkiEntity.sitView`, a display drekki's pose); it gets up for the run off. The closing line names breaking its
  bedding with breaking the mailbox.
- **Compatibility:** no new synced value or packet; an older game sees the courier sitting and may push it locally for a
  moment (the server puts it back).
- Tests: `test/CourierBedTests` (refused at 3 blocks and allowed at 2 on both axes, a shared bedding taken, no push from a
  mob, a player and a knockback with a player circling it and no turn, sleep by day and night for a Solar and a Lunar eye
  in their own batches, a send from a sleeping courier delivers and it sleeps again on return, bedding gone with another
  free one, an old courier's spot, dismissed with its letter in flight still delivered, and a home drekki at night beside
  a courier's bedding that never picks it or steps on it, also while the courier is out, and may after the dismissal).

## Every mailbox is everyone's (Shane, 2026-12-08; 0.11.2)

Shane's decision: "Instead of letting people share mailboxes, we should make ALL mailboxes interactive by ALL players. Non
owners can't destroy it of course. All mailboxes should access each players mail. All mailboxes should signal to each
player if they have mail too (icon and flag state). The only difference is, if a mailbox isn't owned by the user, that
user can't send mail. But they can receive at any." And: remove the mailbox-to-hatchery link entirely; the courier eats
from its bag first, then from its own home hatchery's troughs (the remote chain Create and MineColonies jobs use).

As built:
- **Open:** any real player opens any mailbox, any owner's, on any claim (FTB Chunks, MineColonies: `OwnClicks` lets the
  block's own use through, as the pet gesture; the held item's own use stays refused). The window always shows the
  viewer's own mail: Inbox, Sent, Quest; they read, take items, archive and delete their own letters there. An unowned
  mailbox (a copy, a command) is still claimed by the first real player who opens it. Fake players (a Deployer) never
  open one.
- **Send:** only at a mailbox the viewer owns (its courier carries the letter). Elsewhere Write is grayed with "Send mail
  from your own mailbox" and the server refuses a send from another's mailbox, a forged packet included.
- **Recall** works at any mailbox (Claude's call): the letter is the sender's, it comes back at once, and the courier's
  trip ends wherever the sender stands (it is home at its own mailbox at once, as before).
- **Owner only, as before:** Hire, dye, breaking. Dismiss stays the owner's or Take out on the courier (as before).
  **Breaking** is now refused to everyone but the owner (it was not guarded before): no mining progress on either side,
  and the server's BreakEvent refuses a creative break; an unowned mailbox anyone may break.
- **The Mail permission group is gone:** no Mail column in the Permissions window or the tiers; the six columns spread
  over the same width. Bit 6 stays reserved: old saves load, their Mail ticks in grants and tiers are dropped on load.
- **Flag and envelope per viewer:** each player sees the flag up and the envelope over every mailbox while they have
  unread mail, and neither while they have none, whoever owns the box. The server sends each player only their own state
  (optional packet `MailFlag`, at login and on every change of their mail); the client draws the flag (standalone flag
  models, turned with the block) and the envelope from it. The placed block's model has no flag. The FLAG block state is
  kept (block state ids must match 0.11.2, or a game one release apart reads chunks wrong) but stays down on the server
  (an old save's raised flag is lowered on load). Without a MailFlag (an older server) and in Ponder, the block state
  decides. The chat line on arrival and the login count stay; they now say "Read it at any mailbox".
- **Delivery:** unchanged. The visit (the sender's courier running up) goes to the recipient's own loaded mailbox nearest
  them, else the one they used last; a recipient with no mailbox of their own gets no visit, and the letter waits in
  their list and shows at any mailbox (the To hover: "No mailbox of their own: they read it at any mailbox").
- **No mailbox link:** no link on placement and no chat line, no tuning a mailbox in hand at a hatchery, no crafting-grid
  clear for it. The courier eats from its bag first (Sophisticated feeding upgrade), then from its own base hatchery's
  troughs (`Feeding.fromHome`, the same chain as every employed drekki), and Dismiss sends it home there, as before. A
  saved `Link` is ignored and dropped at the next save. A mailbox item tuned before 0.11.2 places a plain mailbox (its
  glint stays on the item until placed; the tooltip line is gone).
- **Network:** `MailFlag` is optional. A 0.11.1 game on a 0.11.2 server sees every flag down; a 0.11.2 game on an older
  server draws the old shared flag.
- Ponder: the "Placing a mailbox" scene shows two mailboxes (yours and another's) instead of the link and tuning; the
  courier and receive scenes name the home hatchery and the per-player flag.
- Tests: `test/MailOpenTests` (normal run), `ColonyModeTests.aStrangerOpensAMailboxInAColony`,
  `FtbModeTests.aStrangerOpensAMailboxOnAClaimedChunk`.

## Hidden at the hatchery (Shane, 2026-12-08; 0.11.2)

Shane: "instead of the random icon on the roster before edit, make it an eye toggle for visibility. visible is default.
if not set to visible it'll still be at the hatchery but not in the world. it should still receive hunger and
mentorship growth etc." Its purpose (Shane): to save rendering for drekki that only wander the stable. Player text never
says so; it speaks only of showing or hiding the drekki at its hatchery.

- **The eye:** each roster row of a drekki with a hatchery (not a ghost, not at No hatchery) has an eye right beside the
  pencil (then Return home, Take ownership, a pup's diet pick to its left). Open: visible (every drekki, old saves too);
  shut (a lid with lashes): hidden. Hover: "Visible at the hatchery" / "Hidden: stays home, not shown in the world", with
  "Click to hide it..." / "Click to bring it back into the world" in gray. The same at a Drekki Stable's rows.
- **Who:** its owner, or Handle on the drekki (Handle is "command it"; the server checks it, `Hidden.set`). Without it
  the eye is dim and its hover names the group to ask for.
- **Only at home:** the toggle hides a drekki only while it lives at its hatchery. Out with a player, lent, carried,
  employed (Create, MineColonies, a mail courier): always in the world, whatever the eye says. Its flag stays as set while
  it is away and applies again when it comes home (checked in, called back, off its job, its loan over): it leaves the
  world on its hatchery's next second, with a poof.
- **The eye always toggles** (0.11.8; Shane, 2026-12-11: "the eye icon shouldnt ever NOT work to toggle"): for every
  drekki that belongs to the hatchery (its roster base, as "N drekki in a hatchery" counts them), whatever its job or
  place: out, lent, carried, employed, in another dimension or an unloaded chunk. The click changes the record's flag at
  once (no entity needed); away, the hover adds "Always visible while away" and the chat line says it applies when it is
  home. Before, the eye was dim and took no click while away. Test `HiddenTests.theEyeTogglesAwayAndAppliesAtHome`.
- **Hidden:** no entity (no collision, no sound, nothing to target), still checked in: it counts toward the 20, shows in
  the roster with its name, ranks and info, may be checked out (it appears with the player), transferred, released,
  paired and set as mentor (both run on the roster's records). Show puts it back at the hatchery as a missing drekki is
  put back (one entity; a chunk's old copy is refused while it is hidden).
- **It lives as a visible drekki at home does, no more:** once a second while its hatchery ticks, a copy of its entity is
  made from its record (never added to the level) and runs the same `Vitals.update` (hunger at the at-home rate, mood,
  mentor growth and astral under a mentor or a stable's rancher, Training Day), then, when it wants food, a meal from its
  bag (feeding upgrade) or its hatchery's linked troughs (`Feeding.fromHome`, the employed drekki's path; a stable's
  troughs filled by the rancher count); the copy's save is the record. The hatchery unloaded: nothing, and no catch-up
  after (the gap rule of Hunger). No particles or sounds come from it (a growth's chat line still comes). Breeding
  cooldowns are on the clock as for any drekki. Sleep: it takes no bedding; nothing else hangs on it.
- **The rancher** (Drekki Stable) acts only on drekki in the world: it does not walk to, hand-feed, pet or repair a hidden
  one (a hidden drekki's barding does not wear). It still raises it as mentor, and its troughs feed it.
- **Saved** as `hidden` on the roster entry (absent: visible). Network: three new bits in the roster row's flags
  (`HatcheryModes.Extra.EYE`, `HIDDEN`, `AWAY_EYE`) and a new `HatcheryEdit` op (`VISIBILITY`); an older game ignores
  the bits (no eye), an older server sends none (no eye) and ignores the op. A rollback to an earlier release drops the
  flag: every drekki is visible again.
- GameTests `test/HiddenTests` (normal run), `test/StableHiddenTests` (colony run).

## The Benefactor's repopulation letters (Shane, 2026-12-09; 0.11.6)

Shane: "I want to set up a repeatable thing that starts with a message whenever the player has at least 12 drekki in a
single hatchery (only happens once). It should start with a message about reminding them about the repopulation effort,
and state that they can provide a tonic for every 5 drekki released into the wild to grow numbers. This message should
include a random tonic. From that point on, every 5 released drekki from the player should trigger a new mail from the
benefactor thanking them and providing another random tonic." Later the same day: only the intro is a quest letter; the
thank-you letters are ordinary letters; the Drekki Potion of Horizons joins the reward pool; the letters balance the wild
herds with breeding the drekki the player wants at home (texts approved by Shane, five thank-you variants).

As built (`mail/Repopulation`):
- **The intro** comes the first time a player has 12 or more of their own living drekki that belong to one hatchery
  (any hatchery, theirs or a shared one). Since 0.11.7 (Shane, 2026-12-11: "Drekki at hatcheries were supposed to always
  count whether employed by create/mailbox/minecolonies/mentor/whatever"; a player with 11 at home and a working twelfth
  got no letter) each drekki counts for its base hatchery (the roster's `base`, kept in every state; a drekki at home has
  `home` = `base`, an employed one no `home`) whatever it does: at home (hidden ones too), out with the player, carried,
  lent, at a Create job, a mail courier, at a MineColonies job, mentoring. Not counted: eggs, ghosts, a drekki in a
  tombstone or at No hatchery, and other players' drekki; 12 spread over two hatcheries do not bring it. (0.11.6 counted
  only drekki checked in at home.) Checked at login
  and once a second for each player online (the welcome's check), so a hatch, a check in, a Transfer or a recall brings
  it within a second. Once per player, ever (saved).
- **Releases** count from the intro on (releases before it do not), by the drekki's owner: a partner's release through
  Owner rights counts for the owner, not for the partner (Claude's call: the drekki was the owner's). A ghost released does
  not count; an egg cannot be released. Every 5th counted release sends one thank-you letter at once. The count is saved
  per player and goes up and is checked in the same server step, so a letter is never sent twice.
- **The letters** come straight into the player's Inbox from "The Benefactor" (no courier, no mailbox needed: the letter
  waits at any mailbox; past the Inbox cap, as returns), with the usual arrival line in chat when online and the login
  count. The intro is a quest letter (in Quest, never deleted, archived once its item is taken), as the welcome. The
  thank-you letters are ordinary mail (`Letter.ordinary`): signed by the Benefactor (gold name, text from lang) but not in
  Quest, no Archive, deleted once the item is taken, as player mail. Texts: `mail.rancher_companion.lore.benefactor.repop_intro`
  and `repop_thanks_1` to `_5`, in turn (1 to 5, then 1 again), so two thank-you letters in a row never read the same.
- **The reward:** one item per letter, picked uniformly from 15: the six built breeding tonics (Starlight, Heirloom,
  Potential, Visions, Mind's Eye, Unstable Knowledge), the eight stat tonics (Greater and Lesser Power, Speed, Toughness,
  Stamina) and the Drekki Potion of Horizons. Bloodline, Clean Slate, Purity and Rarity have no effect yet and are not in it.
- **Lifetime releases** (Shane, 2026-12-10, for later stats): apart from the reward count, every release of a player's own
  living drekki counts toward their lifetime releases, before the intro letter too, and toward the server's total (the
  same owner and ghost rules). Counted from 0.11.6 on: releases before 0.11.6 are not known (nothing recorded them). No
  player-facing view; operators read them with `/drekki releases` (the total, then the top 10 players) and
  `/drekki releases <player>` (any player who joined this world: lifetime releases, and the intro letter and the count
  toward the next thank-you), permission level 2.
- **Saved** in the world's mail saved data, `<world>/data/rancher_companion_mail.dat` (written with the world's saves, read
  at the server's start): `Repop` (each player who had the intro, with the releases counted since), `ReleasedEver` (each
  player's lifetime releases) and `ReleasedTotal`; a letter's `Ordinary` flag on the letter. Rollback to 0.11.5: the
  counts are dropped and a thank-you letter shows as a quest letter.
- **Network:** no new packet. A 0.11.5 game reads a thank-you letter's sender and text as plain player mail; the server
  writes both out in its own language for it.
- Tests: `test/RepopTests` (normal run): the intro at 12 at one hatchery (not 6 and 6, not 11 with an egg, not 12 with a
  ghost), once; 11 at home and the twelfth out with the player, at a Create job or a mail courier bring it, a twelfth of
  another hatchery or a ghost out does not (0.11.7; `ColonyJobTests.aColonyDrekkiCountsForItsHatcheryIntro`, colony run:
  a twelfth at a colony job); releases before the intro not counted, a ghost not counted, one letter with one reward at 5 and 10, the
  variants in turn, the lifetime count (pre-intro releases in, the ghost out), the state written to the file and read back
  by a fresh storage (a restart), the intro's and a thank-you's delete and archive rules, a partner's release counted for
  the owner, `/drekki releases` (total, one player, an unknown name, refused below level 2), the reward pool.

## 0.11.8 fixes (Shane, 2026-12-11)

- **Clicks at work** ("i cant pet a mail courrier drekki that is employed"): see "Opening its screen at work". Anyone's
  empty-hand sneak click pets an employed drekki; a plain click opens its screen (Handle) at a mail, colony guard or
  colony courier job; a Create job keeps the plain click for Create, and a sneak click with an item opens the screen
  there. A mentor (no job) always had the clicks of a drekki at home. Tests `PetTests.atWorkEveryJobPetsOnSneakAndOpensTheScreen`,
  `MailCourierBagTests`.
- **Reply** ("mail from players should get a reply button"): an Inbox letter from a player (no lore sender, not
  returned) shows Reply in its bar; it opens the compose view with To set to the sender (letters have no subject). The
  bar: Back 10..60, the action 64..114, Reply 118..158, View 162..222 (4 px apart); without Reply the action keeps 64..124.
  Grayed with Write's reason at a mailbox that is not the viewer's. Benefactor letters (signed) have none.
- **The list's items** ("the icon for items overlaps other ui elements"): a row is laid out right to left: the state word
  (and Recall in Sent), the attachments ending 4 px before it, the name cut to the room left of them. Before, the items
  sat at a fixed x and ran under "Delivered" beside Recall.
- **The courier's bag** ("i shouldnt be able to remove their storage item until they are no longer hired"): while its job
  is the mail courier's, the accessory slot neither gives up nor swaps its bag (`DrekkiMenu.courierBag`; click,
  shift-click, number keys, the offhand key, the drop keys, double-click); the slot is dimmed with "Mail courier's bag /
  Stays on until it is dismissed from mail" on hover. What is in the bag stays usable.
- **The trough's label** ("should also just say Cooked, Seed, Raw, or Root"): the window's top right shows the diet word
  alone (`screen.rancher_companion.trough.holds` is "%s"; the action bar's "This trough holds X food" is unchanged).
- **Add player** ("permissions add player doesnt use the autocomplete"): the permissions window's Add player opens the
  mail's To popup (`NameDialog.plain`) with every known player as suggestions; the hatchery window now also gets
  `PlayerNames` when it opens. Lend keeps its online-only list (the borrower must stand within 5 blocks).
- **The eye**: see "Hidden at the hatchery", "The eye always toggles".
- **Release returns the gear** ("make sure that we get their hat/storage/barding if we release them"): every piece it
  wears (hat, barding, bag with what is in it, saddle; `Checkout.gear`) goes to the player who released it, inventory
  first, at their feet when it is full; from the live entity or, without one (hidden, carried, unloaded), from its record.
  A partner with Owner rights who releases it gets the gear; the release still counts for the owner (Repopulation). A
  Drekki Stable's issued gear goes back to its hut by the job's end, as before. Before, only the hat came back (dropped
  where the drekki stood when it was in the world) and the rest was deleted, the bag's contents with it. The hatchery
  screen's Release is the only release path. Tests `ReleaseGearTests`.
- **Popups after a resize**: a GUI scale or window size change closed nothing and left the name popup (Lend, To, Add
  player, names) and the permissions window where they opened, off the moved screen; now the name popups close (as a
  cancel) and the permissions window is placed again.
- In-game check: `./gradlew runSelfTestFixes` (`client/SelfTestFixes`; `-Prancher_sections=mail+trough+perms+eye+courier`).

## The rancher pets drekki (Shane, 2026-12-16; 0.11.13)

Shane: "the drekki rancher that acts as the mentor in colonies should be able to pet the drekki too as long as it doesn't
break their jobs from working."

**As built.** Petting is the rancher's lowest chore (`stable/RancherAI`, chore PET): it sets out only when no egg, trough,
care, gear or repair chore waits. It picks the stable's own drekki at home first, else one of the stable's employed
drekki within 16 blocks of the hatchery. The walk and the pet are a citizen's (`CitizenPets.setOut`, `step`, `stop`):
the same reach (2.2 blocks, or 3.5 from where its walk stalled, in sight), the 30 s give-up, the drekki's 2 minute rest
from every citizen and the rancher alike, "Petted a drekki" in its happiness, and the `[drekki pets]` lines, which name
it "rancher" in place of "citizen". At each step of the walk (10 ticks, the chores' rate) it checks the other chores
again; one that came up takes over at once ("stopped walking to ...: a chore came up (...)"), and the pet can come
later.

- **Rate.** It lives with them: after a pet it looks again in 1 to 2 minutes (a citizen 0.25 to 0.75 of a day), 30 s after
  finding none, 10 s after a drekki fell asleep, started a fight or took a delivery on the way. A drekki takes at most
  one pet per 2 minutes from anyone.
- **Jobs.** Never a sleeping or dozing drekki, one with an attack target, a ghost, or a courier on a delivery round (a
  request in hand, or a load in its bag to bring back: `CourierWork.onRound`); a courier that takes a request while the
  rancher walks to it ends the walk ("on a delivery round") and is never held. That is stricter than a citizen's pet,
  whose walk may hold a courier for 10 s. A guard on patrol waits for it as for a citizen: at most 10 s per pet, never
  on a retreat or a rally (`ColonyWalk.goUrgent`), never with a target.
- **Mentoring** needs only a rancher assigned to the stable (`StableHooks.rancher`), not where it stands or what it does,
  so a pet takes nothing from it. Measured: 600 ticks with the rancher petting as often as it can (19 pets) and 600
  without gave the same mentor time (450 and 450 ticks of travel, the mentor rate).
- **Player text.** The rancher's job description (the hut window) adds "and pets them when it has nothing else to do".
  No key hint: no player use changed.

**Tests** (`test/RancherPetTests`, colony run): an idle rancher pets an adult at home; a trough emptied while it walks
stops the walk, it fills the trough, and pets after; a hurt drekki is fed by hand before any walk to pet; mentor time
the same with and without petting; a courier's round with the rancher walking to it takes as long as one without
(the rancher never holds it, checked every tick; in 7 runs the round without petting took 100 to 140 ticks, with the
rancher walking to the courier 105 to 165, differences -35 to +55 ticks against a 200-tick hold); a sleeping
drekki is left alone and petted once awake; a citizen's pet rests the drekki from the rancher and the rancher's from
citizens.

## The Open Road on its holder (Shane, 2026-12-20)

"The open road trait should impact the drekki and not the player. That means if we ride it it should get the speed
boost. That means minecolony drekki guards and couriers should also benefit, as well as drekki mail couriers." Then:
keep the owner's bonus too. The trait now does three things: its owner moves 10% faster near it (as before), friendly
mobs near it move 10% faster (the aura, as before), and the holder itself moves 10% faster in blocks a second wherever
it moves. One bonus only: never doubled by another holder's aura, never doubled when ridden. Ghosts get nothing.

As built (`trait/OpenRoad`, the one factor):
- Every walk by navigation reads the speed attribute (a speed factor times the attribute): follow, the pen's stroll,
  sleep and beds, eating, Go here, fights, trail walks, colony guard and courier walks (ours and MineColonies'
  navigation), the stable's own walks. A mob's pace grows with the square of that value, so the holder's modifier is
  the root of 1.1 (`open_road_self`, on the total, set with the Speed rank in `Vitals.speedRank`).
- Swimming: the stroke is linear in the speed value, so the swim speed takes the other root (`open_road_swim`); ridden,
  the rider's keys are the input, so the swim speed takes the whole tenth (set each ridden tick).
- Ridden on land and in a glide: `getRiddenSpeed` (1.1 instead of 1; the attribute is not read there).
- A mail trip: its time divided by 1.1 (to the nearest tick); the window shows the minutes to a tenth ("2.7 min").
- A trail walk's record (no entity): 2.2 blocks a second instead of 2.0.
- The aura passes a holder by (it has its own bonus); an aura given before it learned is taken off at its next speed
  update. Ladders (a fixed climb), a pounce's or dash's leap and the catch-up teleport are not paces and do not change.
- The aura on a mob ally also puts the root of 1.1 on its swim speed (2026-12-20): its stroke is linear in its speed
  value and in its swim speed, so it swims 1.10 as it walks 1.10 (before, the speed root alone gave about +4.9%).

## Downstream on its holder (Shane, 2026-12-20)

Same fault as the Open Road's: the holder itself got nothing. Now the holder swims 25% faster in blocks a second,
unridden and ridden through water; its owner's bonus (swim and air) and the friendly-mob aura are unchanged. One bonus
only (the aura passes holders by), none for ghosts.

As built (`trait/Downstream`, the one factor, `STROKE` 1.25): the stroke is linear in the swim speed attribute both
unridden (input: its speed value) and ridden (input: the rider's keys), so the holder's modifier is the whole quarter
(`downstream_self`, set with the Speed rank). With the Open Road the two multiply: 1.25 x 1.1 = 1.375, swimming and
ridden in water alike. No air part for the holder: a drekki never runs out of air (`decreaseAirSupply`). Ridden, deep
water (0.9 of a block or more) puts its rider off, so a ridden swim is a wade through shallow water. The trait text
("The drekki, its owner and friendly units near it swim 25% faster and hold their breath 25% longer") stays: it is now
true for the drekki's swim, and its breath never runs out anyway.

## Drekki swim as fast as players (Shane, 2026-12-20)

"We also want base drekki to swim in water as fast as players. No need to slow them down." Measured with the game's own
player physics (`SwimTests`): a player paddles at the surface at 2.235 blocks a second, swims under water at 1.959 and
sprint-swims at 3.823. A drekki swam 0.490 (the game moves a mob in water by its swim input alone, linear in its speed
value, where on land it is the square). As built (`entity/Swim.stroke`, `DrekkiEntity.moveRelative`): in water a drekki
the game moves (not ridden) strokes with the square of its speed value, as it walks, scaled by 2.235 / 0.490. So "as
fast as players" is: at a walk's factor (1.0) and Speed B it swims 2.235, a paddling player's pace, at the surface and
under water alike (a player is slower under water: the drekki is not). Every walking share holds in water too (Speed
rank, Miserable, a colony job's pace, Open Road, a goal's factor): following near (1.1) it swims 1.21 of that (2.70),
from far (1.6) 2.56 (5.71), more than a sprint-swimming owner, so it keeps up as on land. Downstream (1.25), Open Road
(1.10) and both (1.375) hold on the new base (measured). The Open Road's swim modifier is now only for a ridden holder;
the aura gives a drekki ally only the speed root (its stroke squares it), other mobs both roots.

Ridden through shallow water (stage 4, Shane 2026-12-20: not slower than it swims on its own): the stroke is scaled by
its ridden speed against the plain ridden speed and by 2.235 / 1.990 (`Swim.WADE`), so a plain wade at Speed B is a
paddling player's pace, 2.235 blocks a second (measured 2.235), and Speed rank and the Open Road act on it as on land.
Measured ratios: Open Road 1.101, Downstream 1.251, both 1.376. The land ride (8.81) and the glide do not read the water
stroke and do not change. In and out of the water (`DiveFightTests.theRiddenWadeHasNoLurch`, slab shores): the land ride
slows to the wade in the water and speeds up again on the far shore, no surge and no stall. Level ground beside
the water lets the water flow out, and the flowing edge's current slows any ride (the game's current, measured 0.85
blocks a second against it).

## Downstream lets it dive (Shane, 2026-12-20)

"It should also allow drekki to dive with you (though they can't run out of breath) instead of floating on the
surface." Rules as built (`entity/Swim.Dive`, `Swim.diveTo`):
- It dives only to follow its owner: a Downstream holder (not a ghost), out with its owner and following (not told to
  Stay), not at work (guards, couriers, mail couriers never dive on their job walks), not ridden, in the water, while
  its owner's eyes are under water. The surface float yields while it dives.
- It swims straight to its owner in three dimensions (no path: open water), across by its move control and up or down
  by its swim input's height, at its follow factors (1.1 near, 1.6 beyond 8 blocks), and holds level with them within
  2.5 blocks. 16 blocks or more apart it tries Follow's catch-up jump (which finds no spot in open water, so it swims on).
- It comes up when its owner's eyes leave the water, when it is told to Stay, takes a job or a rider: the float takes
  over. Ridden nothing changes (deep water puts its rider off).
- Lava is not covered. Ocean Walker and Lava Walker act only when ridden and do not meet the dive.
- The trait text gains "It dives with its owner, into fights and where it is sent."

### Orders and fights under water (stage 4, Shane 2026-12-20)

"A Downstream holder must fight normally while dived, in every way a drekki starts a fight", and "if things don't work
under water fix them too". As built (`Swim.orderSpot`, `Swim.steer`, called each server tick after its goals and path,
before its move control):
- A Downstream holder (not at work, not ridden) in the water dives for its orders: Go here to a spot with water over it,
  and a fight whose target's eyes are under water or while its own are (an attack order, Reactive, Aggressive within
  its normal range; Passive dives to follow and does not fight, as on land). It swims straight there in three
  dimensions (no path in open water) at the order's factor (Go here 1.3, a fight 1.2). Go here's own rules still decide
  arriving and giving up (no nearer in 3 s, 30 s in all, 15 blocks walked); the fight's own rules decide biting and
  ending. Without the trait nothing changes: it stays at the surface (measured: lowest 0.46 under while ordered at a
  drowned 5.9 under). A target on land with its head out: the walk's way, as before.
- The dive with its owner gives way to a fight (`Swim.diveTo` is null while it fights; the dive goal now sits at
  Follow's priority, below Attack): the dive is how it moves, the fight is what it does. When the fight or order ends
  it goes back to its owner under water, or up when its owner is not under water.
- A ranged drekki keeps its land footwork in three dimensions, level with its target: in to STAND (12), out to CLOSE
  (5) and beyond when nearer, still while it breathes, and in to breath range while its breath is ready under the
  dash's own rules (`RangedMoves.swimDash`: the dash's paths refuse water, so on land rules a dash never started under
  water). The backing-off holds at 5 or more, not 9 (no path search under water).
- Combat under water, each ability and fight trait (T = GameTest, R = by reading):
  - Bite: works (T, Aggressive, Reactive, attack order).
  - Pounce: the leap is aimed for air and fell short in water's drag; now a swim lunge (`Abilities.lunge`), the same
    reach and timing (one push that water's 0.8 drag carries to biting reach in the leap's 7 ticks), the same bite
    (twice a bite) and cooldown (T: first hit 7.87, a bite is 4).
  - Elemental ball: in water the game kept 0.8 of a throw's speed a tick, so it fell short; now it keeps 0.99 as in
    air: same damage and range (T: hit for 3 from 7.9 blocks).
  - Elemental breath: works once in range; the dash comes from the swim rule above (T: hits of 2.81, one hit's size).
  - Steel edge, Rejuvenate: range checks only, no water rule (R).
  - Provoke, Marked (glow, +15%), Barbed Coat, Fade, Draconic Vampirism: damage and target events, no water rule (R).
  - Point Break: the game's explosion hurts mobs in water; only blocks are kept from it there (R).
  - The owner's traits a drekki serves from near (Balm & Salve, Duck & Cover, Patchwork, Huddle Up, Hearty, Undertow
    and the others) count 3D range to the holder; a diving holder is nearer, not farther (R). Homes & Gardens: crops
    within 20 blocks of the holder, any depth (R). The ally auras: range only (R).

## Sort icons on the drekki lists (Shane, 2026-12-20)

Shane: "instead of 'Your drekki' in the hatchery window it should have clickable sort icons for name, coat, or status line
text. these icons should have a small caret next to them that show if its ascending or descending sort." Then: "sort order
should be remembered for each hatchery"; "we should get these same controls in other areas where we show drekki list";
"the control should always be the same ... i dont want multiple sort control uis".

As built (`client/screen/SortBar`, `ScreenSort`, `ListSorts`; rules in `look/ListSort`, unit test `ListSortTest`):

- One control, the same on every list it is on: a name tag (Name), a paw (Coat), a pin (Status), 8 x 8 glyphs in 18 px
  slots (52 px in all), at the list header's left. The active icon is bright with the drop-downs' caret beside it (up: A to
  Z, down: Z to A); the others are dim with no caret; the one under the pointer glows. Hover: "Sort by name" (and "A to Z"
  or "Z to A" on the active one).
- A click on another icon sorts by it A to Z; a click on the active icon turns it round. No third state: a list never sorted
  shows the server's order, which is name A to Z (shown as Name active, caret up), and a click on Name gives it back.
- Name: the shown name, case and formatting codes ignored (an unnamed drekki by its coat's name, as the row shows it). Coat:
  the bloodline's name, then the name. Status: the roster's where line as shown ("Here", "Resting 4d", "@Sam"...), then the
  name. Descending turns only the key round; rows that tie keep the server's order (name, then id).
- Remembered on the client, per player, per world (server address or save folder), per place and per list:
  `rancher_companion/list_sorts.txt` in the game folder, the 256 most recently used lists (older ones drop, so broken or
  moved hatcheries do not pile up). Nothing goes to the server.
- Where: the hatchery roster (this hatchery, another one shown by the picker: that hatchery's own sort; No hatchery: one
  key per world; a Drekki Stable's hatchery is the same screen) in the old "Your drekki" header's place (another owner's
  "<owner>'s drekki" header is gone too, shown nowhere: Shane, 2026-12-20), and the Breeding tab's pick list (its own sort
  per hatchery, in the old "Pick a parent" header's place; its rows show name and coat only, the Status key reads the same
  where line).
- The MineColonies windows (`compat/minecolonies/client/SortPane`, a BlockUI pane that draws `SortBar` and keeps its sort
  in `ListSorts`): a guard tower's or warehouse's Drekki tab (kind `hut`, by the hut's position; Status: the row's owner
  and status line), the town hall's Drekki view (kind `hall`, by the town hall's position; its rows show names only, so
  Status reads the job line the right page shows for that drekki; the selection is kept by id) and the Drekki Stable tab
  (kind `stable`, by the hut's position; Status: the row's where line). Each list moved down 11 px under the icons. On
  MineColonies' paper the icons take the paper's colors (`SortBar.PAPER_*`: black, a gray-brown, a dark teal), as TickGrid
  does there; the glyphs, slots, caret and hover are the same.
- Coats there come by their own optional payload, `net/RowCoats` (id and Lineage index per row, sent beside RowRanks to a
  game that has its channel); the lists' own formats (`ColonyRoster`, `StableRows`, the hut module view) are as 0.11.17
  writes them (GameTest `RowCoatsTests`: nothing goes to a game without the channel; the two packets' bytes against
  0.11.17's). From a 0.11.17 server no coats come: Coat then sorts by name.

## Drekki Adventure Board (Shane, 2026-12-20; server side)

The board sends Mature drekki on quests. Code: `adventure/` (common), `adventure/loot/`, `block/AdventureBoardBlock*`,
`net/BoardNet`, `compat/minecolonies/stable/StableBoards` (colony boards). Client screen: `client/screen/Board*`.

**Block.** "Drekki Adventure Board", 3 wide and 2 high: six blocks with `facing` (the front faces the player who
placed it), `part` 0..5 (`(dx + 1) + 3 * dy`; `dx` runs to the board's left as one faces its front, which is
`facing.getClockWise()`), `color` (trim, 0 none, 1..16 dye id + 1) and `status` (`idle` / `active`). Part 1 (bottom
middle) is the master and holds the block entity (NBT `Owner`, `LinkDim`/`Link`, `Links` per player on a colony
board). Breaking any part removes all six and drops one board (with its color). Only its owner breaks or dyes an owned
board; an unowned one anyone may. It links to its owner's nearest hatchery when placed; the owner can relink. Recipe:
planks, paper, a map, sticks.

**Who may use it.** Its owner, or a player with the new **Adventure board** right (access group bit 7) on the linked
hatchery. Opening, sending and recalling check it on the server; a refused open says so on the action bar. Quests go
only to members of the **International Drekki Adventurers Guild** ("D.A.G."): others may open the board but not send.
The right follows the hatchery's permission mode: a Manual grant, or the tier's tick in Follow colony or Follow chunk
(the open tier can never hold it; a saved open tier with it is masked). A granted player's party is the board owner's
drekki; the report mail goes to the player who sent it. Proved in every mode by `AdventureModeCheck` (Manual and
stand-in modes in `AdventureModeTests`, the real modes in `ColonyModeTests` and `FtbModeTests`).

**Client facts (for key hints).** The client knows two display facts (AdventureFacts, sent by BoardFacts): the player's
guild membership, and which loaded boards within 24 blocks refuse them (BoardViews.may, so every mode and colony boards
count). The server asks once a second for each player and sends only on a change; at login, and at once when a
membership changes. Public names for the hotbar mod: `client.AdventureClient.member()` and
`client.AdventureClient.mayOpen(BlockPos)` (any part of a board; true when unknown). The server stays the authority.

**The loop.** The board lists 5 quests a day (`adventure.quests_per_day`), seeded by the world seed, the owner, the
hatchery and the day, so every board of that owner and hatchery shows the same list. A taken quest leaves the list
until the next day. The player picks a quest and 1 to 4 drekki of that hatchery: Mature, owned by the board's owner,
at home there, not working, carried, breeding, mentoring, resting or a ghost. The party leaves as roster records
(`WORK`, role 7 "Adventuring", post the hatchery): no entity, so no aging, hunger or mood. Everything is decided at the
send from a seed (`Sim`): it runs in server time with the owner offline and the chunks unloaded, and a restart loses
nothing (`AdventureData`, saved data `rancher_companion_adventures`). Many parties may be away at once. Breaking the
board changes nothing about parties.

**Routes.** A quest is a journey (legs) and a site. Near (the destination's biome is in the climate sample around the
hatchery: 13 rings up to 1536 blocks, no chunk loaded): one TRAVEL leg; far: two or three legs (TRAVEL with Long road,
or HAZARD) through the biomes on the way. Site nodes by tier: 2-3, 3-4, 4-5, the last the DESTINATION; tier 2 and up
fight once. Node types TRAVEL, HAZARD, FIGHT, GATHER, DESTINATION. Hazards come from the place (biome tags, mobs,
structure) and datapack rules.

**Three routes per quest (Shane, 2026-12-20: "I don't understand the center screen").** Every quest offers three
routes to the same destination with the same reward pool (`RouteGen.routes`, `Route.Style`); the route changes the
time, the risk and the finds on the way. Each route has its own seed from the quest's, so the board, the server and a
restart make the same three. Shortcut (route 0): x0.7 time, the fewest site stops, middle stops weighted to fights
and hazards (4:6), far journeys take the fewest legs and every leg after the first is rough ground with two
hazards. Safe road (route 1): x1.35 time, the fewest site stops, few hazards (land hazards only half the time, one on
a middle hazard stop), no fight at tier 1 and one at tier 2 and up, all legs plain travel. Foraging (route 2):
x1.15 time, the most site stops, at least two gathering stops and one extra find roll at each (`Tuning.FORAGE_ROLLS`).
Measured over 300 seeds near and far (one plain B member, uncapped): expected loss short / safe / forage tier 1 53 /
34 / 41, tier 2 119 / 100 / 119, tier 3 244 / 180 / 215; finds on the way 1.0 / 0.3 / 4.0, 1.4 / 1.3 / 5.0, 1.9 / 1.6
/ 5.9. Send carries the route index (`BoardAct.route`); the server refuses an index the quest has not ("That quest
has no such route."). The party, its saved quest (NBT `route`; old data without it reads as route 0) and the report
letter ("Route: Foraging.") keep it.

**The board screen.** 468 x 240: quest list left (each row's time is its picked route's), middle the three route
rows, the picked route's stop list and the party, right the rewards, time, tier, Near/Far, stops, risk and finds of the
picked route, Send. A route row is a chain of framed stop icons (20 px frames, 16 px icons) with arrows, the
destination flagged; frame colors by kind: fight red, gathering green, hazard orange, travel blue (boots), destination
teal. A small house on a frame (in the astral's color): a member is at home on that stop's astral ground.
A click picks it (gold frame); each row shows its time and risk pips (with a party, `Risk.level` of that party; else
`Risk.ranks` compares the three routes). A badge on a stop: green when every hazard there is countered by the party,
red when one is open. Under the rows the picked route's stops by number and name with a kind mark, hazard icons
(green underline countered, red open); hovers name the astral ground, who is at home, the hazards and their counter
traits. The party
row: four slots, each with its model, name and one bar (the health left at the end of the picked route, red for the
expected loss, "-N" or "KO" under it). A party out shows its route's chain with a pointer at the current stop; under
each passed stop the loss there and marks for a knock-out, broken barding and finds, the stop list right under them;
the slots show health now.

**Time.** Journey (there and back) plus site, in real minutes, before Speed: near 5; far 30 / 35 / 40 by tier; site
30 / 40 / 50. So the base time is near 35 / 45 / 55 and far 60 / 75 / 90 minutes by tier, an hour on average (Shane,
2026-12-21; config version 2 moves a file still at the old defaults, 20 / 35 / 50 and 35 / 56 / 77). Then the route's
share: Shortcut x0.7, Safe road x1.35, Foraging x1.15. Supply runs take the same times. Damage and barding wear come per
stop, not per minute, so the longer times leave each route's risk where it was (unit test, within 1.5 %). The journey's legs take
60 % of the journey time, the walk home 40 %. Fights take Power's share of time. Party Speed cuts up to 25 % of the
whole. Config `adventure.travel_near_minutes`, `travel_far_tier1..3_minutes`, `site_tier1..3_minutes`.

**Danger and tier (`Danger`).** Built at server start and after a reload, from the registries (every structure and
biome, not only this world's), cached. Parts per structure:
- monsters: the mean strength of the strongest three of the median biome's monster spawns, the structure's monster
  spawn overrides, spawners, trial spawners and monsters its templates place, and a small list of vanilla code-placed
  guards (monument, mansion, ancient city, stronghold, end city); strength = max health + 3 x attack + 2 x armor;
- loot: the richest chest table's root mean square item value per roll (`LootValue`: rarity 0.3 / 1.5 / 4 / 8, gear
  +1 and its durability, an enchant +2 scaled by durability, gems +1.5, storage blocks +2, the deny tag +6, the tier-3
  tag +4; nested tables walked);
- size: templates it can place (a code-built vanilla structure: a built-in count);
- dimension: Nether +0.15, End +0.30; stronghold +0.25 (maze and portal room: no data shows them).
Monsters, loot and size become ranks (0..1) among the structures. `score = 0.55 monsters + 0.40 loot + 0.05 size +
dimension`; a structure with no chest (the monument) uses its monster rank for loot. Tier 3 from the 75th percentile
of the scores, tier 2 from the 45th. A plain biome scores 0.55 monsters + dimension and is tier 2 at most. Datapack
rules win (`tier`, `min_tier`/`max_tier`, `tier_offset`). `/drekki adventure danger` prints every part.
Vanilla result (2026-12-20): tier 3 end city, bastion, monument, ancient city, trial chambers, mansion, stronghold,
fortress, nether ruined portal; tier 2 trail ruins, buried treasure, warm ocean ruin, pillager outpost, ruined portals;
tier 1 shipwrecks, igloo, villages, mineshafts, desert pyramid, cold ocean ruin, jungle pyramid.
The day's five slots ask for tiers 1, 1, 2, 2, 3 (the closest tier that has a destination otherwise); a slot takes a
near destination three times in four when the tier has one. The slots prefer different destinations: each leaves out
the earlier slots' while its tier or a tier within two has another; a repeat comes only when the world has fewer
destinations than slots, and the list and the title then number it ("Village Plains #2").

**Simulation (`Sim`, `Tuning`).** Per node: hazard damage by tier 5 / 9 / 14 x the hazard's weight, countered (no
damage) when a member has a counter trait; fights 8 / 14 / 22 x the Power factor (each rank above B 10 % easier, 0.6 to
1.4), gathers 1 / 2 / 4; the destination fights at 0.75; ±15 % jitter. Toughness lowers a member's share of every
node's damage by `Tuning.TOUGH_STEP` a rank (5 %: S 10 % less, D 10 % more, B neutral; quests' own constant). Measured
2026-12-21 for four members in diamond barding: one Toughness rank saves 1.4 to 2.6 times what one Power rank saves (Power
acts on fights only), about what one Stamina rank saves; at 10 % a rank it would be 3 to 5 times Power and the strongest
stat everywhere, so 5 % stays (`AdventureSimTest.toughnessCompetesWithPower` keeps it between 0.75 and 3 times Power). After 3 +
Stamina nodes a member is tired (x1.5), after 3 more worn out (x2, 0.13.1; before, a worn-out member left the quest, which
failed healthy parties on long routes whatever their strength). Barding absorbs damage and wears; it breaks at 0 (Patchwork keeps it once at
25 %). A member at 0 health is knocked out (never dies), leaves the quest and comes home at 1 health. A node is
cleared when a member who started it ends it standing; the quest fails when a node is not cleared or nobody is left
before the last; a failed party turns back and is home after 1.5x the time travelled. Rest: everyone after a failure,
the knocked out after any quest: one Minecraft day.
**Requirement (`Need`, 0.13.1; Shane: "As long as healthy drekki can reach the end by meeting at least half of the req
should succeed").** A member's strength on a route is its effective health there: health x a plain Mature's expected loss
(B ranks, no barding, no counters, not at home) / its own expected loss (`Risk`: barding and its wear, Toughness, Power,
Stamina, home ground, counters). The party's strength is its strongest member's (every member takes the whole route's
damage, so strength does not add up). The requirement is the effective health of a plain Mature (50) in wood, iron or
netherite barding by tier (100 / 167 / 333) times the route's share (Shortcut 1.0, Safe road 0.7, Foraging 0.9). Route
damage is scaled down where needed so a plain Mature loses at most requirement / 2.5 (`Need.MARGIN`): at half the
requirement the strongest member loses at most 0.8 of its health, at the full requirement 0.4. Measured
(`AdventureNeedTest`, 1000 seeded runs each, random parties of 1 to 4, ranks D to S, barding, eyes and counters, every
tier, near and far, three routes): a party at half arrives in 995 to 1000 runs, at full with less loss and fewer
knock-outs. Board pips: High below half, Some from half to full (or a knock-out expected), Low at full; the row's hover
shows "Strength: N%".
**Astral.** Every node has an astral from its terrain (`Places` rules; underground Deep, heights Aero, Nether
Underworld, End End, else Solar or Lunar by the time it is reached); routes mix them. A member whose astral (either
eye; Dormant never) matches is at home: 15 % less damage, +1 Power rank in fights, a 50 % chance of an extra loot roll;
a counter by a member at home gives one extra roll. The timeline records HOME_GROUND events; `Risk.of` (the client's
preview) carries each node's astral and who is at home.

**Hazards and their counters.** Lava (lava_walker), Fire (stamp_out), Deep water (downstream, ocean_walker, undertow),
Cold (frost_strider, huddle_up), Falls (soft_landing, cloud_stompers, wings_of_hope, leap_of_faith), Void (rewind,
wings_of_hope), Darkness (inverse_luminance, night_watch), Ambush (duck_cover, predators_eye, fade, spirit_veil), Webs
(web_cutter), Long road (open_road, four_winds, hibernation_plan), Wounds (balm_salve, draconic_vampirism), Hoglins
(hoglin_ward), Piglins (fallen_emperor), Ghasts (hide_seek), Creepers (natural_repellant), Endermen (staring_contest).

**Loot.** Rolled at the send, revealed step by step. FIGHT: a monster of the node's biome (its own table; another
monster when one drops nothing allowed, a bone at last); GATHER: one stack a roll from the biome's gathering pool
(`GatherPool`: plants, seeds, berries, mushrooms, flowers, found by the biome id's words; a 25 % chance of an animal's
drop on top). So each fight and each gathering roll brings at least one stack, past the stack cap too; the board's
"Finds N" is that floor (`Tuning.finds`). A supply run's fight and gathering stops yield in turn (the first, the
third, ...). DESTINATION: the structure's chest tables, as many rolls as the tier (a plain biome: its mobs, one more)
times the quest's pay scale, datapack tables and items, and the bonus pool first (tonics, potions, lotus seeds; hats at
tier 2+, rare). Pay scale (`QuestLoot.pay`, 2026-12-21): the quest's base time (before the route's share) over 20 / 35 /
45 minutes by tier, at least 1; a fraction is one more roll at that chance. So near quests pay x1.75 / x1.29 / x1.22 and
far ones x3 / x2.14 / x2: a far quest pays more, the worth an hour is about the same near and far (measured with
LootValue: 12.1 / 11.4, 38.1 / 36.9, 41.4 / 39.2 an hour by tier, near / far) and rises with tier
(`AdventureRewardTests`). The route's share never changes the destination's loot (Shortcut is the fast choice, Foraging
pays with finds, Safe road with less damage). The bonus chances (tonic 25 / 40 / 60 %, lotus 20 / 30 / 40 %, hat 0 / 5 /
10 % by tier) are times the pay scale, capped at 80 %, 60 % and 20 %. Supply runs' supplies do not scale. The structure map
(`StructureLoot`) comes from the live registries: template pools, template NBT (chests, entities, vaults, jigsaw
pools), processor lists, a vanilla list for code-filled chests, then name heuristics. MineColonies' structures and
structures with no chest are no destinations (except the monument). Tables that need the world (explorer maps,
location checks) are cleaned or skipped. Balance: the `rancher_companion:adventure_denied` tag, netherite and spawn
eggs never drop; `rancher_companion:adventure_tier3` only at tier 3; at most 9 / 18 / 27 stacks per quest, times the
pay scale (the board's grid shows "+N" past twelve; a report letter carries up to 27 stacks). The
wandering trader no longer sells hats. `/drekki adventure lootmap [structure]` prints the map.

**Datapack rules** (`data/<namespace>/rancher_companion/adventure/*.json`, `/reload`): each file is one rule.
```json
{ "targets": ["minecraft:desert_pyramid", "#minecraft:is_badlands"],
  "tier": 2, "tier_offset": 0, "min_tier": 1, "max_tier": 3,
  "disabled": false, "include": false,
  "loot_tables": ["minecraft:chests/simple_dungeon", {"table": "mymod:chests/vault", "weight": 2}],
  "items": [{"item": "minecraft:emerald", "count": 3, "weight": 5}],
  "deny": ["minecraft:bone", "#c:ingots/gold"], "tier3_only": ["minecraft:diamond"],
  "deny_loot_types": ["mymod:summon"],
  "hazards_add": ["webs"], "hazards_remove": ["creepers"] }
```
Targets: `*`, a structure id, a biome id or `#biome_tag`. `include` keeps a structure with no chest as a destination.

**Rewards by mail.** When a party is back (success, failure or recall) its loot goes by mail to the player who sent it,
up to 27 stacks a letter (`MailRules.SYSTEM_ATTACH`), more letters numbered in the title ("Back from X (1 of 2)"); nothing
is lost. A party with no loot
still sends its report. Sender and courier: a member still standing at the end (seeded), else any member; its name
signs the letter (lore `party`, no reply). Text (lang keys `mail.rancher_companion.party.*`): "Back from %s", "Cleared %s
of %s stops.", "Turned back early." / "Called home early.", "Knocked out: %s.", "Barding lost: %s.", "Found nothing to
bring back.", "Supplies for %s." (colony quests); later letters "More finds.". Mail rules for a player with no mailbox:
report letters go straight to the Inbox (past the 54 cap), never expire, are read at any mailbox; the courier's visit
runs only when a mailbox of theirs is loaded.

**Recall.** From the hatchery screen (the same Recall as a working drekki, Take out right), or the board: the whole
party comes home at once; its timeline stops at now (passed nodes only), each member keeps its health and barding of
that moment, the loot so far is mailed, nobody rests except those already knocked out, the quest is spent. A recall
after the end does nothing. The hatchery's roster rows carry `Extra.ADVENTURING` (64, against `JOB` 128); the
`AdventureNotes` packet gives party member names and the quest name.

**Returns.** Members come back to their hatchery by the normal rules (room: home; the hatchery gone: No hatchery; no
re-homing). Health and barding (worn, or gone when broken) are written to each save.

**The guild.** Membership is the world's (`AdventureData`), so it outlasts death, relog and restart. The invite comes
once ever, by mail with a mailbox (checked each second and at login), when one hatchery of the player holds 4 Mature
drekki with at least 2 pure coats (rare lines count; ghosts, tombs and No hatchery do not). Letter from "D.A.G.",
carried by Manj'o (Mature, pure Clay, Solar eyes, undyed leather barding and saddlebag; Power A, Speed B, Toughness S,
Stamina B; provoke, marked, stamp_out, patchwork, hearty), signed "Catherine," / "Drekki Adventurers Guild" (own lang
lines), with a Guild Invitation Certificate. Using the certificate joins and spends it; a member keeps it. Not craftable.
`/drekki guild grant|revoke|certificate <player>`. Player text never states the invite's numbers.

**Colony boards (MineColonies only).** A board inside a Drekki Stable's footprint (`IBuilding.isInBuilding`) is a
colony board. It has no fixed owner: each player with the colony's hut access (`ACCESS_HUTS`) uses their own book
(their drekki, their quests), linked to the stable's hatchery unless they pick one of their own; strangers are refused.
It looks active while a party sent from it is away. A stable removed makes it a normal board; parties away are not
touched. It offers 2 supply quests a day (slots 50, 51) besides the 5: their reward is what the colony needs now
(read at the view and again at the send; nothing in the colony is changed): open requests nobody in the colony
answers (the player and retrying resolvers; a tool request becomes one plain fitting tool), each builder's work order
shortfall (needed less available and on its way), and food when citizens are hungry. Two kinds give one quest each
(builder; requests or food), one kind is split in two, nothing needed gives staples (bread, baked potatoes, logs,
cobblestone, torches, glass). One stack per need, at most 2 / 4 / 6 stacks; tier by the reward's worth (6 and 14).
A need one quest has no room for goes to the other while it has room, the most needed first.
Never denied or creative-only items. The reward is fixed and frozen at the send, delivered with the destination's
step (not on a failure or an early recall), with node loot at every other fight or gathering stop and no chest rolls. The quest goes to a near
village (else a near biome, any village, any biome) and is named "Supply run: builder materials" and the like.
Blueprint blocks (for the stable's level 3 and 4 blueprints): tag the board's master `adventure_board` and the mailbox
`mailbox`; after a build the board is made ownerless and the mailbox becomes the colony owner's (as built: "The
stable's mailbox and Drekki Adventure Board").

**Debug commands** (permission 2): `/drekki adventure fastforward <player> <seconds>`, `force <board pos> <structure
or biome> <tier, 0 = its own>`, `lootmap [structure]`, `danger`.
