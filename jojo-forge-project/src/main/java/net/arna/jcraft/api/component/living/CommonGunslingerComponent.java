package net.arna.jcraft.api.component.living;

import lombok.NonNull;
import net.arna.jcraft.api.component.JComponent;
import net.minecraft.world.item.ItemStack;

public interface CommonGunslingerComponent extends JComponent {
   @NonNull
   ItemStack getHolsteredItem();

   void setHolsteredItem(@NonNull ItemStack var1);

   default boolean hasHolsteredItem() {
      return !this.getHolsteredItem().isEmpty();
   }

   boolean isFocusActive();

   void setFocusActive(boolean var1);

   float getFocus();

   void setFocus(float var1);
}
