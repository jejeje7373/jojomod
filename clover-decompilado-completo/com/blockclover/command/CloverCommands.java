package com.blockclover.command;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.combat.telemetry.CombatTelemetry;
import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.performance.CloverPerformance;
import com.blockclover.quest.site.DynamicEncounterDirector;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.skill.SkillCommands;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.datafixers.util.Either;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jspecify.annotations.Nullable;

public final class CloverCommands {
   private CloverCommands() {
   }

   private static RequiredArgumentBuilder<CommandSourceStack, String> outcome() {
      return Commands.argument("outcome", StringArgumentType.word())
         .suggests(
            (context, builder) -> SharedSuggestionProvider.suggest(
               Stream.concat(Stream.of("3", "4", "5"), GrimoirePoolRules.pool().stream().map(GrimoirePoolRules.Entry::id)), builder
            )
         );
   }

   @Nullable
   private static Either<Integer, GrimoirePoolRules.Entry> book(CommandContext<CommandSourceStack> context) {
      String value = StringArgumentType.getString(context, "outcome");

      return switch (value) {
         case "3", "4", "5" -> Either.left(Integer.parseInt(value));
         default -> {
            GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(value);
            yield entry == null ? null : Either.right(entry);
         }
      };
   }

   private static int combatLogStatus(CommandContext<CommandSourceStack> context) {
      String key = CombatTelemetry.isEnabled() ? "blockclover.command.combatlog.on" : "blockclover.command.combatlog.off";
      ((CommandSourceStack)context.getSource())
         .sendSuccess(() -> Component.translatable(key, new Object[]{CombatTelemetry.logDirectory().toAbsolutePath().toString()}), false);
      return 1;
   }

   private static int unknown(CommandContext<CommandSourceStack> context) {
      ((CommandSourceStack)context.getSource())
         .sendFailure(
            Component.translatable(
               "blockclover.command.ceremony.unknown",
               new Object[]{String.join(", ", GrimoirePoolRules.pool().stream().map(GrimoirePoolRules.Entry::id).toList())}
            )
         );
      return 0;
   }

   private static Component bookName(String book) {
      GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(book);
      return entry == null ? Component.literal(book) : Component.translatable("item.blockclover." + entry.item());
   }

