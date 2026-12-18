package com.blockclover.mixin;

import com.blockclover.worldgen.rules.HageRuleEvents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(
   targets = {"net.minecraft.world.inventory.LecternMenu$1"}
)
public abstract class LecternBookSlotMixin extends Slot {
   private LecternBookSlotMixin(Container container, int slot, int x, int y) {
      super(container, slot, x, y);
   }

   public boolean mayPickup(Player player) {
      return !HageRuleEvents.ruled(player) && super.mayPickup(player);
   }
}
