package com.blockclover.client.encounter;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;

final class ManaSealRenderer {
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static final ArrayList<ClientFightGroups.GateView> VIEWS = new ArrayList<>();
   private static final ManaSealStyle.Edge EDGE = ManaSealStyle.loadEdge();
   private static final float[] EDGE_COLOR = ManaSealStyle.rgb(EDGE.color());
   private static final int VERTICES = 9810;
   private static final ColorTargetState BLENDED = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7);
   private static final RenderPipeline FOG = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/fog_gate"))
      .withVertexShader(BlockClover.id("core/fog_gate"))
      .withFragmentShader(BlockClover.id("core/fog_gate"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("Fog", UniformType.UNIFORM_BUFFER).build())
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withColorTargetState(BLENDED)
      .withCull(false)
      .build();
   private static final RenderPipeline SCREEN = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/mana_seal_screen"))
      .withVertexShader(BlockClover.id("core/mana_seal_screen"))
      .withFragmentShader(BlockClover.id("core/mana_seal_screen"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("Seal", UniformType.UNIFORM_BUFFER).withSampler("SealDepth").build())
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withColorTargetState(BLENDED)
      .withCull(false)
      .build();
   private static DynamicUniformStorage<ManaSealRenderer.Frame> uniforms;

   private ManaSealRenderer() {
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(FOG);
      event.registerPipeline(SCREEN);
   }

   static List<ClientFightGroups.GateView> views() {
      return List.copyOf(VIEWS);
   }

   static void render(Matrix4f clip, Vec3 camera, Predicate<AABB> inView, double tick, List<ClientArenaBoundary> boundaries, Runnable drawGhosts) {
      Minecraft mc = Minecraft.getInstance();
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      if (AUDIT) {
         VIEWS.clear();
      }

      if (target.getColorTextureView() != null && target.getDepthTextureView() != null) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 feet = mc.player == null ? camera : mc.player.getPosition(partial);
         ArrayList<FogGateState> gates = new ArrayList<>();
         ArrayList<ManaSealRenderer.Frame> frames = new ArrayList<>();

         for (ClientArenaBoundary boundary : boundaries) {
            if (boundary.radius > 0.0F) {
               addEdge(frames, boundary, clip, camera, feet, tick);
            }

            for (FogGateState gate : boundary.gates()) {
               float opacity = gate.opacity(tick);
               boolean visible = opacity > 0.0F && inView.test(gate.bounds());
               if (visible) {
                  gates.add(gate);
               }

               if (AUDIT) {
                  VIEWS.add(
                     new ClientFightGroups.GateView(gate.shape().feet(), boundary.following(gate), visible, opacity, gate.age(tick), gate.shape().height())
                  );
               }
            }
         }

         int arcs = frames.size();
         gates.sort(Comparator.comparingDouble(g -> -g.shape().feet().distanceToSqr(camera)));

         for (FogGateState gate : gates) {
            FogGateState.Shape shape = gate.shape();
            Vec3 c = camera.subtract(shape.feet());
            Matrix4f local = new Matrix4f(clip).translate((float)(-c.x), (float)(-c.y), (float)(-c.z)).rotateY(shape.yaw());
            frames.add(
               new ManaSealRenderer.Frame(
                  local,
                  (float)shape.side(camera),
                  (float)c.y,
                  (float)shape.plane(camera),
                  (float)(tick % 240000.0 / 20.0),
                  shape.width(),
                  shape.height(),
                  shape.leftWing(),
                  shape.rightWing(),
                  gate.hitX(),
                  gate.hitY(),
                  gate.age(tick),
                  gate.opacity(tick)
               )
            );
         }

         if (!frames.isEmpty()) {
            if (uniforms == null) {
               uniforms = new DynamicUniformStorage("Fight fog gates", 112, 16);
            }

            GpuBufferSlice[] slices = uniforms.writeUniforms(frames.toArray(ManaSealRenderer.Frame[]::new));
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

            try {
               if (arcs > 0) {
                  RenderPass pass = encoder.createRenderPass(() -> "Arena edge", target.getColorTextureView(), Optional.empty());

                  try {
                     pass.setPipeline(SCREEN);
                     pass.bindTexture("SealDepth", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));

                     for (int i = 0; i < arcs; i++) {
                        pass.setUniform("Seal", slices[i]);
                        pass.draw(3, 1, 0, 0);
                     }
                  } catch (Throwable var28) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var26) {
                           var28.addSuppressed(var26);
                        }
                     }

                     throw var28;
                  }

                  if (pass != null) {
                     pass.close();
                  }
               }

               if (!gates.isEmpty()) {
                  RenderPass pass = encoder.createRenderPass(
                     () -> "Fight fog gates", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
                  );

                  try {
                     pass.setPipeline(FOG);

                     for (int i = arcs; i < frames.size(); i++) {
                        pass.setUniform("Fog", slices[i]);
                        pass.draw(9810, 1, 0, 0);
                     }
                  } catch (Throwable var27) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var25) {
                           var27.addSuppressed(var25);
                        }
                     }

                     throw var27;
                  }

                  if (pass != null) {
                     pass.close();
                  }
               }
            } finally {
               uniforms.endFrame();
            }
         }

         drawGhosts.run();
      }
   }

   private static void addEdge(List<ManaSealRenderer.Frame> frames, ClientArenaBoundary boundary, Matrix4f clip, Vec3 camera, Vec3 feet, double tick) {
      double dx = feet.x - boundary.center.x;
      double dz = feet.z - boundary.center.z;
      double reach = Math.hypot(dx, dz);
      float fade = (float)Math.max(0.0, 1.0 - Math.abs(reach - boundary.radius) / EDGE.near()) * boundary.opacity(tick);
      if (!(fade <= 0.0F)) {
         Matrix4f inv = new Matrix4f(clip)
            .translate((float)(boundary.center.x - camera.x), (float)(feet.y - camera.y), (float)(boundary.center.z - camera.z))
            .rotateY((float)Math.atan2(dx, dz))
            .invert();
         float zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1.0F : 0.0F;
         frames.add(
            new ManaSealRenderer.Frame(
               inv,
               (float)reach,
               zeroToOne,
               0.0F,
               0.0F,
               boundary.radius,
               EDGE.halfLength(),
               EDGE.width() / 2.0F,
               0.0F,
               EDGE_COLOR[0],
               EDGE_COLOR[1],
               EDGE_COLOR[2],
               EDGE.alpha() * fade
            )
         );
      }
   }

   static void close() {
      if (uniforms != null) {
         uniforms.close();
      }

      uniforms = null;
      VIEWS.clear();
   }

   private record Frame(
      Matrix4f clip,
      float x,
      float y,
      float z,
      float time,
      float width,
      float height,
      float left,
      float right,
      float hitX,
      float hitY,
      float age,
      float opacity
   ) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder.intoBuffer(bytes)
            .putMat4f(this.clip)
            .putVec4(this.x, this.y, this.z, this.time)
            .putVec4(this.width, this.height, this.left, this.right)
            .putVec4(this.hitX, this.hitY, this.age, this.opacity);
      }
   }
}
