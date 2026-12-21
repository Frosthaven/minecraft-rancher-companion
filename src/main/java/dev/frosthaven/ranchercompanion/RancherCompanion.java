package dev.frosthaven.ranchercompanion;

import dev.frosthaven.ranchercompanion.client.RancherCompanionClient;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.showcase.Showcase;
import dev.frosthaven.ranchercompanion.showcase.ShowcaseBuild;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(RancherCompanion.ID)
public final class RancherCompanion {
    public static final String ID = "rancher_companion";
    public static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredHolder<EntityType<?>, EntityType<DrekkiEntity>> DREKKI = ENTITIES.register("drekki",
        () -> EntityType.Builder.of(DrekkiEntity::new, MobCategory.CREATURE).sized(1.5f, 2.3f).clientTrackingRange(16).build("drekki"));
    /** a hazardous graveyard's guardian: a drekki that is a hostile mob (entity/GuardianDrekki, ranch/Guardians) */
    public static final DeferredHolder<EntityType<?>, EntityType<dev.frosthaven.ranchercompanion.entity.GuardianDrekki>> GUARDIAN = ENTITIES.register("graveyard_guardian",
        () -> EntityType.Builder.<dev.frosthaven.ranchercompanion.entity.GuardianDrekki>of(dev.frosthaven.ranchercompanion.entity.GuardianDrekki::new, MobCategory.MONSTER)
            .sized(1.5f, 2.3f).clientTrackingRange(16).build("graveyard_guardian"));
    public static final DeferredHolder<EntityType<?>, EntityType<dev.frosthaven.ranchercompanion.combat.ElementalBall>> ELEMENTAL_BALL = ENTITIES.register("elemental_ball",
        () -> EntityType.Builder.<dev.frosthaven.ranchercompanion.combat.ElementalBall>of(dev.frosthaven.ranchercompanion.combat.ElementalBall::new, MobCategory.MISC)
            .sized(0.3f, 0.3f).clientTrackingRange(4).updateInterval(10).build("elemental_ball"));

