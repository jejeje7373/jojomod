package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.ScalpelProjectile;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class FanTossAttack extends AbstractMove<FanTossAttack, MetallicaEntity> {
   public FanTossAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<FanTossAttack> getMoveType() {
      return FanTossAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      float offset = 10.0F;
      int index = 0;

      for (int i = 0; i < 5; i++) {
         ScalpelProjectile scalpel = ScalpelProjectile.fromMetallica(attacker);
         if (scalpel != null) {
            if (i % 2 == 0) {
               index -= i;
            } else {
               index += i;
            }

            float pitch = user.getXRot();
            float yaw = user.getYRot() + (float)index * 10.0F;
            Vec3 rotVec = RotationUtil.vecPlayerToWorld(RotationUtil.rotToVec(yaw, pitch), GravityChangerAPI.getGravityDirection(user));
            scalpel.shoot(rotVec.x, rotVec.y, rotVec.z, 1.75F, 0.1F);
            Vec3 upVec = GravityChangerAPI.getEyeOffset(attacker.getUserOrThrow());
            Vec3 heightOffset = upVec.scale(0.75);
            scalpel.setPos(attacker.getBaseEntity().position().add(heightOffset));
            attacker.level().addFreshEntity(scalpel);
         }
      }

      return Set.of();
   }

   @NonNull
   protected FanTossAttack getThis() {
      return this;
   }

   @NonNull
   public FanTossAttack copy() {
      return this.copyExtras(new FanTossAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<FanTossAttack> {
      public static final FanTossAttack.Type INSTANCE = new FanTossAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FanTossAttack>, FanTossAttack> buildCodec(Instance<FanTossAttack> instance) {
         return this.baseDefault(instance, FanTossAttack::new);
      }
   }
}
