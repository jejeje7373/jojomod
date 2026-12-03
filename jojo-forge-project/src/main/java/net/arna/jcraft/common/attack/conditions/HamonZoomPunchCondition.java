package net.arna.jcraft.common.attack.conditions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.MoveConditionType;
import net.arna.jcraft.common.spec.HamonSpec;
import org.jetbrains.annotations.NotNull;

public class HamonZoomPunchCondition extends MoveCondition<HamonZoomPunchCondition, HamonSpec> {
   private final int lessonTime;

   private HamonZoomPunchCondition(int lessonTime) {
      this.lessonTime = lessonTime;
   }

   public static HamonZoomPunchCondition of(int lessonTime) {
      return new HamonZoomPunchCondition(lessonTime);
   }

   public boolean test(HamonSpec attacker) {
      return HamonConditions.test(attacker.getUser(), 3, this.lessonTime);
   }

   @NotNull
   @Override
   public MoveConditionType<HamonZoomPunchCondition> getType() {
      return HamonZoomPunchCondition.Type.INSTANCE;
   }

   public int getLessonTime() {
      return this.lessonTime;
   }

   public static class Type implements MoveConditionType<HamonZoomPunchCondition> {
      public static final HamonZoomPunchCondition.Type INSTANCE = new HamonZoomPunchCondition.Type();

      @Override
      public Codec<HamonZoomPunchCondition> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(Codec.INT.fieldOf("lessonTime").forGetter(HamonZoomPunchCondition::getLessonTime))
                  .apply(instance, HamonZoomPunchCondition::new)
         );
      }
   }
}
