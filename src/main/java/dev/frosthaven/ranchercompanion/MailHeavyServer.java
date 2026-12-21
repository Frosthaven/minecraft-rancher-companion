package dev.frosthaven.ranchercompanion;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.mail.Letter;
import dev.frosthaven.ranchercompanion.mail.Mail;
import dev.frosthaven.ranchercompanion.mail.MailData;
import dev.frosthaven.ranchercompanion.mail.MailRules;
import dev.frosthaven.ranchercompanion.mail.MailSyncs;
import dev.frosthaven.ranchercompanion.mail.MailWire;
import dev.frosthaven.ranchercompanion.net.MailLetter;
import dev.frosthaven.ranchercompanion.net.MailList;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * The server's part of client/SelfTestMailHeavy (-Drancher_companion.mailheavy=true; ./gradlew runMailHeavyServer, then
 * runMailHeavyClient): the operator command /mailheavy fills the caller's mail with the heaviest letters (written books of
 * 100 pages of 1,024 random characters; shulker boxes of them in system letters), measures what the mail sends, and clears
 * it again. Every list a window gets is logged with its size ("[mailheavy] list"). A dedicated server compresses its
 * packets, as a real one does: single player hides the frame's limit. 0.13.3: the server's worst gap between two tick
 * starts since the last fill or measure is logged at each measure and clear ("[mailheavy] worst tick gap"); the
 * commands' own work is not counted.
 */
