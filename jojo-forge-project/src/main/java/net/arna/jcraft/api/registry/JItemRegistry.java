package net.arna.jcraft.api.registry;

import dev.architectury.core.item.ArchitecturySpawnEggItem;
import dev.architectury.platform.Platform;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.vehicle.RoadRollerEntity;
import net.arna.jcraft.common.item.AnubisItem;
import net.arna.jcraft.common.item.AuMockItem;
import net.arna.jcraft.common.item.BloodBottleItem;
import net.arna.jcraft.common.item.BoxingGlovesItem;
import net.arna.jcraft.common.item.BulletItem;
import net.arna.jcraft.common.item.CinderellaMaskItem;
import net.arna.jcraft.common.item.DIOsDiaryItem;
import net.arna.jcraft.common.item.DebugWand;
import net.arna.jcraft.common.item.DiaryPageItem;
import net.arna.jcraft.common.item.FVRevolverItem;
import net.arna.jcraft.common.item.GasCanItem;
import net.arna.jcraft.common.item.GreenBabyItem;
import net.arna.jcraft.common.item.HatItem;
import net.arna.jcraft.common.item.HolsterItem;
import net.arna.jcraft.common.item.KQCoinItem;
import net.arna.jcraft.common.item.KnifeBundleItem;
import net.arna.jcraft.common.item.KnifeItem;
import net.arna.jcraft.common.item.LivingArrowItem;
import net.arna.jcraft.common.item.MatchboxItem;
import net.arna.jcraft.common.item.Peacemaker;
import net.arna.jcraft.common.item.RequiemArrowItem;
import net.arna.jcraft.common.item.RewindMockItem;
import net.arna.jcraft.common.item.ScalpelItem;
import net.arna.jcraft.common.item.SheathedAnubisItem;
import net.arna.jcraft.common.item.ShivItem;
import net.arna.jcraft.common.item.SinnersSoulItem;
import net.arna.jcraft.common.item.SpecDiscItem;
import net.arna.jcraft.common.item.StandArrowItem;
import net.arna.jcraft.common.item.StandDiscItem;
import net.arna.jcraft.common.item.StoneMaskItem;
import net.arna.jcraft.common.item.TrainingDummyItem;
import net.arna.jcraft.common.item.VehicleItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.ArmorItem.Type;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;

