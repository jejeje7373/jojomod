package com.blockclover.combat.ai;

import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class DecoyBody implements FightBody {
   final MirrorMasqueradeCopyEntity copy;

   DecoyBody(MirrorMasqueradeCopyEntity copy) {
      this.copy = copy;
   }

   @Override
   public UUID id() {
      return this.copy.getUUID();
   }

   @Override
   public Vec3 pos() {
      return this.copy.position();
   }

   @Override
   public Vec3 eye() {
      return this.copy.getEyePosition();
   }

   @Override
   public Vec3 look() {
      return this.copy.getViewVector(1.0F);
   }

   @Override
   public float yaw() {
      return this.copy.getYRot();
   }

   @Override
   public AABB box() {
      return this.copy.getBoundingBox();
   }

   @Override
   public double health() {
      return 1.0;
   }

   @Override
   public double maxHealth() {
      return 1.0;
   }

   @Override
   public boolean alive() {
      return !this.copy.isRemoved() && this.copy.isAlive();
   }

   @Override
   public boolean onGround() {
      return true;
   }

   @Override
   public boolean stunned() {
      return false;
   }

   @Override
   public boolean bound() {
      return false;
   }

   @Nullable
   @Override
   public FightBody.Cast cast() {
      return null;
   }

   @Override
   public int swingTicks() {
      return -1;
   }
}
