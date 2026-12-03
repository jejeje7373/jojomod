package net.arna.jcraft.common.attack.moves.goldexperience.requiem;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.GEREntity;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatEntry;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class FlightMove extends AbstractMove<FlightMove, GEREntity> {
   private final int flightTime;

   public FlightMove(int cooldown, int windup, int duration, float moveDistance, int flightTime) {
      super(cooldown, windup, duration, moveDistance);
      this.flightTime = flightTime;
      this.mobilityType = MobilityType.FLIGHT;
   }

   @NotNull
   @Override
   public MoveType<FlightMove> getMoveType() {
      return FlightMove.Type.INSTANCE;
   }

   public void tick(GEREntity attacker) {
      this.tickFlight(attacker);
   }

   @NonNull
   public Set<LivingEntity> perform(GEREntity attacker, LivingEntity user) {
      attacker.setFlightTime(this.flightTime);
      return Set.of();
   }

   public void tickFlight(GEREntity attacker) {
      if (attacker.hasUser()) {
         LivingEntity user = attacker.getUserOrThrow();
         int flightTime = attacker.getFlightTime();
         attacker.setFlightTime(--flightTime);
         if (!(user instanceof Player) && flightTime > 1) {
            double y = user.getY();
            Vec3 vel = new Vec3(user.getDeltaMovement().x, 0.0, user.getDeltaMovement().z);
            LivingEntity targetEntity = null;
            CombatEntry mostDamagingOpponent = user.getCombatTracker().getMostSignificantFall();
            if (mostDamagingOpponent != null && mostDamagingOpponent.source().getEntity() instanceof LivingEntity livingTarget) {
               targetEntity = livingTarget;
            }

            if (targetEntity == null && user instanceof Mob mob) {
               targetEntity = mob.getTarget();
            }

            if (targetEntity == null) {
               targetEntity = user.getLastHurtByMob();
            }

            Vec3 target = targetEntity != null
               ? targetEntity.getEyePosition()
               : attacker.position().add(Math.sin((double)attacker.tickCount * 0.2) * 3.0, 0.0, Math.cos((double)attacker.tickCount * 0.2) * 3.0);
            double dY = Mth.clamp(target.y() - y, -1.0, 1.0);
            y += dY;
            vel = vel.add(target.subtract(user.position()).normalize()).scale(0.4);
            user.setDeltaMovement(vel);
            user.setPosRaw(user.getX(), y, user.getZ());
            user.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 5, 1, true, false));
         }
      }
   }

   @NonNull
   protected FlightMove getThis() {
      return this;
   }

   @NonNull
   public FlightMove copy() {
      return this.copyExtras(new FlightMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getFlightTime()));
   }

   public int getFlightTime() {
      return this.flightTime;
   }

   public static class Type extends AbstractMove.Type<FlightMove> {
      public static final FlightMove.Type INSTANCE = new FlightMove.Type();

      @NotNull
      @Override
      protected App<Mu<FlightMove>, FlightMove> buildCodec(Instance<FlightMove> instance) {
         return this.baseDefault(instance)
            .and(ExtraCodecs.NON_NEGATIVE_INT.fieldOf("flight_time").forGetter(FlightMove::getFlightTime))
            .apply(instance, this.applyExtras(FlightMove::new));
      }
   }
}
