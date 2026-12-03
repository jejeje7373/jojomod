package net.arna.jcraft.api.component.living;

import java.util.UUID;
import lombok.NonNull;
import net.arna.jcraft.api.component.JComponent;
import org.jetbrains.annotations.Nullable;

public interface CommonHamonComponent extends JComponent {
   float getHamonCharge();

   void setHamonCharge(float var1);

   default void resetHamonCharge() {
      this.setHamonCharge(0.0F);
   }

   boolean isHamonizeReady();

   void setHamonizeReady(boolean var1);

   @Nullable
   UUID getLastZoomPunched();

   void setLastZoomPunched(@NonNull UUID var1);

   int getLastZoomPunchedTick();

   void increaseLastZoomPunchedTick();

   void resetLastZoomPunched();

   @Nullable
   UUID getLastSendoed();

   void setLastSendoed(@NonNull UUID var1);

   int getLastSendoedTick();

   void increaseLastSendoedTick();

   void resetLastSendoed();

   @Nullable
   UUID getLastSendoAired();

   void setLastSendoAired(@NonNull UUID var1);

   int getLastSendoAiredTick();

   void increaseLastSendoAiredTick();

   void resetLastSendoAired();

   @Nullable
   UUID getLastStomped();

   void setLastStomped(@NonNull UUID var1);

   int getLastStompedTick();

   void increaseLastStompedTick();

   void resetLastStomped();

   int getActiveLesson();

   void setActiveLesson(int var1);

   int getLessonTicks(int var1);

   void resetLessonTicks(int var1);
}
