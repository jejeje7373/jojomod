package com.blockclover.command;

import com.blockclover.admin.AdminEvents;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.Locale;
import java.util.function.UnaryOperator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class RerollCommands {
   private RerollCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> rerolls() {
      LiteralArgumentBuilder<CommandSourceStack> give = Commands.literal("give");

      for (RerollRules.Kind kind : RerollRules.Kind.values()) {
         give.then(
            Commands.literal(kind.name().toLowerCase(Locale.ROOT))
               .then(
                  Commands.argument("targets", EntityArgument.players())
                     .then(
                        Commands.argument("count", IntegerArgumentType.integer(-999, 999))
                           .executes(c -> change(c, s -> RerollRules.give(s, kind, IntegerArgumentType.getInteger(c, "count"))))
                     )
               )
         );
      }

      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                        "rerolls"
                     )
                     .then(give))
                  .then(
                     Commands.literal("bag")
                        .then(
                           Commands.argument("targets", EntityArgument.players())
                              .then(
                                 Commands.argument("owned", BoolArgumentType.bool())
                                    .executes(c -> change(c, s -> RerollRules.withBag(s, BoolArgumentType.getBool(c, "owned"))))
                              )
                        )
                  ))
               .then(
                  Commands.literal("slots")
                     .then(
                        Commands.argument("targets", EntityArgument.players())
                           .then(
                              Commands.argument("slots", IntegerArgumentType.integer(0, 6))
                                 .executes(c -> change(c, s -> RerollRules.withSlots(s, IntegerArgumentType.getInteger(c, "slots"))))
                           )
                     )
               ))
            .then(Commands.literal("reset").then(Commands.argument("targets", EntityArgument.players()).executes(c -> change(c, s -> RerollState.NONE)))))
         .then(
            ((LiteralArgumentBuilder)Commands.literal("show").executes(c -> show(c, ((CommandSourceStack)c.getSource()).getPlayerOrException())))
               .then(Commands.argument("target", EntityArgument.player()).executes(c -> show(c, EntityArgument.getPlayer(c, "target"))))
         );
   }

   private static int change(CommandContext<CommandSourceStack> c, UnaryOperator<RerollState> change) throws CommandSyntaxException {
      Collection<ServerPlayer> players = EntityArgument.getPlayers(c, "targets");

      for (ServerPlayer p : players) {
         RerollState before = CloverRerolls.of(p);
         RerollState result = change.apply(before);
         CloverRerolls.set(p, result);
         AdminEvents.adminRolls(p, before, result);
         show(c, p);
      }

      return players.size();
   }

   private static int show(CommandContext<CommandSourceStack> c, ServerPlayer p) {
      RerollState s = CloverRerolls.of(p);
      ((CommandSourceStack)c.getSource())
         .sendSuccess(
            () -> Component.translatable(
               "blockclover.command.rerolls.show",
               new Object[]{
                  p.getDisplayName(),
                  s.grimoire(),
                  s.race(),
                  s.status(),
                  s.bag() ? s.slots() + "/6" : "-",
                  String.join(", ", s.stored().stream().map(id -> id.isEmpty() ? "_" : id).toList()),
                  s.pending().isEmpty() ? "-" : s.pending()
               }
            ),
            true
         );
      return 1;
   }
}
