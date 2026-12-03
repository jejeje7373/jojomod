package net.arna.jcraft.api.component.living;

import net.arna.jcraft.api.component.JComponent;
import net.arna.jcraft.common.util.CooldownType;

public interface CommonCooldownsComponent extends JComponent {
   int getCooldown(CooldownType var1);

   int getInitialDuration(CooldownType var1);

   void setCooldown(CooldownType var1, int var2);

   default void startCooldown(CooldownType type) {
      if (type.getDuration() < 0) {
         throw new IllegalArgumentException("Given type has no default duration. Please use #setCooldown(CooldownType, int)");
      } else {
         this.setCooldown(type, type.getDuration());
      }
   }

   void cooldownCancel();

   void clear(CooldownType var1);

   void clear();
}
