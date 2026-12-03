package net.arna.jcraft.api.stand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Supplier;
import lombok.NonNull;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import org.jetbrains.annotations.Nullable;

public class SummonData {
   public static final SummonData EMPTY = of(() -> null);
   public static final Codec<SummonData> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               SoundEvent.CODEC
                  .<Supplier<SoundEvent>>xmap(h -> h::value, s -> BuiltInRegistries.SOUND_EVENT.wrapAsHolder(s.get()))
                  .fieldOf("sound")
                  .forGetter(d -> d.sound),
               Codec.BOOL.optionalFieldOf("play_generic_sound", false).forGetter(SummonData::isPlayGenericSound),
               Codec.INT.optionalFieldOf("anim_duration", 19).forGetter(SummonData::getAnimDuration)
            )
            .apply(instance, SummonData::new)
   );
   @NonNull
   private Supplier<SoundEvent> sound;
   private boolean playGenericSound;
   private int animDuration;

   public static SummonData of(Supplier<SoundEvent> sound) {
      return builder().sound(sound).build();
   }

   @Nullable
   public SoundEvent getSound() {
      return this.sound.get();
   }

   private static int $default$animDuration() {
      return 19;
   }

   SummonData(@NonNull Supplier<SoundEvent> sound, boolean playGenericSound, int animDuration) {
      if (sound == null) {
         throw new NullPointerException("sound is marked non-null but is null");
      } else {
         this.sound = sound;
         this.playGenericSound = playGenericSound;
         this.animDuration = animDuration;
      }
   }

   public static SummonData.Builder builder() {
      return new SummonData.Builder();
   }

   public SummonData.Builder toBuilder() {
      return new SummonData.Builder().sound(this.sound).playGenericSound(this.playGenericSound).animDuration(this.animDuration);
   }

   public boolean isPlayGenericSound() {
      return this.playGenericSound;
   }

   public int getAnimDuration() {
      return this.animDuration;
   }

   public SummonData withSound(@NonNull Supplier<SoundEvent> sound) {
      if (sound == null) {
         throw new NullPointerException("sound is marked non-null but is null");
      } else {
         return this.sound == sound ? this : new SummonData(sound, this.playGenericSound, this.animDuration);
      }
   }

   public SummonData withPlayGenericSound(boolean playGenericSound) {
      return this.playGenericSound == playGenericSound ? this : new SummonData(this.sound, playGenericSound, this.animDuration);
   }

   public SummonData withAnimDuration(int animDuration) {
      return this.animDuration == animDuration ? this : new SummonData(this.sound, this.playGenericSound, animDuration);
   }

   @Override
   public String toString() {
      return "SummonData(sound=" + this.getSound() + ", playGenericSound=" + this.isPlayGenericSound() + ", animDuration=" + this.getAnimDuration() + ")";
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof SummonData other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.isPlayGenericSound() != other.isPlayGenericSound()) {
         return false;
      } else if (this.getAnimDuration() != other.getAnimDuration()) {
         return false;
      } else {
         Object this$sound = this.getSound();
         Object other$sound = other.getSound();
         return this$sound == null ? other$sound == null : this$sound.equals(other$sound);
      }
   }

   protected boolean canEqual(Object other) {
      return other instanceof SummonData;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + (this.isPlayGenericSound() ? 79 : 97);
      result = result * 59 + this.getAnimDuration();
      Object $sound = this.getSound();
      return result * 59 + ($sound == null ? 43 : $sound.hashCode());
   }

   public static class Builder {
      private Supplier<SoundEvent> sound;
      private boolean playGenericSound;
      private boolean animDuration$set;
      private int animDuration$value;

      Builder() {
      }

      public SummonData.Builder sound(@NonNull Supplier<SoundEvent> sound) {
         if (sound == null) {
            throw new NullPointerException("sound is marked non-null but is null");
         } else {
            this.sound = sound;
            return this;
         }
      }

      public SummonData.Builder playGenericSound(boolean playGenericSound) {
         this.playGenericSound = playGenericSound;
         return this;
      }

      public SummonData.Builder animDuration(int animDuration) {
         this.animDuration$value = animDuration;
         this.animDuration$set = true;
         return this;
      }

      public SummonData build() {
         int animDuration$value = this.animDuration$value;
         if (!this.animDuration$set) {
            animDuration$value = SummonData.$default$animDuration();
         }

         return new SummonData(this.sound, this.playGenericSound, animDuration$value);
      }

      @Override
      public String toString() {
         return "SummonData.Builder(sound="
            + this.sound
            + ", playGenericSound="
            + this.playGenericSound
            + ", animDuration$value="
            + this.animDuration$value
            + ")";
      }
   }
}