    public RancherCompanion(IEventBus modBus, ModContainer container) {
        ENTITIES.register(modBus);
        dev.frosthaven.ranchercompanion.block.DrekkiBlocks.register(modBus);
        DrekkiSounds.SOUNDS.register(modBus);
        DrekkiItems.register(modBus);
        dev.frosthaven.ranchercompanion.item.DrekkiPotions.register(modBus);
        dev.frosthaven.ranchercompanion.item.TonicFluids.register(modBus);  /* the tonics as fluids, for Create's Basin and Spout */
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent.class, dev.frosthaven.ranchercompanion.item.DrekkiPotions::brewing);
        dev.frosthaven.ranchercompanion.item.DrekkiRecipes.register(modBus);
        dev.frosthaven.ranchercompanion.item.ChestLoot.register(modBus);  /* tonics and potions in structure chests */
        dev.frosthaven.ranchercompanion.item.WildLoot.register(modBus);  /* a wild drekki's tombstone from pillager leaders */
        if (dev.frosthaven.ranchercompanion.item.Bags.sophisticated()) {
            dev.frosthaven.ranchercompanion.compat.sophisticated.SophMenus.register(modBus);
            dev.frosthaven.ranchercompanion.compat.sophisticated.SophBlocks.register(modBus);
        }
        dev.frosthaven.ranchercompanion.block.DrekkiMenus.register(modBus);
        modBus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, dev.frosthaven.ranchercompanion.net.DrekkiNet::register);
        /* owning drekki: the roster keeps each one in the world once (ranch/Ranch) */
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, Ranch::onJoin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent.class, dev.frosthaven.ranchercompanion.ranch.Guardians::onBreak);  /* hazardous graveyards */
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent.class, Ranch::onLeave);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, Ranch::onLogout);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityMountEvent.class, dev.frosthaven.ranchercompanion.ranch.Aboard::onMount);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.event.entity.EntityMountEvent.class, dev.frosthaven.ranchercompanion.ranch.Follow::onDismount);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, dev.frosthaven.ranchercompanion.ranch.Follow::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, dev.frosthaven.ranchercompanion.ranch.GrantEdits::onLogin);
        /* the board's key-hint facts (AdventureFacts): at login, then once a second on a change */
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, dev.frosthaven.ranchercompanion.adventure.BoardFacts::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, dev.frosthaven.ranchercompanion.adventure.BoardFacts::onLogout);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> dev.frosthaven.ranchercompanion.adventure.BoardFacts.serverTick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, dev.frosthaven.ranchercompanion.ranch.Follow::onRespawn);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, dev.frosthaven.ranchercompanion.ranch.Follow::onDimension);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, dev.frosthaven.ranchercompanion.ranch.Follow::onPlayerJoinLevel);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, dev.frosthaven.ranchercompanion.ranch.Follow::onServerTick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Load.class, dev.frosthaven.ranchercompanion.ranch.Follow::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Load.class, dev.frosthaven.ranchercompanion.trail.Trails::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> dev.frosthaven.ranchercompanion.trail.TrailWalks.serverTick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> dev.frosthaven.ranchercompanion.ranch.HatcheryGone.serverTick(e.getServer()));  /* a hatchery gone without a removal */
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangeGameModeEvent.class, dev.frosthaven.ranchercompanion.ranch.Follow::onGameMode);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.LevelEvent.Save.class, Ranch::onSave);
        var last = net.neoforged.bus.api.EventPriority.LOWEST;  /* after the claim mods, cancelled events too (entity/OwnClicks) */
        NeoForge.EVENT_BUS.addListener(last, true, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract.class, dev.frosthaven.ranchercompanion.entity.OwnClicks::onEntity);
        NeoForge.EVENT_BUS.addListener(last, true, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific.class, dev.frosthaven.ranchercompanion.entity.OwnClicks::onEntitySpecific);
        NeoForge.EVENT_BUS.addListener(last, true, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock.class, dev.frosthaven.ranchercompanion.entity.OwnClicks::onBlock);
        NeoForge.EVENT_BUS.addListener(last, true, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem.class, dev.frosthaven.ranchercompanion.entity.OwnClicks::onItem);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract.class, dev.frosthaven.ranchercompanion.entity.DrekkiInteract::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific.class, dev.frosthaven.ranchercompanion.entity.DrekkiInteract::onEntityInteractSpecific);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, Ranch::onStopped);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> dev.frosthaven.ranchercompanion.life.Feeding.clear());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> dev.frosthaven.ranchercompanion.entity.Beds.clear());
        dev.frosthaven.ranchercompanion.life.LifeEvents.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.entity.FriendlyFire.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.trait.Learning.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.trait.Effects.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.trait.FightTraits.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.item.BardingEnchants.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.trait.WorldTraits.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.trait.RoamTraits.register(NeoForge.EVENT_BUS);
        dev.frosthaven.ranchercompanion.combat.AllyEffects.register(NeoForge.EVENT_BUS);  /* timed ally bonuses wear off; stripped from a player made anew */
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppingEvent.class, e -> dev.frosthaven.ranchercompanion.trait.RoamTraits.clear());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> { dev.frosthaven.ranchercompanion.trait.FightTraits.clear(); dev.frosthaven.ranchercompanion.trait.WorldTraits.clear(); });
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(DREKKI.get(), DrekkiEntity.createAttributes().build()));
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(GUARDIAN.get(), DrekkiEntity.createAttributes().build()));
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, DrekkiCommands::register);
        dev.frosthaven.ranchercompanion.adventure.AdventureEvents.register();  /* the Drekki Adventure Board */
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, Showcase::onLogin);
        if (RideTestServer.ON) NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, RideTestServer::tick);
        if (MailHeavyServer.ON) { NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, MailHeavyServer::register); NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, MailHeavyServer::login);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre.class, MailHeavyServer::tickStart); }
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, Showcase::onServerTick);
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, ShowcaseBuild::onStarted);
        /* the GameTest server's stat rolls are fixed (life/Ranks.pinned), before any roster loads */
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerAboutToStartEvent.class, e -> dev.frosthaven.ranchercompanion.life.Ranks.pinned =
            e.getServer() instanceof net.minecraft.gametest.framework.GameTestServer ? dev.frosthaven.ranchercompanion.life.Ranks::testSpread : null);
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> dev.frosthaven.ranchercompanion.ranch.Keep.endOrphanHolds(e.getServer()));  /* holds a crash left */
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, ShowcaseBuild::onTick);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, DrekkiConfig.SPEC);
        modBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Loading.class, e -> FoodDiets.invalidate());
        modBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Loading.class, DrekkiConfig::upgrade);
        modBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class, e -> FoodDiets.invalidate());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.TagsUpdatedEvent.class, e -> { FoodDiets.invalidate(); dev.frosthaven.ranchercompanion.life.Places.invalidate(); });
        /* Create's seats for the whistle's Go here, only with Create loaded */
        if (net.neoforged.fml.ModList.get().isLoaded("create")) dev.frosthaven.ranchercompanion.compat.create.CreateCompat.init();
        /* MineColonies jobs for drekki (spec, MineColonies jobs): a Drekki tab on guard towers, barracks towers and warehouses */
        if (net.neoforged.fml.ModList.get().isLoaded("minecolonies")) dev.frosthaven.ranchercompanion.compat.minecolonies.ColonyCompat.init(modBus);
        /* without MineColonies (taken out of the pack): every drekki still at a colony job goes home at the start */
        else {
            COLONY_GONE_CLEANUP = true;
            NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
                var r = dev.frosthaven.ranchercompanion.ranch.Ranch.roster(e.getServer());
                for (var en : r.inColonies()) dev.frosthaven.ranchercompanion.ranch.Jobs.dismissFromColony(e.getServer(), en,
                    net.minecraft.network.chat.Component.translatable("message.rancher_companion.colony.mod_gone.ended", dev.frosthaven.ranchercompanion.ranch.Ranch.label(en.save)));
            });
        }
        dev.frosthaven.ranchercompanion.mail.Mail.register(NeoForge.EVENT_BUS);  /* deliveries, returns and the login line (spec, Mail) */
        if (net.neoforged.fml.ModList.get().isLoaded("ftbchunks")) dev.frosthaven.ranchercompanion.compat.ftb.ChunkMode.init();
        if (FMLEnvironment.dist.isClient()) RancherCompanionClient.init(modBus);
    }

    /** the start-of-server dismissal of colony drekki is on (only without MineColonies; the GameTests check both runs) */
    public static boolean COLONY_GONE_CLEANUP;
}
