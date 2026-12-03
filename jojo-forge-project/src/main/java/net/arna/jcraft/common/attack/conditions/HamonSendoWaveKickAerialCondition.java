package net.arna.jcraft.common.attack.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;
import net.arna.jcraft.common.spec.HamonSpec;
import org.jetbrains.annotations.NotNull;

public class HamonSendoWaveKickAerialCondition extends MoveCondition<HamonSendoWaveKickAerialCondition, HamonSpec> {
   private final int lessonTime;

   private HamonSendoWaveKickAerialCondition(int lessonTime) {
      this.lessonTime = lessonTime;
   }

   public static HamonSendoWaveKickAerialCondition of(int lessonTime) {
      return new HamonSendoWaveKickAerialCondition(lessonTime);
   }

   public boolean test(HamonSpec attacker) {
      return HamonConditions.test(attacker.getUser(), 6, this.lessonTime);
   }

   @NotNull
   @Override
   public MoveConditionType<HamonSendoWaveKickAerialCondition> getType() {
      return HamonSendoWaveKickAerialCondition.Type.INSTANCE;
   }

   public int getLessonTime() {
      return this.lessonTime;
   }

   public static class Type implements MoveConditionType<HamonSendoWaveKickAerialCondition> {
      public static final HamonSendoWaveKickAerialCondition.Type INSTANCE = new HamonSendoWaveKickAerialCondition.Type();

      @Override
      public Codec<HamonSendoWaveKickAerialCondition> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(Codec.INT.fieldOf("lessonTime").forGetter(HamonSendoWaveKickAerialCondition::getLessonTime))
                  .apply(instance, HamonSendoWaveKickAerialCondition::new)
         );
      }
   }
}
