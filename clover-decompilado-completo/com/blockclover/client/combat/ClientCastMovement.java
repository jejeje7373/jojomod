package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientPageCast;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.magic.CloverCastMobility;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.magic.HeathSkillRules;
import com.blockclover.magic.MagnaSkillRules;
import com.blockclover.magic.MarsSkillRules;
import com.blockclover.magic.MimosaSkillRules;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.magic.SekkeSkillRules;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class ClientCastMovement {
   private static LocalPlayer owner;
   private static double factor = 1.0;
   private static float inputScale = 1.0F;

   private ClientCastMovement() {
   }

   public static boolean windJumpLocked(LocalPlayer player) {
      long now = player.level().getGameTime();
      CastStartPayload cast = player.isAlive() ? ClientCasts.active(player.getId(), now) : null;
      if (cast != null && CloverYunoKit.isPage(cast.moveId())) {
         long age = Math.max(0L, now - cast.startTick());
         return CloverYunoKit.jumpLocked(cast.moveId(), age, yunoSkills(player, cast.startTick()));
      } else {
         return false;
      }
   }

   public static boolean windSprintLocked(LocalPlayer player) {
      long now = player.level().getGameTime();
      CastStartPayload cast = player.isAlive() ? ClientCasts.active(player.getId(), now) : null;
      return cast != null && CloverYunoKit.isPage(cast.moveId())
         ? CloverYunoKit.sprintLocked(cast.moveId(), Math.max(0L, now - cast.startTick()), yunoSkills(player, cast.startTick()))
         : false;
   }

   public static YunoSkillRules.Resolved yunoSkills(LocalPlayer player, long startTick) {
      if (!ClientSkills.enabled()) {
         return YunoSkillRules.Resolved.EMPTY;
      } else {
         SkillBuild build = startTick >= 0L ? ClientSkills.ofCast(player.getId(), CloverSkills.castId(startTick)) : SkillBuild.EMPTY;
         return YunoSkillRules.Resolved.of(build.isEmpty() ? ClientSkills.own() : build);
      }
   }

   public static double update(LocalPlayer player) {
      long now = player.level().getGameTime();
      CastStartPayload cast = player.isAlive() ? ClientCasts.active(player.getId(), now) : null;
      String move = cast == null ? null : cast.moveId();
      double next = cast == null ? 1.0 : speed(player, move, Math.max(0L, now - cast.startTick()), cast.startTick());
      String pending = ClientPageCast.pendingMove(player);
      double requested = pending == null ? 1.0 : speed(player, pending, Math.max(0L, now - ClientPageCast.requestedAt()), -1L);
      if (requested < next) {
         move = pending;
         next = requested;
      }

      CloverCastMobility.Page page = CloverCastMobility.page(move);
      AttributeInstance walking = player.getAttribute(Attributes.MOVEMENT_SPEED);
      AttributeModifier modifier = next < 1.0 && walking != null && page != null ? walking.getModifier(page.modifier()) : null;
      double applied = modifier == null ? 1.0 : 1.0 + modifier.amount();
      inputScale = next == 0.0 ? 0.0F : (applied > next ? (float)(next / applied) : 1.0F);
      double previous = owner == player ? factor : 1.0;
      if (next < previous && !player.isPassenger()) {
         Vec3 velocity = player.getDeltaMovement();
         double brake = next / previous;
         player.setDeltaMovement(velocity.x * brake, velocity.y, velocity.z * brake);
      }

      owner = player;
      factor = next;
      return next;
   }

   private static double speed(LocalPlayer player, String move, long age, long startTick) {
      CloverCastMobility.Page page = CloverCastMobility.page(move);
      if (page == null) {
         return swordSpeed(player, move, age);
      } else if (serverControlsMovement(move, age)) {
         return 1.0;
      } else {
         double base = page.speed(age);
         if (!ClientSkills.enabled()) {
            return base;
         } else {
            SkillBuild build = startTick >= 0L ? ClientSkills.ofCast(player.getId(), CloverSkills.castId(startTick)) : SkillBuild.EMPTY;
            if (build.isEmpty()) {
               build = ClientSkills.own();
            }

            if ("noelle_sea_dragons_waterball".equals(move) && base > 0.0 && base < 1.0) {
               float synced = CloverNoelleStatus.of(player).castSpeed();
               return startTick >= 0L && synced > 0.0F && synced < 1.0F ? Math.max(base, (double)synced) : NoelleSkillRules.waterballWalkFactor(base, build);
            } else {
               if ("mimosa_flower_of_truth".equals(move)) {
                  CloverMimosaKit.Page truthPage = CloverMimosaKit.page(move);
                  if (truthPage != null) {
                     for (CloverMimosaKit.Window w0 : truthPage.motion()) {
                        CloverMimosaKit.Window w = MimosaSkillRules.truthWindow(build, w0);
                        if (!w.held() && age >= w.from() && age < w.to()) {
                           return w.factor();
                        }
                     }

                     return 1.0;
                  }
               }

               if (CloverLotusKit.isPage(move)) {
                  return CloverLotusKit.speed(move, age, build);
               } else if ("magna_exploding_buckshot".equals(move) && base > 0.0 && base < 1.0) {
                  float synced = CloverMagnaStatus.of(player).castSpeed();
                  return startTick >= 0L && synced > 0.0F && synced < 1.0F
                     ? Math.max(base, (double)synced)
                     : MagnaSkillRules.buckshotWalk(base, MagnaSkillRules.of(build)).factor();
               } else if (CloverYunoKit.isPage(move)) {
                  return CloverYunoKit.speed(move, (double)age, YunoSkillRules.Resolved.of(build));
               } else if ("mars_nemean_armor".equals(move) && base > 0.0 && base < 1.0) {
                  return MarsSkillRules.armorFormWalkFactor(base, build);
               } else if ("heath_ground_freeze".equals(move) && base > 0.0 && base < 1.0) {
                  return HeathSkillRules.heldStampFactor(build, move, (int)age, base);
               } else if ("revchi_iron_chain_binding".equals(move) || "revchi_pitless_viper".equals(move)) {
                  double revchi = CloverRevchiKit.speed(move, age, build);
                  float synced = CloverRevchiStatus.of(player).castSpeed();
                  return startTick >= 0L && revchi > 0.0 && synced > revchi && synced <= revchi * 1.3F ? synced : revchi;
               } else {
                  return "sekke_poison_lizard".equals(move) && base > 0.0 && base < 1.0 ? SekkeSkillRules.lizardWindupFactor(base, build) : base;
               }
            }
         }
      }
   }

   private static boolean serverControlsMovement(String move, long age) {
      if ("magna_flame_rope_binding".equals(move)) {
         return age >= CloverMagnaKit.page(move).catchTick();
      } else if ("lotus_bustling_lazy_vehicle".equals(move) || "lotus_degenerate_kings_smoke_prison".equals(move)) {
         return age >= CloverLotusKit.page(move).commit();
      } else {
         return "sekke_shooting_star".equals(move) ? age >= CloverSekkeKit.page(move).ride().launch() : false;
      }
   }

   static double swordSpeed(LocalPlayer player, String move, long age) {
      if (move == null) {
         return 1.0;
      } else {
         long now = player.level().getGameTime();
         ClientModes.Mode mode = ClientModes.get(player.getId(), now);
         if (mode != null && mode.phase(now) == ClientModes.Phase.HELD) {
            CloverSwordAbility ability = CloverSwordAbility.of(move);
            if (ability != null && ability.requiresMode().equals(mode.state().moveId())) {
               double holdUntil = "check".equals(ability.kind()) ? 14.0 : ability.arrival();
               return age < holdUntil ? 0.0 : 1.0;
            } else {
               return 1.0;
            }
         } else {
            return 1.0;
         }
      }
   }

   public static Vec2 travelInput(LocalPlayer player, Vec2 input) {
      Vec2 scaled = owner == player && inputScale < 1.0F ? input.scale(inputScale) : input;
      return ClientSkills.enabled() ? ClientLotusEffects.applyLotusMovementInput(player, scaled) : scaled;
   }

   public static void clear() {
      owner = null;
      inputScale = 1.0F;
      factor = 1.0;
   }
}
