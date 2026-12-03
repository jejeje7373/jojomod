package com.jojo.mod.vampire.skill;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public record VampireSkillContext(ServerPlayer player, VampireSkillSlot slot, long gameTime) {
   public ServerLevel level() {
      return (ServerLevel)this.player.level();
   }

   public Vec3 eyePosition() {
      return this.player.getEyePosition(1.0F);
   }

   public Vec3 lookAngle() {
      Vec3 look = this.player.getLookAngle();
      return look.lengthSqr() < 1.0E-5 ? new Vec3(0.0, 0.0, 1.0) : look.normalize();
   }

   public Vec3 horizontalLookAngle() {
      Vec3 look = this.lookAngle();
      Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
      return horizontal.lengthSqr() >= 1.0E-5 ? horizontal.normalize() : Vec3.directionFromRotation(0.0F, this.player.getYRot()).multiply(1.0, 0.0, 1.0).normalize();
   }
}
