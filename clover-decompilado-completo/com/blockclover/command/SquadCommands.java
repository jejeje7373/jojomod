package com.blockclover.command;

import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.Squads;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class SquadCommands {
   private SquadCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> squad() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("squad")
               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
            .then(
               Commands.literal("set")
                  .then(
                     Commands.argument("targets", EntityArgument.players())
                        .then(
                           Commands.argument("squad", StringArgumentType.word())
                              .suggests(
                                 (context, builder) -> SharedSuggestionProvider.suggest(Stream.concat(Stream.of("none"), PlayerSquad.IDS.stream()), builder)
                              )
                              .executes(SquadCommands::set)
                        )
                  )
            ))
         .then(
            Commands.literal("robe")
               .then(
                  ((RequiredArgumentBuilder)Commands.argument("targets", EntityArgument.players())
                        .then(Commands.literal("on").executes(context -> robe(context, true))))
                     .then(Commands.literal("off").executes(context -> robe(context, false)))
               )
         );
   }

   private static int set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      String id = StringArgumentType.getString(context, "squad");
      Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");
      int changed = 0;

      for (ServerPlayer player : players) {
         if (!Squads.set(player, id) && !Squads.squad(player).equals(id.equals("none") ? "" : id)) {
            ((CommandSourceStack)context.getSource())
               .sendFailure(Component.translatable("blockclover.command.squad.unknown", new Object[]{id, String.join(", ", PlayerSquad.IDS)}));
            return 0;
         }

         changed++;
         ((CommandSourceStack)context.getSource())
            .sendSuccess(() -> Component.translatable("blockclover.command.squad.set", new Object[]{player.getDisplayName(), id}), true);
      }

      return changed;
   }

   private static int robe(CommandContext<CommandSourceStack> context, boolean show) throws CommandSyntaxException {
      Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");

      for (ServerPlayer player : players) {
         Squads.setShowRobe(player, show);
         ((CommandSourceStack)context.getSource())
            .sendSuccess(
               () -> Component.translatable(
                  show ? "blockclover.command.squad.robe.on" : "blockclover.command.squad.robe.off", new Object[]{player.getDisplayName()}
               ),
               true
            );
      }

      return players.size();
   }
}
