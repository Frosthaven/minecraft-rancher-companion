package dev.frosthaven.ranchercompanion.mail;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.block.MailMenu;
import dev.frosthaven.ranchercompanion.net.MailLetter;
import dev.frosthaven.ranchercompanion.net.MailList;
import dev.frosthaven.ranchercompanion.ranch.Ranch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * An opened letter to its reader (MailLetter), 0.13.3. 0.13.2 encoded and compressed every stack on the server thread to
 * split the letter into parts: 831 to 922 ms for a letter of 27 heavy stacks, at each READ (8 a second allowed) and after
 * every change to the list. Now the server thread only copies the letter (ItemStack copies share their immutable
 * component values) and one worker thread measures each stack once (MailWire.measure, kept for the letter's own stack,
 * so a letter is never measured twice) and splits the parts; the server thread sends them when they are ready.
 * Per window: one job at a time (asks while it runs fold into one more), no resend of the letter the window already has
 * (same stacks, text and courier) unless it asks again after RESEND_TICKS, and on average at most BYTES_PER_SECOND of
 * stacks (a send past it waits until the window's budget is back).
 */
public final class LetterSends {
    private LetterSends() {}

    /** a window's stacks a second, encoded bytes, on average, and the most it may save up: a player's letter (at most
     *  MailWire.PLAYER_LETTER_MAX) never waits; only a letter of tens of MB sent before 0.13.3 waits a few seconds after
     *  each change, so a client cannot have the server encode more than this for it */
    public static final int BYTES_PER_SECOND = 8_000_000, BUDGET_MAX = 32_000_000;
    /** the client asks again after 100 ticks without a part (MailScreen.containerTick): an ask for the letter it was
     *  sent less than this long ago is not answered again */
    public static final int RESEND_TICKS = 100;

    /** what a window got: the letter, its stacks by identity (a stack in a letter is never changed, only replaced), and
     *  its text, lore letter, slots and courier as sent */
    record Version(UUID id, ItemStack[] refs, String text, String loreLetter, int slots, CompoundTag courier) {
        boolean same(Version o) {
            if (o == null || !id.equals(o.id) || refs.length != o.refs.length || slots != o.slots) return false;
            for (int i = 0; i < refs.length; i++) if (refs[i] != o.refs[i]) return false;
            return text.equals(o.text) && loreLetter.equals(o.loreLetter) && courier.equals(o.courier);
        }
    }

    /** one READ's work: made on the server thread, built on the worker, sent on the server thread */
    static final class Job {
        final ServerPlayer p; final MailMenu m; final BlockPos pos; final Version v; final ItemStack[] copies;
        volatile List<MailLetter> parts; volatile long bytes; volatile Throwable error;
        Job(ServerPlayer p, MailMenu m, BlockPos pos, Version v, ItemStack[] copies) { this.p = p; this.m = m; this.pos = pos; this.v = v; this.copies = copies; }
    }

    /** a window's state (server thread only) */
    static final class Window {
        Job running, held;
        boolean again;
        Version last;
        long lastTick, budget = BUDGET_MAX, budgetTick;
    }

    private static final Map<MailMenu, Window> WINDOWS = new WeakHashMap<>();
    private static final List<Window> HELD = new ArrayList<>();
    /** each stack's measure, by the letter's own stack (identity: ItemStack has no equals); the worker writes it */
    private static final Map<ItemStack, MailWire.Measure> MEASURED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Drekki mail letters");
        t.setDaemon(true);
        return t;
    });

    /** tests: a player whose letters go here instead of the network (a mock player takes no payloads) */
    public static final Map<UUID, Consumer<MailLetter>> TEST_SINKS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register(IEventBus bus) {
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> { if (!HELD.isEmpty()) release(e.getServer()); });
        bus.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> { WINDOWS.clear(); HELD.clear(); MEASURED.clear(); });
    }

    static boolean takes(ServerPlayer p) { return TEST_SINKS.containsKey(p.getUUID()) || Ranch.takes(p, MailLetter.TYPE); }

    /**
     * The letter the player's window reads, to that window: asked (a READ) or after a change to the list. Server thread:
     * a few ItemStack copies, whatever the letter holds; the encoding and splitting run on the worker.
     */
    public static void request(ServerPlayer p, boolean asked) {
        if (!(p.containerMenu instanceof MailMenu m) || m.reading == null || !takes(p)) return;
        Letter l = MailData.get(p.server).get(m.reading);
        if (!MailData.shows(m.listOwner, l)) { m.reading = null; return; }
        Window w = WINDOWS.computeIfAbsent(m, k -> new Window());
        if (w.running != null || w.held != null) { w.again = true; return; }
        Version v = version(p.server, l);
        long now = p.server.getTickCount();
        if (v.same(w.last) && (!asked || now - w.lastTick < RESEND_TICKS)) return;  /* the window has it */
        Job j = new Job(p, m, m.pos, v, copies(v));
        w.running = j;
        MinecraftServer s = p.server;
        RegistryAccess reg = s.registryAccess();
        WORKER.execute(() -> {
            try { build(j, reg); } catch (Throwable e) { j.error = e; }
            s.execute(() -> done(j));
        });
    }

    /** the letter as a window would get it now: its stacks by identity, its text and courier within MailWire's limits */
    static Version version(MinecraftServer s, Letter l) {
        RegistryAccess reg = s.registryAccess();
        return new Version(l.id, l.items.toArray(new ItemStack[0]), MailWire.text(l.text, MailWire.json(l), MailWire.LETTER_TEXT, reg), l.loreLetter,
            l.items.size(), MailWire.courier(HouseCourier.courierOf(s, l), reg));
    }

    /** the parts (MailWire.parts), each stack measured once: by the letter's own stack (v.refs), on its copy */
    static void build(Job j, RegistryAccess reg) {
        ItemStack[] refs = j.v.refs;
        MailWire.Measure[] ms = new MailWire.Measure[refs.length];
        for (int i = 0; i < refs.length; i++) {
            if (refs[i].isEmpty()) continue;
            MailWire.Measure m = MEASURED.get(refs[i]);
            if (m == null) { m = MailWire.measure(i, j.copies[i], reg); MEASURED.put(refs[i], m); }
            ms[i] = m;
        }
        List<List<MailList.Icon>> parts = MailWire.parts(java.util.Arrays.asList(j.copies), i -> ms[i]);
        List<MailLetter> out = new ArrayList<>();
        long bytes = 0;
        for (int i = 0; i < parts.size(); i++) {
            for (MailList.Icon x : parts.get(i)) bytes += x.stack() == j.copies[x.slot()] ? ms[x.slot()].raw() : MailWire.SLOT_ICON_MAX;
            out.add(new MailLetter(j.pos, j.v.id, i, parts.size(), j.v.slots, j.v.text, j.v.loreLetter, j.v.courier, parts.get(i)));
        }
        j.bytes = bytes;
        j.parts = out;
    }

    /** a letter's parts at once, on the calling thread (tests, MailHeavyServer's measure, MailSyncs.letter) */
    static List<MailLetter> now(MinecraftServer s, BlockPos pos, Letter l) {
        Version v = version(s, l);
        Job j = new Job(null, null, pos, v, copies(v));
        build(j, s.registryAccess());
        return j.parts;
    }

    /** the letter's stacks as copies the worker may read while the server changes the letter */
    private static ItemStack[] copies(Version v) {
        ItemStack[] out = new ItemStack[v.refs.length];
        for (int i = 0; i < out.length; i++) out[i] = v.refs[i].isEmpty() ? ItemStack.EMPTY : v.refs[i].copy();
        return out;
    }

    /** the worker's job back on the server thread */
    private static void done(Job j) {
        Window w = WINDOWS.get(j.m);
        if (w == null || w.running != j) return;
        w.running = null;
        if (j.error != null) RancherCompanion.LOG.warn("[mail] letter {} could not be prepared for {}", j.v.id, j.p.getGameProfile().getName(), j.error);
        else if (fresh(j)) {
            if (budget(w, j.p.server.getTickCount()) < 0) { w.held = j; HELD.add(w); return; }
            send(w, j);
        }
        again(w, j.p);
    }

    /** sends that waited for their window's budget, once it is back */
    private static void release(MinecraftServer s) {
        long now = s.getTickCount();
        for (Window w : new ArrayList<>(HELD)) {
            Job j = w.held;
            if (j == null || j.p.hasDisconnected() || j.p.containerMenu != j.m) { w.held = null; HELD.remove(w); continue; }
            if (budget(w, now) < 0) continue;
            w.held = null;
            HELD.remove(w);
            if (fresh(j)) send(w, j);
            again(w, j.p);
        }
    }

    private static void again(Window w, ServerPlayer p) {
        if (!w.again) return;
        w.again = false;
        request(p, false);
    }

    /** the job still matches the window: the same player and window, reading that letter, whose stacks are unchanged */
    private static boolean fresh(Job j) {
        if (j.p.hasDisconnected() || j.p.containerMenu != j.m || !j.v.id.equals(j.m.reading)) return false;
        Letter l = MailData.get(j.p.server).get(j.v.id);
        if (!MailData.shows(j.m.listOwner, l) || l.items.size() != j.v.refs.length) return false;
        for (int i = 0; i < j.v.refs.length; i++) if (l.items.get(i) != j.v.refs[i]) return false;
        return true;
    }

    /** the window's budget now, refilled BYTES_PER_SECOND since it was last read */
    private static long budget(Window w, long now) {
        if (w.budgetTick == 0) w.budgetTick = now;
        w.budget = Math.min(BUDGET_MAX, w.budget + (now - w.budgetTick) * (BYTES_PER_SECOND / 20));
        w.budgetTick = now;
        return w.budget;
    }

    private static void send(Window w, Job j) {
        Consumer<MailLetter> sink = TEST_SINKS.get(j.p.getUUID());
        for (MailLetter part : j.parts) { if (sink != null) sink.accept(part); else PacketDistributor.sendToPlayer(j.p, part); }
        w.budget -= j.bytes;
        w.last = j.v;
        w.lastTick = j.p.server.getTickCount();
    }

    /** tests: no job of this player's window is queued, running or waiting */
    public static boolean idle(ServerPlayer p) {
        Window w = p.containerMenu instanceof MailMenu m ? WINDOWS.get(m) : null;
        return w == null || w.running == null && w.held == null && !w.again;
    }
}
