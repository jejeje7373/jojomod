package com.blockclover.command;

import com.blockclover.economy.StoreOrders;
import com.blockclover.economy.Wallet;
import com.blockclover.mixin.StoreNameCacheAccessor;
import com.blockclover.mixin.StoreProfileAccessor;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.util.UndashedUuid;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserNameToIdResolver;
import net.minecraft.server.rcon.RconConsoleSource;
import org.jspecify.annotations.Nullable;

final class StoreCommands {
   private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
   private static final Pattern ID = Pattern.compile("(?i)[a-f0-9]{32}|[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}");

   private StoreCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> store() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("store")
                  .requires(Commands.hasPermission(Commands.LEVEL_ADMINS).and(StoreCommands::operatorOrConsole)))
               .then(
                  Commands.literal("essence")
                     .then(player().then(Commands.argument("amount", LongArgumentType.longArg()).then(orderId().executes(c -> grant(c, false)))))
               ))
            .then(
               Commands.literal("pack")
                  .then(
                     player()
                        .then(
                           Commands.argument("pack", StringArgumentType.word())
                              .suggests((c, builder) -> SharedSuggestionProvider.suggest(StoreOrders.packIds(), builder))
                              .then(orderId().executes(c -> grant(c, true)))
                        )
                  )
            ))
         .then(
            Commands.literal("revoke")
               .then(
                  orderId()
                     .executes(
                        c -> reply(
                           (CommandSourceStack)c.getSource(),
                           StoreOrders.revoke(((CommandSourceStack)c.getSource()).getServer(), StringArgumentType.getString(c, "orderId"))
                        )
                     )
               )
         );
   }

   private static boolean operatorOrConsole(CommandSourceStack source) {
      ServerPlayer player = source.getPlayer();
      return source.source == source.getServer() || source.source instanceof RconConsoleSource || player != null && source.source == player.commandSource();
   }

   private static RequiredArgumentBuilder<CommandSourceStack, String> player() {
      return Commands.argument("player", StringArgumentType.word())
         .suggests((c, builder) -> SharedSuggestionProvider.suggest(((CommandSourceStack)c.getSource()).getOnlinePlayerNames(), builder));
   }

   private static RequiredArgumentBuilder<CommandSourceStack, String> orderId() {
      return Commands.argument("orderId", StringArgumentType.greedyString());
   }

   private static int grant(CommandContext<CommandSourceStack> context, boolean pack) {
      CommandSourceStack source = (CommandSourceStack)context.getSource();
      MinecraftServer server = source.getServer();
      String player = StringArgumentType.getString(context, "player");
      UUID id = target(player, name -> knownPlayer(server, name));
      if (id == null) {
         return reply(source, new StoreOrders.Reply(Wallet.Grant.REFUSED, Component.translatable("blockclover.command.store.unknown_player")));
      } else {
         String orderId = StringArgumentType.getString(context, "orderId");
         return reply(
            source,
            pack
               ? StoreOrders.pack(server, id, StringArgumentType.getString(context, "pack"), orderId)
               : StoreOrders.essence(server, id, LongArgumentType.getLong(context, "amount"), orderId)
         );
      }
   }

   @Nullable
   static UUID target(String player, Function<String, UUID> lookup) {
      if (ID.matcher(player).matches()) {
         return UndashedUuid.fromStringLenient(player);
      } else {
         return NAME.matcher(player).matches() ? lookup.apply(player) : null;
      }
   }

   @Nullable
   private static UUID knownPlayer(MinecraftServer server, String name) {
      ServerPlayer online = server.getPlayerList().getPlayerByName(name);
      return online != null ? online.getUUID() : cached(server.services().nameToIdCache(), name);
   }

   @Nullable
   static UUID cached(UserNameToIdResolver cache, String name) {
      if (cache instanceof StoreNameCacheAccessor names) {
         StoreProfileAccessor entry = names.blockclover$profilesByName().get(name.toLowerCase(Locale.ROOT));
         if (entry != null && entry.blockclover$expirationDate().getTime() > System.currentTimeMillis()) {
            NameAndId profile = entry.blockclover$nameAndId();
            return cache.get(profile.id()).filter(profile::equals).<UUID>map(NameAndId::id).orElse(null);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static int reply(CommandSourceStack source, StoreOrders.Reply result) {
      Component message = Component.literal(result.status().name() + " ").append(result.detail());
      if (result.status() == Wallet.Grant.REFUSED) {
         source.sendFailure(message);
         return 0;
      } else {
         source.sendSuccess(() -> message, false);
         return 1;
      }
   }
}
