package net.arna.jcraft.common.attack.moves.metallica;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractHoldableMove;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.minecraft.world.entity.LivingEntity;

public class BisectChargeMove extends AbstractHoldableMove<BisectChargeMove, MetallicaEntity> {
   public BisectChargeMove(int cooldown, int windup, int duration, float moveDistance, int minimumCharge) {
      super(cooldown, windup, duration, moveDistance, minimumCharge);
   }

   @NonNull
   @Override
   public MoveType<BisectChargeMove> getMoveType() {
      return BisectChargeMove.Type.INSTANCE;
   }

   public boolean conditionsMet(MetallicaEntity attacker) {
      return super.conditionsMet(attacker) && (attacker.getIron() >= 24.0F || attacker.getBisectChargeTime() > 0);
   }

   public void onInitiate(MetallicaEntity attacker) {
      super.onInitiate(attacker);
      attacker.setBisectChargeTime(0);
   }

   public void activeTick(MetallicaEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (attacker.drainIron(2.0F)) {
         attacker.setBisectChargeTime(attacker.getBisectChargeTime() + 1);
      }
   }

   @NonNull
   public Set<LivingEntity> perform(MetallicaEntity attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   protected BisectChargeMove getThis() {
      return this;
   }

   @NonNull
   public BisectChargeMove copy() {
      return this.copyExtras(new BisectChargeMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getMinimumCharge()));
   }

   public static class Type extends AbstractHoldableMove.Type<BisectChargeMove> {
      public static final BisectChargeMove.Type INSTANCE = new BisectChargeMove.Type();

      @NonNull
      @Override
      protected App<Mu<BisectChargeMove>, BisectChargeMove> buildCodec(Instance<BisectChargeMove> instance) {
         return this.holdableDefault(instance, BisectChargeMove::new);
      }
   }
}
