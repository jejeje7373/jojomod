package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;

public final class KilnSmoke {
   private static final BlockPos WEST = new BlockPos(160, 121, 264);
   private static final BlockPos EAST = new BlockPos(176, 116, 264);
   private static final Vec3 CENTER = new Vec3(168.5, 121.5, 264.5);
   private static final AABB PLUMES = new AABB(155.0, 117.0, 254.0, 207.0, 154.0, 284.0);
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/kiln_smoke"))
      .withVertexShader(BlockClover.id("core/kiln_smoke"))
      .withFragmentShader(BlockClover.id("core/kiln_smoke"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("KilnFrame", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static final Matrix4f VIEW_PROJ = new Matrix4f();
   private static MappableRingBuffer frames;
   private static int lastParticles;
   private static int lastStacks;

   private KilnSmoke() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(RegisterRenderPipelinesEvent.class, event -> event.registerPipeline(PIPELINE));
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, KilnSmoke::render);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> close());
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            close();
         }
      });
   }

   private static void close() {
      if (frames != null) {
         frames.close();
      }

      frames = null;
      lastStacks = 0;
      lastParticles = 0;
   }

   private static boolean active(ClientLevel level, BlockPos grate) {
      LevelChunk chunk = level.getChunkSource().getChunkNow(grate.getX() >> 4, grate.getZ() >> 4);
      return chunk != null
         && chunk.getBlockState(grate).is((Block)CloverBlocks.BY_ID.get("tome_kiln_ember_bed").get())
         && chunk.getBlockState(grate.above(3)).isAir();
   }

   private static void mouth(Std140Builder frame, BlockPos grate, Vec3 eye, float opacity) {
      frame.putVec4((float)(grate.getX() + 0.5 - eye.x), (float)(grate.getY() + 3 - eye.y), (float)(grate.getZ() + 0.5 - eye.z), opacity);
   }

   private static void render(AfterLevel event) {
      lastStacks = 0;
      lastParticles = 0;
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level != null && level.dimension() == HageWorld.LEVEL && mc.player != null && RelicSwitch.onHere()) {
         CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
         Vec3 eye = camera.pos;
         double far = Math.min(384, mc.options.getEffectiveRenderDistance() * 16);
         if (!(mc.player.position().distanceToSqr(CENTER) >= far * far) && !(eye.distanceToSqr(CENTER) >= far * far) && camera.cullFrustum.isVisible(PLUMES)) {
            boolean west = active(level, WEST);
            boolean east = active(level, EAST);
            if (west || east) {
               RenderTarget target = mc.gameRenderer.mainRenderTarget();
               if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
                  double distance = eye.distanceTo(CENTER);
                  float fade = 1.0F - smoothstep(0.9 * far, far, distance);
                  float detail = 1.0F - smoothstep(72.0, 125.0, distance);
                  int particles = detail > 0.0F ? 80 : 40;
                  float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                  float time = (Math.floorMod(level.getGameTime(), 5120) + partial) / 20.0F;
                  float day = (Float)mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, partial);
                  if (frames == null) {
                     frames = new MappableRingBuffer(() -> "Cinder Kiln smoke", 130, 112);
                  }

                  GpuBuffer buffer = frames.currentBuffer();
                  MappedView mapped = buffer.map(false, true);

                  try {
                     Std140Builder frame = Std140Builder.intoBuffer(mapped.data());
                     frame.putMat4f(VIEW_PROJ.set(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix()));
                     mouth(frame, WEST, eye, west ? fade : 0.0F);
                     mouth(frame, EAST, eye, east ? fade : 0.0F);
                     frame.putVec4(time, day, detail, (float)distance);
                  } catch (Throwable var25) {
                     if (mapped != null) {
                        try {
                           mapped.close();
                        } catch (Throwable var23) {
                           var25.addSuppressed(var23);
                        }
                     }

                     throw var25;
                  }

                  if (mapped != null) {
                     mapped.close();
                  }

                  RenderPass pass = RenderSystem.getDevice()
                     .createCommandEncoder()
                     .createRenderPass(
                        () -> "Cinder Kiln smoke", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
                     );

                  try {
                     pass.setPipeline(PIPELINE);
                     pass.setUniform("KilnFrame", buffer);
                     pass.draw(particles * 6, 1, 0, 0);
                  } catch (Throwable var24) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var22) {
                           var24.addSuppressed(var22);
                        }
                     }

                     throw var24;
                  }

                  if (pass != null) {
                     pass.close();
                  }

                  frames.rotate();
                  lastStacks = west && east ? 2 : 1;
                  lastParticles = particles;
               }
            }
         }
      }
   }

   private static float smoothstep(double low, double high, double value) {
      double u = Math.clamp((value - low) / (high - low), 0.0, 1.0);
      return (float)(u * u * (3.0 - 2.0 * u));
   }

   public static int lastParticles() {
      return lastParticles;
   }

   public static int lastStacks() {
      return lastStacks;
   }
}
