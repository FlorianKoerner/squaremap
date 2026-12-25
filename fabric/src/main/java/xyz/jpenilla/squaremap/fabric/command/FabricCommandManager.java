package xyz.jpenilla.squaremap.fabric.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.framework.qual.DefaultQualifier;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.execution.ExecutionCoordinator;
import org.incendo.cloud.internal.CommandNode;
import org.incendo.cloud.internal.CommandRegistrationHandler;
import xyz.jpenilla.squaremap.common.command.Commander;

/**
 * Connects cloud to Minecraft without cloud-fabric, which does not support Minecraft 26.4 yet.
 *
 * <p>Minecraft only sees the command label and one argument with the remaining text. Cloud parses the text,
 * runs the command, and provides the suggestions. That leaves little here that depends on the Minecraft version.</p>
 */
@DefaultQualifier(NonNull.class)
final class FabricCommandManager extends CommandManager<Commander> {
    private static final String ARGUMENTS = "arguments";
    /** Who gets to see the command at all. Cloud checks the permission of each subcommand on top of that. */
    private static final Identifier VISIBLE = Identifier.fromNamespaceAndPath("squaremap", "command");

    FabricCommandManager() {
        super(ExecutionCoordinator.simpleCoordinator(), CommandRegistrationHandler.nullCommandRegistrationHandler());
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> this.registerLabels(dispatcher));
    }

    @Override
    public boolean hasPermission(final Commander sender, final String permission) {
        return permission.isEmpty() || sender.hasPermission(permission);
    }

    private void registerLabels(final CommandDispatcher<CommandSourceStack> dispatcher) {
        for (final CommandNode<Commander> root : this.commandTree().rootNodes()) {
            for (final String label : root.component().aliases()) {
                dispatcher.register(Commands.literal(label)
                    .requires(PermissionPredicates.require(VISIBLE, PermissionLevel.GAMEMASTERS))
                    .executes(ctx -> this.run(ctx.getSource(), label))
                    .then(Commands.argument(ARGUMENTS, StringArgument.greedyString())
                        .suggests(this.suggestions(label))
                        .executes(ctx -> this.run(ctx.getSource(), label + ' ' + StringArgument.getString(ctx, ARGUMENTS)))));
            }
        }
    }

    private int run(final CommandSourceStack source, final String input) {
        // Errors are reported to the sender by the handlers registered with the exception controller
        this.commandExecutor().executeCommand(FabricCommander.from(source), input);
        return com.mojang.brigadier.Command.SINGLE_SUCCESS;
    }

    /** Since 26.4 Minecraft wants its own kind of suggestions and passes the typing player instead of a command source. */
    private SuggestionProvider<CommandSourceStack> suggestions(final String label) {
        final ServerOnlyCustomSuggestion suggestions = (server, ctx, builder) -> {
            if (!(ctx.getSource().entity() instanceof final ServerPlayer player)) {
                return Suggestions.empty();
            }
            return server.submit(() -> this.suggest(player, builder, label)).thenCompose(Function.identity());
        };
        return suggestions.toBrigadier();
    }

    private CompletableFuture<Suggestions> suggest(final ServerPlayer player, final SuggestionsBuilder builder, final String label) {
        final String typed = builder.getRemaining();
        // Only the last word gets completed, everything before it stays
        final SuggestionsBuilder lastWord = builder.createOffset(builder.getStart() + typed.lastIndexOf(' ') + 1);
        return this.suggestionFactory().suggest(FabricCommander.from(player.createCommandSourceStack()), label + ' ' + typed)
            .thenApply(result -> {
                result.list().forEach(suggestion -> lastWord.suggest(suggestion.suggestion()));
                return lastWord.build();
            });
    }
}
