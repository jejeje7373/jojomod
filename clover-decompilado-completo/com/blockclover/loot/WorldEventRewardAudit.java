package com.blockclover.loot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class WorldEventRewardAudit {
   private WorldEventRewardAudit() {
   }

   public static Map<String, Object> check(MinecraftServer server, ServerPlayer owner, ServerPlayer observer) {
      if (server.isDedicatedServer() && Boolean.getBoolean("blockclover.serverAudit")) {
         Map<String, Object> result = new LinkedHashMap<>();
         RoadTrinkets.Collection before = RoadTrinkets.of(owner);
         RoadTrinkets.Collection other = RoadTrinkets.of(observer);
         String token = Objects.requireNonNull(before.oldestChest(), "event crate pending");
         RoadTrinkets.PendingChest record = before.chests().get(token);
         require(record.eventLevel() > 0, "oldest crate belongs to event");
         RewardChestEntity chest = Objects.requireNonNull(RewardChests.standing(owner), "event crate standing");
         require(chest.broadcastToPlayer(owner) && !chest.broadcastToPlayer(observer), "owner-only entity tracking");
         require(owner.isWithinEntityInteractionRange(chest, 1.0), "owner within reach");
         require(!chest.interact(observer, InteractionHand.MAIN_HAND, chest.position()).consumesAction(), "non-owner refused");
         require(!chest.isOpen() && RoadTrinkets.of(owner).equals(before), "foreign click leaves owner's crate closed");
         Inventory inventory = owner.getInventory();
         List<Integer> filled = new ArrayList<>();

         Object var13;
         try {
            for (int slot = 0; slot < 36; slot++) {
               if (inventory.getItem(slot).isEmpty()) {
                  filled.add(slot);
                  inventory.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
               }
            }

            require(inventory.getFreeSlot() == -1, "full main inventory");
            require(chest.interact(owner, InteractionHand.MAIN_HAND, chest.position()) == InteractionResult.SUCCESS, "owner opens crate");
            RoadTrinkets.Collection after = RoadTrinkets.of(owner);
            require(chest.isOpen() && !after.chests().containsKey(token), "open consumed the pending record");
            int newPieces = after.pieces().size() - before.pieces().size();
            require(newPieces >= 1 && newPieces <= 3, "event loot joined the collection");
            require(!chest.interact(owner, InteractionHand.MAIN_HAND, chest.position()).consumesAction(), "second click refused");
            require(TrinketLoot.openChest(owner, token).isEmpty(), "consumed token refused");
            require(after.equals(RoadTrinkets.of(owner)) && other.equals(RoadTrinkets.of(observer)), "no duplicate or cross-owner grant");
            require(inventory.getFreeSlot() == -1, "collection delivery used no slots");
            result.put("occurrence", token);
            result.put("event", record.quest());
            result.put("owner", owner.getUUID().toString());
            result.put("observer", observer.getUUID().toString());
            result.put("tracking_allowed_for_owner_only", true);
            result.put("non_owner_and_second_click_refused", true);
            result.put("empty_slots", 0);
            result.put("pieces_added", newPieces);
            var13 = result;
         } finally {
            for (int slotx : filled) {
               inventory.setItem(slotx, ItemStack.EMPTY);
            }
         }

         return (Map<String, Object>)var13;
      } else {
         throw new IllegalStateException("Dedicated QA required");
      }
   }

   public static void awardWhileOffline(MinecraftServer server, long occurrence, UUID helper) {
      if (server.isDedicatedServer() && Boolean.getBoolean("blockclover.serverAudit")) {
         require(server.getPlayerList().getPlayer(helper) == null, "helper is offline");
         WorldEventRewards.award(server, occurrence, "witch_raid", Map.of(helper, 4));
         WorldEventRewards.award(server, occurrence, "witch_raid", Map.of(helper, 4));
      } else {
         throw new IllegalStateException("Dedicated QA required");
      }
   }

   private static void require(boolean passed, String label) {
      if (!passed) {
         throw new IllegalStateException("World event crate: " + label);
      }
   }
}
