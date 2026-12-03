package net.arna.jcraft.common.villagertrades;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.VillagerTrades.ItemListing;
import net.minecraft.world.entity.npc.VillagerTrades.TreasureMapForEmeralds;
import net.minecraft.world.level.saveddata.maps.MapDecoration.Type;

public class VillagerTradesModifier {
   private static final Multimap<VillagerProfession, VillagerTradesModifier.JVillagerTrade> newTrades = ImmutableMultimap.<VillagerProfession, VillagerTradesModifier.JVillagerTrade>builder()
      .putAll(
         VillagerProfession.CARTOGRAPHER,
         new VillagerTradesModifier.JVillagerTrade[]{
            new VillagerTradesModifier.JVillagerTrade(
               5, new TreasureMapForEmeralds(14, JTagRegistry.ON_MONASTERY_MAPS, "filled_map.jcraft.monastery", Type.RED_X, 12, 20)
            ),
            new VillagerTradesModifier.JVillagerTrade(
               5, new TreasureMapForEmeralds(14, JTagRegistry.ON_VAMPIRE_LAIR_MAPS, "filled_map.jcraft.vampire_lair", Type.RED_X, 12, 20)
            ),
            new VillagerTradesModifier.JVillagerTrade(
               4, 4, new TreasureMapForEmeralds(14, JTagRegistry.ON_CINDERELLA_MAPS, "filled_map.jcraft.cinderella", Type.RED_X, 12, 20)
            ),
            new VillagerTradesModifier.JVillagerTrade(
               3, new TreasureMapForEmeralds(14, JTagRegistry.ON_METEORITE_MAPS, "filled_map.jcraft.meteorite", Type.RED_X, 12, 20)
            )
         }
      )
      .build();

   public static void init() {
      injectJCraftTrades();
   }

   private static void injectJCraftTrades() {
      Map<VillagerProfession, Int2ObjectMap<ItemListing[]>> trades = new HashMap<>(VillagerTrades.TRADES);
      newTrades.asMap().forEach((profession, profTrades) -> {
         Int2ObjectMap<ItemListing[]> masteryListings = trades.getOrDefault(profession, new Int2ObjectOpenHashMap());
         profTrades.forEach(trade -> {
            ItemListing[] listings = (ItemListing[])masteryListings.getOrDefault(trade.masteryLevel(), new ItemListing[0]);
            List<ItemListing> listingsList = new ArrayList<>(Arrays.asList(listings));

            for (int i = 0; i < trade.weight(); i++) {
               listingsList.add(trade.listing());
            }

            masteryListings.put(trade.masteryLevel(), listingsList.toArray(ItemListing[]::new));
         });
         trades.put(profession, masteryListings);
      });
      VillagerTrades.TRADES = trades;
   }

   private static record JVillagerTrade(int masteryLevel, int weight, ItemListing listing) {
      public JVillagerTrade(int masteryLevel, ItemListing listing) {
         this(masteryLevel, 1, listing);
      }
   }
}
