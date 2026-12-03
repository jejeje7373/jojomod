package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.attack.moves.shared.CounterMissMove;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class SCCounterAttack extends AbstractCounterAttack<SCCounterAttack, SilverChariotEntity> {
   private final CounterMissMove<SilverChariotEntity> counterMiss = new CounterMissMove<>(20);

   public SCCounterAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<SCCounterAttack> getMoveType() {
      return SCCounterAttack.Type.INSTANCE;
   }

   public void whiff(@NonNull SilverChariotEntity attacker, @NonNull LivingEntity user) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         attacker.setMove(this.counterMiss, SilverChariotEntity.State.COUNTER_MISS);
         JCraft.stun(user, this.counterMiss.getDuration(), 0);
      }
   }

   public void counter(@NonNull SilverChariotEntity attacker, Entity countered, DamageSource counteredDamageSource) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         super.counter(attacker, countered, counteredDamageSource);
         if (countered instanceof LivingEntity ent) {
            JCraft.stun(ent, 30, 0);
            JUtils.cancelMoves(ent);
         }
      }
   }

   @NonNull
   protected SCCounterAttack getThis() {
      return this;
   }

   @NonNull
   public SCCounterAttack copy() {
      return this.copyExtras(new SCCounterAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<SCCounterAttack> {
      public static final SCCounterAttack.Type INSTANCE = new SCCounterAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SCCounterAttack>, SCCounterAttack> buildCodec(Instance<SCCounterAttack> instance) {
         return this.baseDefault(instance, SCCounterAttack::new);
      }
   }
}
