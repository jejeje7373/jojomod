package net.arna.jcraft.api.serverconfig;

import com.google.gson.JsonElement;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

public abstract class ConfigOption {
   private static final Map<ResourceLocation, ConfigOption> options = new LinkedHashMap<>();
   private final ResourceLocation key;
   private final ResourceLocation category;
   private final ResourceLocation subcategory;

   protected ConfigOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory) {
      this.key = key;
      this.category = category;
      this.subcategory = subcategory;
      if (options.containsKey(key)) {
         throw new IllegalArgumentException("Option with the given key already exists: " + key);
      } else {
         options.put(key, this);
      }
   }

   @Nullable
   public static ConfigOption getOption(ResourceLocation key) {
      return options.get(key);
   }

   public static Map<ResourceLocation, ConfigOption> getOptions() {
      return Collections.unmodifiableMap(options);
   }

   public abstract void write(FriendlyByteBuf var1);

   public abstract void read(FriendlyByteBuf var1);

   public abstract JsonElement write();

   public abstract void read(JsonElement var1);

   @OnlyIn(Dist.CLIENT)
   public abstract AbstractFieldBuilder<?, ?, ?> createField(ConfigBuilder var1, Component var2, Runnable var3);

   public ResourceLocation getKey() {
      return this.key;
   }

   public ResourceLocation getCategory() {
      return this.category;
   }

   public ResourceLocation getSubcategory() {
      return this.subcategory;
   }
}
