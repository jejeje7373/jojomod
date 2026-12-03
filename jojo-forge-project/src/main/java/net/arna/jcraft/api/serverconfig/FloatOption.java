package net.arna.jcraft.api.serverconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import me.shedaniel.clothconfig2.impl.builders.FloatFieldBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class FloatOption extends ConfigOption {
   private float value;
   private final float defaultValue;
   private Float min;
   private Float max;

   public FloatOption(ResourceLocation key, ResourceLocation category, float value) {
      this(key, category, null, value);
   }

   public FloatOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, float value) {
      super(key, category, null);
      this.value = this.defaultValue = value;
   }

   public FloatOption(ResourceLocation key, ResourceLocation category, float value, float min) {
      this(key, category, null, value, min);
   }

   public FloatOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, float value, float min) {
      super(key, category, subcategory);
      this.value = this.defaultValue = value;
      this.min = min;
   }

   public FloatOption(ResourceLocation key, ResourceLocation category, float value, float min, float max) {
      this(key, category, null, value, min, max);
   }

   public FloatOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, float value, float min, float max) {
      super(key, category, subcategory);
      this.value = this.defaultValue = value;
      this.min = min;
      this.max = max;
   }

   public void setValue(float value) {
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
      buf.writeFloat(this.value);
   }

   @Override
   public void read(FriendlyByteBuf buf) {
      this.value = buf.readFloat();
   }

   @Override
   public JsonElement write() {
      return new JsonPrimitive(this.value);
   }

   @Override
   public void read(JsonElement element) {
      this.value = element.getAsFloat();
   }

   @OnlyIn(Dist.CLIENT)
   @Override
   public AbstractFieldBuilder<?, ?, ?> createField(ConfigBuilder builder, Component name, Runnable markDirty) {
      return ((FloatFieldBuilder)((FloatFieldBuilder)builder.entryBuilder()
               .startFloatField(name, this.getValue())
               .setDefaultValue(this.getDefaultValue())
               .setMin(this.getMin()))
            .setMax(this.getMax()))
         .setSaveConsumer(value1 -> {
            this.setValue(value1);
            markDirty.run();
         });
   }

   public float getValue() {
      return this.value;
   }

   public float getDefaultValue() {
      return this.defaultValue;
   }

   public Float getMin() {
      return this.min;
   }

   public Float getMax() {
      return this.max;
   }
}
