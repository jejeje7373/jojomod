package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

public final class CeremonyPortraits {
   private static final int STRIDE = 9;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Normal", GpuFormat.RGB32_FLOAT)
      .addAttribute("Uv", GpuFormat.RG32_FLOAT)
      .addAttribute("Limb", GpuFormat.R32_FLOAT)
      .addAttribute("Band", GpuFormat.R32_FLOAT)
      .build();
   private static final RenderPipeline PIPELINE = pipeline("ceremony_portrait", 7, false);
   private static final RenderPipeline SILHOUETTE_DEPTH = pipeline("encounter_silhouette_depth", 0, false);
   private static final RenderPipeline GHOST_MASK = pipeline("encounter_ghost_mask", 15, true);
   private static final Map<PlayerModel, CeremonyPortraits.Skin> MODELS = new IdentityHashMap<>();
   private static final Map<PlayerModel, CeremonyPortraits.Skin> CROWD_MODELS = new IdentityHashMap<>();
   private static DynamicUniformStorage<CeremonyPortraits.Draw> uniforms;
   private final Matrix4f clip;
   private final List<CeremonyPortraits.Draw> draws = new ArrayList<>();
   private final Vector4f source = new Vector4f();
   private final Vector4f tint = new Vector4f();
   private static final Vector4f TRANSPARENT = new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
   private static final Matrix4f IDENTITY = new Matrix4f();
   private static final Vector4f[] RIGID = new Vector4f[]{new Vector4f(0.0F, 0.0F, 0.0F, -1.0F), new Vector4f(), new Vector4f(), new Vector4f()};
   private static final Vector4f[] CROWD = new Vector4f[]{new Vector4f(0.0F, 0.0F, 0.0F, -2.0F), new Vector4f(), new Vector4f(), new Vector4f()};

   private static RenderPipeline pipeline(String name, int colorMask, boolean mask) {
      return RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/" + name))
         .withVertexShader(BlockClover.id("core/ceremony_portrait"))
         .withFragmentShader(BlockClover.id(mask ? "core/encounter_ghost_mask" : "core/ceremony_portrait"))
         .withBindGroupLayout(BindGroupLayout.builder().withUniform("CeremonyPortrait", UniformType.UNIFORM_BUFFER).withSampler("Portrait").build())
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withColorTargetState(new ColorTargetState(mask ? Optional.empty() : Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, colorMask))
         .withDepthStencilState(DepthStencilState.DEFAULT)
         .withCull(true)
         .build();
   }

   static void register(RegisterRenderPipelinesEvent e) {
      e.registerPipeline(PIPELINE);
      e.registerPipeline(SILHOUETTE_DEPTH);
      e.registerPipeline(GHOST_MASK);
   }

   CeremonyPortraits(AfterLevel e) {
      this.clip = new Matrix4f(e.getLevelRenderState().cameraRenderState.projectionMatrix).mul(e.getModelViewMatrix());
   }

   public CeremonyPortraits(Matrix4f clip) {
      this.clip = clip;
   }

   void light(Vec3 pos, int leaf, float power) {
      this.source.set((float)pos.x, (float)pos.y, (float)pos.z, power);
      if (leaf == 5) {
         this.tint.set(0.53F, -0.2F, -0.14F, 0.0F);
      } else {
         this.tint.set(0.19F, 0.09F, -0.085F, 0.0F);
      }
   }

   void fade(float amount) {
      this.tint.w = amount;
   }

   public void silhouette(Vector3f color, float opacity, float shade) {
      this.source.set(0.0F, 0.0F, 0.0F, -1.0F);
      this.tint.set(color, opacity);
      this.source.x = shade;
   }

   public void ghostMask(int tag, float shade, float feetFade, float low, float levels, float gamma) {
      this.source.set(shade, 1.0F / feetFade, low, -2.0F);
      this.tint.set((-tag & 0xFF) / 255.0F, (tag >>> 8) / 255.0F, levels, gamma);
   }

   public static void warm(PlayerModel model, Identifier texture, boolean overhead) {
      MODELS.computeIfAbsent(model, CeremonyPortraits::bake);
   }

   public static void warmCrowd(PlayerModel model, Identifier texture, boolean overhead) {
      CROWD_MODELS.computeIfAbsent(model, m -> bake(m, true));
   }

