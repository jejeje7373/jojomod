package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractUppercutAttack;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class BackhandAttack<A extends IAttacker<? extends A, ?>> extends AbstractUppercutAttack<BackhandAttack<A>, A> {
   public BackhandAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, float strength
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, strength);
   }

   @NonNull
   @Override
   public MoveType<BackhandAttack<A>> getMoveType() {
      return BackhandAttack.Type.INSTANCE.cast();
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      boolean stillBlocking = JUtils.isBlocking(target);
      if (!stillBlocking) {
         AbstractPurpleHazeEntity.infect(target, 60, attacker.getUser());
      }
   }

   @NonNull
   protected BackhandAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BackhandAttack<A> copy() {
      return this.copyExtras(
         new BackhandAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getStrength()
         )
      );
   }

   public static class Type extends AbstractUppercutAttack.Type<BackhandAttack<?>> {
      public static final BackhandAttack.Type INSTANCE = new BackhandAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BackhandAttack<?>>, BackhandAttack<?>> buildCodec(Instance<BackhandAttack<?>> instance) {
         return this.uppercutDefault(instance, BackhandAttack::new);
      }
   }
}
