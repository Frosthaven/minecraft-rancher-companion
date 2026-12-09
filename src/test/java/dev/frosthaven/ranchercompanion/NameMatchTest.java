package dev.frosthaven.ranchercompanion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.frosthaven.ranchercompanion.look.NameMatch;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The name fields' suggestions (Lend, the mail's To): case-insensitive, starts first, then holds, at most max. */
class NameMatchTest {
    private static final List<String> NAMES = List.of("samwise", "Alex", "Sam", "alexis", "Basalt", "Rosa", "Sam");

    @Test
    void startsComeBeforeHoldsWhateverTheCase() {
        assertEquals(List.of("Sam", "samwise", "Basalt", "Rosa"), NameMatch.suggest(NAMES, "SA", 10));
        assertEquals(List.of("Alex", "alexis"), NameMatch.suggest(NAMES, "aLe", 10));
    }

    @Test
    void emptyTextListsEveryNameOnceAndMaxCuts() {
        assertEquals(List.of("Alex", "alexis", "Basalt", "Rosa", "Sam", "samwise"), NameMatch.suggest(NAMES, "", 10));
        assertEquals(List.of("Alex", "alexis"), NameMatch.suggest(NAMES, " ", 2));
        assertEquals(List.of(), NameMatch.suggest(NAMES, "zz", 10));
    }
}
