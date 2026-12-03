package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.tickable.MagneticFields;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class CreateMagneticFieldMove extends AbstractMove<CreateMagneticFieldMove, MetallicaEntity> {
   public static final float IRON_COST = 10.0F;

   public CreateMagneticFieldMove(int cooldown, int windup, int duration) {
      super(cooldown, windup, duration, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<CreateMagneticFieldMove> getMoveType() {
      return CreateMagneticFieldMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      Vec3 eyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
      Vec3 rotVec = user.getLookAngle();
      HitResult hitResult = JUtils.raycastAll(user, eyePos, eyePos.add(rotVec.scale(12.0)), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE);
      Vec3 hitPos = hitResult.getLocation();
      JComponentPlatformUtils.getCooldowns(user).setCooldown(CooldownType.STAND_SP2, 400);
      MagneticFields.createField(
         (ServerLevel)user.level(), user, hitPos.subtract(Vec3.atLowerCornerOf(GravityChangerAPI.getGravityDirection(user).getNormal()).scale(2.0))
      );
      attacker.drainIron(10.0F);
      return Set.of();
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      MetallicaEntity attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return attacker.distanceToSqr(target) > 4.0 && attacker.getRandom().nextFloat() < 0.03F ? MoveSelectionResult.USE : MoveSelectionResult.PASS;
   }

   @NonNull
   protected CreateMagneticFieldMove getThis() {
      return this;
   }

   @NonNull
   public CreateMagneticFieldMove copy() {
      return this.copyExtras(new CreateMagneticFieldMove(this.getCooldown(), this.getWindup(), this.getDuration()));
   }

   public static class Type extends AbstractMove.Type<CreateMagneticFieldMove> {
      public static final CreateMagneticFieldMove.Type INSTANCE = new CreateMagneticFieldMove.Type();

      @NonNull
      @Override
      protected App<Mu<CreateMagneticFieldMove>, CreateMagneticFieldMove> buildCodec(Instance<CreateMagneticFieldMove> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration()).apply(instance, this.applyExtras(CreateMagneticFieldMove::new));
      }
   }
}
