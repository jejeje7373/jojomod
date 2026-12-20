package com.jojo.mod.mixin.client;

import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({HorseModel.class})
public interface HorseModelAccessor {
   @Accessor("body")
   ModelPart jojo$getBody();

   @Accessor("headParts")
   ModelPart jojo$getHeadParts();

   @Accessor("tail")
   ModelPart jojo$getTail();

   @Accessor("rightHindLeg")
   ModelPart jojo$getRightHindLeg();

   @Accessor("leftHindLeg")
   ModelPart jojo$getLeftHindLeg();

   @Accessor("rightFrontLeg")
   ModelPart jojo$getRightFrontLeg();

   @Accessor("leftFrontLeg")
   ModelPart jojo$getLeftFrontLeg();

   @Accessor("rightHindBabyLeg")
   ModelPart jojo$getRightHindBabyLeg();

   @Accessor("leftHindBabyLeg")
   ModelPart jojo$getLeftHindBabyLeg();

   @Accessor("rightFrontBabyLeg")
   ModelPart jojo$getRightFrontBabyLeg();

   @Accessor("leftFrontBabyLeg")
   ModelPart jojo$getLeftFrontBabyLeg();
}
