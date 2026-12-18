package com.blockclover.aim;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverLotusCombat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SpellClip extends ClipContext {
   public static final TagKey<Block> PASSES = TagKey.create(Registries.BLOCK, BlockClover.id("spells_pass"));
   private static final double SIGHT = 128.0;

   private SpellClip(Vec3 from, Vec3 to, Fluid fluid, CollisionContext shape) {
      super(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, fluid, shape);
   }

   public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
      return state.is(PASSES) ? Shapes.empty() : super.getBlockShape(state, level, pos);
   }

   public static BlockHitResult clip(Level level, Vec3 from, Vec3 to, Entity entity) {
      return level.clip(new SpellClip(from, to, Fluid.NONE, CollisionContext.of(entity)));
   }

   public static BlockHitResult ground(Level level, Vec3 from, Vec3 to) {
      return level.clip(new SpellClip(from, to, Fluid.ANY, CollisionContext.empty()));
   }

   public static boolean clear(Level level, Vec3 from, Vec3 to, Entity entity) {
      return clip(level, from, to, entity).getType() == Type.MISS;
   }

   public static boolean sees(LivingEntity from, Entity to) {
      if (!from.level().isClientSide() && to instanceof LivingEntity living && !CloverLotusCombat.canTarget(from, living)) {
         return false;
      } else {
         Vec3 eye = from.getEyePosition();
         Vec3 target = to.getEyePosition();
         return to.level() == from.level() && target.distanceToSqr(eye) <= 16384.0 && clear(from.level(), eye, target, from);
      }
   }
}
