package net.arna.jcraft.common.attack.moves.thesun;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;

public class MeteorShowerAttack extends AbstractBarrageAttack<MeteorShowerAttack, TheSunEntity> {
   public MeteorShowerAttack(int cooldown, int windup, int duration, int interval) {
      super(cooldown, windup, duration, 0.0F, 0.0F, 0, 0.0F, 0.0F, 0.0F, interval);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<MeteorShowerAttack> getMoveType() {
      return MeteorShowerAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(TheSunEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);

      for (int i = 0; (double)i < (double)attacker.getRawScale() * 1.5; i++) {
         FireMeteorAttack.fireMeteor(attacker, user, attacker.randomPos(), JUtils.randUnitVec(attacker.getRandom()), 1.25F, 0.0F);
      }

      return targets;
   }

   @NonNull
   protected MeteorShowerAttack getThis() {
      return this;
   }

   @NonNull
   public MeteorShowerAttack copy() {
      return this.copyExtras(new MeteorShowerAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getInterval()));
   }

   public static class Type extends AbstractBarrageAttack.Type<MeteorShowerAttack> {
      public static final MeteorShowerAttack.Type INSTANCE = new MeteorShowerAttack.Type();

      @NonNull
      @Override
      protected App<Mu<MeteorShowerAttack>, MeteorShowerAttack> buildCodec(Instance<MeteorShowerAttack> instance) {
         return instance.group(this.extras(), this.attackExtras(), this.cooldown(), this.windup(), this.duration(), this.interval())
            .apply(instance, this.applyAttackExtras(MeteorShowerAttack::new));
      }
   }
}
