package com.jojo.mod.command;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.race.RaceManager;
import com.jojo.mod.race.RaceType;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.tusk.TuskManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE
)
public final class JojoCommand {
   private JojoCommand() {
   }

   @SubscribeEvent
   public static void onRegisterCommands(RegisterCommandsEvent event) {
      CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
      dispatcher.register(root());
      dispatcher.register(testRaceFinaleCommand());
   }

   private static LiteralArgumentBuilder<CommandSourceStack> testRaceFinaleCommand() {
      return Commands.literal("test_race_finale")
         .requires(source -> source.hasPermission(2))
         .then(
            Commands.literal("debug")
               .executes(context -> executeDebugPreview(context.getSource()))
               .then(
                  Commands.literal("clear")
                     .executes(context -> {
                        try {
                           ServerPlayer player = context.getSource().getPlayerOrException();
                           com.jojo.mod.cinematic.RaceFinaleRouteDebug.clear(player);
                           context.getSource().sendSuccess(() -> Component.literal("Vista debug de ruta A* limpiada."), false);
                           return 1;
                        } catch (Exception ex) {
                           return 0;
                        }
                     })
               )
         )
         .then(
            Commands.argument("winner", StringArgumentType.word())
               .suggests((context, builder) -> {
                  for (ServerPlayer sp : context.getSource().getServer().getPlayerList().getPlayers()) {
                     builder.suggest(sp.getScoreboardName());
                  }
                  builder.suggest("Steve");
                  builder.suggest("Johnny");
                  builder.suggest("Gyro");
                  builder.suggest("Diego");
                  builder.suggest("Fuko");
                  builder.suggest("Yefri");
                  builder.suggest("Silas");
                  return builder.buildFuture();
               })
               .executes(
                  context -> executeTestRaceFinale(
                     context.getSource(),
                     StringArgumentType.getString(context, "winner"),
                     0.0F,
                     false
                  )
               )
               .then(
                  Commands.argument("segundos_inicio", FloatArgumentType.floatArg(0.0F, com.jojo.mod.cinematic.RaceFinaleTimeline.TOTAL_DURATION_SEC - 2.0F))
                     .suggests((context, builder) -> {
                        builder.suggest("0");
                        builder.suggest("125");
                        builder.suggest("165");
                        builder.suggest("195");
                        return builder.buildFuture();
                     })
                     .executes(
                        context -> executeTestRaceFinale(
                           context.getSource(),
                           StringArgumentType.getString(context, "winner"),
                           FloatArgumentType.getFloat(context, "segundos_inicio"),
                           false
                        )
                     )
                     .then(
                        Commands.argument("debug", BoolArgumentType.bool())
                           .executes(
                              context -> executeTestRaceFinale(
                                 context.getSource(),
                                 StringArgumentType.getString(context, "winner"),
                                 FloatArgumentType.getFloat(context, "segundos_inicio"),
                                 BoolArgumentType.getBool(context, "debug")
                              )
                           )
                     )
               )
         );
   }

   private static int executeDebugPreview(CommandSourceStack source) {
      try {
         ServerPlayer player = source.getPlayerOrException();
         Vec3 forward = player.getLookAngle().multiply(1.0, 0.0, 1.0);
         forward = forward.lengthSqr() > 1.0E-5 ? forward.normalize() : new Vec3(0.0, 0.0, 1.0);
         Vec3 rawGoal = player.position().add(forward.scale(180.0));
         com.jojo.mod.cinematic.RaceFinalePathfinder.PathResult res =
            com.jojo.mod.cinematic.RaceFinalePathfinder.findOptimalRoute(player.serverLevel(), player.position(), rawGoal);
         com.jojo.mod.cinematic.RaceFinaleRouteDebug.show(player, res.spline(), 600);
         source.sendSuccess(
            () -> Component.literal(
               String.format(
                  Locale.ROOT,
                  "Ruta A*+Spline calculada en %d ms | nodos=%d | waypoints=%d | longitud=%.1f b | meta=%s (visible 30s)",
                  res.computeMillis(),
                  res.rawNodeCount(),
                  res.spline().getControlPoints().size(),
                  res.spline().getTotalLength(),
                  res.reachedGoal() ? "OK" : (res.usedFallback() ? "FALLBACK" : "PARCIAL")
               )
            ),
            true
         );
         return 1;
      } catch (Exception ex) {
         source.sendFailure(Component.literal("No se pudo calcular la ruta debug: " + ex.getMessage()));
         return 0;
      }
   }

