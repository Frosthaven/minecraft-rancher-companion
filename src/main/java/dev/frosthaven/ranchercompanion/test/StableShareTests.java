package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.ranch.Access.Group.CARE;
import static dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT;

import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.block.HatcheryMenu;
import dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyTestKit;
import dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableTestKit;
import dev.frosthaven.ranchercompanion.net.GrantEdit;
import dev.frosthaven.ranchercompanion.ranch.Access;
import dev.frosthaven.ranchercompanion.ranch.Grant;
import dev.frosthaven.ranchercompanion.ranch.GrantEdits;
import dev.frosthaven.ranchercompanion.ranch.Grants;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Sites;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A shared Drekki Stable (spec, Owner decides how far access goes, rules 5 and 6): every member has their own list for
 * their own drekki there (This hatchery = the stable), the stable owner edits the colony tiers for their own drekki,
 * and two partners who grant each other all six groups both work both sets of drekki, with a pair still one owner's.
 */
@GameTestHolder("rancher_colonies")
@PrefixGameTestTemplate(false)
public final class StableShareTests {
    private StableShareTests() {}

    @GameTest(template = "field", timeoutTicks = 300, batch = "stable_share")
    public static void twoPartnersShareAStable(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "ShareChief"), q = StableTests.player(t, "SharePartner"), f = StableTests.player(t, "ShareFriend");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b);
            GlobalPos here = StableTests.at(t, h);
            var ic = (com.minecolonies.api.colony.IColony) c;
            ColonyTestKit.rank(ic, q, "officer");  /* the first tier's Manage of the hatchery: the partner hatches there */
            ColonyTestKit.rank(ic, f, "friend");
            p.moveTo(h.getX() + 0.5, h.getY(), h.getZ() + 3.5);
            t.assertTrue(h.equals(ColonyTestKit.stablePerms(p, t.absolutePos(new BlockPos(20, 1, 20)))), "the Stable tab's Permissions button goes to the stable's hatchery");
            Roster.Entry ep = SiteTests.hatch(t, p, h), eq = SiteTests.hatch(t, q, h);
            t.assertTrue(eq.owner.equals(q.getUUID()) && eq.livesAt(here), "setup: the partner's own drekki lives at the stable");
            t.assertTrue(Access.may(p, eq, CARE) && !Access.may(p, eq, TAKE_OUT), "another member's drekki: the tier's Care only, until its owner grants");
            /* the partner's own list, edited from the stable's screen (a member, not the stable's owner) */
            Grants.get(t.getLevel().getServer()).add(q.getUUID(), p.getUUID(), "chief", here);
            q.containerMenu = new HatcheryMenu(1, q.getInventory(), h, null);
            GrantEdits.apply(q, new GrantEdit(h, GrantEdit.GROUPS, p.getUUID(), "", Access.Group.ALL_BITS));
            Grant g = Grants.get(t.getLevel().getServer()).of(q.getUUID(), p.getUUID());
            t.assertTrue(g != null && g.scope == Grant.THIS && here.equals(g.hatchery) && g.groups == Access.Group.ALL_BITS, "a member edits their own list: This hatchery is the stable");
            GrantEdits.apply(q, new GrantEdit(h, GrantEdit.TIER, null, "", 1 << 8 | Access.Group.ALL_BITS));
            t.assertFalse(Access.may(f, ep, TAKE_OUT), "a member's tier edit is ignored");
            Grants.get(t.getLevel().getServer()).add(p.getUUID(), q.getUUID(), "partner", here);
            Grants.get(t.getLevel().getServer()).groups(p.getUUID(), q.getUUID(), Access.Group.ALL_BITS);
            /* both sets of drekki, both ways */
            Ranch.act(p, h, Ranch.Action.CHECK_OUT, eq.id);
            Ranch.act(q, h, Ranch.Action.CHECK_OUT, ep.id);
            t.assertTrue(p.getUUID().equals(eq.holder) && q.getUUID().equals(ep.holder), "each takes out the other's drekki");
            var rows = Sites.view(p, (HatcheryBlockEntity) t.getLevel().getBlockEntity(h)).rows();
            t.assertTrue(rows.stream().anyMatch(r -> r.id().equals(eq.id) && !r.mine()), "the stable's roster lists the partner's drekki to the chief");
            t.assertTrue(Ranch.roster(p.server).out(p.getUUID()) == eq && Ranch.roster(p.server).out(q.getUUID()) == ep, "each is out with its holder (the roster's index by player)");
            Ranch.act(p, h, Ranch.Action.CHECK_IN, null);
            Ranch.act(q, h, Ranch.Action.CHECK_IN, null);
            t.assertTrue(eq.livesAt(here) && ep.livesAt(here), "each checks the other's back in at the stable");
            Ranch.act(p, h, Ranch.Action.PAIR, ep.id, eq.id);
            t.assertFalse(((HatcheryBlockEntity) t.getLevel().getBlockEntity(h)).breeding(), "a pair of two owners' drekki is refused");
            /* the stable owner's tier editor: Friends get Take out on the chief's own drekki */
            p.containerMenu = new HatcheryMenu(2, p.getInventory(), h, null);
            GrantEdits.apply(p, new GrantEdit(h, GrantEdit.TIER, null, "", 1 << 8 | (CARE.bit | TAKE_OUT.bit)));
            t.assertTrue(Access.may(f, ep, TAKE_OUT) && !Access.may(f, eq, TAKE_OUT), "the chief's tier edit covers the chief's drekki, not the partner's");
            SiteTests.cleanUp(t, p);
            SiteTests.cleanUp(t, q);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }

    /** review 3b, finding 8: the Stable tab's Permissions button from beyond the hatchery screen's reach says so (no
     *  window that shuts at once); a hatchery in a stable that has no owner yet (the builder placed it before the stable
     *  settled) is not claimed by a player's click */
    @GameTest(template = "field", timeoutTicks = 300, batch = "stable_share")
    public static void farPermissionsAndAnUnsettledHatchery(GameTestHelper t) {
        if (ColonyJobTests.skip(t)) return;
        ServerPlayer p = StableTests.player(t, "FarChief"), f = StableTests.player(t, "FarFriend");
        Object c = StableTests.colony(t, p);
        try {
            Object b = StableTests.handStable(t, c, 1);
            BlockPos h = StableTestKit.hatchery(b), hut = t.absolutePos(new BlockPos(20, 1, 20));
            double dx = hut.getX() - h.getX(), dz = hut.getZ() - h.getZ(), d = Math.max(1, Math.sqrt(dx * dx + dz * dz)), k = 9.5 / d;
            p.moveTo(h.getX() + 0.5 + dx * k, h.getY(), h.getZ() + 0.5 + dz * k);
            t.assertTrue(p.distanceToSqr(hut.getCenter()) < 144 && !p.blockPosition().closerThan(h, 8), "setup: near the hut, beyond 8 of the hatchery");
            t.assertTrue(ColonyTestKit.stablePerms(p, hut) == null, "too far: refused with a reason, no screen");
            p.moveTo(h.getX() + 0.5, h.getY(), h.getZ() + 3.5);
            t.assertTrue(h.equals(ColonyTestKit.stablePerms(p, hut)), "near: it goes to the stable's hatchery");
            HatcheryBlockEntity be = (HatcheryBlockEntity) t.getLevel().getBlockEntity(h);
            be.claim(null);  /* as the builder left it before the stable settled */
            f.moveTo(h.getX() + 0.5, h.getY(), h.getZ() + 3.5);
            Ranch.openHatchery(f, h);
            t.assertTrue(be.owner() == null, "a player's click does not claim the stable's unowned hatchery");
            SiteTests.cleanUp(t, p);
            t.succeed();
        } finally { ColonyTestKit.delete((com.minecolonies.api.colony.IColony) c); }
    }
}
