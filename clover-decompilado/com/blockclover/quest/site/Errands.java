package com.blockclover.quest.site;

import com.blockclover.encounter.FightGroups;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmGoods;
import com.blockclover.farming.FarmBasket.Slot;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.trade.TradeService;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.UnaryOperator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Items;
import org.jspecify.annotations.Nullable;

public final class Errands {
   private static final Items ITEMS = DeferredRegister.createItems("blockclover");
   private static final Map<String, DeferredItem<Item>> DROPS = Map.of(
      "boar_tusk",
      ITEMS.registerSimpleItem("boar_tusk"),
      "wolf_pelt",
      ITEMS.registerSimpleItem("wolf_pelt"),
      "hollo_pouch",
      ITEMS.registerSimpleItem("hollo_pouch")
   );
   @Nullable
   private static volatile Set<Item> trackedItems;
   private static final int FRESH_TICKS = 20;

   public static boolean isTrackedGood(@Nullable ItemStack stack) {
      return stack != null && !stack.isEmpty() ? trackedItems().contains(stack.getItem()) : false;
   }

   private static Set<Item> trackedItems() {
      Set<Item> cached = trackedItems;
      if (cached != null) {
         return cached;
      } else {
         Set<Item> items = new HashSet<>(DROPS.size() + CloverItems.FARM_FOODS.size());

         for (DeferredItem<Item> drop : DROPS.values()) {
            items.add((Item)drop.get());
         }

         for (DeferredItem<Item> food : CloverItems.FARM_FOODS.values()) {
            items.add((Item)food.get());
         }

         Set<Item> frozen = Set.copyOf(items);
         trackedItems = frozen;
         return frozen;
      }
   }

   private Errands() {
   }

   static void register(IEventBus modBus) {
      ITEMS.register(modBus);
      modBus.addListener(e -> {
         if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            DROPS.values().forEach(e::accept);
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, Errands::pickedUp);
      NeoForge.EVENT_BUS.addListener(StartTracking.class, Errands::tracked);
   }

   private static void tracked(StartTracking e) {
      if (e.getTarget() instanceof ItemEntity drop && e.getEntity() instanceof ServerPlayer player && player.getUUID().equals(drop.getTarget())) {
         Identifier id = BuiltInRegistries.ITEM.getKey(drop.getItem().getItem());
         if (id.getNamespace().equals("blockclover") && DROPS.containsKey(id.getPath())) {
            PacketDistributor.sendToPlayer(
               player,
               new QuestNoticesPayload(
                  List.of(new QuestState.Notice("drop_spawned", id.getPath(), null, null, null, null, drop.getId(), drop.getAge() < 20 ? 1 : 0))
               ),
               new CustomPacketPayload[0]
            );
         }
      }
   }

   private static void pickedUp(Post e) {
      if (e.getPlayer() instanceof ServerPlayer player) {
         int count = e.getOriginalStack().getCount() - e.getCurrentStack().getCount();
         if (count > 0) {
            if (player.getUUID().equals(e.getItemEntity().getTarget())) {
               Identifier id = BuiltInRegistries.ITEM.getKey(e.getOriginalStack().getItem());
               if (id.getNamespace().equals("blockclover") && DROPS.containsKey(id.getPath())) {
                  PacketDistributor.sendToPlayer(
                     player,
                     new QuestNoticesPayload(List.of(new QuestState.Notice("drop", id.getPath(), null, null, null, null, count, 0))),
                     new CustomPacketPayload[0]
                  );
               }
            }

            if (isTrackedGood(e.getOriginalStack())) {
               QuestService.goodsChanged(player);
            }
         }
      }
   }

   @Nullable
   public static Item item(String id) {
      DeferredItem<Item> drop = DROPS.get(id);
      return drop == null ? null : (Item)drop.get();
   }

   public static Map<String, Integer> held(ServerPlayer player, QuestData data) {
      return held(player, data, null);
   }

   public static Map<String, Integer> held(ServerPlayer player, QuestData data, @Nullable QuestState state) {
      Map<String, Integer> counts = new LinkedHashMap<>();
      FarmBasket basket = (FarmBasket)player.getData(CloverAttachments.FARM_BASKET);
      if (basket.schema() == 1) {
         for (Slot slot : basket.slots()) {
            if (CloverItems.FARM_FOODS.containsKey(slot.item())) {
               counts.merge(slot.item(), slot.count(), Integer::sum);
            }
         }
      }

      for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
         addHeld(counts, stack);
      }

      addHeld(counts, player.getOffhandItem());
      counts.keySet().removeIf(id -> !DROPS.containsKey(id) && data.crop(id) == null && data.dish(id) == null);
      mergeVirtualPickups(counts, data, state);
      return counts;
   }

