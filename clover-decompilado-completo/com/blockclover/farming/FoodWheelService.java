package com.blockclover.farming;

import com.blockclover.network.EatFoodPayload;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.trade.TradeService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

@EventBusSubscriber(
   modid = "blockclover"
)
public final class FoodWheelService {
   private static final Map<UUID, FoodWheelRules.Meal> MEALS = new HashMap<>();
   private static final Map<UUID, Long> LAST = new HashMap<>();

   private FoodWheelService() {
   }

   public static void request(ServerPlayer p, EatFoodPayload r) {
      long now = p.level().getGameTime();
      Long last = LAST.get(p.getUUID());
      if (p.isAlive()
         && !p.isSpectator()
         && !TradeService.isCommitting(p.getUUID())
         && p.containerMenu == p.inventoryMenu
         && !p.isUsingItem()
         && !MEALS.containsKey(p.getUUID())
         && (last == null || now < last || now - last >= 4L)
         && CloverFarming.visit(p).mealEnd <= now
         && CloverFarming.visit(p).acceptsRequest(now)) {
         LAST.put(p.getUUID(), now);
         if (r.basket()) {
            if (CloverFarming.basket(p).schema() == 1) {
               CloverFarming.eat(p, r.slot(), r.item());
            }
         } else {
            Inventory inventory = p.getInventory();
            int slot = r.slot();
            if (slot >= 0 && (slot < 36 || slot == 40)) {
               ItemStack stack = inventory.getItem(slot);
               Consumable consumable = (Consumable)stack.get(DataComponents.CONSUMABLE);
               if (!stack.isEmpty()
                  && consumable != null
                  && stack.has(DataComponents.FOOD)
                  && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(r.item())) {
                  boolean hungry = consumable.canConsume(p, stack);
                  if (!hungry && !StoryHooks.mealStep(p)) {
                     CloverFarming.sync(p, "", "wheel_full");
                  } else if (FoodCooldowns.cooling(p, stack)) {
                     CloverFarming.sync(p, "", FoodCooldowns.notice(p, stack));
                  } else {
                     boolean off = slot == 40 || p.getOffhandItem().isEmpty();
                     FoodWheelRules.Meal meal = new FoodWheelRules.Meal(off ? 40 : inventory.getSelectedSlot(), slot);
                     swap(p, meal);
                     p.inventoryMenu.broadcastChanges();
                     MEALS.put(p.getUUID(), meal);
                     InteractionHand hand = off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                     if (hungry) {
                        p.gameMode.useItem(p, p.level(), stack, hand);
                     } else {
                        p.startUsingItem(hand);
                     }

                     if (p.isUsingItem()) {
                        p.setData(CloverAttachments.FOOD_MEAL, meal);
                        CloverFarming.visit(p).mealEnd = now + consumable.consumeTicks();
                     } else {
                        MEALS.remove(p.getUUID());
                        swap(p, meal);
                     }
                  }
               }
            }
         }
      }
   }

   static boolean serving(ServerPlayer p) {
      return MEALS.containsKey(p.getUUID());
   }

   private static void swap(ServerPlayer p, FoodWheelRules.Meal meal) {
      meal.swap(p.getInventory()::getItem, p.getInventory()::setItem);
   }

   private static void end(ServerPlayer p) {
      FoodWheelRules.Meal saved = (FoodWheelRules.Meal)p.removeData(CloverAttachments.FOOD_MEAL);
      FoodWheelRules.Meal running = MEALS.remove(p.getUUID());
      if (running != null || saved != null) {
         swap(p, running != null ? running : saved);
         FarmVisit visit = CloverFarming.visit(p);
         visit.mealEnd = Math.min(visit.mealEnd, p.level().getGameTime());
      }
   }

   @SubscribeEvent
   static void onTick(Post event) {
      for (UUID id : List.copyOf(MEALS.keySet())) {
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
         if (p == null) {
            MEALS.remove(id);
         } else if (!p.isAlive() || !p.isUsingItem()) {
            end(p);
         }
      }
   }

   @SubscribeEvent
   static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer p) {
         end(p);
      }
   }

   @SubscribeEvent
   static void onLogout(PlayerLoggedOutEvent event) {
      LAST.remove(event.getEntity().getUUID());
      if (event.getEntity() instanceof ServerPlayer p) {
         end(p);
      }
   }

   @SubscribeEvent
   static void onStopping(ServerStoppingEvent event) {
      event.getServer().getPlayerList().getPlayers().forEach(FoodWheelService::end);
   }

   @SubscribeEvent
   static void onStopped(ServerStoppedEvent event) {
      MEALS.clear();
      LAST.clear();
   }
}
