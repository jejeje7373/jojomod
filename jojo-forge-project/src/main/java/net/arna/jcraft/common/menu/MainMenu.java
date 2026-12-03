package net.arna.jcraft.common.menu;

import net.arna.jcraft.api.registry.JMenuRegistry;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

public class MainMenu extends AbstractContainerMenu {
   public MainMenu(int id, Player player) {
      super((MenuType)JMenuRegistry.MAIN_MENU_TYPE.get(), id);
   }

   public ItemStack quickMoveStack(Player player, int index) {
      return null;
   }

   public boolean stillValid(Player player) {
      return true;
   }
}
