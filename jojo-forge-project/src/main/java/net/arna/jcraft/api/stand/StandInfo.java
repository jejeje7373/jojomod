package net.arna.jcraft.api.stand;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import lombok.NonNull;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.ExtraCodecs;

public class StandInfo {
   public static final Codec<StandInfo> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               ExtraCodecs.COMPONENT.fieldOf("name").forGetter(StandInfo::getName),
               ExtraCodecs.COMPONENT.listOf().fieldOf("skin_names").forGetter(StandInfo::getSkinNames),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("pro_count").forGetter(StandInfo::getProCount),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("con_count").forGetter(StandInfo::getConCount),
               ExtraCodecs.COMPONENT.optionalFieldOf("free_space", Component.empty()).forGetter(StandInfo::getFreeSpace)
            )
            .apply(instance, StandInfo::new)
   );
   @NonNull
   private final Component name;
   private final AtomicReference<Object> nameKey = new AtomicReference<>();
   private final AtomicReference<Object> reducedNameKey = new AtomicReference<>();
   @NonNull
   private List<Component> skinNames;
   private int proCount;
   private int conCount;
   @NonNull
   private Component freeSpace;

   public static StandInfo of(@NonNull Component name) {
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else {
         return builder().name(name).build();
      }
   }

   public int getSkinCount() {
      return this.skinNames.size() + 1;
   }

   private static Component $default$freeSpace() {
      return Component.empty();
   }

   StandInfo(@NonNull Component name, @NonNull List<Component> skinNames, int proCount, int conCount, @NonNull Component freeSpace) {
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else if (skinNames == null) {
         throw new NullPointerException("skinNames is marked non-null but is null");
      } else if (freeSpace == null) {
         throw new NullPointerException("freeSpace is marked non-null but is null");
      } else {
         this.name = name;
         this.skinNames = skinNames;
         this.proCount = proCount;
         this.conCount = conCount;
         this.freeSpace = freeSpace;
      }
   }

   public static StandInfo.Builder builder() {
      return new StandInfo.Builder();
   }

   public StandInfo.Builder toBuilder() {
      StandInfo.Builder builder = new StandInfo.Builder().name(this.name).proCount(this.proCount).conCount(this.conCount).freeSpace(this.freeSpace);
      if (this.skinNames != null) {
         builder.skinNames(this.skinNames);
      }

      return builder;
   }

   @NonNull
   public Component getName() {
      return this.name;
   }

   @NonNull
   public List<Component> getSkinNames() {
      return this.skinNames;
   }

   public int getProCount() {
      return this.proCount;
   }

   public int getConCount() {
      return this.conCount;
   }

   @NonNull
   public Component getFreeSpace() {
      return this.freeSpace;
   }

   public StandInfo withName(@NonNull Component name) {
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else {
         return this.name == name ? this : new StandInfo(name, this.skinNames, this.proCount, this.conCount, this.freeSpace);
      }
   }

   public StandInfo withSkinNames(@NonNull List<Component> skinNames) {
      if (skinNames == null) {
         throw new NullPointerException("skinNames is marked non-null but is null");
      } else {
         return this.skinNames == skinNames ? this : new StandInfo(this.name, skinNames, this.proCount, this.conCount, this.freeSpace);
      }
   }

   public StandInfo withProCount(int proCount) {
      return this.proCount == proCount ? this : new StandInfo(this.name, this.skinNames, proCount, this.conCount, this.freeSpace);
   }

   public StandInfo withConCount(int conCount) {
      return this.conCount == conCount ? this : new StandInfo(this.name, this.skinNames, this.proCount, conCount, this.freeSpace);
   }

   public StandInfo withFreeSpace(@NonNull Component freeSpace) {
      if (freeSpace == null) {
         throw new NullPointerException("freeSpace is marked non-null but is null");
      } else {
         return this.freeSpace == freeSpace ? this : new StandInfo(this.name, this.skinNames, this.proCount, this.conCount, freeSpace);
      }
   }

   @Override
   public String toString() {
      return "StandInfo(name="
         + this.getName()
         + ", nameKey="
         + this.getNameKey()
         + ", reducedNameKey="
         + this.getReducedNameKey()
         + ", skinNames="
         + this.getSkinNames()
         + ", proCount="
         + this.getProCount()
         + ", conCount="
         + this.getConCount()
         + ", freeSpace="
         + this.getFreeSpace()
         + ")";
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof StandInfo other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.getProCount() != other.getProCount()) {
         return false;
      } else if (this.getConCount() != other.getConCount()) {
         return false;
      } else {
         Object this$name = this.getName();
         Object other$name = other.getName();
         if (this$name == null ? other$name == null : this$name.equals(other$name)) {
            Object this$nameKey = this.getNameKey();
            Object other$nameKey = other.getNameKey();
            if (this$nameKey == null ? other$nameKey == null : this$nameKey.equals(other$nameKey)) {
               Object this$reducedNameKey = this.getReducedNameKey();
               Object other$reducedNameKey = other.getReducedNameKey();
               if (this$reducedNameKey == null ? other$reducedNameKey == null : this$reducedNameKey.equals(other$reducedNameKey)) {
                  Object this$skinNames = this.getSkinNames();
                  Object other$skinNames = other.getSkinNames();
                  if (this$skinNames == null ? other$skinNames == null : this$skinNames.equals(other$skinNames)) {
                     Object this$freeSpace = this.getFreeSpace();
                     Object other$freeSpace = other.getFreeSpace();
                     return this$freeSpace == null ? other$freeSpace == null : this$freeSpace.equals(other$freeSpace);
                  } else {
                     return false;
                  }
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
      return other instanceof StandInfo;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + this.getProCount();
      result = result * 59 + this.getConCount();
      Object $name = this.getName();
      result = result * 59 + ($name == null ? 43 : $name.hashCode());
      Object $nameKey = this.getNameKey();
      result = result * 59 + ($nameKey == null ? 43 : $nameKey.hashCode());
      Object $reducedNameKey = this.getReducedNameKey();
      result = result * 59 + ($reducedNameKey == null ? 43 : $reducedNameKey.hashCode());
      Object $skinNames = this.getSkinNames();
      result = result * 59 + ($skinNames == null ? 43 : $skinNames.hashCode());
      Object $freeSpace = this.getFreeSpace();
      return result * 59 + ($freeSpace == null ? 43 : $freeSpace.hashCode());
   }

   public String getNameKey() {
      Object $value = this.nameKey.get();
      if ($value == null) {
         synchronized (this.nameKey) {
            $value = this.nameKey.get();
            if ($value == null) {
               String actualValue = this.name.getContents() instanceof TranslatableContents tc ? tc.getKey() : "entity.jcraft.unknown";
               $value = actualValue == null ? this.nameKey : actualValue;
               this.nameKey.set($value);
            }
         }
      }

      return (String)($value == this.nameKey ? null : $value);
   }

   public String getReducedNameKey() {
      Object $value = this.reducedNameKey.get();
      if ($value == null) {
         synchronized (this.reducedNameKey) {
            $value = this.reducedNameKey.get();
            if ($value == null) {
               String actualValue = this.getNameKey().split("\\.", 3)[2];
               $value = actualValue == null ? this.reducedNameKey : actualValue;
               this.reducedNameKey.set($value);
            }
         }
      }

      return (String)($value == this.reducedNameKey ? null : $value);
   }

   public static class Builder {
      private Component name;
      private com.google.common.collect.ImmutableList.Builder<Component> skinNames;
      private int proCount;
      private int conCount;
      private boolean freeSpace$set;
      private Component freeSpace$value;

      Builder() {
      }

      public StandInfo.Builder name(@NonNull Component name) {
         if (name == null) {
            throw new NullPointerException("name is marked non-null but is null");
         } else {
            this.name = name;
            return this;
         }
      }

      public StandInfo.Builder skinName(Component skinName) {
         if (this.skinNames == null) {
            this.skinNames = ImmutableList.builder();
         }

         this.skinNames.add(skinName);
         return this;
      }

      public StandInfo.Builder skinNames(Iterable<? extends Component> skinNames) {
         if (skinNames == null) {
            throw new NullPointerException("skinNames cannot be null");
         } else {
            if (this.skinNames == null) {
               this.skinNames = ImmutableList.builder();
            }

            this.skinNames.addAll(skinNames);
            return this;
         }
      }

      public StandInfo.Builder clearSkinNames() {
         this.skinNames = null;
         return this;
      }

      public StandInfo.Builder proCount(int proCount) {
         this.proCount = proCount;
         return this;
      }

      public StandInfo.Builder conCount(int conCount) {
         this.conCount = conCount;
         return this;
      }

      public StandInfo.Builder freeSpace(@NonNull Component freeSpace) {
         if (freeSpace == null) {
            throw new NullPointerException("freeSpace is marked non-null but is null");
         } else {
            this.freeSpace$value = freeSpace;
            this.freeSpace$set = true;
            return this;
         }
      }

      public StandInfo build() {
         List<Component> skinNames = this.skinNames == null ? ImmutableList.of() : this.skinNames.build();
         Component freeSpace$value = this.freeSpace$value;
         if (!this.freeSpace$set) {
            freeSpace$value = StandInfo.$default$freeSpace();
         }

         return new StandInfo(this.name, skinNames, this.proCount, this.conCount, freeSpace$value);
      }

      @Override
      public String toString() {
         return "StandInfo.Builder(name="
            + this.name
            + ", skinNames="
            + this.skinNames
            + ", proCount="
            + this.proCount
            + ", conCount="
            + this.conCount
            + ", freeSpace$value="
            + this.freeSpace$value
            + ")";
      }
   }
}
