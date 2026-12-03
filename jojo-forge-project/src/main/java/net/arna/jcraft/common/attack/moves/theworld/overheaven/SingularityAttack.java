package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SingularityAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<SingularityAttack<A>, A> {
   private final boolean blockBypass;

   public SingularityAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, boolean blockBypass
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.blockBypass = blockBypass;
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      Attacks.damageLogic(
         attacker.getEntityWorld(),
         target,
         new AttackData(
            kbVec,
            this.getStun(),
            this.getStunType().ordinal(),
            true,
            this.getDamage(),
            this.isLift(),
            this.getBlockStun(),
            damageSource,
            attacker.getUserOrThrow(),
            this.getHitAnimation(),
            attacker.getMoveUsage(),
            true,
            false
         )
      );
      if (this.blockBypass) {
         target.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
         JCraft.stun(target, this.getStun(), 0, attacker.getBaseEntity());
      }
   }

   @NonNull
   @Override
   public MoveType<SingularityAttack<A>> getMoveType() {
      return SingularityAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected SingularityAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SingularityAttack<A> copy() {
      return this.copyExtras(
         new SingularityAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.blockBypass
         )
      );
   }

   public boolean isBlockBypass() {
      return this.blockBypass;
   }

   public static class Type extends AbstractSimpleAttack.Type<SingularityAttack<?>> {
      public static final SingularityAttack.Type INSTANCE = new SingularityAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SingularityAttack<?>>, SingularityAttack<?>> buildCodec(Instance<SingularityAttack<?>> instance) {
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
               Codec.BOOL.fieldOf("block_bypass").forGetter(SingularityAttack::isBlockBypass)
            )
            .apply(instance, this.applyAttackExtras(SingularityAttack::new));
      }
   }
}
