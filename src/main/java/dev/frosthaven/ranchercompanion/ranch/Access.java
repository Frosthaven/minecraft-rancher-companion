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
 * from the owner's {@link Grants}. The one owner-only action, editing permissions, uses {@link #owner}; a Lend needs its
 * owner or Manage (Lends). Taking out and owner rights are groups; where a drekki
 * out with a grantee may go is ranch/Keep.
 *
 * <p>The server is the authority. A client asks the same question from its held grants (sent by GrantSync) only to gray
 * or hide controls.
 */
public final class Access {
    private Access() {}

    /** the grantable action groups; bit is the stored bit (spec, Owner decides how far access goes: seven groups, a full
     *  partner has all seven) */
    public enum Group {
        /** open a trough, add food and take it out (0.11.2), hand feed, heal */
        CARE,
        /** command (stay, follow, stance), ride, change gear (bag, barding, hat, saddle), rename */
        HANDLE,
        /** check in (Transfer here), transfer between hatcheries, set or cancel the mentor, hatch an egg, take eggs; lend
         *  a drekki and open its bag (0.11.2) */
        MANAGE,
        /** pick and start (or cancel) a breeding pair */
        BREED,
        /** check out, call back (check in, recall, Return home, recall from a job), carriers; without OWNER it is checked
         *  in only at its owner's hatcheries or a shared stable both use, and goes home when the holder logs off (Keep) */
        TAKE_OUT,
        /** release, move or check in at any hatchery (the grantee's own too), take ownership */
        OWNER(5),
        /** open the hatchery's Drekki Adventure Board, send its drekki on quests and collect their loot */
        ADVENTURE(7);
        /* bit 6 was Mail (0.11.0 to 0.11.2; spec, "Every mailbox is everyone's"): reserved, never reused, and masked off
           wherever group bits are read (ALL_BITS), so an old save's Mail tick is ignored. Adventure takes bit 7 */

        public final int bit;
        Group() { this.bit = 1 << ordinal(); }
        Group(int b) { this.bit = 1 << b; }
        public static final int ALL_BITS;
        static { int all = 0; for (Group g : values()) all |= g.bit; ALL_BITS = all; }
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

    /** the owner-only action: editing the permission list (a Lend: its owner or Manage, Lends) */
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

    /** what a question is about: the hatchery itself (its settings, its nest, checking in there), one drekki, or one egg */
    public static final int HATCHERY = 0, DREKKI = 1, EGG = 2;

    public static boolean may(MinecraftServer s, UUID player, UUID owner, GlobalPos place, Group g, boolean drekki) { return may(s, player, owner, place, g, drekki ? DREKKI : HATCHERY); }

    /**
     * The question on the server. In Manual the owner's grants answer. In a follow mode (a Drekki Stable, Follow colony,
     * Follow chunk; spec, Owner decides how far access goes, rules 5 and 6):
     * <ul>
     * <li>the hatchery owner's things (the hatchery itself and the hatchery owner's own drekki): the groups the hatchery
     *     owner ticked for the player's tier (AccessModes.tiers), plus the owner's All my hatcheries grant (at a Drekki
     *     Stable, a shared place, the stable owner's own list counts whole, This hatchery too, as every member's does). An egg is never
     *     the tier's: taking or hatching one needs the egg's owner or a manual grant (the safe default of Part 2's review);</li>
     * <li>another member's drekki there: that member's own list (All my hatcheries, or This hatchery = this place), plus
     *     Care when the player's tier has Care.</li>
     * </ul>
     */
    public static boolean may(MinecraftServer s, UUID player, UUID owner, GlobalPos place, Group g, int about) {
        if (player == null || owner == null) return false;
        if (player.equals(owner)) return true;
        if (NOWHERE.equals(place)) return false;
        for (Source src : SOURCES) {
            Boolean b = src.answer(s, player, owner, place, g);
            if (b != null) return b;
        }
        Grant gr = Grants.get(s).of(owner, player);
        int tier = AccessModes.tierGroups(s, place, player);
        if (tier < 0) return gr != null && gr.allows(place, g);  /* Manual */
        Hatcheries.Site site = Hatcheries.get(s).get(place);
        if (site != null && owner.equals(site.owner))
            return about != EGG && (tier & g.bit) != 0 || gr != null && (gr.scope == Grant.ALL || site.modeFixed) && gr.allows(place, g);
        return g == Group.CARE && (tier & g.bit) != 0 && about != EGG || gr != null && gr.allows(place, g);
    }

