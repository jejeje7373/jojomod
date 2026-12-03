package com.jojo.mod.registry;

import com.jojo.mod.item.BeerItem;
import com.jojo.mod.item.HerbalTeaItem;
import com.jojo.mod.item.SaintsCorpsePartItem;
import com.jojo.mod.item.SpinLessonNoteItem;
import com.jojo.mod.item.StandArrowItem;
import com.jojo.mod.item.SteelBallItem;
import com.jojo.mod.item.StoneMaskItem;
import com.jojo.mod.item.ThrowingKnifeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Item.Properties;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
   public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "jojo");
   public static final RegistryObject<Item> STONE_MASK = ITEMS.register("stone_mask", () -> new StoneMaskItem(new Properties().stacksTo(1)));
   public static final RegistryObject<Item> STAND_ARROW = ITEMS.register(
      "stand_arrow", () -> new StandArrowItem(new Properties().stacksTo(1).rarity(Rarity.EPIC))
   );
   public static final RegistryObject<Item> THROWING_KNIFE = ITEMS.register("throwing_knife", () -> new ThrowingKnifeItem(new Properties().stacksTo(1)));
   public static final RegistryObject<Item> SPIN_LESSON_NOTE = ITEMS.register(
      "spin_lesson_note", () -> new SpinLessonNoteItem(new Properties().stacksTo(1).rarity(Rarity.RARE))
   );
   public static final RegistryObject<Item> STEEL_BALL = ITEMS.register("steel_ball", () -> new SteelBallItem(new Properties().stacksTo(1)));
   public static final RegistryObject<Item> HERBAL_TEA = ITEMS.register("herbal_tea", () -> new HerbalTeaItem(new Properties().stacksTo(1)));
   public static final RegistryObject<Item> TUSK_NAIL = ITEMS.register("tusk_nail", () -> new Item(new Properties().stacksTo(1)));
   public static final RegistryObject<Item> BEER = ITEMS.register("beer", () -> new BeerItem(new Properties().stacksTo(16)));
   public static final RegistryObject<Item> SAINTS_CORPSE_RIGHT_ARM = corpsePart(SaintsCorpsePartItem.Part.RIGHT_ARM, Rarity.EPIC);
   public static final RegistryObject<Item> SAINTS_CORPSE_LEFT_ARM = corpsePart(SaintsCorpsePartItem.Part.LEFT_ARM, Rarity.RARE);
   public static final RegistryObject<Item> SAINTS_CORPSE_HEART = corpsePart(SaintsCorpsePartItem.Part.HEART, Rarity.RARE);
   public static final RegistryObject<Item> SAINTS_CORPSE_EYES = corpsePart(SaintsCorpsePartItem.Part.EYES, Rarity.RARE);
   public static final RegistryObject<Item> SAINTS_CORPSE_SPINE = corpsePart(SaintsCorpsePartItem.Part.SPINE, Rarity.RARE);
   public static final RegistryObject<Item> SAINTS_CORPSE_RIB_CAGE = corpsePart(SaintsCorpsePartItem.Part.RIB_CAGE, Rarity.RARE);

   private static RegistryObject<Item> corpsePart(SaintsCorpsePartItem.Part part, Rarity rarity) {
      return ITEMS.register("saints_corpse_" + part.id(), () -> new SaintsCorpsePartItem(part, new Properties().stacksTo(1).rarity(rarity).fireResistant()));
   }

   public static void register(IEventBus var0) {
      ITEMS.register(var0);
   }
}
