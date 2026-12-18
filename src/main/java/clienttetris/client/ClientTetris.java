package clienttetris.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public class ClientTetris implements ClientModInitializer {
    public static final TetrisConfig CONFIG = new TetrisConfig();

    /**
     * Set by the command, consumed on the next client tick. Opening a screen straight from a chat command
     * can get overwritten when the chat screen closes itself afterwards, so we defer by one tick.
     */
    private static boolean openRequested = false;

    @Override
    public void onInitializeClient() {
        CONFIG.load();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> CONFIG.save());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openRequested) {
                openRequested = false;
                client.setScreen(new TetrisScreen());
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            register(dispatcher, "clienttetris");
            register(dispatcher, "tetris");
        });
    }

    private static void register(CommandDispatcher<FabricClientCommandSource> d, String root) {
        LiteralArgumentBuilder<FabricClientCommandSource> cmd = ClientCommandManager.literal(root)
            .executes(ctx -> {
                openRequested = true;
                return 1;
            })
            .then(ClientCommandManager.literal("help").executes(ctx -> {
                reply(ctx.getSource(), Component.literal(
                    "/" + root + " to start a game\n"
                        + "/" + root + " level <1-15> to set the starting level\n"
                        + "/" + root + " ghost to toggle the ghost piece\n"
                        + "/" + root + " controls to toggle the on-screen key hints\n"
                        + "/" + root + " highscore to see your best score").withStyle(ChatFormatting.AQUA));
                return 1;
            }))
            .then(ClientCommandManager.literal("highscore").executes(ctx -> {
                reply(ctx.getSource(), Component.literal("Tetris high score: " + CONFIG.highScore)
                    .withStyle(ChatFormatting.GOLD));
                return 1;
            }))
            .then(ClientCommandManager.literal("ghost").executes(ctx -> {
                CONFIG.showGhost = !CONFIG.showGhost;
                CONFIG.save();
                reply(ctx.getSource(), Component.literal("Ghost piece " + (CONFIG.showGhost ? "on" : "off"))
                    .withStyle(ChatFormatting.YELLOW));
                return 1;
            }))
            .then(ClientCommandManager.literal("controls").executes(ctx -> {
                CONFIG.showControls = !CONFIG.showControls;
                CONFIG.save();
                reply(ctx.getSource(), Component.literal("Key hints " + (CONFIG.showControls ? "on" : "off"))
                    .withStyle(ChatFormatting.YELLOW));
                return 1;
            }))
            .then(ClientCommandManager.literal("level")
                .then(ClientCommandManager.argument("value", IntegerArgumentType.integer(1, 15)).executes(ctx -> {
                    CONFIG.startLevel = IntegerArgumentType.getInteger(ctx, "value");
                    CONFIG.save();
                    reply(ctx.getSource(), Component.literal("Starting level set to " + CONFIG.startLevel)
                        .withStyle(ChatFormatting.YELLOW));
                    return 1;
                })));
        d.register(cmd);
    }

    private static void reply(FabricClientCommandSource source, Component msg) {
        source.sendFeedback(msg);
    }
}
