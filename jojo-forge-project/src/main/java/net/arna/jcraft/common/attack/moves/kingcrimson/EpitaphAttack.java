package net.arna.jcraft.common.attack.moves.kingcrimson;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.attack.moves.shared.CounterMissMove;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class EpitaphAttack extends AbstractCounterAttack<EpitaphAttack, KingCrimsonEntity> {
   private final CounterMissMove<KingCrimsonEntity> counterMiss = new CounterMissMove<>(20);

   public EpitaphAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<EpitaphAttack> getMoveType() {
      return EpitaphAttack.Type.INSTANCE;
   }

   public void whiff(@NonNull KingCrimsonEntity attacker, @NonNull LivingEntity user) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         attacker.setMove(this.counterMiss, KingCrimsonEntity.State.COUNTER_MISS);
         JCraft.stun(user, this.counterMiss.getDuration(), 0);
         attacker.playSound((SoundEvent)JSoundRegistry.KC_RAGE.get(), 1.0F, 1.0F);
      }
   }

   public void counter(@NonNull KingCrimsonEntity attacker, Entity countered, DamageSource counteredDamageSource) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         super.counter(attacker, countered, counteredDamageSource);
         if (countered != null) {
            LivingEntity user = attacker.getUserOrThrow();
            Vec3 ePos = countered.position();
            if (!countered.isInWall()) {
               Vec3 uPos = user.position();
               countered.teleportToWithTicket(uPos.x, uPos.y, uPos.z);
               user.teleportToWithTicket(ePos.x, ePos.y, ePos.z);
            }

            user.lookAt(Anchor.EYES, countered.getEyePosition());
            if (countered instanceof LivingEntity livingEntity) {
               JCraft.stun(livingEntity, 20, 0);
               JUtils.cancelMoves(livingEntity);
            }

            attacker.level()
               .playSound(null, ePos.x, ePos.y, ePos.z, (SoundEvent)JSoundRegistry.TE_TP.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
         }
      }
   }

   @NonNull
   protected EpitaphAttack getThis() {
      return this;
   }

   @NonNull
   public EpitaphAttack copy() {
      return this.copyExtras(new EpitaphAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<EpitaphAttack> {
      public static final EpitaphAttack.Type INSTANCE = new EpitaphAttack.Type();

      @NonNull
      @Override
      protected App<Mu<EpitaphAttack>, EpitaphAttack> buildCodec(Instance<EpitaphAttack> instance) {
         return this.baseDefault(instance, EpitaphAttack::new);
      }
   }
}
