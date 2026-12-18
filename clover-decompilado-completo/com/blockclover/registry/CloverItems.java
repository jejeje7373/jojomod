package com.blockclover.registry;

import com.blockclover.BlockClover;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FoodCooldowns;
import com.blockclover.loot.TrinketTrade;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.relic.RelicItemIds;
import com.blockclover.relic.ScrollItem;
import com.blockclover.relic.TomeItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Items;

public final class CloverItems {
   public static final Items ITEMS = DeferredRegister.createItems("blockclover");
   public static final Optional<Identifier> GRIMOIRE_COOLDOWN = Optional.of(BlockClover.id("grimoire"));
   public static final List<DeferredItem<CloverGrimoireItem>> GRIMOIRES = registerGrimoires();
   public static final Map<String, DeferredItem<Item>> FARM_FOODS = registerFarmFoods();
   public static final DeferredItem<Item> FIELD_BASKET = ITEMS.register("field_basket", () -> new Item(properties("field_basket").stacksTo(1)) {
      public InteractionResult use(Level level, Player player, InteractionHand hand) {
         if (player instanceof ServerPlayer worker) {
            CloverFarming.openBasket(worker);
         }

         return InteractionResult.SUCCESS;
      }
   });
   public static final DeferredItem<Item> WRAPPED_TRINKET = ITEMS.register("wrapped_trinket", () -> new Item(properties("wrapped_trinket").stacksTo(1)) {
      public InteractionResult use(Level level, Player player, InteractionHand hand) {
         if (player instanceof ServerPlayer holder) {
            return (InteractionResult)(TrinketTrade.unwrap(holder, holder.getItemInHand(hand)) ? InteractionResult.SUCCESS : InteractionResult.FAIL);
         } else {
            return InteractionResult.SUCCESS;
         }
      }
   });
   public static final DeferredItem<Item> HAGE_FARM_HOE = ITEMS.register("hage_farm_hoe", () -> new Item(properties("hage_farm_hoe").stacksTo(1)));
   public static final DeferredItem<Item> HAGE_FARM_SPADE = ITEMS.register("hage_farm_spade", () -> new Item(properties("hage_farm_spade").stacksTo(1)));
   public static final DeferredItem<Item> HAGE_FARM_SICKLE = ITEMS.register("hage_farm_sickle", () -> new Item(properties("hage_farm_sickle").stacksTo(1)));
   public static final DeferredItem<Item> HAGE_WOOD_AXE = ITEMS.register("hage_wood_axe", () -> new Item(properties("hage_wood_axe").stacksTo(1)));
   public static final DeferredItem<Item> HAGE_WATER_PAIL = ITEMS.register("hage_water_pail", () -> new Item(properties("hage_water_pail").stacksTo(1)));
   public static final Map<String, DeferredItem<? extends Item>> RELIC_ITEMS = registerRelics();

   private CloverItems() {
   }

   static Properties properties(String id) {
      return new Properties().setId(ResourceKey.create(Registries.ITEM, BlockClover.id(id)));
   }

   private static Map<String, DeferredItem<? extends Item>> registerRelics() {
      Map<String, DeferredItem<? extends Item>> items = new LinkedHashMap<>();
      RelicItemIds.TOMES.forEach(id -> items.put(id, ITEMS.register(id, () -> new TomeItem(id, properties(id)))));
      RelicItemIds.SCROLLS.forEach(id -> items.put(id, ITEMS.register(id, () -> new ScrollItem(id, properties(id)))));
      return Collections.unmodifiableMap(items);
   }

   private static Map<String, DeferredItem<Item>> registerFarmFoods() {
      Map<String, DeferredItem<Item>> items = new LinkedHashMap<>();
      FarmCatalog.items()
         .forEach(
            (id, food) -> items.put(
               id,
               ITEMS.register(
                  id,
                  () -> {
                     Properties props = properties(id);
                     if (food.kind().equals("ingredient")) {
                        return new Item(props);
                     } else {
                        boolean drink = food.kind().equals("drink");
                        props.food(
                           new FoodProperties(food.hunger(), food.saturation(), drink),
                           drink ? Consumables.defaultDrink().consumeSeconds(1.85F).build() : Consumables.DEFAULT_FOOD
                        );
                        return !drink
                           ? new Item(props)
                           : new Item(props) {
                              public InteractionResult use(Level level, Player player, InteractionHand hand) {
                                 return (InteractionResult)(player.getHealth() >= player.getMaxHealth() && !player.getFoodData().needsFood()
                                    ? InteractionResult.FAIL
                                    : super.use(level, player, hand));
                              }

                              public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity consumer) {
                                 if (!level.isClientSide()) {
                                    consumer.heal(food.healing());
                                    if (consumer instanceof Player drinker) {
                                       FoodCooldowns.start(drinker, id);
                                    }
                                 }

                                 return super.finishUsingItem(stack, level, consumer);
                              }
                           };
                     }
                  }
               )
            )
         );
      return Collections.unmodifiableMap(items);
   }

   private static List<DeferredItem<CloverGrimoireItem>> registerGrimoires() {
      List<DeferredItem<CloverGrimoireItem>> out = new ArrayList<>();

      for (CloverGrimoires.Book book : CloverGrimoires.books()) {
         out.add(ITEMS.register(book.item(), () -> {
            Properties properties = properties(book.item()).stacksTo(1);
            if (book.id().equals("mimosa")) {
               properties.component(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.blockclover.mimosa_grimoire.later"))));
            }

            if (book.move() != null) {
               float seconds = CloverCastRules.useCooldownSeconds(CloverCastRules.cooldownTicks(book.move()));
               properties.component(DataComponents.USE_COOLDOWN, new UseCooldown(seconds, GRIMOIRE_COOLDOWN));
            }

            return new CloverGrimoireItem(book, properties);
         }));
      }

      return Collections.unmodifiableList(out);
   }

   public static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
      if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
         FARM_FOODS.values().forEach(event::accept);
      }

      if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
         event.accept(FIELD_BASKET);
         event.accept(HAGE_FARM_HOE);
         event.accept(HAGE_FARM_SPADE);
         event.accept(HAGE_FARM_SICKLE);
         event.accept(HAGE_WOOD_AXE);
         event.accept(HAGE_WATER_PAIL);
      }
   }
}
