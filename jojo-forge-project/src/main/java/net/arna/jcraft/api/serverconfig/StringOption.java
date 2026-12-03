package net.arna.jcraft.api.serverconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import lombok.NonNull;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class StringOption extends ConfigOption {
   @NonNull
   private String value;
   private final String defaultValue;

   public StringOption(ResourceLocation key, ResourceLocation category, String defaultValue) {
      this(key, category, null, defaultValue);
   }

   public StringOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, String defaultValue) {
      super(key, category, subcategory);
      this.value = this.defaultValue = defaultValue;
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.value);
   }

   @Override
   public void read(FriendlyByteBuf buf) {
      this.value = buf.readUtf();
   }

   @Override
   public JsonElement write() {
      return new JsonPrimitive(this.value);
   }

   @Override
   public void read(JsonElement element) {
      this.value = element.getAsString();
   }

   @OnlyIn(Dist.CLIENT)
   @Override
   public AbstractFieldBuilder<?, ?, ?> createField(ConfigBuilder builder, Component name, Runnable markDirty) {
      return builder.entryBuilder().startTextField(name, this.value).setDefaultValue(this.defaultValue).setSaveConsumer(newValue -> {
         this.value = newValue;
         markDirty.run();
      });
   }

   @NonNull
   public String getValue() {
      return this.value;
   }

   public void setValue(@NonNull String value) {
      if (value == null) {
         throw new NullPointerException("value is marked non-null but is null");
      } else {
         this.value = value;
      }
   }

   public String getDefaultValue() {
      return this.defaultValue;
   }
}
