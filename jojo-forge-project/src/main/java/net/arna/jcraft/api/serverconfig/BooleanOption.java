package net.arna.jcraft.api.serverconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class BooleanOption extends ConfigOption {
   private boolean value;
   private final boolean defaultValue;

   public BooleanOption(ResourceLocation key, ResourceLocation category, boolean value) {
      this(key, category, null, value);
   }

   public BooleanOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, boolean value) {
      super(key, category, subcategory);
      this.value = this.defaultValue = value;
   }

   public boolean getValue() {
      return this.value;
   }

   public boolean getDefaultValue() {
      return this.defaultValue;
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.value);
   }

   @Override
   public void read(FriendlyByteBuf buf) {
      this.value = buf.readBoolean();
   }

   @Override
   public JsonElement write() {
      return new JsonPrimitive(this.value);
   }

   @Override
   public void read(JsonElement element) {
      this.value = element.getAsBoolean();
   }

   @OnlyIn(Dist.CLIENT)
   @Override
   public AbstractFieldBuilder<?, ?, ?> createField(ConfigBuilder builder, Component name, Runnable markDirty) {
      return builder.entryBuilder().startBooleanToggle(name, this.getValue()).setDefaultValue(this.getDefaultValue()).setSaveConsumer(value -> {
         this.setValue(value);
         markDirty.run();
      });
   }

   public void setValue(boolean value) {
      this.value = value;
   }
}