   private static int executeTestRaceFinale(CommandSourceStack source, String winnerName, float startSeconds, boolean debugMode) {
      try {
         ServerPlayer player = source.getPlayerOrException();
         String low = winnerName == null ? "" : winnerName.toLowerCase(Locale.ROOT);
         int slot = 0;
         if (low.contains("gyro")) {
            slot = 1;
         } else if (low.contains("diego")) {
            slot = 2;
         } else if (low.contains("fuko")) {
            slot = 3;
         } else if (low.contains("yefri") || low.contains("jefri")) {
            slot = 4;
         } else if (low.contains("silas")) {
            slot = 5;
         }
         Vec3 forward = player.getLookAngle().multiply(1.0, 0.0, 1.0);
         forward = forward.lengthSqr() > 1.0E-5 ? forward.normalize() : new Vec3(0.0, 0.0, 1.0);
         BlockPos finishBp = BlockPos.containing(
            player.getX() + forward.x * 180.0,
            player.getY(),
            player.getZ() + forward.z * 180.0
         );
         RaceCinematicManager.startRaceFinishCinematic(player, finishBp, winnerName, slot, startSeconds, true, debugMode);
         source.sendSuccess(
            () -> Component.literal("Iniciando /test_race_finale ganador='" + winnerName + "' desde " + startSeconds + "s" + (debugMode ? " [DEBUG RUTA]" : "")),
            true
         );
         return 1;
      } catch (Exception ex) {
         source.sendFailure(Component.literal("No se pudo iniciar la prueba: " + ex.getMessage()));
         return 0;
      }
   }

   private static LiteralArgumentBuilder<CommandSourceStack> root() {
      return Commands.literal("jojo")
         .requires(source -> source.hasPermission(2))
         .then(standCommands())
         .then(raceCommands())
         .then(cinematicCommands());
   }

