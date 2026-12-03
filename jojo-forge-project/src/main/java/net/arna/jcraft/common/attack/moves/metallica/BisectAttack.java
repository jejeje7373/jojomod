package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.BisectProjectile;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.minecraft.world.entity.LivingEntity;

public class BisectAttack extends AbstractMove<BisectAttack, MetallicaEntity> {
   public BisectAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<BisectAttack> getMoveType() {
      return BisectAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      BisectProjectile bisect = new BisectProjectile(attacker.level(), user);
      bisect.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 2.0F, 0.0F);
      bisect.setScale((float)attacker.getBisectChargeTime() / 10.0F);
      attacker.level().addFreshEntity(bisect);
      return Set.of();
   }

   @NonNull
   protected BisectAttack getThis() {
      return this;
   }

   @NonNull
   public BisectAttack copy() {
      return this.copyExtras(new BisectAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BisectAttack> {
      public static final BisectAttack.Type INSTANCE = new BisectAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BisectAttack>, BisectAttack> buildCodec(Instance<BisectAttack> instance) {
         return this.baseDefault(instance, BisectAttack::new);
      }
   }
}
