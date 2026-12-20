package com.jojo.mod.mob;

import com.jojo.mod.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public enum HabitantRole {
   RANCHER("Ranchero", false),
   BLACKSMITH("Herrero", false),
   GUARD("Vigilante", true),
   MERCHANT("Comerciante", false),
   INNKEEPER("Posadero", false),
   MUSICIAN("Músico", false),
   HERBALIST("Herbolaria", false),
   TRAVELER("Viajero", false),
   SECRET_ENEMY("Habitante Misterioso", false),
   SHERIFF("Sheriff", true),
   DEPUTY("Ayudante del Sheriff", true),
   BARTENDER("Barista del Saloon", false),
   BANKER("Banquero", false),
   STABLEHAND("Mozo de Establo", false);

   private final String displayTitle;
   private final boolean nightWatch;

   HabitantRole(String displayTitle, boolean nightWatch) {
      this.displayTitle = displayTitle;
      this.nightWatch = nightWatch;
   }

   public String displayTitle() {
      return this.displayTitle;
   }

   public boolean prefersNightWatch() {
      return this.nightWatch;
   }

   public boolean isLawEnforcement() {
      return this == GUARD || this == SHERIFF || this == DEPUTY;
   }

   public ItemStack createWorkTool() {
      return switch (this) {
         case RANCHER -> new ItemStack(Items.WHEAT);
         case BLACKSMITH -> new ItemStack(Items.IRON_PICKAXE);
         case GUARD, SHERIFF -> new ItemStack(Items.IRON_SWORD);
         case DEPUTY -> new ItemStack(Items.CROSSBOW);
         case MERCHANT -> new ItemStack(Items.EMERALD);
         case INNKEEPER -> new ItemStack(Items.LANTERN);
         case MUSICIAN -> new ItemStack(Items.NOTE_BLOCK);
         case HERBALIST -> new ItemStack(Items.POPPY);
         case TRAVELER -> new ItemStack(Items.COMPASS);
         case BARTENDER -> new ItemStack(ModItems.BEER.get());
         case BANKER -> new ItemStack(Items.GOLD_INGOT);
         case STABLEHAND -> new ItemStack(Items.LEAD);
         case SECRET_ENEMY -> ItemStack.EMPTY;
      };
   }

   public static HabitantRole byId(int id) {
      HabitantRole[] values = values();
      if (id < 0 || id >= values.length) {
         return RANCHER;
      }
      return values[id];
   }

   public static HabitantRole randomVillageRole(net.minecraft.util.RandomSource random) {
      HabitantRole[] pool = new HabitantRole[]{
         RANCHER, BLACKSMITH, GUARD, MERCHANT, INNKEEPER, MUSICIAN, HERBALIST, TRAVELER
      };
      return pool[random.nextInt(pool.length)];
   }
}
