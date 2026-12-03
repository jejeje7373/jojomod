package com.jojo.mod.client.render;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.spin.SteelBallSpinVisuals;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class UniversalLivingEntityRenderOverride {
   private static volatile boolean dispatcherMixinActive;

   private UniversalLivingEntityRenderOverride() {
   }

   public static void markDispatcherMixinActive() {
      dispatcherMixinActive = true;
   }

   public static boolean isDispatcherMixinActive() {
      return dispatcherMixinActive;
   }

   public static UniversalLivingEntityRenderOverride.Transform resolve(LivingEntity var0, float var1) {
      if (var0 == null) {
         return null;
      } else {
         UniversalLivingEntityRenderOverride.Transform var2 = VampireBloodsuckingClientEffects.getUniversalRenderTransform(var0, var1);
         if (var2 != null) {
            return var2;
         } else {
            UniversalLivingEntityRenderOverride.Transform var3 = TuskAct4VHitClientState.getUniversalRenderTransform(var0, var1);
            return var3 != null ? var3 : SteelBallSpinVisuals.resolveSpinEntityTransform(var0, var1);
         }
      }
   }

   public static record Transform(Vec3 worldFeet, Vec3 pivotOffset, Quaternionf rotation, float yRot, float xRot, float bodyRot, float headRot, boolean hidden) {
      public Transform(Vec3 worldFeet, Vec3 pivotOffset, Quaternionf rotation, float yRot, float xRot, float bodyRot, float headRot, boolean hidden) {
         pivotOffset = pivotOffset == null ? Vec3.ZERO : pivotOffset;
         rotation = rotation == null ? new Quaternionf() : new Quaternionf(rotation);
         this.worldFeet = worldFeet;
         this.pivotOffset = pivotOffset;
         this.rotation = rotation;
         this.yRot = yRot;
         this.xRot = xRot;
         this.bodyRot = bodyRot;
         this.headRot = headRot;
         this.hidden = hidden;
      }

      public static UniversalLivingEntityRenderOverride.Transform hidden(float yRot, float xRot, float bodyRot, float headRot) {
         return new UniversalLivingEntityRenderOverride.Transform(null, Vec3.ZERO, new Quaternionf(), yRot, xRot, bodyRot, headRot, true);
      }
   }
}
