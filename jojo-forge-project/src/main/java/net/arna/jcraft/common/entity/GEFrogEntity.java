package net.arna.jcraft.common.entity;

import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.itfs.ICustomDamageHandler;
import net.arna.jcraft.common.util.IOwnable;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class GEFrogEntity extends Frog implements IOwnable, ICustomDamageHandler {
   private LivingEntity master;
   private int timeToLive = 300;

   public GEFrogEntity(EntityType<? extends Animal> entityType, Level world) {
      super(entityType, world);
   }

   public boolean hurt(DamageSource source, float amount) {
      if (!source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL)) {
         return source.getEntity() instanceof LivingEntity living ? living.hurt(source, amount) : false;
      } else {
         this.spawnAtLocation(this.getMainHandItem());
         this.discard();
         return true;
      }
   }

   @Override
   public LivingEntity getMaster() {
      return this.master;
   }

   @Override
   public void setMaster(LivingEntity m) {
      this.master = m;
   }

   public void tick() {
      boolean server = !this.level().isClientSide;
      if (server) {
         if (this.master == null) {
            this.kill();
         } else {
            this.getNavigation().moveTo(this.master, 3.0);
         }

         if (--this.timeToLive < 1) {
            this.kill();
         }
      }

      super.tick();
   }

   @Override
   public boolean reflectsDamage() {
      return true;
   }

   @Override
   public boolean handleDamage(
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      MoveUsage moveUsage,
      boolean canBackstab,
      boolean unblockable,
      boolean cancelAttacks
   ) {
      if (attacker instanceof LivingEntity living) {
         Attacks.damageLogic(
            attacker.level(),
            living,
            new AttackData(
               kbVec,
               stunTicks,
               stunLevel,
               overrideStun,
               damage,
               lift,
               blockstun,
               source,
               attacker,
               hitAnimation,
               moveUsage,
               canBackstab,
               unblockable,
               cancelAttacks
            )
         );
      }

      return false;
   }
}
