package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.NonNull;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.tickable.MagneticFields;
import net.arna.jcraft.common.tickable.RazorCoughs;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class RazorCoughAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<RazorCoughAttack<A>, A> {
   public RazorCoughAttack(int cooldown, int windup, int duration) {
      super(cooldown, windup, duration, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<RazorCoughAttack<A>> getMoveType() {
      return RazorCoughAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<Entity> filter = new HashSet<>(2);
      filter.add(user);
      filter.add(attacker.getBaseEntity());
      if (user.isVehicle()) {
         filter.addAll(user.getPassengers());
      }

      MagneticFields.forAllOfOwner(user, field -> {
         Set<LivingEntity> hit = JUtils.generateHitbox(attacker.getBaseEntity().level(), field.pos, field.getStrength(), filter);

         for (LivingEntity target : hit) {
            if (target instanceof StandEntity<?, ?> stand) {
               LivingEntity targetUser = stand.getUser();
               if (targetUser == null || hit.contains(targetUser)) {
                  continue;
               }

               target = targetUser;
            }

            RazorCoughs.add(user, target);
            target.playSound((SoundEvent)JSoundRegistry.METALLICA_RAZOR_VOMIT_PREPARE.get());
            int amplifier = 0;
            MobEffectInstance effect = target.getEffect((MobEffect)JStatusRegistry.HYPOXIA.get());
            if (effect != null) {
               amplifier = effect.getAmplifier() + 1;
            }

            target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.HYPOXIA.get(), 400, amplifier));
            if (target instanceof Player) {
               field.time = 0;
            } else {
               field.time -= 400;
            }
         }
      });
      return Set.of();
   }

   @Override
   public MoveSelectionResult specificMoveSelectionCriterion(
      A attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      LivingEntity user = attacker.getUserOrThrow();
      AtomicBoolean hitFound = new AtomicBoolean(false);
      Set<Entity> filter = Set.of(attacker.getBaseEntity(), user);
      MagneticFields.forAllOfOwner(user, field -> {
         Set<LivingEntity> hit = JUtils.generateHitboxNoDisplay(attacker.getBaseEntity().level(), field.pos, field.getStrength(), e -> !filter.contains(e));
         if (!hit.isEmpty()) {
            hitFound.set(true);
            return false;
         } else {
            return true;
         }
      });
      return hitFound.get() ? MoveSelectionResult.USE : MoveSelectionResult.STOP;
   }

   @NonNull
   protected RazorCoughAttack<A> getThis() {
      return this;
   }

   @NonNull
   public RazorCoughAttack<A> copy() {
      return this.copyExtras(new RazorCoughAttack<>(this.getCooldown(), this.getWindup(), this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<RazorCoughAttack<?>> {
      public static final RazorCoughAttack.Type INSTANCE = new RazorCoughAttack.Type();

      @NonNull
      @Override
      protected App<Mu<RazorCoughAttack<?>>, RazorCoughAttack<?>> buildCodec(Instance<RazorCoughAttack<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration()).apply(instance, this.applyExtras(RazorCoughAttack::new));
      }
   }
}
