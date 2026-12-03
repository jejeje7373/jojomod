package net.arna.jcraft.common.attack.moves.goldexperience.requiem;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.entity.GERScorpionEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class LifeBeamAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<LifeBeamAttack<A>, A> {
   public LifeBeamAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<LifeBeamAttack<A>> getMoveType() {
      return LifeBeamAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      GERScorpionEntity scorpion = new GERScorpionEntity((EntityType<? extends Mob>)JEntityTypeRegistry.GER_SCORPION.get(), baseEntity.level());
      if (this.getChargeTime() >= 18) {
         scorpion.charge();
      }

      scorpion.setInitialVel(user.getLookAngle().scale(2.0));
      Vec3 ePos = baseEntity.getEyePosition();
      scorpion.moveTo(ePos.x, ePos.y, ePos.z, -user.getYRot() - 90.0F, baseEntity.getXRot());
      scorpion.setMaster(user);
      baseEntity.level().addFreshEntity(scorpion);
      return Set.of();
   }

   @NonNull
   protected LifeBeamAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LifeBeamAttack<A> copy() {
      return this.copyExtras(new LifeBeamAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<LifeBeamAttack<?>> {
      public static final LifeBeamAttack.Type INSTANCE = new LifeBeamAttack.Type();

      @NotNull
      @Override
      protected App<Mu<LifeBeamAttack<?>>, LifeBeamAttack<?>> buildCodec(Instance<LifeBeamAttack<?>> instance) {
         return this.baseDefault(instance, LifeBeamAttack::new);
      }
   }
}