   public static void mergeVirtualPickups(Map<String, Integer> counts, QuestData data, @Nullable QuestState state) {
      if (state != null) {
         for (Entry<String, Integer> entry : state.basket.entrySet()) {
            String id = entry.getKey();
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (count > 0 && PreludePickups.handles(id)) {
               counts.merge(id, count, Math::max);
            }
         }

         for (QuestData.Quest q : data.quests) {
            QuestState.Progress qs = state.quests.get(q.id);
            if (qs != null && qs.active() && qs.step > 0) {
               int limit = Math.min(qs.step, q.steps.size());

               for (int i = 0; i < limit; i++) {
                  QuestData.Step st = q.steps.get(i);
                  if ("recover".equals(st.type) && PreludePickups.handles(st.item)) {
                     boolean consumed = false;

                     for (int j = i + 1; j < limit; j++) {
                        if (q.steps.get(j).taken().getOrDefault(st.item, 0) > 0) {
                           consumed = true;
                           break;
                        }
                     }

                     if (!consumed) {
                        counts.put(st.item, Math.max(counts.getOrDefault(st.item, 0), st.of()));
                     }
                  }
               }
            }
         }
      }
   }

   private static void addHeld(Map<String, Integer> counts, ItemStack stack) {
      if (!stack.isEmpty()) {
         Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
         if (id.getNamespace().equals("blockclover") && (DROPS.containsKey(id.getPath()) || CloverItems.FARM_FOODS.containsKey(id.getPath()))) {
            counts.merge(id.getPath(), stack.getCount(), Integer::sum);
         }
      }
   }

   static void drop(Mob fighter, ServerPlayer owner, String item) {
      if (item(item) != null) {
         ItemEntity drop = new ItemEntity(fighter.level(), fighter.getX(), fighter.getY() + 0.4, fighter.getZ(), new ItemStack(item(item)));
         drop.setTarget(owner.getUUID());
         FightGroups.withRoster(owner.getUUID(), Set.of(owner.getUUID()), () -> {
            FightGroups.claim(drop, owner);
            return null;
         });
         drop.setDefaultPickUpDelay();
         fighter.level().addFreshEntity(drop);
      }
   }

   public static boolean settle(ServerPlayer player, QuestData data, List<QuestState.Notice> notices) {
      boolean[] mutated = new boolean[]{false};

      for (QuestState.Notice n : notices) {
         QuestData.Quest q = n.kind().equals("step_done") ? data.quest(n.quest()) : null;
         if (q != null) {
            q.steps.stream().filter(st -> st.id.equals(n.step())).forEach(st -> {
               if ("recover".equals(st.type) && "hollo_pouch".equals(st.item) && !HolloPouch.held(player)) {
                  player.getInventory().add(new ItemStack((ItemLike)DROPS.get(st.item).get()));
                  mutated[0] = true;
               }

               st.taken().forEach((id, count) -> {
                  take(player, id, count);
                  mutated[0] = true;
               });
               st.given().forEach((id, count) -> {
                  for (int i = 0; i < count; i++) {
                     give(player, id);
                     mutated[0] = true;
                  }
               });
            });
         } else if (n.kind().equals("gift")) {
            give(player, n.source());
            mutated[0] = true;
         }
      }

      return mutated[0];
   }

   private static void take(ServerPlayer player, String id, int count) {
      if (!TradeService.isCommitting(player.getUUID())) {
         Item item = item(id);
         if (item != null) {
            FarmGoods.takeInventory(player, item, count);
         } else {
            FarmBasket basket = (FarmBasket)player.getData(CloverAttachments.FARM_BASKET);
            int fromBasket = basket.schema() == 1 ? Math.min(count, basket.countOf(id)) : 0;
            if (fromBasket > 0) {
               basket(player, b -> b.takeById(id, fromBasket));
            }

            if (count > fromBasket) {
               FarmGoods.takeInventory(player, id, count - fromBasket);
            }
         }
      }
   }

   public static void give(ServerPlayer player, String dish) {
      FarmBasket basket = (FarmBasket)player.getData(CloverAttachments.FARM_BASKET);
      if (!TradeService.isCommitting(player.getUUID()) && basket.schema() == 1 && basket.roomFor(dish) > 0) {
         basket(player, b -> b.withAdded(dish, 1).basket());
      } else if (CloverItems.FARM_FOODS.containsKey(dish)) {
         player.getInventory().placeItemBackInInventory(new ItemStack((ItemLike)CloverItems.FARM_FOODS.get(dish).get()));
      }
   }

   private static void basket(ServerPlayer player, UnaryOperator<FarmBasket> change) {
      FarmBasket basket = (FarmBasket)player.getData(CloverAttachments.FARM_BASKET);
      player.setData(CloverAttachments.FARM_BASKET, change.apply(basket));
      PacketDistributor.sendToPlayer(player, CloverFarming.snapshot(player), new CustomPacketPayload[0]);
   }
}
