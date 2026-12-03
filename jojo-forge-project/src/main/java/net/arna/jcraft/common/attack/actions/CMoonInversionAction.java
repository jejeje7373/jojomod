package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.common.entity.stand.CMoonEntity;
import net.minecraft.world.entity.LivingEntity;

public class CMoonInversionAction extends MoveAction<CMoonInversionAction, CMoonEntity> {
   private final int time;
   private final float damage;
   private final boolean slow;

   public void perform(CMoonEntity attacker, LivingEntity user, Set<LivingEntity> targets) {
      targets.forEach(t -> attacker.addInversion(t, this.time, this.damage, this.slow));
   }

   @NonNull
   @Override
   public MoveActionType<CMoonInversionAction> getType() {
      return CMoonInversionAction.Type.INSTANCE;
   }

   public int getTime() {
      return this.time;
   }

   public float getDamage() {
      return this.damage;
   }

   public boolean isSlow() {
      return this.slow;
   }

   private CMoonInversionAction(int time, float damage, boolean slow) {
      this.time = time;
      this.damage = damage;
      this.slow = slow;
   }

   public static CMoonInversionAction addInversion(int time, float damage, boolean slow) {
      return new CMoonInversionAction(time, damage, slow);
   }

   public static class Type extends MoveActionType<CMoonInversionAction> {
      public static final CMoonInversionAction.Type INSTANCE = new CMoonInversionAction.Type();

      @Override
      public Codec<CMoonInversionAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(
                     this.runMoment(),
                     Codec.INT.fieldOf("time").forGetter(CMoonInversionAction::getTime),
                     Codec.FLOAT.fieldOf("damage").forGetter(CMoonInversionAction::getDamage),
                     Codec.BOOL.fieldOf("slow").forGetter(CMoonInversionAction::isSlow)
                  )
                  .apply(instance, this.apply(CMoonInversionAction::addInversion))
         );
      }
   }
}
