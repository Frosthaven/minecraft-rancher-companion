package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.net.AdventureNotes;
import dev.frosthaven.ranchercompanion.net.HatcheryModes;
import dev.frosthaven.ranchercompanion.net.HatcheryView.Row;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

/**
 * The hatchery's Check in on an employed drekki asks first (spec, "Drekki Adventure Board": recall): one at a job (Extra.JOB)
 * with a plain question; one away on a quest (Extra.ADVENTURING) with the warning that the whole party comes home and the
 * quest ends, naming the quest and the party (AdventureNotes). Any other Check in asks nothing.
 */
public final class RecallAsk {
    private RecallAsk() {}

    /** the last notes the server sent (with each hatchery view) */
    private static AdventureNotes notes;

    public static void accept(AdventureNotes n) { notes = n; }

    /** the note of a row's drekki at this hatchery, or null */
    static AdventureNotes.Note note(net.minecraft.core.BlockPos pos, java.util.UUID id) {
        AdventureNotes n = notes;
        if (n == null || !n.pos().equals(pos)) return null;
        for (AdventureNotes.Note x : n.rows()) if (x.id().equals(id)) return x;
        return null;
    }

    /** the dialog for a recall of this row, or null when it needs none (flags: HatcheryModes.Extra's) */
    static ConfirmBox of(HatcheryScreen s, Row r, Runnable recall) {
        int f = s.flagsOn(r.id());
        Component yes = Component.translatable("screen.rancher_companion.recall");
        if ((f & HatcheryModes.Extra.ADVENTURING) != 0) {
            AdventureNotes.Note n = note(s.view.pos(), r.id());
            List<ConfirmBox.Line> lines = new ArrayList<>();
            lines.add(new ConfirmBox.Line(Component.translatable("screen.rancher_companion.recall.quest_ends"), Art.WARN));
            if (n != null) {
                lines.add(new ConfirmBox.Line(Component.translatable("screen.rancher_companion.recall.quest", n.quest()), Art.DIM));
                lines.add(new ConfirmBox.Line(Component.translatable("screen.rancher_companion.recall.party", ComponentUtils.formatList(n.party(), Component.literal(", "))), Art.DIM));
            }
            return ConfirmBox.of(Component.translatable("screen.rancher_companion.recall.adventure", r.name()), lines, yes, recall);
        }
        if ((f & HatcheryModes.Extra.JOB) != 0)
            return ConfirmBox.of(Component.translatable("screen.rancher_companion.recall.job", r.name()),
                List.of(new ConfirmBox.Line(Component.translatable("screen.rancher_companion.recall.job_ends"), Art.DIM)), yes, recall);
        return null;
    }
}
