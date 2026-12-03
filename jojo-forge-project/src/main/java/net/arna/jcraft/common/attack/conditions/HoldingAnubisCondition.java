package net.arna.jcraft.common.attack.conditions;

import com.mojang.serialization.Codec;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.minecraft.world.item.Item;

public class HoldingAnubisCondition extends MoveCondition<HoldingAnubisCondition, IAttacker<?, ?>> {
   @Override
   public boolean test(IAttacker<?, ?> attacker) {
      return attacker.getUserOrThrow().isHolding((Item)JItemRegistry.ANUBIS.get());
   }

   @NonNull
   @Override
   public MoveConditionType<HoldingAnubisCondition> getType() {
      return HoldingAnubisCondition.Type.INSTANCE;
   }

   private HoldingAnubisCondition() {
   }

   public static HoldingAnubisCondition holdingAnubis() {
      return new HoldingAnubisCondition();
   }

   public static class Type implements MoveConditionType<HoldingAnubisCondition> {
      public static final HoldingAnubisCondition.Type INSTANCE = new HoldingAnubisCondition.Type();

      @Override
      public Codec<HoldingAnubisCondition> getCodec() {
         return Codec.unit(HoldingAnubisCondition::new);
      }
   }
}
