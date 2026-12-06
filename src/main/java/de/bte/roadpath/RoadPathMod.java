package de.bte.roadpath;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLClipboard;

public final class RoadPathMod implements ClientModInitializer {
    private RoadJob job;
    private Object level;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("road")
                        .then(ClientCommands.literal("stop").executes(c -> {
                            job = null;
                            c.getSource().sendFeedback(Component.literal("[Road] Abgebrochen."));
                            return 1;
                        }))
                        .then(ClientCommands.literal("weiter").executes(c -> {
                            if (job != null) job.resume(now());
                            return 1;
                        }))
                        .then(ClientCommands.literal("nochmal").executes(c -> {
                            if (job != null) job.retry();
                            return 1;
                        }))
                        .then(ClientCommands.argument("block", StringArgumentType.greedyString())
                                .executes(c -> start(c.getSource(), StringArgumentType.getString(c, "block"))))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (job == null) return;
            if (client.player == null || client.level != level) { job = null; return; }
            job.tick(now());
            if (job.done()) job = null;
        });
    }

    private static long now() { return System.nanoTime() / 1_000_000; }

    private int start(FabricClientCommandSource source, String block) {
        Minecraft client = Minecraft.getInstance();
        if (job != null) {
            source.sendError(Component.literal("[Road] Läuft schon. Erst /road stop."));
            return 0;
        }
        try {
            var parsed = PathParser.parse(SDLClipboard.SDL_GetClipboardText());
            if (parsed.needsAxe() && !client.player.getMainHandItem().is(Items.WOODEN_AXE)) {
                source.sendError(Component.literal("[Road] Nimm die WorldEdit-Axt (Holzaxt) in die Hand."));
                return 0;
            }
            level = client.level;
            job = new RoadJob(new MinecraftGame(client), parsed.segments(), parsed.dashes(), block.trim());
            String what = parsed.dashes() ? parsed.segments().size() + " Striche" : parsed.pointCount() + " Punkte";
            source.sendFeedback(Component.literal("[Road] " + what + ". Bitte nicht bewegen. Abbruch: /road stop"));
            return 1;
        } catch (IllegalArgumentException e) {
            source.sendError(Component.literal("[Road] " + e.getMessage()));
            return 0;
        }
    }

    private record MinecraftGame(Minecraft client) implements RoadJob.Game {
        @Override
        public void command(String command) { client.player.connection.sendCommand(command); }

        @Override
        public double[] position() {
            LocalPlayer p = client.player;
            return new double[] { p.getX(), p.getY(), p.getZ() };
        }

        @Override
        public int[] ground(boolean click) {
            LocalPlayer p = client.player;
            if (click && !p.getMainHandItem().is(Items.WOODEN_AXE)) return null;
            // Ersten festen Block unter den Füßen suchen (Gras, Blumen usw. werden übersprungen)
            for (int down = 0; down <= 4; down++) {
                BlockPos pos = BlockPos.containing(p.getX(), p.getY() - 0.01 - down, p.getZ());
                if (client.level.getBlockState(pos).getCollisionShape(client.level, pos).isEmpty()) continue;
                if (click) {
                    Vec3 hit = new Vec3(p.getX(), pos.getY() + 1.0, p.getZ());
                    client.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, pos, false));
                }
                return new int[] { pos.getX(), pos.getY(), pos.getZ() };
            }
            return null;
        }

        @Override
        public void say(String message) { client.player.sendSystemMessage(Component.literal("[Road] " + message)); }
    }
}
