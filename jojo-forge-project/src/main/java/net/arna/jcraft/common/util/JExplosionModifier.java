package net.arna.jcraft.common.util;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.phys.Vec3;

public class JExplosionModifier {
   private final Predicate<Entity> hurtFilter;
   private final Boolean createFire;
   private final BlockInteraction blockInteraction;
   private final SimpleParticleType particle;
   private final Vec3 particleVelocity;
   private final SoundEvent sound;
   private final SoundSource soundCategory;
   private final Function<RandomSource, Float> volumeGetter;
   private final Function<RandomSource, Float> pitchGetter;

   public void write(FriendlyByteBuf buf, RandomSource random) {
      this.write(this.blockInteraction, buf, (b, dt) -> b.writeVarInt(dt.ordinal()));
      this.write(this.particle, buf, (b, p) -> b.writeResourceKey((ResourceKey)BuiltInRegistries.PARTICLE_TYPE.getResourceKey(p).orElseThrow()));
      this.write(this.particleVelocity, buf, (b, v) -> {
         b.writeDouble(v.x);
         b.writeDouble(v.y);
         b.writeDouble(v.z);
      });
      this.write(this.sound, buf, (b, s) -> b.writeResourceKey((ResourceKey)BuiltInRegistries.SOUND_EVENT.getResourceKey(this.sound).orElseThrow()));
      this.write(this.soundCategory, buf, (b, c) -> b.writeVarInt(c.ordinal()));
      this.write(this.volumeGetter, buf, (b, v) -> b.writeFloat(v.apply(random)));
      this.write(this.pitchGetter, buf, (b, p) -> b.writeFloat(p.apply(random)));
   }

   private <T> void write(T t, FriendlyByteBuf buf, BiConsumer<FriendlyByteBuf, T> writer) {
      boolean nonNull = t != null;
      buf.writeBoolean(nonNull);
      if (nonNull) {
         writer.accept(buf, t);
      }
   }

   public static JExplosionModifier read(FriendlyByteBuf buf) {
      JExplosionModifier.Builder builder = builder()
         .blockInteraction(read(buf, b -> BlockInteraction.values()[b.readVarInt()]))
         .particle(read(buf, b -> (SimpleParticleType)BuiltInRegistries.PARTICLE_TYPE.get(b.readResourceKey(Registries.PARTICLE_TYPE))))
         .particleVelocity(read(buf, b -> new Vec3(b.readDouble(), b.readDouble(), b.readDouble())))
         .sound(read(buf, b -> (SoundEvent)BuiltInRegistries.SOUND_EVENT.get(b.readResourceKey(Registries.SOUND_EVENT))))
         .soundCategory(read(buf, b -> SoundSource.values()[b.readVarInt()]));
      if (buf.readBoolean()) {
         builder.volume(buf.readFloat());
      }

      if (buf.readBoolean()) {
         builder.pitch(buf.readFloat());
      }

      return builder.build();
   }

   private static <T> T read(FriendlyByteBuf buf, Function<FriendlyByteBuf, T> reader) {
      boolean nonNull = buf.readBoolean();
      return nonNull ? reader.apply(buf) : null;
   }

   JExplosionModifier(
      Predicate<Entity> hurtFilter,
      Boolean createFire,
      BlockInteraction blockInteraction,
      SimpleParticleType particle,
      Vec3 particleVelocity,
      SoundEvent sound,
      SoundSource soundCategory,
      Function<RandomSource, Float> volumeGetter,
      Function<RandomSource, Float> pitchGetter
   ) {
      this.hurtFilter = hurtFilter;
      this.createFire = createFire;
      this.blockInteraction = blockInteraction;
      this.particle = particle;
      this.particleVelocity = particleVelocity;
      this.sound = sound;
      this.soundCategory = soundCategory;
      this.volumeGetter = volumeGetter;
      this.pitchGetter = pitchGetter;
   }

   public static JExplosionModifier.Builder builder() {
      return new JExplosionModifier.Builder();
   }

