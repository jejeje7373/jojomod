package net.arna.jcraft.api.pose.modifier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.concurrent.atomic.AtomicReference;
import net.arna.jcraft.api.pose.ModelType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public class LevitationPoseModifier implements IPoseModifier {
   public static final String ID = "levitation";
   public static final Codec<LevitationPoseModifier> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               Codec.FLOAT.optionalFieldOf("amplitude", 1.0F).forGetter(LevitationPoseModifier::getAmplitude),
               Codec.FLOAT.optionalFieldOf("verticalShift", 1.0F).forGetter(LevitationPoseModifier::getVerticalShift),
               Codec.FLOAT.optionalFieldOf("period", 62.831856F).forGetter(LevitationPoseModifier::getPeriod)
            )
            .apply(instance, LevitationPoseModifier::new)
   );
   private float amplitude;
   private float verticalShift;
   private float period;
   private final AtomicReference<Object> multiplier = new AtomicReference<>();

   @Override
   public String getId() {
      return "levitation";
   }

   @Override
   public boolean isModelSupported(ModelType<?> modelType) {
      return modelType == ModelType.HUMANOID;
   }

   @Override
   public void apply(Model model, LivingEntity user, float age) {
      HumanoidModel<?> hModel = (HumanoidModel<?>)model;
      float wave = Mth.sin(age * this.getMultiplier() - (float)user.getId());
      float heightOffset = this.verticalShift + wave * this.amplitude;
      hModel.head.y -= heightOffset;
      hModel.body.y -= heightOffset;
      hModel.leftArm.y -= heightOffset;
      hModel.rightArm.y -= heightOffset;
      hModel.leftLeg.y -= heightOffset;
      hModel.rightLeg.y -= heightOffset;
      double velocity = JUtils.deltaPos(user).horizontalDistance();
      float speedInfluence = (float)(Math.tanh(velocity) * 90.0 * 0.01745329238474369);
      hModel.body.xRot += speedInfluence;
      hModel.leftLeg.y = hModel.leftLeg.y - (1.0F + Mth.sin(speedInfluence) * 6.0F);
      hModel.leftLeg.z = hModel.leftLeg.z + (Mth.sin(speedInfluence) * 12.0F - 2.0F);
      hModel.rightLeg.y = hModel.rightLeg.y - Mth.sin(speedInfluence) * 6.0F;
      hModel.rightLeg.z = hModel.rightLeg.z + Mth.sin(speedInfluence) * 12.0F;
      hModel.rightLeg.xRot = speedInfluence;
      hModel.leftLeg.xRot = 0.2617994F + speedInfluence;
      hModel.leftArm.xRot *= 0.25F;
      hModel.rightArm.xRot *= 0.25F;
      if (hModel.leftArmPose == ArmPose.EMPTY) {
         hModel.leftArm.zRot = -0.7853982F + wave * this.amplitude / 8.0F;
         hModel.leftArm.xRot = speedInfluence;
      }

      if (hModel.rightArmPose == ArmPose.EMPTY) {
         hModel.rightArm.xRot = speedInfluence;
      }
   }

   private static float $default$amplitude() {
      return 1.0F;
   }

   private static float $default$verticalShift() {
      return 1.0F;
   }

   private static float $default$period() {
      return 62.831856F;
   }

   public static LevitationPoseModifier.LevitationPoseModifierBuilder builder() {
      return new LevitationPoseModifier.LevitationPoseModifierBuilder();
   }

   public float getAmplitude() {
      return this.amplitude;
   }

   public float getVerticalShift() {
      return this.verticalShift;
   }

   public float getPeriod() {
      return this.period;
   }

   public LevitationPoseModifier() {
      this.amplitude = $default$amplitude();
      this.verticalShift = $default$verticalShift();
      this.period = $default$period();
   }

   private LevitationPoseModifier(float amplitude, float verticalShift, float period) {
      this.amplitude = amplitude;
      this.verticalShift = verticalShift;
      this.period = period;
   }

   private float getMultiplier() {
      Object $value = this.multiplier.get();
      if ($value == null) {
         synchronized (this.multiplier) {
            $value = this.multiplier.get();
            if ($value == null) {
               float actualValue = 6.2831855F / this.period;
               $value = actualValue;
               this.multiplier.set($value);
            }
         }
      }

      return (Float)$value;
   }

   public static class LevitationPoseModifierBuilder {
      private boolean amplitude$set;
      private float amplitude$value;
      private boolean verticalShift$set;
      private float verticalShift$value;
      private boolean period$set;
      private float period$value;

      LevitationPoseModifierBuilder() {
      }

      public LevitationPoseModifier.LevitationPoseModifierBuilder amplitude(float amplitude) {
         this.amplitude$value = amplitude;
         this.amplitude$set = true;
         return this;
      }

      public LevitationPoseModifier.LevitationPoseModifierBuilder verticalShift(float verticalShift) {
         this.verticalShift$value = verticalShift;
         this.verticalShift$set = true;
         return this;
      }

      public LevitationPoseModifier.LevitationPoseModifierBuilder period(float period) {
         this.period$value = period;
         this.period$set = true;
         return this;
      }

      public LevitationPoseModifier build() {
         float amplitude$value = this.amplitude$value;
         if (!this.amplitude$set) {
            amplitude$value = LevitationPoseModifier.$default$amplitude();
         }

         float verticalShift$value = this.verticalShift$value;
         if (!this.verticalShift$set) {
            verticalShift$value = LevitationPoseModifier.$default$verticalShift();
         }

         float period$value = this.period$value;
         if (!this.period$set) {
            period$value = LevitationPoseModifier.$default$period();
         }

         return new LevitationPoseModifier(amplitude$value, verticalShift$value, period$value);
      }

      @Override
      public String toString() {
         return "LevitationPoseModifier.LevitationPoseModifierBuilder(amplitude$value="
            + this.amplitude$value
            + ", verticalShift$value="
            + this.verticalShift$value
            + ", period$value="
            + this.period$value
            + ")";
      }
   }
}
