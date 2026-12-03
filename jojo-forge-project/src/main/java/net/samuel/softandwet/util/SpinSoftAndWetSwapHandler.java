package net.samuel.softandwet.util;

import com.jojo.mod.spin.SpinData;
import dev.architectury.event.events.common.TickEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.component.player.CommonSpecComponent;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.samuel.softandwet.SoftAndWetServerConfig;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class SpinSoftAndWetSwapHandler {
   private static final ResourceLocation SPIN = new ResourceLocation("jcraft_spin", "spin");
   private static final ResourceLocation PARALYZED = new ResourceLocation("jcraft_additions", "paralyzed");
   private static final Set<UUID> ASSIGNED = new HashSet<>();
   private static boolean automaticChange;
   private static boolean commandAssignment;

   private SpinSoftAndWetSwapHandler() {
   }

   public static void init() {
      TickEvent.SERVER_PRE.register(SpinSoftAndWetSwapHandler::tick);
   }

   public static void onStandAssigned(ServerPlayer player, StandType type) {
      if (isCommandAssignment() && !automaticChange && isSoftAndWetType(type)) {
         if (!SoftAndWetServerConfig.DISABLE_GB.getValue() && SoftAndWetServerConfig.REQUIRE_SPIN_FOR_GB.getValue()) {
            CommonSpecComponent specs = JComponentPlatformUtils.getSpecData(player);
            if (type == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get()) {
               SpecType spin = (SpecType)JRegistries.SPEC_TYPE_REGISTRY.get(SPIN);
               if (spin == null) {
                  spin = (SpecType)JRegistries.SPEC_TYPE_REGISTRY.get(PARALYZED);
               }

               if (spin != null && specs.getType() != spin) {
                  specs.setType(spin);
               }
            } else if (hasSpinEquivalent(player)) {
               SpecType none = (SpecType)JRegistries.SPEC_TYPE_REGISTRY.get(new ResourceLocation("jcraft", "none"));
               if (none != null) {
                  specs.setType(none);
               }
            }

            ASSIGNED.add(player.getUUID());
         } else {
            ASSIGNED.add(player.getUUID());
         }
      }
   }

   public static void withCommandAssignment(Runnable assignment) {
      boolean previous = commandAssignment;
      commandAssignment = true;

      try {
         assignment.run();
      } finally {
         commandAssignment = previous;
      }
   }

   static boolean isCommandAssignment() {
      return commandAssignment;
   }

   public static boolean isSpinEquivalent(ResourceLocation id) {
      return SPIN.equals(id) || PARALYZED.equals(id);
   }

   private static boolean hasSpinEquivalent(ServerPlayer player) {
      if (SpinData.hasCompletedLesson(player, 1)) {
         return true;
      } else {
         JSpec spec = JUtils.getSpec(player);
         return spec != null && isSpinEquivalent(spec.getType().getId());
      }
   }

   private static void tick(MinecraftServer server) {
      for (ServerPlayer player : server.getPlayerList().getPlayers()) {
         CommonStandComponent component = JComponentPlatformUtils.getStandComponent(player);
         if (!isSoftAndWetType(component.getType())) {
            ASSIGNED.remove(player.getUUID());
         } else {
            StandType desired = StandEvolutionRules.useGoBeyond(
                  hasSpinEquivalent(player), SoftAndWetServerConfig.DISABLE_GB.getValue(), SoftAndWetServerConfig.REQUIRE_SPIN_FOR_GB.getValue()
               )
               ? (StandType)SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get()
               : (StandType)SoftAndWetRegistries.SOFT_AND_WET.get();
            StandEntity active = component.getStand();
            boolean force = ASSIGNED.remove(player.getUUID());
            boolean changeType = component.getType() != desired;
            boolean changeEntity = active != null && active.getStandType() != desired;
            if (!changeType && !changeEntity) {
               if (player.tickCount % 20 == 0) {
                  SoftAndWetAdvancements.obtained(player, desired);
               }
            } else if (force || active == null || active.getCurrentMove() == null || !active.getCurrentMove().preventsMoves()) {
               automaticChange = true;

               try {
                  component.setTypeAndSkin(desired, component.getSkin(), true);
                  SoftAndWetAdvancements.obtained(player, desired);
                  if (active != null) {
                     active.cancelMove();
                     active.discard();
                     component.setStand(null);
                     JCraft.summon(player.level(), player);
                  }
               } finally {
                  automaticChange = false;
               }
            }
         }
      }
   }

   public static boolean isSoftAndWetType(StandType type) {
      return type == SoftAndWetRegistries.SOFT_AND_WET.get() || type == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get();
   }

   public static void evolveFromFruit(ServerPlayer player) {
      CommonStandComponent component = JComponentPlatformUtils.getStandComponent(player);
      StandEntity active = component.getStand();
      if (active != null) {
         active.cancelMove();
         active.discard();
         component.setStand(null);
      }

      component.setTypeAndSkin((StandType)SoftAndWetRegistries.SOFT_AND_WET.get(), 0, false);
      SoftAndWetAdvancements.obtained(player, (StandType)SoftAndWetRegistries.SOFT_AND_WET.get());
      if (active != null) {
         JCraft.summon(player.level(), player);
      }
   }
}