   public void add(PlayerModel model, Identifier atlas, boolean overhead, Matrix4f local, float[] rotation, Vector3f level) {
      CeremonyPortraits.Skin skin = MODELS.computeIfAbsent(model, CeremonyPortraits::bake);
      if (skin.count != 0) {
         Matrix4f[] pose = new Matrix4f[6];

         for (int i = 0; i < pose.length; i++) {
            Vector3f p = skin.pivot[i];
            pose[i] = new Matrix4f().translation(p).rotateZYX(rotation[3 * i + 2], rotation[3 * i + 1], rotation[3 * i]).translate(-p.x, -p.y, -p.z);
         }

         GpuTextureView texture = Minecraft.getInstance().getTextureManager().getTexture(atlas).getTextureView();
         this.draws
            .add(new CeremonyPortraits.Draw(skin, texture, this.clip, local, pose, RIGID, new Vector4f(level, overhead ? 1.0F : 0.0F), this.source, this.tint));
      }
   }

   public void addArticulated(PlayerModel model, Identifier atlas, boolean overhead, Matrix4f local, Matrix4f[] palette, Vector3f level) {
      CeremonyPortraits.Skin skin = MODELS.computeIfAbsent(model, CeremonyPortraits::bake);
      if (skin.count != 0) {
         Vector4f[] bends = new Vector4f[4];
         Quaternionf parent = new Quaternionf();
         Quaternionf child = new Quaternionf();

         for (int side = 0; side < 4; side++) {
            int proximal = 3 + 2 * side;
            palette[proximal].getNormalizedRotation(parent);
            palette[proximal + 1].getNormalizedRotation(child);
            parent.difference(child).normalize();
            if (parent.w < 0.0F) {
               parent.set(-parent.x, -parent.y, -parent.z, -parent.w);
            }

            float sin = (float)Math.sqrt(parent.x * parent.x + parent.y * parent.y + parent.z * parent.z);
            bends[side] = sin < 1.0E-7F
               ? new Vector4f(1.0F, 0.0F, 0.0F, 0.0F)
               : new Vector4f(parent.x / sin, parent.y / sin, parent.z / sin, 2.0F * (float)Math.atan2(sin, parent.w));
         }

         this.queue(skin, atlas, overhead, local, palette, bends, level);
      }
   }

   public void addCrowd(PlayerModel model, Identifier atlas, boolean overhead, Matrix4f local, Matrix4f[] palette, Vector3f level) {
      CeremonyPortraits.Skin skin = CROWD_MODELS.computeIfAbsent(model, m -> bake(m, true));
      if (skin.count != 0) {
         this.queue(skin, atlas, overhead, local, palette, CROWD, level);
      }
   }

   private void queue(CeremonyPortraits.Skin skin, Identifier atlas, boolean overhead, Matrix4f local, Matrix4f[] palette, Vector4f[] bends, Vector3f level) {
      GpuTextureView texture = Minecraft.getInstance().getTextureManager().getTexture(atlas).getTextureView();
      Vector4f drawTint = this.source.w < 0.0F ? new Vector4f(this.tint) : this.tint;
      this.draws
         .add(new CeremonyPortraits.Draw(skin, texture, this.clip, local, palette, bends, new Vector4f(level, overhead ? 1.0F : 0.0F), this.source, drawTint));
   }

   private static CeremonyPortraits.Skin bake(PlayerModel model) {
      return bake(model, false);
   }

   private static CeremonyPortraits.Skin bake(PlayerModel model, boolean crowd) {
      model.resetPose();
      ModelPart[] limbs = new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
      CeremonyPortraits.Vertices writer = new CeremonyPortraits.Vertices();
      PoseStack stack = new PoseStack();
      Vector3f[] pivot = new Vector3f[limbs.length];

      for (int i = 0; i < limbs.length; i++) {
         ModelPart limb = limbs[i];
         PartPose p = limb.getInitialPose();
         pivot[i] = new Vector3f(p.x(), p.y(), p.z()).mul(0.0625F);
         writer.bone = i;
         boolean visible = limb.visible;
         limb.visible = true;
         limb.render(stack, writer, 0, 0, -1);
         limb.visible = visible;
      }

      if (writer.size == 0) {
         return new CeremonyPortraits.Skin(null, 0, pivot);
      } else {
         float[] triangles = CeremonyPortraitSurface.cut(writer.rows, writer.size, crowd);
         ByteBuffer buffer = MemoryUtil.memAlloc(triangles.length * 4).order(ByteOrder.nativeOrder());

         CeremonyPortraits.Skin var15;
         try {
            buffer.asFloatBuffer().put(triangles);
            var15 = new CeremonyPortraits.Skin(RenderSystem.getDevice().createBuffer(() -> "Ceremony portrait rig", 32, buffer), triangles.length / 10, pivot);
         } finally {
            MemoryUtil.memFree(buffer);
         }

         return var15;
      }
   }

