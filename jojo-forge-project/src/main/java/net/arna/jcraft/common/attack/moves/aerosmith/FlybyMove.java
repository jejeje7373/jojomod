package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.Products.P3;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class FlybyMove extends AbstractMove<FlybyMove, AerosmithEntity> {
   private float range;

   public FlybyMove(int cooldown, float range) {
      super(cooldown, 0, 0, 0.0F);
      this.withRange(range);
   }

   public FlybyMove withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   public void onInitiate(AerosmithEntity attacker) {
      LivingEntity user = attacker.getUser();
      if (user != null) {
         Vec3 start = user.position().add(GravityChangerAPI.getEyeOffset(user));
         HitResult goal = JUtils.raycastAll(user, start, start.add(user.getLookAngle().scale((double)this.range)), Fluid.NONE);
         Vec3 target = goal.getLocation();
         attacker.setFlyState(AerosmithEntity.FlyState.FLYBY);
         attacker.setFlyTarget(target);
         if (!attacker.isRemote()) {
            attacker.setRemote(true);
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(AerosmithEntity attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   @Override
   public MoveType<FlybyMove> getMoveType() {
      return FlybyMove.Type.INSTANCE.cast();
   }

   @NonNull
   protected FlybyMove getThis() {
      return this;
   }

   @NonNull
   public FlybyMove copy() {
      return this.copyExtras(new FlybyMove(this.getCooldown(), this.getRange()));
   }

   public float getRange() {
      return this.range;
   }

   public static class Type extends AbstractMove.Type<FlybyMove> {
      public static final FlybyMove.Type INSTANCE = new FlybyMove.Type();

      protected RecordCodecBuilder<FlybyMove, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(FlybyMove::getRange);
      }

      protected P3<Mu<FlybyMove>, BaseMoveExtras, Integer, Float> bombDefault(Instance<FlybyMove> instance) {
         return instance.group(this.extras(), this.cooldown(), this.range());
      }

      @NonNull
      @Override
      protected App<Mu<FlybyMove>, FlybyMove> buildCodec(Instance<FlybyMove> instance) {
         return this.bombDefault(instance).apply(instance, this.applyExtras(FlybyMove::new));
      }
   }
}
