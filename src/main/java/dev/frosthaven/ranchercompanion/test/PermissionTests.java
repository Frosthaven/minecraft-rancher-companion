package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.BREED;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.HANDLE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.MANAGE;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.item.CreativeEggItem;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.net.GrantEdit;
import dev.frosthaven.ranchercompanion.net.HatcheryEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Hatchery permissions (spec, Permissions, trough links and the Drekki Stable: Part 1): what each scope covers and a
 * save of the grants; the theft rule (a player granted everything never checks out, calls back or releases, nor edits
 * the permissions); each action group on and off through the real actions; and where each scope lets a grant act.
 */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class PermissionTests {
    private PermissionTests() {}

    private static final BlockPos A = new BlockPos(6, 1, 6), B = new BlockPos(22, 1, 6);

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper t) {
        ServerPlayer p = t.makeMockServerPlayerInLevel();
        p.moveTo(t.absoluteVec(A.offset(2, 0, 2).getCenter()));
        return p;
    }

    private static GlobalPos at(GameTestHelper t, BlockPos abs) { return GlobalPos.of(t.getLevel().dimension(), abs); }

    /** the owner gives this player a scope and groups, as the window does */
    private static void grant(GameTestHelper t, ServerPlayer owner, ServerPlayer guest, int scope, GlobalPos here, int bits) {
        Grants g = Grants.get(t.getLevel().getServer());
        g.add(owner.getUUID(), guest.getUUID(), "guest", here);
        g.scope(owner.getUUID(), guest.getUUID(), scope, here);
        g.groups(owner.getUUID(), guest.getUUID(), bits);
    }

    private static HatcheryBlockEntity be(GameTestHelper t, BlockPos abs) { return (HatcheryBlockEntity) t.getLevel().getBlockEntity(abs); }

    /** the guest with the hatchery's screen open (the picker's and the window's actions need it) */
    private static void screen(ServerPlayer p, BlockPos abs) { p.containerMenu = new HatcheryMenu(1, p.getInventory(), abs, null); }

    @GameTest(template = "field")
    public static void scopesCoverTheirPlacesAndGrantsSurviveASave(GameTestHelper t) {
        MinecraftServer s = t.getLevel().getServer();
        UUID owner = UUID.randomUUID(), guest = UUID.randomUUID();
        GlobalPos a = at(t, t.absolutePos(A)), b = at(t, t.absolutePos(B));
        Grants g = Grants.get(s);
        t.assertTrue(Access.may(s, owner, owner, null, BREED) && Access.may(s, owner, owner, a, MANAGE), "its owner may do all, anywhere");
        t.assertFalse(Access.may(s, guest, owner, a, CARE), "no grant: nothing");
        g.add(owner, guest, "Sam", a);
        t.assertFalse(Access.may(s, guest, owner, a, CARE), "added with nothing ticked: nothing");
        g.groups(owner, guest, CARE.bit | MANAGE.bit);
        t.assertTrue(Access.may(s, guest, owner, a, CARE) && Access.may(s, guest, owner, a, MANAGE) && !Access.may(s, guest, owner, a, HANDLE)
            && !Access.may(s, guest, owner, b, CARE) && !Access.may(s, guest, owner, null, CARE), "This hatchery: the ticked groups at that hatchery only");
        g.scope(owner, guest, Grant.ALL, a);
        t.assertTrue(Access.may(s, guest, owner, a, CARE) && Access.may(s, guest, owner, b, MANAGE) && !Access.may(s, guest, owner, null, CARE),
            "All my hatcheries: every hatchery, not No hatchery");
        g.scope(owner, guest, Grant.NONE, a);
        t.assertTrue(!Access.may(s, guest, owner, a, CARE) && Access.may(s, guest, owner, null, MANAGE), "No hatchery: only the drekki with no home");
        t.assertFalse(Access.may(s, owner, guest, null, CARE), "a grant works one way");
        g.scope(owner, guest, Grant.THIS, b);
        Grant back = Grants.load(g.save(new CompoundTag(), t.getLevel().registryAccess()), t.getLevel().registryAccess()).of(owner, guest);
        t.assertTrue(back != null && back.scope == Grant.THIS && b.equals(back.hatchery) && back.groups == (CARE.bit | MANAGE.bit) && back.name.equals("Sam"),
            "a grant survives a save and load");
        g.groups(owner, guest, 0);
        t.assertTrue(g.prune(owner) && g.of(owner, guest) == null, "a player with nothing ticked leaves the list");
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 200)
    public static void theFourGroupsNeverMoveADrekkiOut(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry home = SiteTests.hatch(t, p, a), out = SiteTests.hatch(t, p, a);
        Ranch.act(p, a, Ranch.Action.CHECK_OUT, out.id);
        t.assertTrue(out.where == Roster.Where.OUT, "setup: one out with its owner");
        int four = CARE.bit | HANDLE.bit | MANAGE.bit | BREED.bit;  /* everything but Take out and Owner rights (KeepTests has those) */
        grant(t, p, q, Grant.ALL, at(t, a), four);
        Ranch.act(q, a, Ranch.Action.CHECK_OUT, home.id);
        Ranch.act(q, a, Ranch.Action.RELEASE, home.id);
        Ranch.act(q, a, Ranch.Action.CHECK_IN, out.id);  /* calling the owner's checked-out drekki back: owner only */
        DrekkiEntity live = Ranch.liveOf(out.id), atHome = Ranch.liveOf(home.id);
        t.assertTrue(live != null && atHome != null, "setup: both live");
        t.assertFalse(dev.frosthaven.ranchercompanion.ranch.Checkout.returnHome(q, live), "Return home (a call back) needs Take out");
        new DrekkiMenu(2, q.getInventory(), atHome).clickMenuButton(q, DrekkiMenu.CHECK_OUT);
        new DrekkiMenu(3, q.getInventory(), live).clickMenuButton(q, DrekkiMenu.RECALL);
        t.assertTrue(home.livesAt(at(t, a)) && out.where == Roster.Where.OUT, "the drekki screen's Check out and Return home need Take out");
        screen(q, a);
        Sites.edit(q, new HatcheryEdit(a, HatcheryEdit.TRANSFER, null, out.id, ""));
        t.assertTrue(r.get(home.id) != null && home.livesAt(at(t, a)), "still at its hatchery, never checked out or released");
        t.assertTrue(out.where == Roster.Where.OUT && r.out(p.getUUID()) == out && r.out(q.getUUID()) == null, "the one out stays with its owner");
        /* the guest's edits from the owner's hatchery screen: no change to either list */
        GrantEdits.apply(q, new GrantEdit(a, GrantEdit.GROUPS, q.getUUID(), "", 0));
        GrantEdits.apply(q, new GrantEdit(a, GrantEdit.SCOPE, q.getUUID(), "", Grant.NONE));
        GrantEdits.apply(q, new GrantEdit(a, GrantEdit.ADD, null, p.getGameProfile().getName(), 0));
        Grant still = Grants.get(t.getLevel().getServer()).of(p.getUUID(), q.getUUID());
        t.assertTrue(still.groups == four && still.scope == Grant.ALL && Grants.get(t.getLevel().getServer()).given(q.getUUID()).isEmpty(),
            "only the owner edits permissions");
        /* controls: the same calls work for the owner, so the refusals above are the owner-only rule */
        screen(p, a);
        Sites.edit(p, new HatcheryEdit(a, HatcheryEdit.TRANSFER, null, out.id, ""));
        t.assertTrue(out.livesAt(at(t, a)), "control: the owner's own Transfer here brings the one out home");
        GrantEdits.apply(p, new GrantEdit(a, GrantEdit.GROUPS, q.getUUID(), "", 0));
        t.assertTrue(Grants.get(t.getLevel().getServer()).of(p.getUUID(), q.getUUID()).groups == 0, "control: the owner's edit applies");
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    /** a hatched drekki as a Mature (to pair) */
    private static Roster.Entry mature(GameTestHelper t, ServerPlayer p, BlockPos h, int line) {
        Roster.Entry e = SiteTests.hatch(t, p, h);
        DrekkiEntity d = Ranch.liveOf(e.id);
        d.setLook(3, line, 1, Astral.SOLAR, 1);
        d.applyStageHealth(true);
        Ranch.touch(d);
        return e;
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void eachGroupAllowsOnlyItsOwnActions(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        Roster.Entry x = mature(t, p, a, 9), y = mature(t, p, a, 10), pup = SiteTests.hatch(t, p, a);
        GlobalPos here = at(t, a);
        screen(q, a);
        grant(t, p, q, Grant.THIS, here, 0);
        DrekkiEntity dp = Ranch.liveOf(pup.id);
        q.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);  /* so a meal from the hand is used up */
        for (boolean on : new boolean[]{false, true}) {
            String state = on ? " (granted)" : " (not granted)";
            /* Care: hand feeding */
            Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), on ? CARE.bit : 0);
            dp.life.food = 0;
            dp.syncLife();  /* the synced bar the hand-feed check reads */
            q.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CARROT, 4));
            dp.interact(q, InteractionHand.MAIN_HAND);
            t.assertTrue((dp.life.food > 0) == on && (q.getMainHandItem().getCount() == 3) == on, "Care feeds by hand, one carrot used" + state);
            /* Handle: renaming */
            Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), on ? HANDLE.bit : 0);
            Sites.edit(q, new HatcheryEdit(a, HatcheryEdit.NAME_DREKKI, null, x.id, on ? "Biscuit" : "Nope"));
            t.assertTrue(Ranch.label(x.save).getString().equals("Biscuit") == on && !Ranch.label(x.save).getString().equals("Nope"), "Handle renames" + state);
            /* Manage: an egg into the nest, then its hatch (for the owner: the theft rule) */
            Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), on ? MANAGE.bit : 0);
            int before = r.of(p.getUUID()).size();
            dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(q, a, CreativeEggItem.egg(4));
            t.assertTrue(be(t, a).hasEgg() == on, "Manage puts an egg in the nest" + state);
            dev.frosthaven.ranchercompanion.ranch.Nest.hatch(q, a);
            t.assertTrue(r.of(p.getUUID()).size() == before + (on ? 1 : 0) && r.of(q.getUUID()).isEmpty(), "Manage hatches it, for the hatchery's owner" + state);
            /* Breed: a pair */
            Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), on ? BREED.bit : 0);
            Ranch.act(q, a, Ranch.Action.PAIR, x.id, y.id);
            t.assertTrue(be(t, a).breeding() == on, "Breed starts a pair" + state);
            Ranch.act(q, a, Ranch.Action.CANCEL_PAIR, null);
            t.assertFalse(be(t, a).breeding(), "Breed cancels it again" + state);
        }
        SiteTests.cleanUp(t, p);
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 300)
    public static void aScopeDecidesWhereAGrantActs(GameTestHelper t) {
        BlockPos a = SiteTests.stable(t, A), b = SiteTests.stable(t, B);
        ServerPlayer p = player(t), q = player(t);
        Roster r = Ranch.roster(t.getLevel().getServer());
        SiteTests.hatch(t, p, a);
        Roster.Entry atB = SiteTests.hatch(t, p, b), homeless = SiteTests.hatch(t, p, b);
        DrekkiEntity d = Ranch.liveOf(homeless.id);
        if (d != null) d.discard();
        r.move(homeless, Roster.Where.NONE, null);
        screen(q, a);
        grant(t, p, q, Grant.THIS, at(t, a), MANAGE.bit);
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(q, a, CreativeEggItem.egg(2));
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(q, b, CreativeEggItem.egg(2));
        t.assertTrue(be(t, a).hasEgg() && !be(t, b).hasEgg(), "This hatchery: Manage at that hatchery only");
        Sites.edit(q, new HatcheryEdit(a, HatcheryEdit.TRANSFER, null, homeless.id, ""));
        t.assertTrue(homeless.where == Roster.Where.NONE, "This hatchery does not cover No hatchery's drekki");
        grant(t, p, q, Grant.NONE, at(t, a), MANAGE.bit);
        Sites.edit(q, new HatcheryEdit(a, HatcheryEdit.TRANSFER, null, homeless.id, ""));
        t.assertTrue(homeless.livesAt(at(t, a)), "No hatchery, Manage: its drekki come in to a hatchery of the owner's");
        Sites.edit(q, new HatcheryEdit(a, HatcheryEdit.TRANSFER, null, atB.id, ""));
        t.assertTrue(atB.livesAt(at(t, b)), "No hatchery does not cover a drekki at a hatchery");
        grant(t, p, q, Grant.ALL, at(t, a), MANAGE.bit);
        Sites.edit(q, new HatcheryEdit(a, HatcheryEdit.TRANSFER, null, atB.id, ""));
        t.assertTrue(atB.livesAt(at(t, a)), "All my hatcheries, Manage: a transfer between the owner's hatcheries");
        be(t, a).takeEgg();
        SiteTests.cleanUp(t, p);
        t.succeed();
    }
}
