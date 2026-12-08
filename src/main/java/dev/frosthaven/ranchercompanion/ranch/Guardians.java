package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.TombstoneBlock;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.item.ChestLoot;
import dev.frosthaven.ranchercompanion.item.DrekkiItems;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Lineage;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The hazardous graveyard's guardian (spec, Tombstone: graveyards; Shane, 2026-11-28). A hazardous graveyard (one built
 * from a "_hazard" template, 1 in 4 of each kind; a single pumpkin is its hint) wakes its guardian, a Mature Bakeneko that fights the
 * player, when a player digs up its soul soil or a tombstone. While it is up, more digging only turns it on the new digger.
 * It leaves when it has nobody to fight for 10 s (its player died or got away) and is never saved with its chunk (an
 * unloaded one is gone); its graveyard then wakes it again at the next dig. Slain, it is gone for good: that graveyard
 * never wakes another (Shane, 2026-11-28). It has no owner and leaves no tombstone; it drops 1 to 3 Drekki tonics or potions (those
 * with a recipe, as structure chests give them), 2 to 3 lotus blossoms and 2 to 3 lotus seeds, and half the time barding
 * of a higher tier than the graveyards' (iron to netherite), dyed. Left alone far away, it despawns as a mob does.
 */
public final class Guardians extends SavedData {
    /** the graveyards; each is plain or hazardous by the template it was built from (one of its six layouts, three of them hazardous; 1 in 4 of each kind), so a
     *  structure compass lists "Lone Grave" and never tells which (Shane, 2026-11-28) */
    public static final TagKey<Structure> GRAVEYARDS = TagKey.create(Registries.STRUCTURE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "graveyard"));

    /** the hazardous graveyard this spot belongs to, or null: a graveyard's piece here built from a "_hazard" template
     *  (a single pool element names its template in its text: Single[Left[rancher_companion:graveyard/..._hazard]]) */
    public static net.minecraft.world.level.levelgen.structure.StructureStart hazardAt(ServerLevel level, BlockPos pos) {
        var start = level.structureManager().getStructureWithPieceAt(pos, GRAVEYARDS);
        if (!start.isValid()) return null;
        for (var piece : start.getPieces())
            if (piece.getBoundingBox().isInside(pos) && piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe
                && pe.getElement().toString().contains("_hazard")) return start;
        return null;
    }

    /** each graveyard whose guardian was slain: its dimension and start chunk */
    private final Set<String> defeated = new HashSet<>();

    public boolean defeated(String key) { return defeated.contains(key); }

    /** a guardian died: its graveyard is done */
    public static void slain(DrekkiEntity d) {
        if (d.getServer() == null || d.guardianOf() == null) return;
        Guardians g = get(d.getServer());
        if (g.defeated.add(d.guardianOf())) g.setDirty();
    }

    public static Guardians get(net.minecraft.server.MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Guardians::new, Guardians::load, null), "rancher_companion_guardians");
    }

    public static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent ev) {
        if (!(ev.getLevel() instanceof ServerLevel level) || !(ev.getPlayer() instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()) return;
        var st = ev.getState();
        if (!st.is(Blocks.SOUL_SOIL) && !(st.getBlock() instanceof TombstoneBlock)) return;
        var any = level.structureManager().getStructureWithPieceAt(ev.getPos(), GRAVEYARDS);
        var start = hazardAt(level, ev.getPos());
        dev.frosthaven.ranchercompanion.Debug.log("guardian: {} dug {} at {}: graveyard {}, hazardous {}", p.getName().getString(), st, ev.getPos().toShortString(), any.isValid(), start != null);
        if (any.isValid()) RancherCompanion.LOG.info("[guardian] {} dug at {} in a graveyard: {}", p.getName().getString(), ev.getPos().toShortString(), start != null ? "hazardous" : "plain");
        if (start == null) return;
        String key = level.dimension().location() + "@" + start.getChunkPos().toLong();
        if (get(level.getServer()).defeated(key)) return;
        List<DrekkiEntity> up = level.getEntitiesOfClass(DrekkiEntity.class, new net.minecraft.world.phys.AABB(ev.getPos()).inflate(48), x -> key.equals(x.guardianOf()));
        if (!up.isEmpty()) { up.get(0).setTarget(p); return; }  /* it is up already: it turns on this digger */
        /* the first dig only stirs it: a warning in the chat of the players near the graveyard (within NEARBY; Shane,
           2026-11-28: nearby only); the next dig wakes it. Each wake starts over, so after it leaves, the next dig warns again */
        if (STIRRED.add(key)) {
            Component warn = Component.translatable("message.rancher_companion.guardian.stirs").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE, net.minecraft.ChatFormatting.ITALIC);
            for (ServerPlayer near : level.players()) if (near.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(ev.getPos())) <= NEARBY * NEARBY) near.sendSystemMessage(warn);
            level.playSound(null, ev.getPos(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 0.8f, 0.5f);
            return;
        }
        STIRRED.remove(key);
        wake(level, ev.getPos(), p, key);
    }

    /** how near a player must be to hear the first dig's warning, in blocks */
    public static final int NEARBY = 48;

    /** graveyards dug once since their guardian last woke (not saved: a restart lets it sleep again) */
    private static final java.util.Set<String> STIRRED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** the guardian rises by the spot dug, set on the player who dug */
    public static DrekkiEntity wake(ServerLevel level, BlockPos at, ServerPlayer p, String key) {
        RandomSource r = level.random;
        DrekkiEntity d = RancherCompanion.GUARDIAN.get().create(level);
        if (d == null) return null;
        /* its diet is random: a bite (Raw, Seed) or the elemental ball (Cooked, Root) */
        d.setLook(3, Lineage.BAKENEKO, r.nextInt(4), Astral.SOLAR + r.nextInt(Astral.END - Astral.SOLAR + 1), r.nextInt(5));
        d.applyStageHealth(true);
        d.setGuardian(key);
        BlockPos spot = new Ground(level).place(at, 3);
        if (spot == null) spot = at.above();
        d.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, r.nextFloat() * 360, 0);
        level.addFreshEntity(d);
        if (p != null) d.setTarget(p);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL, d.getX(), d.getY() + 1, d.getZ(), 30, 0.5, 0.6, 0.5, 0.03);
        level.playSound(null, spot, SoundEvents.CAT_HISS, SoundSource.HOSTILE, 1.5f, 0.6f);
        level.playSound(null, spot, SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 1f, 0.7f);
        /* in the chat of the players near it, as the first dig's warning (Shane, 2026-11-28) */
        Component woke = Component.translatable("message.rancher_companion.guardian.wakes").withStyle(net.minecraft.ChatFormatting.DARK_RED);
        for (ServerPlayer near : level.players()) if (near.distanceToSqr(d.position()) <= NEARBY * NEARBY) near.sendSystemMessage(woke);
        return d;
    }

    /** what a slain guardian drops */
    public static void loot(DrekkiEntity d) {
        if (!(d.level() instanceof ServerLevel level)) return;
        RandomSource r = level.random;
        List<ItemStack> brews = ChestLoot.pool(level.getServer(), true);
        for (int i = 1 + r.nextInt(3); i > 0 && !brews.isEmpty(); i--) d.spawnAtLocation(ChestLoot.pick(brews, r.nextInt(ChestLoot.weights(brews))).copy());  /* the chests' weights */
        d.spawnAtLocation(new ItemStack(DrekkiItems.LOTUS_BLOSSOM.get(), 2 + r.nextInt(2)));
        d.spawnAtLocation(new ItemStack(DrekkiItems.LOTUS_SEEDS.get(), 2 + r.nextInt(2)));
        if (r.nextBoolean()) d.spawnAtLocation(Wild.guardianBarding(r));
    }

    static Guardians load(CompoundTag tag, HolderLookup.Provider reg) {
        Guardians g = new Guardians();
        for (Tag t : tag.getList("defeated", Tag.TAG_STRING)) g.defeated.add(t.getAsString());
        return g;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        var list = new net.minecraft.nbt.ListTag();
        for (String k : defeated) list.add(net.minecraft.nbt.StringTag.valueOf(k));
        tag.put("defeated", list);
        return tag;
    }
}
