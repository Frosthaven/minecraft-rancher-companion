package dev.frosthaven.ranchercompanion.ranch;

import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;

/**
 * The one permission question (spec, Permissions, trough links and the Drekki Stable: Part 1): may this player do this
 * action on this hatchery, or on this drekki? A drekki follows the rules of its home: its hatchery when at home, its
 * base hatchery when out, carried, employed or a ghost, No hatchery (null) when it has none. Its owner always may.
 *
 * <p>The answer comes from the first {@link Source} that knows the place (a later part: a MineColonies colony's ranks
 * at a Drekki Stable, registered by the compat as {@link ColonyRules} hooks are, without class references here), else
 * from the owner's {@link Grants}. Owner-only actions (check out, call back to a hatchery, release, edit permissions)
 * never ask: they use {@link #owner} (the theft rule: no grant moves a drekki out of its owner's hatcheries).
 *
 * <p>The server is the authority. A client asks the same question from its held grants (sent by GrantSync) only to grey
 * or hide controls.
 */
public final class Access {
    private Access() {}

    /** the grantable action groups; bit is the stored bit */
    public enum Group {
        /** open a trough and add food, hand feed, pet, heal */
        CARE,
        /** command (stay, follow, stance), ride, change gear (bag, barding, hat, saddle), rename */
        HANDLE,
        /** check in (Transfer here), transfer between hatcheries, set or cancel the mentor, hatch an egg, take eggs */
        MANAGE,
        /** pick and start (or cancel) a breeding pair */
        BREED;

        public final int bit = 1 << ordinal();
        public static final int ALL_BITS = (1 << values().length) - 1;
    }

    /** a place's own rule book (a Drekki Stable's colony): true or false to answer, null when the place is not its own */
    @FunctionalInterface
    public interface Source {
        Boolean answer(MinecraftServer server, UUID player, UUID owner, GlobalPos place, Group group);
    }

    private static final List<Source> SOURCES = new ArrayList<>();

    /** a compat adds its source in common setup; the first source that answers wins, our grants answer the rest */
    public static synchronized void addSource(Source s) { SOURCES.add(s); }

    /** the grants the client's player holds from other owners (GrantSync; client only, empty on a server) */
    public static volatile List<Grant> held = List.of();

    /** the owner-only actions: check out, call back to a hatchery, release, edit permissions */
    public static boolean owner(Player p, UUID owner) { return p != null && owner != null && p.getUUID().equals(owner); }

    /** the place whose rules a drekki follows: its hatchery at home, its base when away from it, No hatchery (null) */
    public static GlobalPos place(Roster.Entry e) {
        return switch (e.where) {
            case HOME -> e.home;
            case NONE -> null;
            default -> e.base != null ? e.base : NOWHERE;  /* away with no base (its hatchery broke): owner only */
        };
    }

