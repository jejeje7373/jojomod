package net.arna.jcraft.client.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class LockOnParticle extends TextureSheetParticle {
   private final SpriteSet spriteProvider;
   private final Entity parent;

   LockOnParticle(ClientLevel level, double x, double y, double z, SpriteSet spriteProvider, LockOnParticle.Options options) {
      super(level, x, y, z, 0.0, 0.0, 0.0);
      this.spriteProvider = spriteProvider;
      this.parent = level.getEntity(options.entityId());
      this.alpha = 1.0F;
      this.quadSize = 1.0F;
      this.lifetime = 9;
      this.gravity = 0.0F;
      this.xd = 0.0;
      this.yd = 0.0;
      this.zd = 0.0;
      this.followParent();
      this.xo = this.x;
      this.yo = this.y;
      this.zo = this.z;
      this.setSpriteFromAge(spriteProvider);
   }

   private void followParent() {
      if (this.parent != null) {
         this.xo = this.x;
         this.yo = this.y;
         this.zo = this.z;
         this.setPos(this.parent.getX(), this.parent.getY(), this.parent.getZ());
      }
   }

   public void tick() {
      if (this.parent != null && !this.parent.isRemoved()) {
         if (this.age++ >= this.lifetime) {
            this.remove();
         } else {
            this.followParent();
            this.setSpriteFromAge(this.spriteProvider);
         }
      } else {
         this.remove();
      }
   }

   protected int getLightColor(float tint) {
      return 255;
   }

   @NotNull
   public ParticleRenderType getRenderType() {
      return JParticleTextureSheet.OVERLAP_SHEET;
   }

   public static class Factory implements ParticleProvider<LockOnParticle.Options> {
      private final SpriteSet spriteProvider;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      @Nullable
      public Particle createParticle(
         @NotNull LockOnParticle.Options options, @NotNull ClientLevel world, double x, double y, double z, double vx, double vy, double vz
      ) {
         return new LockOnParticle(world, x, y, z, this.spriteProvider, options);
      }
   }

   public static record Options(int entityId) implements ParticleOptions {
      public static Codec<LockOnParticle.Options> CODEC = RecordCodecBuilder.create(
         instance -> instance.group(ExtraCodecs.POSITIVE_INT.fieldOf("entity_id").forGetter(LockOnParticle.Options::entityId))
               .apply(instance, LockOnParticle.Options::new)
      );

      @NotNull
      public ParticleType<?> getType() {
         return LockOnParticle.Type.INSTANCE;
      }

      public void writeToNetwork(@NotNull FriendlyByteBuf buf) {
         buf.writeVarInt(this.entityId);
      }

      @NotNull
      public String writeToString() {
         return BuiltInRegistries.PARTICLE_TYPE.getKey(this.getType()) + " " + this.entityId;
      }

      public static class Deserializer implements net.minecraft.core.particles.ParticleOptions.Deserializer<LockOnParticle.Options> {
         public static final LockOnParticle.Options.Deserializer INSTANCE = new LockOnParticle.Options.Deserializer();

         private Deserializer() {
         }

         @NotNull
         public LockOnParticle.Options fromCommand(@NotNull ParticleType<LockOnParticle.Options> particleType, @NotNull StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            int entityId = reader.readInt();
            return new LockOnParticle.Options(entityId);
         }

         @NotNull
         public LockOnParticle.Options fromNetwork(@NotNull ParticleType<LockOnParticle.Options> particleType, @NotNull FriendlyByteBuf buffer) {
            int entityId = buffer.readVarInt();
            return new LockOnParticle.Options(entityId);
         }
      }
   }

   public static class Type extends ParticleType<LockOnParticle.Options> {
      public static LockOnParticle.Type INSTANCE = new LockOnParticle.Type();

      private Type() {
         super(true, LockOnParticle.Options.Deserializer.INSTANCE);
      }

      @NotNull
      public Codec<LockOnParticle.Options> codec() {
         return LockOnParticle.Options.CODEC;
      }
   }
}
