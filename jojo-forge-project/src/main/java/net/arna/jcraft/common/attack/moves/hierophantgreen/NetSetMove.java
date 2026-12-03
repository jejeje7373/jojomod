package net.arna.jcraft.common.attack.moves.hierophantgreen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.projectile.HGNetEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class NetSetMove<A extends StandEntity<? extends A, ?>> extends AbstractMove<NetSetMove<A>, A> {
   public NetSetMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<NetSetMove<A>> getMoveType() {
      return NetSetMove.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Direction gravity = GravityChangerAPI.getGravityDirection(attacker);
      HGNetEntity net = new HGNetEntity(attacker.level());
      net.setSkin(attacker.getSkin());
      net.moveTo(
         attacker.getX() + (double)gravity.getStepX(),
         attacker.getY() + (double)gravity.getStepY(),
         attacker.getZ() + (double)gravity.getStepZ(),
         attacker.getRandom().nextFloat() * 360.0F,
         attacker.getRandom().nextFloat() * 360.0F
      );
      net.setMaster(user);
      attacker.level().addFreshEntity(net);
      GravityChangerAPI.addGravity(net, new Gravity(gravity, 0, 32767, "_spawn"));
      return Set.of();
   }

   @NonNull
   protected NetSetMove<A> getThis() {
      return this;
   }

   @NonNull
   public NetSetMove<A> copy() {
      return this.copyExtras(new NetSetMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<NetSetMove<?>> {
      public static final NetSetMove.Type INSTANCE = new NetSetMove.Type();

      @NotNull
      @Override
      protected App<Mu<NetSetMove<?>>, NetSetMove<?>> buildCodec(Instance<NetSetMove<?>> instance) {
         return this.baseDefault(instance, NetSetMove::new);
      }
   }
}
