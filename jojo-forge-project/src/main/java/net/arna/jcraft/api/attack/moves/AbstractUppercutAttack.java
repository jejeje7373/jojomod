package net.arna.jcraft.api.attack.moves;

import com.mojang.datafixers.Products.P12;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function10;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.common.attack.core.data.AttackMoveExtras;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public abstract class AbstractUppercutAttack<T extends AbstractUppercutAttack<T, A>, A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<T, A> {
   private final float strength;

   protected AbstractUppercutAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, float strength
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.strength = strength;
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Vec3 upDir = new Vec3(GravityChangerAPI.getGravityDirection(user).step()).scale((double)(-this.strength));

      for (LivingEntity target : targets) {
         JUtils.addVelocity(target, upDir);
      }

      return targets;
   }

   public float getStrength() {
      return this.strength;
   }

   public abstract static class Type<M extends AbstractUppercutAttack<? extends M, ?>> extends AbstractSimpleAttack.Type<M> {
      protected RecordCodecBuilder<M, Float> strength() {
         return Codec.FLOAT.fieldOf("strength").forGetter(AbstractUppercutAttack::getStrength);
      }

      protected P12<Mu<M>, BaseMoveExtras, AttackMoveExtras, Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Float> uppercutDefault(
         Instance<M> instance
      ) {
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
            this.strength()
         );
      }

      protected App<Mu<M>, M> uppercutDefault(
         Instance<M> instance, Function10<Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Float, M> function
      ) {
         return this.uppercutDefault(instance).apply(instance, this.applyAttackExtras(function));
      }
   }
}
