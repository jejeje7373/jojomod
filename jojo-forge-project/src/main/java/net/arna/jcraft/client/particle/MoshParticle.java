package net.arna.jcraft.client.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.arna.jcraft.common.util.JUtils;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public class MoshParticle extends TextureSheetParticle {
   private static final int VARIANTS = 5;
   private static final int FRAMES = 4;
   private static final int TOTAL_SPRITES = 20;
   protected final SpriteSet spriteProvider;
   private final Entity parent;
   private final int variant;

   MoshParticle(ClientLevel level, double x, double y, double z, SpriteSet spriteProvider, MoshParticle.Options options) {
      super(level, x, y, z, 0.0, 0.0, 0.0);
      this.spriteProvider = spriteProvider;
      this.parent = level.getEntity(options.entityId());
      this.variant = this.random.nextInt(5);
      this.alpha = 1.0F;
      this.quadSize = 0.25F + this.random.nextFloat() * 0.25F;
      this.lifetime = 10 + this.random.nextInt(8);
      Vector3f color = options.color();
      float brightness = 0.65F + this.random.nextFloat() * 0.35F;
      float maxComp = Math.max(color.x(), Math.max(color.y(), color.z()));
      if (maxComp > 0.01F) {
         float scale = brightness / maxComp;
         this.setColor(color.x() * scale, color.y() * scale, color.z() * scale);
      } else {
         this.setColor(brightness, brightness, brightness);
      }

      this.xd = 0.0;
      this.yd = 0.005;
      this.zd = 0.0;
      this.gravity = 0.0F;
      this.updateSprite();
   }

   private void tryMatchParent() {
      if (this.parent != null) {
         Vec3 deltaPos = JUtils.deltaPos(this.parent);
         this.setParticleSpeed(deltaPos.x, deltaPos.y + 0.005, deltaPos.z);
      }
   }

   public void tick() {
      if (this.parent != null && !this.parent.isRemoved()) {
         this.updateSprite();
         this.tryMatchParent();
         super.tick();
      } else {
         this.remove();
      }
   }

   private void updateSprite() {
      if (this.age != this.lifetime) {
         int offset = this.variant * 4;
         int frame = this.age * 4 / this.lifetime;
         this.setSprite(this.spriteProvider.get(frame + offset, 19));
      }
   }

   @NotNull
   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
   }

   public static class Factory implements ParticleProvider<MoshParticle.Options> {
      private final SpriteSet spriteProvider;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      public Particle createParticle(
         @NotNull MoshParticle.Options options, @NotNull ClientLevel world, double x, double y, double z, double vx, double vy, double vz
      ) {
         MoshParticle out = new MoshParticle(world, x, y, z, this.spriteProvider, options);
         out.tryMatchParent();
         return out;
      }
   }

   public static record Options(int entityId, Vector3f color) implements ParticleOptions {
      public static Codec<MoshParticle.Options> CODEC = RecordCodecBuilder.create(
         instance -> instance.group(
                  ExtraCodecs.POSITIVE_INT.fieldOf("entity_id").forGetter(MoshParticle.Options::entityId),
                  ExtraCodecs.VECTOR3F.fieldOf("color").forGetter(MoshParticle.Options::color)
               )
               .apply(instance, MoshParticle.Options::new)
      );

      @NotNull
      public ParticleType<?> getType() {
         return MoshParticle.Type.INSTANCE;
      }

      public void writeToNetwork(@NotNull FriendlyByteBuf buf) {
         buf.writeFloat((float)this.entityId);
      }

      @NotNull
      public String writeToString() {
         return BuiltInRegistries.PARTICLE_TYPE.getKey(this.getType()) + " " + this.entityId + " " + this.color.x() + " " + this.color.y() + " " + this.color.z();
      }

      public static class Deserializer implements net.minecraft.core.particles.ParticleOptions.Deserializer<MoshParticle.Options> {
         public static final MoshParticle.Options.Deserializer INSTANCE = new MoshParticle.Options.Deserializer();

         private Deserializer() {
         }

         @NotNull
         public MoshParticle.Options fromCommand(@NotNull ParticleType<MoshParticle.Options> particleType, @NotNull StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            int entityId = reader.readInt();
            reader.expect(' ');
            float r = reader.readFloat();
            reader.expect(' ');
            float g = reader.readFloat();
            reader.expect(' ');
            float b = reader.readFloat();
            Vector3f color = new Vector3f(r, g, b);
            return new MoshParticle.Options(entityId, color);
         }

         @NotNull
         public MoshParticle.Options fromNetwork(@NotNull ParticleType<MoshParticle.Options> particleType, @NotNull FriendlyByteBuf buffer) {
            int entityId = buffer.readInt();
            Vector3f color = buffer.readVector3f();
            return new MoshParticle.Options(entityId, color);
         }
      }
   }

   public static class Type extends ParticleType<MoshParticle.Options> {
      public static MoshParticle.Type INSTANCE = new MoshParticle.Type();

      private Type() {
         super(true, MoshParticle.Options.Deserializer.INSTANCE);
      }

      @NotNull
      public Codec<MoshParticle.Options> codec() {
         return MoshParticle.Options.CODEC;
      }
   }
}
