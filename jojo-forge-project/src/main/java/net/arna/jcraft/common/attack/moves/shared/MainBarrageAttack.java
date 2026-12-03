package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class MainBarrageAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<MainBarrageAttack<A>, A> {
   private static final int MINING_BARRAGE_TIME = 200;
   private final float mineableHardness;
   private final int baseStun;
   private final int baseDuration;
   private boolean breakBlocks = false;

   public MainBarrageAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      int interval,
      float mineableHardness
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
      this.mineableHardness = mineableHardness;
      this.baseDuration = duration;
      this.baseStun = stun;
      this.withShockwaves();
      this.withHoldable();
   }

   @NonNull
   @Override
   public MoveType<MainBarrageAttack<A>> getMoveType() {
      return MainBarrageAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      this.breakBlocks = attacker.getUserOrThrow().isShiftKeyDown() && JServerConfig.MINING_BARRAGE.getValue();
      if (!mayBreak(attacker.getUser(), null)) {
         this.breakBlocks = false;
      }

      this.withDuration(this.breakBlocks ? 200 : this.baseDuration);
      super.onInitiate(attacker);
      this.withStun(this.breakBlocks ? 1 : this.baseStun);
   }

   @Override
   public boolean canFinish(A attacker) {
      return this.breakBlocks ? false : super.canFinish(attacker);
   }

   @Override
   public void onUserMoveInput(A attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      super.onUserMoveInput(attacker, type, pressed, moveInitiated);
      if (this.breakBlocks && type.getMoveClass() == this.getMoveClass() && !pressed) {
         attacker.cancelMove();
      }
   }

   @NonNull
   protected MainBarrageAttack<A> getThis() {
      return this;
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (this.breakBlocks) {
         ServerLevel serverWorld = (ServerLevel)user.level();
         Vec3 lookDirection = user.getLookAngle();
         Vec3 localUp = GravityChangerAPI.getEyeOffset(user);
         Entity miner = attacker.isRemote() ? attacker.getBaseEntity() : user;
         Vec3 baseLookPos = miner.position().add(lookDirection);
         this.tryBreak(serverWorld, BlockPos.containing(baseLookPos), user);
         this.tryBreak(serverWorld, BlockPos.containing(baseLookPos.add(localUp)), user);
         this.tryBreak(serverWorld, BlockPos.containing(baseLookPos.add(lookDirection)), user);
         this.tryBreak(serverWorld, BlockPos.containing(baseLookPos.add(lookDirection).add(localUp)), user);
      }

      return targets;
   }

   private void tryBreak(ServerLevel world, BlockPos pos, LivingEntity user) {
      if (mayBreak(user, pos, b -> b.getBlock().defaultDestroyTime() <= this.mineableHardness)) {
         world.destroyBlock(pos, true, user);
      }
   }

   @NonNull
   public MainBarrageAttack<A> copy() {
      return this.copyExtras(
         new MainBarrageAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getInterval(),
            this.mineableHardness
         )
      );
   }

   public float getMineableHardness() {
      return this.mineableHardness;
   }

   public static class Type extends AbstractBarrageAttack.Type<MainBarrageAttack<?>> {
      public static final MainBarrageAttack.Type INSTANCE = new MainBarrageAttack.Type();

      @NonNull
      @Override
      protected App<Mu<MainBarrageAttack<?>>, MainBarrageAttack<?>> buildCodec(Instance<MainBarrageAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               this.interval(),
               Codec.FLOAT.fieldOf("mineable_hardness").forGetter(MainBarrageAttack::getMineableHardness)
            )
            .apply(instance, this.applyAttackExtras(MainBarrageAttack::new));
      }
   }
}
