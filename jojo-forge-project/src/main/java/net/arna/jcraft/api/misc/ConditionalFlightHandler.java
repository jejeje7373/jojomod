package net.arna.jcraft.api.misc;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.Client;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.events.common.TickEvent.Server;
import dev.architectury.platform.Platform;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.arna.jcraft.common.entity.stand.GEREntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import org.jetbrains.annotations.ApiStatus.Internal;

public class ConditionalFlightHandler {
   private static final List<ConditionalFlightHandler.FlightTracker> TRACKERS = new ArrayList<>();

   @Internal
   public static void init() {
      TickEvent.SERVER_POST.register((Server)server -> onTick(server.getPlayerList().getPlayers()));
      if (Platform.getEnv() == Dist.CLIENT) {
         ClientTickEvent.CLIENT_POST.register((Client)client -> {
            if (client.player != null) {
               onTick(List.of(client.player));
            }
         });
      }

      registerJCraftConditions();
   }

   private static void registerJCraftConditions() {
      addCondition(p -> JUtils.getStand(p) instanceof GEREntity, p -> {
         if (JUtils.getStand(p) instanceof GEREntity ger && ger.getFlightTime() > 0) {
            return true;
         }

         return false;
      });
   }

   public static void addCondition(Predicate<Player> shouldCheck, Predicate<Player> flightCondition) {
      TRACKERS.add(new ConditionalFlightHandler.FlightTracker(shouldCheck, flightCondition));
   }

   private static void onTick(Collection<? extends Player> players) {
      for (Player player : players) {
         boolean foundPositiveTracker = false;

         for (ConditionalFlightHandler.FlightTracker tracker : TRACKERS) {
            Boolean flightState = tracker.determineFlightState(player);
            if (flightState != null) {
               if (!flightState) {
                  tracker.markInactive(player);
               } else {
                  foundPositiveTracker = true;
                  tracker.markActive(player);
               }

               player.getAbilities().flying = foundPositiveTracker;
            }
         }
      }
   }

   private static class FlightTracker {
      private final Set<ServerPlayer> activeServerPlayers = Collections.newSetFromMap(new WeakHashMap<>());
      private final Set<Player> activeLocalPlayers = Collections.newSetFromMap(new WeakHashMap<>());
      private final Predicate<Player> shouldCheck;
      private final Predicate<Player> flightCondition;

      private FlightTracker(Predicate<Player> shouldCheck, Predicate<Player> flightCondition) {
         this.shouldCheck = shouldCheck;
         this.flightCondition = flightCondition;
      }

      public Boolean determineFlightState(Player player) {
         if (player.isCreative() || player.isSpectator()) {
            return null;
         } else if (!this.shouldCheck.test(player)) {
            return (player instanceof ServerPlayer ? this.activeServerPlayers : this.activeLocalPlayers).contains(player) ? false : null;
         } else {
            return this.flightCondition.test(player);
         }
      }

      public void markInactive(Player player) {
         if (player instanceof ServerPlayer) {
            this.activeServerPlayers.remove(player);
         } else {
            this.activeLocalPlayers.remove(player);
         }
      }

      public void markActive(Player player) {
         if (player instanceof ServerPlayer sp) {
            this.activeServerPlayers.add(sp);
         } else {
            this.activeLocalPlayers.add(player);
         }
      }
   }
}
