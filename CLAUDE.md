# minecraft-rancher-companion: Drekki Rancher

A standalone NeoForge mod for Minecraft 1.21.1, display name "Drekki Rancher" (mod id `rancher_companion`, kept so
saved worlds keep their drekki). It must run in plain NeoForge with only its own declared
dependencies; the Haven pack (`../minecraft-haven-pack`) may ship it later, but nothing here may need a Haven mod.

**State:** public on GitHub (`Frosthaven/minecraft-rancher-companion`), in the Haven pack since 0.2.0 (the teaser:
blocks, trough, trader egg; see `spec.md` "Teaser release"). 0.3.0 is the pup release (`spec.md` "Pup release"):
hatching, the roster, check in and out, the small carrier, petting, names, the trader's hats, the trough screen. 0.4.0 is the growth release: Fledglings, hunger, mood, traits, combat, barding and bags, tombstones and ghosts. 0.5.0 is the traits update: caps 2/4/5, the Potion of Horizons, affinity limits, nine new traits, the fifteen former biome traits as activity traits, rarity tiers, and the Mature stage (saddle slot, riding, the four abilities; no breeding). 0.6.0: one Drekki Barding per tier for Fledglings and Matures (the old Fledgling ids stay registered as hidden legacy items that become the one barding when touched, `DrekkiItems.LEGACY_FLEDGLING_BARDING` / `BardingItem.current`: aliases broke joining a server one release behind; wear on a Fledgling scaled by `Barding.wearScale`). Push to `main` only when the user asks. The design is in `spec.md` (every decision, open questions at the end) and on the design page listed in
`artifacts.md`; keep both in step with any change. Ask the user before inventing a feature.

## Layout (`src/main/java/dev/frosthaven/ranchercompanion`)

- `RancherCompanion`: the entity type, attributes, commands, showcase hooks; hands off to `client/` only on the client.
- `look/`: pure data, no Minecraft types, unit tested. `Dims` (per-stage pixel dimensions), `Lineage` (nine bloodlines
  at four tiers plus twenty-three rare and ultra rare lines: fur, trim, sheen, eye and particle colors), `Astral`, `Diet`, `Anim` (every loop, the
  first stage that can do it, its travel speed), `Palette` (color math), `Gear` (hats, barding tiers and dyes).
- `trail/` (0.8.0, spec "Trails"): `Trails` (per-level saved graph of Drekki Footprints and Straw Bedding, reconciled on chunk
  load), `TrailWalk` (the goal: 5-print stretches, retries a missing path for 2 s, `PenNodes` lets a walker path within 2
  blocks of a print), `TrailWalks` (walk records; a walker in ground that does not tick becomes a record moved once a second,
  and appears where its print ticks again; `Ranch.syncHatchery`, `onJoin` and `onLeave` know walkers). GameTests in
  `test/TrailTests` (batch `trails_by_day`: other tests set the shared world's time, and a walk turns home at night);
  real game: `./gradlew runSelfTestTrails -PwithPonder` (Gradle on Java 21: a Java 27 default cannot compile the build
  script).
- `entity/DrekkiEntity`: synched look (stage, lineage, diet, astral, horn, hat, barding, dye) and a pinned loop; stage sets the hitbox.
- `item/`: `DrekkiItems` registers every item (barding, carriers, hats, tonics, the egg) in display order (`ALL`) plus the
  creative tab; recipes are JSON under `data/rancher_companion/recipe`; barding is dyeable (`#minecraft:dyeable`).
  Item icons come from `tools/item_icons.py` (`uv run --with pillow python -I tools/item_icons.py`); the 3D models
  (bags, carriers, tombstone) and their textures from `tools/item_models.py` (same command).
  `item/LightSync` (0.13.3): the drekki screen, tombstone and bag menus send a bag's contents as item and count only, and
  the bag window one slot a packet; a new menu or sync that carries gear needs it and a row in `test/GearSizeTests`.
- `compat/minecolonies/graves/`: the decorative graves; `NamedGraveBlock` + `NamedGraveBlockEntity` (0.13.3, the plaque's
  lines and placer), `GraveEdit` (the text window's server side, `net/GraveText`), `client/GraveRenderer` (MineColonies'
  text placement), `client/screen/GraveScreen`; edit rights through `ranch/BuildRights` (FTB Chunks and MineColonies add
  their refusal). Tests: `test/GraveTests` (`-PgraveTests`), `FtbModeTests.buildRightsFollowTheClaim`, `runSelfTestCrafted`.
  Showcase mobs are NoAi; the travelling loops move them down a lane on the server and cut back.
- `client/rig/`: the design page's rig, ported one to one. `Rig` builds the same groups and cubes in the page's space
  (y up, z forward, pixels) with the page's pose helpers (`gait`, `legPose`, `legMix`, `mouth`, `flare`, `lift`,
  `forward`); `RigBake` packs every cube into a generated texture painted in its color with the page's fur grain
  (one draw per drekki, no texture files), bakes vanilla model parts, and paints the eye sheet, a glow texture (eyes, lamps) and a sheen texture drawn additively (`RenderType.eyes`), as the page's emissive;
  `Baked` copies node poses onto the parts each frame (page space to vanilla is a half turn about x: flip y and z,
  flip a rotation's axis the same way, then ZYX Euler). `Hats` and `BardingRig` are the page's hats and barding plates
  (no node scale here, so hats scale their own cubes); `BardingTex` paints each barding material's texture.
- `client/screen/ScreenSparks` (0.11.18): a line's effect (the rare lines' sparkle) around every model `ModelView` draws, from
  `DrekkiParticles.sparks` and `DrekkiCube.envelope` (the world's numbers; nothing kept for a line without one). Only the
  line's sparkle: the other world particles come from an action (run, glide, breath, guard...) or a state (a ghost's soul
  flame) and stay out. `-Prancher_fx` (`client/SelfTestFx`): every effect line's portrait and the roster's frame cost.
- `client/DrekkiAnimations`: the page's loops verbatim, by loop time in seconds. Change a loop on the page first,
  then port the numbers here. `DrekkiParticles` does the page's particle effects per client tick as `DrekkiCube`, the page's unlit see-through cube with its size modes (its own particle render type, position and color only).
- `DrekkiSounds` + `assets/rancher_companion/sounds.json`: the drekki's sound events, over the game's own files
  (trident pierce, bone meal, azalea leaves, armor and chain equip, shield block, panda nose breath, eating) or the
  mod's files below. `client/DrekkiAudio` is the page's sound scores, fired per client
  tick on the same loop phases, at the page's levels (`GAIN` is each rendered file's level before normalizing) and stage
  pitches; the wind and the breath's hiss are looping tickable sounds.
- `assets/rancher_companion/sounds/drekki/*.ogg`: the design page's synthesized cues (steps, whooshes, growls, calls,
  snore, breath bursts, wind and hiss loops), rendered offline from the page's own Web Audio code (Node with
  `node-web-audio-api`, then trimmed, loop-crossfaded, normalized). The page embeds the same files, so the page and the
  game sound alike. To change one, change the synthesizer on the page, re-render, and replace the file in both.
  Game sounds the engine cannot play as the page does (no filters, pitch clamped to 0.5..2, volume to 1) are baked
  there too by `tools/bake_sounds.py <page.html> <out>` from the takes the page embeds: the fox bite per stage (speed,
  tone, jaws aligned), the amethyst chime and a copy two octaves up, the fireball, ignite and explosion an octave up.
  It prints the gains and bite peaks for `SYN_GAIN`/`SAMPLE_PEAK` (page) and `GAIN`/`PEAK` (`DrekkiSounds`). The page
  caps each sound at the game's full volume and scores on 20 ticks a second, so it hears what the game plays.
