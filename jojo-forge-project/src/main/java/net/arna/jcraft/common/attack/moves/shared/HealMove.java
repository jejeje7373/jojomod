package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import java.util.function.BiFunction;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JCodecUtils;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class HealMove<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<HealMove<A>, A> {
   private final float health;
   private final HealMove.HealTarget target;
   private final boolean pacifyMobs;

   public HealMove(
      int cooldown, int windup, int duration, float moveDistance, float hitboxSize, float offset, float health, HealMove.HealTarget target, boolean pacifyMobs
   ) {
      super(cooldown, windup, duration, moveDistance, 0.0F, 0, hitboxSize, 0.0F, offset);
      this.health = health;
      this.target = target;
      this.pacifyMobs = pacifyMobs;
   }

   @NonNull
   @Override
   public MoveType<HealMove<A>> getMoveType() {
      return HealMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = this.target.pickTargets(super.perform(attacker, user), user);
      targets.forEach(e -> {
         e.heal(this.health);
         if (this.pacifyMobs) {
            pacifyMob(e);
         }
      });
      if (this.target == HealMove.HealTarget.TARGETS && attacker.getUserOrThrow().isShiftKeyDown()) {
         ServerLevel world = (ServerLevel)user.level();
         BlockHitResult hitResult = JUtils.genericBlockRaycast(world, user, 2.0, Block.OUTLINE, Fluid.NONE);
         if (hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            BlockPos blockPos = hitResult.getBlockPos();
            BlockState blockState = world.getBlockState(blockPos);
            boolean fertilized = false;
            if (blockState.getBlock() instanceof BonemealableBlock fertilizable
               && fertilizable.isValidBonemealTarget(world, blockPos, blockState, false)
               && fertilizable.isBonemealSuccess(world, world.random, blockPos, blockState)) {
               for (int i = 0; i < 5; i++) {
                  fertilizable.performBonemeal(world, world.random, blockPos, blockState);
               }

               fertilized = true;
            }

            if (!fertilized) {
               BoneMealItem.growWaterPlant(new ItemStack(Items.AIR), world, blockPos, Direction.DOWN);
            }

            world.levelEvent(1505, blockPos, 0);
         }
      }

      return targets;
   }

   private static void pacifyMob(LivingEntity target) {
      target.setLastHurtByMob(null);
      if (target instanceof Mob mob) {
         JCraft.stun(mob, 10, 0);
         mob.setTarget(null);
         mob.setLastHurtByPlayer(null);
         if (mob instanceof NeutralMob angerable) {
            angerable.stopBeingAngry();
         }
      }
   }

   @NonNull
   protected HealMove<A> getThis() {
      return this;
   }

   @NonNull
   public HealMove<A> copy() {
      return this.copyExtras(
         new HealMove<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getHitboxSize(),
            this.getOffset(),
            this.health,
            this.target,
            this.pacifyMobs
         )
      );
   }

   public float getHealth() {
      return this.health;
   }

   public HealMove.HealTarget getTarget() {
      return this.target;
   }

   public boolean isPacifyMobs() {
      return this.pacifyMobs;
   }

   public static enum HealTarget {
      TARGETS((targets, user) -> targets),
      USER((targets, user) -> Set.of(user));

      public static final Codec<HealMove.HealTarget> CODEC = JCodecUtils.createEnumCodec(HealMove.HealTarget.class);
      private final BiFunction<Set<LivingEntity>, LivingEntity, Set<LivingEntity>> targetPicker;

      private HealTarget(BiFunction<Set<LivingEntity>, LivingEntity, Set<LivingEntity>> targetPicker) {
         this.targetPicker = targetPicker;
      }

      public Set<LivingEntity> pickTargets(Set<LivingEntity> targets, LivingEntity user) {
         return this.targetPicker.apply(targets, user);
      }
   }

   public static class Type extends AbstractSimpleAttack.Type<HealMove<?>> {
      public static final HealMove.Type INSTANCE = new HealMove.Type();

      @NonNull
      @Override
      protected App<Mu<HealMove<?>>, HealMove<?>> buildCodec(Instance<HealMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.hitboxSize(),
               this.offset(),
               Codec.FLOAT.fieldOf("health").forGetter(HealMove::getHealth),
               HealMove.HealTarget.CODEC.fieldOf("target").forGetter(HealMove::getTarget),
               Codec.BOOL.fieldOf("pacify_mobs").forGetter(HealMove::isPacifyMobs)
            )
            .apply(instance, this.applyAttackExtras(HealMove::new));
      }
   }
}
