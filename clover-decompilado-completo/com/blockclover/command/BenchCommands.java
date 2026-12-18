package com.blockclover.command;

import com.blockclover.bench.BenchRig;
import com.blockclover.network.BenchStartPayload;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

final class BenchCommands {
   private static final int MIN_SAMPLE_SECONDS = 5;

   private BenchCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> bench() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("bench")
            .then(
               Commands.literal("players")
                  .then(
                     ((RequiredArgumentBuilder)Commands.argument("count", IntegerArgumentType.integer(0, 100))
                           .executes(context -> players((CommandSourceStack)context.getSource(), IntegerArgumentType.getInteger(context, "count"), 10)))
                        .then(
                           ((RequiredArgumentBuilder)Commands.argument("distance", IntegerArgumentType.integer(1, 64))
                                 .executes(
                                    context -> players(
                                       (CommandSourceStack)context.getSource(),
                                       IntegerArgumentType.getInteger(context, "count"),
                                       IntegerArgumentType.getInteger(context, "distance")
                                    )
                                 ))
                              .then(
                                 ((RequiredArgumentBuilder)((RequiredArgumentBuilder)Commands.argument("seconds", IntegerArgumentType.integer(5, 120))
                                          .executes(context -> players(context, false)))
                                       .then(Commands.literal("same").executes(context -> players(context, false))))
                                    .then(Commands.literal("varied").executes(context -> players(context, true)))
                              )
                        )
                  )
            ))
         .then(
            Commands.literal("clear")
               .executes(
                  context -> {
                     int removed = BenchRig.clearAll(((CommandSourceStack)context.getSource()).getServer());
                     ((CommandSourceStack)context.getSource())
                        .sendSuccess(() -> Component.translatable("blockclover.command.bench.cleared", new Object[]{removed}), false);
                     return removed;
                  }
               )
         );
   }

   private static int players(CommandSourceStack source, int count, int distance) throws CommandSyntaxException {
      return players(source, count, distance, 20, false);
   }

   private static int players(CommandContext<CommandSourceStack> context, boolean variedLooks) throws CommandSyntaxException {
      return players(
         (CommandSourceStack)context.getSource(),
         IntegerArgumentType.getInteger(context, "count"),
         IntegerArgumentType.getInteger(context, "distance"),
         IntegerArgumentType.getInteger(context, "seconds"),
         variedLooks
      );
   }

   private static int players(CommandSourceStack source, int count, int distance, int seconds, boolean variedLooks) throws CommandSyntaxException {
      ServerPlayer player = source.getPlayerOrException();
      BenchRig.Placed placed = BenchRig.spawn(player, count, distance, variedLooks);
      PacketDistributor.sendToPlayer(player, new BenchStartPayload(placed.spawned(), distance, 5, seconds, variedLooks), new CustomPacketPayload[0]);
      source.sendSuccess(
         () -> Component.translatable("blockclover.command.bench.started", new Object[]{placed.spawned(), distance, placed.looks(), 5, seconds}), false
      );
      if (placed.spawned() < placed.requested()) {
         source.sendFailure(Component.translatable("blockclover.command.bench.partial", new Object[]{placed.spawned(), placed.requested()}));
      }

      return Math.max(1, placed.spawned());
   }
}
