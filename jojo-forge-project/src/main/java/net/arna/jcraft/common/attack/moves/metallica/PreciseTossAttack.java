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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class PreciseTossAttack extends AbstractMove<PreciseTossAttack, MetallicaEntity> {
   public PreciseTossAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<PreciseTossAttack> getMoveType() {
      return PreciseTossAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      Vec3 pos = attacker.position();
      Vec3 upVec = GravityChangerAPI.getEyeOffset(user);

      for (int i = 1; i < 4; i++) {
         ScalpelProjectile scalpel = ScalpelProjectile.fromMetallica(attacker);
         if (scalpel != null) {
            scalpel.setPos(pos.add(upVec.scale(0.25 * (double)i)));
            scalpel.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.25F, 0.0F);
            attacker.level().addFreshEntity(scalpel);
         }
      }

      return Set.of();
   }

   @NonNull
   protected PreciseTossAttack getThis() {
      return this;
   }

   @NonNull
   public PreciseTossAttack copy() {
      return this.copyExtras(new PreciseTossAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<PreciseTossAttack> {
      public static final PreciseTossAttack.Type INSTANCE = new PreciseTossAttack.Type();

      @NonNull
      @Override
      protected App<Mu<PreciseTossAttack>, PreciseTossAttack> buildCodec(Instance<PreciseTossAttack> instance) {
         return this.baseDefault(instance, PreciseTossAttack::new);
      }
   }
}
