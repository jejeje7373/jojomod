package net.arna.jcraft.api.pose;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.BiPredicate;
import net.arna.jcraft.common.util.JCodecUtils;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.world.entity.LivingEntity;

public enum ModifierCondition {
   LEFT_ARM_EMPTY((model, user) -> {
      if (model instanceof HumanoidModel<?> hModel && hModel.leftArmPose == ArmPose.EMPTY) {
         return true;
      }

      return false;
   }),
   RIGHT_ARM_EMPTY((model, user) -> {
      if (model instanceof HumanoidModel<?> hModel && hModel.rightArmPose == ArmPose.EMPTY) {
         return true;
      }

      return false;
   }),
   LEFT_ARM_EMPTY_OR_ITEM((model, user) -> {
      if (model instanceof HumanoidModel<?> hModel && (hModel.leftArmPose == ArmPose.EMPTY || hModel.leftArmPose == ArmPose.ITEM)) {
         return true;
      }

      return false;
   }),
   RIGHT_ARM_EMPTY_OR_ITEM((model, user) -> {
      if (model instanceof HumanoidModel<?> hModel && (hModel.rightArmPose == ArmPose.EMPTY || hModel.rightArmPose == ArmPose.ITEM)) {
         return true;
      }

      return false;
   }),
   USER_NOT_MOVING((model, user) -> JUtils.deltaPos(user).horizontalDistanceSqr() <= 0.0),
   USER_NOT_SPRINTING((model, user) -> !user.isSprinting());

   public static final Codec<ModifierCondition> CODEC = JCodecUtils.createEnumCodec(ModifierCondition.class);
   private final BiPredicate<Model, LivingEntity> condition;

   private ModifierCondition(final BiPredicate<Model, LivingEntity> condition) {
      this.condition = condition;
   }

   public static boolean anyFails(List<ModifierCondition> conditions, Model model, LivingEntity user) {
      return conditions.stream().anyMatch(condition -> !condition.test(model, user));
   }

   public boolean test(Model model, LivingEntity user) {
      return this.condition.test(model, user);
   }
}
