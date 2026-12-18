package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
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
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

final class KikkaCaptains {
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/kikka_captains"))
      .withVertexShader(BlockClover.id("core/kikka_cast"))
      .withFragmentShader(BlockClover.id("core/kikka_cast"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("KikkaCaptain", UniformType.UNIFORM_BUFFER).withSampler("Wardrobe").build())
      .withVertexBinding(0, VertexFormat.builder(0).addAttribute("Uv", GpuFormat.RG32_FLOAT).addAttribute("Joint", GpuFormat.R32_FLOAT).build())
      .withVertexBinding(1, VertexFormat.builder(0).addAttribute("FirstPose", GpuFormat.RGBA16_SINT).build())
      .withVertexBinding(2, VertexFormat.builder(0).addAttribute("NextPose", GpuFormat.RGBA16_SINT).build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withCull(true)
      .build();
   private static final List<KikkaCaptains.Wardrobe> outfits = new ArrayList<>();
   private static final Map<String, KikkaCaptains.Wardrobe> cueOutfits = new HashMap<>();
   private static final Set<String> drawnCues = new HashSet<>();
   private static DynamicUniformStorage<KikkaCaptains.Palette> uniforms;

   private KikkaCaptains() {
   }

   static void register(RegisterRenderPipelinesEvent e) {
      e.registerPipeline(PIPELINE);
   }

   private static GpuBuffer upload(String id, ByteBuffer heap, int usage) {
      ByteBuffer direct = MemoryUtil.memAlloc(heap.remaining());

      GpuBuffer var4;
      try {
         direct.put(heap).flip();
         var4 = RenderSystem.getDevice().createBuffer(() -> "Kikka " + id, usage, direct);
      } finally {
         MemoryUtil.memFree(direct);
      }

      return var4;
   }

   static void upload(KikkaCastData.Rig rig) {
      KikkaCastData.Captain c = rig.captain();
      Identifier tex = BlockClover.id("textures/exam/cast/" + c.id() + ".png");
      Minecraft.getInstance().getTextureManager().getTexture(tex).getTextureView();
      GpuBuffer uv = upload(c.id() + " wardrobe", rig.uv(), 32);
      GpuBuffer indices = null;

      try {
         indices = upload(c.id() + " triangles", rig.indices(), 64);
         GpuBuffer shapes = upload(c.id() + " poses", rig.shapes(), 32);
         KikkaCaptains.Wardrobe wardrobe = new KikkaCaptains.Wardrobe(c, tex, rig.joints(), uv, indices, shapes);
         outfits.add(wardrobe);
         if (c.clip() != null) {
            cueOutfits.put(c.performer(), wardrobe);
         }
      } catch (RuntimeException var7) {
         uv.close();
         if (indices != null) {
            indices.close();
         }

         Minecraft.getInstance().getTextureManager().release(tex);
         throw var7;
      }
   }

   private static KikkaCaptains.Actor actor(KikkaCaptains.Wardrobe w, Matrix4f clip, float tick, Vec3 eye) {
      KikkaCastData.Captain c = w.captain;
      int first = (int)tick;
      int next = Math.min(c.finalTick(), first + 1);
      float fraction = tick - first;
      int length = c.joints() * 12;
      Matrix4f[] matrices = new Matrix4f[16];
      Arrays.fill(matrices, new Matrix4f());

      for (int i = 0; i < c.joints(); i++) {
         int k = first * length + 12 * i;
         int n = next * length + 12 * i;
         float[] m = new float[16];
         m[15] = 1.0F;

         for (int j = 0; j < 12; j++) {
            m[j / 3 * 4 + j % 3] = w.joints[k + j] + fraction * (w.joints[n + j] - w.joints[k + j]);
         }

         matrices[i + 1] = new Matrix4f().set(m);
      }

      int[] keys = c.clothTicks();
      int frame = 0;
      float blend = 0.0F;
      if (keys.length > 1) {
         int found = Arrays.binarySearch(keys, first);
         frame = Math.min(found >= 0 ? found : -found - 2, keys.length - 2);
         blend = (tick - keys[frame]) / (keys[frame + 1] - keys[frame]);
      }

      double[] p = c.origin();
      Vector4f offset = new Vector4f((float)(p[0] - eye.x), (float)(p[1] - eye.y), (float)(p[2] - eye.z), blend);
      return new KikkaCaptains.Actor(
         w, new KikkaCaptains.Palette(clip, matrices, offset, new Vector4f(1.045F, 1.015F, 0.97F, c.overhead() ? 1.0F : 0.0F)), frame
      );
   }

   static int draw(double seconds, Matrix4f clip, Vec3 eye, FrustumIntersection frustum) {
      ArrayList<KikkaCaptains.Actor> visible = new ArrayList<>();
      drawnCues.clear();

      for (KikkaCaptains.Wardrobe w : outfits) {
         KikkaCaptains.Wardrobe cue = cueOutfits.get(w.captain.performer());
         boolean playing = cue != null && seconds > cue.captain.start() && seconds < cue.captain.end();
         if (playing == (w == cue)) {
            double[] p = w.captain.origin();
            if (frustum.testSphere((float)(p[0] - eye.x - 0.4), (float)(p[1] - eye.y + 1.15), (float)(p[2] - eye.z), 2.25F)) {
               double tick = (seconds - w.captain.start()) * w.captain.rate();
               visible.add(actor(w, clip, (float)Math.clamp(tick, 0.0, (double)w.captain.finalTick()), eye));
            }
         }
      }

      if (visible.isEmpty()) {
         return 0;
      } else {
         Minecraft mc = Minecraft.getInstance();
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (uniforms == null) {
            uniforms = new DynamicUniformStorage("Kikka captain poses", 1120, 10);
         }

         GpuBufferSlice[] slices = uniforms.writeUniforms(visible.stream().map(KikkaCaptains.Actor::palette).toArray(KikkaCaptains.Palette[]::new));
         GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

         try {
            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Kikka captains", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty());

            try {
               pass.setPipeline(PIPELINE);

               for (int i = 0; i < visible.size(); i++) {
                  KikkaCaptains.Actor actor = visible.get(i);
                  KikkaCaptains.Wardrobe wx = actor.outfit;
                  pass.setUniform("KikkaCaptain", slices[i]);
                  pass.bindTexture("Wardrobe", mc.getTextureManager().getTexture(wx.texture).getTextureView(), sampler);
                  pass.setIndexBuffer(wx.indices, IndexType.SHORT);
                  drawParts(pass, wx, actor.clothFrame);
                  if (wx.captain.clip() != null) {
                     drawnCues.add(wx.captain.clip());
                  }
               }
            } catch (Throwable var19) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var18) {
                     var19.addSuppressed(var18);
                  }
               }

               throw var19;
            }

            if (pass != null) {
               pass.close();
            }
         } finally {
            uniforms.endFrame();
         }

         return visible.size();
      }
   }

   static boolean lastCue(String clip) {
      return drawnCues.contains(clip);
   }

   private static void drawParts(RenderPass pass, KikkaCaptains.Wardrobe w, int frame) {
      KikkaCastData.Captain c = w.captain;
      int rigid = c.rigid();
      int cloth = c.vertices() - rigid;
      if (rigid > 0) {
         pass.setVertexBuffer(0, w.uv.slice(0L, rigid * 12));
         GpuBufferSlice rest = w.shapes.slice(0L, rigid * 8);
         pass.setVertexBuffer(1, rest);
         pass.setVertexBuffer(2, rest);
         pass.drawIndexed(c.rigidIndices(), 1, 0, 0, 0);
      }

      if (cloth > 0) {
         int stride = cloth * 8;
         int offset = rigid * 8 + frame * stride;
         pass.setVertexBuffer(0, w.uv.slice(rigid * 12, cloth * 12));
         pass.setVertexBuffer(1, w.shapes.slice(offset, stride));
         pass.setVertexBuffer(2, w.shapes.slice(offset + stride, stride));
         pass.drawIndexed(c.indices() - c.rigidIndices(), 1, c.rigidIndices(), -rigid, 0);
      }
   }

   static void close() {
      for (KikkaCaptains.Wardrobe w : outfits) {
         w.uv.close();
         w.indices.close();
         w.shapes.close();
         Minecraft.getInstance().getTextureManager().release(w.texture);
      }

      outfits.clear();
      cueOutfits.clear();
      drawnCues.clear();
      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }

   private record Actor(KikkaCaptains.Wardrobe outfit, KikkaCaptains.Palette palette, int clothFrame) {
   }

   private record Palette(Matrix4f clip, Matrix4f[] joints, Vector4f anchor, Vector4f light) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder builder = Std140Builder.intoBuffer(bytes).putMat4f(this.clip);

         for (Matrix4f joint : this.joints) {
            builder.putMat4f(joint);
         }

         builder.putVec4(this.anchor).putVec4(this.light);
      }
   }

   private record Wardrobe(KikkaCastData.Captain captain, Identifier texture, float[] joints, GpuBuffer uv, GpuBuffer indices, GpuBuffer shapes) {
   }
}
