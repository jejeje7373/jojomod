package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;

public class HarvestMove extends AbstractBarrageAttack<HarvestMove, MetallicaEntity> {
   public HarvestMove(int duration, float moveDistance, int interval) {
      super(0, 0, duration, moveDistance, 0.0F, 0, 0.0F, 0.0F, 0.0F, interval);
      this.withHoldable();
   }

   @NonNull
   @Override
   public MoveType<HarvestMove> getMoveType() {
      return HarvestMove.Type.INSTANCE;
   }

   public void onInitiate(MetallicaEntity attacker) {
      super.onInitiate(attacker);
      attacker.getEntityData().set(MetallicaEntity.SIPHON_POS, Optional.empty());
   }

   public void onUserMoveInput(MetallicaEntity attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      super.onUserMoveInput(attacker, type, pressed, moveInitiated);
      if (type.getMoveClass() == this.getMoveClass() && !pressed) {
         attacker.cancelMove();
      }
   }

   public void activeTick(MetallicaEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (attacker.getUser() instanceof Mob mob) {
         float iron = attacker.getIron();
         if (iron >= 80.0F || iron >= 26.666666F && mob.getRandom().nextFloat() > 0.1F) {
            attacker.cancelMove();
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      if (user instanceof Mob mob) {
         boolean noBlock = mob.getBlockStateOn().isAir();
         BlockPos hitPos = mob.getOnPos();
         attacker.getEntityData().set(MetallicaEntity.SIPHON_POS, noBlock ? Optional.empty() : Optional.of(hitPos));
         if (noBlock) {
            return Set.of();
         } else {
            float gain = user.level().getBlockState(hitPos).is(JTagRegistry.IRON_BLOCKS) ? 3.0F : 1.5F;
            if ((Boolean)attacker.getEntityData().get(MetallicaEntity.INVISIBLE)) {
               gain /= 2.0F;
            }

            attacker.addIron(gain);
            return Set.of();
         }
      } else {
         BlockHitResult hitResult = JUtils.genericBlockRaycast(user.level(), user, 5.0, Block.COLLIDER, Fluid.NONE);
         if (hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            BlockPos hitPos = hitResult.getBlockPos();
            attacker.getEntityData().set(MetallicaEntity.SIPHON_POS, Optional.of(hitPos));
            float gain = user.level().getBlockState(hitPos).is(JTagRegistry.IRON_BLOCKS) ? 3.0F : 1.5F;
            if ((Boolean)attacker.getEntityData().get(MetallicaEntity.INVISIBLE)) {
               gain /= 2.0F;
            }

            attacker.addIron(gain);
         } else {
            attacker.getEntityData().set(MetallicaEntity.SIPHON_POS, Optional.empty());
         }

         return Set.of();
      }
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      MetallicaEntity attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      float iron = attacker.getIron();
      if (iron < 26.666666F && mob.getRandom().nextFloat() > 0.1F) {
         return MoveSelectionResult.USE;
      } else {
         return iron >= 80.0F ? MoveSelectionResult.STOP : MoveSelectionResult.PASS;
      }
   }

   @NonNull
   protected HarvestMove getThis() {
      return this;
   }

   @NonNull
   public HarvestMove copy() {
      return this.copyExtras(new HarvestMove(this.getDuration(), this.getMoveDistance(), this.getInterval()));
   }

   public static class Type extends AbstractBarrageAttack.Type<HarvestMove> {
      public static final HarvestMove.Type INSTANCE = new HarvestMove.Type();

      @NonNull
      @Override
      protected App<Mu<HarvestMove>, HarvestMove> buildCodec(Instance<HarvestMove> instance) {
         return instance.group(this.extras(), this.attackExtras(), this.duration(), this.moveDistance(), this.interval())
            .apply(instance, this.applyAttackExtras(HarvestMove::new));
      }
   }
}
