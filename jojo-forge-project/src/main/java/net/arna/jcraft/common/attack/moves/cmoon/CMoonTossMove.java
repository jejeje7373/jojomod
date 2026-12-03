package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractTossMove;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class CMoonTossMove<A extends IAttacker<? extends A, ?>> extends AbstractTossMove<CMoonTossMove<A>, A> {
   public CMoonTossMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   public CMoonTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier);
   }

   public CMoonTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier, float spreadMultiplier) {
      super(cooldown, windup, duration, moveDistance, velocityMultiplier, spreadMultiplier);
   }

   @NonNull
   @Override
   public MoveType<CMoonTossMove<A>> getMoveType() {
      return CMoonTossMove.Type.INSTANCE.cast();
   }

   @Override
   protected void handleKnifeBundle(
      LivingEntity living, Level level, ItemStack itemStack, float velocity, float spreadMultiplier, boolean decrement, @NonNull Vec3 spawnPos
   ) {
      if (spawnPos == null) {
         throw new NullPointerException("spawnPos is marked non-null but is null");
      } else {
         LivingEntity owner = JUtils.getUserIfStand(living);

         for (int i = 0; i < 9; i++) {
            KnifeProjectile knife = new KnifeProjectile(level, owner);
            knife.setPos(spawnPos.add(level.random.triangle(0.0, 0.5), level.random.triangle(0.0, 0.5), level.random.triangle(0.0, 0.5)));
            knife.shootFromRotation(living, living.getXRot(), living.getYRot(), 0.0F, velocity, 5.0F * spreadMultiplier);
            knife.setNoGravity(true);
            level.addFreshEntity(knife);
         }

         if (decrement) {
            itemStack.shrink(1);
         }
      }
   }

   @Override
   protected void onTossed(A attacker, LivingEntity user, Entity thrown) {
      if (thrown != null) {
         thrown.setNoGravity(true);
      }
   }

   @NonNull
   protected CMoonTossMove<A> getThis() {
      return this;
   }

   @NonNull
   public CMoonTossMove<A> copy() {
      return this.copyExtras(
         new CMoonTossMove<>(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getVelocityMultiplier(), this.getSpreadMultiplier()
         )
      );
   }

   public static class Type extends AbstractTossMove.Type<CMoonTossMove<?>> {
      public static final CMoonTossMove.Type INSTANCE = new CMoonTossMove.Type();

      @NonNull
      @Override
      protected App<Mu<CMoonTossMove<?>>, CMoonTossMove<?>> buildCodec(Instance<CMoonTossMove<?>> instance) {
         return instance.group(this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.velocityMultiplier(), this.spreadMultiplier())
            .apply(instance, CMoonTossMove::new);
      }
   }
}
