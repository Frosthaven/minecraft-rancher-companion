package dev.frosthaven.ranchercompanion.adventure;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Operators' adventure commands (permission level 2), under {@code /drekki adventure}:
 * {@code fastforward <player> <seconds>} moves every party of that owner on; {@code force <board pos> <structure or biome> <tier>}
 * puts a quest on a board's list (tier 0: the place's own); {@code lootmap [structure]} prints the structure loot map;
 * {@code danger} prints each destination's danger parts and tier. And {@code /drekki guild}
 * {@code grant|revoke|certificate <player>}: membership and a Guild Invitation Certificate.
 */
public final class AdventureCommands {
    private AdventureCommands() {}

    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("drekki")
            .then(Commands.literal("adventure").requires(s -> s.hasPermission(2))
                .then(Commands.literal("fastforward").then(Commands.argument("player", EntityArgument.player())
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(1)).executes(ctx -> {
                        ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                        int n = Returns.fastForward(ctx.getSource().getServer(), p.getUUID(), IntegerArgumentType.getInteger(ctx, "seconds") * 20L);
                        ctx.getSource().sendSuccess(() -> Component.literal(n + " parties moved on"), true);
                        return n;
                    }))))
                .then(Commands.literal("force").then(Commands.argument("board", BlockPosArgument.blockPos())
                    .then(Commands.argument("target", StringArgumentType.string()).then(Commands.argument("tier", IntegerArgumentType.integer(0, 3)).executes(ctx -> {
                        var level = ctx.getSource().getLevel();
                        var pos = BlockPosArgument.getLoadedBlockPos(ctx, "board");
                        AdventureBoardBlockEntity be = AdventureBoardBlock.entity(level, pos, level.getBlockState(pos));
                        if (be == null || be.link() == null) { ctx.getSource().sendFailure(Component.literal("No linked board there")); return 0; }
                        Route.Quest q = force(ctx.getSource(), be, StringArgumentType.getString(ctx, "target"), IntegerArgumentType.getInteger(ctx, "tier"));
                        if (q == null) { ctx.getSource().sendFailure(Component.literal("That place is not a destination of this dimension")); return 0; }
                        ctx.getSource().sendSuccess(() -> Component.literal("Quest " + q.slot() + " added: " + q.nodes().size() + " nodes"), true);
                        return 1;
                    })))))
                .then(Commands.literal("lootmap").executes(ctx -> lootmap(ctx.getSource(), null))
                    .then(Commands.argument("structure", StringArgumentType.string()).executes(ctx -> lootmap(ctx.getSource(), StringArgumentType.getString(ctx, "structure")))))
                .then(Commands.literal("danger").executes(ctx -> danger(ctx.getSource()))))
            .then(Commands.literal("guild").requires(s -> s.hasPermission(2))
                .then(Commands.literal("grant").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> member(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), true))))
                .then(Commands.literal("revoke").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> member(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), false))))
                .then(Commands.literal("certificate").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                    p.getInventory().placeItemBackInInventory(new ItemStack(DrekkiItems.GUILD_CERTIFICATE.get()));
                    ctx.getSource().sendSuccess(() -> Component.literal("Gave a Guild Invitation Certificate to " + p.getGameProfile().getName()), true);
                    return 1;
                })))));
    }

    /** a forced quest on a board's book (slots from QuestGen.FORCED up; one entry per route); returns its first route */
    public static Route.Quest force(CommandSourceStack src, AdventureBoardBlockEntity be, String target, int tier) {
        var s = src.getServer();
        AdventureData.Book book = AdventureData.get(s).book(be.owner(), be.link());
        int slot = QuestGen.FORCED;
        for (Route.Quest f : book.forced) slot = Math.max(slot, f.slot() + 1);
        java.util.List<Route.Quest> routes = QuestGen.forced(s, be.link(), target, tier, slot, s.overworld().getRandom().nextLong());
        if (routes == null) return null;
        Route.Quest q = routes.get(0);
        book.forced.addAll(routes);
        AdventureData.get(s).setDirty();
        Adventures.onChanged.accept(s, be.owner());
        return q;
    }

    static int member(CommandSourceStack src, ServerPlayer p, boolean on) {
        Guild.setMember(src.getServer(), p.getUUID(), on);
        src.sendSuccess(() -> Component.literal(p.getGameProfile().getName() + (on ? " is a member of the guild" : " is no longer a member of the guild")), true);
        return 1;
    }

    static int lootmap(CommandSourceStack src, String only) {
        var map = StructureLoot.get(src.getServer());
        int n = 0;
        for (StructureLoot.Found f : map.values()) {
            if (only != null && !f.structure().toString().equals(only) && !f.structure().getPath().equals(only)) continue;
            String line = f.structure() + " [" + f.source().name().toLowerCase(java.util.Locale.ROOT) + (f.source() == StructureLoot.Source.TABLE_NAME ? ", weak" : "")
                + "] " + f.tables().size() + " tables" + (only != null ? ": " + f.tables() : "") + (f.excluded().isEmpty() ? "" : ", excluded: " + f.excluded());
            src.sendSuccess(() -> Component.literal(line), false);
            n++;
        }
        if (only == null) {
            var counts = new java.util.EnumMap<StructureLoot.Source, Integer>(StructureLoot.Source.class);
            for (StructureLoot.Found f : map.values()) counts.merge(f.source(), 1, Integer::sum);
            src.sendSuccess(() -> Component.literal(map.size() + " structures: " + counts), false);
        }
        return n;
    }

    static int danger(CommandSourceStack src) {
        Danger.Table t = Danger.get(src.getServer());
        src.sendSuccess(() -> Component.literal(String.format("thresholds: tier 2 from %.3f, tier 3 from %.3f", t.t2(), t.t3())), false);
        for (String line : Danger.lines(t)) src.sendSuccess(() -> Component.literal(line), false);
        return t.structures().size();
    }
}
