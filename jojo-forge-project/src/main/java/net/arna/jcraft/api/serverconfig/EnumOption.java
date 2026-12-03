package net.arna.jcraft.api.serverconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.Arrays;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class EnumOption<E extends Enum<?>> extends ConfigOption {
   private final Class<E> clazz;
   private E value;
   private final E defaultValue;

   public EnumOption(ResourceLocation key, ResourceLocation category, Class<E> clazz, E value) {
      this(key, category, null, clazz, value);
   }

   public EnumOption(ResourceLocation key, ResourceLocation category, ResourceLocation subcategory, Class<E> clazz, E value) {
      super(key, category, subcategory);
      this.clazz = clazz;
      this.value = this.defaultValue = value;
   }

   public void setValue(int ordinal) {
      this.setValue(this.clazz.getEnumConstants()[ordinal]);
   }

   public void setValue(E value) {
      this.value = value;
   }

   @Override
   public void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.value.ordinal());
   }

   @Override
   public void read(FriendlyByteBuf buf) {
      this.setValue(buf.readVarInt());
   }

   @Override
   public JsonElement write() {
      return new JsonPrimitive(this.value.name());
   }

   @Override
   public void read(JsonElement element) {
      String name = element.getAsString();
      this.value = Arrays.stream(this.clazz.getEnumConstants()).filter(e -> e.name().equals(name)).findFirst().orElseThrow();
   }

   @OnlyIn(Dist.CLIENT)
   @Override
   public AbstractFieldBuilder<?, ?, ?> createField(ConfigBuilder builder, Component name, Runnable markDirty) {
      return builder.entryBuilder().startEnumSelector(name, this.getClazz(), this.getValue()).setDefaultValue(this.getDefaultValue()).setSaveConsumer(e -> {
         this.setValue(e.ordinal());
         markDirty.run();
      });
   }

   public Class<E> getClazz() {
      return this.clazz;
   }

   public E getValue() {
      return this.value;
   }

   public E getDefaultValue() {
      return this.defaultValue;
   }
}
