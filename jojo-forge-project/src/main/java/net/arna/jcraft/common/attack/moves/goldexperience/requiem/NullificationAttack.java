package net.arna.jcraft.common.attack.moves.goldexperience.requiem;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.attack.moves.shared.CounterMissMove;
import net.arna.jcraft.common.entity.stand.GEREntity;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class NullificationAttack extends AbstractCounterAttack<NullificationAttack, GEREntity> {
   private static final int COUNTER_STOP_TIME = 20;
   private final CounterMissMove<GEREntity> counterMiss = new CounterMissMove<>(20);

   public NullificationAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<NullificationAttack> getMoveType() {
      return NullificationAttack.Type.INSTANCE;
   }

   public void whiff(@NonNull GEREntity attacker, @NonNull LivingEntity user) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         attacker.setMove(this.counterMiss, GEREntity.State.COUNTER_MISS);
         JCraft.stun(attacker.getUser(), this.counterMiss.getDuration(), 0);
      }
   }

   public void counter(@NonNull GEREntity attacker, Entity countered, DamageSource counteredDamageSource) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         super.counter(attacker, countered, counteredDamageSource);
         if (countered != null && attacker.hasUser()) {
            JComponentPlatformUtils.getTimeStopData(countered).ifPresent(t -> t.setTicks(20));
            if (countered instanceof LivingEntity living) {
               JCraft.stun(living, 10, 0);
               JUtils.cancelMoves(living);
            }

            Vec3 eP = attacker.getEyePosition();
            JCraft.createParticle((ServerLevel)attacker.level(), eP.x, eP.y, eP.z, JParticleType.FLASH);
         }
      }
   }

   @NonNull
   protected NullificationAttack getThis() {
      return this;
   }

   @NonNull
   public NullificationAttack copy() {
      return this.copyExtras(new NullificationAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<NullificationAttack> {
      public static final NullificationAttack.Type INSTANCE = new NullificationAttack.Type();

      @NotNull
      @Override
      protected App<Mu<NullificationAttack>, NullificationAttack> buildCodec(Instance<NullificationAttack> instance) {
         return this.baseDefault(instance, NullificationAttack::new);
      }
   }
}
