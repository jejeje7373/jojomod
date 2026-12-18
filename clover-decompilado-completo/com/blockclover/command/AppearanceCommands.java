package com.blockclover.command;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;

final class AppearanceCommands {
   private static final String OUTFIT = "outfit";
   private static final SuggestionProvider<CommandSourceStack> FIELDS = (context, builder) -> SharedSuggestionProvider.suggest(catalog().fieldIds(), builder);
   private static final SuggestionProvider<CommandSourceStack> OPTIONS = (context, builder) -> {
      AppearanceCatalog.Field field = catalog().field(StringArgumentType.getString(context, "field"));
      return SharedSuggestionProvider.suggest(field == null ? List.of() : field.optionIds(), builder);
   };
   private static final SuggestionProvider<CommandSourceStack> OUTFITS = (context, builder) -> {
      AppearanceCatalog.Field field = catalog().field("outfit");
      return SharedSuggestionProvider.suggest(field == null ? List.of() : field.optionIds(), builder);
   };

   private AppearanceCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> appearance() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                           "appearance"
                        )
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                     .then(
                        ((LiteralArgumentBuilder)Commands.literal("get")
                              .executes(
                                 context -> get((CommandSourceStack)context.getSource(), ((CommandSourceStack)context.getSource()).getPlayerOrException())
                              ))
                           .then(
                              Commands.argument("player", EntityArgument.player())
                                 .executes(context -> get((CommandSourceStack)context.getSource(), EntityArgument.getPlayer(context, "player")))
                           )
                     ))
                  .then(
                     Commands.literal("set")
                        .then(
                           Commands.argument("field", StringArgumentType.word())
                              .suggests(FIELDS)
                              .then(
                                 ((RequiredArgumentBuilder)Commands.argument("option", StringArgumentType.word())
                                       .suggests(OPTIONS)
                                       .executes(
                                          context -> set(
                                             context,
                                             StringArgumentType.getString(context, "field"),
                                             StringArgumentType.getString(context, "option"),
                                             self(context)
                                          )
                                       ))
                                    .then(
                                       Commands.argument("targets", EntityArgument.players())
                                          .executes(
                                             context -> set(
                                                context,
                                                StringArgumentType.getString(context, "field"),
                                                StringArgumentType.getString(context, "option"),
                                                EntityArgument.getPlayers(context, "targets")
                                             )
                                          )
                                    )
                              )
                        )
                  ))
               .then(
                  ((LiteralArgumentBuilder)Commands.literal("reset").executes(context -> reset(context, self(context))))
                     .then(
                        Commands.argument("targets", EntityArgument.players())
                           .executes(context -> reset(context, EntityArgument.getPlayers(context, "targets")))
                     )
               ))
            .then(
               Commands.literal("preset")
                  .then(
                     ((RequiredArgumentBuilder)Commands.argument("preset", StringArgumentType.word())
                           .suggests((context, builder) -> SharedSuggestionProvider.suggest(catalog().portraits().keySet(), builder))
                           .executes(context -> preset(context, self(context))))
                        .then(
                           Commands.argument("targets", EntityArgument.entities())
                              .executes(context -> preset(context, EntityArgument.getEntities(context, "targets")))
                        )
                  )
            ))
         .then(
            Commands.literal("outfit")
               .then(
                  ((RequiredArgumentBuilder)Commands.argument("outfit", StringArgumentType.word())
                        .suggests(OUTFITS)
                        .executes(context -> set(context, "outfit", StringArgumentType.getString(context, "outfit"), self(context))))
                     .then(
                        Commands.argument("targets", EntityArgument.players())
                           .executes(
                              context -> set(context, "outfit", StringArgumentType.getString(context, "outfit"), EntityArgument.getPlayers(context, "targets"))
                           )
                     )
               )
         );
   }

   private static Collection<ServerPlayer> self(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      return List.of(((CommandSourceStack)context.getSource()).getPlayerOrException());
   }

   private static int get(CommandSourceStack source, ServerPlayer player) {
      CloverAppearance stored = CloverAppearances.stored(player);
      CloverAppearance look = CloverAppearanceRules.effective(stored);
      List<Component> entries = new ArrayList<>();
      List<String> unknown = new ArrayList<>();

      for (AppearanceCatalog.Field field : catalog().fields()) {
         entries.add(Component.translatable("blockclover.command.appearance.entry", new Object[]{fieldName(field), optionName(field, look.get(field.id()))}));
         String saved = stored.get(field.id());
         if (saved != null && !saved.equals(look.get(field.id()))) {
            unknown.add(field.id() + "=" + (saved.isEmpty() ? "(none)" : saved));
         }
      }

      source.sendSuccess(
         () -> Component.translatable(
            "blockclover.command.appearance.get", new Object[]{player.getDisplayName(), ComponentUtils.formatList(entries, Component.literal(", "))}
         ),
         false
      );
      if (!unknown.isEmpty()) {
         source.sendSuccess(() -> Component.translatable("blockclover.command.appearance.get.unknown", new Object[]{String.join(", ", unknown)}), false);
      }

      return 1;
   }

   private static int set(CommandContext<CommandSourceStack> context, String fieldId, String optionId, Collection<ServerPlayer> players) {
      AppearanceCatalog.Field field = catalog().field(fieldId);
      if (field == null) {
         ((CommandSourceStack)context.getSource())
            .sendFailure(Component.translatable("blockclover.command.appearance.unknown_field", new Object[]{fieldId, String.join(", ", catalog().fieldIds())}));
         return 0;
      } else if (!field.hasOption(optionId)) {
         ((CommandSourceStack)context.getSource())
            .sendFailure(
               Component.translatable(
                  "blockclover.command.appearance.unknown_option", new Object[]{optionId, fieldName(field), String.join(", ", field.optionIds())}
               )
            );
         return 0;
      } else {
         for (ServerPlayer player : players) {
            CloverAppearances.choose(player, List.of(new CloverAppearanceRules.Choice(fieldId, optionId)));
            ((CommandSourceStack)context.getSource())
               .sendSuccess(
                  () -> Component.translatable(
                     "blockclover.command.appearance.set", new Object[]{player.getDisplayName(), fieldName(field), optionName(field, optionId)}
                  ),
                  true
               );
         }

         return players.size();
      }
   }

   private static int reset(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) {
      for (ServerPlayer player : players) {
         CloverAppearances.reset(player);
         ((CommandSourceStack)context.getSource())
            .sendSuccess(() -> Component.translatable("blockclover.command.appearance.reset", new Object[]{player.getDisplayName()}), true);
      }

      return players.size();
   }

   private static int preset(CommandContext<CommandSourceStack> context, Collection<? extends Entity> targets) {
      String id = StringArgumentType.getString(context, "preset");
      CloverAppearance look = catalog().portraits().get(id);
      if (look == null) {
         ((CommandSourceStack)context.getSource())
            .sendFailure(
               Component.translatable("blockclover.command.appearance.unknown_preset", new Object[]{id, String.join(", ", catalog().portraits().keySet())})
            );
         return 0;
      } else {
         for (Entity target : targets) {
            if (!(target instanceof Avatar)) {
               ((CommandSourceStack)context.getSource())
                  .sendFailure(Component.translatable("blockclover.command.appearance.preset_target", new Object[]{target.getDisplayName()}));
               return 0;
            }
         }

         Component name = Component.translatable("blockclover.appearance.preset." + id);

         for (Entity targetx : targets) {
            CloverAppearances.setLook((Avatar)targetx, look);
            ((CommandSourceStack)context.getSource())
               .sendSuccess(() -> Component.translatable("blockclover.command.appearance.preset", new Object[]{target.getDisplayName(), name}), true);
         }

         return targets.size();
      }
   }

   private static Component fieldName(AppearanceCatalog.Field field) {
      return Component.translatableWithFallback("blockclover.appearance.field." + field.id(), field.label());
   }

   private static Component optionName(AppearanceCatalog.Field field, String optionId) {
      AppearanceCatalog.Option option = field.option(optionId);
      return Component.translatableWithFallback("blockclover.appearance.option." + field.id() + "." + optionId, option == null ? optionId : option.label());
   }

   private static AppearanceCatalog catalog() {
      return AppearanceCatalog.get();
   }
}
