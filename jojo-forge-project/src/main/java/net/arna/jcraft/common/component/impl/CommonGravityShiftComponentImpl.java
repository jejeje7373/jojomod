package net.arna.jcraft.common.component.impl;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonGravityShiftComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.attack.moves.cmoon.GravityShiftMove;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public abstract class CommonGravityShiftComponentImpl implements CommonGravityShiftComponent {
   public static final String GRAVITY_SOURCE = "jcraft$" + GravityShiftMove.class.getSimpleName();
   protected static final int RANGE_SQR = 10000;
   private final LivingEntity user;
   private final RandomSource random;
   private final List<Entity> shiftedEntities = new ArrayList<>();
   protected int time = 0;
   private Vec3 particleDirection = Vec3.ZERO;
   private CommonGravityShiftComponentImpl.ShiftType type = CommonGravityShiftComponentImpl.ShiftType.NONE;

   public CommonGravityShiftComponentImpl(LivingEntity user) {
      this.user = user;
      this.random = RandomSource.create();
   }

   public void tick() {
      if (this.time > 0) {
         this.time--;
         Level world = this.user.level();
         Vec3 pos = this.user.position();
         if (world.isClientSide) {
            for (int h = 0; h < 256; h++) {
               Vec3 vel = Vec3.ZERO;
               double x = pos.x + this.random.triangle(0.0, 100.0);
               double y = pos.y + this.random.triangle(0.0, 10.0);
               double z = pos.z + this.random.triangle(0.0, 100.0);
               switch (this.type) {
                  case DIRECTIONAL:
                     vel = this.particleDirection;
                     break;
                  case RADIAL_REPULSE:
                     vel = pos.subtract(x, y, z);
                     break;
                  case RADIAL_ATTRACT:
                     vel = new Vec3(x, y, z).subtract(pos);
               }

               world.addParticle(ParticleTypes.REVERSE_PORTAL, x, y, z, vel.x, vel.y, vel.z);
            }
         } else if (this.type == CommonGravityShiftComponentImpl.ShiftType.DIRECTIONAL) {
            if (this.time < 1 && !this.shiftedEntities.isEmpty()) {
               this.shiftedEntities.clear();
            } else {
               for (Entity entity : this.shiftedEntities) {
                  if (entity.distanceToSqr(this.user) > 10000.0) {
                     GravityChangerAPI.setGravity(
                        entity, GravityChangerAPI.getGravityList(entity).stream().filter(g -> !GRAVITY_SOURCE.equals(g.source())).toList()
                     );
                  }

                  entity.resetFallDistance();
               }
            }
         } else {
            if (this.user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
               return;
            }

            for (Entity entity : world.getEntitiesOfClass(Entity.class, this.user.getBoundingBox().inflate(64.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
               if (!entity.isPassengerOfSameVehicle(this.user)) {
                  if (entity instanceof BlockProjectile) {
                     BlockProjectile block = (BlockProjectile)entity;
                     if (block.getMaster() == this.user) {
                        continue;
                     }
                  }

                  if (this.type == CommonGravityShiftComponentImpl.ShiftType.RADIAL_ATTRACT) {
                     entity.setDeltaMovement(entity.getDeltaMovement().add(entity.position().subtract(pos).normalize().scale(0.1)));
                  } else {
                     entity.setDeltaMovement(entity.getDeltaMovement().add(pos.subtract(entity.position()).normalize().scale(0.1)));
                  }

                  if (entity instanceof ServerPlayer serverPlayerEntity) {
                     serverPlayerEntity.connection.send(new ClientboundSetEntityMotionPacket(serverPlayerEntity));
                  }

                  entity.hurtMarked = true;
               }
            }
         }
      }
   }

   @Override
   public void startRadial() {
      this.time = 200;
      this.type = CommonGravityShiftComponentImpl.ShiftType.RADIAL_ATTRACT;
      this.sync(this.user);
   }

   @Override
   public void startDirectional(int range) {
      this.time = 600;
      this.type = CommonGravityShiftComponentImpl.ShiftType.DIRECTIONAL;
      Direction lookDir = JUtils.getLookDirection(this.user);
      List<Entity> toCatch = this.user
         .level()
         .getEntitiesOfClass(Entity.class, this.user.getBoundingBox().inflate((double)Math.max(1, range)), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> !e.isPassengerOfSameVehicle(this.user)));
      Gravity gravity = new Gravity(lookDir, 3, 600, GRAVITY_SOURCE);
      this.shiftedEntities.clear();

      for (Entity entity : toCatch) {
         this.shiftedEntities.add(entity);
         GravityChangerAPI.addGravity(entity, gravity);
      }

      this.particleDirection = new Vec3(lookDir.step());
      this.sync(this.user);
   }

   @Override
   public boolean isActive() {
      return this.time > 0;
   }

   @Override
   public void swapRadialType() {
      if (this.type != CommonGravityShiftComponentImpl.ShiftType.DIRECTIONAL) {
         if (this.type == CommonGravityShiftComponentImpl.ShiftType.RADIAL_ATTRACT) {
            this.type = CommonGravityShiftComponentImpl.ShiftType.RADIAL_REPULSE;
         } else {
            this.type = CommonGravityShiftComponentImpl.ShiftType.RADIAL_ATTRACT;
         }

         this.sync(this.user);
      }
   }

   @Override
   public void stop() {
      this.time = 0;
      this.type = null;
      this.sync(this.user);
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return !(player.distanceToSqr(this.user) > 10000.0);
   }

   private static Vec3 vecFromArray(int[] arr) {
      return new Vec3((double)arr[0], (double)arr[1], (double)arr[2]);
   }

   public void readFromNbt(CompoundTag tag) {
      this.time = tag.getInt("Time");
      this.type = CommonGravityShiftComponentImpl.ShiftType.fromId(tag.getInt("Type"));
      this.particleDirection = vecFromArray(tag.getIntArray("Direction"));
   }

   public void writeToNbt(CompoundTag tag) {
      tag.putInt("Time", this.time);
      tag.putInt("Type", this.type.ordinal());
      tag.putIntArray("Direction", new int[]{(int)this.particleDirection.x, (int)this.particleDirection.y, (int)this.particleDirection.z});
   }

   private static enum ShiftType {
      NONE,
      DIRECTIONAL,
      RADIAL_REPULSE,
      RADIAL_ATTRACT;

      @NonNull
      public static CommonGravityShiftComponentImpl.ShiftType fromId(int id) {
         switch (id) {
            case 1:
               return DIRECTIONAL;
            case 2:
               return RADIAL_REPULSE;
            case 3:
               return RADIAL_ATTRACT;
            default:
               return NONE;
         }
      }
   }
}
