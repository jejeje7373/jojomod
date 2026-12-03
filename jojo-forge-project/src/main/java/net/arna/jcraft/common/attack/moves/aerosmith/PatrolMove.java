package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.Products.P4;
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
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class PatrolMove extends AbstractMove<PatrolMove, AerosmithEntity> {
   private float range;
   private float radius;

   public PatrolMove(int cooldown, float range, float radius) {
      super(cooldown, 0, 0, 0.0F);
      this.withRange(range);
      this.withRadius(radius);
   }

   public PatrolMove withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   public PatrolMove withRadius(float radius) {
      this.radius = radius;
      return this.getThis();
   }

   public void onInitiate(AerosmithEntity attacker) {
      LivingEntity user = attacker.getUser();
      if (user != null) {
         if (user.isShiftKeyDown()) {
            attacker.setPatrolDirection(attacker.getPatrolDirection().invert());
            return;
         }

         Vec3 userEyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
         Vec3 rotVec = user.getLookAngle();
         HitResult goal = JUtils.raycastAll(
            user, userEyePos, userEyePos.add(rotVec.scale((double)this.getRange())), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(EntitySelector.NO_SPECTATORS)
         );
         attacker.patrol(goal.getLocation(), this.radius);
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
   public MoveType<PatrolMove> getMoveType() {
      return PatrolMove.Type.INSTANCE.cast();
   }

   @NonNull
   protected PatrolMove getThis() {
      return this;
   }

   @NonNull
   public PatrolMove copy() {
      return this.copyExtras(new PatrolMove(this.getCooldown(), this.getRange(), this.getRadius()));
   }

   public float getRange() {
      return this.range;
   }

   public float getRadius() {
      return this.radius;
   }

   public static class Type extends AbstractMove.Type<PatrolMove> {
      public static final PatrolMove.Type INSTANCE = new PatrolMove.Type();

      protected RecordCodecBuilder<PatrolMove, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(PatrolMove::getRange);
      }

      protected RecordCodecBuilder<PatrolMove, Float> radius() {
         return Codec.FLOAT.fieldOf("radius").forGetter(PatrolMove::getRadius);
      }

      protected P4<Mu<PatrolMove>, BaseMoveExtras, Integer, Float, Float> bombDefault(Instance<PatrolMove> instance) {
         return instance.group(this.extras(), this.cooldown(), this.range(), this.radius());
      }

      @NonNull
      @Override
      protected App<Mu<PatrolMove>, PatrolMove> buildCodec(Instance<PatrolMove> instance) {
         return this.bombDefault(instance).apply(instance, this.applyExtras(PatrolMove::new));
      }
   }
}
