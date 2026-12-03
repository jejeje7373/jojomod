package net.arna.jcraft.common.attack.moves.thehand;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class EraseGroundAttack<A extends StandEntity<? extends A, ?>> extends AbstractEraseAttack<EraseGroundAttack<A>, A> {
   public EraseGroundAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<EraseGroundAttack<A>> getMoveType() {
      return EraseGroundAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Level level = user.level();
      if (!mayBreak(user, null)) {
         return targets;
      } else {
         Vec3 rotVec = attacker.getLookAngle();
         Vec3i rotVecI = new Vec3i((int)Math.round(rotVec.x), (int)Math.round(rotVec.y), (int)Math.round(rotVec.z));
         Vec3i gravityNormal = GravityChangerAPI.getGravityDirection(user).getNormal();
         BlockPos lowBlock1 = attacker.getOnPos();
         BlockPos lowBlock2 = lowBlock1.offset(rotVecI);
         BlockPos block1 = lowBlock1.subtract(gravityNormal);
         BlockPos block2 = block1.offset(rotVecI);
         BlockPos block3 = block2.offset(rotVecI);
         this.eraseBlock(user, level, lowBlock1);
         this.eraseBlock(user, level, lowBlock2);
         this.eraseBlock(user, level, block1);
         this.eraseBlock(user, level, block2);
         this.eraseBlock(user, level, block3);
         return targets;
      }
   }

   private void eraseBlock(LivingEntity user, Level level, BlockPos lookedBlock) {
      if (mayBreak(user, lookedBlock)) {
         level.setBlock(lookedBlock, Blocks.AIR.defaultBlockState(), 3);
      }
   }

   @NonNull
   protected EraseGroundAttack<A> getThis() {
      return this;
   }

   @NonNull
   public EraseGroundAttack<A> copy() {
      return this.copyExtras(
         new EraseGroundAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<EraseGroundAttack<?>> {
      public static final EraseGroundAttack.Type INSTANCE = new EraseGroundAttack.Type();

      @NonNull
      @Override
      protected App<Mu<EraseGroundAttack<?>>, EraseGroundAttack<?>> buildCodec(Instance<EraseGroundAttack<?>> instance) {
         return this.attackDefault(instance, EraseGroundAttack::new);
      }
   }
}
