package net.arna.jcraft.api.component.living;

import net.arna.jcraft.api.component.JComponent;

public interface CommonVampireComponent extends JComponent {
   float getBlood();

   void setBlood(float var1);

   default void resetBlood() {
      this.setBlood(20.0F);
   }

   boolean isVampire();

   void setVampire(boolean var1);
}
