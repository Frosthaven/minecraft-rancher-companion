package dev.frosthaven.ranchercompanion.client;

/**
 * The self test's ear on the action bar: the reason of the last "hatch failed" line (its translation key), so a step
 * passes only on the server's refusal itself (Phase 3 review, finding 10: "no pup" alone passed when nothing happened).
 */
final class HatchRefusal {
    private HatchRefusal() {}

    private static volatile String last;
    private static boolean listening;

    /** listens from now on (once) and forgets the last refusal */
    static void reset() {
        last = null;
        if (listening) return;
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System e) -> {
            if (e.isOverlay() && e.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().equals("message.rancher_companion.hatch.failed") && t.getArgs().length > 0
                && t.getArgs()[0] instanceof net.minecraft.network.chat.Component why && why.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents w)
                last = w.getKey();
        });
    }

    /** the last refusal's reason key, e.g. message.rancher_companion.hatch.ceiling, or null */
    static String last() { return last; }
}
