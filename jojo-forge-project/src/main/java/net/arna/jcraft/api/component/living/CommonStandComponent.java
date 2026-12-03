package net.arna.jcraft.api.component.living;

import net.arna.jcraft.api.component.JComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import org.jetbrains.annotations.Nullable;

public interface CommonStandComponent extends JComponent {
   @Nullable
   StandType getType();

   default void setType(@Nullable StandType type) {
      this.setTypeAndSkin(type, 0, false);
   }

   void setTypeAndSkin(@Nullable StandType var1, int var2, boolean var3);

   int getSkin();

   void setSkin(int var1);

   boolean isTagged();

   void setTagged(boolean var1);

   @Nullable
   StandEntity<?, ?> getStand();

   void setStand(@Nullable StandEntity<?, ?> var1);
}
