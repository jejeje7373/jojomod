package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CharacterOutlineRules;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.PreparedRenderType.Texture;
import net.minecraft.client.renderer.rendertype.RenderSetup.OutlineProperty;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueBlocks;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterTranslucentFeatures;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class CharacterOutline {
   static final float MIN_GAP_BLOCKS = 0.03515625F;
   static final float OCCLUSION_TOLERANCE = 0.15F;
   private static final int MAX_BOXES = 512;
   static final RenderPipeline DEPTH_PIPELINE = depthPipeline("pipeline/character_outline_depth", DefaultVertexFormat.ENTITY);
   static final RenderPipeline LINE_PIPELINE = linePipeline("pipeline/character_outline", GpuFormat.RGBA8_UNORM);
   private static final RenderPipeline PACK_RGB = linePipeline("pipeline/character_outline_rgb11", GpuFormat.RG11B10_FLOAT);
   private static final RenderPipeline PACK_RGBA = linePipeline("pipeline/character_outline_rgba16", GpuFormat.RGBA16_FLOAT);
   private static final OutputTarget OUTPUT = new OutputTarget("blockclover_character_outline", CharacterOutline::currentTarget);
   private static final OutputTarget CARRIED_BOOK = new OutputTarget("blockclover_carried_book", OutputTarget.MAIN_TARGET::getRenderTarget);
   private static final Map<Identifier, RenderType> CLOSED_BOOK_TYPES = new HashMap<>();
   private static final boolean AUDITING = Boolean.getBoolean("blockclover.clientAudit");
   private static boolean bookBaseline;
   private static boolean bookDepthActive;
   private static long bookDepthDraws;
   private static long bookDepthIndices;
   private static final Map<Identifier, RenderType> DEPTH_TYPES = new HashMap<>();
   private static final Map<Identifier, RenderType> OVERHEAD_TYPES = new HashMap<>();
   private static final CharacterOutlineBounds[] BOXES = new CharacterOutlineBounds[512];
   private static final boolean UNDER_PACKS = !"off".equalsIgnoreCase(System.getProperty("blockclover.outlinePacks", System.getenv("CLOVER_OUTLINE_PACKS")));
   private static final List<CharacterOutline.Deferred> DEFERRED = new ArrayList<>();
   private static int deferredCount;
   private static final Map<VertexFormat, RenderPipeline> PACK_DEPTH_PIPELINES = new HashMap<>();
   private static final Matrix4f MATRIX = new Matrix4f();
   @Nullable
   private static TextureTarget target;
   @Nullable
   private static GpuTexture opaqueDepth;
   @Nullable
   private static GpuTextureView opaqueDepthView;
   @Nullable
   private static int[] frameRect;
   @Nullable
   private static MappableRingBuffer uniforms;
   @Nullable
   private static MethodHandle irisShaderPackInUse;
   @Nullable
   private static MethodHandle irisShadowPass;
   private static boolean irisLooked;
   private static int boxes;
   private static boolean overflow;
   private static boolean disabled;
   private static boolean packInUse;
   private static boolean batchingDepth;
   @Nullable
   private static GpuBufferSlice levelProjection;
   private static long batchedDepthDraws;
   private static long characterIndices;
   private static float pxSetting = 2.2F;
   private static long passes;
   @Nullable
   private static IrisOutlineSurface irisSurface;
   private static boolean packCompositeDrawn;
   private static boolean compositeUnavailable;
   @Nullable
   private static BiConsumer<Boolean, RenderTarget> packObserver;
   @Nullable
   private static TextureTarget observationTarget;

   private static RenderPipeline linePipeline(String name, GpuFormat format) {
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.POST_PROCESSING_SNIPPET})
         .withLocation(BlockClover.id(name))
         .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
         .withFragmentShader(BlockClover.id("post/character_outline"))
         .withBindGroupLayout(
            BindGroupLayout.builder()
               .withSampler("CharacterDepthSampler")
               .withSampler("CharacterColorSampler")
               .withSampler("MainDepthSampler")
               .withUniform("CharacterOutline", UniformType.UNIFORM_BUFFER)
               .build()
         )
         .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), format, 7))
         .build();
   }

   private static RenderPipeline depthPipeline(String location, VertexFormat format) {
      return RenderPipeline.builder(new Snippet[]{RenderPipelines.ENTITY_SNIPPET})
         .withLocation(BlockClover.id(location))
         .withShaderDefine("ALPHA_CUTOUT", 0.1F)
         .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
         .withVertexBinding(0, format)
         .build();
   }

   public static long characterIndices() {
      return characterIndices;
   }

   public static void observePackPass(@Nullable BiConsumer<Boolean, RenderTarget> observer) {
      packObserver = observer;
   }

   public static boolean packPassPreComposite() {
      return packCompositeDrawn;
   }

   private CharacterOutline() {
   }

   private static void clearDeferred() {
      for (int i = 0; i < deferredCount; i++) {
         DEFERRED.get(i).clear();
      }

      deferredCount = 0;
   }

   public static RenderType closedBookType(Identifier texture) {
      return CLOSED_BOOK_TYPES.computeIfAbsent(
         texture,
         id -> RenderType.create(
            "entity_cutout_cull",
            RenderSetup.builder(RenderPipelines.ENTITY_CUTOUT_CULL)
               .withTexture("Sampler0", id)
               .useLightmap()
               .useOverlay()
               .affectsCrumbling()
               .setOutline(OutlineProperty.AFFECTS_OUTLINE)
               .setOutputTarget(CARRIED_BOOK)
               .createRenderSetup()
         )
      );
   }

   public static void closedBookBounds(double x, double y, double z, double scale) {
      if (boxes != 0 && !bookBaseline && !overflow) {
         CharacterOutlineBounds bounds = record();
         if (bounds != null) {
            float radius = (float)(scale * 0.5);
            bounds.include((float)x - radius, (float)y - radius, (float)z - radius);
            bounds.include((float)x + radius, (float)y + radius, (float)z + radius);
         }
      }
   }

   public static void auditBookBaseline(boolean legacy) {
      if (AUDITING) {
         bookBaseline = legacy;
      }
   }

   public static long bookDepthDraws() {
      return bookDepthDraws;
   }

   public static long bookDepthIndices() {
      return bookDepthIndices;
   }

   private static void countedBook(ExecuteInfo info) {
      if (AUDITING) {
         bookDepthDraws++;
         bookDepthIndices = bookDepthIndices + info.indexCount();
      }
   }

   @Nullable
   private static RenderTarget currentTarget() {
      return target;
   }

   static void registerPipelines(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(DEPTH_PIPELINE);
      event.registerPipeline(LINE_PIPELINE);
      event.registerPipeline(PACK_RGB);
      event.registerPipeline(PACK_RGBA);
   }

   static RenderType depthType(Identifier texture) {
      return surfaceType(texture, false);
   }

   static RenderType surfaceType(Identifier texture, boolean overhead) {
      return (overhead ? OVERHEAD_TYPES : DEPTH_TYPES)
         .computeIfAbsent(
            texture,
            id -> RenderType.create(
               "blockclover_character_outline_surface",
               RenderSetup.builder(overhead ? PortraitLighting.CUTOUT : DEPTH_PIPELINE)
                  .withTexture("Sampler0", id)
                  .useLightmap()
                  .useOverlay()
                  .setOutputTarget(OUTPUT)
                  .createRenderSetup()
            )
         );
   }

   static boolean wanted() {
      return CloverClientConfig.characterOutline() && CharacterRenderMode.get().outline && !disabled && (!packInUse || UNDER_PACKS && !renderingShadowPass());
   }

   static boolean submitsDepth() {
      return !packInUse && !CharacterRenderPath.get().batchedDepth;
   }

   private static RenderPipeline packDepthPipeline(@Nullable VertexFormat format) {
      return format != null && !format.equals(DefaultVertexFormat.ENTITY)
         ? PACK_DEPTH_PIPELINES.computeIfAbsent(format, f -> depthPipeline("pipeline/character_outline_depth_pack", f))
         : DEPTH_PIPELINE;
   }

   private static boolean isCharacterTexture(List<Texture> textures) {
      for (int i = 0; i < textures.size(); i++) {
         Texture texture = textures.get(i);
         if ("Sampler0".equals(texture.name())) {
            return CharacterGpuTextures.isCharacterTexture(texture.textureView());
         }
      }

      return false;
   }

   static void beginFrame() {
      boxes = 0;
      overflow = false;
      batchingDepth = false;
      bookDepthActive = false;
      clearDeferred();
      levelProjection = null;
      frameRect = null;
      packCompositeDrawn = false;
      packInUse = shaderPackInUse();
   }

   static boolean packInUse() {
      return packInUse;
   }

   public static void afterDraw(PreparedRenderType drawn, ExecuteInfo info) {
      boolean book = drawn.outputTarget() == CARRIED_BOOK;
      if (book
         ? bookDepthActive
         : batchingDepth
            && (drawn.pipeline() == RenderPipelines.ENTITY_CUTOUT_CULL || drawn.pipeline() == PortraitLighting.CUTOUT)
            && isCharacterTexture(drawn.textures())) {
         try {
            if (!book) {
               characterIndices = characterIndices + info.indexCount();
            }

            if (packInUse) {
               if (!renderingShadowPass()) {
                  CharacterOutline.Deferred slot;
                  if (deferredCount < DEFERRED.size()) {
                     slot = DEFERRED.get(deferredCount);
                  } else {
                     slot = new CharacterOutline.Deferred();
                     DEFERRED.add(slot);
                  }

                  slot.set(
                     packDepthPipeline(drawn.pipeline().getVertexFormatBinding(0)),
                     drawn.dynamicTransforms(),
                     drawn.scissorState(),
                     drawn.textures(),
                     info,
                     book
                  );
                  deferredCount++;
               }

               return;
            }

            new PreparedRenderType(drawn.pipeline(), OUTPUT, drawn.dynamicTransforms(), drawn.scissorState(), drawn.textures()).drawFromBuffer(info);
            batchedDepthDraws++;
            if (book) {
               countedBook(info);
            }
         } catch (RuntimeException var4) {
            batchingDepth = false;
            fail("drawing the batched outline depth", var4);
         }
      }
   }

   static void configure(double px) {
      pxSetting = (float)px;
   }

   @Nullable
   static CharacterOutlineBounds record() {
      if (!ensureTarget()) {
         return null;
      } else if (boxes >= 512) {
         overflow = true;
         return null;
      } else {
         CharacterOutlineBounds bounds = BOXES[boxes];
         if (bounds == null) {
            BOXES[boxes] = bounds = new CharacterOutlineBounds();
         }

         boxes++;
         bounds.reset();
         return bounds;
      }
   }

   private static boolean ensureTarget() {
      try {
         RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
         if (target == null) {
            target = new TextureTarget("Block Clover character outline", main.width, main.height, true, GpuFormat.RGBA8_UNORM);
         } else if (target.width != main.width || target.height != main.height) {
            target.resize(main.width, main.height);
         }

         return true;
      } catch (RuntimeException var1) {
         fail("making the outline target", var1);
         return false;
      }
   }

   static void onAfterOpaqueBlocks(AfterOpaqueBlocks event) {
      if ((boxes != 0 || overflow) && target != null && wanted()) {
         try {
            if (!packInUse) {
               RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(target.getDepthTexture(), 0.0);
            }

            batchingDepth = wanted() && !submitsDepth();
            bookDepthActive = !bookBaseline;
            levelProjection = RenderSystem.getProjectionMatrixBuffer();
         } catch (RuntimeException var2) {
            fail("clearing the outline depth", var2);
         }
      }
   }

   static void onAfterOpaqueFeatures(AfterOpaqueFeatures event) {
      bookDepthActive = false;
      if (packInUse) {
         batchingDepth = false;
      }
   }

   static void onAfterTranslucentFeatures(AfterTranslucentFeatures event) {
      if ((boxes != 0 || overflow) && target != null && wanted() && (!packInUse || deferredCount != 0)) {
         try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            float width = (float)CharacterOutlineRules.lineWidth(pxSetting, main.height);
            MATRIX.set(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix());
            frameRect = overflow
               ? new int[]{0, 0, main.width, main.height}
               : CharacterOutlineBounds.screenRect(BOXES, boxes, MATRIX, main.width, main.height, (int)Math.ceil(width) + 3);
            if (frameRect == null) {
               return;
            }

            GpuTexture depth = main.getDepthTexture();
            int w = depth.getWidth(0);
            int h = depth.getHeight(0);
            GpuDevice device = RenderSystem.getDevice();
            if (opaqueDepth == null || opaqueDepth.getWidth(0) != w || opaqueDepth.getHeight(0) != h || opaqueDepth.getFormat() != depth.getFormat()) {
               freeOpaqueDepth();
               opaqueDepth = device.createTexture(() -> "Block Clover pre-water depth", 13, depth.getFormat(), w, h, 1, 1);
               opaqueDepthView = device.createTextureView(opaqueDepth);
            }

            int right = (int)Math.ceil((double)(frameRect[0] + frameRect[2]) * w / main.width);
            int top = (int)Math.ceil((double)(frameRect[1] + frameRect[3]) * h / main.height);
            device.createCommandEncoder().copyTextureToTexture(depth, opaqueDepth, 0, 0, 0, 0, 0, right, top);
         } catch (RuntimeException var9) {
            fail("capturing opaque scene depth", var9);
         }
      }
   }

   public static void beforePackComposites(Object pipeline) {
      if (packInUse && !compositeUnavailable && frameRect != null && wanted()) {
         try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            if (irisSurface == null || !irisSurface.belongsTo(pipeline)) {
               if (irisSurface != null) {
                  irisSurface.close();
               }

               irisSurface = new IrisOutlineSurface(pipeline);
            }

            GpuTextureView scene = irisSurface.current(main.width, main.height);
            if (scene != null) {
               packCompositeDrawn = drawLines(main, scene, true);
            }
         } catch (RuntimeException | ReflectiveOperationException var3) {
            compositeUnavailable = true;
            BlockClover.LOGGER.warn("Iris composite scene unavailable, using the final character outline pass", var3);
         }
      }
   }

   static void onAfterLevel(AfterLevel event) {
      batchingDepth = false;
      if (!packCompositeDrawn && frameRect != null && wanted()) {
         try {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            drawLines(main, main.getColorTextureView(), false);
         } catch (RuntimeException var2) {
            fail("drawing the outline", var2);
         }
      } else {
         clearDeferred();
      }
   }

   private static boolean drawLines(RenderTarget main, GpuTextureView destination, boolean packScene) {
      GpuBufferSlice current = RenderSystem.getProjectionMatrixBuffer();
      GpuBufferSlice projection = packInUse && levelProjection != null ? levelProjection : current;
      if (projection != null && target != null && target.width == main.width && target.height == main.height) {
         float width = (float)CharacterOutlineRules.lineWidth(pxSetting, main.height);
         int[] rect = frameRect;
         if (rect == null || opaqueDepthView == null) {
            return false;
         } else {
            if (deferredCount > 0) {
               int maxQuadIndices = 0;

               for (int i = 0; i < deferredCount; i++) {
                  CharacterOutline.Deferred draw = DEFERRED.get(i);
                  PrimitiveTopology topo = draw.pipeline.getPrimitiveTopology();
                  int count = draw.info.indexCount();
                  if (topo == PrimitiveTopology.QUADS) {
                     if (count > maxQuadIndices) {
                        maxQuadIndices = count;
                     }
                  } else {
                     RenderSystem.getSequentialBuffer(topo).getBuffer(count);
                  }
               }

               if (maxQuadIndices > 0) {
                  RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxQuadIndices);
               }

               ProjectionType currentType = RenderSystem.getProjectionType();
               RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);

               try {
                  RenderPass pass = RenderSystem.getDevice()
                     .createCommandEncoder()
                     .createRenderPass(
                        () -> "Block Clover character outline depth",
                        target.getColorTextureView(),
                        Optional.empty(),
                        target.getDepthTextureView(),
                        packInUse ? OptionalDouble.of(0.0) : OptionalDouble.empty()
                     );

                  try {
                     RenderSystem.bindDefaultUniforms(pass);
                     RenderPipeline lastPipeline = null;
                     GpuBuffer lastVertex = null;
                     GpuBuffer lastIndex = null;
                     boolean scissorOn = false;
                     int sx = 0;
                     int sy = 0;
                     int sw = 0;
                     int sh = 0;

                     for (int ix = 0; ix < deferredCount; ix++) {
                        CharacterOutline.Deferred draw = DEFERRED.get(ix);
                        if (draw.pipeline != lastPipeline) {
                           pass.setPipeline(draw.pipeline);
                           lastPipeline = draw.pipeline;
                        }

                        ScissorState sc = draw.scissorState;
                        if (sc.enabled()) {
                           if (!scissorOn || sx != sc.x() || sy != sc.y() || sw != sc.width() || sh != sc.height()) {
                              pass.enableScissor(sc.x(), sc.y(), sc.width(), sc.height());
                              scissorOn = true;
                              sx = sc.x();
                              sy = sc.y();
                              sw = sc.width();
                              sh = sc.height();
                           }
                        } else if (scissorOn) {
                           pass.disableScissor();
                           scissorOn = false;
                        }

                        pass.setUniform("DynamicTransforms", draw.dynamicTransforms);
                        GpuBuffer vb = draw.info.vertexBuffer();
                        if (vb != lastVertex) {
                           pass.setVertexBuffer(0, vb.slice());
                           lastVertex = vb;
                        }

                        List<Texture> textures = draw.textures;
                        int t = 0;

                        for (int tn = textures.size(); t < tn; t++) {
                           Texture tex = textures.get(t);
                           pass.bindTexture(tex.name(), tex.textureView(), tex.sampler());
                        }

                        AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(draw.pipeline.getPrimitiveTopology());
                        GpuBuffer indexBuffer = indices.getBuffer(draw.info.indexCount());
                        if (indexBuffer != lastIndex) {
                           pass.setIndexBuffer(indexBuffer, indices.type());
                           lastIndex = indexBuffer;
                        }

                        pass.drawIndexed(draw.info.indexCount(), 1, 0, draw.info.baseVertex(), 0);
                        batchedDepthDraws++;
                        if (draw.book) {
                           countedBook(draw.info);
                        }
                     }
                  } catch (Throwable var39) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var36) {
                           var39.addSuppressed(var36);
                        }
                     }

                     throw var39;
                  }

                  if (pass != null) {
                     pass.close();
                  }
               } finally {
                  RenderSystem.setProjectionMatrix(current, currentType);
                  clearDeferred();
               }
            }

            if (uniforms == null) {
               uniforms = new MappableRingBuffer(() -> "Block Clover character outline", 130, 64);
            }

            Matrix4fc lens = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix;
            boolean zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
            MappedView view = uniforms.currentBuffer().map(false, true);

            try {
               Std140Builder.intoBuffer(view.data())
                  .putVec4(main.width, main.height, width, 0.03515625F)
                  .putVec4(zeroToOne ? 1.0F : 0.0F, 0.15F, packScene ? 1.0F : 0.0F, 0.0F)
                  .putVec4(lens.m00(), lens.m11(), lens.m22(), lens.m32());
            } catch (Throwable var38) {
               if (view != null) {
                  try {
                     view.close();
                  } catch (Throwable var35) {
                     var38.addSuppressed(var35);
                  }
               }

               throw var38;
            }

            if (view != null) {
               view.close();
            }

            if (packScene && packObserver != null) {
               observeScene(false, destination, main);
            }

            RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Block Clover character outline", destination, Optional.empty(), null, OptionalDouble.empty());

            try {
               pass.setPipeline(switch (destination.texture().getFormat()) {
                  case RG11B10_FLOAT -> PACK_RGB;
                  case RGBA16_FLOAT -> PACK_RGBA;
                  default -> LINE_PIPELINE;
               });
               RenderSystem.bindDefaultUniforms(pass);
               pass.setUniform("CharacterOutline", uniforms.currentBuffer());
               pass.bindTexture("CharacterColorSampler", target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
               pass.bindTexture("CharacterDepthSampler", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
               pass.bindTexture("MainDepthSampler", opaqueDepthView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
               pass.enableScissor(rect[0], rect[1], rect[2], rect[3]);
               pass.draw(3, 1, 0, 0);
            } catch (Throwable var37) {
               if (pass != null) {
                  try {
                     pass.close();
                  } catch (Throwable var34) {
                     var37.addSuppressed(var34);
                  }
               }

               throw var37;
            }

            if (pass != null) {
               pass.close();
            }

            uniforms.rotate();
            passes++;
            if (packScene && packObserver != null) {
               observeScene(true, destination, main);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static void observeScene(boolean after, GpuTextureView scene, RenderTarget main) {
      if (observationTarget == null) {
         observationTarget = new TextureTarget("Block Clover outline QA", main.width, main.height, false, GpuFormat.RGBA8_UNORM);
      } else if (observationTarget.width != main.width || observationTarget.height != main.height) {
         observationTarget.resize(main.width, main.height);
      }

      RenderPass pass = RenderSystem.getDevice()
         .createCommandEncoder()
         .createRenderPass(() -> "Character outline QA readback", observationTarget.getColorTextureView(), Optional.empty(), null, OptionalDouble.empty());

      try {
         pass.setPipeline(RenderPipelines.TRACY_BLIT);
         RenderSystem.bindDefaultUniforms(pass);
         pass.bindTexture("InSampler", scene, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
         pass.draw(3, 1, 0, 0);
      } catch (Throwable var7) {
         if (pass != null) {
            try {
               pass.close();
            } catch (Throwable var6) {
               var7.addSuppressed(var6);
            }
         }

         throw var7;
      }

      if (pass != null) {
         pass.close();
      }

      packObserver.accept(after, observationTarget);
   }

   public static boolean shaderPackInUse() {
      resolveIris();
      if (irisShaderPackInUse == null) {
         return false;
      } else {
         try {
            return (boolean)irisShaderPackInUse.invokeExact();
         } catch (Throwable var1) {
            return true;
         }
      }
   }

   public static boolean renderingShadowPass() {
      resolveIris();
      if (irisShadowPass == null) {
         return false;
      } else {
         try {
            return (boolean)irisShadowPass.invokeExact();
         } catch (Throwable var1) {
            return false;
         }
      }
   }

   private static void resolveIris() {
      if (!irisLooked) {
         irisLooked = true;
         if (ModList.get().isLoaded("iris")) {
            try {
               Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
               Object instance = api.getMethod("getInstance").invoke(null);
               irisShaderPackInUse = MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
               irisShadowPass = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).bindTo(instance);
            } catch (RuntimeException | ReflectiveOperationException var2) {
               BlockClover.LOGGER.warn("Character outline: Iris is loaded but its API could not be read; a pack counts as in use", var2);
               if (irisShaderPackInUse == null) {
                  irisShaderPackInUse = MethodHandles.constant(boolean.class, true);
               }
            }
         }
      }
   }

   static void free() {
      if (irisSurface != null) {
         irisSurface.close();
      }

      irisSurface = null;
      compositeUnavailable = false;
      if (observationTarget != null) {
         observationTarget.destroyBuffers();
      }

      observationTarget = null;
      freeOpaqueDepth();
      frameRect = null;
      if (target != null) {
         target.destroyBuffers();
         target = null;
      }

      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }

      boxes = 0;
      clearDeferred();
      DEFERRED.clear();
      levelProjection = null;
   }

   private static void freeOpaqueDepth() {
      if (opaqueDepthView != null) {
         opaqueDepthView.close();
         opaqueDepthView = null;
      }

      if (opaqueDepth != null) {
         opaqueDepth.close();
         opaqueDepth = null;
      }
   }

   private static void fail(String what, Exception exception) {
      if (!disabled) {
         disabled = true;
         BlockClover.LOGGER.error("Character outline: failed {}; the outline is off for this session", what, exception);
      }
   }

   static long passes() {
      return passes;
   }

   static long batchedDepthDraws() {
      return batchedDepthDraws;
   }

   static boolean disabled() {
      return disabled;
   }

   private static final class Deferred {
      RenderPipeline pipeline;
      GpuBufferSlice dynamicTransforms;
      ScissorState scissorState;
      List<Texture> textures;
      ExecuteInfo info;
      boolean book;

      void set(RenderPipeline pipeline, GpuBufferSlice dynamicTransforms, ScissorState scissorState, List<Texture> textures, ExecuteInfo info, boolean book) {
         this.pipeline = pipeline;
         this.dynamicTransforms = dynamicTransforms;
         this.scissorState = scissorState;
         this.textures = textures;
         this.info = info;
         this.book = book;
      }

      void clear() {
         this.pipeline = null;
         this.dynamicTransforms = null;
         this.scissorState = null;
         this.textures = null;
         this.info = null;
         this.book = false;
      }
   }
}
