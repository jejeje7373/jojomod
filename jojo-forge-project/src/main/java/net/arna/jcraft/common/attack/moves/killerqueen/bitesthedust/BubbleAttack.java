package net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.BubbleProjectile;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import org.jetbrains.annotations.NotNull;

public final class BubbleAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<BubbleAttack<A>, A> {
   private WeakReference<BubbleProjectile> bubbleProjectile;

   public BubbleAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<BubbleAttack<A>> getMoveType() {
      return BubbleAttack.Type.INSTANCE.cast();
   }

   @Override
   public void tick(A attacker) {
      if (attacker.hasUser()) {
         this.tickBubble(attacker);
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      BubbleProjectile bubbleProjectile = new BubbleProjectile(attacker.getBaseEntity().level(), user);
      bubbleProjectile.pickup = Pickup.CREATIVE_ONLY;
      bubbleProjectile.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 0.5F, 0.0F);
      bubbleProjectile.setPos(attacker.getBaseEntity().position().add(0.0, 1.25, 0.0));
      attacker.getBaseEntity().level().addFreshEntity(bubbleProjectile);
      this.bubbleProjectile = new WeakReference<>(bubbleProjectile);
      JComponentPlatformUtils.getBombTracker(user).getMainBomb().setBomb(bubbleProjectile);
      return Set.of();
   }

   public void tickBubble(A stand) {
      BubbleProjectile bubbleProjectile = this.bubbleProjectile == null ? null : this.bubbleProjectile.get();
      if (bubbleProjectile != null && !bubbleProjectile.isInGround() && stand.hasUser()) {
         bubbleProjectile.setDeltaMovement(stand.getUserOrThrow().getLookAngle().scale(0.5));
         bubbleProjectile.hurtMarked = true;
      }
   }

   @NonNull
   protected BubbleAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BubbleAttack<A> copy() {
      return this.copyExtras(new BubbleAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BubbleAttack<?>> {
      public static final BubbleAttack.Type INSTANCE = new BubbleAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BubbleAttack<?>>, BubbleAttack<?>> buildCodec(Instance<BubbleAttack<?>> instance) {
         return this.baseDefault(instance, BubbleAttack::new);
      }
   }
}
