package dev.frosthaven.ranchercompanion.test;

import dev.frosthaven.ranchercompanion.adventure.AdventureData;
import dev.frosthaven.ranchercompanion.adventure.AdventureRules;
import dev.frosthaven.ranchercompanion.adventure.Adventures;
import dev.frosthaven.ranchercompanion.adventure.Guild;
import dev.frosthaven.ranchercompanion.adventure.Hazard;
import dev.frosthaven.ranchercompanion.adventure.Route;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.block.DrekkiBlocks;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.Barding;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.life.Ranks;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.ranch.Hatcheries;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** The adventure GameTests' setup: drekki records at a hatchery, a board placed as the game places it, hand-built quests. */
final class AdventureKit {
    private AdventureKit() {}

    static MinecraftServer s(GameTestHelper t) { return t.getLevel().getServer(); }

    /** a hatchery on the field, known to the server as the player's (Hatcheries), returned as a place */
    static GlobalPos hatchery(GameTestHelper t, ServerPlayer p, BlockPos rel) {
        BlockPos abs = SiteTests.stable(t, rel);
        BlockState st = t.getLevel().getBlockState(abs);
        st.getBlock().setPlacedBy(t.getLevel(), abs, st, p, new ItemStack(DrekkiBlocks.HATCHERY.get()));
        GlobalPos at = Roster.at(t.getLevel(), abs);
        Hatcheries.get(s(t)).note((dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity) t.getLevel().getBlockEntity(abs));
        return at;
    }

    /** a drekki record living at a hatchery: stage, coat line, both eyes' astral, traits, health; optional iron barding */
    static Roster.Entry drekki(GameTestHelper t, ServerPlayer p, GlobalPos home, int stage, int line, int astral, List<String> traits, float health, boolean barding) {
        CompoundTag save = new CompoundTag();
        save.putInt("Stage", stage); save.putInt("Line", line); save.putInt("Astral", astral); save.putFloat("Health", health);
        CompoundTag life = new CompoundTag();
        life.putIntArray("ranks", Ranks.average());
        ListTag tl = new ListTag(); for (String id : traits) tl.add(StringTag.valueOf(id)); life.put("traits", tl);
        save.put("Life", life);
        save.putString("CustomName", Component.Serializer.toJson(Component.literal("D" + Integer.toHexString(new java.util.Random().nextInt(0xffff))), s(t).registryAccess()));
        if (barding) {
            ItemStack b = new ItemStack(DrekkiItems.BARDING.get(Barding.IRON).get());
            save.put("BardingItem", b.save(s(t).registryAccess()));
            save.putInt("Barding", Barding.IRON.gearIndex());
        }
        return Ranch.roster(s(t)).add(UUID.randomUUID(), p.getUUID(), save, Roster.Where.HOME, home);
    }

    static Roster.Entry mature(GameTestHelper t, ServerPlayer p, GlobalPos home) { return drekki(t, p, home, 3, 0, Astral.SOLAR, List.of(), 50, false); }

    /** a board placed by the player (master at rel, facing south), linked to the hatchery */
    static AdventureBoardBlockEntity board(GameTestHelper t, ServerPlayer p, BlockPos rel, GlobalPos link) {
        BlockState st = DrekkiBlocks.ADVENTURE_BOARD.get().defaultBlockState().setValue(AdventureBoardBlock.FACING, Direction.SOUTH);
        t.setBlock(rel, st);
        BlockPos abs = t.absolutePos(rel);
        st.getBlock().setPlacedBy(t.getLevel(), abs, t.getLevel().getBlockState(abs), p, new ItemStack(DrekkiBlocks.ADVENTURE_BOARD.get()));
        AdventureBoardBlockEntity be = (AdventureBoardBlockEntity) t.getLevel().getBlockEntity(abs);
        be.claim(p.getUUID());  /* a fake player's placement (the FTB and colony suites' players) claims nothing */
        be.setLink(link);
        return be;
    }

    static Route.Node node(Route.NodeType type, Hazard... hz) { return new Route.Node(type, "minecraft:plains", Route.SURFACE, List.of(hz)); }

    /** a quest to a desert pyramid (its chest tables come from the code list) with these nodes, ticks long */
    static Route.Quest quest(int slot, int tier, long ticks, Route.Node... nodes) {
        return new Route.Quest(slot, "minecraft:overworld", "minecraft:desert_pyramid", "minecraft:desert", tier, List.of(nodes), ticks);
    }

    /** a party sent by the player now (the send's checks skipped: the tests of those call Adventures.send) */
    static AdventureData.Party start(GameTestHelper t, ServerPlayer p, GlobalPos h, Route.Quest q, Roster.Entry... members) {
        return Adventures.start(s(t), AdventureData.get(s(t)).book(p.getUUID(), h), q, List.of(members), p.getUUID(), p.getGameProfile().getName());
    }

    /** the letters in a player's Inbox from a party */
    static List<Letter> reports(GameTestHelper t, ServerPlayer p) {
        List<Letter> out = new ArrayList<>();
        for (Letter l : MailData.get(s(t)).inbox(p.getUUID())) if (dev.frosthaven.ranchercompanion.mail.Mail.PARTY.equals(l.lore)) out.add(l);
        return out;
    }

    /** every adventure, drekki and guild state of these players gone */
    static void cleanUp(GameTestHelper t, ServerPlayer... ps) {
        AdventureData d = AdventureData.get(s(t));
        Roster r = Ranch.roster(s(t));
        for (ServerPlayer p : ps) {
            for (AdventureData.Book b : new ArrayList<>(d.of(p.getUUID()))) b.parties.clear();
            for (Roster.Entry e : r.of(p.getUUID())) { DrekkiEntity live = Ranch.liveOf(e.id); if (live != null) live.discard(); r.remove(e.id); }
            Guild.setMember(s(t), p.getUUID(), false);
            for (Letter l : MailData.get(s(t)).inbox(p.getUUID())) l.inboxGone = true;
        }
        AdventureRules.setForTest(List.of());
    }
}
