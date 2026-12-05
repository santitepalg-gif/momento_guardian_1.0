package com.skullguardian;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.List;

/**
 * /skullguardian play [jugadores]          -> Guardian Calavera (OP)
 * /skullguardian momentorevil [jugadores]  -> Momento Revil (OP)
 * /skullguardian preview [jugadores]       -> vista previa de las 2 animaciones, una tras otra
 *                                             (sin argumentos: solo la ve quien lo escribe, no necesita OP)
 * /skullguardian stop [jugadores]          -> detiene la animacion y la musica en bucle
 * /skullguardian stopmomento [jugadores]    -> igual (para detener el Momento Revil, incluso despues de que acabe)
 *                                             (sin argumentos: solo a ti, no necesita OP; con jugadores: OP)
 */
@Mod.EventBusSubscriber(modid = SkullGuardianMod.MOD_ID)
public final class ModCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skullguardian")
                .then(withTargets("play", PlayAnimationPacket.MODE_GUARDIAN, "Guardian Calavera"))
                .then(withTargets("momentorevil", PlayAnimationPacket.MODE_MOMENTO, "Momento Revil"))
                .then(selfOrTargets("stop", PlayAnimationPacket.MODE_STOP, "detener"))
                .then(selfOrTargets("stopmomento", PlayAnimationPacket.MODE_STOP, "detener Momento Revil"))
                .then(Commands.literal("preview")
                        .executes(ctx -> run(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()),
                                PlayAnimationPacket.MODE_PREVIEW, "vista previa"))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .requires(src -> src.hasPermission(2))
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        PlayAnimationPacket.MODE_PREVIEW, "vista previa")))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> withTargets(
            String name, int mode, String label) {
        return Commands.literal(name)
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> run(ctx.getSource(), ctx.getSource().getServer().getPlayerList().getPlayers(), mode, label))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), mode, label)));
    }

    /** Sin argumentos afecta solo a quien lo escribe (cualquiera puede); con jugadores hace falta OP. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> selfOrTargets(
            String name, int mode, String label) {
        return Commands.literal(name)
                .executes(ctx -> run(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), mode, label))
                .then(Commands.argument("targets", EntityArgument.players())
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), mode, label)));
    }

    private static int run(CommandSourceStack source, Collection<ServerPlayer> targets, int mode, String label) {
        int sent = ModNetwork.play(targets, mode);
        source.sendSuccess(() -> Component.literal("Skull Guardian (" + label + "): enviado a " + sent + " jugador(es)."), true);
        return sent;
    }

    private ModCommands() {
    }
}
