package dev.frosthaven.ranchercompanion.client;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.item.client.BardingColors;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client wiring: the renderer, per-tick particles and the showcase camera driver. Only loaded on the client. */
public final class RancherCompanionClient {
    private RancherCompanionClient() {}

    public static void init(IEventBus modBus) {
        /* a ridden Mature reads its rider's jump and sprint keys (entity.Riding) */
        dev.frosthaven.ranchercompanion.entity.Riding.keys = new dev.frosthaven.ranchercompanion.entity.Riding.Keys() {
            @Override public boolean jump() { return net.minecraft.client.Minecraft.getInstance().options.keyJump.isDown(); }
            @Override public boolean sprint() { return net.minecraft.client.Minecraft.getInstance().options.keySprint.isDown(); }
        };
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(RancherCompanion.DREKKI.get(), DrekkiRenderer::new));
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(RancherCompanion.GUARDIAN.get(), DrekkiRenderer::new));
        /* the ball is its particles (ElementalBall.tick) */
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(RancherCompanion.ELEMENTAL_BALL.get(), net.minecraft.client.renderer.entity.NoopRenderer::new));
        modBus.addListener(RegisterColorHandlersEvent.Item.class, BardingColors::register);
        modBus.addListener(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional.class, PotionModels::additional);
        modBus.addListener(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional.class, MailMarker::additional);  /* the per-viewer flag */
        modBus.addListener(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult.class, PotionModels::wrap);
        modBus.addListener(RegisterColorHandlersEvent.Block.class, BlockClient::blockColors);
        if (dev.frosthaven.ranchercompanion.item.Bags.sophisticated())
            modBus.addListener(RegisterColorHandlersEvent.Block.class, dev.frosthaven.ranchercompanion.compat.sophisticated.client.SophColors::blocks);
        modBus.addListener(RegisterColorHandlersEvent.Item.class, BlockClient::itemColors);
        /* a decorative block's other look (a cracked tombstone, a decayed grave) in the hand, the inventory and JEI: the item
           model's override reads it from the item's BLOCK_STATE component (LookSwapRecipe) */
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class, e -> e.enqueueWork(() -> {
            for (var l : dev.frosthaven.ranchercompanion.item.LookSwapRecipe.looks())
                net.minecraft.client.renderer.item.ItemProperties.register(l.item().get(),
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(dev.frosthaven.ranchercompanion.RancherCompanion.ID, "other_look"),
                    (s, level, holder, seed) -> dev.frosthaven.ranchercompanion.item.LookSwapRecipe.swapped(s, l.property()) ? 1f : 0f);
        }));
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, BlockClient::renderers);
        TonicFluidsClient.register(modBus);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, DrekkiParticles::tick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre.class, RiderSeat::onRender);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, ItemSubtext::onTooltip);
        /* Sophisticated's open-backpack key opens one's own drekki's bag while looking at it */
        if (dev.frosthaven.ranchercompanion.item.Bags.sophisticated())
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class, dev.frosthaven.ranchercompanion.compat.sophisticated.client.SophKeys::onTick);
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent.class,
            e -> {
                e.register(dev.frosthaven.ranchercompanion.block.DrekkiMenus.TROUGH.get(), dev.frosthaven.ranchercompanion.client.screen.TroughScreen::new);
                e.register(dev.frosthaven.ranchercompanion.block.DrekkiMenus.DREKKI.get(), dev.frosthaven.ranchercompanion.client.screen.DrekkiScreen::new);
                e.register(dev.frosthaven.ranchercompanion.block.DrekkiMenus.BAG.get(), dev.frosthaven.ranchercompanion.client.screen.BagScreen::new);
                e.register(dev.frosthaven.ranchercompanion.block.DrekkiMenus.TOMBSTONE.get(), dev.frosthaven.ranchercompanion.client.screen.TombstoneScreen::new);
                e.register(dev.frosthaven.ranchercompanion.block.DrekkiMenus.HATCHERY.get(), dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen::new);
                e.register(dev.frosthaven.ranchercompanion.block.DrekkiMenus.MAIL.get(), dev.frosthaven.ranchercompanion.client.screen.MailScreen::new);
                if (dev.frosthaven.ranchercompanion.item.Bags.sophisticated()) dev.frosthaven.ranchercompanion.compat.sophisticated.client.SophBagScreen.register(e);
            });
        /* Ponder's build guides, only with Ponder loaded (it comes with Create); compat/ponder is never touched otherwise */
        if (net.neoforged.fml.ModList.get().isLoaded("ponder")) dev.frosthaven.ranchercompanion.compat.ponder.DrekkiPonder.register();
        /* Create's job hats (a conductor, a stock keeper) on the drekki's crown, only with Create loaded */
        if (net.neoforged.fml.ModList.get().isLoaded("create")) dev.frosthaven.ranchercompanion.compat.create.client.CreateClient.init(modBus);
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onView = dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen::show;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onSites = dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen::showSites;
        /* the player's grants (spec, Permissions): held ones gray controls, given ones fill the permissions window */
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onGrants = dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen::showGrants;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onModes = dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen::showModes;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onPupDiets = dev.frosthaven.ranchercompanion.client.screen.DietIcons::roster;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onRowRanks = dev.frosthaven.ranchercompanion.client.screen.StatArt::rows;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onRowCoats = dev.frosthaven.ranchercompanion.client.screen.Coats::accept;
        /* the mail (spec, Mail): the window's list, the couriers' runs */
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMailSync = dev.frosthaven.ranchercompanion.client.screen.MailScreen::show;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMailList = dev.frosthaven.ranchercompanion.client.screen.MailScreen::showList;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMailLetter = dev.frosthaven.ranchercompanion.client.screen.MailScreen::showLetter;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onGraveText = dev.frosthaven.ranchercompanion.client.screen.GraveScreen::open;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onStableMentor = m -> dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.stableMentor = m;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onPlayerNames = n -> dev.frosthaven.ranchercompanion.client.screen.MailScreen.names(n.names());
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onMailFlag = m -> MailMarker.unread = m.unread();
        /* the adventure board (spec, "Drekki Adventure Board"): its window, and the roster's adventuring rows for the recall's warning */
        dev.frosthaven.ranchercompanion.adventure.BoardViews.onView = dev.frosthaven.ranchercompanion.client.screen.BoardScreen::show;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onAdventureNotes = dev.frosthaven.ranchercompanion.client.screen.RecallAsk::accept;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onAdventureFacts = AdventureClient::accept;
        MailPuppets.register();
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class,
            e -> { dev.frosthaven.ranchercompanion.client.screen.HatcheryScreen.showGrants(new dev.frosthaven.ranchercompanion.net.GrantSync(java.util.List.of(), java.util.List.of())); MailMarker.unread = null; AdventureClient.clear(); });
        /* MineColonies: the Drekki button on its town hall's pages (spec, MineColonies jobs: Town hall) */
        if (net.neoforged.fml.ModList.get().isLoaded("minecolonies")) { dev.frosthaven.ranchercompanion.compat.minecolonies.client.TownHallDrekki.register(); dev.frosthaven.ranchercompanion.compat.minecolonies.stable.StableModuleView.register(); }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, DrekkiAudio::tick);
        DrekkiDebug.register();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, ShowcaseClient::tick);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, SelfTest::tick);
        if (SelfTest.ON) Caption.register();
        dev.frosthaven.ranchercompanion.combat.ElementalBall.look = DrekkiParticles::ball;
        if (RideTest.ON) NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, RideTest::tick);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, BlockShowcaseClient::tick);
    }
}
