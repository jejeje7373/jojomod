package com.blockclover.client.farming;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer.Submit;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

public final class FieldArtwork {
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV", GpuFormat.RG32_FLOAT)
      .addAttribute("Paint", GpuFormat.RGB32_FLOAT)
      .build();
   private static final RenderPipeline SOLIDS = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/field_objects"))
      .withVertexShader(BlockClover.id("core/field_objects"))
      .withFragmentShader(BlockClover.id("core/field_objects"))
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("FieldObject", UniformType.UNIFORM_BUFFER).withSampler("FieldPaint").build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
      .withCull(false)
      .build();
   private static final RenderPipeline SOFT = soft("field_soft", BlendFunction.TRANSLUCENT);
   private static final RenderPipeline GLOW = soft("field_glow", BlendFunction.LIGHTNING);
   static final int SOLID = 0;
   static final int BLEND = 1;
   static final int ADD = 2;
   private static final RenderPipeline AURA = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/field_aura"))
      .withVertexShader("core/screenquad")
      .withFragmentShader(BlockClover.id("core/field_aura"))
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .withBindGroupLayout(
         BindGroupLayout.builder().withUniform("FieldAura", UniformType.UNIFORM_BUFFER).withSampler("ToolVolume").withSampler("SceneDepth").build()
      )
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .withCull(false)
      .build();
   private static Identifier[] sheets = new Identifier[0];
   private static final Map<String, int[]> LIT = new HashMap<>();
   private static final List<FieldArtwork.Lit> LITS = new ArrayList<>();
   private static final List<FieldArtwork.AuraCall> AURA_CALLS = new ArrayList<>();
   private static float[] corners = new float[0];
   private static int drawCount;
   private static boolean laidOut;
   private static Vec3 layoutEye = Vec3.ZERO;
   private static final Map<String, int[][]> MODELS = new HashMap<>();
   private static final Map<String, FieldArtwork.Shape> SHAPES = new HashMap<>();
   private static final List<FieldArtwork.Draw> DRAWS = new ArrayList<>();
   private static final List<FieldArtwork.Aura> AURAS = new ArrayList<>();
   private static Identifier[] textures;
   private static byte[] geometry;
   private static GpuBuffer vertices;
   private static DynamicUniformStorage<FieldArtwork.Draw> transforms;
   private static DynamicUniformStorage<FieldArtwork.Aura> volumes;
   private static Matrix4f projection;
   private static boolean failed;
   private static Set<String> lastDrawn = Set.of();
   private static FieldArtwork.ToolProbe pendingProbe;
   public static volatile boolean qaHidden;

   private static RenderPipeline soft(String name, BlendFunction blend) {
      return RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/" + name))
         .withVertexShader(BlockClover.id("core/field_objects"))
         .withFragmentShader(BlockClover.id("core/field_soft"))
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
         .withBindGroupLayout(BindGroupLayout.builder().withUniform("FieldObject", UniformType.UNIFORM_BUFFER).withSampler("FieldPaint").build())
         .withColorTargetState(new ColorTargetState(Optional.of(blend), GpuFormat.RGBA8_UNORM, 7))
         .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
         .withCull(false)
         .build();
   }

