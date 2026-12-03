package net.arna.jcraft.client.gui;

import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import com.google.common.collect.Multimaps;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map.Entry;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import me.shedaniel.clothconfig2.impl.builders.SubCategoryBuilder;
import net.arna.jcraft.api.serverconfig.ConfigOption;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.network.c2s.ConfigUpdatePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class ServerConfigUI {
   private static final String OPTION_FORMAT = "%s.serverconfig.option.%s";
   private static final String CATEGORY_FORMAT = "%s.serverconfig.category.%s";
   private static final String SUBCATEGORY_FORMAT = "%s.serverconfig.subcategory.%s";
   private static final String ADDONS_CATEGORY = "jcraft.serverconfig.category.addons";

   public static void show(boolean editable) {
      ConfigBuilder builder = ConfigBuilder.create();
      Set<ConfigOption> changedOptions = new HashSet<>();
      Multimap<ResourceLocation, ConfigOption> byCategory = ConfigOption.getOptions()
         .values()
         .stream()
         .collect(Multimaps.toMultimap(ConfigOption::getCategory, o -> o, () -> MultimapBuilder.linkedHashKeys().linkedHashSetValues().build()));
      List<Entry<ResourceLocation, Collection<ConfigOption>>> entries = new ArrayList<>(byCategory.asMap().entrySet());
      entries.sort((e1, e2) -> {
         if (e1.getKey().equals(e2.getKey())) {
            return 0;
         } else {
            boolean firstJCraft = "jcraft".equals(e1.getKey().getNamespace());
            boolean secondJCraft = "jcraft".equals(e2.getKey().getNamespace());
            if (firstJCraft && !secondJCraft) {
               return -1;
            } else {
               return !firstJCraft && secondJCraft ? 1 : 0;
            }
         }
      });

      for (Entry<ResourceLocation, Collection<ConfigOption>> catOptions : entries) {
         ResourceLocation categoryId = catOptions.getKey();
         String categoryKey = String.format("%s.serverconfig.category.%s", categoryId.getNamespace(), categoryId.getPath());
         SubCategoryBuilder subcat = null;
         if (!"jcraft".equals(categoryId.getNamespace()) && catOptions.getValue().size() < 5) {
            subcat = builder.entryBuilder().startSubCategory(Component.translatable(categoryKey));
         }

         ConfigCategory category = builder.getOrCreateCategory(Component.translatable(subcat == null ? categoryKey : "jcraft.serverconfig.category.addons"));
         Multimap<ResourceLocation, ConfigOption> bySubcategory = catOptions.getValue()
            .stream()
            .collect(Multimaps.toMultimap(ConfigOption::getSubcategory, o -> o, () -> MultimapBuilder.linkedHashKeys().linkedHashSetValues().build()));

         for (Entry<ResourceLocation, Collection<ConfigOption>> subcatOptions : bySubcategory.asMap().entrySet()) {
            ResourceLocation subcatId = subcatOptions.getKey();
            SubCategoryBuilder subcat1 = null;
            if (subcatOptions.getKey() != null) {
               String subcategoryKey = String.format("%s.serverconfig.subcategory.%s", subcatId.getNamespace(), subcatId.getPath());
               subcat1 = builder.entryBuilder().startSubCategory(Component.translatable(subcategoryKey));
            }

            for (ConfigOption option : subcatOptions.getValue()) {
               AbstractConfigListEntry<?> entry = createEntryForOption(option, builder, changedOptions);
               if (subcat1 == null) {
                  if (subcat == null) {
                     category.addEntry(entry);
                  } else {
                     subcat.add(entry);
                  }
               } else {
                  subcat1.add(entry);
               }
            }

            if (subcat1 != null) {
               if (subcat == null) {
                  category.addEntry(subcat1.build());
               } else {
                  subcat.add(subcat1.build());
               }
            }
         }

         if (subcat != null) {
            category.addEntry(subcat.build());
         }
      }

      builder.setEditable(editable);
      builder.setSavingRunnable(
         () -> NetworkManager.sendToServer(ConfigUpdatePacket.ID, JServerConfig.writeOptions(new FriendlyByteBuf(Unpooled.buffer()), changedOptions))
      );
      Minecraft.getInstance().setScreen(builder.build());
   }

   private static AbstractConfigListEntry<?> createEntryForOption(ConfigOption option, ConfigBuilder builder, Set<ConfigOption> changedOptions) {
      ResourceLocation key = option.getKey();
      String optionKey = String.format("%s.serverconfig.option.%s", key.getNamespace(), key.getPath());
      String tooltipKey = optionKey + ".tooltip";
      Component name = Component.translatable(optionKey);
      AbstractFieldBuilder<?, ?, ?> entry = option.createField(builder, name, () -> changedOptions.add(option));
      if (I18n.exists(tooltipKey)) {
         entry.setTooltip(new Component[]{Component.translatable(tooltipKey)});
      }

      return entry.build();
   }
}
