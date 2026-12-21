package dev.frosthaven.ranchercompanion.client;

import static dev.frosthaven.ranchercompanion.client.SelfTest.at;
import static dev.frosthaven.ranchercompanion.client.SelfTest.close;
import static dev.frosthaven.ranchercompanion.client.SelfTest.cmd;
import static dev.frosthaven.ranchercompanion.client.SelfTest.mc;
import static dev.frosthaven.ranchercompanion.client.SelfTest.quiet;
import static dev.frosthaven.ranchercompanion.client.SelfTest.stepUntil;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.ms;
import static dev.frosthaven.ranchercompanion.client.SelfTestMail.park;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.client.screen.MailScreen;
import dev.frosthaven.ranchercompanion.net.MailSync;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The heaviest mail on a dedicated server (0.13.2; ./gradlew runMailHeavyServer, then runMailHeavyClient, both hidden):
 * the server's /mailheavy command (MailHeavyServer) fills this player's Inbox with letters of 100-page books. With 5 such
 * player letters (0.13.1 disconnected its recipient here, every time) the window opens; a letter opens whole (its real
 * tooltip), one book is taken, then the rest at once, the letter deleted. Then 54 player letters and 200 quest reports of
 * 27 stacks (books and shulker boxes of books): the window opens, a report opens whole; a relog, and both again. With
 * -Drancher_companion.selftest.oldmail the game lacks 0.13.2's mail channels, as a 0.13.1 game: the server sends its old
 * list (54 letters a view, plain stacks) and the same steps pass on it. Each step logs PASS or FAIL with a screenshot;
 * a disconnect is a FAIL that stops the game.
 */
final class SelfTestMailHeavy {
    private SelfTestMailHeavy() {}

    static final boolean OLD = Boolean.getBoolean("rancher_companion.selftest.oldmail");
    /** the newest letters a view shows: 200, or 54 to a game without MailList */
    static final int SHOWN = OLD ? 54 : 200;

    static boolean online() { return mc().level != null && mc().getConnection() != null; }

    static int rows() { var m = ms(); return m == null || m.sync() == null ? -1 : (int) m.sync().letters().stream().filter(x -> x.in(MailSync.Mail.INBOX)).count(); }

    static MailSync.Mail open() {
        var m = ms();
        if (m == null || m.sync() == null || !m.viewName().equals("LETTER")) return null;
        return m.sync().letters().stream().filter(x -> x.id().equals(m.openId())).findFirst().orElse(null);
    }

    /** the open letter whole: its books real (their pages; plain stacks to an old game) */
    static boolean whole(int stacks) {
        MailSync.Mail l = open();
        if (l == null || !l.loaded() || l.stacks() != stacks) return false;
        long books = l.items().stream().filter(s -> s.is(Items.WRITTEN_BOOK)).count();
        long real = l.items().stream().filter(s -> s.has(DataComponents.WRITTEN_BOOK_CONTENT)).count();
        RancherCompanion.LOG.info("[selftest] heavy letter: {} stacks, {} books, {} with their pages", l.stacks(), books, real);
        return books > 0 && (OLD ? real == 0 : real == books);
    }

    static int books() { int n = 0; for (ItemStack s : mc().player.getInventory().items) if (s.is(Items.WRITTEN_BOOK)) n++; return n; }

    static void steps(BlockPos o) {
        SelfTestMail.mb = o.offset(0, 0, -3);
        quiet("heavy_setup", 40, () -> { cmd("save-off"); cmd("mailheavy clear"); cmd("clear @s"); cmd("setblock " + at(SelfTestMail.mb) + " rancher_companion:mailbox[facing=south]"); SelfTestMail.stand(); });
        /* five player letters of six books: 0.13.1's disconnect */
        quiet("heavy_fill_5", 60, () -> cmd("mailheavy player 5"));
        stepUntil("heavy_open_5", 40, 10, () -> { SelfTestMail.openBox(); park(); }, () -> online() && rows() == 5);
        stepUntil("heavy_letter_whole", 20, 15, () -> { ms().openFirst(); park(); }, () -> whole(6));
        stepUntil("heavy_tooltip", 10, 5, () -> SelfTestMail.hover("cell0"), () -> {
            var t = ms() == null ? null : ms().shownTip();
            String first = t == null || t.isEmpty() ? "" : t.get(0).getString();
            RancherCompanion.LOG.info("[selftest] heavy tooltip: {}", first);
            return OLD ? first.equals(Items.WRITTEN_BOOK.getDescription().getString()) : first.startsWith("Heavy");  /* the book's own title */
        });
        quiet("heavy_measure_5", 20, () -> cmd("mailheavy measure"));
        stepUntil("heavy_take_one", 20, 10, () -> { park(); ms().press("cell0"); }, () -> books() == 1 && open() != null && open().stacks() == 5);
        stepUntil("heavy_take_all", 20, 10, () -> { MailScreen.testShift = true; ms().press("cell1"); MailScreen.testShift = false; },
            () -> books() == 6 && open() != null && open().stacks() == 0);
        stepUntil("heavy_delete", 20, 10, () -> { park(); ms().press("action"); }, () -> online() && rows() == 4 && ms().viewName().equals("INBOX"));
        quiet("heavy_close_5", 10, () -> { close(); cmd("clear @s"); });
        /* the Inbox at its cap of player letters, and 200 quest reports of 27 stacks past it */
        quiet("heavy_fill_254", 200, () -> { cmd("mailheavy player 50"); cmd("mailheavy system 200"); });
        stepUntil("heavy_open_254", 40, 15, () -> { SelfTestMail.openBox(); park(); }, () -> online() && rows() == SHOWN);
        stepUntil("heavy_report_whole", 20, 30, () -> { ms().openFirst(); park(); }, () -> whole(27));
        quiet("heavy_measure_254", 20, () -> cmd("mailheavy measure"));
        /* a relog, and the same again */
        quiet("heavy_relog", 20, () -> {
            close();
            SelfTest.rejoin = System.getProperty("rancher_companion.selftest.server", "localhost:25578");
            mc().level.disconnect();
            mc().disconnect();
            mc().setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        });
        quiet("heavy_back", 100, SelfTestMail::stand);
        stepUntil("heavy_relog_open", 40, 15, () -> { SelfTestMail.openBox(); park(); }, () -> online() && rows() == SHOWN);
        stepUntil("heavy_relog_report_whole", 20, 30, () -> { ms().openFirst(); park(); }, () -> whole(27));
        quiet("heavy_clear", 20, () -> { close(); cmd("mailheavy clear"); cmd("clear @s"); cmd("save-on"); });
    }
}