   public JExplosionModifier withHurtFilter(Predicate<Entity> hurtFilter) {
      return this.hurtFilter == hurtFilter
         ? this
         : new JExplosionModifier(
            hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withCreateFire(Boolean createFire) {
      return this.createFire == createFire
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withBlockInteraction(BlockInteraction blockInteraction) {
      return this.blockInteraction == blockInteraction
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withParticle(SimpleParticleType particle) {
      return this.particle == particle
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withParticleVelocity(Vec3 particleVelocity) {
      return this.particleVelocity == particleVelocity
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withSound(SoundEvent sound) {
      return this.sound == sound
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withSoundCategory(SoundSource soundCategory) {
      return this.soundCategory == soundCategory
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withVolumeGetter(Function<RandomSource, Float> volumeGetter) {
      return this.volumeGetter == volumeGetter
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            volumeGetter,
            this.pitchGetter
         );
   }

   public JExplosionModifier withPitchGetter(Function<RandomSource, Float> pitchGetter) {
      return this.pitchGetter == pitchGetter
         ? this
         : new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            pitchGetter
         );
   }

   public Predicate<Entity> getHurtFilter() {
      return this.hurtFilter;
   }

   public Boolean getCreateFire() {
      return this.createFire;
   }

   public BlockInteraction getBlockInteraction() {
      return this.blockInteraction;
   }

   public SimpleParticleType getParticle() {
      return this.particle;
   }

   public Vec3 getParticleVelocity() {
      return this.particleVelocity;
   }

   public SoundEvent getSound() {
      return this.sound;
   }

   public SoundSource getSoundCategory() {
      return this.soundCategory;
   }

   public Function<RandomSource, Float> getVolumeGetter() {
      return this.volumeGetter;
   }

   public Function<RandomSource, Float> getPitchGetter() {
      return this.pitchGetter;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof JExplosionModifier other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else {
         Object this$createFire = this.getCreateFire();
         Object other$createFire = other.getCreateFire();
         if (this$createFire == null ? other$createFire == null : this$createFire.equals(other$createFire)) {
            Object this$hurtFilter = this.getHurtFilter();
            Object other$hurtFilter = other.getHurtFilter();
            if (this$hurtFilter == null ? other$hurtFilter == null : this$hurtFilter.equals(other$hurtFilter)) {
               Object this$blockInteraction = this.getBlockInteraction();
               Object other$blockInteraction = other.getBlockInteraction();
               if (this$blockInteraction == null ? other$blockInteraction == null : this$blockInteraction.equals(other$blockInteraction)) {
                  Object this$particle = this.getParticle();
                  Object other$particle = other.getParticle();
                  if (this$particle == null ? other$particle == null : this$particle.equals(other$particle)) {
                     Object this$particleVelocity = this.getParticleVelocity();
                     Object other$particleVelocity = other.getParticleVelocity();
                     if (this$particleVelocity == null ? other$particleVelocity == null : this$particleVelocity.equals(other$particleVelocity)) {
                        Object this$sound = this.getSound();
                        Object other$sound = other.getSound();
                        if (this$sound == null ? other$sound == null : this$sound.equals(other$sound)) {
                           Object this$soundCategory = this.getSoundCategory();
                           Object other$soundCategory = other.getSoundCategory();
                           if (this$soundCategory == null ? other$soundCategory == null : this$soundCategory.equals(other$soundCategory)) {
                              Object this$volumeGetter = this.getVolumeGetter();
                              Object other$volumeGetter = other.getVolumeGetter();
                              if (this$volumeGetter == null ? other$volumeGetter == null : this$volumeGetter.equals(other$volumeGetter)) {
                                 Object this$pitchGetter = this.getPitchGetter();
                                 Object other$pitchGetter = other.getPitchGetter();
                                 return this$pitchGetter == null ? other$pitchGetter == null : this$pitchGetter.equals(other$pitchGetter);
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
      return other instanceof JExplosionModifier;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      Object $createFire = this.getCreateFire();
      result = result * 59 + ($createFire == null ? 43 : $createFire.hashCode());
      Object $hurtFilter = this.getHurtFilter();
      result = result * 59 + ($hurtFilter == null ? 43 : $hurtFilter.hashCode());
      Object $blockInteraction = this.getBlockInteraction();
      result = result * 59 + ($blockInteraction == null ? 43 : $blockInteraction.hashCode());
      Object $particle = this.getParticle();
      result = result * 59 + ($particle == null ? 43 : $particle.hashCode());
      Object $particleVelocity = this.getParticleVelocity();
      result = result * 59 + ($particleVelocity == null ? 43 : $particleVelocity.hashCode());
      Object $sound = this.getSound();
      result = result * 59 + ($sound == null ? 43 : $sound.hashCode());
      Object $soundCategory = this.getSoundCategory();
      result = result * 59 + ($soundCategory == null ? 43 : $soundCategory.hashCode());
      Object $volumeGetter = this.getVolumeGetter();
      result = result * 59 + ($volumeGetter == null ? 43 : $volumeGetter.hashCode());
      Object $pitchGetter = this.getPitchGetter();
      return result * 59 + ($pitchGetter == null ? 43 : $pitchGetter.hashCode());
   }

   @Override
   public String toString() {
      return "JExplosionModifier(hurtFilter="
         + this.getHurtFilter()
         + ", createFire="
         + this.getCreateFire()
         + ", blockInteraction="
         + this.getBlockInteraction()
         + ", particle="
         + this.getParticle()
         + ", particleVelocity="
         + this.getParticleVelocity()
         + ", sound="
         + this.getSound()
         + ", soundCategory="
         + this.getSoundCategory()
         + ", volumeGetter="
         + this.getVolumeGetter()
         + ", pitchGetter="
         + this.getPitchGetter()
         + ")";
   }

   public static class Builder {
      private Predicate<Entity> hurtFilter;
      private Boolean createFire;
      private BlockInteraction blockInteraction;
      private SimpleParticleType particle;
      private Vec3 particleVelocity;
      private SoundEvent sound;
      private SoundSource soundCategory;
      private Function<RandomSource, Float> volumeGetter;
      private Function<RandomSource, Float> pitchGetter;

      public JExplosionModifier.Builder noDamage() {
         return this.hurtFilter(e -> false);
      }

      public JExplosionModifier.Builder volume(float volume) {
         return this.volumeGetter(random -> volume);
      }

      public JExplosionModifier.Builder pitch(float pitch) {
         return this.pitchGetter(random -> pitch);
      }

      Builder() {
      }

      public JExplosionModifier.Builder hurtFilter(Predicate<Entity> hurtFilter) {
         this.hurtFilter = hurtFilter;
         return this;
      }

      public JExplosionModifier.Builder createFire(Boolean createFire) {
         this.createFire = createFire;
         return this;
      }

      public JExplosionModifier.Builder blockInteraction(BlockInteraction blockInteraction) {
         this.blockInteraction = blockInteraction;
         return this;
      }

      public JExplosionModifier.Builder particle(SimpleParticleType particle) {
         this.particle = particle;
         return this;
      }

      public JExplosionModifier.Builder particleVelocity(Vec3 particleVelocity) {
         this.particleVelocity = particleVelocity;
         return this;
      }

      public JExplosionModifier.Builder sound(SoundEvent sound) {
         this.sound = sound;
         return this;
      }

      public JExplosionModifier.Builder soundCategory(SoundSource soundCategory) {
         this.soundCategory = soundCategory;
         return this;
      }

      public JExplosionModifier.Builder volumeGetter(Function<RandomSource, Float> volumeGetter) {
         this.volumeGetter = volumeGetter;
         return this;
      }

      public JExplosionModifier.Builder pitchGetter(Function<RandomSource, Float> pitchGetter) {
         this.pitchGetter = pitchGetter;
         return this;
      }

      public JExplosionModifier build() {
         return new JExplosionModifier(
            this.hurtFilter,
            this.createFire,
            this.blockInteraction,
            this.particle,
            this.particleVelocity,
            this.sound,
            this.soundCategory,
            this.volumeGetter,
            this.pitchGetter
         );
      }

      @Override
      public String toString() {
         return "JExplosionModifier.Builder(hurtFilter="
            + this.hurtFilter
            + ", createFire="
            + this.createFire
            + ", blockInteraction="
            + this.blockInteraction
            + ", particle="
            + this.particle
            + ", particleVelocity="
            + this.particleVelocity
            + ", sound="
            + this.sound
            + ", soundCategory="
            + this.soundCategory
            + ", volumeGetter="
            + this.volumeGetter
            + ", pitchGetter="
            + this.pitchGetter
            + ")";
      }
   }
}
