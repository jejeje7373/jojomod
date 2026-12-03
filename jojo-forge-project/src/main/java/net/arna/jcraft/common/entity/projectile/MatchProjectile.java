package net.arna.jcraft.common.entity.projectile;

import java.util.List;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.api.splatter.Splatter;
import net.arna.jcraft.common.effects.FlammableEffect;
import net.arna.jcraft.common.splatter.GasolineSplatter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class MatchProjectile extends Projectile {
   private static final float GRAVITY = 0.03F;
   private int landedAt = -1;

   public MatchProjectile(Level level) {
      super((EntityType)JEntityTypeRegistry.MATCH_PROJECTILE.get(), level);
   }

   public MatchProjectile(LivingEntity shooter, Level level) {
      this(level);
      this.setOwner(shooter);
      this.setPos(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
   }

   protected void defineSynchedData() {
   }

   public void tick() {
      super.tick();
      if (!this.isNoGravity()) {
         this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.029999999329447746, 0.0));
      }

      this.move(MoverType.SELF, this.getDeltaMovement());
      if (this.onGround()) {
         if (this.landedAt < 0) {
            this.landedAt = this.tickCount;
         }

         this.setDeltaMovement(this.getDeltaMovement().multiply(0.7, 0.0, 0.7));
         if (!this.level().isClientSide() && this.tickCount - this.landedAt > 50) {
            this.discard();
         }
      } else {
         this.setDeltaMovement(this.getDeltaMovement().multiply(0.99, 0.98, 0.99));
      }

      if (!this.level().isClientSide()) {
         this.checkGas(this.position());
         this.checkBlocks(this.blockPosition());
      }
   }

   private void checkGas(Vec3 position) {
      JSplatterManager splatterManager = JSplatterManager.get(this.level());
      List<Splatter> gasSplatters = splatterManager.getHit(position, s -> s instanceof GasolineSplatter);
      gasSplatters.forEach(s -> ((GasolineSplatter)s).lightOnFire());
   }

   private void checkBlocks(BlockPos pos) {
      Level level = this.level();
      BlockPos below = pos.below();
      BlockState belowState = level.getBlockState(below);
      BlockState state = level.getBlockState(pos);
      level.getEntitiesOfClass(MinecartTNT.class, new AABB(pos).inflate(1.0)).stream().filter(minecart -> !minecart.isPrimed()).forEach(MinecartTNT::primeFuse);
      BlockPos.betweenClosedStream(new AABB(pos).inflate(0.075))
         .<BlockPos>map(BlockPos::immutable)
         .filter(p -> level.getBlockState(p).is(Blocks.TNT))
         .findFirst()
         .ifPresent(p -> {
            TntBlock.explode(level, p);
            level.removeBlock(p, false);
            this.discard();
         });

      for (BlockPos target : new BlockPos[]{pos, below}) {
         BlockState s = level.getBlockState(target);
         if ((s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE))
            && !(Boolean)s.getValue(CampfireBlock.LIT)
            && !(Boolean)s.getValue(BlockStateProperties.WATERLOGGED)) {
            level.setBlock(target, (BlockState)s.setValue(CampfireBlock.LIT, true), 11);
            this.discard();
            return;
         }
      }

      if (this.isFlammableNetherBlock(belowState)) {
         level.setBlock(pos, BaseFireBlock.getState(level, pos), 11);
         this.discard();
      } else if (belowState.is(Blocks.OBSIDIAN) && state.isAir()) {
         level.setBlock(pos, BaseFireBlock.getState(level, pos), 11);
         this.discard();
      } else {
         if (!this.level().isClientSide()) {
            this.checkGas(this.position());
            this.level()
               .getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(0.25), e -> FlammableEffect.isFlammable(e) && !e.isOnFire())
               .forEach(e -> e.setSecondsOnFire(5));
         }

         for (Direction dir : Plane.HORIZONTAL) {
            BlockPos neighbor = pos.relative(dir);
            if (level.getBlockState(neighbor).is(Blocks.OBSIDIAN) && state.isAir()) {
               level.setBlock(pos, BaseFireBlock.getState(level, pos), 11);
               this.discard();
               return;
            }
         }
      }
   }

   private boolean isFlammableNetherBlock(BlockState state) {
      return state.is(Blocks.NETHERRACK)
         || state.is(Blocks.SOUL_SAND)
         || state.is(Blocks.SOUL_SOIL)
         || state.is(Blocks.CRIMSON_NYLIUM)
         || state.is(Blocks.WARPED_NYLIUM);
   }
}
