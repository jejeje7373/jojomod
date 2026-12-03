package net.arna.jcraft.client.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BreathParticle extends RisingParticle {
   public BreathParticle(
      ClientLevel clientLevel, double x, double y, double z, double vx, double vy, double vz, SpriteSet spriteSet, BreathParticle.Options options
   ) {
      super(clientLevel, x, y, z, vx, vy, vz);
      this.quadSize = options.scale();
      this.pickSprite(spriteSet);
   }

   protected int getLightColor(float tint) {
      return 255;
   }

   @NotNull
   public ParticleRenderType getRenderType() {
      return JParticleTextureSheet.OVERLAP_SHEET;
   }

   public static class Factory implements ParticleProvider<BreathParticle.Options> {
      private final SpriteSet spriteSet;

      public Factory(SpriteSet spriteSet) {
         this.spriteSet = spriteSet;
      }

      @Nullable
      public Particle createParticle(
         @NotNull BreathParticle.Options options,
         @NotNull ClientLevel world,
         double x,
         double y,
         double z,
         double velocityX,
         double velocityY,
         double velocityZ
      ) {
         return new BreathParticle(world, x, y, z, velocityX, velocityY, velocityZ, this.spriteSet, options);
      }
   }

   public static record Options(float scale) implements ParticleOptions {
      public static Codec<BreathParticle.Options> CODEC = RecordCodecBuilder.create(
         instance -> instance.group(Codec.FLOAT.fieldOf("scale").forGetter(BreathParticle.Options::scale)).apply(instance, BreathParticle.Options::new)
      );

      @NotNull
      public ParticleType<?> getType() {
         return BreathParticle.Type.INSTANCE;
      }

      public void writeToNetwork(@NotNull FriendlyByteBuf buf) {
         buf.writeFloat(this.scale);
      }

      @NotNull
      public String writeToString() {
         return BuiltInRegistries.PARTICLE_TYPE.getKey(this.getType()) + " " + this.scale;
      }

      public static class Deserializer implements net.minecraft.core.particles.ParticleOptions.Deserializer<BreathParticle.Options> {
         public static final BreathParticle.Options.Deserializer INSTANCE = new BreathParticle.Options.Deserializer();

         private Deserializer() {
         }

         @NotNull
         public BreathParticle.Options fromCommand(@NotNull ParticleType<BreathParticle.Options> particleType, @NotNull StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            float scale = reader.readFloat();
            return new BreathParticle.Options(scale);
         }

         @NotNull
         public BreathParticle.Options fromNetwork(@NotNull ParticleType<BreathParticle.Options> particleType, @NotNull FriendlyByteBuf buffer) {
            float scale = buffer.readFloat();
            return new BreathParticle.Options(scale);
         }
      }
   }

   public static class Type extends ParticleType<BreathParticle.Options> {
      public static BreathParticle.Type INSTANCE = new BreathParticle.Type();

      private Type() {
         super(true, BreathParticle.Options.Deserializer.INSTANCE);
      }

      @NotNull
      public Codec<BreathParticle.Options> codec() {
         return BreathParticle.Options.CODEC;
      }
   }
}