   private static LiteralArgumentBuilder<CommandSourceStack> standCommands() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("stand")
            .then(
               Commands.literal("give")
                  .then(
                     Commands.argument("targets", EntityArgument.players())
                        .then(
                           Commands.argument("stand", StringArgumentType.word())
                              .suggests((context, builder) -> {
                                 for (StandType type : StandType.values()) {
                                    builder.suggest(type.id());
                                 }

                                 return builder.buildFuture();
                              })
                              .executes(
                                 context -> giveStand(
                                       (CommandSourceStack)context.getSource(),
                                       EntityArgument.getPlayers(context, "targets"),
                                       StringArgumentType.getString(context, "stand")
                                    )
                              )
                        )
                  )
            ))
         .then(
            ((LiteralArgumentBuilder)Commands.literal("remove")
                  .executes(context -> removeStand((CommandSourceStack)context.getSource(), List.of(((CommandSourceStack)context.getSource()).getPlayerOrException()))))
               .then(
                  Commands.argument("targets", EntityArgument.players())
                     .executes(context -> removeStand((CommandSourceStack)context.getSource(), EntityArgument.getPlayers(context, "targets")))
               )
         );
   }

   private static LiteralArgumentBuilder<CommandSourceStack> raceCommands() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("race")
            .then(
               Commands.literal("give")
                  .then(
                     Commands.argument("targets", EntityArgument.players())
                        .then(
                           Commands.argument("race", StringArgumentType.word())
                              .suggests((context, builder) -> {
                                 for (RaceType type : RaceType.values()) {
                                    builder.suggest(type.id());
                                 }

                                 return builder.buildFuture();
                              })
                              .executes(
                                 context -> giveRace(
                                       (CommandSourceStack)context.getSource(),
                                       EntityArgument.getPlayers(context, "targets"),
                                       StringArgumentType.getString(context, "race")
                                    )
                              )
                        )
                  )
            ))
         .then(
            ((LiteralArgumentBuilder)Commands.literal("remove")
                  .executes(context -> removeRace((CommandSourceStack)context.getSource(), List.of(((CommandSourceStack)context.getSource()).getPlayerOrException()))))
               .then(
                  Commands.argument("targets", EntityArgument.players())
                     .executes(context -> removeRace((CommandSourceStack)context.getSource(), EntityArgument.getPlayers(context, "targets")))
               )
         );
   }

   private static int giveStand(CommandSourceStack source, Collection<ServerPlayer> targets, String standId) {
      StandType type = StandType.byId(standId).orElse(null);
      if (type == null) {
         source.sendFailure(Component.literal("Unknown Stand: " + standId + " (available: " + standIdList() + ")"));
         return 0;
      } else {
         int configured = 0;

         for (ServerPlayer target : targets) {
            boolean combatModeBeforeGrant = CombatModeData.isCombatMode(target);
            if (type == StandType.TUSK) {
               RaceManager.grantRace(target, RaceType.SPIN);
               SpinManager.configureFullyUnlockedForCommand(target);
            }

            StandManager.grantStand(target, type);
            if (type == StandType.TUSK) {
               TuskManager.configureFullyUnlockedForCommand(target);
            }

            CombatModeData.setCombatMode(target, combatModeBeforeGrant);
            StandManager.syncClientPowerState(target);
            configured++;
            target.displayClientMessage(Component.literal("An administrator granted you the Stand \"" + type.displayName() + "\"."), false);
         }

         int finalConfigured = configured;
         source.sendSuccess(() -> Component.literal("Granted " + type.displayName() + " to " + finalConfigured + " player(s)."), true);
         return configured;
      }
   }

   private static int removeStand(CommandSourceStack source, Collection<ServerPlayer> targets) {
      int removed = 0;

      for (ServerPlayer target : targets) {
         if (StandManager.revokeStand(target)) {
            removed++;
            target.displayClientMessage(Component.literal("Your Stand has been removed."), false);
         }
      }

      int finalRemoved = removed;
      source.sendSuccess(() -> Component.literal("Removed Stands from " + finalRemoved + " of " + targets.size() + " requested player(s)."), true);
      return removed;
   }

   private static int giveRace(CommandSourceStack source, Collection<ServerPlayer> targets, String raceId) {
      RaceType race = RaceType.byId(raceId).orElse(null);
      if (race == null) {
         source.sendFailure(Component.literal("Unknown race: " + raceId + " (available: " + raceIdList() + ")"));
         return 0;
      } else {
         int configured = 0;

         for (ServerPlayer target : targets) {
            RaceManager.grantRace(target, race);
            if (race == RaceType.SPIN) {
               SpinManager.configureFullyUnlockedForCommand(target);
            }

            configured++;
            target.displayClientMessage(Component.literal("An administrator set your race to " + race.displayName() + "."), false);
         }

         int finalConfigured = configured;
         source.sendSuccess(() -> Component.literal("Set race to " + race.displayName() + " for " + finalConfigured + " player(s)."), true);
         return configured;
      }
   }

   private static int removeRace(CommandSourceStack source, Collection<ServerPlayer> targets) {
      int removed = 0;

      for (ServerPlayer target : targets) {
         if (RaceManager.removeRace(target)) {
            removed++;
            target.displayClientMessage(Component.literal("An administrator removed your race."), false);
         }
      }

      int finalRemoved = removed;
      source.sendSuccess(() -> Component.literal("Removed races from " + finalRemoved + " of " + targets.size() + " requested player(s)."), true);
      return removed;
   }

   private static String standIdList() {
      return Arrays.stream(StandType.values()).map(type -> type.id() + "=" + type.displayName()).collect(Collectors.joining(", "));
   }

   private static String raceIdList() {
      return Arrays.stream(RaceType.values()).map(type -> type.id() + "=" + type.displayName()).collect(Collectors.joining(", "));
   }

   private static LiteralArgumentBuilder<CommandSourceStack> cinematicCommands() {
      return Commands.literal("cinematic")
         .then(
            Commands.literal("trigger")
               .then(
                  Commands.argument("targets", EntityArgument.players())
                     .then(
                        Commands.argument("scene", StringArgumentType.word())
                           .suggests((context, builder) -> {
                              builder.suggest("scene1");
                              builder.suggest("scene2");
                              builder.suggest("race_start");
                              builder.suggest("race_finish");
                              builder.suggest("village_arrival");
                              builder.suggest("gyro_meet");
                              builder.suggest("silas_betrayal");
                              builder.suggest("start_village");
                              builder.suggest("tusk_act1");
                              builder.suggest("tusk_act2");
                              builder.suggest("tusk_act3");
                              return builder.buildFuture();
                           })
                           .executes(
                              context -> triggerCinematic(
                                 context.getSource(),
                                 EntityArgument.getPlayers(context, "targets"),
                                 StringArgumentType.getString(context, "scene")
                              )
                           )
                     )
               )
         )
         .then(
            Commands.literal("reset")
               .then(
                  Commands.argument("targets", EntityArgument.players())
                     .executes(context -> resetCinematics(context.getSource(), EntityArgument.getPlayers(context, "targets"), "all"))
                     .then(
                        Commands.argument("scene", StringArgumentType.word())
                           .suggests((context, builder) -> {
                              builder.suggest("scene1");
                              builder.suggest("scene2");
                              builder.suggest("race_start");
                              builder.suggest("race_finish");
                              builder.suggest("village_arrival");
                              builder.suggest("gyro_meet");
                              builder.suggest("silas_betrayal");
                              builder.suggest("start_village");
                              builder.suggest("tusk_act1");
                              builder.suggest("tusk_act2");
                              builder.suggest("tusk_act3");
                              builder.suggest("all");
                              return builder.buildFuture();
                           })
                           .executes(
                              context -> resetCinematics(
                                 context.getSource(),
                                 EntityArgument.getPlayers(context, "targets"),
                                 StringArgumentType.getString(context, "scene")
                              )
                           )
                     )
               )
         )
         .then(
            Commands.literal("stop")
               .executes(context -> stopCinematics(context.getSource(), List.of(context.getSource().getPlayerOrException())))
               .then(
                  Commands.argument("targets", EntityArgument.players())
                     .executes(context -> stopCinematics(context.getSource(), EntityArgument.getPlayers(context, "targets")))
               )
         )
         .then(
            Commands.literal("status")
               .executes(context -> statusCinematic(context.getSource(), context.getSource().getPlayerOrException()))
               .then(
                  Commands.argument("target", EntityArgument.player())
                     .executes(context -> statusCinematic(context.getSource(), EntityArgument.getPlayer(context, "target")))
               )
         );
   }

   private static int triggerCinematic(CommandSourceStack source, Collection<ServerPlayer> targets, String sceneArg) {
      RaceCinematicManager.SceneType scene;
      if ("scene1".equalsIgnoreCase(sceneArg) || "escena_aldea".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.SCENE_1;
      } else if ("scene2".equalsIgnoreCase(sceneArg) || "escena_hoguera".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.SCENE_2;
      } else if ("race_start".equalsIgnoreCase(sceneArg) || "scene3".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.RACE_START;
      } else if ("race_finish".equalsIgnoreCase(sceneArg) || "scene11".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.RACE_FINISH;
      } else if ("village_arrival".equalsIgnoreCase(sceneArg) || "scene4".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.VILLAGE_ARRIVAL;
      } else if ("gyro_meet".equalsIgnoreCase(sceneArg) || "scene5".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.GYRO_MEET;
      } else if ("silas_betrayal".equalsIgnoreCase(sceneArg) || "scene6".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.SILAS_BETRAYAL;
      } else if ("start_village".equalsIgnoreCase(sceneArg) || "scene7".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.START_VILLAGE_DISCOVERY;
      } else if ("tusk_act1".equalsIgnoreCase(sceneArg) || "scene10".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.TUSK_ACT1_EVOLUTION;
      } else if ("tusk_act2".equalsIgnoreCase(sceneArg) || "scene8".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.TUSK_ACT2_EVOLUTION;
      } else if ("tusk_act3".equalsIgnoreCase(sceneArg) || "scene9".equalsIgnoreCase(sceneArg)) {
         scene = RaceCinematicManager.SceneType.TUSK_ACT3_EVOLUTION;
      } else {
         source.sendFailure(Component.literal("Escena desconocida: " + sceneArg + " (usa scene1, scene2, race_start, race_finish, village_arrival, gyro_meet, silas_betrayal, start_village, tusk_act1, tusk_act2 o tusk_act3)"));
         return 0;
      }

      int triggered = 0;
      for (ServerPlayer target : targets) {
         RaceCinematicManager.forceStartScene(target, scene);
         triggered++;
      }

      int finalTriggered = triggered;
      source.sendSuccess(() -> Component.literal("Cinematica " + scene + " iniciada para " + finalTriggered + " jugador(es)."), true);
      return triggered;
   }

   private static int resetCinematics(CommandSourceStack source, Collection<ServerPlayer> targets, String targetScene) {
      if (!"scene1".equalsIgnoreCase(targetScene)
         && !"scene2".equalsIgnoreCase(targetScene)
         && !"race_start".equalsIgnoreCase(targetScene)
         && !"race_finish".equalsIgnoreCase(targetScene)
         && !"village_arrival".equalsIgnoreCase(targetScene)
         && !"gyro_meet".equalsIgnoreCase(targetScene)
         && !"silas_betrayal".equalsIgnoreCase(targetScene)
         && !"start_village".equalsIgnoreCase(targetScene)
         && !"tusk_act1".equalsIgnoreCase(targetScene)
         && !"tusk_act2".equalsIgnoreCase(targetScene)
         && !"tusk_act3".equalsIgnoreCase(targetScene)
         && !"all".equalsIgnoreCase(targetScene)) {
         source.sendFailure(Component.literal("Valor invalido: " + targetScene + " (usa scene1, scene2, race_start, race_finish, village_arrival, gyro_meet, silas_betrayal, start_village, tusk_act1, tusk_act2, tusk_act3 o all)"));
         return 0;
      }

      int resetCount = 0;
      for (ServerPlayer target : targets) {
         RaceCinematicManager.resetPlayerScenes(target, targetScene);
         resetCount++;
      }

      int finalCount = resetCount;
      source.sendSuccess(() -> Component.literal("Tags de cinematica (" + targetScene + ") reiniciados para " + finalCount + " jugador(es)."), true);
      return resetCount;
   }

   private static int stopCinematics(CommandSourceStack source, Collection<ServerPlayer> targets) {
      int stopped = 0;
      for (ServerPlayer target : targets) {
         if (RaceCinematicManager.abortCinematic(target)) {
            stopped++;
         }
      }

      int finalStopped = stopped;
      source.sendSuccess(() -> Component.literal("Cinematicas detenidas para " + finalStopped + " de " + targets.size() + " jugador(es)."), true);
      return stopped;
   }

   private static int statusCinematic(CommandSourceStack source, ServerPlayer target) {
      source.sendSuccess(() -> RaceCinematicManager.buildStatusMessage(target), false);
      return 1;
   }
}
