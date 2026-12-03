package net.arna.jcraft.api.serverconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import me.shedaniel.clothconfig2.impl.builders.IntFieldBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class IntOption extends ConfigOption {
   private int value;
   private final int defaultValue;
   private Integer min;
   private Integer max;

   public IntOption(ResourceLocation key, ResourceLocation category, int value) {
      this(key, category, null, value);
   }

   public IntOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, int value) {
      super(key, category, null);
      this.value = this.defaultValue = value;
   }

   public IntOption(ResourceLocation key, ResourceLocation category, int value, int min) {
      this(key, category, null, value, min);
   }

   public IntOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, int value, int min) {
      super(key, category, subcategory);
      this.value = this.defaultValue = value;
      this.min = min;
   }

   public IntOption(ResourceLocation key, ResourceLocation category, int value, int min, int max) {
      this(key, category, null, value, min, max);
   }

   public IntOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, int value, int min, int max) {
      super(key, category, subcategory);
      this.value = this.defaultValue = value;
      this.min = min;
      this.max = max;
   }

   public void setValue(int value) {
      if (this.min != null && value < this.min) {
         value = this.min;
      }

      if (this.max != null && value > this.max) {
         value = this.max;
      }

      this.value = value;
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.value);
   }

   @Override
   public void read(FriendlyByteBuf buf) {
      this.value = buf.readVarInt();
   }

   @Override
   public JsonElement write() {
      return new JsonPrimitive(this.value);
   }

   @Override
   public void read(JsonElement element) {
      this.value = element.getAsInt();
   }

   @OnlyIn(Dist.CLIENT)
   @Override
   public AbstractFieldBuilder<?, ?, ?> createField(ConfigBuilder builder, Component name, Runnable markDirty) {
      return (AbstractFieldBuilder<?, ?, ?>)(this.getMin() != null && this.getMax() != null
         ? builder.entryBuilder()
            .startIntSlider(name, this.getValue(), this.getMin(), this.getMax())
            .setDefaultValue(this.getDefaultValue())
            .setSaveConsumer(value -> {
               this.setValue(value);
               markDirty.run();
            })
         : ((IntFieldBuilder)((IntFieldBuilder)builder.entryBuilder()
                  .startIntField(name, this.getValue())
                  .setDefaultValue(this.getDefaultValue())
                  .setMin(this.getMin()))
               .setMax(this.getMax()))
            .setSaveConsumer(value1 -> {
               this.setValue(value1);
               markDirty.run();
            }));
   }

   public int getValue() {
      return this.value;
   }

   public int getDefaultValue() {
      return this.defaultValue;
   }

   public Integer getMin() {
      return this.min;
   }

   public Integer getMax() {
      return this.max;
   }
}
