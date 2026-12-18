package com.blockclover.client.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.render.CloverPipelineHealth;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.opengl.FrameBufferCache;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

public final class FarSceneRenderer {
   private static final Identifier MESH = BlockClover.id("cutscenes/far_skull.bin");
   private static final Identifier SKULL_TILES = BlockClover.id("textures/cutscenes/far_skull.png");
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Color", GpuFormat.RGBA8_UNORM)
      .build();
   private static final RenderPipeline AIR = RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
      .withLocation(BlockClover.id("pipeline/far_scene_air"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/far_scene_air"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("Scene").build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 15))
      .build();
   private static final int AIR_WIDTH = 32;
   private static final int AIR_HEIGHT = 18;
   private static final RenderPipeline MASK = RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
      .withLocation(BlockClover.id("pipeline/far_scene_mask"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/far_scene_mask"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("FarDepth").build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 15))
      .build();
   private static final RenderPipeline HOLD = RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
      .withLocation(BlockClover.id("pipeline/far_scene_hold"))
      .withVertexShader(BlockClover.id("core/far_scene_hold"))
      .withFragmentShader(BlockClover.id("core/far_scene_hold"))
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("FarDepth").withSampler("Mask").withSampler("Last").build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .build();
   private static final int MASK_WIDTH = 64;
   private static final int MASK_HEIGHT = 36;
   private static final RenderPipeline DEPTH = pipeline("depth", DepthStencilState.DEFAULT, Optional.empty(), 0);
   private static final RenderPipeline COLOR = pipeline(
      "color", new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false), Optional.of(BlendFunction.TRANSLUCENT), 7
   );
   private static final RenderPipeline[] PASSES = new RenderPipeline[]{DEPTH, COLOR};
   private static final float HAZE_START = 256.0F;
   private static final float PACK_HAZE_LENGTH = 340.0F;
   private static final float PACK_GROUND_HAZE = 0.45F;
   private static final float GROUND_HAZE_BOTTOM = 70.0F;
   private static final float GROUND_HAZE_TOP = 130.0F;
   private static final Vector3f PACK_DAY = new Vector3f(0.92F, 0.86F, 0.82F);
   private static final Vector3f PACK_LOW_SUN = new Vector3f(0.95F, 0.7F, 0.58F);
   private static final float EDGE_FADE = 96.0F;
   private static final float FOG_RISE = 48.0F;
   private static final float FAR_START = 760.0F;
   private static final float FAR_END = 1000.0F;
   private static final float FOG_PULL = 0.005F;
   private static final int SECTION_REACH = 12;
   private static final boolean FAR_TERRAIN_MOD = ModList.get().isLoaded("distanthorizons");
   private static final int[] FACE_SHADE = new int[]{38, 38, 32, 63, 50, 50};
   public static volatile boolean qaForce;
   public static volatile boolean qaOff;
   private static final boolean QA_NEVER = "nofar".equals(System.getProperty("blockclover.qa.variant"));
   private static final boolean QA_TRACE = "skull_scene_capture".equals(System.getProperty("blockclover.clientAuditScenario"))
      && List.of("fartrace", "nohold").contains(System.getProperty("blockclover.qa.variant", ""));
   private static FarSceneRenderer.Mesh mesh;
   private static DynamicUniformStorage<FarSceneRenderer.Frame> uniforms;
   private static TextureTarget air;
   private static TextureTarget mask;
   private static TextureTarget last;
   private static String lastShot = "";
   private static long holdFrame;
   private static long held = -2L;
   private static final boolean QA_NO_HOLD = "nohold".equals(System.getProperty("blockclover.qa.variant"));
   private static int qaGrab;
   private static String qaGrabName;
   private static boolean[] qaDrawn;
   private static FarSceneRenderer.FarDepth farDepth;
   private static int lastQuads;
   private static int lastSections;
   private static long cpuNanos;
   private static long frames;

   private FarSceneRenderer() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.registerPipeline(AIR);
         e.registerPipeline(MASK);
         e.registerPipeline(HOLD);
         e.registerPipeline(DEPTH);
         e.registerPipeline(COLOR);
      });
      modBus.addListener(e -> e.addListener(BlockClover.id("far_scene"), (ResourceManagerReloadListener)manager -> {
         close();
         qaOff = false;
      }));
      NeoForge.EVENT_BUS.addListener(FarSceneRenderer::draw);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> close());
   }

   private static RenderPipeline pipeline(String name, DepthStencilState depth, Optional<BlendFunction> blend, int writeMask) {
      Builder builder = RenderPipeline.builder(new Snippet[0]);
      com.mojang.blaze3d.pipeline.BindGroupLayout.Builder layout = BindGroupLayout.builder().withSampler("Air");
      if (blend.isEmpty()) {
         builder.withShaderDefine("DEPTH_PASS");
      } else {
         layout.withSampler("FarDepth").withSampler("SkullTiles");
      }

      return builder.withLocation(BlockClover.id("pipeline/far_scene_" + name))
         .withVertexShader(BlockClover.id("core/far_scene"))
         .withFragmentShader(BlockClover.id("core/far_scene"))
         .withBindGroupLayout(layout.withUniform("FarScene", UniformType.UNIFORM_BUFFER).build())
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withColorTargetState(new ColorTargetState(blend, GpuFormat.RGBA8_UNORM, writeMask))
         .withDepthStencilState(depth)
         .withCull(false)
         .build();
   }

   static void prepare() {
      if (mesh == null && !qaOff && !QA_NEVER) {
         try {
            Minecraft.getInstance().getTextureManager().getTexture(SKULL_TILES);
            mesh = FarSceneRenderer.Mesh.load();
         } catch (RuntimeException | IOException var1) {
            BlockClover.LOGGER.error("Far scene mesh failed to load; the far skull is not drawn", var1);
            qaOff = true;
         }
      }
   }

   private static void draw(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      boolean wanted = !qaOff && !QA_NEVER && mc.level != null && (ClientOverlookCutscene.active() || qaForce && mc.level.dimension() == HageWorld.LEVEL);
      if (!wanted) {
         if (mesh != null && !ClientOverlookCutscene.active()) {
            close();
         }

         lastSections = 0;
         lastQuads = 0;
         if (QA_TRACE && FAR_TERRAIN_MOD && mc.level != null && FarSceneRenderer.FarDepth.current() != null) {
            trace(mc, "idle", true, true);
         }
      } else if (CloverPipelineHealth.available(AIR) && CloverPipelineHealth.available(DEPTH) && CloverPipelineHealth.available(COLOR)) {
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         if (target.getColorTextureView() != null && target.getDepthTextureView() != null) {
            long start = System.nanoTime();
            prepare();
            if (mesh != null) {
               GpuTextureView live = FAR_TERRAIN_MOD ? FarSceneRenderer.FarDepth.current() : null;
               scenery(event, mc, target, live);
               holdFrame++;
               String shot = ClientOverlookCutscene.shot();
               if (!lastShot.equals(shot) || ClientOverlookCutscene.holding()) {
                  held = -2L;
               }

               lastShot = shot;
               if (live != null && !QA_NO_HOLD) {
                  hold(target, live);
               }

               if (qaGrab > 0) {
                  Screenshot.grab(
                     new File(System.getProperty("blockclover.clientAuditOutput")), "dip_" + qaGrabName + "_" + (3 - qaGrab--) + ".png", target, 1, m -> {}
                  );
               }

               cpuNanos = cpuNanos + (System.nanoTime() - start);
               frames++;
            }
         }
      } else {
         held = -2L;
      }
   }

   private static void scenery(AfterLevel event, Minecraft mc, RenderTarget target, GpuTextureView live) {
      boolean pack = CharacterOutline.shaderPackInUse();
      if (!pack && ClientOverlookCutscene.holding() && frames % 8L == 0L) {
         showSectionsAtOnce(mc);
      }

      if (FAR_TERRAIN_MOD && "skull".equals(ClientOverlookCutscene.region())) {
         lastSections = 0;
         lastQuads = 0;
         if (QA_TRACE) {
            trace(mc, "skip", live != null, live != null);
         }
      } else {
         CameraRenderState cameraState = event.getLevelRenderState().cameraRenderState;
         Vec3 camera = cameraState.pos;
         FogData fog = cameraState.fogData;
         float riseStart = pack ? mc.options.getEffectiveRenderDistance() * 16 - 16 : fog.renderDistanceStart;
         float rise = pack ? 48.0F : Math.max(1.0F, (fog.renderDistanceEnd - fog.renderDistanceStart) / 2.0F);
         IntArrayList[] runs = runs(mc, camera, riseStart, pack);
         if (!runs[0].isEmpty() || !runs[1].isEmpty()) {
            Vec3 eye = camera.subtract(mesh.x0, mesh.y0, mesh.z0);
            Matrix4f clip = new Matrix4f(CloverBookViewProjection.worldProjection())
               .mul(event.getModelViewMatrix())
               .translate((float)(-eye.x), (float)(-eye.y), (float)(-eye.z));
            EnvironmentAttributeProbe probe = mc.gameRenderer.mainCamera().attributeProbe();
            float day = Math.max(0.2F, (Float)probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1.0F));
            int tint = (Integer)probe.getValue(EnvironmentAttributes.SKY_LIGHT_COLOR, 1.0F);
            Vector3f light = new Vector3f((tint >> 16 & 0xFF) / 255.0F, (tint >> 8 & 0xFF) / 255.0F, (tint & 0xFF) / 255.0F).mul(day);
            if (pack) {
               float height = (float)Math.cos(Math.toRadians(((Float)probe.getValue(EnvironmentAttributes.SUN_ANGLE, 1.0F)).floatValue()));
               light.mul(new Vector3f(PACK_LOW_SUN).lerp(PACK_DAY, Math.clamp((height - 0.1F) / 0.5F, 0.0F, 1.0F)));
            }

            GpuTextureView far = live;
            if (QA_TRACE) {
               trace(mc, "draw", live != null, live != null);
            }

            if (uniforms == null) {
               uniforms = new DynamicUniformStorage("Far scene", 192, 2);
            }

            Vector4f mist = pack
               ? new Vector4f()
               : new Vector4f(fog.color.x, fog.color.y, fog.color.z, 1.0F / Math.max(1.0F, fog.environmentalEnd - fog.environmentalStart));
            FarSceneRenderer.Frame past = new FarSceneRenderer.Frame(
               clip,
               light.x,
               light.y,
               light.z,
               pack ? 340.0F : Float.MAX_VALUE,
               pack ? 0.45F : 1.0F,
               mesh.y0,
               eye,
               mesh.edges,
               target.width,
               target.height,
               riseStart,
               rise,
               pack ? 0.0F : 0.005F,
               mist,
               fog.environmentalStart,
               pack,
               live != null
            );

            try {
               GpuBufferSlice[] slots = uniforms.writeUniforms(
                  new FarSceneRenderer.Frame[]{
                     past,
                     new FarSceneRenderer.Frame(
                        clip,
                        light.x,
                        light.y,
                        light.z,
                        past.hazeLength,
                        past.groundHaze,
                        mesh.y0,
                        eye,
                        mesh.edges,
                        target.width,
                        target.height,
                        -1.0F,
                        1.0F,
                        0.0F,
                        mist,
                        fog.environmentalStart,
                        pack,
                        far != null
                     )
                  }
               );
               if (air == null) {
                  air = new TextureTarget("Far scene air", 32, 18, false, GpuFormat.RGBA8_UNORM);
               }

               GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
               RenderPass pass = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(() -> "Far scene air", air.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty());

               try {
                  pass.setPipeline(AIR);
                  RenderSystem.bindDefaultUniforms(pass);
                  pass.bindTexture("Scene", target.getColorTextureView(), linear);
                  pass.draw(3, 1, 0, 0);
               } catch (Throwable var41) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var40) {
                        var41.addSuppressed(var40);
                     }
                  }

                  throw var41;
               }

               if (pass != null) {
                  pass.close();
               }

               GpuTextureView skullTiles = mc.getTextureManager().getTexture(SKULL_TILES).getTextureView();
               GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
               AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
               int most = 0;

               for (IntArrayList group : runs) {
                  for (int i = 1; i < group.size(); i += 2) {
                     most = Math.max(most, group.getInt(i));
                  }
               }

               RenderPass passx = RenderSystem.getDevice()
                  .createCommandEncoder()
                  .createRenderPass(
                     () -> "Far scene skull", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
                  );

               try {
                  for (RenderPipeline pipeline : PASSES) {
                     passx.setPipeline(pipeline);
                     passx.setVertexBuffer(0, mesh.vertices.slice());
                     passx.setIndexBuffer(indices.getBuffer(most * 6), indices.type());
                     passx.bindTexture("Air", air.getColorTextureView(), linear);
                     if (pipeline == COLOR) {
                        passx.bindTexture("FarDepth", far != null ? far : air.getColorTextureView(), nearest);
                        passx.bindTexture("SkullTiles", skullTiles, nearest);
                     }

                     for (int g = 0; g < 2; g++) {
                        if (!runs[g].isEmpty()) {
                           passx.setUniform("FarScene", slots[g]);

                           for (int i = 0; i < runs[g].size(); i += 2) {
                              passx.drawIndexed(runs[g].getInt(i + 1) * 6, 1, 0, runs[g].getInt(i) * 4, 0);
                           }
                        }
                     }
                  }
               } catch (Throwable var42) {
                  if (passx != null) {
                     try {
                        passx.close();
                     } catch (Throwable var39) {
                        var42.addSuppressed(var39);
                     }
                  }

                  throw var42;
               }

               if (passx != null) {
                  passx.close();
               }
            } finally {
               uniforms.endFrame();
            }
         } else if (QA_TRACE) {
            trace(mc, "noruns", live != null, false);
         }
      }
   }

   private static void hold(RenderTarget target, GpuTextureView far) {
      if (CloverPipelineHealth.available(MASK) && CloverPipelineHealth.available(HOLD)) {
         GpuDevice device = RenderSystem.getDevice();
         GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
         if (last != null && (last.width != target.width || last.height != target.height)) {
            last.destroyBuffers();
            last = null;
         }

         if (last == null) {
            last = new TextureTarget("Far scene last frame", target.width, target.height, false, GpuFormat.RGBA8_UNORM);
            if (mask == null) {
               mask = new TextureTarget("Far scene land mask", 64, 36, false, GpuFormat.RGBA8_UNORM);
            }

            held = -2L;
         }

         if (held == holdFrame - 1L) {
            RenderPass pass = device.createCommandEncoder()
               .createRenderPass(() -> "Far scene hold", target.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty());

            try {
               pass.setPipeline(HOLD);
               RenderSystem.bindDefaultUniforms(pass);
               pass.bindTexture("FarDepth", far, nearest);
               pass.bindTexture("Mask", mask.getColorTextureView(), nearest);
               pass.bindTexture("Last", last.getColorTextureView(), nearest);
               pass.draw(3, 1, 0, 0);
            } catch (Throwable var10) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var8) {
                     var10.addSuppressed(var8);
                  }
               }

               throw var10;
            }

            if (pass != null) {
               pass.close();
            }
         }

         RenderPass pass = device.createCommandEncoder()
            .createRenderPass(() -> "Far scene land mask", mask.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty());

         try {
            pass.setPipeline(MASK);
            RenderSystem.bindDefaultUniforms(pass);
            pass.bindTexture("FarDepth", far, nearest);
            pass.draw(3, 1, 0, 0);
         } catch (Throwable var9) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var7) {
                  var9.addSuppressed(var7);
               }
            }

            throw var9;
         }

         if (pass != null) {
            pass.close();
         }

         device.createCommandEncoder().copyTextureToTexture(target.getColorTexture(), last.getColorTexture(), 0, 0, 0, 0, 0, target.width, target.height);
         held = holdFrame;
      } else {
         held = -2L;
      }
   }

   private static void trace(Minecraft mc, String what, boolean live, boolean far) {
      String cover = "-";
      if (farDepth != null) {
         int pack = GL11.glGetInteger(35053);
         int bound = GL11.glGetInteger(32873);
         GL15.glBindBuffer(35051, 0);
         GL11.glBindTexture(3553, farDepth.name());
         int w = GL11.glGetTexLevelParameteri(3553, 0, 4096);
         int h = GL11.glGetTexLevelParameteri(3553, 0, 4097);
         FloatBuffer pixels = MemoryUtil.memAllocFloat(w * h);

         try {
            GL11.glGetTexImage(3553, 0, 6402, 5126, pixels);
            int drawn = 0;
            int was = 0;
            int lost = 0;
            int all = 0;
            boolean[] now = new boolean[(w / 16 + 1) * (h / 16 + 1)];

            for (int y = 8; y < h; y += 16) {
               for (int x = 8; x < w; all++) {
                  float d = pixels.get(y * w + x);
                  if (now[all] = d > 1.0E-6F && d < 0.99995F) {
                     drawn++;
                  }

                  if (qaDrawn != null && qaDrawn.length == now.length && qaDrawn[all]) {
                     was++;
                     if (!now[all]) {
                        lost++;
                     }
                  }

                  x += 16;
               }
            }

            qaDrawn = now;
            boolean dip = was >= all / 300 && lost > was / 10;
            if (dip && !"idle".equals(what)) {
               qaGrab = 3;
               qaGrabName = String.format(Locale.ROOT, "%05.2f", ClientOverlookCutscene.seconds(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
            }

            cover = String.format(
               Locale.ROOT, "%.3f lost %.3f%s id %d %dx%d", (float)drawn / all, was == 0 ? 0.0F : (float)lost / was, dip ? " DIP" : "", farDepth.name(), w, h
            );
         } finally {
            MemoryUtil.memFree(pixels);
            GL11.glBindTexture(3553, bound);
            GL15.glBindBuffer(35051, pack);
         }
      }

      BlockClover.LOGGER
         .info(
            "FarTrace {} t {} shot {} region {} hold {} veil {} live {} far {} quads {} cover {}",
            new Object[]{
               what,
               String.format(Locale.ROOT, "%.3f", ClientOverlookCutscene.seconds(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false))),
               ClientOverlookCutscene.shot(),
               ClientOverlookCutscene.region(),
               ClientOverlookCutscene.holding(),
               String.format(Locale.ROOT, "%.2f", ClientOverlookCutscene.holding() ? 1.0 : 0.0),
               live,
               far,
               lastQuads,
               cover
            }
         );
   }

   private static IntArrayList[] runs(Minecraft mc, Vec3 camera, float riseStart, boolean pack) {
      IntArrayList[] runs = new IntArrayList[]{new IntArrayList(), new IntArrayList()};
      int[] s = mesh.sections;
      lastSections = 0;
      lastQuads = 0;
      if (!pack) {
         runs[0].add(0);
         runs[0].add(lastQuads = s[s.length - 2] + s[s.length - 1]);
         lastSections = s.length / 5;
      }

      double near = Math.max(0.0F, riseStart - 12.0F);
      double far = Mth.square(1012.0F);
      double reach = pack ? mc.options.getEffectiveRenderDistance() * 16 + 32 : riseStart + 12.0F;
      ClientChunkCache chunks = mc.level.getChunkSource();
      MutableBlockPos at = new MutableBlockPos();
      int last = -1;
      int column = Integer.MIN_VALUE;
      boolean loaded = false;

      for (int i = 0; i < s.length; i += 5) {
         double dx = s[i] * 16 + 8 - camera.x;
         double dz = s[i + 2] * 16 + 8 - camera.z;
         double flat = dx * dx + dz * dz;
         if (pack) {
            if (flat > far
               || flat < near * near && Math.abs(s[i + 1] * 16 + 8 - camera.y) < near
               || flat < reach * reach && mc.levelRenderer.isSectionCompiledAndVisible(at.set(s[i] * 16 + 8, s[i + 1] * 16 + 8, s[i + 2] * 16 + 8))) {
               continue;
            }

            lastSections++;
            lastQuads = lastQuads + s[i + 4];
         } else {
            if (Math.abs(dx) > reach || flat > reach * reach) {
               continue;
            }

            if (column != (s[i] << 16 ^ s[i + 2] & 65535)) {
               column = s[i] << 16 ^ s[i + 2] & 65535;
               loaded = chunks.hasChunk(s[i], s[i + 2]);
               if (loaded) {
                  loaded = false;

                  for (int j = i; j < s.length && s[j] == s[i] && s[j + 2] == s[i + 2] && !loaded; j += 5) {
                     loaded = mc.levelRenderer.isSectionCompiledAndVisible(at.set(s[j] * 16 + 8, s[j + 1] * 16 + 8, s[j + 2] * 16 + 8));
                  }
               }
            }

            if (loaded) {
               continue;
            }
         }

         IntArrayList to = runs[pack ? 0 : 1];
         if (last == i - 5) {
            to.set(to.size() - 1, to.getInt(to.size() - 1) + s[i + 4]);
         } else {
            to.add(s[i + 3]);
            to.add(s[i + 4]);
         }

         last = i;
      }

      return runs;
   }

   public static String metrics() {
      String text = String.format(
         Locale.ROOT,
         "quads %d sections %d cpu %.3f ms over %d frames loaded %s",
         lastQuads,
         lastSections,
         frames == 0L ? 0.0 : cpuNanos / 1000000.0 / frames,
         frames,
         mesh != null
      );
      frames = 0L;
      cpuNanos = 0L;
      return text;
   }

   public static int lastQuads() {
      return lastQuads;
   }

   private static void showSectionsAtOnce(Minecraft mc) {
      ViewArea area = mc.levelRenderer.viewArea();
      if (area != null) {
         BlockPos eye = mc.gameRenderer.mainCamera().blockPosition();
         MutableBlockPos at = new MutableBlockPos();
         int reach = mc.options.getEffectiveRenderDistance() * 16;

         for (int x = -reach; x <= reach; x += 16) {
            for (int z = -reach; z <= reach; z += 16) {
               for (int y = area.minSectionY(); y <= area.maxSectionY(); y++) {
                  RenderSection section = area.getRenderSectionAt(at.set(eye.getX() + x, y * 16 + 8, eye.getZ() + z));
                  if (section != null) {
                     section.setFadeDuration(0L);
                  }
               }
            }
         }
      }
   }

   private static void close() {
      if (farDepth != null) {
         RenderSystem.queueFencedTask(farDepth.view::close);
      }

      farDepth = null;
      if (mesh != null) {
         mesh.close();
      }

      if (uniforms != null) {
         uniforms.close();
      }

      if (air != null) {
         air.destroyBuffers();
      }

      if (mask != null) {
         mask.destroyBuffers();
      }

      if (last != null) {
         last.destroyBuffers();
      }

      last = null;
      mask = null;
      air = null;
      mesh = null;
      uniforms = null;
   }

   private static final class FarDepth extends GlTexture {
      private static final FrameBufferCache NONE = new FrameBufferCache();
      private static Field proxy;
      private static Method glId;
      private static Field success;
      private static Field payload;
      private static boolean failed;
      private final GpuTextureView view = RenderSystem.getDevice().createTextureView(this);

      private FarDepth(int id, int width, int height) {
         super(4, "Far terrain depth (borrowed)", GpuFormat.D32_FLOAT, width, height, 1, 1, id, NONE);
      }

      static GpuTextureView current() {
         if (failed) {
            return null;
         } else {
            try {
               if (proxy == null) {
                  proxy = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("renderProxy");
                  glId = proxy.getType().getMethod("getDhDepthTextureGlId");
               }

               Object api = proxy.get(null);
               Object result = api == null ? null : glId.invoke(api);
               if (result != null && success == null) {
                  success = result.getClass().getField("success");
                  payload = result.getClass().getField("payload");
               }

               int id = result != null && success.getBoolean(result) && payload.get(result) instanceof Integer n ? n : 0;
               if (id <= 0) {
                  return null;
               } else {
                  if (FarSceneRenderer.farDepth == null || FarSceneRenderer.farDepth.id != id) {
                     if (FarSceneRenderer.farDepth != null) {
                        RenderSystem.queueFencedTask(FarSceneRenderer.farDepth.view::close);
                     }

                     int bound = GL11.glGetInteger(32873);
                     GL11.glBindTexture(3553, id);
                     int width = GL11.glGetTexLevelParameteri(3553, 0, 4096);
                     int height = GL11.glGetTexLevelParameteri(3553, 0, 4097);
                     GL11.glBindTexture(3553, bound);
                     FarSceneRenderer.farDepth = width > 0 && height > 0 ? new FarSceneRenderer.FarDepth(id, width, height) : null;
                  }

                  return FarSceneRenderer.farDepth == null ? null : FarSceneRenderer.farDepth.view;
               }
            } catch (RuntimeException | LinkageError | ReflectiveOperationException var6) {
               failed = true;
               BlockClover.LOGGER.warn("Far scene: Distant Horizons' depth is not readable; the far land is drawn whole", var6);
               return null;
            }
         }
      }

      int name() {
         return this.id;
      }

      public void close() {
      }
   }

   private record Frame(
      Matrix4f clip,
      float r,
      float g,
      float b,
      float hazeLength,
      float groundHaze,
      int y0,
      Vec3 eye,
      Vector4f edges,
      int width,
      int height,
      float riseStart,
      float rise,
      float pull,
      Vector4f fog,
      float fogStart,
      boolean pack,
      boolean farDepth
   ) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder.intoBuffer(bytes)
            .putMat4f(this.clip)
            .putVec4(this.r, this.g, this.b, this.groundHaze)
            .putVec4(256.0F, this.hazeLength, this.pull, 96.0F)
            .putVec4((float)this.eye.x, (float)this.eye.y, (float)this.eye.z, this.fogStart)
            .putVec4(70.0F - this.y0, 130.0F - this.y0, 760.0F, 1000.0F)
            .putVec4(this.width, this.height, this.riseStart, this.rise)
            .putVec4(this.edges)
            .putVec4(this.fog)
            .putVec4(this.pack ? 1.0F : 0.0F, this.farDepth ? 1.0F : 0.0F, 0.0F, 0.0F);
      }
   }

   private record Mesh(GpuBuffer vertices, int x0, int y0, int z0, int[] sections, Vector4f edges) implements AutoCloseable {
      static FarSceneRenderer.Mesh load() throws IOException {
         GZIPInputStream stream = new GZIPInputStream(Minecraft.getInstance().getResourceManager().open(FarSceneRenderer.MESH));

         ByteBuffer in;
         try {
            in = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
         } catch (Throwable var35) {
            try {
               stream.close();
            } catch (Throwable var34) {
               var35.addSuppressed(var34);
            }

            throw var35;
         }

         stream.close();
         if (in.getInt() != 877872707) {
            throw new IOException("not a far scene mesh: " + FarSceneRenderer.MESH);
         } else {
            int x0 = in.getInt();
            int y0 = in.getInt();
            int z0 = in.getInt();
            int lod = in.get() & 255;
            int tones = in.get() & 255;
            int cells = in.getInt();
            int quads = in.getInt();
            byte[] palette = new byte[tones * 3];
            in.get(palette);
            int[] sections = new int[cells * 5];
            int first = 0;

            for (int i = 0; i < cells; i++) {
               for (int k = 0; k < 3; k++) {
                  sections[i * 5 + k] = in.getShort();
               }

               sections[i * 5 + 3] = first;
               first += sections[i * 5 + 4] = in.getInt();
            }

            Vector4f edges = new Vector4f(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE);

            for (int i = 0; i < sections.length; i += 5) {
               edges.set(
                  Math.min(edges.x, (float)(sections[i] * 16 - x0)),
                  Math.min(edges.y, (float)(sections[i + 2] * 16 - z0)),
                  Math.max(edges.z, (float)(sections[i + 2] * 16 + 16 - z0)),
                  Math.max(edges.w, (float)(sections[i] * 16 + 16 - x0))
               );
            }

            ByteBuffer out = MemoryUtil.memAlloc(quads * 4 * 16).order(ByteOrder.nativeOrder());

            FarSceneRenderer.Mesh var41;
            try {
               int[] p = new int[3];

               for (int i = 0; i < sections.length / 5; i++) {
                  for (int q = 0; q < sections[i * 5 + 4]; q++) {
                     int code = in.get(in.position() + 3) & 255;
                     int face = code & 15;
                     boolean skull = code >> 4 == 1;
                     int scale = skull ? 1 : lod;

                     for (int k = 0; k < 3; k++) {
                        p[k] = sections[i * 5 + k] * 16 - (k == 0 ? x0 : (k == 1 ? y0 : z0)) + (in.get() & 255) * scale;
                     }

                     in.get();
                     byte a = in.get();
                     byte b = in.get();
                     byte material = in.get();
                     int w = skull ? 1 : (a & 255) * lod;
                     int h = skull ? 1 : (b & 255) * lod;
                     int tone = (material & 255) * 3;
                     int axis = face / 2;
                     int u = (axis + 1) % 3;
                     int v = (axis + 2) % 3;
                     if ((face & 1) == 1) {
                        p[axis] += scale;
                     }

                     for (int corner = 0; corner < 4; corner++) {
                        p[u] += corner == 1 ? w : (corner == 3 ? -w : 0);
                        p[v] += corner == 2 ? h : 0;
                        out.putFloat(p[0]).putFloat(p[1]).putFloat(p[2]);
                        if (skull) {
                           out.put(material).put(a).put(b).put((byte)(64 + face));
                        } else {
                           out.put(palette[tone])
                              .put(palette[tone + 1])
                              .put(palette[tone + 2])
                              .put((byte)(FarSceneRenderer.FACE_SHADE[face] + (code >> 4) * 64));
                        }
                     }
                  }
               }

               out.flip();
               var41 = new FarSceneRenderer.Mesh(RenderSystem.getDevice().createBuffer(() -> "Far scene skull", 32, out), x0, y0, z0, sections, edges);
            } finally {
               MemoryUtil.memFree(out);
            }

            return var41;
         }
      }

      @Override
      public void close() {
         this.vertices.close();
      }
   }
}
