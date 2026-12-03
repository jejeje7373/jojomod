package net.arna.jcraft.common.attack.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;
import net.arna.jcraft.common.spec.HamonSpec;
import org.jetbrains.annotations.NotNull;

public class HamonSendoWaveKickGroundedCondition extends MoveCondition<HamonSendoWaveKickGroundedCondition, HamonSpec> {
   private final int lessonTime;

   private HamonSendoWaveKickGroundedCondition(int lessonTime) {
      this.lessonTime = lessonTime;
   }

   public static HamonSendoWaveKickGroundedCondition of(int lessonTime) {
      return new HamonSendoWaveKickGroundedCondition(lessonTime);
   }

   public boolean test(HamonSpec attacker) {
      return HamonConditions.test(attacker.getUser(), 4, this.lessonTime);
   }

   @NotNull
   @Override
   public MoveConditionType<HamonSendoWaveKickGroundedCondition> getType() {
      return HamonSendoWaveKickGroundedCondition.Type.INSTANCE;
   }

   public int getLessonTime() {
      return this.lessonTime;
   }

   public static class Type implements MoveConditionType<HamonSendoWaveKickGroundedCondition> {
      public static final HamonSendoWaveKickGroundedCondition.Type INSTANCE = new HamonSendoWaveKickGroundedCondition.Type();

      @Override
      public Codec<HamonSendoWaveKickGroundedCondition> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(Codec.INT.fieldOf("lessonTime").forGetter(HamonSendoWaveKickGroundedCondition::getLessonTime))
                  .apply(instance, HamonSendoWaveKickGroundedCondition::new)
         );
      }
   }
}
