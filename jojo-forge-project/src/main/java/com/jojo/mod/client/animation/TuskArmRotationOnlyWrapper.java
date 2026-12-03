package com.jojo.mod.client.animation;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;

public final class TuskArmRotationOnlyWrapper implements IAnimation {
   private final IAnimation source;

   public TuskArmRotationOnlyWrapper(IAnimation var1) {
      this.source = var1;
   }

   public void tick() {
      this.source.tick();
   }

   public boolean isActive() {
      return this.source.isActive();
   }

   public Vec3f get3DTransform(String var1, TransformType var2, float var3, Vec3f var4) {
      return var2 == TransformType.ROTATION || !"rightArm".equals(var1) && !"leftArm".equals(var1) && !"rightSleeve".equals(var1) && !"leftSleeve".equals(var1)
         ? this.source.get3DTransform(var1, var2, var3, var4)
         : var4;
   }

   public void setupAnim(float var1) {
      this.source.setupAnim(var1);
   }

   public FirstPersonMode getFirstPersonMode(float var1) {
      return this.source.getFirstPersonMode(var1);
   }

   public FirstPersonConfiguration getFirstPersonConfiguration(float var1) {
      return this.source.getFirstPersonConfiguration(var1);
   }
}
