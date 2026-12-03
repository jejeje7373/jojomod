package net.arna.jcraft.common.gravity.api;

import net.arna.jcraft.JCraft;

public class RotationParameters {
   private boolean rotateVelocity;
   private boolean rotateView;
   private boolean alternateCenter;
   private int rotationTime;

   public RotationParameters() {
      this(JCraft.gravityConfig.worldVelocity, !JCraft.gravityConfig.keepWorldLook, false, JCraft.gravityConfig.rotationTime);
   }

   public RotationParameters(boolean _rotateVelocity, boolean _rotateView, boolean _alternateCenter, int _rotationTime) {
      this.rotateVelocity = _rotateVelocity;
      this.rotateView = _rotateView;
      this.alternateCenter = _alternateCenter;
      this.rotationTime = _rotationTime;
   }

   public boolean rotateVelocity() {
      return this.rotateVelocity;
   }

   public boolean rotateView() {
      return this.rotateView;
   }

   public boolean alternateCenter() {
      return this.alternateCenter;
   }

   public int rotationTime() {
      return this.rotationTime;
   }

   public RotationParameters rotateVelocity(boolean rotateVelocity) {
      this.rotateVelocity = rotateVelocity;
      return this;
   }

   public RotationParameters rotateView(boolean rotateView) {
      this.rotateView = rotateView;
      return this;
   }

   public RotationParameters alternateCenter(boolean alternateCenter) {
      this.alternateCenter = alternateCenter;
      return this;
   }

   public RotationParameters rotationTime(int rotationTime) {
      this.rotationTime = rotationTime;
      return this;
   }
}