    /** the place of a drekki that is away (out, carried, employed, a ghost) and has no base: no grant's scope covers
     *  it, so only its owner acts on it (Part 1 review: No hatchery's grants reached the owner's checked-out drekki) */
    public static final GlobalPos NOWHERE = GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, new net.minecraft.core.BlockPos(0, Integer.MIN_VALUE / 2, 0));

    /** the question on the server, about the place (hatchery-level: its owner, its settings, its nest) */
    public static boolean may(MinecraftServer s, UUID player, UUID owner, GlobalPos place, Group g) { return may(s, player, owner, place, g, false); }

    /**
     * The question on the server; drekki: about one drekki or one egg of that owner's (Handle, Breed, a transfer, taking
     * or hatching an egg). In a follow mode (a Drekki Stable, Follow colony, Follow chunk) ranks and teams give Care on
     * any drekki there and the hatchery-level Manage only; Handle and Breed, and Manage on a given drekki or egg, stay
     * with its owner (Part 2 review, finding 6, decided for Shane). Manual grants keep their full meaning: an owner gives
     * them for the owner's own drekki.
     */
    public static boolean may(MinecraftServer s, UUID player, UUID owner, GlobalPos place, Group g, boolean drekki) {
        if (player == null || owner == null) return false;
        if (player.equals(owner)) return true;
        if (NOWHERE.equals(place)) return false;
        for (Source src : SOURCES) {
            Boolean b = src.answer(s, player, owner, place, g);
            if (b != null) return b;
        }
        Grant gr = Grants.get(s).of(owner, player);
        /* a hatchery in a follow mode (AccessModes): its colony's ranks or its claim's team answer. The owner's All my
           hatcheries grant, which belongs to no one hatchery, still counts there, but not at a fixed one (a Drekki
           Stable: one list per building); This hatchery grants do not */
        Boolean follow = AccessModes.answer(s, player, place, g);
        if (follow != null) return follow && followGives(g, drekki) || !AccessModes.fixed(s, place) && gr != null && gr.scope == Grant.ALL && gr.allows(place, g);
        return gr != null && gr.allows(place, g);
    }

    /** what a follow mode's ranks or team may give at all: Care, and Manage at the hatchery itself */
    public static boolean followGives(Group g, boolean drekki) { return g == Group.CARE || g == Group.MANAGE && !drekki; }

    /** the question for a player on either side: the server's grants, or the client's held copy */
    public static boolean may(Player p, UUID owner, GlobalPos place, Group g) {
        if (p == null || owner == null) return false;
        if (p.getUUID().equals(owner)) return true;
        if (NOWHERE.equals(place)) return false;
        if (!p.level().isClientSide) return p.getServer() != null && may(p.getServer(), p.getUUID(), owner, place, g);
        for (Grant gr : held) if (gr.who.equals(owner) && gr.allows(place, g)) return true;
        return false;
    }

    /** on a drekki record (server) */
    public static boolean may(Player p, Roster.Entry e, Group g) {
        if (e == null || p == null) return false;
        if (p.getUUID().equals(e.owner)) return true;
        if (p.level().isClientSide) return may(p, e.owner, place(e), g);
        return p.getServer() != null && !NOWHERE.equals(place(e)) && may(p.getServer(), p.getUUID(), e.owner, place(e), g, true);
    }

    /** an egg in a nest, owned by this player (the hatchery's owner, or at a Drekki Stable the egg's own): drekki-level */
    public static boolean mayEgg(Player p, UUID eggOwner, GlobalPos place) {
        if (p == null || eggOwner == null) return false;
        if (p.getUUID().equals(eggOwner)) return true;
        if (p.level().isClientSide) return may(p, eggOwner, place, Group.MANAGE);
        return p.getServer() != null && may(p.getServer(), p.getUUID(), eggOwner, place, Group.MANAGE, true);
    }

    /** on a live drekki: its record on the server; on the client its synced home, or any grant of its owner's for one away */
    public static boolean may(Player p, DrekkiEntity d, Group g) {
        if (d == null || d.owner() == null) return false;
        if (p.getUUID().equals(d.owner())) return true;
        if (!p.level().isClientSide) {
            Roster.Entry e = d.drekkiId() == null ? null : Ranch.roster(p.getServer()).get(d.drekkiId());
            return e != null && may(p, e, g);
        }
        if (!d.isOut() && d.home() != null) return may(p, d.owner(), GlobalPos.of(d.level().dimension(), d.home()), g);
        /* away from home the client does not know its base: only an All my hatcheries grant can be sure to cover it
           (Part 1 review: any grant with the bit greyed nothing the server then refused) */
        for (Grant gr : held) if (gr.who.equals(d.owner()) && gr.scope == Grant.ALL && (gr.groups & g.bit) != 0) return true;
        return false;
    }

    /** any group at all at this place: a guest may open the owner's hatchery screen to see it */
    public static boolean any(MinecraftServer s, UUID player, UUID owner, GlobalPos place) {
        for (Group g : Group.values()) if (may(s, player, owner, place, g)) return true;
        return false;
    }

    /** the groups a player has at a place, as bits (all for the owner) */
    public static int groups(Player p, UUID owner, GlobalPos place) {
        int bits = 0;
        for (Group g : Group.values()) if (may(p, owner, place, g)) bits |= g.bit;
        return bits;
    }
}