   private FieldArtwork() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(RegisterRenderPipelinesEvent.class, e -> {
         e.registerPipeline(SOLIDS);
         e.registerPipeline(SOFT);
         e.registerPipeline(GLOW);
         e.registerPipeline(AURA);
      });
      bus.addListener(AddClientReloadListenersEvent.class, e -> e.addListener(BlockClover.id("field_artwork"), FieldArtwork::reload));
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> laidOut = false);
      NeoForge.EVENT_BUS.addListener(SubmitCustomGeometryEvent.class, FieldArtwork::submit);
      NeoForge.EVENT_BUS.addListener(AfterLevel.class, FieldArtwork::render);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> release());
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            release();
         }
      });
   }

   private static void reload(ResourceManager manager) {
      release();

      try {
         try (
            BufferedReader reader = manager.openAsReader(BlockClover.id("farming/models.json"));
            GZIPInputStream data = new GZIPInputStream(manager.open(BlockClover.id("farming/meshes.bin.gz")));
         ) {
            JsonObject catalog = JsonParser.parseReader(reader).getAsJsonObject();
            Gson gson = new Gson();
            textures = catalog.getAsJsonArray("textures")
               .asList()
               .stream()
               .map(t -> BlockClover.id("textures/" + t.getAsString() + ".png"))
               .toArray(Identifier[]::new);
            MODELS.clear();
            SHAPES.clear();
            LIT.clear();
            catalog.getAsJsonObject("meshes").asMap().forEach((key, ranges) -> MODELS.put(key, (int[][])gson.fromJson(ranges, int[][].class)));
            catalog.getAsJsonObject("shapes")
               .asMap()
               .forEach((key, shape) -> SHAPES.put(key, (FieldArtwork.Shape)gson.fromJson(shape, FieldArtwork.Shape.class)));
            catalog.getAsJsonObject("lit").asMap().forEach((key, range) -> LIT.put(key, (int[])gson.fromJson(range, int[].class)));
            sheets = catalog.getAsJsonArray("sheets")
               .asList()
               .stream()
               .map(t -> BlockClover.id("textures/" + t.getAsString() + ".png"))
               .toArray(Identifier[]::new);
            geometry = data.readAllBytes();
            corners = new float[geometry.length / 4];
            ByteBuffer.wrap(geometry).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(corners);
         }
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }
   }

   private static void release() {
      FieldChoreScene.clear();
      pendingProbe = null;
      if (vertices != null) {
         vertices.close();
      }

      if (transforms != null) {
         transforms.close();
      }

      if (volumes != null) {
         volumes.close();
      }

      vertices = null;
      transforms = null;
      volumes = null;
      failed = false;
      lastDrawn = Set.of();
      DRAWS.clear();
      AURAS.clear();
      LITS.clear();
      AURA_CALLS.clear();
      drawCount = 0;
   }

   static void model(String name, Matrix4f localToCamera, float light) {
      model(name, localToCamera, light, light, light);
   }

   static void model(String name, Matrix4f localToCamera, float r, float g, float b) {
      if (MODELS.containsKey(name)) {
         DRAWS.add(new FieldArtwork.Draw(name, new Matrix4f(localToCamera), r, g, b, 1.0F, 0, false));
      }
   }

   static boolean lit(String name) {
      return LIT.containsKey(name);
   }

   static void lit(String name, Matrix4f localToCamera, int light, float r, float g, float b, float flash) {
      int[] range = LIT.get(name);
      if (range != null) {
         LITS.add(
            new FieldArtwork.Lit(
               range,
               new Matrix4f(localToCamera),
               light,
               OverlayTexture.pack(OverlayTexture.u(flash), 10),
               0xFF000000
                  | (int)(Math.clamp(r, 0.0F, 1.0F) * 255.0F) << 16
                  | (int)(Math.clamp(g, 0.0F, 1.0F) * 255.0F) << 8
                  | (int)(Math.clamp(b, 0.0F, 1.0F) * 255.0F)
            )
         );
      }
   }

   static void soft(String name, Matrix4f localToCamera, float r, float g, float b, float alpha, int layer, boolean radial) {
      if (alpha > 0.004F && MODELS.containsKey(name)) {
         DRAWS.add(new FieldArtwork.Draw(name, new Matrix4f(localToCamera), r, g, b, alpha, layer, radial));
      }
   }

   static void aura(String name, Matrix4f matrix, float time, float impact, float strength) {
      if (strength > 0.01F && SHAPES.containsKey(name)) {
         AURA_CALLS.add(new FieldArtwork.AuraCall(name, matrix, time, impact, strength));
      }
   }

   private static void aura(FieldArtwork.AuraCall call) {
      String name = call.name;
      Matrix4f matrix = call.matrix;
      float time = call.time;
      float impact = call.impact;
      float strength = call.strength;
      FieldArtwork.Shape s = SHAPES.get(name);
      Matrix4f clip = new Matrix4f(projection).mul(matrix);
      RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
      float l = 1.0F;
      float r = -1.0F;
      float b = 1.0F;
      float t = -1.0F;

      for (int i = 0; i < 8; i++) {
         Vector4f p = clip.transform(
            new Vector4f(
               s.low[0] + ((i & 1) > 0 ? s.size[0] : 0.0F), s.low[1] + ((i & 2) > 0 ? s.size[1] : 0.0F), s.low[2] + ((i & 4) > 0 ? s.size[2] : 0.0F), 1.0F
            )
         );
         if (p.w < 0.001F) {
            b = -1.0F;
            l = -1.0F;
            t = 1.0F;
            r = 1.0F;
            break;
         }

         l = Math.min(l, p.x / p.w);
         r = Math.max(r, p.x / p.w);
         b = Math.min(b, p.y / p.w);
         t = Math.max(t, p.y / p.w);
      }

      int x = Math.max(0, (int)Math.floor((l * 0.5 + 0.5) * target.width) - 1);
      int y = Math.max(0, (int)Math.floor((b * 0.5 + 0.5) * target.height) - 1);
      int w = Math.min(target.width, (int)Math.ceil((r * 0.5 + 0.5) * target.width) + 1) - x;
      int h = Math.min(target.height, (int)Math.ceil((t * 0.5 + 0.5) * target.height) + 1) - y;
      if (w > 0 && h > 0) {
         Matrix4f inverse = clip.invert();
         Vector3f eye = new Vector3f(inverse.m20(), inverse.m21(), inverse.m22()).div(inverse.m23());
         Matrix4f probePose = pendingProbe != null && name.equals(pendingProbe.tool) ? matrix : null;
         AURAS.add(new FieldArtwork.Aura(name, inverse, eye, s, time, impact, strength, x, y, w, h, probePose));
      }
   }

   public static int draws() {
      return drawCount;
   }

   public static boolean drawn(String model) {
      return lastDrawn.contains(model);
   }

   public static void probeTool(String tool, BiConsumer<Matrix4f, Matrix4f> beforeTool, Runnable afterTool, Runnable afterAura) {
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         pendingProbe = new FieldArtwork.ToolProbe(tool, beforeTool, afterTool, afterAura);
      }
   }

   private static void render(AfterLevel e) {
      Minecraft mc = Minecraft.getInstance();
      if (!failed && geometry != null && mc.level != null && mc.player != null) {
         projection = new Matrix4f(CloverBookViewProjection.worldProjection()).mul(e.getModelViewMatrix());
         AURAS.clear();

         try {
            if (!DRAWS.isEmpty()) {
               for (FieldArtwork.Draw d : DRAWS) {
                  d.matrix.mulLocal(projection);
               }

               for (FieldArtwork.AuraCall call : AURA_CALLS) {
                  aura(call);
               }

               if (vertices == null) {
                  ByteBuffer bytes = MemoryUtil.memAlloc(geometry.length);

                  try {
                     bytes.put(geometry).flip();
                     vertices = RenderSystem.getDevice().createBuffer(() -> "Hage field meshes", 32, bytes);
                  } finally {
                     MemoryUtil.memFree(bytes);
                  }

                  transforms = new DynamicUniformStorage("Hage field objects", 96, 64);
                  volumes = new DynamicUniformStorage("Hage field auras", 144, 2);
               }

               draw(mc, e);
               return;
            }
         } catch (RuntimeException var13) {
            failed = true;
            BlockClover.LOGGER.error("Could not render the Hage field artwork", var13);
            return;
         } finally {
            DRAWS.clear();
            AURA_CALLS.clear();
         }
      }
   }

   private static void layOut(Minecraft mc) {
      laidOut = true;
      DRAWS.clear();
      AURA_CALLS.clear();
      LITS.clear();
      layoutEye = mc.gameRenderer.mainCamera().position();
      if (!qaHidden) {
         FieldChoreScene.frame(mc, layoutEye, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
      }

      drawCount = DRAWS.size() + LITS.size();
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         Set<String> names = new HashSet<>();

         for (FieldArtwork.Draw draw : DRAWS) {
            names.add(draw.name);
         }

         LIT.forEach((name, range) -> {
            for (FieldArtwork.Lit lit : LITS) {
               if (lit.range == range) {
                  names.add(name);
                  break;
               }
            }
         });
         lastDrawn = names;
      }
   }

   private static void submit(SubmitCustomGeometryEvent e) {
      Minecraft mc = Minecraft.getInstance();
      if (!failed && geometry != null && mc.level != null && mc.player != null) {
         try {
            if (!laidOut) {
               layOut(mc);
            }

            if (LITS.isEmpty()) {
               return;
            }

            FieldArtwork.Lit[] props = LITS.toArray(FieldArtwork.Lit[]::new);
            float[] data = corners;
            Vec3 eye = e.getLevelRenderState().cameraRenderState.pos;
            float dx = (float)(layoutEye.x - eye.x);
            float dy = (float)(layoutEye.y - eye.y);
            float dz = (float)(layoutEye.z - eye.z);

            for (int sheet = 0; sheet < sheets.length; sheet++) {
               int page = sheet;
               boolean used = false;

               for (FieldArtwork.Lit prop : props) {
                  for (int part = 2; part < prop.range.length; part += 3) {
                     used |= prop.range[part] == page;
                  }
               }

               if (used) {
                  RenderType type = RenderTypes.entityCutout(sheets[page]);
                  CustomGeometryRenderer renderer = (pose, buffer) -> {
                     Matrix4f m = new Matrix4f();
                     Matrix3f turn = new Matrix3f();
                     Vector3f n = new Vector3f();
                     Vector3f p = new Vector3f();
                     Matrix3f baseTurn = pose.normal();

                     for (FieldArtwork.Lit propx : props) {
                        for (int partx = 0; partx + 2 < propx.range.length; partx += 3) {
                           int first = propx.range[partx];
                           int quads = propx.range[partx + 1];
                           if (propx.range[partx + 2] == page) {
                              if (first < 0 || quads < 0 || (first + quads * 4L) * 8L > data.length) {
                                 failed = true;
                                 BlockClover.LOGGER.error("Bad Hage field prop range {}", Arrays.toString(propx.range));
                                 return;
                              }

                              m.set(pose.pose()).translate(dx, dy, dz).mul(propx.matrix);
                              Matrix3f normMat = (propx.matrix.properties() & 8) != 0 ? baseTurn : m.normal(turn);
                              int i = 0;

                              for (int at = first * 8; i < quads * 4; at += 8) {
                                 normMat.transform(n.set(data[at + 5], data[at + 6], data[at + 7])).normalize();
                                 m.transformPosition(data[at], data[at + 1], data[at + 2], p);
                                 buffer.addVertex(p.x, p.y, p.z)
                                    .setColor(propx.colour)
                                    .setUv(data[at + 3], data[at + 4])
                                    .setOverlay(propx.overlay)
                                    .setLight(propx.light)
                                    .setNormal(n.x, n.y, n.z);
                                 i++;
                              }
                           }
                        }
                     }
                  };
                  if (!CharacterOutline.shaderPackInUse()
                     && !mc.gameRenderer.gameRenderState().useShaderTransparency()
                     && e.getSubmitNodeCollector().order(0) instanceof SubmitNodeCollection nodes) {
                     nodes.translucentCustomGeometry.submit(new Submit(e.getPoseStack().last().copy(), type, renderer));
                  } else {
                     e.getSubmitNodeCollector().submitCustomGeometry(e.getPoseStack(), type, renderer);
                  }
               }
            }
         } catch (RuntimeException var16) {
            failed = true;
            BlockClover.LOGGER.error("Could not lay out the Hage field artwork", var16);
         }
      }
   }

   private static void draw(Minecraft mc, AfterLevel event) {
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      GpuTextureView depth = target.getDepthTextureView();
      GpuTextureView color = target.getColorTextureView();
      if (depth != null && color != null) {
         DRAWS.sort(Comparator.<FieldArtwork.Draw>comparingInt(d -> d.layer == 0 ? 0 : 1).thenComparingDouble(d -> d.layer == 0 ? 0.0 : -d.matrix.m33()));
         GpuBufferSlice[] objectData = transforms.writeUniforms(DRAWS.toArray(FieldArtwork.Draw[]::new));
         GpuTextureView[] paint = new GpuTextureView[textures.length];

         for (FieldArtwork.Draw draw : DRAWS) {
            for (int[] group : MODELS.get(draw.name)) {
               int tex = group[0];
               if (paint[tex] == null) {
                  paint[tex] = mc.getTextureManager().getTexture(textures[tex]).getTextureView();
               }
            }
         }

         FieldArtwork.Aura sample = pendingProbe == null ? null : AURAS.stream().filter(ax -> ax.probePose != null).findFirst().orElse(null);
         FieldArtwork.ToolProbe probe = sample == null ? null : pendingProbe;

         try {
            if (probe == null) {
               drawObjects(color, depth, objectData, paint, null, false);
            } else {
               pendingProbe = null;
               drawObjects(color, depth, objectData, paint, probe.tool, false);
               probe.beforeTool
                  .accept(
                     new Matrix4f(event.getModelViewMatrix()).mul(sample.probePose),
                     new Matrix4f(event.getLevelRenderState().cameraRenderState.projectionMatrix)
                        .mul(mc.gameRenderer.mainCamera().getViewRotationMatrix(new Matrix4f()))
                        .mul(sample.probePose)
                  );
               drawObjects(color, depth, objectData, paint, probe.tool, true);
               probe.afterTool.run();
            }
         } finally {
            transforms.endFrame();
         }

         if (!AURAS.isEmpty()) {
            GpuBufferSlice[] volumeData = volumes.writeUniforms(AURAS.toArray(FieldArtwork.Aura[]::new));
            List<GpuTextureView> fields = AURAS.stream()
               .map(ax -> mc.getTextureManager().getTexture(BlockClover.id("textures/farming/aura_" + ax.name + ".png")).getTextureView())
               .toList();
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

            try {
               RenderPass pass = encoder.createRenderPass(() -> "Hage implement auras", color, Optional.empty());

               try {
                  pass.setPipeline(AURA);
                  pass.bindTexture("SceneDepth", depth, nearest);

                  for (int i = 0; i < AURAS.size(); i++) {
                     FieldArtwork.Aura a = AURAS.get(i);
                     pass.enableScissor(a.left, a.bottom, a.width, a.height);
                     pass.setUniform("FieldAura", volumeData[i]);
                     pass.bindTexture("ToolVolume", fields.get(i), linear);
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
            } finally {
               volumes.endFrame();
            }

            if (probe != null) {
               probe.afterAura.run();
            }
         }
      }
   }

   private static void drawObjects(
      GpuTextureView color, GpuTextureView depth, GpuBufferSlice[] objectData, GpuTextureView[] paint, String tool, boolean onlyTool
   ) {
      GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
      RenderPass pass = encoder.createRenderPass(() -> "Hage fieldwork", color, Optional.empty(), depth, OptionalDouble.empty());

      try {
         int layer = -1;

         for (int i = 0; i < DRAWS.size(); i++) {
            FieldArtwork.Draw draw = DRAWS.get(i);
            if (tool == null || tool.equals(draw.name) == onlyTool) {
               if (draw.layer != layer) {
                  layer = draw.layer;
                  pass.setPipeline(layer == 0 ? SOLIDS : (layer == 1 ? SOFT : GLOW));
                  pass.setVertexBuffer(0, vertices.slice());
               }

               pass.setUniform("FieldObject", objectData[i]);

               for (int[] group : MODELS.get(draw.name)) {
                  pass.bindTexture("FieldPaint", paint[group[0]], nearest);
                  pass.draw(group[2], 1, group[1], 0);
               }
            }
         }
      } catch (Throwable var17) {
         if (pass != null) {
            try {
               pass.close();
            } catch (Throwable var16) {
               var17.addSuppressed(var16);
            }
         }

         throw var17;
      }

      if (pass != null) {
         pass.close();
      }
   }

   private record Aura(
      String name,
      Matrix4f inverse,
      Vector3f eye,
      FieldArtwork.Shape shape,
      float time,
      float impact,
      float strength,
      int left,
      int bottom,
      int width,
      int height,
      Matrix4f probePose
   ) implements DynamicUniform {
      public void write(ByteBuffer buffer) {
         float[] lo = this.shape.low;
         float[] sz = this.shape.size;
         float[] dim = this.shape.dims;
         Std140Builder.intoBuffer(buffer)
            .putMat4f(this.inverse)
            .putVec4(this.eye.x, this.eye.y, this.eye.z, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1.0F : 0.0F)
            .putVec4(lo[0], lo[1], lo[2], 0.0F)
            .putVec4(sz[0], sz[1], sz[2], 0.0F)
            .putVec4(dim[0], dim[1], dim[2], 0.0F)
            .putVec4(Math.clamp((sz[1] - 0.47F) / 1.14F, 0.43F, 1.0F), this.time, this.impact, this.strength);
      }
   }

   private record AuraCall(String name, Matrix4f matrix, float time, float impact, float strength) {
   }

   private record Draw(String name, Matrix4f matrix, float r, float g, float b, float alpha, int layer, boolean radial) implements DynamicUniform {
      public void write(ByteBuffer buffer) {
         Std140Builder.intoBuffer(buffer)
            .putMat4f(this.matrix)
            .putVec4(this.r, this.g, this.b, this.alpha)
            .putVec4(this.radial ? 1.0F : 0.0F, 0.0F, 0.0F, 0.0F);
      }
   }

   private record Lit(int[] range, Matrix4f matrix, int light, int overlay, int colour) {
   }

   private record Shape(float[] low, float[] size, float[] dims) {
   }

   private record ToolProbe(String tool, BiConsumer<Matrix4f, Matrix4f> beforeTool, Runnable afterTool, Runnable afterAura) {
   }
}
