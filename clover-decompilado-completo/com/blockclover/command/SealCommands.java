package com.blockclover.command;

import com.blockclover.economy.Wallet;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

final class SealCommands {
   private static final String K = "blockclover.command.seals.";

   private SealCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> seals() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                        "seals"
                     )
                     .requires(Commands.hasPermission(Commands.LEVEL_ADMINS)))
                  .then(
                     Commands.literal("grant")
                        .then(
                           Commands.argument("player", GameProfileArgument.gameProfile())
                              .then(Commands.argument("amount", LongArgumentType.longArg(1L, 1000000000L)).executes(SealCommands::grant))
                        )
                  ))
               .then(
                  Commands.literal("take")
                     .then(
                        Commands.argument("player", EntityArgument.player())
                           .then(Commands.argument("amount", LongArgumentType.longArg(1L, 1000000000L)).executes(c -> correct(c, "take")))
                     )
               ))
            .then(
               Commands.literal("set")
                  .then(
                     Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("amount", LongArgumentType.longArg(0L, 1000000000L)).executes(c -> correct(c, "set")))
                  )
            ))
         .then(
            Commands.literal("balance")
               .then(Commands.argument("player", EntityArgument.player()).executes(c -> balance(c, EntityArgument.getPlayer(c, "player"))))
         );
   }

   private static int grant(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      long amount = LongArgumentType.getLong(c, "amount");
      int granted = 0;

      for (NameAndId target : GameProfileArgument.getGameProfiles(c, "player")) {
         boolean queued = Wallet.grantPremium(((CommandSourceStack)c.getSource()).getServer(), target.id(), amount, source(c), "") == Wallet.Grant.QUEUED;
         ((CommandSourceStack)c.getSource())
            .sendSuccess(
               () -> Component.translatable("blockclover.command.seals." + (queued ? "queued" : "granted"), new Object[]{amount, target.name()}), true
            );
         granted++;
      }

      return granted;
   }

   private static int correct(CommandContext<CommandSourceStack> c, String kind) throws CommandSyntaxException {
      ServerPlayer player = EntityArgument.getPlayer(c, "player");
      long amount = LongArgumentType.getLong(c, "amount");
      Wallet.correct(player, kind, kind.equals("take") ? Wallet.premium(player) - amount : amount, source(c));
      return balance(c, player);
   }

   private static String source(CommandContext<CommandSourceStack> c) {
      String name = ((CommandSourceStack)c.getSource()).getTextName();
      return name.substring(0, Math.min(64, name.length()));
   }

   private static int balance(CommandContext<CommandSourceStack> c, ServerPlayer player) {
      long premium = Wallet.premium(player);
      ((CommandSourceStack)c.getSource())
         .sendSuccess(() -> Component.translatable("blockclover.command.seals.balance", new Object[]{player.getDisplayName(), premium}), false);
      return (int)Math.min(2147483647L, premium);
   }
}
