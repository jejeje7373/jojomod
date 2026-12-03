package net.arna.jcraft.common.attack.moves.ranger;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.network.c2s.PlayerInputPacket;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.InputStateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class RangerRollMove extends AbstractMove<RangerRollMove, RangerSpec> {
   public static final int RECOVERY_TICKS = 4;
   private static final double ROLL_SPEED = 0.5;
   private static final float AUTOSTEP_HEIGHT = 1.0F;
   private static final float DEFAULT_STEP_HEIGHT = 0.6F;
   private final Map<RangerSpec, Vec3> rollVectors = new WeakHashMap<>();

   public RangerRollMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.mobilityType = MobilityType.DASH;
   }

   public void onInitiate(RangerSpec attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         this.rollVectors.put(attacker, createRollVector(user));
      }
   }

   private static Vec3 createRollVector(LivingEntity user) {
      int forward = 1;
      int side = 0;
      if (user instanceof ServerPlayer player) {
         InputStateManager input = PlayerInputPacket.getInputStateManager(player);
         forward = input.calcForward();
         side = input.calcSide();
         if (forward == 0 && side == 0) {
            forward = 1;
         }
      }

      double speed = 0.5;
      if (side != 0) {
         speed *= 0.75;
      }

      if (forward == -1) {
         speed *= 0.75;
      }

      float angle = (float)Math.atan2((double)side, (double)forward);
      return Vec3.directionFromRotation(0.0F, user.getYRot()).yRot(angle).scale(speed);
   }

   public void activeTick(RangerSpec attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         user.fallDistance = 0.0F;
         if (moveStun > 4) {
            user.setMaxUpStep(1.0F);
            Vec3 rollVector = this.rollVectors.get(attacker);
            if (rollVector != null) {
               Vec3 delta = user.getDeltaMovement();
               Vec3 next = delta.add(rollVector).scale(0.5);
               user.setDeltaMovement(next.x, delta.y, next.z);
               user.hurtMarked = true;
            }
         } else {
            user.setMaxUpStep(0.6F);
         }
      }
   }

   public void onDeactivate(RangerSpec attacker) {
      super.onDeactivate(attacker);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         user.setMaxUpStep(0.6F);
      }
   }

   @NonNull
   public Set<LivingEntity> perform(RangerSpec attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   @Override
   public MoveType<RangerRollMove> getMoveType() {
      return RangerRollMove.Type.INSTANCE;
   }

   @NonNull
   protected RangerRollMove getThis() {
      return this;
   }

   @NonNull
   public RangerRollMove copy() {
      return this.copyExtras(new RangerRollMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<RangerRollMove> {
      public static final RangerRollMove.Type INSTANCE = new RangerRollMove.Type();

      @NonNull
      @Override
      protected App<Mu<RangerRollMove>, RangerRollMove> buildCodec(Instance<RangerRollMove> instance) {
         return this.baseDefault(instance, RangerRollMove::new);
      }
   }
}
