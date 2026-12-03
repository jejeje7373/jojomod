package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.ProtectionEnchantment;

public class LightOnFireAction extends MoveAction<LightOnFireAction, IAttacker<?, ?>> {
   private final int duration;
   private boolean ignoreProtection;

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      for (LivingEntity target : targets) {
         int duration = this.duration;
         if (!this.ignoreProtection) {
            duration = ProtectionEnchantment.getFireAfterDampener(target, duration);
         }

         if (duration > target.getRemainingFireTicks()) {
            target.setRemainingFireTicks(duration);
         }
      }
   }

   @NonNull
   @Override
   public MoveActionType<LightOnFireAction> getType() {
      return LightOnFireAction.Type.INSTANCE;
   }

   public int getDuration() {
      return this.duration;
   }

   public boolean isIgnoreProtection() {
      return this.ignoreProtection;
   }

   private LightOnFireAction(int duration, boolean ignoreProtection) {
      this.duration = duration;
      this.ignoreProtection = ignoreProtection;
   }

   public static LightOnFireAction lightOnFire(int duration, boolean ignoreProtection) {
      return new LightOnFireAction(duration, ignoreProtection);
   }

   private LightOnFireAction(int duration) {
      this.duration = duration;
   }

   public static LightOnFireAction lightOnFire(int duration) {
      return new LightOnFireAction(duration);
   }

   public static final class Type extends MoveActionType<LightOnFireAction> {
      public static final LightOnFireAction.Type INSTANCE = new LightOnFireAction.Type();

      @Override
      public Codec<LightOnFireAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(
                     this.runMoment(),
                     ExtraCodecs.POSITIVE_INT.fieldOf("duration").forGetter(LightOnFireAction::getDuration),
                     Codec.BOOL.optionalFieldOf("ignore_protection", false).forGetter(LightOnFireAction::isIgnoreProtection)
                  )
                  .apply(instance, this.apply((duration, ignoreProtection) -> LightOnFireAction.lightOnFire(duration, ignoreProtection)))
         );
      }

      private Type() {
      }
   }
}
