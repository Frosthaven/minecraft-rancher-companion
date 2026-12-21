package dev.frosthaven.ranchercompanion.test;

import static dev.frosthaven.ranchercompanion.test.AdventureKit.*;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.mail.HouseCourier;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailLook;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Drekki Adventurers Guild (spec, "Drekki Adventure Board": the guild): the invite once ever, its letter and courier,
 *  the Guild Invitation Certificate. */
@GameTestHolder(RancherCompanion.ID)
@PrefixGameTestTemplate(false)
public final class AdventureGuildTests {
    private AdventureGuildTests() {}

    static final BlockPos H = new BlockPos(6, 1, 6), H2 = new BlockPos(22, 1, 6), BOX = new BlockPos(3, 1, 3);
    static final int PURE = 3, PLAIN = 0;  /* coat lines: the first family's pure (tier 3) and its first tier */

    static Letter invite(GameTestHelper t, ServerPlayer p) {
        for (Letter l : MailData.get(s(t)).inbox(p.getUUID())) if (Guild.LORE.equals(l.lore)) return l;
        return null;
    }

    static int invites(GameTestHelper t, ServerPlayer p) {
        int n = 0;
        for (Letter l : MailData.get(s(t)).all()) if (p.getUUID().equals(l.to) && Guild.LORE.equals(l.lore)) n++;
        return n;
    }

    /** a Mature of this coat line at a hatchery */
    static void add(GameTestHelper t, ServerPlayer p, GlobalPos h, int line) { drekki(t, p, h, 3, line, Astral.SOLAR, List.of(), 50, false); }

    @GameTest(template = "field", batch = "adventure")
    public static void theInviteComesOnceAtFourMatureWithTwoPureCoats(GameTestHelper t) {
        ServerPlayer p = MailKit.player(t, H.offset(2, 0, 2));
        GlobalPos h = hatchery(t, p, H), h2 = hatchery(t, p, H2);
        MailKit.mailbox(t, p, BOX);
        add(t, p, h, PURE); add(t, p, h, PURE); add(t, p, h, PLAIN);
        Guild.check(p);
        t.assertTrue(invites(t, p) == 0, "three Mature: no invite");
        add(t, p, h2, PLAIN);
        Guild.check(p);
        t.assertTrue(invites(t, p) == 0, "four Mature over two hatcheries: no invite");
        drekki(t, p, h, 2, PLAIN, Astral.SOLAR, List.of(), 30, false);
        Guild.check(p);
        t.assertTrue(invites(t, p) == 0, "a young one does not count");
        ServerPlayer q = MailKit.player(t, H.offset(3, 0, 2));
        GlobalPos hq = hatchery(t, q, H.offset(0, 0, 12));
        MailKit.mailbox(t, q, BOX.offset(0, 0, 12));
        add(t, q, hq, PURE); add(t, q, hq, PLAIN); add(t, q, hq, PLAIN); add(t, q, hq, PLAIN);
        Guild.check(q);
        t.assertTrue(invites(t, q) == 0, "four Mature with one pure coat: no invite");
        add(t, p, h, PLAIN);
        Guild.check(p);
        Guild.check(p);
        t.assertTrue(invites(t, p) == 1, "four Mature, two pure, one hatchery: one invite, once: " + invites(t, p));
        Letter l = invite(t, p);
        t.assertTrue(l.items.stream().anyMatch(i -> i.is(DrekkiItems.GUILD_CERTIFICATE.get())), "the certificate is enclosed");
        t.assertTrue(l.text.contains("lore.dag.invite") && l.text.contains("lore.dag.sign") && l.text.contains("lore.dag.guild"), "the letter and its two signature lines");
        isManjo(t, HouseCourier.courierOf(s(t), l));
        cleanUp(t, p, q);
        t.succeed();
    }

    /** Manj'o's look as the letter carries it */
    static void isManjo(GameTestHelper t, CompoundTag look) {
        t.assertTrue(MailLook.name(look, s(t).registryAccess()).getString().equals("Manj'o"), "named Manj'o");
        t.assertTrue(look.getInt("Stage") == 3 && look.getInt("Line") == Guild.COURIER_LINE, "a Mature of the pure Clay line");
        t.assertTrue(look.getInt("Astral") == Astral.SOLAR && look.getInt("Astral2") == Astral.SOLAR, "Solar, both eyes");
        t.assertTrue(look.getInt("Barding") == Barding.LEATHER.gearIndex(), "leather barding");
        t.assertTrue(Arrays.equals(look.getIntArray("Ranks"), Guild.COURIER_RANKS) && MailLook.traits(look).equals(Guild.COURIER_TRAITS), "his ranks and traits");
    }

    @GameTest(template = "field", batch = "adventure")
    public static void theCertificateMakesAMemberOnceAndLasts(GameTestHelper t) {
        ServerPlayer p = MailKit.plain(t, "cert", H.offset(2, 0, 2));  /* survival: a creative player keeps what it uses */
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DrekkiItems.GUILD_CERTIFICATE.get()));
        p.getMainHandItem().use(t.getLevel(), p, InteractionHand.MAIN_HAND);
        t.assertTrue(Guild.member(s(t), p.getUUID()) && p.getMainHandItem().isEmpty(), "a member; the certificate is spent");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DrekkiItems.GUILD_CERTIFICATE.get()));
        p.getMainHandItem().use(t.getLevel(), p, InteractionHand.MAIN_HAND);
        t.assertTrue(p.getMainHandItem().is(DrekkiItems.GUILD_CERTIFICATE.get()), "a member keeps a second one");
        AdventureData back = AdventureData.load(AdventureData.get(s(t)).save(new CompoundTag(), s(t).registryAccess()), s(t).registryAccess());
        t.assertTrue(back.member(p.getUUID()), "membership is the world's, not the player's: it outlasts a death, a relog and a restart");
        cleanUp(t, p);
        t.succeed();
    }
}
