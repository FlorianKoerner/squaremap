package xyz.jpenilla.squaremap.fabric.command;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.checkerframework.framework.qual.DefaultQualifier;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.parser.ParserDescriptor;
import org.incendo.cloud.suggestion.BlockingSuggestionProvider;
import xyz.jpenilla.squaremap.common.command.Commander;
import xyz.jpenilla.squaremap.common.command.PlatformCommands;
import xyz.jpenilla.squaremap.common.command.PlayerCommander;

@DefaultQualifier(NonNull.class)
@Singleton
public final class FabricCommands implements PlatformCommands {
    @Inject
    private FabricCommands() {
    }

    @Override
    public CommandManager<Commander> createCommandManager() {
        return new FabricCommandManager();
    }

    @Override
    public ParserDescriptor<Commander, BlockPos> columnPosParser() {
        return ParserDescriptor.of(new ColumnParser(), BlockPos.class);
    }

    @Override
    public ParserDescriptor<Commander, ?> singlePlayerSelectorParser() {
        return ParserDescriptor.of(new OnlinePlayerParser(), ServerPlayer.class);
    }

    @Override
    public Optional<ServerPlayer> extractPlayer(final String argName, final CommandContext<Commander> context) {
        final Optional<ServerPlayer> named = context.optional(argName);
        if (named.isEmpty() && context.sender() instanceof PlayerCommander player) {
            return Optional.of(player.player());
        }
        return named;
    }

    /** Two whole numbers for x and z. A leading ~ counts from the position of the sender. */
    private static final class ColumnParser implements ArgumentParser<Commander, BlockPos> {
        @Override
        public ArgumentParseResult<BlockPos> parse(final CommandContext<Commander> context, final CommandInput input) {
            final var position = ((FabricCommander) context.sender()).stack().getPosition();
            final String x = input.readString();
            final String z = input.skipWhitespace().readString();
            try {
                return ArgumentParseResult.success(new BlockPos(coordinate(x, position.x), 0, coordinate(z, position.z)));
            } catch (final NumberFormatException ex) {
                return ArgumentParseResult.failure(new IllegalArgumentException("Expected two whole numbers: <x> <z>"));
            }
        }

        private static int coordinate(final String text, final double origin) {
            if (!text.startsWith("~")) {
                return Integer.parseInt(text);
            }
            final String offset = text.substring(1);
            return (int) Math.floor(origin) + (offset.isEmpty() ? 0 : Integer.parseInt(offset));
        }
    }

    /** The name of a player who is online, or @s for the sender. */
    private static final class OnlinePlayerParser implements ArgumentParser<Commander, ServerPlayer>, BlockingSuggestionProvider.Strings<Commander> {
        @Override
        public ArgumentParseResult<ServerPlayer> parse(final CommandContext<Commander> context, final CommandInput input) {
            final String name = input.readString();
            if (name.equals("@s") && context.sender() instanceof PlayerCommander self) {
                return ArgumentParseResult.success(self.player());
            }
            final @Nullable ServerPlayer player = online(context).stream()
                .filter(it -> it.getGameProfile().name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
            return player == null
                ? ArgumentParseResult.failure(new IllegalArgumentException("No player named '" + name + "' is online"))
                : ArgumentParseResult.success(player);
        }

        @Override
        public List<String> stringSuggestions(final CommandContext<Commander> context, final CommandInput input) {
            return online(context).stream().map(player -> player.getGameProfile().name()).toList();
        }

        private static List<ServerPlayer> online(final CommandContext<Commander> context) {
            return ((FabricCommander) context.sender()).stack().getServer().getPlayerList().getPlayers();
        }
    }
}