public interface JItemRegistry {
   DeferredRegister<Item> ITEM_REGISTRY = DeferredRegister.create("jcraft", Registries.ITEM);
   Map<RegistrySupplier<? extends Item>, ResourceLocation> ITEMS = new LinkedHashMap<>();
   RegistrySupplier<Item> DEBUG_WAND = Platform.isDevelopmentEnvironment() ? register("debug_wand", () -> new DebugWand(settings())) : null;
   RegistrySupplier<Item> STAND_ARROW = register("stand_arrow", () -> new StandArrowItem(settings().rarity(Rarity.RARE).fireResistant()));
   RegistrySupplier<Item> DISC = register("disc", () -> new Item(settings()));
   RegistrySupplier<Item> STAND_DISC = register("stand_disc", () -> new StandDiscItem(settings().fireResistant().stacksTo(1)));
   RegistrySupplier<Item> SPEC_DISC = register("spec_disc", () -> new SpecDiscItem(settings().fireResistant().stacksTo(1)));
   RegistrySupplier<Item> FV_REVOLVER = register("fv_revolver", () -> new FVRevolverItem(settings().rarity(Rarity.UNCOMMON).durability(1200)));
   RegistrySupplier<Item> PEACEMAKER = register("peacemaker", () -> new Peacemaker(settings().rarity(Rarity.RARE).stacksTo(1)));
   RegistrySupplier<Item> BULLET = register("bullet", () -> new BulletItem(settings()));
   RegistrySupplier<Item> KQ_COIN = register("kq_coin", () -> new KQCoinItem(settings()));
   RegistrySupplier<GreenBabyItem> GREEN_BABY = register("green_baby", () -> new GreenBabyItem(settings().rarity(Rarity.RARE)));
   RegistrySupplier<DiaryPageItem> DIARY_PAGE = register("diary_page", () -> new DiaryPageItem(settings().rarity(Rarity.UNCOMMON)));
   RegistrySupplier<DIOsDiaryItem> DIOS_DIARY = register("dios_diary", () -> new DIOsDiaryItem(settings().rarity(Rarity.EPIC).fireResistant()));
   RegistrySupplier<TrainingDummyItem> TRAINING_DUMMY = register("training_dummy", () -> new TrainingDummyItem(settings().stacksTo(1)));
   RegistrySupplier<Item> SINNERS_SOUL = register("sinners_soul", () -> new SinnersSoulItem(settings()));
   RegistrySupplier<Item> KNIFE = register("knife", () -> new KnifeItem(settings()));
   RegistrySupplier<Item> SCALPEL = register("scalpel", () -> new ScalpelItem(settings()));
   RegistrySupplier<Item> KNIFEBUNDLE = register("knife_bundle", () -> new KnifeBundleItem(settings().stacksTo(1)));
   RegistrySupplier<Item> ANUBIS = register("anubis", () -> new AnubisItem(settings().rarity(Rarity.RARE).stacksTo(1)));
   RegistrySupplier<Item> ANUBIS_SHEATHED = register(
      "anubis_sheathed", () -> new SheathedAnubisItem(settings().rarity(Rarity.RARE).stacksTo(1), JSpecTypeRegistry.ANUBIS)
   );
   RegistrySupplier<Item> BOXING_GLOVES = register("boxing_gloves", () -> new BoxingGlovesItem(settings().stacksTo(1), JSpecTypeRegistry.BRAWLER));
   RegistrySupplier<Item> HOLSTER = register("holster", () -> new HolsterItem(settings().stacksTo(1), JSpecTypeRegistry.RANGER));
   RegistrySupplier<Item> ROAD_ROLLER = register(
      "road_roller", () -> new VehicleItem<>(settings().rarity(Rarity.RARE).stacksTo(1), (level, owner) -> new RoadRollerEntity(level))
   );
   RegistrySupplier<Item> REQUIEM_RUBY = register("requiem_ruby", () -> new Item(settings().rarity(Rarity.EPIC).fireResistant()));
   RegistrySupplier<RequiemArrowItem> REQUIEM_ARROW = register("requiem_arrow", () -> new RequiemArrowItem(settings().rarity(Rarity.EPIC).fireResistant()));
   RegistrySupplier<LivingArrowItem> LIVING_ARROW = register("living_arrow", () -> new LivingArrowItem(settings().rarity(Rarity.RARE).fireResistant()));
   RegistrySupplier<Item> SHIV = register("shiv", () -> new ShivItem(Tiers.IRON, settings()));
   RegistrySupplier<Item> STONE_MASK = register("stone_mask", () -> new StoneMaskItem(ArmorMaterials.CHAIN, Type.HELMET, settings()));
   RegistrySupplier<HatItem> RED_HAT = register("red_hat", () -> new HatItem(ArmorMaterials.IRON, settings()));
   RegistrySupplier<Item> CINDERELLA_MASK = register("cinderella_mask", CinderellaMaskItem::new);
   RegistrySupplier<Item> BLOOD_BOTTLE = register("blood_bottle", () -> new BloodBottleItem(settings().stacksTo(1)));
   RegistrySupplier<Item> STELLAR_IRON_INGOT = register("stellar_iron_ingot", () -> new Item(settings()));
   RegistrySupplier<Item> STAND_ARROWHEAD = register("stand_arrowhead", () -> new Item(settings()));
   RegistrySupplier<Item> PRISON_KEY = register("prison_key", () -> new Item(settings()));
   RegistrySupplier<Item> PLANKTON_VIAL = register("plankton_vial", () -> new Item(settings()));
   RegistrySupplier<Item> STEEL_BALL = register("steel_ball", () -> new Item(settings()));
   RegistrySupplier<Item> GAS_CAN = register("gas_can", () -> new GasCanItem(settings().stacksTo(1)));
   RegistrySupplier<Item> MATCHBOX = register("matchbox", () -> new MatchboxItem(settings().stacksTo(1)));
   int BASE_COLOR = 15256611;
   int PART_1_COLOR = 13267480;
   int PART_2_COLOR = 3051268;
   int PART_3_COLOR = 8851652;
   int PART_4_COLOR = 3502811;
   int PART_5_COLOR = 15298025;
   int PART_6_COLOR = 7720730;
   int PART_7_COLOR = 7203195;
   int PART_8_COLOR = 5020373;
   int PART_9_COLOR = 11522768;
   RegistrySupplier<Item> BRAWLER_SPAWN_EGG = register(
      "brawler_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.BRAWLER_SPEC_USER, 15256611, 13267480, settings())
   );
   RegistrySupplier<Item> HAMON_SPAWN_EGG = register(
      "hamon_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.HAMON_SPEC_USER, 15256611, 13267480, settings())
   );
   RegistrySupplier<Item> TONPETTY_SPAWN_EGG = register(
      "tonpetty_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.TONPETTY, 15256611, 13267480, settings())
   );
   RegistrySupplier<Item> VAMPIRE_SPAWN_EGG = register(
      "vampire_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.VAMPIRE_SPEC_USER, 3051268, 13267480, settings())
   );
   RegistrySupplier<Item> ANUBIS_USER_SPAWN_EGG = register(
      "anubis_user_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.ANUBIS_SPEC_USER, 15256611, 8851652, settings())
   );
   RegistrySupplier<Item> PETSHOP_SPAWN_EGG = register(
      "petshop_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.PETSHOP, 15256611, 8851652, settings())
   );
   RegistrySupplier<Item> AYA_TSUJI_SPAWN_EGG = register(
      "aya_tsuji_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.AYA_TSUJI, 15256611, 3502811, settings())
   );
   RegistrySupplier<Item> DARBY_OLDER_SPAWN_EGG = register(
      "darby_older_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.DARBY_OLDER, 15256611, 8851652, settings())
   );
   RegistrySupplier<Item> DARBY_YOUNGER_SPAWN_EGG = register(
      "darby_younger_spawn_egg", () -> new ArchitecturySpawnEggItem(JEntityTypeRegistry.DARBY_YOUNGER, 15256611, 8851652, settings())
   );
   RegistrySupplier<Item> AU_MOCK_ITEM = register("mock_item", AuMockItem::new);
   RegistrySupplier<Item> REWIND_MOCK_ITEM = register("rewind_mock_item", RewindMockItem::new);
   RegistrySupplier<Item> FOOLISH_SAND_BLOCK = register("foolish_sand_block", () -> new BlockItem((Block)JBlockRegistry.FOOLISH_SAND_BLOCK.get(), settings()));
   RegistrySupplier<Item> SOUL_BLOCK = register("soul_block", () -> new BlockItem((Block)JBlockRegistry.SOUL_BLOCK.get(), settings()));
   RegistrySupplier<Item> METEORITE_BLOCK = register("meteorite_block", () -> new BlockItem((Block)JBlockRegistry.METEORITE_BLOCK.get(), settings()));
   RegistrySupplier<Item> POLISHED_METEORITE_BLOCK = register(
      "polished_meteorite_block", () -> new BlockItem((Block)JBlockRegistry.POLISHED_METEORITE_BLOCK.get(), settings())
   );
   RegistrySupplier<Item> METEORITE_IRON_ORE_BLOCK = register(
      "meteorite_iron_ore_block", () -> new BlockItem((Block)JBlockRegistry.METEORITE_IRON_ORE_BLOCK.get(), settings())
   );
   RegistrySupplier<Item> STELLAR_IRON_BLOCK = register("stellar_iron_block", () -> new BlockItem((Block)JBlockRegistry.STELLAR_IRON_BLOCK.get(), settings()));
   RegistrySupplier<Item> HOT_SAND_BLOCK = register("hot_sand_block", () -> new BlockItem((Block)JBlockRegistry.HOT_SAND_BLOCK.get(), settings()));
   RegistrySupplier<Item> CINDERELLA_GREEN_BLOCK = register(
      "cinderella_green_block", () -> new BlockItem((Block)JBlockRegistry.CINDERELLA_GREEN_BLOCK.get(), settings())
   );
   RegistrySupplier<Item> SOUL_WOOD_BLOCK = register("soul_wood_block", () -> new BlockItem((Block)JBlockRegistry.SOUL_WOOD_BLOCK.get(), settings()));
   RegistrySupplier<Item> COFFIN_BLOCK = register("coffin", () -> new BlockItem((Block)JBlockRegistry.COFFIN_BLOCK.get(), settings()));

   static <T extends Item> RegistrySupplier<T> register(String id, Supplier<? extends T> supplier) {
      RegistrySupplier<T> item = ITEM_REGISTRY.register(id, supplier);
      ITEMS.put(item, JCraft.id(id));
      return item;
   }

   static Properties settings() {
      return new Properties();
   }

   static void init() {
   }
}