final class MailHeavyServer {
    private MailHeavyServer() {}
    static final boolean ON = Boolean.getBoolean("rancher_companion.mailheavy");
    static final UUID SENDER = UUID.nameUUIDFromBytes("rancher_companion:mailheavy".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static List<ItemStack> books;

    /** the player who joins is an operator (the test runs commands), whatever the dev game's name */
    static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !p.server.getPlayerList().isOp(p.getGameProfile())) p.server.getPlayerList().op(p.getGameProfile());
    }

    /** the last tick's start and the worst gap between two tick starts since the last reset, nanoseconds (server
     *  thread). Packet handlers (a READ) run between ticks, so a stall shows in the gap, not in a tick's own body; with
     *  nothing to do the gap is 50 ms */
    private static long tickStart, worst, worstAt;

    static void tickStart(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) {
        long now = System.nanoTime();
        if (tickStart != 0 && now - tickStart > worst) { worst = now - tickStart; worstAt = e.getServer().getTickCount(); }
        tickStart = now;
    }

    /** logs the worst tick since the last reset, then starts again after this tick (a command's own work is in it) */
    private static void worstTick(net.minecraft.server.MinecraftServer s, String when) {
        RancherCompanion.LOG.info("[mailheavy] worst tick gap {}: {} ms (tick {}; 50 is a free server)", when, String.format(java.util.Locale.ROOT, "%.1f", worst / 1e6), worstAt);
        resetWorst(s);
    }

    private static void resetWorst(net.minecraft.server.MinecraftServer s) { s.execute(() -> { worst = 0; tickStart = 0; }); }

    static void register(RegisterCommandsEvent e) {
        MailSyncs.SENT = (p, v) -> { if (v != null) log(p, v); };
        e.getDispatcher().register(Commands.literal("mailheavy").requires(s -> s.hasPermission(2))
            .then(Commands.literal("player").then(Commands.argument("n", IntegerArgumentType.integer(1, 200)).executes(c -> fill(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n"), false))))
            .then(Commands.literal("system").then(Commands.argument("n", IntegerArgumentType.integer(1, 400)).executes(c -> fill(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n"), true))))
            .then(Commands.literal("measure").executes(c -> measure(c.getSource().getPlayerOrException())))
            .then(Commands.literal("clear").executes(c -> clear(c.getSource().getPlayerOrException())))
            .then(Commands.literal("drekki").then(Commands.argument("at", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                .executes(c -> drekki(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(c, "at")))))
            .then(Commands.literal("saddle").executes(c -> saddle(c.getSource().getPlayerOrException()))));
    }

    private static String heavy(RandomSource r, int n) {
        StringBuilder b = new StringBuilder(n);
        for (int i = 0; i < n; i++) b.append((char) (0x0800 + r.nextInt(0xD7FF - 0x0800)));
        return b.toString();
    }

    private static List<ItemStack> books() {
        if (books != null) return books;
        RandomSource r = RandomSource.create(1302L);
        books = new ArrayList<>();
        for (int k = 0; k < 6; k++) {
            List<Filterable<Component>> pages = new ArrayList<>();
            for (int i = 0; i < 100; i++) pages.add(Filterable.passThrough(Component.literal(heavy(r, 1024))));
            ItemStack b = new ItemStack(Items.WRITTEN_BOOK);
            b.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Heavy " + (k + 1)), "Heavy", 0, pages, true));
            books.add(b);
        }
        return books;
    }

    private static ItemStack box(int n) {
        ItemStack s = new ItemStack(Items.SHULKER_BOX);
        List<ItemStack> in = new ArrayList<>();
        for (int i = 0; i < n; i++) in.add(books().get(i % books().size()).copy());
        s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(in));
        return s;
    }

    /** n letters to the caller: six books each from a player (Inbox cap ignored, as a test may), or a quest report of 27
     *  stacks (24 books, two boxes of 4 books, one of 27) */
    private static int fill(ServerPlayer p, int n, boolean system) {
        List<ItemStack> six = new ArrayList<>(), all = new ArrayList<>();
        for (int i = 0; i < MailRules.PLAYER_ATTACH; i++) six.add(books().get(i % books().size()));
        for (int i = 0; i < MailRules.SYSTEM_ATTACH - 3; i++) all.add(books().get(i % books().size()));
        all.add(box(4)); all.add(box(4)); all.add(box(27));
        String json = Component.Serializer.toJson(Component.literal("Heavy report"), p.server.registryAccess());
        for (int i = 0; i < n; i++) {
            if (system) Mail.report(p.server, p.getUUID(), p.getGameProfile().getName(), Mail.PARTY, "Heavy", json, all, null);
            else Mail.testLetter(p.server, SENDER, "Heavy", p.getUUID(), p.getGameProfile().getName(), "Six heavy books " + (i + 1), six, null, 0);
        }
        RancherCompanion.LOG.info("[mailheavy] filled {} {} letters for {}", n, system ? "system" : "player", p.getGameProfile().getName());
        resetWorst(p.server);
        return n;
    }

    /** the caller's list and old list as they would go now, and the letter their window reads, part by part */
    private static int measure(ServerPlayer p) {
        worstTick(p.server, "before this measure");
        var reg = p.server.registryAccess();
        MailList v = MailSyncs.list(p);
        if (v == null) { RancherCompanion.LOG.info("[mailheavy] measure: no mail window open"); return 0; }
        log(p, v);
        var old = MailSyncs.legacy(p);
        byte[] or = MailWire.bytes(dev.frosthaven.ranchercompanion.net.MailSync.CODEC::encode, old, reg);
        RancherCompanion.LOG.info("[mailheavy] old list {} letters: {} B (max {}), deflated {} B", old.letters().size(), or.length, MailWire.LEGACY_MAX, MailWire.deflated(or));
        if (p.containerMenu instanceof MailMenu m && m.reading != null) {
            Letter l = MailData.get(p.server).get(m.reading);
            if (l != null) for (MailLetter part : MailSyncs.letter(p.server, m.pos, l)) {
                byte[] raw = MailWire.bytes(MailLetter.CODEC::encode, part, reg);
                RancherCompanion.LOG.info("[mailheavy] letter part {}/{}: {} stacks, {} B, deflated {} B", part.part() + 1, part.parts(), part.stacks().size(), raw.length, MailWire.deflated(raw));
            }
        }
        return 1;
    }

    private static void log(ServerPlayer p, MailList v) {
        byte[] raw = MailWire.bytes(MailList.CODEC::encode, v, p.server.registryAccess());
        RancherCompanion.LOG.info("[mailheavy] list to {}: {} rows, {} B (max {}), deflated {} B", p.getGameProfile().getName(), v.rows().size(), raw.length, MailWire.LIST_MAX, MailWire.deflated(raw));
    }

    /** every letter to or from the caller forgotten (nothing heavy is saved) */
    private static int clear(ServerPlayer p) {
        worstTick(p.server, "before this clear");
        MailData d = MailData.get(p.server);
        int n = 0;
        for (Letter l : new ArrayList<>(d.all())) if (p.getUUID().equals(l.to) || p.getUUID().equals(l.from)) { d.forgetForTest(l); n++; }
        RancherCompanion.LOG.info("[mailheavy] cleared {} letters", n);
        return n;
    }

    /** the drekki of the last /mailheavy drekki */
    private static UUID heavyDrekki;

    /** a hatchery at this spot and a drekki of the caller out beside it (stage 2, staying), wearing the biggest bag full:
     *  62 books of 100 heavy pages and a bundle of 16 more (0.13.3, the bag's light sync) */
    private static int drekki(ServerPlayer p, net.minecraft.core.BlockPos h) {
        var l = p.serverLevel();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) l.setBlockAndUpdate(h.offset(x, -1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(h, dev.frosthaven.ranchercompanion.block.DrekkiBlocks.HATCHERY.get().defaultBlockState());
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) l.setBlockAndUpdate(h.offset(dx, 4, dz), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
        dev.frosthaven.ranchercompanion.ranch.Nest.putEgg(p, h, dev.frosthaven.ranchercompanion.item.CreativeEggItem.egg(4));
        dev.frosthaven.ranchercompanion.ranch.Nest.hatch(p, h);
        var mine = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(p.server).of(p.getUUID());
        var e = mine.get(mine.size() - 1);
        dev.frosthaven.ranchercompanion.ranch.Ranch.act(p, h, dev.frosthaven.ranchercompanion.ranch.Ranch.Action.CHECK_OUT, e.id);
        var d = dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(e.id);
        if (d == null) { RancherCompanion.LOG.info("[mailheavy] drekki: none came out"); return 0; }
        d.setLook(2, d.line(), d.diet(), d.astral(), d.horn());
        d.setStaying(true);
        d.teleportTo(h.getX() - 2.5, h.getY(), h.getZ() + 0.5);
        List<ItemStack> in = new ArrayList<>(), bundled = new ArrayList<>();
        for (int i = 0; i < 16; i++) bundled.add(books().get(i % books().size()).copy());
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(bundled));
        for (int i = 0; i < 62; i++) in.add(books().get(i % books().size()).copy());
        in.add(bundle);
        var bags = dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS;
        ItemStack bag = new ItemStack(bags.get(bags.size() - 1).get());
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(in));
        d.setAccessory(bag);
        dev.frosthaven.ranchercompanion.ranch.Ranch.touch(d);
        heavyDrekki = e.id;
        int whole = MailWire.size((b, x) -> ItemStack.OPTIONAL_STREAM_CODEC.encode(b, x), bag, p.server.registryAccess());
        RancherCompanion.LOG.info("[mailheavy] drekki {} out at {} wearing a bag of 63 stacks: {} B whole", e.id, d.blockPosition().toShortString(), whole);
        resetWorst(p.server);
        return 1;
    }

    /** that drekki grown to a saddled Mature, so the player can ride it */
    private static int saddle(ServerPlayer p) {
        var d = heavyDrekki == null ? null : dev.frosthaven.ranchercompanion.ranch.Ranch.liveOf(heavyDrekki);
        if (d == null) return 0;
        d.setLook(3, d.line(), d.diet(), d.astral(), d.horn());
        d.setSaddle(new ItemStack(Items.SADDLE));
        dev.frosthaven.ranchercompanion.ranch.Ranch.touch(d);
        worstTick(p.server, "before the saddle (the drekki screen, its bag and the roster)");
        return 1;
    }
}
