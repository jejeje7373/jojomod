package net.arna.jcraft.client.renderer.armor;

import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.armor.bone.AzArmorBoneProvider;
import org.jetbrains.annotations.Nullable;

@Deprecated
public class ArmorBoneProvider implements AzArmorBoneProvider {
   @Nullable
   public AzBone getHeadBone(AzBakedModel model) {
      return model.getBoneOrNull("helmet");
   }

   @Nullable
   public AzBone getBodyBone(AzBakedModel model) {
      return model.getBoneOrNull("chestplate");
   }

   @Nullable
   public AzBone getRightArmBone(AzBakedModel model) {
      return model.getBoneOrNull("rightArm");
   }

   @Nullable
   public AzBone getLeftArmBone(AzBakedModel model) {
      return model.getBoneOrNull("leftArm");
   }

   @Nullable
   public AzBone getRightLegBone(AzBakedModel model) {
      return model.getBoneOrNull("rightLeg");
   }

   @Nullable
   public AzBone getLeftLegBone(AzBakedModel model) {
      return model.getBoneOrNull("leftLeg");
   }

   @Nullable
   public AzBone getRightBootBone(AzBakedModel model) {
      return model.getBoneOrNull("rightBoot");
   }

   @Nullable
   public AzBone getLeftBootBone(AzBakedModel model) {
      return model.getBoneOrNull("leftBoot");
   }

   @Nullable
   public AzBone getWaistBone(AzBakedModel model) {
      return model.getBoneOrNull("waist");
   }
}
