package net.arna.jcraft.common.attack.moves.goldexperience;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameRules.BooleanValue;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public final class BerryBushAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<BerryBushAttack<A>, A> {
   private static final BlockState BERRY_BUSH = (BlockState)Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 1);

   public BerryBushAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NotNull
   @Override
   public MoveType<BerryBushAttack<A>> getMoveType() {
      return BerryBushAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      Level world = baseEntity.level();
      BlockPos blockPos = baseEntity.blockPosition();
      if (world.getBlockState(blockPos).isAir()
         && world.getBlockState(blockPos.below()).canOcclude()
         && ((BooleanValue)world.getGameRules().getRule(JCraft.STAND_GRIEFING)).get()) {
         world.setBlockAndUpdate(blockPos, BERRY_BUSH);
      }

      return super.perform(attacker, user);
   }

   @NonNull
   protected BerryBushAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BerryBushAttack<A> copy() {
      return this.copyExtras(
         new BerryBushAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<BerryBushAttack<?>> {
      public static final BerryBushAttack.Type INSTANCE = new BerryBushAttack.Type();

      @NotNull
      @Override
      protected App<Mu<BerryBushAttack<?>>, BerryBushAttack<?>> buildCodec(Instance<BerryBushAttack<?>> instance) {
         return this.attackDefault(instance, BerryBushAttack::new);
      }
   }
}
