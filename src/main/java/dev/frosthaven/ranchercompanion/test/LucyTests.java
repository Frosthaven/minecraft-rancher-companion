package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.MailKit.H;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailboxBlockEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.life.LifeTag;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Gear;
import dev.frosthaven.ranchercompanion.look.Lineage;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Lucy;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailLook;
import dev.frosthaven.ranchercompanion.mail.MailSyncs;
import dev.frosthaven.ranchercompanion.net.MailAct;
import dev.frosthaven.ranchercompanion.net.MailRun;
import dev.frosthaven.ranchercompanion.net.MailSync;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Benefactor's courier, Lucy (mail/Lucy), and the mail window's own courier's details (Shane, 2026-12-20). */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class LucyTests {
    private LucyTests() {}

    private static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    /** her look as a letter carries it: name, coat, stage, black diamond gear, awake rare blood, her ranks (when kept) */
    private static void isLucy(GameTestHelper t, CompoundTag look, boolean ranks, String what) {
        int bag = Arrays.asList(Gear.BAGS).indexOf("diamond_saddlebag");
        t.assertTrue(MailLook.name(look, s(t).registryAccess()).getString().equals("Lucy"), what + ": named Lucy");
        t.assertTrue(look.getInt("Stage") == 3 && look.getInt("Line") == Lineage.GLITCH, what + ": a Mature of the Glitch line");
        t.assertTrue(look.getInt("Barding") == Barding.DIAMOND.gearIndex() && look.getInt("Dye") == Lucy.BLACK && look.getInt("Dye2") == Lucy.BLACK,
            what + ": diamond barding dyed black (" + look.getInt("Barding") + ", " + Integer.toHexString(look.getInt("Dye")) + ")");
        t.assertTrue(look.getInt("Bag") == bag && look.getInt("BagDye") == Lucy.BLACK && look.getInt("BagDye2") == Lucy.BLACK, what + ": diamond saddlebags dyed black");
        t.assertTrue(look.getInt("Astral") == Astral.DEEP && look.getInt("Astral2") == Astral.AERO,
            what + ": two eyes, the left Deep and the right Aero, not the line's own astral (" + look.getInt("Astral") + ", " + look.getInt("Astral2") + ")");
        if (!ranks) { t.assertFalse(look.contains("Ranks") || look.contains("RareBlood") || look.contains("Traits") || look.contains("Horizons"), what + ": no details on a run's look"); return; }
        t.assertTrue(look.getBoolean("RareBlood"), what + ": rare blood");
        t.assertTrue(Arrays.equals(look.getIntArray("Ranks"), new int[]{Ranks.B, Ranks.S, Ranks.A, Ranks.S}), what + ": Power B, Speed S, Toughness A, Stamina S");
        t.assertTrue(MailLook.traits(look).equals(List.of("spirit_veil", "point_break", "live_wire", "lava_walker", "wings_of_hope", "open_road")),
            what + ": her six traits in order (" + MailLook.traits(look) + ")");
        t.assertTrue(MailLook.horizons(look), what + ": the Potion of Horizons' slot");
    }

    /** a Benefactor letter as 0.11.0 to 0.11.17 saved it: no courier */
    private static CompoundTag oldLetter(UUID to, ItemStack item, MinecraftServer s) {
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", UUID.randomUUID());
        t.putString("FromName", ""); t.putUUID("To", to); t.putString("ToName", "Tester"); t.putString("Text", "");
        t.putString("Lore", Mail.BENEFACTOR); t.putString("LoreLetter", Mail.WELCOME);
        ListTag items = new ListTag();
        if (!item.isEmpty()) { CompoundTag i = (CompoundTag) item.save(s.registryAccess()); i.putByte("Slot", (byte) 0); items.add(i); }
        t.put("Items", items);
        t.putBoolean("Delivered", true);
        return t;
    }

    @GameTest(template = "field", timeoutTicks = 100, batch = "mail")
    public static void oldBenefactorLettersAreDeliveredByLucy(GameTestHelper t) {
        UUID to = UUID.randomUUID();
        CompoundTag save = new CompoundTag();
        ListTag ls = new ListTag();
        ls.add(oldLetter(to, new ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.WHISTLE.get()), s(t)));
        ls.add(oldLetter(to, ItemStack.EMPTY, s(t)));
        save.put("Letters", ls);
        MailData d = MailData.load(save, s(t).registryAccess());
        t.assertTrue(d.all().size() == 2, "both old letters load");
        for (Letter l : d.all()) {
            t.assertTrue(l.courier.isEmpty(), "the save holds no courier");
            isLucy(t, Lucy.courierOf(s(t), l), true, l.hasItems() ? "an old letter with items" : "an old letter without items");
        }
        t.succeed();
    }

    /** her six traits are real ones and fill a Mature's slots with the Potion of Horizons, as a drekki that drank it holds them */
    @GameTest(template = "field", timeoutTicks = 100, batch = "mail")
    public static void lucysTraitsFillAHorizonsMature(GameTestHelper t) {
        for (String id : Lucy.TRAITS) t.assertTrue(Trait.byId(id) != null, "a real trait: " + id);
        t.assertTrue(Lucy.TRAITS.size() == Trait.cap(Lucy.STAGE, true) && Lucy.TRAITS.size() > Trait.cap(Lucy.STAGE, false), "six: a Mature's cap with the potion, one over without");
        t.assertTrue(Lucy.TRAITS.get(0).equals(Trait.SPIRIT_VEIL.id), "the bred legendary first");
        Life l = new Life();
        LifeTag.load(l, Lucy.save(s(t).registryAccess()).getCompound("Life"));
        t.assertTrue(l.horizons && l.traits.equals(Lucy.TRAITS), "her save reads back as a drekki's life: the potion had, the six traits");
        t.succeed();
    }

    @GameTest(template = "field", timeoutTicks = 100, batch = "mail")
    public static void lucysRanksKeepTheRareBloodBudget(GameTestHelper t) {
        Ranks.Coat c = Ranks.coat(Lineage.GLITCH, true);
        int[] r = Lucy.RANKS;
        t.assertTrue(Ranks.bloodAwake(Lineage.GLITCH, true), "her rare blood is awake (the star)");
        t.assertTrue(Ranks.sum(r) == c.budget() && Ranks.sCount(r) <= c.maxS(), "her points are the budget (" + Ranks.sum(r) + " of " + c.budget() + "), S within its allowance");
        for (int x : r) t.assertTrue(x <= c.top() && x >= Ranks.D, "every rank within the coat's range");
        int[] up = r.clone();
        up[Ranks.Stat.TOUGHNESS.ordinal()]++;
        t.assertTrue(Ranks.sCount(up) > c.maxS(), "Toughness one higher would be a third S: A is its highest");
        t.assertTrue(r[Ranks.Stat.POWER.ordinal()] == Ranks.B, "Power takes what is left: B");
        t.succeed();
    }

    /** the welcome to a player at their mailbox: Lucy visits it (a run, never an entity), the letter in every view shows her */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void aBenefactorLetterBringsLucysVisitAndNothingStays(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        SiteTests.hatch(t, p, h);
        net.minecraft.world.phys.AABB near = new net.minecraft.world.phys.AABB(t.absolutePos(H.offset(2, 0, -3))).inflate(16);
        int rosterBefore = Ranch.roster(s(t)).all().size();
        int drekkiBefore = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, near).size();
        List<MailRun> runs = new ArrayList<>();
        MailRun.SENT = runs::add;
        MailboxBlockEntity be;
        try {
            be = MailKit.mailbox(t, p, H.offset(2, 0, -3));  /* a drekki and now a mailbox: the welcome */
            Mail.maybeWelcome(p);
        } finally { MailRun.SENT = r -> {}; }
        List<MailRun> visits = runs.stream().filter(r -> r.kind() == MailRun.VISIT).toList();
        t.assertTrue(visits.size() == 1, "one visit at the mailbox (" + visits.size() + ")");
        isLucy(t, visits.get(0).look(), false, "the visit");
        t.assertTrue(visits.get(0).look().getInt("Hat") == Gear.NEWS_CAP, "in her job hat, as every courier");
        int drekkiAfter = t.getLevel().getEntitiesOfClass(DrekkiEntity.class, near).size();
        t.assertTrue(drekkiAfter == drekkiBefore, "the visit is only a client's display: no entity (" + drekkiBefore + " -> " + drekkiAfter + ")");
        t.assertTrue(Ranch.roster(s(t)).all().size() == rosterBefore, "no roster entry");
        Letter l = MailData.get(s(t)).quest(p.getUUID()).get(0);
        t.assertTrue(l.courier.isEmpty(), "nothing of her is kept on the letter (Letter saves a courier only when it has one)");
        MailKit.open(p, be);
        isLucy(t, courierInSync(t, p, l), true, "the window's letter with its whistle");
        MailKit.act(p, be.getBlockPos(), MailAct.TAKE, l.id, 0);
        t.assertFalse(l.hasItems(), "the whistle taken");
        isLucy(t, courierInSync(t, p, l), true, "the window's letter without items");
        MailKit.cleanUp(t, p);
        t.succeed();
    }

    private static CompoundTag courierInSync(GameTestHelper t, ServerPlayer p, Letter l) {
        MailSync v = MailSyncs.build(p);
        t.assertTrue(v != null, "the window's list builds");
        for (MailSync.Mail m : v.letters()) if (m.id().equals(l.id)) return m.courier();
        throw new net.minecraft.gametest.framework.GameTestAssertException("the letter is in the window's list");
    }

    /** the window's own courier: its owner gets its whole look (the details popup) at home and while it is away on a trip;
     *  a stranger at the same mailbox gets only what the bar draws */
    @GameTest(template = "field", timeoutTicks = 200, batch = "mail")
    public static void theHiredCouriersDetailsGoToItsOwnerOnly(GameTestHelper t) {
        BlockPos h = SiteTests.stable(t, H);
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2)), q = MailKit.player(t, H.offset(3, 0, 2));
        MailboxBlockEntity be = MailKit.mailbox(t, p, H.offset(2, 0, -3));
        MailKit.mailbox(t, q, H.offset(4, 0, -3));
        Roster.Entry c = MailKit.courier(t, p, h, be, 3);
        MailKit.open(p, be);
        MailSync mine = MailSyncs.build(p);
        t.assertTrue(mine.courierState() == MailSync.HOME && mine.courierLook().getBoolean(MailSyncs.INSPECT) && mine.courierLook().contains("Ranks"),
            "its owner, courier here: the whole look, marked for the details");
        MailKit.open(q, be);
        MailSync theirs = MailSyncs.build(q);
        t.assertTrue(theirs.courierState() == MailSync.HOME && !theirs.courierLook().getBoolean(MailSyncs.INSPECT)
            && !theirs.courierLook().contains("Ranks") && !theirs.courierLook().contains("RareBlood") && !theirs.courierLook().contains("Traits"),
            "a stranger: the courier's look without its details");
        Letter l = MailKit.send(p, be, q);
        t.assertTrue(l != null && dev.frosthaven.ranchercompanion.mail.MailCourier.away(s(t), c), "the courier left on its trip");
        MailKit.open(p, be);
        MailSync away = MailSyncs.build(p);
        t.assertTrue(away.courierState() == MailSync.AWAY && away.courierLook().getBoolean(MailSyncs.INSPECT) && away.courierLook().contains("Ranks"),
            "its owner, courier away: still the whole look");
        MailKit.cleanUp(t, p, q);
        t.succeed();
    }
}
