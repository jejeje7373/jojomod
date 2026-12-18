package com.blockclover.client.farming;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.network.FarmMotionPayload;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;

public record FarmGesture(
   float effort, float reach, float drinking, float tilt, float brace, boolean water, boolean cook, boolean bend, boolean mine, double time, boolean left
) {
   public static final ContextKey<FarmGesture> KEY = new ContextKey(BlockClover.id("farm_gesture"));

   public static FarmGesture sample(int actor, double tick, HumanoidArm hand) {
      FarmMotionPayload motion = ClientFarming.motion(actor);
      if (motion != null && motion.startTick() >= 0L) {
         double age = (tick - motion.startTick()) / 20.0;
         if (age < 0.0) {
            return null;
         } else {
            boolean water = motion.task().equals("water");
            boolean cook = motion.task().equals("cook");
            boolean meal = motion.task().equals("consume");
            boolean drink = meal && motion.crop().equals("moguro_juice");
            double f = (tick - motion.startTick()) / Math.max(1, motion.ticks());
            if (motion.task().equals("mine")) {
               if (f >= 1.0) {
                  return null;
               } else {
                  float work = (float)(0.5 - 0.5 * Math.cos(age * 2.33));
                  return new FarmGesture(work, 0.0F, 0.0F, 0.0F, 0.0F, false, false, false, true, tick / 20.0, hand == HumanoidArm.LEFT);
               }
            } else if ((cook || meal) && f >= 1.0) {
               return null;
            } else {
               float effort = cook ? 0.9F : (meal ? 0.0F : clamp(age / 0.048) * clamp(((water ? 0.46 : 0.22) + 0.12 - age) / 0.12));
               float lift = meal ? smooth(f / 0.3) * (1.0F - smooth((f - (drink ? 0.66 : 0.58)) / (drink ? 0.27 : 0.35))) : 0.0F;
               if (effort + lift <= 0.001F) {
                  return null;
               } else {
                  float tilt = meal
                     ? (drink ? 1.91F : 0.22F)
                        * smooth((f - 0.22) / (drink ? 0.17 : 0.19))
                        * (1.0F - smooth((f - (drink ? 0.61 : 0.53)) / (drink ? 0.14 : 0.15)))
                     : 0.0F;
                  float brace = drink ? smooth((f - 0.65) / 0.09) * (1.0F - smooth((f - 0.79) / 0.17)) : 0.0F;
                  return new FarmGesture(
                     effort,
                     lift,
                     drink ? 1.0F : 0.0F,
                     tilt,
                     brace,
                     water,
                     cook,
                     motion.task().equals("weed") || motion.task().equals("harvest"),
                     false,
                     tick / 20.0,
                     hand == HumanoidArm.LEFT
                  );
               }
            }
         }
      } else {
         return null;
      }
   }

   private static float clamp(double k) {
      return (float)Math.clamp(k, 0.0, 1.0);
   }

   private static float smooth(double x) {
      float k = clamp(x);
      return k * k * (3.0F - 2.0F * k);
   }

   public CloverClipCore.ArmPose arm(boolean main) {
      if (this.mine) {
         boolean right = main != this.left;
         int side = right ? 1 : -1;
         return new CloverClipCore.ArmPose(
            new double[]{-49.0F * this.effort, -15 * side * this.effort, 6 * side * this.effort},
            new double[]{-0.1 * side * this.effort, -0.22 * this.effort, -0.2 * this.effort}
         );
      } else {
         return new CloverClipCore.ArmPose(
            new double[]{
               -12.0F * this.effort - 22.0F * this.reach, 4.0 * Math.sin(this.time * 4.0) * this.effort, this.water ? 15.0F * this.effort : 4.0F * this.effort
            },
            new double[]{
               -0.17 * this.effort,
               -0.09 * this.effort + this.effort * (this.water ? 0.17 : 0.13) + this.reach * 0.21 + 0.018 * Math.sin(this.time * 6.0) * this.effort,
               -0.07 * this.effort
            }
         );
      }
   }

   public void apply(HumanoidModel<?> model, HumanoidRenderState state) {
      if (this.mine) {
         float radians = (float)Math.toRadians(this.effort);
         model.body.xRot = model.body.xRot + 0.62F * this.effort;
         model.head.xRot = model.head.xRot + (15.0F * radians - (float)Math.toRadians(1.1 * Math.sin(this.time * 1.5)));
         model.rightArm.xRot -= 49.0F * radians;
         model.rightArm.yRot += 15.0F * radians;
         model.rightArm.zRot += 6.0F * radians;
         model.leftArm.xRot -= 49.0F * radians;
         model.leftArm.yRot -= 15.0F * radians;
         model.leftArm.zRot -= 6.0F * radians;
      } else {
         ModelPart main = this.left ? model.leftArm : model.rightArm;
         ModelPart off = this.left ? model.rightArm : model.leftArm;
         model.body.xRot = model.body.xRot + (this.bend ? this.effort * 0.2F : 0.0F);
         model.head.xRot = model.head.xRot + ((this.bend ? 0.34F : 0.13F) * this.effort - this.tilt * 0.19F + this.brace * 0.21F);
         main.xRot = main.xRot
            - (
               this.effort * (this.water ? 1.16F : (this.cook ? 0.78F : (this.bend ? 0.91F : 1.23F)))
                  + 0.075F * this.effort * (float)Math.sin(this.time * 6.0)
                  + this.reach * (this.drinking > 0.0F ? 2.26F : 1.8F)
            );
         main.zRot = main.zRot - (this.left ? -1 : 1) * this.effort * 0.14F;
         off.xRot = off.xRot - (this.water ? 0.98F : (this.cook ? 0.63F : 0.17F)) * this.effort;
         if (this.water) {
            off.yRot = off.yRot + (this.left ? -1 : 1) * 0.24F * this.effort;
            off.zRot = off.zRot + (this.left ? -1 : 1) * 0.24F * this.effort;
         }
      }
   }
}
