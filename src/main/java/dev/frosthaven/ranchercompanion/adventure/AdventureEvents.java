package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.loot.LootRolls;
import dev.frosthaven.ranchercompanion.adventure.loot.StructureLoot;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlock;
import dev.frosthaven.ranchercompanion.block.AdventureBoardBlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The adventure's game hooks (spec, "Drekki Adventure Board"): its datapack rules, the return check, the loot map at
 *  start, the board's break rule, the commands, and the boards' refresh on every change. */
public final class AdventureEvents {
    private AdventureEvents() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, e -> e.addListener(new AdventureRules()));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> { if (e.getServer().getTickCount() % 20 == 0) Returns.tick(e.getServer()); });
        /* the structure loot map once the world is up, so the first board click does not wait for it */
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> { StructureLoot.get(e.getServer()); Danger.get(e.getServer()); });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> { StructureLoot.invalidate(); Destinations.invalidate(); LootRolls.clear(); BoardViews.OPEN.clear(); });
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, e -> {
            if (e.getState().getBlock() instanceof AdventureBoardBlock && !AdventureBoardBlock.mayBreak(e.getPlayer(), e.getLevel(), e.getPos(), e.getState())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, AdventureCommands::register);
        Adventures.onChanged = (s, owner) -> { AdventureBoardBlockEntity.refresh(s, owner); BoardViews.refresh(s, owner); };
    }
}
