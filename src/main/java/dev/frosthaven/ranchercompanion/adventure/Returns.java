package dev.frosthaven.ranchercompanion.adventure;

import dev.frosthaven.ranchercompanion.adventure.AdventureData.Book;
import dev.frosthaven.ranchercompanion.adventure.AdventureData.Party;
import dev.frosthaven.ranchercompanion.adventure.Route.Event;
import dev.frosthaven.ranchercompanion.adventure.Route.Kind;
import dev.frosthaven.ranchercompanion.adventure.Route.Member;
import dev.frosthaven.ranchercompanion.adventure.Route.Step;
import dev.frosthaven.ranchercompanion.block.HatcheryBlockEntity;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import dev.frosthaven.ranchercompanion.ranch.Roster;
import dev.frosthaven.ranchercompanion.ranch.Roster.Entry;
import dev.frosthaven.ranchercompanion.ranch.Roster.Where;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * A party comes home (spec, "Drekki Adventure Board": return): at its timeline's end, checked once a second in server
 * time whether its owner is online or its chunks loaded; or now, when a member is recalled from the hatchery screen.
 * Each member's record takes its health and barding as they are, rests when it must, and goes home to its hatchery
 * (No hatchery when that is gone or full: the existing rule, no re-homing). The loot of the cleared steps comes by mail
 * with the party's report (AdventureMail). A recall is no failure: only a member already knocked out rests.
 */
public final class Returns {
    private Returns() {}

    /** once a second: every party whose time is up comes home */
    public static void tick(MinecraftServer s) {
        long now = Adventures.now(s);
        for (Book b : new ArrayList<>(AdventureData.get(s).books()))
            for (Party p : new ArrayList<>(b.parties)) if (now >= p.back()) finish(s, b, p, -1);
    }

    /** ends a party: at its timeline's end (elapsed -1), or cut at this many ticks from its start (a recall) */
    public static void finish(MinecraftServer s, Book book, Party p, long elapsed) {
        boolean recall = elapsed >= 0;
        int shown = recall ? p.timeline.revealed(elapsed) : p.timeline.steps().size();
        int n = p.members.size();
        float[] health = new float[n];
        int[] dur = new int[n];
        boolean[] broke = new boolean[n], ko = new boolean[n];
        for (int i = 0; i < n; i++) { health[i] = p.members.get(i).health(); dur[i] = p.members.get(i).wears() ? p.members.get(i).durability() : 0; }
        List<ItemStack> loot = new ArrayList<>();
        for (int k = 0; k < shown; k++) {
            Step st = p.timeline.steps().get(k);
            for (int i = 0; i < n; i++) { health[i] -= st.damage()[i]; dur[i] -= st.wear()[i]; }
            for (Event e : st.events()) {
                if (e.kind() == Kind.KNOCKED_OUT) ko[e.member()] = true;
                if (e.kind() == Kind.BARDING_BROKE) broke[e.member()] = true;
            }
            if (k < p.loot.size()) for (ItemStack it : p.loot.get(k)) loot.add(it.copy());
        }
        boolean failed = !recall && !p.timeline.success();
        Roster r = Ranch.roster(s);
        long day = Roster.now(s);
        List<String> kos = new ArrayList<>(), lost = new ArrayList<>();
        List<CompoundTag> up = new ArrayList<>(), all = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Member m = p.members.get(i);
            Entry e = r.get(m.id());
            if (e == null || !Adventures.away(e)) continue;
            boolean gone = broke[i] || m.wears() && dur[i] <= 0;
            write(s, e, Tuning.homeHealth(health[i], ko[i]), dur[i], gone);
            if (failed || ko[i]) e.restUntil = Math.max(e.restUntil, day + Tuning.REST_TICKS);
            goHome(s, r, e);
            String name = Ranch.label(e.save).getString();
            if (ko[i]) kos.add(name); else up.add(e.save);
            if (gone && m.barding() != null) lost.add(name);
            all.add(e.save);
        }
        book.parties.remove(p);
        AdventureData.get(s).setDirty();
        int cleared = 0;
        for (int k = 0; k < shown; k++) if (p.timeline.steps().get(k).cleared()) cleared++;
        if (!all.isEmpty()) AdventureMail.report(s, p, recall ? AdventureMail.Outcome.RECALLED : failed ? AdventureMail.Outcome.FAILED : AdventureMail.Outcome.SUCCESS,
            cleared, kos, lost, loot, up, all);
        Adventures.onChanged.accept(s, book.owner);
    }

    /** the record takes its health and barding from the quest; a broken barding is gone */
    static void write(MinecraftServer s, Entry e, float health, int durability, boolean broke) {
        CompoundTag save = e.save.copy();
        save.putFloat("Health", health);
        if (save.contains("BardingItem")) {
            ItemStack b = ItemStack.parseOptional(s.registryAccess(), save.getCompound("BardingItem"));
            if (broke || b.isEmpty() || b.getMaxDamage() > 0 && durability <= 0) { save.remove("BardingItem"); save.putInt("Barding", 0); }
            else if (b.getMaxDamage() > 0) { b.setDamageValue(Math.max(0, b.getMaxDamage() - durability)); save.put("BardingItem", b.save(s.registryAccess())); }
        }
        Ranch.roster(s).snapshot(e, save);
    }

    /** home to its hatchery when it stands and has room, else No hatchery; the hatchery puts it in the world when loaded */
    static void goHome(MinecraftServer s, Roster r, Entry e) {
        GlobalPos to = e.base != null && r.at(e.base).size() < HatcheryBlockEntity.CAP ? e.base : null;
        r.move(e, to != null ? Where.HOME : Where.NONE, to);
        if (to == null) return;
        ServerLevel level = s.getLevel(to.dimension());
        if (level != null && level.isLoaded(to.pos())) Ranch.syncHatchery(level, to.pos());
    }


    /** the hatchery screen's recall on an adventuring drekki: the whole party comes home now and the quest ends (its
     *  checks done by the caller). False when it is not away on a quest (a clean no-op) */
    public static boolean recall(MinecraftServer s, Entry e) {
        if (!Adventures.away(e)) return false;
        Party p = Adventures.partyOf(s, e.id);
        Book b = p == null ? null : Adventures.bookOf(s, p);
        if (b == null) { goHome(s, Ranch.roster(s), e); return true; }  /* a record with no party (should not be): home */
        finish(s, b, p, Math.max(0, Adventures.now(s) - p.start));
        return true;
    }

    /** the debug command: every party of this owner moves this many ticks on */
    public static int fastForward(MinecraftServer s, java.util.UUID owner, long ticks) {
        int n = 0;
        for (Book b : AdventureData.get(s).of(owner)) for (Party p : b.parties) { p.start -= ticks; n++; }
        AdventureData.get(s).setDirty();
        tick(s);
        return n;
    }
}
