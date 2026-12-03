package net.arna.jcraft.common.attack.moves.madeinheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.common.entity.stand.MadeInHeavenEntity;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class JudgementAttack extends AbstractBarrageAttack<JudgementAttack, MadeInHeavenEntity> {
   private Vec3 initPos;
   private Vec3 initRot;

   public JudgementAttack(int cooldown, int windup, int duration, float moveDistance, int interval) {
      super(cooldown, windup, duration, moveDistance, 0.0F, 0, 0.0F, 0.0F, 0.0F, interval);
   }

   @NonNull
   @Override
   public MoveType<JudgementAttack> getMoveType() {
      return JudgementAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MadeInHeavenEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = Set.of();
      if (attacker.getMoveStun() > 1) {
         if (this.getBlow(attacker) > 0) {
            RandomSource random = attacker.getRandom();
            targets = SpeedSliceAttack.doSpeedSlice(
               attacker,
               this.initPos.add(this.initRot.scale(random.triangle(2.0, 2.0))),
               this.initPos.add(random.triangle(0.0, 5.0), random.triangle(0.0, 5.0), random.triangle(0.0, 5.0)),
               1.0F,
               0.1F,
               1.75F,
               20,
               1
            );
         } else {
            this.initPos = user.position();
            this.initRot = Vec3.directionFromRotation(0.0F, user.getYRot());
         }
      } else {
         targets = SpeedSliceAttack.doSpeedSlice(
            attacker, this.initPos.subtract(user.getLookAngle().scale(3.0)), this.initPos.add(this.initRot.scale(10.0)), 6.0F, 3.0F, 2.0F, 5, 3
         );
      }

      return targets;
   }

   @NonNull
   protected JudgementAttack getThis() {
      return this;
   }

   @NonNull
   public JudgementAttack copy() {
      return this.copyExtras(new JudgementAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getInterval()));
   }

   public static class Type extends AbstractBarrageAttack.Type<JudgementAttack> {
      public static final JudgementAttack.Type INSTANCE = new JudgementAttack.Type();

      @NonNull
      @Override
      protected App<Mu<JudgementAttack>, JudgementAttack> buildCodec(Instance<JudgementAttack> instance) {
         return instance.group(this.extras(), this.attackExtras(), this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.interval())
            .apply(instance, this.applyAttackExtras(JudgementAttack::new));
      }
   }
}