- `ranch/`: owning drekki. `Roster` (saved data, the source of truth: every drekki's record, where it is and its
  hatchery), `Ranch` (hatch, check in and out, carriers, release; keeps each drekki in the world once: a joining entity
  the roster disagrees with is refused), `Flood` (the walk out from a hatchery, pure and unit tested), `Ground` (the
  world as a drekki stands in it: placement, the pen, the stable's ceiling and light checks).
  `Sites` (0.9.0, spec "the hatchery picker"): the hatchery screen's drop-down: which drekki are filed under which place,
  each place's view, Transfer here, naming drekki and hatcheries; `Hatcheries` (saved data) is the last-seen copy of every
  hatchery (owner, name, egg, breeding) so a far one shows without loading. Its packets (`net/HatcherySites`,
  `net/HatcheryEdit`) are optional, so games a release apart still join. GameTests in `test/SiteTests`; the real
  screen: `./gradlew runSelfTestSites` (`-Prancher_hold=<ticks>` holds each screen longer for a watched run; put Unlocked
  Typing and MonoLib in `run/mods` to see its buttons on the name popup). `ranch/Names`: names with formatting codes as
  styled text; `compat/unlockedtyping/FormatButtons` adds that mod's "§" and "?" buttons by class name (3.0.1's
  `FormattingWidgets.addTo`): after an Unlocked Typing update, check the popup still shows them.
  `Wild` (0.9.0, spec "Graveyards, wild tombstones and abandoned stables"): found drekki (names from
  `resources/rancher_companion/pet_names.txt`, dates, traits by rarity, dyed gear) for graveyard tombstones (their
  `Wild` NBT value, filled on the first tick), pillager leaders' tombstones (`item/WildLoot`) and an abandoned stable's
  strays (the trough's `Wild` flag; `Ranch.tameWild` on feeding); `Guardians` wakes a hazardous graveyard's guardian
  (`entity/GuardianDrekki`, its own MONSTER type) and records defeated ones. The structures come from
  `tools/graveyards.py` (`uv run --with nbtlib python -I tools/graveyards.py`); a hazardous layout's pool element name
  ends in `_hazard` (Guardians reads it). In-game check: `./gradlew runSelfTestGraves` (places each layout at fresh
  chunks; put Create and haven-create-ui-ux in `run/mods` for the Tame hint scene). `item/ChestLoot`: any tonic or
  potion a recipe makes joins structure chests (Lootr too, `runSelfTestLootr`) at 3.6%, so a new brewed tonic needs no
  list entry.
  The watched walkthrough of all of 0.9.0, each scene under a caption box (`client/Caption`): `./gradlew
  runSelfTestTour -Prancher_hold=100` (Sites, the new screens and tonics, Soft Landing, then Graves); put Create,
  haven-create-ui-ux, Unlocked Typing and MonoLib in `run/mods`, and take them out again before `runGameTestServer`
  (Create's sync packet fails the GameTest server).
- Permissions (spec "Permissions, trough links and the Drekki Stable", Parts 1 and 1b, and "Owner decides how far access
  goes"): `ranch/Access` is the one question, "may this player do this group (Care, Handle, Manage, Breed, Take out, Owner
  rights) on this hatchery, drekki or egg"; a drekki follows its home (`Access.place`). Editing permissions uses
  `Access.owner`; a Lend needs its owner or Manage (0.11.2). Bags: `Access.mayBag` (owner, Manage, the borrower,
  `Access.borrower`); a borrower also takes the barding off and on (`DrekkiMenu.slotLocked`). Troughs: Care adds and
  takes food (`TroughLinks.mayTake`). `ranch/Keep`: where a drekki out with a holder may be filed (`mayFile`), its return home
  (`goHome`, on logout and when Take out ends: `onLogout`, `recheck` each second and after each edit), Take ownership.
  `ranch/Lends` + `net/LendAct`: Lend from the drekki screen only (the borrower within `Lends.NEAR` = 5 blocks of the
  drekki, same world). `Roster.Entry.holder`/`lent`/`lender` (a Manage player's loan; `Keep.mayEndLoan`: its owner or
  that lender ends it, the borrower sends it back); `Roster.out(player)` is by
  the player it is out with. `ranch/Checkout` (check out and in, release, Return home, recall), `ranch/Follow` (the drekki
  with the player it is out with: bringBack, keepUp, Stay and Follow), `ranch/Jobs`, `ranch/Nest`, `ranch/Carriers`
  (split from `Ranch`). `ranch/Grants` (saved data, per owner: `Grant` scope and group bits), `ranch/GrantEdits` (the
  window's edits: the owner, or a member of a shared hatchery for their own list; tier edits), packets `net/GrantSync`,
  `net/GrantEdit`, both optional. The client asks its held copy (`Access.held`) only to gray controls:
  `client/screen/ScreenAccess`, `client/screen/PermissionsWindow` on `client/screen/TickGrid` (the one grid: players,
  tiers, the stable tab's read-only view), `client/screen/DrekkiDeals` (Lend, Take ownership, the lent label: drawn small on the name row, spot `deal_label`, so every stage has room).
  The roster shows a loan as "@<borrower>", "Lent to" on hover (`RosterTab.lentTip`). Player-name fields (Lend, the
  mail's To, the permissions' Add player since 0.11.8) are `client/screen/NameDialog.plain` with a supplier of names:
  chat-style suggestions (`look/NameMatch`, unit tested); the known names come by the optional `net/PlayerNames` when a
  mailbox or hatchery window opens (`Mail.sendNames`). A new player-name field uses the same. GameTests
  `test/LendTests`.
  `block/TroughLinks`: a trough's hatchery (a joined line of its owner's first, then a tuned item's, then the nearest;
  auto-link on load and every 5 s), feeding by link, Care on a trough; `item/TroughUntuneRecipe` clears tuning. GameTests
  `test/PermissionTests`, `test/KeepTests`, `test/TierTests`, `test/TroughLinkTests`, `test/TroughLineTests`,
  `test/StableShareTests` (colony run), `test/PartnerReviewTests` (through the server's packet handlers
  `DrekkiNet.onAction`/`onEdit`/`onLend` and screens opened by the real click: `Ranch.TEST_SCREENS` puts the menu on a mock
  player, whose connection takes no payloads); real game: `./gradlew runSelfTestPerms` (`client/SelfTestPerms`, `client/SelfTestDeals`; with the MineColonies or FTB jars in
  `run/mods` it also edits the tiers of that mode). `-Prancher_nocaptions` on the Perms, Colonies, Stable and live runs hides
  the caption box, for pictures of the screens alone.
- Permission modes (spec "Permission modes per hatchery"): `ranch/AccessModes` (Manual, Follow colony, Follow chunk on the
  hatchery's record, with each follow mode's tiers; compats register a `Mode` that sorts players into tiers; a mode falls back to Manual when its condition ends), `net/HatcheryModes`
  (the mode and the viewer's groups, sent with each hatchery view, optional); `GrantEdit.MODE` sets it. Follow colony:
  `compat/minecolonies/ColonyMode`; Follow chunk: `compat/ftb/ChunkMode` (FTB Chunks and Teams, compile only, loaded only
  with `ftbchunks`). GameTests: `test/ModeTests` (a stand-in mode, normal run), `test/ColonyModeTests` (colony run),
  `test/FtbModeTests` (namespace `rancher_ftb`: `./gradlew runGameTestServer -PftbTests` with the four jars of
  `run/mods-ftb/` (FTB Chunks, Teams, Library, Architectury, the pack's versions) in `run/mods`; fake players, as FTB's
  packets fail on a mock player's connection). `entity/OwnClicks` lets a click through a claim's cancel by our answer (anyone's on an owned mailbox).
- `ranch/Stables`: the Drekki Stable's hooks into the plain ranch (a shared hatchery, the rancher as mentor and its name
  for the mentor panel, `rancherName` and the optional `net/StableMentor`; the colony border for the pen, the raid
  hold), answered by `compat/minecolonies/stable` (`StableHooks.rancher`). Mentor time is stage days / (stage days + 2)
  of travel (`Vitals.mentorTime`, 0.11.2), a rancher's too. GameTest `test/StableMentorTests` (colony run).
- `entity/DrekkiGoals` (follow the owner with the catch-up teleport, stroll and sleep in the pen, pen-bound
  navigation) and `entity/DrekkiInteract` (petting, hats, owner-only name tags and carriers).
- `block/TombstoneBlock` + `TombstoneBlockEntity` + `TombstoneMenu`, `ranch/Tombs` (placing it at a death, the owner's
  death marker, kept for the next login when away): a drekki gone for good leaves its gear there.
- `block/HatcheryBlockEntity` (owner, anvil name, the egg and its incubation, the pens; puts back missing drekki),
  `block/TroughMenu` + `DrekkiMenus`. `net/` the hatchery screen's packets. `client/screen/` the hatchery and trough
  screens, drawn from `tools/screen_textures.py` (`uv run --with pillow python -I tools/screen_textures.py`).
- `client/BlockClient.TroughRenderer` (0.11.10): the food heap (up to 4 item models of the one stack) is not drawn
  beyond `FOOD_VIEW_BLOCKS` (24) from the camera (`getViewDistance`, vanilla's own check) nor in a shader pack's shadow
  pass (`ShadowPass`). The food lies 6 to 8 px below the rim, so beyond a few blocks it shows only from above. Two full
  troughs were 2.2 % of the render thread at Shane's shop (frame study 2026-12-12, 25 blocks away). Check: screenshots of
  troughs with 1, 32 and 64 items at 2 blocks, and at 23 and 25 blocks from above and level, on both builds (2026-12-12:
  same look at 2 and 23 blocks; at 25 blocks from above 0.11.9 showed a few red pixels of food, 0.11.10 an empty bed).
- `client/screen/ScreenSpots`: the hatchery screen's controls by name for the self tests (`press`, `spot`).
- `client/screen/ScrollBar` (2026-12-20): the one scroll bar of every list and long text (knob drag, track click, the click area
  1 px each side, tested after the list's own rows; `ScrollBarTest`). A list gives a `ScrollBar.Bar` (draw it with
  `Art.scrollKnob`, press it through its screen's `Grip`); a new list uses the same. Real game: the `*_drag_*` steps of
  `runSelfTestMail` and `runSelfTestSort` (`client/SelfTestScrollBars`).
- Sort icons on the drekki lists (spec "Sort icons on the drekki lists"): `client/screen/SortBar` is the one control (never a
  second form), `ListSorts` the client store per world, place and list, `ScreenSort` the hatchery screen's two lists (the
  roster's sort is put on the view's rows, so row indexes are the shown ones); rules in `look/ListSort` (`ListSortTest`).
  Real game: `./gradlew runSelfTestSort`, then `-Prancher_sort_again` in a second game (checks the remembered sorts).
  The MineColonies lists use the same control through `compat/minecolonies/client/SortPane` (BlockUI), their coats by
  the optional `net/RowCoats` (GameTest `RowCoatsTests` holds the lists' 0.11.17 bytes); steps `hut_drekki_tab_sort_*`,
  `col_hall_drekki_sort_status` (runSelfTestColonies) and `stable_tab_sort_name_desc` (runSelfTestStable).
- `client/SelfTest`: with `-Drancher_companion.selftest=true` the client plays the pup release's whole flow in the
  world it joins (single player, or a server where the player is an operator), through the game's own client
  interactions, and logs `[selftest] PASS|FAIL <step>` with a screenshot per step, then closes the game.
  Add `-Drancher_companion.selftest.traits=true` for `client/SelfTestTraits` instead: after the hatch and check out
  it screenshots the Ponder stable scene, then on a pad 4000 blocks east (away from claims and colonies) teaches every
  activity trait from the real activity (kills, falls, drowning, fire, powder snow, milk, fishing, trades, XP, a
  totem, a worn-out tool) and checks each ability as a player meets it. GameTests fake state; this is the real game.
  `-Drancher_companion.selftest.gear=true` runs `SelfTestTraits.gear` instead: barding and bags through the real
  drekki screen (shift-clicks, the stage checks, the bag screen), a hit into the barding, both dye recipes, and close
  shots of the gear on a Fledgling and a Mature. Run it in the pack too: with Sophisticated Backpacks the bags are its
  backpacks (compat/sophisticated).
- `ranch/Hidden` (spec "Hidden at the hatchery", 0.11.2): the roster's eye (`client/screen/RosterTab.eye`, `Art.seen`).
  A hidden drekki at home has no entity (`Roster.Entry.offWorld`: `Ranch.syncHatchery` skips it, `Ranch.onJoin` refuses
  its copies); the hatchery's block entity calls `Hidden.tick` once a second, which runs `Vitals.update` and a
  `Feeding.fromPack`/`fromHome` meal on a copy of its entity never added to the level (`DrekkiEntity.offstage`: no
  particles) and writes the save back. Away it is always visible; the flag is kept and applies when it is home again. A
  new per-second life rule belongs in `Vitals`, so hidden drekki get it too. GameTests `test/HiddenTests`,
  `test/StableHiddenTests` (colony run).
- `life/DietPick` (spec "Pup diet pick"): a pup's diet pick (Random or one diet), saved in its Life, set by the drekki
  screen's buttons (`DrekkiMenu`, ids from `DietPick.BUTTON`), asked by `Vitals.eats`, `Feeding` and the growth lock;
  `client/screen/DietIcons` draws the selector and the roster's mark (`net/PupDiets`, optional). GameTests
  `test/PupDietTests`, `test/PupDietStableTests` (colony run); real game `./gradlew runSelfTestDiet`.
- `entity/GoHere` (the whistle's sneak use: walk or summon to the looked-at block or seat, then stay; spec, Go here),
  `ranch/Aboard` (an owner riding a Create contraption: the follower is data until the ride's end; keepUp, bringBack,
  follow and arrive ask it; Create reached by class name; the traintest rig's `--aboard` run tests it),
  `ranch/Seats` (seats it can be sent to; none without Create) and `compat/create/` (Create's seats, the Employed job
  seats, and `client/JobHatLayer`: Create's job hats on the drekki's crown, reached by method handles since they return a
  Flywheel type). Employed drekki are `Roster.Where.WORK`: not the owner's checked-out one, kept while the owner is offline.
- `trait/`: `Trait` (every activity trait: how it is learned, its cooldown, the astral affinities that can learn it,
  the caps 2/4/5 and the potion's extra slot), `Traits` (who learns, the offer, who benefits), `Learning` and `Effects`
  (the 16 traits of 0.4.0), `FightTraits` (Provoke, Fade, Barbed Coat, Point Break, Marked) and `WorldTraits` (Staring
  Contest, Web Cutter, Live Wire, Rewind, the void), `Tips`. `item/DrekkiPotions` (the Potion of Horizons and the two
  potions brewed on the way: potion types, the brewing mixes, feeding it) with `client/PotionModels` (their icons, a
  wrap of the game's potion model). `life/Life.settleSlots` is the one-time update of a drekki saved under the 3/6/9 caps.
  `item/BardingEnchants` (what each chestplate and sword enchantment does on barding; `look/EnchantMath` its numbers);
  `client/rig/RigBake` bakes a plates-only copy of the model for the enchantment glint (`Baked.glint`, `Node.glint`).
  `-Drancher_companion.selftest.new=true` runs `client/SelfTestNewTraits` (0.5.0 in the real game; `./gradlew
  runSelfTestNew` in `run/saves/selftest`, a copy of the showcase world); `runSelfTestTraits` runs every trait.
- `trait/OpenRoad` (spec "The Open Road on its holder", 2026-12-20): the holder's own 10% in blocks a second, every way it
  moves: the root of 1.1 on its speed attribute (set with `Vitals.speedRank`), swim speed, `getRiddenSpeed`, a mail trip's
  time (`MailRules.deliveryTicks(rank, pace)`), a trail record's step. A new mover with a fixed speed or a timed trip takes
  `OpenRoad.pace`. The owner's bonus and the mob aura stay in `RoamTraits` (the aura passes holders by; on a mob it puts
  the root on both speed and swim speed). `trait/Downstream` the same way: the holder's own quarter on its swim speed
  (linear, ridden or not; times 1.1 with the Open Road), no air part (a drekki never runs out of air). `entity/Swim`
  (spec "Drekki swim as fast as players", "Downstream lets it dive"): in water an unridden drekki strokes with the square
  of its speed value, scaled to a paddling player's 2.235 blocks a second at factor 1.0 (`DrekkiEntity.moveRelative`), so
  every walking share holds in water; a ridden wade strokes by its ridden speed (`Swim.WADE`: a paddling player's pace);
  `Swim.Dive` takes a Downstream holder under water to its owner, `Swim.orderSpot`/`steer` to its Go here spot or
  fight (no path in open water); `Abilities.lunge` is the Pounce in water, `ElementalBall` keeps its air speed in
  water. A new fight move or ability must also work in water. GameTests `test/SwimTests`, `test/DiveFightTests`,
  `test/OpenRoadTests`, `test/DownstreamTests`, `test/OpenRoadColonyTests` (colony run).
- `trait/RoamTraits` (the fifteen former biome traits: learning, and the effects that need no rider), `entity/Riding`
  (a ridden Mature: the rider's game steers it, `look/RideMath` its numbers; the server's rules for a rider),
  `combat/Abilities` (Pounce, Elemental breath, Steel edge, Rejuvenate), `look/FootTint` (the birth biome's tint).
  Drekki stats (0.11.0, spec "Drekki stats"): `life/Ranks` (pure: budgets, inheritance, the parentless roll, Power on a
  bite; `Ranks.pinned` fixes the GameTest server's rolls; over budget the unshared stats pay first and the two
  highest shared stats are locked, and the variance's move is kept, since 0.11.14), saved as `ranks` in Life; `item/StatTonics` (the eight
  Greater/Lesser tonics: since 0.11.1 only the last step of a hatch, `Ranks.rearrange`: Greater X swaps X with the
  highest value, Lesser X with the lowest, first in stat order on a tie; the ranks are otherwise made as without a tonic); screens `client/screen/StatsView`, `StatArt`, `CoatLine`, `Dropdown` (both header drop-downs),
  roster letters by the optional `net/RowRanks`. Budget, top rank and S allowance come only from `Ranks.coat(line,
  rareBlood)` (rare blood: `Life.rareBlood`, awake on pure coats and rare lines, +5 and two S; spec "Rare blood"); a
  change of ranks or flag calls `DrekkiEntity.ranksChanged()` (max health, speed, sync). Speed: pace grows with the square of
  the speed value; the attribute takes the root of the share, a colony job sets a colonist's value (`ColonyRules.dutySpeed`,
  `Vitals.speedRank`, `test/PaceTests`). The one-time roll of an older drekki is seeded from its id (`Ranks.oneTime`); a rollback
  to 0.10.1 drops `ranks`, and a drekki bred under 0.11.0 then loses its inherited ranks (known limit, spec). Barding is armor since 0.11.0 (spec "Barding as armor"): the split in
  `DrekkiEntity.actuallyHurt` (NeoForge reads the hit from its damage container: set it there). GameTests `test/StatTests`,
  `StatTonicTests`, `BardingArmorTests`, `BreathTests`; logged fights `test/DamageLog`; real game `./gradlew
  runSelfTestStats` (`client/SelfTestStats`).
  Allies (spec "Allies"): `combat/Allies` is the one rule for who a drekki's help reaches, `combat/AllyEffects` the one
  way to give it; `Traits.near`/`ready` ask the same rule. A new helping trait or ability uses them and covers every
  friendly unit. GameTests `test/AllyTests`, `test/ColonyAllyTests` (colony run).
  Combat balance (spec "Combat balance as built"): `item/Barding` holds each tier's bite and ball bonus and the wear
  rate (`Barding.wear`); `combat/RangedMoves` a ranged drekki's spacing, safe back-off and breath dash. GameTests
  `test/BiteBonusTests`, `test/RangedMoveTests`; real game `./gradlew runSelfTestCombat` (`client/SelfTestCombat`: the
  barding tooltips, a fight on open ground and in a pen). The tooltip's bonus lines (`client/ItemSubtext.bardingStats`):
  "Bite and Pounce", "Ball and Breath"; in a drekki's own barding slot only its family's line (`RangedMoves.ranged`).
  `client/RiderSeat` draws the rider as the page does (on the animated saddle, hands at the reins; `mixin/PlayerModelMixin`).
  `entity/OwnClicks` lets an owner's click on their own drekki through on claimed land. `Ranch.keepUp` is the
  once-a-second net that brings a lost follower back (off on the GameTest server, whose mock owners stay online).
  `-Drancher_companion.selftest.mature=true` with `selftest.new` runs `client/SelfTestMature` (`./gradlew
  runSelfTestMature`; `-Prancher_sections=a+b` picks sections): the real sprint, swim, boat, horse
  and strider rides, and riding with the real keys. Section `sitmount` (`client/SelfTestSitMount`): a drekki told to Stay
  sits, stands when mounted (`DrekkiEntity.sitsDown`) and sits again off its back.
  `client/RideTest` + `RideTestServer` are the ride on a dedicated server (`./gradlew runRideTestServer` in
  `run/ridetest-server`, then `runRideTestClient`; the server needs `eula.txt`, an offline `server.properties` on port
  25577, the player in `ops.json` and a world where they have a drekki checked out, e.g. a copy of `run/saves/selftest`).
  Single player hides what a server does with its rider's moves; this run counts "moved wrongly" in the server's log.
  A new entity must have its real hitbox before any synced value comes (the constructor's `refreshDimensions`).
- `mail/` (0.11.0, spec "Mail"): `MailData` (saved data `rancher_companion_mail`: every letter once, items with it; the
  welcomed players; each player's mailboxes), `Letter`, `MailRules` (pure: minutes by Speed rank, Inbox cap 54, 7 days,
  text), `Mail` (who may: any real player opens any mailbox on their own list, `mayOpen`; only its owner sends from it,
  `maySend`, or breaks it, `mayBreak` and the BreakEvent; the window's actions from `net/MailAct`, deliveries and returns
  once a second, each player's own flag by the optional `net/MailFlag` (`flagTo`, at login and on every change), chat
  lines, the Benefactor's welcome; `fromBenefactor` writes every Benefactor letter), `Repopulation` (0.11.6, spec "The
  Benefactor's repopulation letters": the intro at 12 of a player's own living drekki that belong to one hatchery (its
  roster `base`, whatever the drekki does: at home, out, employed; since 0.11.7), a thank-you per 5
  releases counted from it, `Checkout.release` reports each; the reward pool; `Letter.ordinary` marks a Benefactor
  letter that is ordinary mail, not a quest letter; lifetime release counts for stats and `/drekki releases` (operators,
  `DrekkiCommands`); GameTests `test/RepopTests`), `MailCourier` (hire, dismiss, the trip: the real courier leaves the world and its record is
  `WORK` role 6; since 0.11.2 it sits on its own Straw Bedding within 2 blocks of the mailbox (Chebyshev), its stay spot:
  no hire without one, dismissed when it is gone and no other is free (`MailCourier.beds`, `keepBed`; reserved from every other
  drekki's sleep and rest picks until dismissed: `MailCourier.reservedBy`, `entity/Beds.reservedOther`), not pushed, facing the mailbox, asleep there at its bedtime (`DrekkiEntity.atMailPost`,
  `facePost`; GameTests `test/CourierBedTests`); `Jobs.employMail`, `Jobs.dismiss`; its meals are every job's chain in `entity/EatGoal.packMeal`, a
  feeding-upgrade bag then its own base hatchery's troughs, `Feeding.fromHome`, as every job's), `MailSyncs` (to every window open on a list: the light `net/MailList`, four icons a letter; the opened letter whole by `net/MailLetter` on `MailAct.READ`, in parts; a game without those channels gets the old `net/MailSync`, bounded, `MailSyncs.legacy`), `MailWire` (0.13.2: every mail packet's hard maximum, computed from its fields; GameTests `test/MailSizeTests` fill all three views with 100-page books and shulker boxes of them and log `[mail size]` lines; a field added to a mail packet needs its bound there; the real proof on a dedicated server: `./gradlew runMailHeavyServer`, then `runMailHeavyClient` hidden, `-Prancher_oldmail` for a 0.13.1 game, `client/SelfTestMailHeavy`, `MailHeavyServer`, which logs `[mailheavy] worst tick gap`), `LetterSends` (0.13.3: an
  opened letter's parts are built on one worker thread from ItemStack copies, each stack measured once; per window one job,
  no resend of what it has, a byte budget; never encode stacks on the server thread for a READ; Send refuses a player letter
  over `MailWire.PLAYER_LETTER_MAX`; GameTest `test/MailReadCostTests` times the READ handler and logs `[mail read]`), `MailLook`
  (a courier's look and details on a letter). Blocks `block/MailboxBlock`, `MailboxBlockEntity` (owner and courier; no hatchery link since
  0.11.2, an old save's `Link` is ignored), `MailMenu` (`listOwner` is always the viewer) (the compose slots: 6, or 3 when the client lacks `net/MailTakeAll`'s channel, sent in the
  open data; letters' attachments only by packet; each `Letter` saves its slot count, `MailRules` 3 old / 6 player / 27 lore). Client `client/screen/Mail*`
  (`MailCells`: a letter's cells, rows of six with their own scroll bar past three),
  `client/MailMarker` (the flag and the envelope, per viewer: drawn from `MailMarker.unread`; the block model has no flag,
  the standalone `block/mailbox_flag_up`/`_down` models are drawn turned by FACING; the FLAG block state stays down on the
  server, kept for block state ids and Ponder), `client/MailPuppets` (the couriers' runs: display copies, never
  entities; `DrekkiRenderer.fade`). The model and marker from `tools/mailbox_model.py` (`uv run --with pillow python -I
  tools/mailbox_model.py`). GameTests `test/MailTests`, `test/MailSecurityTests`, `test/MailReviewTests`, `test/MailOpenTests` (every mailbox is
  everyone's, the flag per player, old Mail bits and links; helpers `test/MailKit`, whose `plain` player is a real,
  connection-less stranger for the colony and FTB runs: a fake player never opens a mailbox), the colony and FTB runs'
  `aStrangerOpensAMailbox...` (the real claim cancel),
  `test/CourierFoodTests` (namespace `rancher_soph`: `./gradlew runGameTestServer -PsophTests` with the two jars of
  `run/mods-soph/` (Sophisticated Backpacks and Core, the pack's versions, from the Gradle cache) in `run/mods`; fake
  players, as Sophisticated's login payloads fail on a mock player); real game
  `./gradlew runSelfTestMail` (`-PwithPonder` adds the Ponder scenes; `client/SelfTestMail`, `SelfTestMailMore`;
  `-Prancher_mailnames` only the pictures showing the News Cap's name; `-Prancher_mailview` only the letter's courier link,
  the window's own courier's details and Lucy, `client/SelfTestMailView`). `mail/Lucy` (0.11.18): the Benefactor's courier, one
  fixed look made at sync time (`Lucy.courierOf`), never kept on a letter, never an entity (eyes Deep and Aero as
  `Astral`/`Astral2`, Horizons and six traits in a drekki's own Life keys; `MailLook` carries `Horizons` for every
  courier); GameTests `test/LucyTests`.
  The window's own courier's details go only to a viewer the hatchery screen lists it to (`MailSyncs.inspectable`). Rollback to 0.10.1: a drekki wearing the News Cap
  item may fail there and Mail grants are dropped (spec, Mail as built). Group bit 6 (the old Mail group) is reserved:
  never give it to a new group.
- `compat/journeymap/DrekkiMap` (the magenta death marker; JourneyMap finds it by its annotation),
  `compat/jei/DrekkiJei` (barding dye recipes for JEI) and `compat/ponder/DrekkiPonder` with `TroughScenes` (build
  guides; schematics and lang from `uv run --with nbtlib python -I tools/ponder_scenes.py`, which reads both classes'
  texts and fails when a scene's content (blocks, entities, paths, pointers) sits more than one block off its square
  plate's center): optional, compile only against JEI's and
  Ponder's maven artifacts, registered only when the mod is loaded.
- Sleep (`DrekkiEntity.SLEEPING`, not saved): set only by the pen's `DrekkiGoals.Sleep`, `trail/TrailWalk`, `ColonyGuards` (doze) and
  `CourierWork`. Since 0.11.15 it ends at a check out (`bind` with no home), when `Follow` starts, and by the net in
  `tick()`: asleep and walking a path for half a second logs `[drekki sleep]` and wakes it (a line there names a path that
  forgot to end a sleep). `test/TrailTests` `aTrailSleeperCheckedOutWakes`, `aSleeperThatWalksAPathWakes`.
- 0.11.17 (Allison's reports, 2026-12-20). Marked counts an owner's arrow that LANDS on a living thing from 20 blocks or more
  (`FightTraits.landed`, `ProjectileImpactEvent`; was arrow damage from 30): Ars Nouveau's spell arrow resolves its spell before
  the arrow's own hit, so with a strong spell the arrow's damage met the hurt cooldown and never landed (measured: Harm + 2
  Amplify counted 4 of 12 before, 12 of 12 now). Its learner range is 30 (the drekki runs at the mob). A player's Ars ice shard
  hurt a drekki: it hits as `thrown` damage by the shard alone, which has no owner and names its caster in a field `shooter`;
  `FriendlyFire.byPlayer` reads that field and `DrekkiEntity.byPlayer(DamageSource)` uses it (measured with Ars 5.13.3: 3 and 1
  damage before, 0 now; a shard a mob cast still hurts). Nothing in Ars freezes a drekki (measured). The real-Ars GameTests are
  not in the repo (they need Ars, Curios and GeckoLib in `run/mods` and a FakePlayer: Curios' sync payload fails the mock player).
- Guard drekki and orders (0.11.17, `ColonyGuards.order`, once a second, and `CombatGoals.PickTarget`): a guard's fight is its
  attack order, so Provoke and Marked work on duty. In order: the mob its Provoke holds; the mob a citizen guard of its hut
  fights (MineColonies' threat table); with Provoke ready, a mob that is after a citizen or another owned drekki; the mob a
  guard drekki with Marked fights (colony-wide, within 32; of several markers the lowest id leads); else its own pick.
  `test/GuardTraitTests` (colony run). A level 1 guard tower takes one drekki, and a guard needs a night eye: test scenes with
  two guards use two towers and two owners (a second check out by one owner takes the first off duty).
- Trail walkers that block each other pass through each other for 3 s (`trail/Passing`). A pass that did not free
  the walker (it still stands within 1 block of where the pass began) is not renewed there for 30 s (0.11.16), so
  `TrailWalk.standing` sees it and the walk turns back. Before, walkers that stood together renewed the pass every
  1.5 s and never recovered (live 2026-12-18, 1,641 `[trails] ... blocked each other` lines in 33 minutes).
- `test/RanchTests`: GameTests (`./gradlew runGameTestServer`) for hatch, check out and in, carrier, release,
  placement behind a fence and a refused stale copy.
- `client/DrekkiModels` caches one baked model per look; `DrekkiRenderer` picks it and draws locked eyes full bright.
- `showcase/`: `Layout` (where the showcase puts every row, stand-in and camera shot; shared by both sides),
  `Showcase` (spawns every group, `/drekki showcase`; with the showcase flag it runs on login and walks the camera;
  group C is a Ruin in each hat at every stage, a Ruin adult in each barding tier and a wall of framed items; the feed
  loops eat from a `trough` block shaped like the page's feeder; `night_*` shots are taken at midnight to show the sheen),
  `ShowcaseBuild` (with `-Drancher_companion.buildworld=true` the dedicated server spawns everything, saves and stops),
  `client/ShowcaseClient` (takes a screenshot after each teleport, then closes the game).

## Adventure board (`adventure/`, spec "Drekki Adventure Board")

Server side of quests: `Route`/`RouteGen`/`Sim`/`Risk`/`Tuning`/`Need` are pure (unit tested in `AdventureSimTest`;
`AdventureNeedTest` holds the 0.13.1 promise: a party at half of `Need.requirement` arrives in 95 % of 1000 seeded runs
on every tier, near and far, and route, and prints `[need]` lines; a damage change must keep it);
`QuestGen`, `Destinations`, `Danger` (tiers from game data), `Adventures` (send), `Returns` (end and recall),
`AdventureMail` (report letters), `Guild`, `BoardViews` (the view and every action, server checked), `AdventureData`
(saved data). `loot/`: the structure loot map, `LootValue`, rolls, balance. Colony boards: `ColonyBoards` (common, a hook)
and `compat/minecolonies/stable/StableBoards`. GameTests: `Adventure*Tests` (colony ones in `rancher_colonies`). After
a loot or danger change, read the `[adventure danger]` lines of the GameTest log: `AdventureDangerTests` holds the
vanilla tier targets.

Every quest has three routes (`Route.Style`: shortcut, safe road, foraging; `RouteGen.routes`), each from its own
seed; their trade-off lives in `Tuning.ROUTE_*` and `AdventureSimTest` checks it (safe road safest, foraging most
finds; it prints the means). Board screen: `BoardRoute` (route rows, stop list, a party's run), `BoardChain` (frames,
colors, icons), `BoardStops` (stop names and hovers), `BoardParty` (slots and damage bars), `BoardRewards`, `BoardList`.
Self test: `./gradlew runSelfTestBoard -PwithPonder` (colony: `-Prancher_boardcolony`, MineColonies jars in `run/mods`).

## Showcase (screenshots of everything, no hands)

`uv run --with nbtlib python -I tools/showcase.py` builds `run/saves/showcase` (a flat world the dedicated server
generates once), writes `run/options.txt` (no pause on focus loss, far entities, 1600x900), then runs the
`showcase` run config (`./gradlew runShowcase`: `--quickPlaySingleplayer showcase` with
`-Drancher_companion.showcase=true`). The mod spawns group A (every lineage at every stage, one row per family, tiers
along the row) and group B (every loop at every stage that can do it, with a hay feeder and armor-stand stand-ins),
puts the player in spectator, teleports through `Layout.shots()` and takes `run/screenshots/showcase_<shot>.png`
after each; the client then stops the game. The tool copies them to `docs/showcase/`. The showcase flag also writes
every generated texture sheet to `run/debug_textures/<stage>_<line>_<diet>_<astral>_<horn>.png` for inspection. Needs the desktop session
(`WAYLAND_DISPLAY=wayland-1 DISPLAY=:0 XDG_RUNTIME_DIR=/run/user/1000` from an agent shell); about four minutes.
Gradle needs Java 21 to run: the tool points `JAVA_HOME` at the toolchain JDK Gradle downloaded if it is unset.

`tools/showcase.py world spawn` builds the same world headless (no window, no screenshots): the dedicated server
opens `run/saves/showcase` with `./gradlew runShowcaseWorld`, spawns every group, saves and stops. Use it to hand
the world to another machine.

## Stack

The build is copied from `../minecraft-haven-arachnowhat` with its specifics stripped:

- `build.gradle`, `settings.gradle`, `gradle.properties`, `gradle/wrapper/`, `gradlew`, `gradlew.bat`, `.gitattributes`,
  `src/main/templates/META-INF/neoforge.mods.toml` (expanded from `gradle.properties` by `generateModMetadata`).
- ModDevGradle `net.neoforged.moddev` 2.0.148, Gradle 9.2.1 wrapper, Parchment 2024.11.17.
- Java 21 toolchain (`java.toolchain.languageVersion = 21`). The machine's own `java` is 27; the foojay plugin in
  `settings.gradle` downloads JDK 21 for Gradle. Mojang ships Java 21 to players.
- `neo_version=21.1.262`: the Haven pack's NeoForge (its floor, see the pack's `policy.toml`). Building against a newer
  NeoForge than the pack's breaks the mod there.
- Ids: `mod_id=rancher_companion`, `mod_group_id=dev.frosthaven.ranchercompanion`, `archivesName = 'drekki-rancher'`,
  `mod_license=MIT` (the suggested ids, used for the first build without confirmation; rename if the user wants).
- Add the `runs` block (as `../minecraft-haven-consolidated/build.gradle` has) plus a GameTest server:

  ```groovy
  runs {
      client { client() }
      server { server(); programArgument '--nogui' }
      gameTestServer { type = "gameTestServer" }
  }
  ```
- JUnit 5 for pure logic, as `../minecraft-haven-compat/build.gradle` sets it up (`junit-bom`, `junit-jupiter`,
  `junit-platform-launcher`).

## Addons: integration with other mods

Integrations with other mods are optional and stay that way, as in arachnowhat's `compat/irons`:

- Compile against the other mod with `compileOnly` only. Modrinth's maven (`maven.modrinth:<slug>:<version id>`) takes
  a **version id**: a version number alone can pick the Fabric build. Put the exact version in a comment.
- Declare it in `neoforge.mods.toml` as `type="optional"`, with `ordering` only when load order matters.
- Keep every class that touches the other mod in `compat/<mod>/`, reached only after `ModList.get().isLoaded("<id>")`.
  A class in the main path that imports it crashes plain NeoForge.
- Mixins into another mod's classes: `@Pseudo`, `require = 0`, in a separate mixin config when there are many.
- To test with the other mod in the dev runs, add it as `localRuntime` (on the dev classpath, not published).
- Test both with the other mod and without it. The run without it is the one that finds the crash.

## MineColonies jobs (`compat/minecolonies/`, 0.9.2; spec "MineColonies jobs")

- API only, no mixins: our module joins `ModBuildings` guard tower, barracks tower and warehouse producers in common
  setup (`ColonyCompat`, a LinkageError turns the jobs off with one log line; both sides log `[colony jobs] ... module id
  N`, which must match or MineColonies' building views misread). Couriers are two `IRequestResolver`s per warehouse
  (`couriers/`), made by `DrekkiModule.createResolvers` and saved by MineColonies through `CourierFactories` (ids 27710,
  27711: never change them; a colony cannot load its requests without them, so removing this mod needs
  `/minecolonies colony requestsystem-reset` first). Guards read `IGuardBuilding` getters.
- **Patrol** (`GuardPatrol`, spec "Guard drekki patrol with their hut", 2026-12-20): a drekki patrols as a citizen guard
  of its hut does. Shared point (`!requiresManualTarget()`: barracks towers, guard towers with manual points): read with
  `getNextPatrolTarget(false)`; its arrival calls `AbstractBuildingGuards.setPatrolTimer(1)` while the hut has citizens
  (MineColonies moves the point), else `GuardPatrol.Group` repeats MineColonies' `arrivedAtPatrolPoint` / `onColonyTick`
  bookkeeping for the drekki and calls `getNextPatrolTarget(true)`. Guard tower automatic: random walk within 20, then 2 in
  5 a building. Mine: `MinerLevel.getRandomCompletedNode`. After a MineColonies update re-read
  `AbstractEntityAIGuard.patrol`/`patrolMine` and `AbstractBuildingGuards.arrivedAtPatrolPoint`/`startPatrolNext`/
  `getNextPatrolTarget`/`onColonyTick` and `BuildingGuardTower.requiresManualTarget`. Tests `test/GuardPatrolTests` (colony
  run; `PatrolTestKit.keepAwake` ends a knight's doze on duty, which lasts up to 3000 ticks).
- Our code that must not depend on MineColonies lives in `ranch/ColonyRules` (eligibility, limits, hooks) and
  `ranch/Notices` (chat lines and item parcels for owners who are away). Every way off a colony job goes through
  `Roster.leaveColony` (from `move` and `remove`).
- Tests: `test/ColonyJobTests` is its own GameTest namespace (`rancher_colonies`): put MineColonies, Structurize, BlockUI,
  Domum Ornamentum and MultiPiston in `run/mods` (the jars of the pack's join test instance) and run
  `./gradlew runGameTestServer -PcolonyTests`; take them out again for the normal run (MineColonies sends the mock test
  players a login packet they refuse). JourneyMap in `run/mods` fails the normal GameTest run too (its join event loads a
  client class on the server); keep it out (e.g. `run/mods-journeymap/`) for that run. Colony tests use fake players with a fresh UUID each run (the test world's
  roster is kept between runs) and keep MineColonies types out of lambdas (NeoForge reads every test method's
  parameters, a lambda's too). In-game: `./gradlew runSelfTestColonies` (client/SelfTestColonies) with the same jars.
  That scene's map step also needs JourneyMap in `run/mods`. BlockUI gives a click or a wheel step to the top pane
  under the pointer and to no pane below it: a view we add to a MineColonies window must be only as large as what it
  holds (0.9.3's town hall views covered the whole window: no scrolling in the page's lists, no clicks on the left
  bookmarks while Drekki showed; 0.9.4, steps `col_hall_people_lists`, `col_hall_drekki_lists`, `col_hall_bookmarks`).
- **Walking** (spec "Employed drekki walking, the stuck net and Recall"): `entity/JobWalker` (a colony job's drekki only:
  doors and fence gates opened and closed behind inside its colony's land, ladders it fits; `DrekkiGoals.PenNavigation` /
  `PenNodes` call it), `ColonyWalk` (the job walk: never to a dead end, "No path" on the tab; the stuck net, 30 s of game
  time, `[drekki job] ... moved to its hut`; Recall). Tests `test/JobWalkTests`, `test/JobNetTests` (colony run); a test
  colony that fails must still be deleted (`JobWalkTests.cleanup`), or the next batches fail on its claim.
- **Colony jobs walk with MineColonies' path finder** (0.11.6): `ColonyNavigation` (a `MinecoloniesAdvancedPathNavigate`,
  swapped in by `DrekkiEntity.syncNavigation` at a colony job only), `ColonyWalk.goColony` reads its plans. JobWalker is
  the fallback. Her colony's scenes: `test/HavenColonyTests`, `./gradlew runGameTestServer -PhavenTests -Psprint`
  (colony jars in run/mods; template `rancher_haven/structure/haven_colony.nbt` from the live region file).
- After a MineColonies update: compile, both test runs, the haven scenes, and the in-game scene; check the `[colony jobs]` lines.
- **The Drekki Stable** (`compat/minecolonies/stable/`, spec "Part 2 as built"): `StableCompat` registers the hut block,
  item, building, job and modules at construction (module producers made inside the building entry's supplier, the
  same order on both sides; `[drekki stable] registered (modules ...)` in the log), `StableBuilding` keeps the stable's
  state, `StableSite` (claim, tags, restore), `StableTick` (colony tick, the index by hatchery, raids), `StableHooks`
  (the `ranch/Stables` answers, once a second the border and raid hold), `StablePlacement` (Structurize's rule for our
  hatchery, troughs, tufted leather, mailbox and board inside a stable: never replaced, matched whatever their color, no
  blueprint block entity data; the board anywhere costs one item, for its master), `StableColor`
  (the Settings tab's color, also the mailbox's and board's trim), `StableFood` + `RancherAI`/`RancherJob` (the rancher's chores and requests), `StableJobs`
  (job slots, replaces the old colony limit), `StableRemoval`, `StableModule`/`StableModuleView`/`client/StableWindow`
  (`gui/layoutdrekkistable.xml`). The hut block's model (a rancher's work table) comes from `tools/hut_model.py`
  (`python3 -I tools/hut_model.py`; pictures: `./gradlew runSelfTestStable -Prancher_hutonly`, client/SelfTestHut). Blueprints: `uv run --with nbtlib python -I tools/stable_blueprints.py` writes
  `blueprints/rancher_companion/haven_drekki_ranch/stable/drekkistable1..5.blueprint` (pack "Drekki Rancher", "Haven Drekki Ranch" before 0.11.3, renamed on load; each
  name one trailing digit, no other digits). Every level is written at the box of all levels (level 5's, one anchor), as
  MineColonies' own huts are, so the Build Tool's level 1 border shows the space the stable grows into: air over the
  ground, the keep-placeholder in the ground row (never above it: Structurize draws placeholders in a preview). Build Tool
  check: `./gradlew runSelfTestBuildTool` (client/SelfTestBuildTool, the MineColonies jars in `run/mods`; a fresh
  session's first pick, `-Prancher_buildtool="<pack>|<folder>|<key>"` for another pack's blueprint). The run fails (`tools/stable_checks.py`) on a block that is not vanilla, ours,
  the rack or Structurize's placeholder, on air in the ground row, on hay or barrels stacked two high with room on top (a
  builder picks such a top to work from and never climbs it: the level 4 upgrade stuck), when a walk from outside does not reach the hut, a
  rack, a trough or the loft, and on a walkable cell under a roof or in the yard at block light 0 (`dark`: lanterns
  where a barn has them, spec "Lighting"; the colony GameTest `test/StableLightTests` reads the game's light per level
  and logs every cell as `stable light`, to compare with the model after a change), and (`upgrades`) on a lantern, straw
  bedding or footprints of level N whose support is not the same block in level N+1 (an upgrade removes a changed block
  before it places the new one, so the lantern dropped as an item; spec "Upgrades drop nothing"; the same GameTest fails
  on any item in the building after each level). Put a new lantern only on a block every later level keeps. `fixtures` and `fronts`: one mailbox from level 3 and one
whole board from level 4 (the post corner inside the yard's east fence, spec "The stable's mailbox and Drekki Adventure
Board"), tagged `mailbox` and `adventure_board`, unchanged at every later level, the board's front clear; GameTests
`test/StableBoardTests` (colony run: owners, 7 quests, upgrades, an old level 3 upgraded or repaired, a mirrored build). Levels 3 to 5 stay 22 wide; a change to a level's depth or yard moves the way in, so
  update `StableSelfKit.depth`/`gate` (the path test and probe read them). GameTests `test/StableTests` (colony run; builds levels 1 to 5 through
  Structurize's placer with `StableTestKit.build`; a hand-made test stable gets corners 3 blocks round its hut, hatchery
  and troughs) and `test/StableBuilderTests` (the rancher's real AI after levels 1 to 5; and,
  opt-in with `-PrealBuilder`, a real builder citizen with work orders and racks of the blueprint's materials: it does
  not pass yet, the builder's job AI stays in INIT in the GameTest world (2026-12-06; again 2026-12-20 with
  `-PrealBuilderFrom=3 -PrealBuilderTo=4 -Psprint`, which place the levels below 3 at once and build 3 to 4: the
  citizen's own AI never leaves IDLE, so its job never starts), and its colony beside the border test's takes that
  colony's claims, so run it to work on it, not as a gate; the real builder's proof is `runSelfTestStableLive`). In-game: `./gradlew runSelfTestStable` (`client/SelfTestStable`,
  the MineColonies jars in `run/mods`): every level outside and inside, the window's tabs, two colors, a refused and a
  made hire, the rancher filling a trough. Crafter recipes (Blacksmith, Fletcher) in `data/rancher_companion/crafterrecipes`.
  Hover text inside a BlockUI window goes through `compat/minecolonies/client/PaneTip` (BlockUI's own tooltip), never the
  game's `renderComponentTooltip`: in the Haven pack Legendary Tooltips drew that as an empty box past the window (0.11.5).
  `-Prancher_stableui` stops `runSelfTestStable` after level 1 and checks the hovers (`client/SelfTestStableUi`: the grid's
  heads and ticks, a rank letter, the hire window's skill line); put Legendary Tooltips, Iceberg and Prism in `run/mods`
  to see the pack's tooltip path. MineColonies reads `<job id>.job.desc` and `<job id>.skills.desc` (hire window),
  `block.minecolonies.<hut>` (Build Tool cost line) and `com.minecolonies.coremod.setting.tooltip.<setting id>`.
- **Enderman switches** (0.11.7, spec "Haven Compat's enderman switches for drekki guards"): `ColonyGuards.fair` applies
  Haven Compat's `EndermanRule` (provoked follows `minecraft:enderman`, calm needs `haven_compat:enderman_unprovoked` in
  the tower's ignore list) only while `haven_compat` is loaded. When Haven Compat changes its rule or id, change both.
- **Part 3** (spec "Part 3 as built"): `stable/RancherGear` (the gear ladder, leather to netherite since 0.10.1,
  empty-slot equip, repair by the tier's own material from level 1; the chores in `RancherAI`, which does each chore standing within 2.5 blocks of its target),
  `CitizenPets` (idle colonists walk to and pet stable and employed drekki; since 0.11.13 the rancher too, as its lowest
  chore in `RancherAI` through the same walk (`setOut`, `step`, `stop`; spec "The rancher pets drekki"; never a courier on a
  round, `CourierWork.onRound`; tests `test/RancherPetTests`, colony run); "Petted a drekki" happiness; since 0.11.7 a
  working drekki's walk waits while a citizen comes to pet it (from its set-out, within 18 blocks), at most 10 s: `awaited`, checked in
  `ColonyWalk.go`; spec "Colonists pet patrolling guards again", tests `HavenColonyTests.citizensPet*`; MineColonies' stuck handler
  runs only while the drekki is not settled, `ColonyNavigation.DrekkiStuckHandler` and `settled` set by `ColonyWalk`: its
  move-away sent a guard at its post on 20-40 block walks, and without the handler her courier's rounds failed; every walk and a
  not-pettable reason are logged as `[drekki pets]` lines for the live server) and
  `mixin/CitizenHappinessReadMixin` (pseudo, its own optional config `rancher_companion.minecolonies.mixins.json`: our
  happiness ids survive MineColonies' read, so they persist and show in the citizen window; after a MineColonies update
  check the read still has the `newhappinesshandler` list and the mixin applies; `StableReviewTests.drekkiHappinessSurvivesACitizenReload`
  fails when it does not). Pre-taught crafter recipes in
  `data/rancher_companion/crafterrecipes` (Blacksmith: stone to netherite barding; Fletcher: wood and leather barding,
  bags); `StableTestKit.crafterMismatches` checks each against the game's recipe. `StablePending` breaks a removed
  stable's unloaded blocks when they load (never another player's). GameTests `test/StableGearTests` (equip, diamond at
  4, netherite at 5, repair at 1).
- **Part 3 review fixes** (spec "Part 3 review fixes"): `stable/IssuedGear` (colony-issued gear: the `colony_issued`
  component, back to the hut when the job ends or a player gets it, the owner's opt-out until a rehire), a stable's pen
  limited to the building's corners (`ranch/Stables.penBox`, answered by `StableHooks.area`), the Stable tab's own rows by
  `net/StableRows`, `data/minecolonies/tags/item/reduceable_product_excluded.json`. GameTests `test/IssuedGearTests`,
  `test/StableReviewTests` (helpers in `stable/StableReviewKit`). `test/CombatBalanceLog` only logs fights for
  the combat report (`required = false`; its lines are under the "combat balance" logger of a colony run).
  The rancher job speaks with the farmer's voices (MineColonies builds its voice table before our job exists).
- **The live colony scene** `./gradlew runSelfTestStableLive` (`client/SelfTestStableLive`, `stable/StableLiveKit`, the
  MineColonies jars in `run/mods`): a real builder citizen builds the stable's level 1 from its work order and upgrades it
  to 5 (materials on racks by its hut; the server at 100 ticks a second while it waits), checks the drekki, egg, a trough's
  food and the color at each level, and the rancher gets its food only from the warehouse through a courier citizen, at
  levels 1 and 5, then Part 3 (crafter windows, gear, repair, petting, the happiness window, a real deconstruction).
  Start each full run from a fresh copy of `run/saves/showcase` as `run/saves/selftest` (each run founds a colony at a
  new site and an aborted one leaves its stable, colony and drekki behind; the base flow's hatch then fails). `stable/
  BuilderUnstick` moves a builder that cannot reach its work spot while its citizen is at work (the first move of a
  work order logs `[drekki stable] ... moved to`, then one `... was moved N times` line; the scene cures random sickness).
  Its status line every 10 s names the work order's spot in the blueprint and its stage, the world's block there, the
  layer's blocks not placed yet and the builder's inventory. About 30 minutes; `-Prancher_post` adds the builder's resource list showing the mailbox (level 3) and the board (level 4)
  and their close ups and owner check after each real build (`client/SelfTestStablePost`, also the placer-built pictures
  of `runSelfTestStable` from level 3); `-Prancher_from=N` builds the levels below N at once, `-Prancher_extras` builds all five at once and
  runs Part 3 only, `-Prancher_extras -Prancher_crafters` only the crafter windows. Colony GameTests run side by side and their colonies' claims overlap: a test that
  fails before deleting its colony makes its neighbours fail too; fix the first failure.
- After a MineColonies or Structurize update: check `PlacementHandlers` still caches one handler per block
  (StablePlacement relies on it) and the hut block entity type still takes the `BlockEntityTypeAddBlocksEvent`.

## Testing, fastest loop first

1. **Unit tests** (`./gradlew test`): put decisions in pure classes without Minecraft types and test those. Tests that
   matter only: no tests of plain text or of design values.
2. **GameTests** (`./gradlew runGameTestServer`): in-world checks for server logic (entities, blocks, AI, saved
   data). Methods are `@GameTest` in a `@GameTestHolder(MOD_ID)` class with structure templates in
   `src/main/resources/data/<mod_id>/structure/`. The task exits non-zero when one fails, so it is a real gate.
3. **Dev runs** (`./gradlew runClient`, `./gradlew runServer`): vanilla, this mod and its `localRuntime` mods, in
   `run/` (git-ignored; `run/eula.txt` needs `eula=true` once). The client can join the dev server at
   `localhost:25565` (offline mode: set `online-mode=false` in `run/server.properties`). Java changes need a restart;
   resources reload with F3+T, data with `/reload`.
4. **In the Haven pack** (before the mod goes into the pack, and for any interaction with pack mods):
   - Never touch the player instances "Haven" or "Haven Snapshot". Copy one to a throwaway Prism instance
     (arachnowhat's `tools/harness.py` copies "Haven Snapshot" to `dev`) and put `build/libs/<jar>` in its `mods/`.
   - Launch: `prismlauncher -l "<instance>" -w "<world>"` (single player) or `-s localhost:25565` (a server). From an
     agent shell, set the desktop session first: `WAYLAND_DISPLAY=wayland-1 DISPLAY=:0 XDG_RUNTIME_DIR=/run/user/1000`.
   - Dedicated-server join test (catches registry and network sync bugs single player hides):
     `../minecraft-haven-consolidated/tools/join_test.py --extra-mod <jar>`; see its CLAUDE.md "Testing a
     dedicated-server join".
   - Pass = the client's `logs/latest.log` has no `Mixin apply ... failed`, no `Loading errors`, no `FATAL`, no crash
     report, and (for a server) the server logs `<player> joined the game`. Stay in the world a minute.
   - Look at the game: `grim <file>.png` takes a screenshot; read the PNG.

### Rules for the test machine (learned the hard way)

- Never send desktop input with xdotool or ydotool: it triggers a COSMIC remote-control permission prompt.
- Close Prism fully (`pkill -x prismlauncher`) before editing `instance.cfg` or `mmc-pack.json`: a running Prism
  writes its own copy back. Quotes in `instance.cfg` are Qt-escaped (`\"$INST_JAVA\"`).
- Close test games by working folder (`/proc/<pid>/cwd` under the test instance), never by a text pattern (a pattern
  once killed the agent's own shell; leftover games once held 46 GB).
- Single player pauses without window focus: set `pauseOnLostFocus:false` in the test instance's `options.txt`.
- A test script must stop when no game starts within a few minutes (a Prism dialog is open): screenshot it and report.
- Tell the user one line before each long step and the result after it. No silent multi-minute runs.
- Tooling must be portable (other developers on Windows, macOS, Linux): no paths from this PC in committed files.
  Machine settings come from environment variables or a git-ignored `local.toml`; the Prism folder defaults per OS
  (Linux `~/.local/share/PrismLauncher`, macOS `~/Library/Application Support/PrismLauncher`, Windows
  `%APPDATA%/PrismLauncher`).

### The user's Mac (Prism instance "Haven", NeoForge 21.1.262)

Reached over Tailscale SSH as `frosthaven@frosthaven-mbp14`; the first connection from a machine prints a
`login.tailscale.com` link the user must open, after which connections just work for a while. The Mac's login shell
is nushell: run remote commands as `ssh host /bin/bash -s <<'EOF' ... EOF`, and stream files with
`tar -cf - . | ssh host "/bin/bash -c 'tar -C DEST -xf -'"`, because `rsync` over that login shell breaks and nushell
rejects bash flags. The Prism folder is `~/Library/Application Support/PrismLauncher`. The same rule as here: never
touch "Haven"; copy it to `instances/dev` (rsync on the Mac, excluding saves, screenshots, logs, crash-reports,
journeymap/data, backups; `sed -i '' 's/^name=.*/name=dev/' instance.cfg`), put the jar in `dev/minecraft/mods/`
and worlds in `dev/minecraft/saves/`. Prism must be closed while the folder is created or it will not see it.

The showcase world was first delivered there on 2026-10-29 as `saves/showcase` ("Drekki showcase"): the world from
`tools/showcase.py` after a run, which holds every drekki and prop, with `level.dat`'s `Player` moved to
(12.5, -56, 13.5) facing north in creative flight, so the player loads in facing the Moss row; the loop rows start
240 blocks further north.
On 2026-11-05 it was replaced with the headless build (`tools/showcase.py world spawn`, `GameType` set to creative)
and the jar became `drekki-rancher-0.1.0.jar`. New rows: hats at z 360, barding at z 380, the item wall at z 400.

## Release

**Network compatibility across one release.** The pack moves players to a new release a few minutes before the server
restarts on it, so a game one release ahead must still join the old server. Anything both sides number or name must
stay readable: declare a new synced entity value (`EntityDataAccessor`) last in its class, never in the middle, never
reorder or remove one; version a changed packet. 0.4.6 put a value in the middle of `DrekkiEntity`'s and every updated
game got "Network Protocol Error" from the 0.4.5 server (2026-11-21). When a release cannot stay compatible, say so
before shipping, so the restart is not left on its 60 minute countdown.


`.github/workflows/release.yml` (from arachnowhat): every push to main publishes the jar as the rolling
`latest` release and an immutable `v<mod_version>-<sha7>` release; the Haven pack pins one by hash
(`just bump-mod drekki-rancher` in the pack repo). Bump `mod_version` in `gradle.properties` for each release.

## Commits

Author `Frosthaven <shane@thedragon.dev>`, no `Co-Authored-By` trailer. Imperative summary of what changed and why.

## Key hints (haven-create-ui-ux): check them on every feature change

The hotbar mod (haven-create-ui-ux 1.6.0+, repo minecraft-create-ui-remix) shows **contextual key hints** (centered
above the action bar: what the crosshair's target does with the held item) and **stateful key hints** (bottom right:
what the player rides, holds and wears, with modes and fuel; the Escape menu's global keys). Each hint comes from the
owning mod's own checks, called by class and method name (KeyRules, KeyCreate, KeyMods, KeyVanilla, KeyFluids), or from
audited data (`mod/keyhints`, remade with its `scan.py` / `scan2.py` and `merge.py`).

When this repo adds, removes or changes a right-click use, a held item's use, a key mapping, a mode, a worn device or
a readout (fuel, charge, level), update the hints in minecraft-create-ui-remix in the same piece of work: a rule, or a
data row, and a test scene. A rename of a class or method that a hint names by string fails silently (the hint just
disappears), so search minecraft-create-ui-remix for the old name before a rename.

Employed drekki (0.11.8): `DrekkiInteract.createJob(job)` says whether Create keeps the plain click; the hint rule asks it.
This repo: the hints call DrekkiInteract, GoHere, CreateSeats, Ranch and WhistleItem by name (ride, feed, pet, Drekki inventory, the whistle's Attack / Hire / Sit / Go here, hatchery eggs, traits while riding).
