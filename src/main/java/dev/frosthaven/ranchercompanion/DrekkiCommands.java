package dev.frosthaven.ranchercompanion;

import com.mojang.brigadier.CommandDispatcher;
import dev.frosthaven.ranchercompanion.showcase.Showcase;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /drekki offer}: the chat offer's link (any player). {@code /drekki showcase} (operators): spawns the lineage
 *  and the animation groups in front of the player. {@code /drekki releases [player]} (operators): lifetime releases. */
final class DrekkiCommands {
    private DrekkiCommands() {}

    static void register(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("drekki")
            /* the chat offer's link: the checked-out drekki's screen on its Traits tab */
            .then(Commands.literal("offer").executes(ctx -> dev.frosthaven.ranchercompanion.trait.Traits.showOffer(ctx.getSource().getPlayerOrException())))
            /* lifetime release counts (0.11.6, spec "The Benefactor's repopulation letters"): the total and the top 10, or
               one player who joined this world (names from the mail's name map, never a web lookup) */
            .then(Commands.literal("releases").requires(s -> s.hasPermission(2))
                .executes(ctx -> {
                    var lines = dev.frosthaven.ranchercompanion.mail.Repopulation.totalLines(ctx.getSource().getServer(), 10);
                    for (String l : lines) ctx.getSource().sendSuccess(() -> Component.literal(l), false);
                    return lines.size();
                })
                .then(Commands.argument("player", com.mojang.brigadier.arguments.StringArgumentType.word())
                    .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                        dev.frosthaven.ranchercompanion.mail.MailData.get(ctx.getSource().getServer()).names(), b))
                    .executes(ctx -> {
                        String name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "player");
                        String line = dev.frosthaven.ranchercompanion.mail.Repopulation.playerLine(ctx.getSource().getServer(), name);
                        if (line == null) { ctx.getSource().sendFailure(Component.literal("No player named " + name + " has joined this world")); return 0; }
                        ctx.getSource().sendSuccess(() -> Component.literal(line), false);
                        return 1;
                    })))
            .then(Commands.literal("showcase").requires(s -> s.hasPermission(2)).executes(ctx -> {
                CommandSourceStack s = ctx.getSource();
                int n = Showcase.spawn(s.getLevel(), s.getPosition());
                s.sendSuccess(() -> Component.literal("Spawned " + n + " drekki"), true);
                return n;
            })));
    }
}
