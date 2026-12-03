package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class GlideMove extends AbstractMove<GlideMove, TheFoolEntity> {
   public GlideMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.mobilityType = MobilityType.FLIGHT;
   }

   @NonNull
   @Override
   public MoveType<GlideMove> getMoveType() {
      return GlideMove.Type.INSTANCE;
   }

   public void activeTick(TheFoolEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         user.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 4, 4, true, false));
         double yVel = attacker.getRemoteJumpInput() ? 0.07 : 0.0;
         if (user.isFallFlying()) {
            yVel *= 0.001;
         }

         Vec3 rotVec = user.getLookAngle().scale(0.04);
         user.push(rotVec.x, yVel, rotVec.z);
         user.hurtMarked = true;
      }
   }

   @NonNull
   public Set<LivingEntity> perform(TheFoolEntity attacker, LivingEntity user) {
      attacker.setSand(false);
      return Set.of();
   }

   @Override
   public boolean preventsMoves() {
      return false;
   }

   @NonNull
   protected GlideMove getThis() {
      return this;
   }

   @NonNull
   public GlideMove copy() {
      return this.copyExtras(new GlideMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<GlideMove> {
      public static final GlideMove.Type INSTANCE = new GlideMove.Type();

      @NonNull
      @Override
      protected App<Mu<GlideMove>, GlideMove> buildCodec(Instance<GlideMove> instance) {
         return this.baseDefault(instance, GlideMove::new);
      }
   }
}
