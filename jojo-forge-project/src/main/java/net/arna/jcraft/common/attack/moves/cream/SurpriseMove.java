package net.arna.jcraft.common.attack.moves.cream;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class SurpriseMove extends AbstractSurpriseMove<SurpriseMove> {
   public SurpriseMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<SurpriseMove> getMoveType() {
      return SurpriseMove.Type.INSTANCE;
   }

   @Override
   public void onInitiate(CreamEntity attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         Vec3 rotVec = user.getLookAngle();
         if (user.isShiftKeyDown()) {
            this.outPos = user.position().add(rotVec).toVector3f();
         } else {
            Vec3 eyePos = user.getEyePosition();
            HitResult hitResult = attacker.level()
               .clip(new ClipContext(eyePos, eyePos.add(rotVec.scale(16.0)), Block.COLLIDER, Fluid.NONE, user));
            this.outPos = hitResult.getLocation().toVector3f();
         }
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(CreamEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      this.outDir = GravityChangerAPI.getGravityDirection(attacker).step();
      this.outDir.mul(-1.0F);
      return targets;
   }

   @NonNull
   protected SurpriseMove getThis() {
      return this;
   }

   @NonNull
   public SurpriseMove copy() {
      return this.copyExtras(new SurpriseMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<SurpriseMove> {
      public static final SurpriseMove.Type INSTANCE = new SurpriseMove.Type();

      @NonNull
      @Override
      protected App<Mu<SurpriseMove>, SurpriseMove> buildCodec(Instance<SurpriseMove> instance) {
         return this.baseDefault(instance, SurpriseMove::new);
      }
   }
}
