package net.arna.jcraft.api.registry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.spec.SpecTypeUtil;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.item.SpecDiscItem;
import net.arna.jcraft.common.item.StandDiscItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTab.Row;
import net.minecraft.world.level.ItemLike;

public interface JCreativeMenuTabRegistry {
   static void init() {
      JCraft.CREATIVE_TAB_REGISTRY.register("general", JCreativeMenuTabRegistry::createJcraftItemGroup);
      JCraft.CREATIVE_TAB_REGISTRY.register("stand_discs", JCreativeMenuTabRegistry::createStandDiscItemGroup);
   }

   static CreativeModeTab createJcraftItemGroup() {
      return CreativeModeTab.builder(Row.TOP, 0)
         .title(Component.translatable("itemGroup.jcraft.main"))
         .icon(() -> ((Item)JItemRegistry.STAND_ARROW.get()).getDefaultInstance())
         .displayItems((displayContext, entries) -> {
            entries.accept((ItemLike)JItemRegistry.METEORITE_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.POLISHED_METEORITE_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.METEORITE_IRON_ORE_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.STELLAR_IRON_INGOT.get());
            entries.accept((ItemLike)JItemRegistry.STELLAR_IRON_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.STAND_ARROWHEAD.get());
            entries.accept((ItemLike)JItemRegistry.STAND_ARROW.get());
            entries.accept((ItemLike)JItemRegistry.LIVING_ARROW.get());
            entries.accept((ItemLike)JItemRegistry.REQUIEM_RUBY.get());
            entries.accept((ItemLike)JItemRegistry.REQUIEM_ARROW.get());
            entries.accept((ItemLike)JItemRegistry.GREEN_BABY.get());
            entries.accept((ItemLike)JItemRegistry.FV_REVOLVER.get());
            entries.accept((ItemLike)JItemRegistry.BULLET.get());
            entries.accept((ItemLike)JItemRegistry.SCALPEL.get());
            entries.accept((ItemLike)JItemRegistry.KQ_COIN.get());
            entries.accept((ItemLike)JItemRegistry.FOOLISH_SAND_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.TRAINING_DUMMY.get());
            entries.accept((ItemLike)JItemRegistry.CINDERELLA_GREEN_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.SINNERS_SOUL.get());
            entries.accept((ItemLike)JItemRegistry.SOUL_BLOCK.get());
            entries.accept((ItemLike)JItemRegistry.KNIFE.get());
            entries.accept((ItemLike)JItemRegistry.KNIFEBUNDLE.get());
            entries.accept((ItemLike)JItemRegistry.GAS_CAN.get());
            entries.accept((ItemLike)JItemRegistry.MATCHBOX.get());
            entries.accept((ItemLike)JItemRegistry.ANUBIS_SHEATHED.get());
            entries.accept((ItemLike)JItemRegistry.ANUBIS.get());
            entries.accept((ItemLike)JItemRegistry.BOXING_GLOVES.get());
            entries.accept((ItemLike)JItemRegistry.HOLSTER.get());
            entries.accept((ItemLike)JItemRegistry.PEACEMAKER.get());
            ItemStack stack = new ItemStack((ItemLike)JItemRegistry.BLOOD_BOTTLE.get());
            stack.getOrCreateTag().putFloat("Blood", 16.0F);
            entries.accept((ItemLike)JItemRegistry.CINDERELLA_MASK.get());

            for (int i = 1; i <= 3; i++) {
               ItemStack stackx = new ItemStack(Items.ENCHANTED_BOOK);
               CompoundTag nbt = stackx.getOrCreateTag();
               ListTag enchantments = new ListTag();
               CompoundTag enchantment = new CompoundTag();
               enchantment.putString("id", "jcraft:cinderellas_kiss");
               enchantment.putShort("lvl", (short)i);
               enchantments.add(enchantment);
               nbt.put("StoredEnchantments", enchantments);
               entries.accept(stackx);
            }

            entries.accept((ItemLike)JItemRegistry.BRAWLER_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.HAMON_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.TONPETTY_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.ANUBIS_USER_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.DARBY_OLDER_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.DARBY_YOUNGER_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.PETSHOP_SPAWN_EGG.get());
            entries.accept((ItemLike)JItemRegistry.AYA_TSUJI_SPAWN_EGG.get());
            if (JItemRegistry.DEBUG_WAND != null) {
               entries.accept((ItemLike)JItemRegistry.DEBUG_WAND.get());
            }
         })
         .build();
   }

   static CreativeModeTab createStandDiscItemGroup() {
      return CreativeModeTab.builder(Row.TOP, 1)
         .title(Component.translatable("itemGroup.jcraft.discs"))
         .icon(() -> ((Item)JItemRegistry.DISC.get()).getDefaultInstance())
         .displayItems((displayContext, entries) -> {
            entries.accept((ItemLike)JItemRegistry.DISC.get());
            entries.accept((ItemLike)JItemRegistry.SPEC_DISC.get());
            List<SpecType> specList = new ArrayList<>(SpecTypeUtil.streamAllRegular().toList());
            specList.sort(Comparator.comparing(s -> s.getData().getName().getString()));

            for (SpecType specType : specList) {
               entries.accept(SpecDiscItem.createDiscStack(specType));
            }

            entries.accept((ItemLike)JItemRegistry.STAND_DISC.get());
            List<StandType> standList = new ArrayList<>(StandTypeUtil.streamAllRegular().toList());
            Comparator<StandType> standComp = Comparator.comparing(s -> s.getData().getInfo().getName().getString());
            standList.sort(standComp);

            for (StandType standType : standList) {
               for (int skin = 0; skin < standType.getData().getInfo().getSkinCount(); skin++) {
                  entries.accept(StandDiscItem.createDiscStack(standType, skin));
               }
            }

            standList = new ArrayList<>(StandTypeUtil.streamAllEvolutions().toList());
            standList.sort(standComp);

            for (StandType standType : standList) {
               for (int skin = 0; skin < standType.getData().getInfo().getSkinCount(); skin++) {
                  entries.accept(StandDiscItem.createDiscStack(standType, skin));
               }
            }
         })
         .build();
   }
}
