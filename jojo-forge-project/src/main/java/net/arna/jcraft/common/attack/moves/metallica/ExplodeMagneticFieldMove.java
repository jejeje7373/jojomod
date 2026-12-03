package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.tickable.MagneticFields;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ExplodeMagneticFieldMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<ExplodeMagneticFieldMove<A>, A> {
   public ExplodeMagneticFieldMove(int cooldown, int windup, int duration) {
      super(cooldown, windup, duration, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<ExplodeMagneticFieldMove<A>> getMoveType() {
      return ExplodeMagneticFieldMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Vec3 eyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
      Vec3 rotVec = user.getLookAngle();
      HitResult hitResult = JUtils.raycastAll(user, eyePos, eyePos.add(rotVec.scale(64.0)), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE);
      Vec3 hitPos = hitResult.getLocation();
      MagneticFields.MagneticField field = MagneticFields.nearestOfOwnerTo(user, hitPos);
      if (field != null) {
         field.explode();
      }

      return Set.of();
   }

   @NonNull
   protected ExplodeMagneticFieldMove<A> getThis() {
      return this;
   }

   @NonNull
   public ExplodeMagneticFieldMove<A> copy() {
      return this.copyExtras(new ExplodeMagneticFieldMove<>(this.getCooldown(), this.getWindup(), this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<ExplodeMagneticFieldMove<?>> {
      public static final ExplodeMagneticFieldMove.Type INSTANCE = new ExplodeMagneticFieldMove.Type();

      @NonNull
      @Override
      protected App<Mu<ExplodeMagneticFieldMove<?>>, ExplodeMagneticFieldMove<?>> buildCodec(Instance<ExplodeMagneticFieldMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration()).apply(instance, this.applyExtras(ExplodeMagneticFieldMove::new));
      }
   }
}
