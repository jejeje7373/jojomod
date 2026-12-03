package net.arna.jcraft.common.attack.moves.starplatinum;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BlockBreakingAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<BlockBreakingAttack<A>, A> {
   public BlockBreakingAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @Override
   public void performHook(A attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      Level world = baseEntity.level();
      LivingEntity user = attacker.getUserOrThrow();
      if (mayBreak(user, null)) {
         BlockPos bPos = baseEntity.blockPosition().offset((int)rotationVector.x, (int)rotationVector.y, (int)rotationVector.z);

         for (int x = -1; x < 2; x++) {
            for (int y = -1; y < 2; y++) {
               for (int z = -1; z < 2; z++) {
                  BlockPos curPos = bPos.offset(x, y, z);
                  if (mayBreak(user, curPos, s -> s.getBlock().getExplosionResistance() <= 10.0F && !s.isAir())) {
                     BlockState curState = world.getBlockState(curPos);
                     world.levelEvent(null, 2001, curPos, Block.getId(curState));
                     FallingBlockEntity fallingBlock = FallingBlockEntity.fall(world, curPos, curState);
                     fallingBlock.setDeltaMovement(rotationVector.add((double)x * 0.5, 0.5, (double)z * 0.5));
                     fallingBlock.time = -120;
                     fallingBlock.hurtMarked = true;
                     fallingBlock.hasImpulse = true;
                  }
               }
            }
         }
      }
   }

   @NonNull
   @Override
   public MoveType<BlockBreakingAttack<A>> getMoveType() {
      return BlockBreakingAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected BlockBreakingAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BlockBreakingAttack<A> copy() {
      return this.copyExtras(
         new BlockBreakingAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<BlockBreakingAttack<?>> {
      public static final BlockBreakingAttack.Type INSTANCE = new BlockBreakingAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BlockBreakingAttack<?>>, BlockBreakingAttack<?>> buildCodec(Instance<BlockBreakingAttack<?>> instance) {
         return this.attackDefault(instance, BlockBreakingAttack::new);
      }
   }
}
