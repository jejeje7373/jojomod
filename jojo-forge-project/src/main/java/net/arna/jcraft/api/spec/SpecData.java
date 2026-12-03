package net.arna.jcraft.api.spec;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.ExtraCodecs;

public class SpecData {
   public static final SpecData EMPTY = new SpecData(Component.translatable("spec.jcraft.none"));
   public static final Codec<SpecData> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               ExtraCodecs.COMPONENT.fieldOf("name").forGetter(SpecData::getName),
               ExtraCodecs.COMPONENT.optionalFieldOf("description", Component.empty()).forGetter(SpecData::getDescription),
               ExtraCodecs.COMPONENT.optionalFieldOf("free_space", Component.empty()).forGetter(SpecData::getDetails)
            )
            .apply(instance, SpecData::new)
   );
   private final Component name;
   private Component description;
   private Component details;
   private final AtomicReference<Object> nameKey = new AtomicReference<>();

   private static Component $default$description() {
      return Component.empty();
   }

   private static Component $default$details() {
      return Component.empty();
   }

   public static SpecData.Builder builder() {
      return new SpecData.Builder();
   }

   public SpecData.Builder toBuilder() {
      return new SpecData.Builder().name(this.name).description(this.description).details(this.details);
   }

   public Component getName() {
      return this.name;
   }

   public Component getDescription() {
      return this.description;
   }

   public Component getDetails() {
      return this.details;
   }

   public SpecData withName(Component name) {
      return this.name == name ? this : new SpecData(name, this.description, this.details);
   }

   public SpecData withDescription(Component description) {
      return this.description == description ? this : new SpecData(this.name, description, this.details);
   }

   public SpecData withDetails(Component details) {
      return this.details == details ? this : new SpecData(this.name, this.description, details);
   }

   private SpecData(Component name, Component description, Component details) {
      this.name = name;
      this.description = description;
      this.details = details;
   }

   private SpecData(Component name) {
      this.name = name;
      this.description = $default$description();
      this.details = $default$details();
   }

   public static SpecData of(Component name) {
      return new SpecData(name);
   }

   @Override
   public String toString() {
      return "SpecData(name="
         + this.getName()
         + ", description="
         + this.getDescription()
         + ", details="
         + this.getDetails()
         + ", nameKey="
         + this.getNameKey()
         + ")";
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof SpecData other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else {
         Object this$name = this.getName();
         Object other$name = other.getName();
         if (this$name == null ? other$name == null : this$name.equals(other$name)) {
            Object this$description = this.getDescription();
            Object other$description = other.getDescription();
            if (this$description == null ? other$description == null : this$description.equals(other$description)) {
               Object this$details = this.getDetails();
               Object other$details = other.getDetails();
               if (this$details == null ? other$details == null : this$details.equals(other$details)) {
                  Object this$nameKey = this.getNameKey();
                  Object other$nameKey = other.getNameKey();
                  return this$nameKey == null ? other$nameKey == null : this$nameKey.equals(other$nameKey);
               } else {
                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   protected boolean canEqual(Object other) {
      return other instanceof SpecData;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      Object $name = this.getName();
      result = result * 59 + ($name == null ? 43 : $name.hashCode());
      Object $description = this.getDescription();
      result = result * 59 + ($description == null ? 43 : $description.hashCode());
      Object $details = this.getDetails();
      result = result * 59 + ($details == null ? 43 : $details.hashCode());
      Object $nameKey = this.getNameKey();
      return result * 59 + ($nameKey == null ? 43 : $nameKey.hashCode());
   }

   public String getNameKey() {
      Object $value = this.nameKey.get();
      if ($value == null) {
         synchronized (this.nameKey) {
            $value = this.nameKey.get();
            if ($value == null) {
               String actualValue = this.name.getContents() instanceof TranslatableContents tc ? tc.getKey() : "spec.jcraft.none";
               $value = actualValue == null ? this.nameKey : actualValue;
               this.nameKey.set($value);
            }
         }
      }

      return (String)($value == this.nameKey ? null : $value);
   }

   public static class Builder {
      private Component name;
      private boolean description$set;
      private Component description$value;
      private boolean details$set;
      private Component details$value;

      Builder() {
      }

      public SpecData.Builder name(Component name) {
         this.name = name;
         return this;
      }

      public SpecData.Builder description(Component description) {
         this.description$value = description;
         this.description$set = true;
         return this;
      }

      public SpecData.Builder details(Component details) {
         this.details$value = details;
         this.details$set = true;
         return this;
      }

      public SpecData build() {
         Component description$value = this.description$value;
         if (!this.description$set) {
            description$value = SpecData.$default$description();
         }

         Component details$value = this.details$value;
         if (!this.details$set) {
            details$value = SpecData.$default$details();
         }

         return new SpecData(this.name, description$value, details$value);
      }

      @Override
      public String toString() {
         return "SpecData.Builder(name=" + this.name + ", description$value=" + this.description$value + ", details$value=" + this.details$value + ")";
      }
   }
}
