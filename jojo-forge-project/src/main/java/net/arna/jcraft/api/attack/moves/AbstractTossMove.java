package net.arna.jcraft.api.attack.moves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.common.item.KnifeBundleItem;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractTossMove<T extends AbstractTossMove<T, A>, A extends IAttacker<? extends A, ?>> extends AbstractMove<T, A> {
   private final float velocityMultiplier;
   private final float spreadMultiplier;

   public AbstractTossMove(int cooldown, int windup, int duration, float moveDistance) {
      this(cooldown, windup, duration, moveDistance, 0.025F);
   }

   public AbstractTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier) {
      this(cooldown, windup, duration, moveDistance, velocityMultiplier, 1.0F);
   }

   public AbstractTossMove(int cooldown, int windup, int duration, float moveDistance, float velocityMultiplier, float spreadMultiplier) {
      super(cooldown, windup, duration, moveDistance);
      this.velocityMultiplier = velocityMultiplier;
      this.spreadMultiplier = spreadMultiplier;
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity base = attacker.getBaseEntity();
      if (base.level().isClientSide()) {
         return Set.of();
      } else {
         ItemStack itemStack = base.getItemInHand(InteractionHand.MAIN_HAND);
         if (itemStack.isEmpty()) {
            return Set.of();
         } else {
            if (itemStack.getItem() instanceof KnifeBundleItem) {
               this.handleKnifeBundle(
                  base, base.level(), itemStack, (float)this.getChargeTime() * this.velocityMultiplier, this.spreadMultiplier, true, this.getSpawnPos(base)
               );
            } else {
               Entity thrown = JUtils.tossItem(
                  base, base.level(), itemStack, (float)this.getChargeTime() * this.velocityMultiplier, this.spreadMultiplier, true, this.getSpawnPos(base)
               );
               this.onTossed(attacker, user, thrown);
            }

            return Set.of();
         }
      }
   }

   @NonNull
   protected Vec3 getSpawnPos(@NonNull LivingEntity base) {
      if (base == null) {
         throw new NullPointerException("base is marked non-null but is null");
      } else {
         return base.position().add(JUtils.getEyePos(base));
      }
   }

   protected void handleKnifeBundle(
      LivingEntity living, Level level, ItemStack itemStack, float velocity, float spreadMultiplier, boolean decrement, @NonNull Vec3 spawnPos
   ) {
      if (spawnPos == null) {
         throw new NullPointerException("spawnPos is marked non-null but is null");
      } else {
         JUtils.tossItem(living, level, itemStack, velocity, spreadMultiplier, decrement, spawnPos);
      }
   }

   protected void onTossed(A attacker, LivingEntity user, @Nullable Entity thrown) {
   }

   @Override
   public void onCancel(A attacker) {
      LivingEntity base = attacker.getBaseEntity();
      Containers.dropItemStack(base.level(), base.getX(), base.getY(), base.getZ(), base.getItemInHand(InteractionHand.MAIN_HAND));
   }

   public float getVelocityMultiplier() {
      return this.velocityMultiplier;
   }

   public float getSpreadMultiplier() {
      return this.spreadMultiplier;
   }

   public abstract static class Type<T extends AbstractTossMove<? extends T, ?>> extends AbstractMove.Type<T> {
      protected RecordCodecBuilder<T, Float> velocityMultiplier() {
         return Codec.FLOAT.fieldOf("velocityMultiplier").forGetter(AbstractTossMove::getVelocityMultiplier);
      }

      protected RecordCodecBuilder<T, Float> spreadMultiplier() {
         return Codec.FLOAT.fieldOf("spreadMultiplier").forGetter(AbstractTossMove::getSpreadMultiplier);
      }
   }
}
