package net.arna.jcraft.common.attack.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import org.jetbrains.annotations.NotNull;

public class MetallicaIronCondition extends MoveCondition<MetallicaIronCondition, MetallicaEntity> {
   private final float requiredIron;

   private MetallicaIronCondition(float minIron) {
      this.requiredIron = minIron;
   }

   public static MetallicaIronCondition atLeast(float minIron) {
      return new MetallicaIronCondition(minIron);
   }

   public boolean test(MetallicaEntity attacker) {
      return attacker.getIron() >= this.requiredIron;
   }

   @NotNull
   @Override
   public MoveConditionType<MetallicaIronCondition> getType() {
      return MetallicaIronCondition.Type.INSTANCE;
   }

   public float getRequiredIron() {
      return this.requiredIron;
   }

   public static class Type implements MoveConditionType<MetallicaIronCondition> {
      public static final MetallicaIronCondition.Type INSTANCE = new MetallicaIronCondition.Type();

      @Override
      public Codec<MetallicaIronCondition> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(Codec.FLOAT.fieldOf("min_iron").forGetter(MetallicaIronCondition::getRequiredIron))
                  .apply(instance, MetallicaIronCondition::new)
         );
      }
   }
}