   public void draw() {
      this.draw(Minecraft.getInstance().gameRenderer.mainRenderTarget(), false);
   }

   public void drawGhostMask(RenderTarget target) {
      this.draw(target, true);
   }

   private void draw(RenderTarget target, boolean mask) {
      if (!this.draws.isEmpty()) {
         if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
            if (uniforms == null) {
               uniforms = new DynamicUniformStorage("Tower congregation", 1264, 64);
            }

            GpuBufferSlice[] slices = uniforms.writeUniforms(this.draws.toArray(CeremonyPortraits.Draw[]::new));
            GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

            try {
               RenderPass pass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(
                     () -> "Hage ceremony portraits",
                     target.getColorTextureView(),
                     mask ? Optional.of(TRANSPARENT) : Optional.empty(),
                     target.getDepthTextureView(),
                     mask ? OptionalDouble.of(0.0) : OptionalDouble.empty()
                  );

               try {
                  for (int phase = !mask && this.source.w < 0.0F ? 0 : 1; phase < 2; phase++) {
                     pass.setPipeline(mask ? GHOST_MASK : (phase == 0 ? SILHOUETTE_DEPTH : PIPELINE));

                     for (int i = 0; i < this.draws.size(); i++) {
                        CeremonyPortraits.Draw d = this.draws.get(i);
                        pass.setVertexBuffer(0, d.skin.buffer.slice());
                        pass.setUniform("CeremonyPortrait", slices[i]);
                        pass.bindTexture("Portrait", d.texture, sampler);
                        pass.draw(d.skin.count, 1, 0, 0);
                     }
                  }
               } catch (Throwable var14) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var13) {
                        var14.addSuppressed(var13);
                     }
                  }

                  throw var14;
               }

               if (pass != null) {
                  pass.close();
               }
            } finally {
               uniforms.endFrame();
            }
         }
      }
   }

   static void close() {
      if (uniforms != null) {
         uniforms.close();
      }

      uniforms = null;

      for (CeremonyPortraits.Skin s : MODELS.values()) {
         if (s.buffer != null) {
            s.buffer.close();
         }
      }

      MODELS.clear();

      for (CeremonyPortraits.Skin sx : CROWD_MODELS.values()) {
         if (sx.buffer != null) {
            sx.buffer.close();
         }
      }

      CROWD_MODELS.clear();
   }

   private record Draw(
      CeremonyPortraits.Skin skin,
      GpuTextureView texture,
      Matrix4f clip,
      Matrix4f local,
      Matrix4f[] pose,
      Vector4f[] bends,
      Vector4f level,
      Vector4f source,
      Vector4f tint
   ) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder u = Std140Builder.intoBuffer(bytes).putMat4f(this.clip).putMat4f(this.local);

         for (int i = 0; i < 16; i++) {
            u.putMat4f(i < this.pose.length ? this.pose[i] : CeremonyPortraits.IDENTITY);
         }

         for (Vector4f bend : this.bends) {
            u.putVec4(bend);
         }

         u.putVec4(this.level).putVec4(this.source).putVec4(this.tint);
      }
   }

   private record Skin(GpuBuffer buffer, int count, Vector3f[] pivot) {
   }

   private static final class Vertices implements VertexConsumer {
      float[] rows = new float[4608];
      int size;
      int bone;

      public VertexConsumer addVertex(float x, float y, float z) {
         int i = this.size++ * 9;
         if (i == this.rows.length) {
            this.rows = Arrays.copyOf(this.rows, this.rows.length * 2);
         }

         this.rows[i] = x;
         this.rows[i + 1] = y;
         this.rows[i + 2] = z;
         this.rows[i + 8] = this.bone;
         return this;
      }

      public VertexConsumer setNormal(float x, float y, float z) {
         int i = (this.size - 1) * 9 + 3;
         this.rows[i] = x;
         this.rows[i + 1] = y;
         this.rows[i + 2] = z;
         return this;
      }

      public VertexConsumer setUv(float u, float v) {
         int i = (this.size - 1) * 9 + 6;
         this.rows[i] = u;
         this.rows[i + 1] = v;
         return this;
      }

      public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
         this.addVertex(x, y, z).setNormal(nx, ny, nz).setUv(u, v);
      }

      public VertexConsumer setColor(int c) {
         return this;
      }

      public VertexConsumer setColor(int r, int g, int b, int a) {
         return this;
      }

      public VertexConsumer setUv1(int u, int v) {
         return this;
      }

      public VertexConsumer setUv2(int u, int v) {
         return this;
      }

      public VertexConsumer setLineWidth(float w) {
         return this;
      }
   }
}
