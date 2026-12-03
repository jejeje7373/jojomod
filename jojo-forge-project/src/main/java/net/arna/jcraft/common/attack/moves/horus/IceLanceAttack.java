package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.LargeIcicleProjectile;
import net.arna.jcraft.common.entity.stand.HorusEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class IceLanceAttack extends AbstractMove<IceLanceAttack, HorusEntity> {
   public IceLanceAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<IceLanceAttack> getMoveType() {
      return IceLanceAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(HorusEntity attacker, LivingEntity user) {
      AbstractMove<?, ? super HorusEntity> move = attacker.getCurrentMove();
      if (move == null) {
         return Set.of();
      } else {
         LargeIcicleProjectile icicle = new LargeIcicleProjectile(attacker.level(), user);
         attacker.setLastLargeIcicle(icicle);
         Vec3i gravity = GravityChangerAPI.getGravityDirection(user).getNormal();
         Vec3 velocity = user.getLookAngle();
         double e = velocity.x;
         double f = velocity.y;
         double g = velocity.z;
         double l = velocity.horizontalDistance();
         icicle.moveTo(
            attacker.getX() - (double)gravity.getX() * 1.5,
            attacker.getY() - (double)gravity.getY() * 1.5,
            attacker.getZ() - (double)gravity.getZ() * 1.5,
            (float)(Mth.atan2(-e, -g) * 57.2957763671875),
            (float)(Mth.atan2(f, l) * 57.2957763671875)
         );
         icicle.setDeltaMovement(velocity.scale(1.75));
         icicle.markProjectile();
         icicle.lock();
         attacker.level().addFreshEntity(icicle);
         return Set.of();
      }
   }

   @NonNull
   protected IceLanceAttack getThis() {
      return this;
   }

   @NonNull
   public IceLanceAttack copy() {
      return this.copyExtras(new IceLanceAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<IceLanceAttack> {
      public static final IceLanceAttack.Type INSTANCE = new IceLanceAttack.Type();

      @NonNull
      @Override
      protected App<Mu<IceLanceAttack>, IceLanceAttack> buildCodec(Instance<IceLanceAttack> instance) {
         return this.baseDefault(instance, IceLanceAttack::new);
      }
   }
}
