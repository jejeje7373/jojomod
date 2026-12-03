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
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
      } else {
         source.sendFailure(Component.literal("Escena desconocida: " + sceneArg + " (usa scene1 o scene2)"));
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
         && !"all".equalsIgnoreCase(targetScene)) {
         source.sendFailure(Component.literal("Valor invalido: " + targetScene + " (usa scene1, scene2 o all)"));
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
