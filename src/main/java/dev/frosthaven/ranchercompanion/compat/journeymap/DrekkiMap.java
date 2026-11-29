package dev.frosthaven.ranchercompanion.compat.journeymap;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.net.DeathMark;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.JourneyMapPlugin;
import journeymap.api.v2.common.waypoint.Waypoint;
import journeymap.api.v2.common.waypoint.WaypointFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * JourneyMap (optional; spec, Tombstone): where one's drekki died, a death marker like the player's own (JourneyMap's
 * death X) in magenta; and each drekki near the player as a marker showing a front shot of it (DrekkiIcons). JourneyMap finds this class by its annotation and loads it only when it is installed.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public final class DrekkiMap implements IClientPlugin {
    public static final int MAGENTA = 0xFF00FF;
    private static final ResourceLocation DEATH_ICON = ResourceLocation.fromNamespaceAndPath("journeymap", "textures/waypoint/icon/waypoint-death-icon.png");
    private static IClientAPI api;

    @Override public String getModId() { return RancherCompanion.ID; }

    @Override
    public void initialize(IClientAPI jm) {
        api = jm;
        dev.frosthaven.ranchercompanion.net.DrekkiNet.onDeathMark = DrekkiMap::mark;
        /* each drekki as a front shot of its own model (Shane, 2026-11-29: bigger, not round): JourneyMap's radar draws
           every mob icon over a round backing and shrinks a custom one past 22 px to 16, so drekki leave the radar and
           show as markers of their own, moved twice a second */
        journeymap.api.v2.common.event.ClientEventRegistry.ENTITY_RADAR_UPDATE_EVENT.subscribe(RancherCompanion.ID, e -> {
            if (e.getWrappedEntity().getEntityRef().get() instanceof dev.frosthaven.ranchercompanion.entity.DrekkiEntity) e.getWrappedEntity().setDisable(true);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> { DrekkiIcons.tick(); markers(); });
    }

    /** markers shown so far (the self test checks some are) */
    public static int facesSet;

    /** how far from the player drekki show (JourneyMap's radar reaches about as far) */
    private static final double REACH = 128;
    /** the marker's size on the map, in the map's pixels */
    private static final int SHOWN = 24;
    private static final java.util.Map<java.util.UUID, journeymap.api.v2.client.display.MarkerOverlay> MARKERS = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, ResourceLocation> SHOWN_ICON = new java.util.HashMap<>();
    private static net.minecraft.client.multiplayer.ClientLevel markersLevel;
    private static int markerTick;

    /** every 10 ticks: a marker for each drekki near the player at its block, in its look; gone ones taken off */
    private static void markers() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (api == null) return;
        if (mc.level != markersLevel) { clearMarkers(); markersLevel = mc.level; }
        if (mc.level == null || mc.player == null || ++markerTick % 10 != 0) return;
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        for (var d : mc.level.getEntitiesOfClass(dev.frosthaven.ranchercompanion.entity.DrekkiEntity.class, mc.player.getBoundingBox().inflate(REACH, 256, REACH), x -> x.isAlive() && !x.isInvisible())) {
            ResourceLocation icon = DrekkiIcons.of(d);
            if (icon == null) continue;
            java.util.UUID id = d.getUUID();
            seen.add(id);
            var m = MARKERS.get(id);
            String title = d.getDisplayName().getString();
            try {
                if (m == null || !icon.equals(SHOWN_ICON.get(id))) {
                    if (m != null) api.remove(m);
                    var img = new journeymap.api.v2.client.model.MapImage(icon, DrekkiIcons.SIZE, DrekkiIcons.SIZE).setDisplayWidth(SHOWN).setDisplayHeight(SHOWN).centerAnchors();
                    m = new journeymap.api.v2.client.display.MarkerOverlay(RancherCompanion.ID, d.blockPosition(), img);
                    m.setDimension(mc.level.dimension()).setTitle(title).setDisplayOrder(100);
                    api.show(m);
                    MARKERS.put(id, m);
                    SHOWN_ICON.put(id, icon);
                    facesSet++;
                } else if (!m.getPoint().equals(d.blockPosition()) || !title.equals(m.getTitle())) {
                    m.setPoint(d.blockPosition());
                    m.setTitle(title);
                    m.flagForRerender();
                }
            } catch (Exception ex) { RancherCompanion.LOG.warn("[map icons] marker failed: {}", ex.toString()); }
        }
        for (var it = MARKERS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (seen.contains(en.getKey())) continue;
            api.remove(en.getValue());
            SHOWN_ICON.remove(en.getKey());
            it.remove();
        }
    }

    private static void clearMarkers() {
        if (api != null) for (var m : MARKERS.values()) api.remove(m);
        MARKERS.clear();
        SHOWN_ICON.clear();
    }

    /** the self test: drekki markers on the map now */
    public static int markersForTest() { return MARKERS.size(); }

    public static void mark(DeathMark m) {
        if (api == null) return;
        String name = Component.translatable("waypoint.rancher_companion.died", m.name()).getString();
        Waypoint w = WaypointFactory.createClientWaypoint(RancherCompanion.ID, m.pos(), name, m.dimension(), true);
        w.setColor(MAGENTA);
        w.setIconResourceLoctaion(DEATH_ICON);
        w.setIconColor(MAGENTA);
        api.addWaypoint(RancherCompanion.ID, w);
    }

    /** the self test: the markers this mod has added */
    public static java.util.List<? extends Waypoint> marksForTest() { return api == null ? java.util.List.of() : api.getWaypoints(RancherCompanion.ID); }
}
