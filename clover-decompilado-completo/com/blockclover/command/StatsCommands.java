package com.blockclover.command;

import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import com.blockclover.stats.TrainingRules;
import com.blockclover.stats.XpAwards;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

final class StatsCommands {
   private static final SuggestionProvider<CommandSourceStack> RACES = (context, builder) -> SharedSuggestionProvider.suggest(
      table().races().stream().map(StatsTable.Race::id), builder
   );
   private static final SuggestionProvider<CommandSourceStack> CLASSES = (context, builder) -> SharedSuggestionProvider.suggest(
      raceById(StringArgumentType.getString(context, "race")) == null
         ? List.of()
         : raceById(StringArgumentType.getString(context, "race")).classes().stream().map(StatsTable.RaceClass::id).toList(),
      builder
   );
   private static final SuggestionProvider<CommandSourceStack> GRIMOIRES = (context, builder) -> SharedSuggestionProvider.suggest(
      table().grimoires().stream().map(StatsTable.Grimoire::id), builder
   );
   private static final SuggestionProvider<CommandSourceStack> KINDS = (context, builder) -> SharedSuggestionProvider.suggest(
      table().xp().kinds().stream().map(StatsTable.Kind::id), builder
   );
   private static final SuggestionProvider<CommandSourceStack> STATS = (context, builder) -> SharedSuggestionProvider.suggest(
      Arrays.stream(Stat.values()).map(Stat::id), builder
   );
   private static final SuggestionProvider<CommandSourceStack> GATES = (context, builder) -> SharedSuggestionProvider.suggest(
      LevelHolds.levels(table()).stream().map(String::valueOf), builder
   );

   private StatsCommands() {
   }

