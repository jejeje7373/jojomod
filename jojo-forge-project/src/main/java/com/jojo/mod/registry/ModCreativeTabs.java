package com.jojo.mod.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModCreativeTabs {
   public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "jojo");
   public static final RegistryObject<CreativeModeTab> JOJO_TAB = CREATIVE_MODE_TABS.register(
      "jojo_tab",
      () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.jojo.jojo_tab"))
            .icon(() -> new ItemStack((ItemLike)ModItems.STONE_MASK.get()))
            .displayItems((var0, var1) -> {
               var1.accept((ItemLike)ModItems.STONE_MASK.get());
               var1.accept((ItemLike)ModItems.STAND_ARROW.get());
               var1.accept((ItemLike)ModItems.THROWING_KNIFE.get());
               var1.accept((ItemLike)ModItems.SPIN_LESSON_NOTE.get());
               var1.accept((ItemLike)ModItems.STEEL_BALL.get());
               var1.accept((ItemLike)ModItems.HERBAL_TEA.get());
               var1.accept((ItemLike)ModItems.BEER.get());
               var1.accept((ItemLike)ModItems.SAINTS_CORPSE_RIGHT_ARM.get());
               var1.accept((ItemLike)ModItems.SAINTS_CORPSE_LEFT_ARM.get());
               var1.accept((ItemLike)ModItems.SAINTS_CORPSE_HEART.get());
               var1.accept((ItemLike)ModItems.SAINTS_CORPSE_EYES.get());
               var1.accept((ItemLike)ModItems.SAINTS_CORPSE_SPINE.get());
               var1.accept((ItemLike)ModItems.SAINTS_CORPSE_RIB_CAGE.get());
            })
            .build()
   );

   public static void register(IEventBus var0) {
      CREATIVE_MODE_TABS.register(var0);
   }
}