   public static void register(RegisterCommandsEvent event) {
      event.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                                                  "clover"
                                                               )
                                                               .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                                                            .then(
                                                               Commands.literal("version")
                                                                  .executes(
                                                                     context -> {
                                                                        String version = ModList.get()
                                                                           .getMods()
                                                                           .stream()
                                                                           .filter(mod -> mod.getModId().equals("blockclover"))
                                                                           .findFirst()
                                                                           .map(mod -> mod.getVersion().toString())
                                                                           .orElse("unknown");
                                                                        ((CommandSourceStack)context.getSource())
                                                                           .sendSuccess(
                                                                              () -> Component.translatable("blockclover.command.version", new Object[]{version}),
                                                                              false
                                                                           );
                                                                        return 1;
                                                                     }
                                                                  )
                                                            ))
                                                         .then(CloverPerformance.command()))
                                                      .then(CloverMapUpdates.command()))
                                                   .then(StatsCommands.stats()))
                                                .then(StatsCommands.enemy()))
                                             .then(RerollCommands.rerolls()))
                                          .then(SealCommands.seals()))
                                       .then(StoreCommands.store()))
                                    .then(AppearanceCommands.appearance()))
                                 .then(SquadCommands.squad()))
                              .then(
                                 ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("cutscene")
                                          .then(Commands.literal("revchi").executes(context -> {
                                             ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                             boolean ok = RevchiAmbushCutscene.start(player, true);
                                             if (!ok) {
                                                ((CommandSourceStack)context.getSource()).sendFailure(Component.literal("Revchi cutscene unavailable here."));
                                                return 0;
                                             } else {
                                                return 1;
                                             }
                                          })))
                                       .then(Commands.literal("overlook").executes(context -> {
                                          ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                          boolean ok = HageOverlookCutscene.start(player, true);
                                          if (!ok) {
                                             ((CommandSourceStack)context.getSource())
                                                .sendFailure(Component.literal("Hage Overlook cutscene unavailable here."));
                                             return 0;
                                          } else {
                                             return 1;
                                          }
                                       })))
                                    .then(Commands.literal("stop").executes(context -> {
                                       ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                       boolean stopped = RevchiAmbushCutscene.stopCommand(player) | HageOverlookCutscene.stopCommand(player);
                                       return stopped ? 1 : 0;
                                    }))
                              ))
                           .then(
                              ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("encounter")
                                             .then(
                                                Commands.literal("trigger")
                                                   .then(
                                                      Commands.argument("id", StringArgumentType.word())
                                                         .suggests(
                                                            (context, builder) -> SharedSuggestionProvider.suggest(
                                                               DynamicEncounterRules.roster().encounters().stream().map(DynamicEncounterRules.Encounter::id),
                                                               builder
                                                            )
                                                         )
                                                         .executes(context -> {
                                                            ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                                            String id = StringArgumentType.getString(context, "id");
                                                            boolean ok = DynamicEncounterDirector.forceTrigger(player, id);
                                                            if (!ok) {
                                                               ((CommandSourceStack)context.getSource())
                                                                  .sendFailure(Component.literal("Could not trigger encounter: " + id));
                                                               return 0;
                                                            } else {
                                                               ((CommandSourceStack)context.getSource())
                                                                  .sendSuccess(() -> Component.literal("Triggered encounter: " + id), false);
                                                               return 1;
                                                            }
                                                         })
                                                   )
                                             ))
                                          .then(
                                             Commands.literal("clear")
                                                .executes(
                                                   context -> {
                                                      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                                      boolean cleared = DynamicEncounterDirector.clearAllNear(player);
                                                      ((CommandSourceStack)context.getSource())
                                                         .sendSuccess(
                                                            () -> Component.literal(cleared ? "Cleared active encounter." : "No active encounter."), false
                                                         );
                                                      return cleared ? 1 : 0;
                                                   }
                                                )
                                          ))
                                       .then(Commands.literal("reset").executes(context -> {
                                          DynamicEncounterDirector.reset(((CommandSourceStack)context.getSource()).getPlayerOrException());
                                          ((CommandSourceStack)context.getSource()).sendSuccess(() -> Component.literal("Dynamic encounters reset."), false);
                                          return 1;
                                       })))
                                    .then(Commands.literal("status").executes(context -> {
                                       ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                       String status = DynamicEncounterDirector.status(player);
                                       ((CommandSourceStack)context.getSource()).sendSuccess(() -> Component.literal("Encounter " + status), false);
                                       return 1;
                                    })))
                                 .then(
                                    Commands.literal("mode")
                                       .then(
                                          Commands.argument("mode", StringArgumentType.word())
                                             .suggests((context, builder) -> SharedSuggestionProvider.suggest(Stream.of("normal", "quiet", "off"), builder))
                                             .executes(context -> {
                                                ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                                DynamicEncounterRules.Mode mode = DynamicEncounterRules.Mode.fromString(
                                                   StringArgumentType.getString(context, "mode")
                                                );
                                                DynamicEncounterDirector.setMode(player, mode);
                                                ((CommandSourceStack)context.getSource())
                                                   .sendSuccess(() -> Component.literal("Encounter mode set to " + mode.id), false);
                                                return 1;
                                             })
                                       )
                                 )
                           ))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("ceremony")
                                 .then(
                                    Commands.literal("preview")
                                       .then(
                                          outcome()
                                             .executes(
                                                context -> {
                                                   ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                                   Either<Integer, GrimoirePoolRules.Entry> book = book(context);
                                                   if (book == null) {
                                                      return unknown(context);
                                                   } else if (!(Boolean)book.map(
                                                      leaf -> CloverCeremony.preview(player, leaf), entry -> CloverCeremony.preview(player, entry)
                                                   )) {
                                                      ((CommandSourceStack)context.getSource())
                                                         .sendFailure(Component.translatable("blockclover.command.ceremony.busy"));
                                                      return 0;
                                                   } else {
                                                      Component name = bookName(CloverCeremony.snapshot(player).book());
                                                      ((CommandSourceStack)context.getSource())
                                                         .sendSuccess(
                                                            () -> Component.translatable("blockclover.command.ceremony.preview", new Object[]{name}), false
                                                         );
                                                      return 1;
                                                   }
                                                }
                                             )
                                       )
                                 ))
                              .then(
                                 Commands.literal("award")
                                    .then(
                                       outcome()
                                          .executes(
                                             context -> {
                                                ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
                                                Either<Integer, GrimoirePoolRules.Entry> book = book(context);
                                                if (book == null) {
                                                   return unknown(context);
                                                } else {
                                                   CloverCeremony.AwardResult result = (CloverCeremony.AwardResult)book.map(
                                                      leaf -> CloverCeremony.award(player, leaf), entry -> CloverCeremony.award(player, entry)
                                                   );
                                                   if (result != CloverCeremony.AwardResult.ARMED) {
                                                      String error = result.name().toLowerCase(Locale.ROOT);
                                                      ((CommandSourceStack)context.getSource())
                                                         .sendFailure(Component.translatable("blockclover.command.ceremony.award." + error));
                                                      return 0;
                                                   } else {
                                                      CeremonyStatePayload state = CloverCeremony.snapshot(player);
                                                      String next = state.spoken() ? "place" : "talk";
                                                      Component name = bookName(state.book());
                                                      ((CommandSourceStack)context.getSource())
                                                         .sendSuccess(
                                                            () -> Component.translatable("blockclover.command.ceremony.award." + next, new Object[]{name}),
                                                            false
                                                         );
                                                      return 1;
                                                   }
                                                }
                                             }
                                          )
                                    )
                              )
                        ))
                     .then(
                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("combatlog")
                                    .then(Commands.literal("status").executes(CloverCommands::combatLogStatus)))
                                 .then(Commands.literal("on").executes(context -> {
                                    CombatTelemetry.setRuntimeOverride(true);
                                    return combatLogStatus(context);
                                 })))
                              .then(Commands.literal("off").executes(context -> {
                                 CombatTelemetry.setRuntimeOverride(false);
                                 return combatLogStatus(context);
                              })))
                           .then(Commands.literal("default").executes(context -> {
                              CombatTelemetry.setRuntimeOverride(null);
                              ((CommandSourceStack)context.getSource())
                                 .sendSuccess(() -> Component.translatable("blockclover.command.combatlog.default"), false);
                              return 1;
                           }))
                     ))
                  .then(SkillCommands.skill()))
               .then(BenchCommands.bench())
         );
   }
}
