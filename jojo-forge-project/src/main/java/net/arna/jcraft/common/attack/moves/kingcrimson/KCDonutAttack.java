package net.arna.jcraft.common.attack.moves.kingcrimson;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class KCDonutAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<KCDonutAttack<A>, A> {
   public KCDonutAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @Override
   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      super.processTarget(attacker, target, kbVec, damageSource);
      LivingEntity baseEntity = attacker.getBaseEntity();
      Vec3 pos = baseEntity.position().add(baseEntity.getLookAngle().scale(1.5));
      target.teleportToWithTicket(pos.x, target.getY(), pos.z);
   }

   @NonNull
   @Override
   public MoveType<KCDonutAttack<A>> getMoveType() {
      return KCDonutAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected KCDonutAttack<A> getThis() {
      return this;
   }

   @NonNull
   public KCDonutAttack<A> copy() {
      return this.copyExtras(
         new KCDonutAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<KCDonutAttack<?>> {
      public static final KCDonutAttack.Type INSTANCE = new KCDonutAttack.Type();

      @NonNull
      @Override
      protected App<Mu<KCDonutAttack<?>>, KCDonutAttack<?>> buildCodec(Instance<KCDonutAttack<?>> instance) {
         return this.attackDefault(instance, KCDonutAttack::new);
      }
   }
}