    /** the question for a player on either side: the server's grants, or the client's held copy */
    public static boolean may(Player p, UUID owner, GlobalPos place, Group g) {
        if (p == null || owner == null) return false;
        if (p.getUUID().equals(owner)) return true;
        if (NOWHERE.equals(place)) return false;
        if (!p.level().isClientSide) return p.getServer() != null && may(p.getServer(), p.getUUID(), owner, place, g);
        for (Grant gr : held) if (gr.who.equals(owner) && gr.allows(place, g)) return true;
        return false;
    }

    /** a borrower's rights on a lent drekki: Care and Handle, plus its bag and barding (borrower), nothing else (Lends) */
    public static boolean lendGives(Group g) { return g == Group.CARE || g == Group.HANDLE; }

    /** this player borrows this drekki now (a Lend): the server's record, the client's synced deal */
    public static boolean borrower(Player p, DrekkiEntity d) {
        if (p == null || d == null) return false;
        if (p.level().isClientSide) return d.lent() && p.getUUID().equals(d.keeper());
        Roster.Entry e = d.drekkiId() == null || p.getServer() == null ? null : Ranch.roster(p.getServer()).get(d.drekkiId());
        return e != null && e.lent && p.getUUID().equals(e.holder) && (e.where == Roster.Where.OUT || e.where == Roster.Where.CARRIED);
    }

    /** opening the bag it wears (view, take, put): its owner, Manage on it, or its borrower (0.11.2; Shane: the lender
     *  makes sure nothing they want kept is in it) */
    public static boolean mayBag(Player p, DrekkiEntity d) {
        if (p == null || d == null || d.owner() == null) return false;
        return p.getUUID().equals(d.owner()) || borrower(p, d) || may(p, d, Group.MANAGE);
    }

    /** on a drekki record (server) */
    public static boolean may(Player p, Roster.Entry e, Group g) {
        if (e == null || p == null) return false;
        if (p.getUUID().equals(e.owner)) return true;
        if (e.lent && p.getUUID().equals(e.holder) && lendGives(g)) return true;
        if (p.level().isClientSide) return may(p, e.owner, place(e), g);
        return p.getServer() != null && !NOWHERE.equals(place(e)) && may(p.getServer(), p.getUUID(), e.owner, place(e), g, true);
    }

    /** an egg in a nest, owned by this player (the hatchery's owner, or at a Drekki Stable the egg's own): drekki-level */
    public static boolean mayEgg(Player p, UUID eggOwner, GlobalPos place) {
        if (p == null || eggOwner == null) return false;
        if (p.getUUID().equals(eggOwner)) return true;
        if (p.level().isClientSide) return may(p, eggOwner, place, Group.MANAGE);
        return p.getServer() != null && may(p.getServer(), p.getUUID(), eggOwner, place, Group.MANAGE, EGG);
    }

    /** on a live drekki: its record on the server; on the client its synced home, or any grant of its owner's for one away */
    public static boolean may(Player p, DrekkiEntity d, Group g) {
        if (d == null || d.owner() == null) return false;
        if (p.getUUID().equals(d.owner())) return true;
        if (d.lent() && p.getUUID().equals(d.keeper()) && lendGives(g)) return true;
        if (!p.level().isClientSide) {
            Roster.Entry e = d.drekkiId() == null ? null : Ranch.roster(p.getServer()).get(d.drekkiId());
            return e != null && may(p, e, g);
        }
        if (!d.isOut() && d.home() != null) return may(p, d.owner(), GlobalPos.of(d.level().dimension(), d.home()), g);
        /* away from home the client does not know its base: only an All my hatcheries grant can be sure to cover it
           (Part 1 review: any grant with the bit grayed nothing the server then refused) */
        for (Grant gr : held) if (gr.who.equals(d.owner()) && gr.scope == Grant.ALL && (gr.groups & g.bit) != 0) return true;
        return false;
    }

    /** any group at all at this place: a guest may open the owner's hatchery screen to see it */
    public static boolean any(MinecraftServer s, UUID player, UUID owner, GlobalPos place) {
        for (Group g : Group.values()) if (may(s, player, owner, place, g)) return true;
        return false;
    }

    /** any group at all on this drekki (server): the hatchery screen lists it to the player */
    public static boolean anyOn(Player p, Roster.Entry e) {
        for (Group g : Group.values()) if (may(p, e, g)) return true;
        return false;
    }

    /** the groups a player has at a place, as bits (all for the owner) */
    public static int groups(Player p, UUID owner, GlobalPos place) {
        int bits = 0;
        for (Group g : Group.values()) if (may(p, owner, place, g)) bits |= g.bit;
        return bits;
    }
}
