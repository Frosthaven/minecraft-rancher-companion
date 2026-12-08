package dev.frosthaven.ranchercompanion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.frosthaven.ranchercompanion.mail.MailRules;
import org.junit.jupiter.api.Test;

/** The mail's rules (spec, Mail): minutes by Speed rank, the Inbox cap, the 7 days, a letter's text as kept. */
class MailRulesTest {
    @Test
    void speedRankGivesTheMinutes() {
        int[] want = {5, 4, 3, 2, 1};  /* D C B A S */
        for (int r = 0; r <= 4; r++) assertEquals(want[r] * 1200L, MailRules.deliveryTicks(r));
        assertEquals(5, MailRules.minutes(-3));  /* out of range: clamped */
        assertEquals(1, MailRules.minutes(9));
    }

    @Test
    void theInboxCapAndTheSevenDays() {
        assertTrue(MailRules.room(53));
        assertFalse(MailRules.room(54));
        long day = 24L * 60 * 60 * 1000;
        assertFalse(MailRules.expired(0, 7 * day - 1));
        assertTrue(MailRules.expired(0, 7 * day));
    }

    @Test
    void textLosesFormattingAndStopsAt256() {
        assertEquals("red bold", MailRules.clean("§cred §lbold"));
        assertEquals("a b", MailRules.clean(" a\nb \u0007"));
        String long300 = "x".repeat(300);
        assertEquals(256, MailRules.clean(long300).length());
        String emoji = "🐲".repeat(300);  /* whole code points: no half a character at the cut */
        assertEquals(256, MailRules.clean(emoji).codePointCount(0, MailRules.clean(emoji).length()));
    }
}
