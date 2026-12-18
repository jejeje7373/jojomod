package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckMelee;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverDodgePayload;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientDodgePose {
   private static boolean checkingCasts;

   private ClientDodgePose() {
   }

   @Nullable
   static ClientSwordLocomotion.Frame sample(AbstractClientPlayer player, float partial, @Nullable ClientSwordLocomotion.Frame action) {
      double now = now(player, partial);
      CloverDodgePayload dodge = active(player, partial, now);
      if (dodge == null) {
         return action;
      } else {
         double age = ClientDodge.age(player, dodge, partial);
         ComboOneMotion.DodgeTake take = ComboOneMotion.dodgeTake(dodge.strafe(), dodge.forward());
         boolean boots = CloverLuckStatus.of(player).boots();
         if (boots && age >= dodge.travelTicks()) {
            return action;
         } else {
            double seconds = boots ? bootsDodgeSeconds(take, dodge, age) : take.seconds(age);
            double frame = seconds * 60.0;
            ClientSwordLocomotion.Frame base = action;
            if (action == null) {
               base = ClientMeleeLocomotion.sampleForRender(player, partial);
            }

            if (base == null) {
               base = ClientMeleeLocomotion.castBase(player, now);
            }

            ComboOneMotion.Pose pose = take.pose(seconds);
            float yaw = dodge.yaw();
            if (base != null) {
               double release = boots ? (dodge.travelTicks() - age) / 1.5 : (take.endFrame() - frame) / (take.endFrame() - take.landFrame());
               float weight = smooth(Math.min(age / 1.5, release));
               pose = ComboOneMotion.blend(base.pose(), pose, weight);
               yaw = Mth.rotLerp(weight, base.bodyYaw(), yaw);
            }

            return new ClientSwordLocomotion.Frame(take.clip(), seconds, yaw, pose);
         }
      }
   }

   @Nullable
   private static CloverDodgePayload active(AbstractClientPlayer player, float partial, double now) {
      CloverDodgePayload dodge = ClientDodge.accepted(player);
      if (dodge != null && !checkingCasts && !player.isSpectator() && !player.isPassenger()) {
         double age = ClientDodge.age(player, dodge, partial);
         if (age < 0.0) {
            return null;
         } else {
            ComboOneMotion.DodgeTake take = ComboOneMotion.dodgeTake(dodge.strafe(), dodge.forward());
            return take.seconds(age) * 60.0 < take.endFrame() && !superseded(player, dodge.startTick(), now) ? dodge : null;
         }
      } else {
         return null;
      }
   }

   public static Vec3 dodgeFeet(AbstractClientPlayer player, float partial, Vec3 interpolatedFeet) {
      double now = now(player, partial);
      CloverDodgePayload dodge = active(player, partial, now);
      return dodge == null
         ? interpolatedFeet
         : renderFeet(dodge, ClientDodge.age(player, dodge, partial), interpolatedFeet, CloverLuckStatus.of(player).boots());
   }

   public static Vec3 renderFeet(AbstractClientPlayer player, float partial, Vec3 interpolatedFeet) {
      Vec3 dodge = dodgeFeet(player, partial, interpolatedFeet);
      return dodge != interpolatedFeet ? dodge : ClientLuckMelee.renderFeet(player, partial, interpolatedFeet);
   }

   public static void applyRenderOrigin(AbstractClientPlayer player, AvatarRenderState state) {
      Vec3 base = new Vec3(state.x, state.y, state.z);
      Vec3 feet = renderFeet(player, state.partialTick, base);
      if (feet != base) {
         state.x = feet.x;
         state.z = feet.z;
      }
   }

   private static double bootsDodgeSeconds(ComboOneMotion.DodgeTake take, CloverDodgePayload dodge, double age) {
      double firstFrame = Math.max((double)take.startFrame(), take.landFrame() - 3.0 * dodge.travelTicks());
      return firstFrame / 60.0 + age / 20.0;
   }

   private static Vec3 renderFeet(CloverDodgePayload dodge, double age, Vec3 interpolatedFeet, boolean boots) {
      ComboOneMotion.DodgeTake take = ComboOneMotion.dodgeTake(dodge.strafe(), dodge.forward());
      double travel;
      if (!boots) {
         travel = take.travelFraction(take.seconds(age));
      } else if (age >= dodge.travelTicks()) {
         travel = 1.0;
      } else {
         double start = take.travelFraction(bootsDodgeSeconds(take, dodge, 0.0));
         double end = take.travelFraction(bootsDodgeSeconds(take, dodge, dodge.travelTicks()));
         travel = end > start + 1.0E-5
            ? Math.clamp((take.travelFraction(bootsDodgeSeconds(take, dodge, age)) - start) / (end - start), 0.0, 1.0)
            : Math.clamp(age / dodge.travelTicks(), 0.0, 1.0);
      }

      return interpolatedFeet.add(visualCorrection(dodge, interpolatedFeet, age, travel));
   }

   private static boolean superseded(AbstractClientPlayer player, long start, double now) {
      MeleeComboChain.State stroke = ClientMeleeCombo.displayState(player, now);
      if (stroke.active(now) && stroke.startFrame() >= start * 3L) {
         return true;
      } else {
         CloverLuckStatus luck = CloverLuckStatus.of(player);
         if (luck.meleeStep() >= 0 && luck.meleeStart() >= start) {
            return true;
         } else {
            ClientCombos.Run combo = ClientCombos.current(player.getId(), now);
            if (combo != null && combo.start.startTick() >= start) {
               return true;
            } else {
               checkingCasts = true;

               boolean var9;
               try {
                  CastStartPayload spell = ClientCasts.active(player.getId(), (long)now);
                  var9 = spell != null && spell.startTick() >= start;
               } finally {
                  checkingCasts = false;
               }

               return var9;
            }
         }
      }
   }

   private static double now(AbstractClientPlayer player, float partial) {
      return (double)player.level().getGameTime() + partial;
   }

   private static float smooth(double x) {
      float w = (float)Math.clamp(x, 0.0, 1.0);
      return w * w * (3.0F - 2.0F * w);
   }

   static Vec3 visualCorrection(CloverDodgePayload dodge, Vec3 feet, double age, double sourceFraction) {
      Vec3 delta = feet.subtract(dodge.origin());
      Vec3 travel = dodge.travel();
      return new Vec3(lag(delta.x, travel.x, age, dodge.travelTicks(), sourceFraction), 0.0, lag(delta.z, travel.z, age, dodge.travelTicks(), sourceFraction));
   }

   public static double drawnFraction(double reached, double age, int travelTicks, double sourceFraction) {
      double schedule = Math.clamp((age - 1.0) / Math.max(1, travelTicks), 0.0, 1.0);
      return Math.min(reached, Math.min(schedule, sourceFraction));
   }

   private static double lag(double actual, double intended, double age, int travelTicks, double sourceFraction) {
      double extent = Math.abs(intended);
      double sign = Math.signum(intended);
      if (extent == 0.0) {
         return 0.0;
      } else {
         double reached = Math.clamp(actual * sign, 0.0, extent);
         return sign * (extent * drawnFraction(reached / extent, age, travelTicks, sourceFraction) - reached);
      }
   }
}
