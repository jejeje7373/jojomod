package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.TheWorldOverHeavenEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;

public class ChargeOverwriteMove extends AbstractMove<ChargeOverwriteMove, TheWorldOverHeavenEntity> {
   private final int minChargeTime;

   public ChargeOverwriteMove(int cooldown, int windup, int duration, float moveDistance, int minChargeTime) {
      super(cooldown, windup, duration, moveDistance);
      this.minChargeTime = minChargeTime;
   }

   @NonNull
   @Override
   public MoveType<ChargeOverwriteMove> getMoveType() {
      return ChargeOverwriteMove.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(TheWorldOverHeavenEntity attacker, LivingEntity user) {
      return Set.of();
   }

   public boolean onInitMove(TheWorldOverHeavenEntity attacker, MoveClass moveClass) {
      if (attacker.getMoveStun() >= this.getDuration() - this.minChargeTime) {
         return false;
      } else {
         switch (moveClass) {
            case SPECIAL1:
               this.initFollowup(attacker, 1);
               break;
            case SPECIAL2:
               this.initFollowup(attacker, 2);
               break;
            case SPECIAL3:
               this.initFollowup(attacker, 3);
               break;
            default:
               return false;
         }

         return true;
      }
   }

   private void initFollowup(TheWorldOverHeavenEntity attacker, int type) {
      attacker.setOverwriteType(type);
      attacker.getMoveMap().initiateFollowup(attacker, this, false, 0);
      attacker.playSound((SoundEvent)JSoundRegistry.TWOH_OVERWRITE.get(), 1.0F, 1.0F);
   }

   @NonNull
   protected ChargeOverwriteMove getThis() {
      return this;
   }

   @NonNull
   public ChargeOverwriteMove copy() {
      return this.copyExtras(new ChargeOverwriteMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.minChargeTime));
   }

   public int getMinChargeTime() {
      return this.minChargeTime;
   }

   public static class Type extends AbstractMove.Type<ChargeOverwriteMove> {
      public static final ChargeOverwriteMove.Type INSTANCE = new ChargeOverwriteMove.Type();

      @NonNull
      @Override
      protected App<Mu<ChargeOverwriteMove>, ChargeOverwriteMove> buildCodec(Instance<ChargeOverwriteMove> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("min_charge_time").forGetter(ChargeOverwriteMove::getMinChargeTime)
            )
            .apply(instance, this.applyExtras(ChargeOverwriteMove::new));
      }
   }
}
