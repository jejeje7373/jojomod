package net.arna.jcraft.common.entity.projectile;

import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JSplatterTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.common.util.JExplosionModifier;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public class GasCanProjectile extends ThrowableItemProjectile {
   private Vec3 lastSplatterPos;
   private Vec3 prevDeltaMovement = Vec3.ZERO;

   public GasCanProjectile(Level level) {
      super((EntityType)JEntityTypeRegistry.GAS_CAN_PROJECTILE.get(), level);
   }

   public GasCanProjectile(LivingEntity shooter, Level level) {
      super((EntityType)JEntityTypeRegistry.GAS_CAN_PROJECTILE.get(), shooter, level);
   }

   public void baseTick() {
      this.prevDeltaMovement = this.getDeltaMovement();
      super.baseTick();
      if (!this.level().isClientSide() && this.checkHitFire(this.position())) {
         this.discard();
      }
   }

   @NotNull
   protected Item getDefaultItem() {
      return (Item)JItemRegistry.GAS_CAN.get();
   }

   protected void onHitEntity(@NotNull EntityHitResult result) {
      super.onHitEntity(result);
      if (!this.level().isClientSide() && result.getEntity() instanceof LivingEntity living) {
         living.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.FLAMMABLE.get(), 140, 0, false, true));
      }
   }

   protected void onHit(@NotNull HitResult result) {
      super.onHit(result);
      if (!this.level().isClientSide()) {
         this.discard();
         if (this.checkHitFire(result.getLocation())) {
            return;
         }

         for (int i = 0; i < 5; i++) {
            float dx = this.random.nextFloat() - 0.5F;
            float dy = this.random.nextFloat() - 0.5F;
            float dz = this.random.nextFloat() - 0.5F;
            float size = this.random.nextFloat() * 0.25F + 0.75F;
            Vec3 splatterPos = result.getLocation().add((double)dx, (double)dy, (double)dz);
            this.splatter(splatterPos, size);
         }

         this.playSound((SoundEvent)JSoundRegistry.GAS_CAN_CRASH.get());
      }
   }

   public void tick() {
      super.tick();
      if (!this.level().isClientSide()) {
         if ((this.lastSplatterPos == null || this.lastSplatterPos.distanceToSqr(this.position()) >= 0.5) && this.tickCount > 5) {
            this.dropSplatter();
            this.lastSplatterPos = this.position();
         }
      }
   }

   private boolean checkHitFire(Vec3 pos) {
      if (!this.level().getBlockState(BlockPos.containing(pos)).is(BlockTags.FIRE)) {
         return false;
      } else {
         BlockInteraction var10000;
         label15: {
            if (this.getOwner() instanceof LivingEntity owner && JUtils.mayAlter(this.level(), owner, BlockPos.containing(pos), null)) {
               var10000 = BlockInteraction.DESTROY_WITH_DECAY;
               break label15;
            }

            var10000 = BlockInteraction.KEEP;
         }

         BlockInteraction blockInteraction = var10000;
         JUtils.explode(
            this.level(),
            pos.x,
            pos.y,
            pos.z,
            2.0F,
            JExplosionModifier.builder().createFire(true).blockInteraction(blockInteraction).build()
         );
         return true;
      }
   }

   private void dropSplatter() {
      Level level = this.level();
      BlockHitResult hit = level.clip(
         new ClipContext(this.position(), this.position().relative(Direction.DOWN, (double)level.getHeight()), Block.COLLIDER, Fluid.ANY, this)
      );
      BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
      this.splatter(this.position().with(Axis.Y, (double)pos.getY()), 0.6F);
   }

   private void splatter(Vec3 pos, float sizeMult) {
      JSplatterManager splatterManager = JUtils.getSplatterManager(this.level());
      float xRange = (this.random.nextFloat() * 0.5F + 0.5F) * sizeMult;
      float zRange = (this.random.nextFloat() * 0.5F + 0.5F) * sizeMult;
      splatterManager.addSplatter(pos, JSplatterTypeRegistry.GASOLINE_SPLATTER_TYPE, xRange, zRange, 300, (LivingEntity)this.getOwner());
      this.level().playSound(this, BlockPos.containing(pos), (SoundEvent)JSoundRegistry.GAS_CAN_SPILL.get(), SoundSource.NEUTRAL, 1.0F, 1.0F);
   }

   public Vec3 getPrevDeltaMovement() {
      return this.prevDeltaMovement;
   }
}
