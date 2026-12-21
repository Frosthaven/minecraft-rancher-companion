package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.ColonyGraves;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.DecayGraveBlock;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveEdit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.GraveTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.graves.NamedGraveBlockEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiData;
import dev.frosthaven.ranchercompanion.net.GraveText;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import dev.frosthaven.ranchercompanion.item.LookSwapRecipe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The decorative MineColonies graves (Shane, 2026-12-21). Their own namespace: {@code ./gradlew runGameTestServer
 * -PgraveTests} with MineColonies and its libraries in run/mods. The colony test runs three days of game ticks at sprint
 * speed (a grave decays by colony ticks, which the time command does not pass), and adds a day to the clock each 24000.
 */
@GameTestHolder("rancher_graves")
@PrefixGameTestTemplate(false)
public final class GraveTests {
    private GraveTests() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("grave tests");
    static final int DAY = 24000, DAYS = 3;

    static boolean skip(GameTestHelper t) {
        if (ModList.get().isLoaded("minecolonies")) return false;
        t.succeed();
        return true;
    }

    @GameTest(template = "floor", timeoutTicks = 60)
    public static void graveRecipesSwapAndKeepTheirLook(GameTestHelper t) {
        if (skip(t)) return;
        ItemStack p = new ItemStack(Items.POLISHED_ANDESITE), s = new ItemStack(Items.POLISHED_ANDESITE_SLAB), e = ItemStack.EMPTY;
        var g = CraftedTombTests.recipe(t, 3, 3, List.of(e, e, e, p, e, e, s, s, s));
        t.assertTrue(g.isPresent() && g.get().id().equals(ResourceLocation.fromNamespaceAndPath("rancher_companion", "colony_grave")), "the grave's recipe, no other: " + g.map(x -> x.id()));
        ItemStack fresh = CraftedTombTests.craft(t, g.get(), 3, 3, List.of(e, e, e, p, e, e, s, s, s));
        t.assertTrue(fresh.is(ColonyGraves.GRAVE_ITEM.get()) && !LookSwapRecipe.swapped(fresh, DecayGraveBlock.DECAYED), "a fresh grave: " + fresh.getComponentsPatch());
        var n = CraftedTombTests.recipe(t, 3, 3, List.of(s, s, s, e, p, e, s, s, s));
        t.assertTrue(n.isPresent() && n.get().id().equals(ResourceLocation.fromNamespaceAndPath("rancher_companion", "colony_named_grave")), "the named grave's recipe, no other: " + n.map(x -> x.id()));
        ItemStack decayed = CraftedTombTests.swap(t, fresh);
        t.assertTrue(decayed.is(ColonyGraves.GRAVE_ITEM.get()) && LookSwapRecipe.swapped(decayed, DecayGraveBlock.DECAYED), "fresh to decayed");
        t.assertTrue(ItemStack.isSameItemSameComponents(CraftedTombTests.swap(t, decayed), fresh), "decayed to fresh: the same item as before");
        t.assertTrue(CraftedTombTests.alone(t, new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get())).isEmpty(), "the named grave has one look: no recipe alone");
        /* placed outside any colony and mined: the same look back; no MineColonies block entity, so nothing of MineColonies
           holds it (the named grave's plaque is ours, 0.13.3) */
        BlockPos a = new BlockPos(1, 0, 2), b = new BlockPos(4, 0, 2), c = new BlockPos(7, 0, 2);
        CraftedTombTests.place(t, CraftedTombTests.miner(t), fresh.copy(), a);
        CraftedTombTests.place(t, CraftedTombTests.miner(t), decayed.copy(), b);
        CraftedTombTests.place(t, CraftedTombTests.miner(t), new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get()), c);
        t.assertTrue(!t.getLevel().getBlockState(t.absolutePos(a)).getValue(DecayGraveBlock.DECAYED) && t.getLevel().getBlockState(t.absolutePos(b)).getValue(DecayGraveBlock.DECAYED),
            "each places with its look");
        for (BlockPos r : new BlockPos[]{a, b}) t.assertTrue(t.getLevel().getBlockEntity(t.absolutePos(r)) == null, "no block entity at " + r);
        t.assertTrue(t.getLevel().getBlockEntity(t.absolutePos(c)) instanceof NamedGraveBlockEntity, "the named grave's plaque only");
        t.assertTrue(ItemStack.isSameItemSameComponents(CraftedTombTests.mine(t, a, ColonyGraves.GRAVE_ITEM.get()), fresh), "mined fresh: fresh");
        t.assertTrue(ItemStack.isSameItemSameComponents(CraftedTombTests.mine(t, b, ColonyGraves.GRAVE_ITEM.get()), decayed), "mined decayed: decayed");
        t.assertTrue(CraftedTombTests.mine(t, c, ColonyGraves.NAMED_GRAVE_ITEM.get()).getCount() == 1, "mined named grave: itself");
        t.succeed();
    }

    /** in a colony with a gravedigger, beside a real grave: three days on, ours stand as placed and the colony never lists
     *  them; the real grave decays and goes, as always. A GameTest colony is inactive (no member near), so the test runs
     *  MineColonies' grave tick itself every 500 ticks; the live colony with a player and a working gravedigger is the
     *  client run's (client/SelfTestCrafted) */
    @GameTest(template = "floor", timeoutTicks = DAY * DAYS + 2000, batch = "graves_days")
    public static void craftedGravesStayInAColonyWithAGravedigger(GameTestHelper t) {
        if (skip(t)) return;
        ServerPlayer owner = ColonyJobTests.player(t, "Mourner");
        Object colony = GraveTestKit.colonyWithGravedigger(t.getLevel(), t.absolutePos(new BlockPos(1, 1, 1)), t.absolutePos(new BlockPos(8, 1, 8)), owner);
        BlockPos real = GraveTestKit.citizenDies(t.getLevel(), colony, t.absolutePos(new BlockPos(2, 0, 6)));
        t.assertTrue(real != null && GraveTestKit.listed(colony).contains(real), "a citizen's death made a real grave, which the colony lists: " + real);
        ItemStack fresh = new ItemStack(ColonyGraves.GRAVE_ITEM.get()), decayed = LookSwapRecipe.other(fresh, DecayGraveBlock.DECAYED);
        BlockPos[] ours = {new BlockPos(5, 0, 3), new BlockPos(6, 0, 3), new BlockPos(7, 0, 3)};
        CraftedTombTests.place(t, owner, fresh.copy(), ours[0]);
        CraftedTombTests.place(t, owner, decayed.copy(), ours[1]);
        CraftedTombTests.place(t, owner, new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get()), ours[2]);
        var states = java.util.Arrays.stream(ours).map(r -> t.getLevel().getBlockState(t.absolutePos(r))).toList();
        t.assertTrue(states.get(0).is(ColonyGraves.GRAVE.get()) && states.get(1).getValue(DecayGraveBlock.DECAYED) && states.get(2).is(ColonyGraves.NAMED_GRAVE.get()), "placed: " + states);
        t.getLevel().getServer().tickRateManager().requestGameToSprint(DAY * DAYS + 1000);
        long start = t.getLevel().getGameTime();
        long[] realGone = {-1};
        t.onEachTick(() -> {
            long n = t.getLevel().getGameTime() - start;
            if (n > 0 && n % DAY == 0) t.getLevel().setDayTime(t.getLevel().getDayTime() + DAY);  /* a day on the clock too */
            if (n > 0 && n % 500 == 0) GraveTestKit.graveTick(colony);  /* the colony's grave tick, as with a member near */
            for (BlockPos r : ours) {
                BlockPos at = t.absolutePos(r);
                if (GraveTestKit.listed(colony).contains(at)) t.fail("the colony lists our grave at " + r + " after " + n + " ticks");
            }
            if (realGone[0] < 0 && !GraveTestKit.realGrave(t.getLevel(), real)) {
                realGone[0] = n;
                LOG.info("[grave test] the real grave left after {} ticks (buried in the graveyard: {})", n, GraveTestKit.buried(t.getLevel(), t.absolutePos(new BlockPos(8, 1, 8))));
            }
        });
        t.runAfterDelay(DAY * DAYS, () -> {
            for (int i = 0; i < ours.length; i++)
                t.assertTrue(t.getLevel().getBlockState(t.absolutePos(ours[i])).equals(states.get(i)), "after " + DAYS + " days, grave " + i + " as placed: " + t.getLevel().getBlockState(t.absolutePos(ours[i])));
            t.assertTrue(realGone[0] > 0, "the real grave went its usual way (it did not stay)");
            LOG.info("[grave test] {} days ({} ticks): our 3 graves as placed, never listed; the real grave left after {} ticks", DAYS, DAY * DAYS, realGone[0]);
            t.getLevel().getServer().tickRateManager().stopSprinting();
            dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.deleteIn(t.getLevel(), t.getBounds().inflate(1));
            t.succeed();
        });
    }

    static NamedGraveBlockEntity plaque(GameTestHelper t, BlockPos rel) {
        return t.getLevel().getBlockEntity(t.absolutePos(rel)) instanceof NamedGraveBlockEntity be ? be : null;
    }

    /** the named grave's text (0.13.3): an anvil name places it, wrapped onto two lines; mined, the item keeps it and places
     *  it again; renamed at an anvil, the new name wins; the window's text is cleaned (codes, control characters, 20 a
     *  line, 2 lines) and the payload refuses more; the text survives a save and load; a grave placed before 0.13.3 (no
     *  block entity) gets its plaque on first use; pistons leave it where it stands */
    @GameTest(template = "floor", timeoutTicks = 60)
    public static void aNamedGraveKeepsItsText(GameTestHelper t) {
        if (skip(t)) return;
        ServerPlayer placer = CraftedTombTests.miner(t);
        placer.moveTo(t.absoluteVec(new BlockPos(4, 1, 4).getCenter()));
        ItemStack named = new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get());
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Here lies Old Brindle the Brave"));
        BlockPos a = new BlockPos(2, 0, 2), b = new BlockPos(5, 0, 2), c = new BlockPos(8, 0, 2);
        CraftedTombTests.place(t, placer, named, a);
        NamedGraveBlockEntity be = plaque(t, a);
        t.assertTrue(be != null && be.lines().equals(List.of("Here lies Old", "Brindle the Brave")), "the anvil name, on two lines: " + (be == null ? null : be.lines()));
        t.assertTrue(placer.getUUID().equals(be.placer()), "its placer is kept");

        ItemStack mined = CraftedTombTests.mine(t, a, ColonyGraves.NAMED_GRAVE_ITEM.get());
        t.assertTrue(List.of("Here lies Old", "Brindle the Brave").equals(mined.get(DrekkiData.GRAVE_TEXT.get()))
            && mined.getHoverName().getString().equals("Here lies Old Brindle the Brave"), "mined: the item keeps the text and shows it as its name");
        CraftedTombTests.place(t, placer, mined.copy(), b);
        t.assertTrue(plaque(t, b).lines().equals(List.of("Here lies Old", "Brindle the Brave")), "placed again: the same lines");
        ItemStack renamed = mined.copy();
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Pip"));
        CraftedTombTests.place(t, placer, renamed, c);
        t.assertTrue(plaque(t, c).lines().equals(List.of("Pip")), "renamed at an anvil: the new name");

        /* the window's text, from its placer */
        t.assertTrue(GraveEdit.receive(placer, new GraveText(t.absolutePos(b), List.of("\u00a7cRed and much too long a line", "bell\u0007 \u00a7ltwo"))), "its placer may edit");
        t.assertTrue(plaque(t, b).lines().equals(List.of("Red and much too lon", "bell two")), "cleaned: " + plaque(t, b).lines());
        GraveEdit.receive(placer, new GraveText(t.absolutePos(b), List.of("", "")));
        t.assertTrue(plaque(t, b).lines().isEmpty(), "two empty lines clear it");
        GraveEdit.receive(placer, new GraveText(t.absolutePos(b), List.of("Mossy", "")));
        t.assertTrue(plaque(t, b).lines().equals(List.of("Mossy")), "an empty last line goes");
        var reg = t.getLevel().registryAccess();
        boolean refused = false;
        try { GearSizeTests.encodeForTest(GraveText.CODEC, new GraveText(BlockPos.ZERO, List.of("x".repeat(GraveText.CHARS + 1))), reg); }
        catch (RuntimeException e) { refused = true; }
        t.assertTrue(refused, "the payload refuses a line over " + GraveText.CHARS + " characters");
        refused = false;
        try { GearSizeTests.encodeForTest(GraveText.CODEC, new GraveText(BlockPos.ZERO, List.of("a", "b", "c")), reg); }
        catch (RuntimeException e) { refused = true; }
        t.assertTrue(refused, "the payload refuses a third line");
        int sync = dev.frosthaven.ranchercompanion.mail.MailWire.size((x, v) -> net.minecraft.network.codec.ByteBufCodecs.COMPOUND_TAG.encode(x, v), plaque(t, b).getUpdateTag(reg), reg);
        LOG.info("[grave test] a plaque's sync: {} B", sync);
        t.assertTrue(sync < 256, "its sync is small: " + sync);

        /* saved and loaded (a chunk save, Carry On, a Create contraption carry the same tag) */
        var tag = plaque(t, c).saveWithFullMetadata(reg);
        var back = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(t.absolutePos(c), t.getLevel().getBlockState(t.absolutePos(c)), tag, reg);
        t.assertTrue(back instanceof NamedGraveBlockEntity n && n.lines().equals(List.of("Pip")) && placer.getUUID().equals(n.placer()), "saved and loaded: text and placer");

        /* a grave from before 0.13.3: the block with no block entity saved */
        t.getLevel().removeBlockEntity(t.absolutePos(c));
        NamedGraveBlockEntity fresh = plaque(t, c);
        t.assertTrue(fresh != null && fresh.lines().isEmpty() && fresh.placer() == null, "an old grave gets an empty plaque, no placer");
        t.assertTrue(GraveEdit.receive(placer, new GraveText(t.absolutePos(c), List.of("Wisp"))) && plaque(t, c).lines().equals(List.of("Wisp")), "and takes a name (here anyone may build)");

        t.assertFalse(net.minecraft.world.level.block.piston.PistonBaseBlock.isPushable(t.getLevel().getBlockState(t.absolutePos(b)), t.getLevel(), t.absolutePos(b),
            net.minecraft.core.Direction.NORTH, true, net.minecraft.core.Direction.NORTH), "a piston leaves it in place, text and all");
        t.succeed();
    }

    /** who may change the text (0.13.3): its placer anywhere; anyone else only where they may build. In the wild any
     *  player may; in a colony (protection on) a visitor may not, an officer may; a player in adventure mode never; and a
     *  player out of reach never */
    @GameTest(template = "floor", timeoutTicks = 100)
    public static void onlyItsPlacerOrABuilderEditsANamedGrave(GameTestHelper t) {
        if (skip(t)) return;
        ServerPlayer owner = ColonyJobTests.player(t, "GraveOwner"), visitor = ColonyJobTests.player(t, "GraveVisitor"), placer = ColonyJobTests.player(t, "GravePlacer");
        for (ServerPlayer p : List.of(owner, visitor, placer)) p.moveTo(t.absoluteVec(new BlockPos(4, 1, 4).getCenter()));
        BlockPos g = new BlockPos(5, 0, 5);
        CraftedTombTests.place(t, placer, new ItemStack(ColonyGraves.NAMED_GRAVE_ITEM.get()), g);
        BlockPos at = t.absolutePos(g);
        t.assertTrue(plaque(t, g).mayEdit(visitor), "in the wild anyone may");
        Object colony = GraveTestKit.colony(t.getLevel(), t.absolutePos(new BlockPos(1, 1, 1)), owner);
        t.assertTrue(plaque(t, g).mayEdit(owner), "the colony's owner may");
        t.assertTrue(plaque(t, g).mayEdit(placer), "its placer may, a visitor in the colony now");
        t.assertFalse(plaque(t, g).mayEdit(visitor), "a visitor may not");
        t.assertFalse(GraveEdit.receive(visitor, new GraveText(at, List.of("Vandal"))), "the visitor's text is refused");
        t.assertTrue(plaque(t, g).lines().isEmpty(), "and the plaque is unchanged");
        GraveTestKit.officer(colony, visitor);
        t.assertTrue(plaque(t, g).mayEdit(visitor) && GraveEdit.receive(visitor, new GraveText(at, List.of("Brindle"))), "made an officer, the visitor may");
        owner.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        t.assertFalse(plaque(t, g).mayEdit(owner), "adventure mode: never (not its placer)");
        placer.moveTo(t.absoluteVec(new BlockPos(4, 1, 4).getCenter()).add(20, 0, 0));
        t.assertFalse(GraveEdit.receive(placer, new GraveText(at, List.of("Far"))), "out of reach: refused");
        t.assertTrue(plaque(t, g).lines().equals(List.of("Brindle")), "the text stays");
        dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit.deleteIn(t.getLevel(), t.getBounds().inflate(1));
        t.succeed();
    }
}