   static LiteralArgumentBuilder<CommandSourceStack> stats() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                       "stats"
                                    )
                                    .then(
                                       ((LiteralArgumentBuilder)Commands.literal("show")
                                             .executes(
                                                context -> show(
                                                   (CommandSourceStack)context.getSource(), ((CommandSourceStack)context.getSource()).getPlayerOrException()
                                                )
                                             ))
                                          .then(
                                             Commands.argument("target", EntityArgument.player())
                                                .executes(context -> show((CommandSourceStack)context.getSource(), EntityArgument.getPlayer(context, "target")))
                                          )
                                    ))
                                 .then(
                                    Commands.literal("level")
                                       .then(
                                          targets()
                                             .then(
                                                Commands.argument("level", IntegerArgumentType.integer(1, table().maxLevel()))
                                                   .executes(context -> each(context, player -> {
                                                      CloverStats.setLevel(player, IntegerArgumentType.getInteger(context, "level"));
                                                      success(
                                                         context, "blockclover.command.stats.level", player.getDisplayName(), CloverStats.stats(player).level()
                                                      );
                                                   }))
                                             )
                                       )
                                 ))
                              .then(
                                 Commands.literal("xp")
                                    .then(
                                       targets()
                                          .then(
                                             Commands.argument("amount", LongArgumentType.longArg(0L, 1000000000000L))
                                                .executes(
                                                   context -> each(
                                                      context,
                                                      player -> {
                                                         long amount = LongArgumentType.getLong(context, "amount");
                                                         CloverStats.addXp(player, amount, false);
                                                         PlayerStats stats = CloverStats.stats(player);
                                                         success(
                                                            context,
                                                            "blockclover.command.stats.xp",
                                                            amount,
                                                            player.getDisplayName(),
                                                            stats.level(),
                                                            stats.xp(),
                                                            LevelRules.xpToNext(table(), stats.level())
                                                         );
                                                         if (held(stats)) {
                                                            success(context, "blockclover.command.stats.xp.held", player.getDisplayName(), stats.level());
                                                         }
                                                      }
                                                   )
                                                )
                                          )
                                    )
                              ))
                           .then(
                              Commands.literal("reroll")
                                 .then(
                                    targets()
                                       .executes(
                                          context -> each(
                                             context,
                                             player -> {
                                                StatRules.Roll roll = CloverStats.reroll(player);
                                                success(
                                                   context,
                                                   "blockclover.command.stats.reroll",
                                                   player.getDisplayName(),
                                                   raceName(roll.race()),
                                                   className(roll.cls()),
                                                   Math.round(1.0 / StatRules.rollOdds(table(), roll.race(), roll.cls()))
                                                );
                                             }
                                          )
                                       )
                                 )
                           ))
                        .then(
                           Commands.literal("race")
                              .then(
                                 targets()
                                    .then(
                                       Commands.argument("race", StringArgumentType.word())
                                          .suggests(RACES)
                                          .then(Commands.argument("class", StringArgumentType.word()).suggests(CLASSES).executes(StatsCommands::setRace))
                                    )
                              )
                        ))
                     .then(
                        Commands.literal("grimoire")
                           .then(
                              targets().then(Commands.argument("grimoire", StringArgumentType.word()).suggests(GRIMOIRES).executes(StatsCommands::setGrimoire))
                           )
                     ))
                  .then(
                     Commands.literal("train")
                        .then(
                           targets()
                              .then(
                                 Commands.argument("stat", StringArgumentType.word())
                                    .suggests(STATS)
                                    .then(Commands.argument("points", IntegerArgumentType.integer(1, 1000)).executes(StatsCommands::train))
                              )
                        )
                  ))
               .then(Commands.literal("resetpoints").then(targets().executes(context -> each(context, player -> {
                  CloverStats.resetPoints(player);
                  success(context, "blockclover.command.stats.resetpoints", player.getDisplayName(), CloverStats.stats(player).unspent(table()));
               })))))
            .then(
               Commands.literal("gate")
                  .then(
                     targets()
                        .then(
                           Commands.argument("level", IntegerArgumentType.integer(1, table().maxLevel()))
                              .suggests(GATES)
                              .then(Commands.argument("cleared", BoolArgumentType.bool()).executes(StatsCommands::setGate))
                        )
                  )
            ))
         .then(Commands.literal("mana").then(((RequiredArgumentBuilder)targets().then(Commands.literal("fill").executes(context -> each(context, player -> {
            CloverMana.fill(player);
            manaFeedback(context, player);
         })))).then(Commands.argument("value", DoubleArgumentType.doubleArg(0.0)).executes(context -> each(context, player -> {
            CloverMana.set(player, DoubleArgumentType.getDouble(context, "value"));
            manaFeedback(context, player);
         })))));
   }

   static LiteralArgumentBuilder<CommandSourceStack> enemy() {
      return (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("enemy")
         .then(
            Commands.argument("targets", EntityArgument.entities())
               .then(
                  ((RequiredArgumentBuilder)Commands.argument("level", IntegerArgumentType.integer(0, table().maxLevel() * 2))
                        .executes(context -> setEnemy(context, table().xp().kinds().get(0).id())))
                     .then(
                        Commands.argument("kind", StringArgumentType.word())
                           .suggests(KINDS)
                           .executes(context -> setEnemy(context, StringArgumentType.getString(context, "kind")))
                     )
               )
         );
   }

   private static int show(CommandSourceStack source, ServerPlayer player) {
      PlayerStats stats = CloverStats.stats(player);
      StatRules.Derived d = CloverStats.derived(player);
      source.sendSuccess(
         () -> Component.translatable(
            "blockclover.command.stats.show",
            new Object[]{
               player.getDisplayName(),
               d.level(),
               d.stage(),
               raceName(d.race()),
               className(d.cls()),
               Component.translatable("blockclover.grimoire." + d.grimoire())
            }
         ),
         false
      );
      source.sendSuccess(
         () -> Component.translatable(
            held(stats) ? "blockclover.command.stats.show.xp_held" : "blockclover.command.stats.show.xp",
            new Object[]{
               stats.xp(),
               LevelRules.xpToNext(table(), stats.level()),
               stats.unspent(table()),
               stats.trained().body(),
               stats.trained().power(),
               stats.trained().control()
            }
         ),
         false
      );
      source.sendSuccess(
         () -> Component.translatable(
            "blockclover.command.stats.show.numbers",
            new Object[]{
               fmt(player.getHealth()),
               fmt(d.health()),
               fmt(CloverMana.current(player)),
               fmt(d.mana()),
               fmt(d.regenActive()),
               fmt(d.regenResting()),
               fmt(d.meleeDamage()),
               fmt(d.spellDamage()),
               fmt(d.knockbackResist()),
               fmt(d.manaCost()),
               fmt(d.cooldown())
            }
         ),
         false
      );
      return 1;
   }

   private static int setRace(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      String race = StringArgumentType.getString(context, "race");
      String cls = StringArgumentType.getString(context, "class");
      StatsTable.Race found = raceById(race);
      if (found != null && !found.classes().stream().noneMatch(c -> c.id().equals(cls))) {
         return each(context, player -> {
            CloverStats.setRace(player, race, cls);
            success(context, "blockclover.command.stats.race", player.getDisplayName(), raceName(race), className(cls));
         });
      } else {
         ((CommandSourceStack)context.getSource()).sendFailure(Component.translatable("blockclover.command.stats.unknown_race", new Object[]{race, cls}));
         return 0;
      }
   }

   private static int setGrimoire(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      String grimoire = StringArgumentType.getString(context, "grimoire");
      if (table().grimoires().stream().noneMatch(g -> g.id().equals(grimoire))) {
         ((CommandSourceStack)context.getSource()).sendFailure(Component.translatable("blockclover.command.stats.unknown_grimoire", new Object[]{grimoire}));
         return 0;
      } else {
         return each(context, player -> {
            CloverStats.setGrimoire(player, grimoire);
            success(context, "blockclover.command.stats.grimoire", player.getDisplayName(), Component.translatable("blockclover.grimoire." + grimoire));
         });
      }
   }

   private static int train(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      Stat stat = Stat.byId(StringArgumentType.getString(context, "stat"));
      if (stat == null) {
         ((CommandSourceStack)context.getSource())
            .sendFailure(Component.translatable("blockclover.command.stats.unknown_stat", new Object[]{StringArgumentType.getString(context, "stat")}));
         return 0;
      } else {
         int points = IntegerArgumentType.getInteger(context, "points");
         int done = 0;

         for (ServerPlayer player : EntityArgument.getPlayers(context, "targets")) {
            TrainingRules.Result result = CloverStats.train(player, stat, points);
            if (result == TrainingRules.Result.OK) {
               done++;
               success(
                  context,
                  "blockclover.command.stats.train",
                  points,
                  Component.translatable("blockclover.stat." + stat.id()),
                  player.getDisplayName(),
                  CloverStats.stats(player).trained().get(stat)
               );
            } else {
               ((CommandSourceStack)context.getSource())
                  .sendFailure(
                     Component.translatable(
                        "blockclover.command.stats.train.refused",
                        new Object[]{
                           player.getDisplayName(), Component.translatable("blockclover.command.stats.train." + result.name().toLowerCase(Locale.ROOT))
                        }
                     )
                  );
            }
         }

         return done;
      }
   }

   private static int setGate(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      int level = IntegerArgumentType.getInteger(context, "level");
      boolean cleared = BoolArgumentType.getBool(context, "cleared");
      if (!LevelHolds.levels(table()).contains(level)) {
         ((CommandSourceStack)context.getSource())
            .sendFailure(Component.translatable("blockclover.command.stats.not_a_gate", new Object[]{level, LevelHolds.levels(table()).toString()}));
         return 0;
      } else {
         return each(
            context,
            player -> {
               CloverStats.setGate(player, level, cleared);
               success(
                  context,
                  cleared ? "blockclover.command.stats.gate.cleared" : "blockclover.command.stats.gate.closed",
                  level,
                  player.getDisplayName(),
                  CloverStats.stats(player).level()
               );
            }
         );
      }
   }

   private static int setEnemy(CommandContext<CommandSourceStack> context, String kind) throws CommandSyntaxException {
      int level = IntegerArgumentType.getInteger(context, "level");
      if (table().xp().kinds().stream().noneMatch(k -> k.id().equals(kind))) {
         ((CommandSourceStack)context.getSource()).sendFailure(Component.translatable("blockclover.command.enemy.unknown_kind", new Object[]{kind}));
         return 0;
      } else {
         int count = 0;

         for (Entity entity : EntityArgument.getEntities(context, "targets")) {
            if (entity instanceof LivingEntity living && XpAwards.setEnemy(living, level, kind)) {
               count++;
            }
         }

         if (count == 0) {
            ((CommandSourceStack)context.getSource()).sendFailure(Component.translatable("blockclover.command.enemy.none"));
            return 0;
         } else {
            int done = count;
            ((CommandSourceStack)context.getSource())
               .sendSuccess(
                  () -> level == 0
                     ? Component.translatable("blockclover.command.enemy.cleared", new Object[]{done})
                     : Component.translatable(
                        "blockclover.command.enemy.set", new Object[]{done, level, Component.translatable("blockclover.enemy_kind." + kind)}
                     ),
                  true
               );
            return count;
         }
      }
   }

   private static RequiredArgumentBuilder<CommandSourceStack, ?> targets() {
      return Commands.argument("targets", EntityArgument.players());
   }

   private static int each(CommandContext<CommandSourceStack> context, StatsCommands.PlayerAction action) throws CommandSyntaxException {
      Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "targets");

      for (ServerPlayer player : players) {
         action.run(player);
      }

      return players.size();
   }

   private static void success(CommandContext<CommandSourceStack> context, String key, Object... args) {
      ((CommandSourceStack)context.getSource()).sendSuccess(() -> Component.translatable(key, args), true);
   }

   private static void manaFeedback(CommandContext<CommandSourceStack> context, ServerPlayer player) {
      success(
         context,
         CloverMana.canCast(player) ? "blockclover.command.stats.mana" : "blockclover.command.stats.mana.exhausted",
         player.getDisplayName(),
         fmt(CloverMana.current(player)),
         fmt(CloverMana.max(player))
      );
   }

   private static boolean held(PlayerStats stats) {
      return LevelHolds.closedAt(table(), stats.level(), stats.gatesCleared()) && stats.xp() >= LevelRules.xpToNext(table(), stats.level());
   }

   private static Component raceName(String race) {
      return Component.translatable("blockclover.race." + race);
   }

   private static Component className(String cls) {
      return Component.translatable("blockclover.class." + cls);
   }

   @Nullable
   private static StatsTable.Race raceById(String id) {
      for (StatsTable.Race race : table().races()) {
         if (race.id().equals(id)) {
            return race;
         }
      }

      return null;
   }

   private static String fmt(double value) {
      return String.format(Locale.ROOT, "%.2f", value);
   }

   private static StatsTable table() {
      return CloverStats.table();
   }

   private interface PlayerAction {
      void run(ServerPlayer var1) throws CommandSyntaxException;
   }
}
