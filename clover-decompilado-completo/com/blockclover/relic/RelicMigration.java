package com.blockclover.relic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

public final class RelicMigration {
   private RelicMigration() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            inventory(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
            opened(player, e.getContainer());
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            EventPriority.LOWEST,
            e -> {
               ItemEntity entity = e.getItemEntity();
               ItemStack stack = entity.getItem();
               if (stack.getItem() instanceof LegacyRelicItem item && e.getPlayer() instanceof ServerPlayer p && !e.canPickup().isFalse()) {
                  e.setCanPickup(TriState.FALSE);
                  if (entity.isAlive()
                     && !entity.hasPickUpDelay()
                     && p.isAlive()
                     && !p.isSpectator()
                     && (entity.getTarget() == null || entity.getTarget().equals(p.getUUID()))) {
                     if (RelicService.grant(p, item.relicId(), stack.getCount())) {
                        entity.discard();
                     }
                  }
               }
            }
         );
   }

   public static void inventory(ServerPlayer player) {
      if (RelicSwitch.on(player.level().getServer())) {
         RelicMigration.Transfer transfer = new RelicMigration.Transfer();
         transfer.collect(player.getInventory());
         transfer.collect(player.getEnderChestInventory());
         if (transfer.commit(player)) {
            player.inventoryMenu.broadcastChanges();
         }
      }
   }

   private static void opened(ServerPlayer player, AbstractContainerMenu menu) {
      if (RelicSwitch.on(player.level().getServer()) && menu.stillValid(player)) {
         RelicMigration.Transfer transfer = new RelicMigration.Transfer();

         for (net.minecraft.world.inventory.Slot slot : menu.slots) {
            if (!(slot.container instanceof ResultContainer) && slot.isActive() && slot.mayPickup(player)) {
               int index = slot.getContainerSlot();
               if (index >= 0 && index < slot.container.getContainerSize() && slot.getItem() == slot.container.getItem(index)) {
                  transfer.collect(slot.container, index);
               }
            }
         }

         if (transfer.commit(player)) {
            menu.broadcastChanges();
         }
      }
   }

   private record Source(Container container, int index, ItemStack stack) {
   }

   private static final class Transfer {
      private final List<RelicMigration.Source> removed = new ArrayList<>();
      private final Map<String, Integer> counts = new LinkedHashMap<>();

      void collect(Container container) {
         for (int i = 0; i < container.getContainerSize(); i++) {
            this.collect(container, i);
         }
      }

      void collect(Container container, int index) {
         ItemStack stack = container.getItem(index);
         if (stack.getItem() instanceof LegacyRelicItem item && !stack.isEmpty()) {
            ItemStack taken = container.removeItemNoUpdate(index);
            if (!taken.isEmpty()) {
               this.removed.add(new RelicMigration.Source(container, index, taken));
               this.counts.merge(item.relicId(), taken.getCount(), Integer::sum);
            }
         }
      }

      boolean commit(ServerPlayer player) {
         if (this.removed.isEmpty()) {
            return false;
         } else {
            boolean granted = RelicService.grant(player, this.counts);

            for (RelicMigration.Source source : this.removed) {
               if (!granted) {
                  source.container().setItem(source.index(), source.stack());
               }

               source.container().setChanged();
            }

            return granted;
         }
      }
   }
}
