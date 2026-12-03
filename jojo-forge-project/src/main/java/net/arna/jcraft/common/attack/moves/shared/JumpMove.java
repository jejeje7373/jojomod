package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class JumpMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<JumpMove<A>, A> {
   private final float strength;

   public JumpMove(int cooldown, int windup, int duration, float moveDistance, float strength) {
      super(cooldown, windup, duration, moveDistance);
      this.strength = strength;
      this.mobilityType = MobilityType.DASH;
   }

   @NonNull
   @Override
   public MoveType<JumpMove<A>> getMoveType() {
      return JumpMove.Type.INSTANCE.cast();
   }

   @Override
   public boolean conditionsMet(A attacker) {
      return super.conditionsMet(attacker) && attacker.getUser().onGround();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      if (user.onGround()) {
         Vec3 upVel = Vec3.atLowerCornerOf(GravityChangerAPI.getGravityDirection(user).getNormal()).scale(-0.5);
         Vec3 jumpVel = Vec3.directionFromRotation(user.getXRot(), user.getYRot()).scale((double)this.strength).add(upVel);
         JUtils.setVelocity(user, jumpVel.x, jumpVel.y, jumpVel.z);
      }

      return Set.of();
   }

   @NonNull
   protected JumpMove<A> getThis() {
      return this;
   }

   @NonNull
   public JumpMove<A> copy() {
      return this.copyExtras(new JumpMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.strength));
   }

   public float getStrength() {
      return this.strength;
   }

   public static class Type extends AbstractMove.Type<JumpMove<?>> {
      public static final JumpMove.Type INSTANCE = new JumpMove.Type();

      @NonNull
      @Override
      protected App<Mu<JumpMove<?>>, JumpMove<?>> buildCodec(Instance<JumpMove<?>> instance) {
         return this.baseDefault(instance)
            .and(Codec.FLOAT.fieldOf("strength").forGetter(JumpMove::getStrength))
            .apply(instance, this.applyExtras(JumpMove::new));
      }
   }
}
