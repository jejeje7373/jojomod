package net.arna.jcraft.common.attack.conditions;

import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.common.advancements.Hamon1Trigger;
import net.arna.jcraft.common.advancements.Hamon2Trigger;
import net.arna.jcraft.common.advancements.Hamon3Trigger;
import net.arna.jcraft.common.advancements.Hamon4Trigger;
import net.arna.jcraft.common.advancements.Hamon5Trigger;
import net.arna.jcraft.common.advancements.Hamon6Trigger;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

public final class HamonConditions {
   private static final ResourceLocation[] HAMON_TRIGGERS = new ResourceLocation[]{
      Hamon1Trigger.ID, Hamon2Trigger.ID, Hamon3Trigger.ID, Hamon4Trigger.ID, Hamon5Trigger.ID, Hamon6Trigger.ID
   };

   public static boolean test(@Nullable LivingEntity user, @Range(from = 1L,to = 6L) int lessonId, int lessonTime) {
      if (user == null) {
         return false;
      } else {
         if (user instanceof ServerPlayer player && JUtils.isMortal(player)) {
            boolean hasCompletedTraining = JUtils.hasAdvancement(player, HAMON_TRIGGERS[lessonId - 1]);
            CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(user);
            return hasCompletedTraining || hamon.getActiveLesson() == lessonId && hamon.getLessonTicks(lessonId) <= lessonTime;
         }

         return true;
      }
   }

   public static boolean test(@Nullable LivingEntity user, int lessonId) {
      return test(user, lessonId, 19200);
   }
}
