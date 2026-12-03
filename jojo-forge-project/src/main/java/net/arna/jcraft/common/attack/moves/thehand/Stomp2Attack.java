package net.arna.jcraft.common.attack.moves.thehand;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractUppercutAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class Stomp2Attack<A extends IAttacker<? extends A, ?>> extends AbstractUppercutAttack<Stomp2Attack<A>, A> {
   public Stomp2Attack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, float strength
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, strength);
   }

   @NonNull
   @Override
   public MoveType<Stomp2Attack<A>> getMoveType() {
      return Stomp2Attack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      JComponentPlatformUtils.getShockwaveHandler(baseEntity.level())
         .addShockwave(baseEntity.position().add(user.getLookAngle()), new Vec3(GravityChangerAPI.getGravityDirection(baseEntity).step()), 2.5F);
      targets.forEach(livingEntity -> livingEntity.removeEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get()));
      return targets;
   }

   @NonNull
   protected Stomp2Attack<A> getThis() {
      return this;
   }

   @NonNull
   public Stomp2Attack<A> copy() {
      return this.copyExtras(
         new Stomp2Attack<>(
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

   public static class Type extends AbstractUppercutAttack.Type<Stomp2Attack<?>> {
      public static final Stomp2Attack.Type INSTANCE = new Stomp2Attack.Type();

      @NonNull
      @Override
      protected App<Mu<Stomp2Attack<?>>, Stomp2Attack<?>> buildCodec(Instance<Stomp2Attack<?>> instance) {
         return this.uppercutDefault(instance, Stomp2Attack::new);
      }
   }
}
