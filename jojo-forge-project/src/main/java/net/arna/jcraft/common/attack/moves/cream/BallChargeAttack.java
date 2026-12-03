package net.arna.jcraft.common.attack.moves.cream;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class BallChargeAttack extends AbstractMove<BallChargeAttack, CreamEntity> {
   private final boolean downward;

   public BallChargeAttack(int cooldown, int windup, int duration, float moveDistance, boolean downward) {
      super(cooldown, windup, duration, moveDistance);
      this.downward = downward;
   }

   @NotNull
   @Override
   public MoveType<BallChargeAttack> getMoveType() {
      return BallChargeAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(CreamEntity attacker, LivingEntity user) {
      attacker.playSound((SoundEvent)JSoundRegistry.CREAM_CHARGE.get(), 1.0F, 1.0F);
      attacker.setCharging(true);
      attacker.setChargeDir(user.getLookAngle().scale(0.5));
      attacker.setVoidTime(15);
      return Set.of();
   }

   public void activeTick(CreamEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      LivingEntity user = attacker.getUser();
      if (this.downward
         && !attacker.level().isClientSide()
         && attacker.getVoidTime() > 0
         && user != null
         && attacker.isCharging()
         && attacker.getChargeDir() != null
         && !attacker.isFree()) {
         attacker.setChargeDir(
            attacker.getChargeDir().add(new Vec3(GravityChangerAPI.getGravityDirection(user).step()).scale(0.1)).normalize().scale(0.5)
         );
      }
   }

   @NonNull
   protected BallChargeAttack getThis() {
      return this;
   }

   @NonNull
   public BallChargeAttack copy() {
      return this.copyExtras(new BallChargeAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.isDownward()));
   }

   public boolean isDownward() {
      return this.downward;
   }

   public static class Type extends AbstractMove.Type<BallChargeAttack> {
      public static final BallChargeAttack.Type INSTANCE = new BallChargeAttack.Type();

      @NotNull
      @Override
      protected App<Mu<BallChargeAttack>, BallChargeAttack> buildCodec(Instance<BallChargeAttack> instance) {
         return this.baseDefault(instance)
            .and(Codec.BOOL.fieldOf("downward").forGetter(BallChargeAttack::isDownward))
            .apply(instance, this.applyExtras(BallChargeAttack::new));
      }
   }
}
