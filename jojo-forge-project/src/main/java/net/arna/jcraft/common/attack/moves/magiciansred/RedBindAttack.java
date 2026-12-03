package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.projectile.RedBindEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;

public final class RedBindAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<RedBindAttack<A>, A> {
   public RedBindAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<RedBindAttack<A>> getMoveType() {
      return RedBindAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (targets.isEmpty()) {
         return targets;
      } else {
         LivingEntity boundEntity = JUtils.getUserIfStand(targets.stream().findFirst().orElseThrow());
         if (JUtils.isBlocking(boundEntity)) {
            return Set.of();
         } else {
            StandEntity<?, ?> boundStand = JUtils.getStand(boundEntity);
            if (boundStand != null) {
               boundStand.setCurrentMove(null);
               boundStand.setMoveStun(0);
               boundStand.desummon();
            }

            boundEntity.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
            JCraft.stun(boundEntity, 60, 0, user);
            RedBindEntity redBind = new RedBindEntity(attacker.getEntityWorld());
            redBind.setPos(boundEntity.position());
            redBind.setMaster(user);
            redBind.setBoundEntity(boundEntity);
            attacker.getEntityWorld().addFreshEntity(redBind);
            return targets;
         }
      }
   }

   @NonNull
   protected RedBindAttack<A> getThis() {
      return this;
   }

   @NonNull
   public RedBindAttack<A> copy() {
      return this.copyExtras(
         new RedBindAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<RedBindAttack<?>> {
      public static final RedBindAttack.Type INSTANCE = new RedBindAttack.Type();

      @NonNull
      @Override
      protected App<Mu<RedBindAttack<?>>, RedBindAttack<?>> buildCodec(Instance<RedBindAttack<?>> instance) {
         return this.attackDefault(instance, RedBindAttack::new);
      }
   }
}
