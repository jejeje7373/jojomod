package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.CloverFirstDungeon;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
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
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.BlendOp;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryUtil;

public final class CloverDungeonAmbient {
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("Axis", GpuFormat.RGB32_FLOAT)
      .addAttribute("Course", GpuFormat.RGBA32_FLOAT)
      .build();
   private static final BindGroupLayout LAYOUT = BindGroupLayout.builder().withUniform("DungeonFrame", UniformType.UNIFORM_BUFFER).build();
   private static final BlendFunction MAX = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendOp.MAX, BlendFactor.ONE, BlendFactor.ONE, BlendOp.MAX);
   private static final RenderPipeline[] PIPES = new RenderPipeline[]{
      pipeline("wet_masonry", "dungeon_water", null, null, true),
      pipeline("wet_pool", "dungeon_water", null, BlendFunction.TRANSLUCENT, false),
      pipeline("falling_water", "dungeon_water", null, BlendFunction.TRANSLUCENT, false),
      pipeline("wandering_motes", "dungeon_sprite", "MOTE", BlendFunction.ADDITIVE, false),
      pipeline("struck_glints", "dungeon_sprite", "GLINT", BlendFunction.ADDITIVE, false),
      pipeline("gold_fringe", "dungeon_sprite", "SPILL", MAX, false)
   };
   private static final RenderPipeline OVER = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/dungeon_gold_over"))
      .withVertexShader("core/screenquad")
      .withFragmentShader("core/blit_screen")
      .withBindGroupLayout(BindGroupLayout.builder().withSampler("InSampler").build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.ADDITIVE), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static volatile CloverDungeonAmbientData source;
   private static final ArrayList<CloverDungeonAmbient.Resident> residents = new ArrayList<>();
   private static final ArrayList<CloverDungeonAmbient.Resident> visible = new ArrayList<>();
   private static final int[] drawn = new int[6];
   private static final Matrix4f localView = new Matrix4f();
   private static final Matrix4f clip = new Matrix4f();
   private static final FrustumIntersection frustum = new FrustumIntersection();
   private static final Set<Block> gold = Collections.newSetFromMap(new IdentityHashMap<>());
   private static final Block[] wet = new Block[7];
   private static final MutableBlockPos owner = new MutableBlockPos();
   private static final Optional<Vector4fc> BLACK = Optional.of(new Vector4f());
   private static MappableRingBuffer frames;
   private static TextureTarget mask;
   private static double fixed = -1.0;
   private static long epoch;
   private static boolean active;

   private CloverDungeonAmbient() {
   }

   private static RenderPipeline pipeline(String id, String shader, String define, BlendFunction blend, boolean write) {
      Builder b = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id("pipeline/dungeon_" + id))
         .withVertexShader(BlockClover.id("core/" + shader))
         .withFragmentShader(BlockClover.id("core/" + shader))
         .withBindGroupLayout(LAYOUT)
         .withVertexBinding(0, FORMAT)
         .withPrimitiveTopology(PrimitiveTopology.QUADS)
         .withCull(shader.equals("dungeon_water"))
         .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, write))
         .withColorTargetState(new ColorTargetState(Optional.ofNullable(blend), GpuFormat.RGBA8_UNORM, 7));
      if (define != null) {
         b.withShaderDefine(define);
      }

      return b.build();
   }

   public static void register(IEventBus bus) {
      bus.addListener(RegisterRenderPipelinesEvent.class, e -> {
         for (RenderPipeline p : PIPES) {
            e.registerPipeline(p);
         }

         e.registerPipeline(OVER);
      });
      bus.addListener(
         AddClientReloadListenersEvent.class,
         e -> e.addListener(
            BlockClover.id("first_dungeon_ambient"),
            new SimplePreparableReloadListener<CloverDungeonAmbientData>() {
               protected CloverDungeonAmbientData prepare(ResourceManager manager, ProfilerFiller profiler) {
                  try {
                     CloverDungeonAmbientData var4;
                     try (InputStream input = manager.open(BlockClover.id("world/first_dungeon_ambient.bin.gz"))) {
                        var4 = new CloverDungeonAmbientData(input);
                     }

                     return var4;
                  } catch (IOException var8) {
                     throw new UncheckedIOException(var8);
                  }
               }

               protected void apply(CloverDungeonAmbientData data, ResourceManager manager, ProfilerFiller profiler) {
                  CloverDungeonAmbient.close();
                  CloverDungeonAmbient.residents.clear();

                  for (CloverDungeonAmbientData.Batch b : data.batches) {
                     CloverDungeonAmbient.residents.add(new CloverDungeonAmbient.Resident(b));
                  }

                  CloverDungeonAmbient.source = data;

                  for (int i = 1; i < CloverDungeonAmbient.wet.length; i++) {
                     CloverDungeonAmbient.wet[i] = (Block)CloverBlocks.BY_ID.get(CloverDungeonAmbientData.WET_IDS[i]).get();
                  }

                  CloverDungeonAmbient.gold.clear();

                  for (String id : List.of(
                     "dungeon_coins",
                     "dungeon_coin_pile",
                     "dungeon_coin_stack",
                     "dungeon_spilled_coins",
                     "dungeon_bullion",
                     "dungeon_ingot_stack",
                     "dungeon_ingot_stack_slab"
                  )) {
                     DeferredBlock<Block> block = CloverBlocks.BY_ID.get(id);
                     if (block != null) {
                        CloverDungeonAmbient.gold.add((Block)block.get());
                     }
                  }
               }
            }
         )
      );
      bus.addListener(ModifyBakingResult.class, e -> {
         Block waterfall = (Block)CloverBlocks.BY_ID.get("dungeon_waterfall").get();
         e.getBakingResult().blockStateModels().replaceAll((state, model) -> (BlockStateModel)(state.is(waterfall) ? new DelegateBlockStateModel(model) {
            public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState statex, RandomSource random, List<BlockStateModelPart> parts) {
               if (level == BlockAndTintGetter.EMPTY || !CloverDungeonAmbient.managed(pos, 6)) {
                  this.delegate.collectParts(level, pos, statex, random, parts);
               }
            }
         } : model));
      });
      NeoForge.EVENT_BUS.addListener(CloverDungeonAmbient::render);
      NeoForge.EVENT_BUS.addListener(CloverDungeonHorizon::tint);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> close());
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            close();
         }
      });
   }

   public static boolean managed(BlockPos p, int kind) {
      CloverDungeonAmbientData s = source;
      if (s == null) {
         return false;
      } else {
         int key = CloverDungeonAmbientData.key(p);
         if (key < 0) {
            return false;
         } else {
            ClientLevel level = Minecraft.getInstance().level;
            return level != null && level.dimension() == HageWorld.LEVEL && s.wet(key) == kind;
         }
      }
   }

   public static void changed(BlockPos p) {
      if (active && CloverDungeonAmbientData.key(p) >= 0) {
         int cx = p.getX() >> 4;
         int cz = p.getZ() >> 4;

         for (CloverDungeonAmbient.Resident resident : residents) {
            if (resident.batch.cx == cx && resident.batch.cz == cz) {
               resident.dirty = true;
            }
         }
      }
   }

   private static void render(AfterLevel e) {
      Arrays.fill(drawn, 0);
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (source != null && level != null && level.dimension() == HageWorld.LEVEL) {
         CameraRenderState cam = e.getLevelRenderState().cameraRenderState;
         double u = CloverFirstDungeon.ORIGIN_Z - cam.pos.z;
         double v = cam.pos.x - CloverFirstDungeon.ORIGIN_X;
         double height = cam.pos.y - CloverFirstDungeon.ORIGIN_Y;
         if (!(u < -60.0) && !(u > 240.0) && !(v < -60.0) && !(v > 410.0) && !(height < -110.0) && !(height > 50.0)) {
            RenderTarget target = mc.gameRenderer.mainRenderTarget();
            if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
               if (!active) {
                  epoch = level.getGameTime();
                  active = true;
               }

               localView.set(e.getModelViewMatrix()).translate((float)(-v), (float)(-height), (float)u).rotateY((float) (Math.PI / 2));
               frustum.set(clip.set(cam.projectionMatrix).mul(localView));
               boolean inTreasury = u >= 55.0 && u <= 121.0 && v >= 257.0 && v <= 343.0 && height >= -56.0 && height <= -2.0;
               FogData fog = cam.fogData;
               float fogEnd = CloverDungeonHorizon.inHall(u, height, v) ? fog.renderDistanceEnd : 0.0F;
               visible.clear();
               int maxIndices = 0;

               for (CloverDungeonAmbient.Resident r : residents) {
                  CloverDungeonAmbientData.Batch b = r.batch;
                  if ((b.type != 5 && b.type != 4 || inTreasury)
                     && frustum.testAab(b.x0, b.y0, b.z0, b.x1, b.y1, b.z1)
                     && (!(fogEnd > 0.0F) || !CloverDungeonHorizon.beyond(u, height, v, fogEnd, b.x0, b.y0, b.z0, b.x1, b.y1, b.z1))) {
                     LevelChunk chunk = level.getChunkSource().getChunkNow(b.cx, b.cz);
                     if (chunk == null) {
                        if (r.chunk != null) {
                           r.release();
                        }
                     } else {
                        r.prepare(chunk);
                        if (r.buffer != null) {
                           visible.add(r);
                           drawn[b.type] = drawn[b.type] + r.samples;
                           maxIndices = Math.max(maxIndices, r.indexCount());
                        }
                     }
                  }
               }

               if (!visible.isEmpty()) {
                  AutoStorageIndexBuffer sequential = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
                  GpuBuffer indices = sequential.getBuffer(maxIndices);
                  if (frames == null) {
                     frames = new MappableRingBuffer(() -> "First Dungeon local frame", 130, 176);
                  }

                  GpuBuffer frame = frames.currentBuffer();
                  float t = fixed >= 0.0
                     ? (float)fixed
                     : ((float)(level.getGameTime() - epoch) + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) / 20.0F;
                  MappedView map = frame.map(false, true);

                  try {
                     Std140Builder.intoBuffer(map.data())
                        .putMat4f(cam.projectionMatrix)
                        .putMat4f(localView)
                        .putVec4(t, target.width, target.height, fog.renderDistanceStart)
                        .putVec4((float)u, (float)height, (float)v, fogEnd)
                        .putVec4(fog.color);
                  } catch (Throwable var29) {
                     if (map != null) {
                        try {
                           map.close();
                        } catch (Throwable var27) {
                           var29.addSuppressed(var27);
                        }
                     }

                     throw var29;
                  }

                  if (map != null) {
                     map.close();
                  }

                  CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
                  RenderPass pass = encoder.createRenderPass(
                     () -> "First Dungeon water and particles",
                     target.getColorTextureView(),
                     Optional.empty(),
                     target.getDepthTextureView(),
                     OptionalDouble.empty()
                  );

                  try {
                     for (CloverDungeonAmbient.Resident rx : visible) {
                        if (rx.batch.type != 5) {
                           draw(pass, rx, indices, sequential.type(), frame);
                        }
                     }
                  } catch (Throwable var31) {
                     if (pass != null) {
                        try {
                           pass.close();
                        } catch (Throwable var26) {
                           var31.addSuppressed(var26);
                        }
                     }

                     throw var31;
                  }

                  if (pass != null) {
                     pass.close();
                  }

                  if (drawn[5] > 0) {
                     if (mask == null) {
                        mask = new TextureTarget("First Dungeon gold fringe", target.width, target.height, false, GpuFormat.RGBA8_UNORM);
                     } else if (mask.width != target.width || mask.height != target.height) {
                        mask.resize(target.width, target.height);
                     }

                     pass = encoder.createRenderPass(
                        () -> "First Dungeon exposed gold", mask.getColorTextureView(), BLACK, target.getDepthTextureView(), OptionalDouble.empty()
                     );

                     try {
                        for (CloverDungeonAmbient.Resident rxx : visible) {
                           if (rxx.batch.type == 5) {
                              draw(pass, rxx, indices, sequential.type(), frame);
                           }
                        }
                     } catch (Throwable var30) {
                        if (pass != null) {
                           try {
                              pass.close();
                           } catch (Throwable var25) {
                              var30.addSuppressed(var25);
                           }
                        }

                        throw var30;
                     }

                     if (pass != null) {
                        pass.close();
                     }

                     GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                     RenderPass passx = encoder.createRenderPass(
                        () -> "First Dungeon gold spill", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
                     );

                     try {
                        passx.setPipeline(OVER);
                        passx.bindTexture("InSampler", mask.getColorTextureView(), sampler);
                        passx.draw(3, 1, 0, 0);
                     } catch (Throwable var28) {
                        if (passx != null) {
                           try {
                              passx.close();
                           } catch (Throwable var24) {
                              var28.addSuppressed(var24);
                           }
                        }

                        throw var28;
                     }

                     if (passx != null) {
                        passx.close();
                     }
                  }

                  frames.rotate();
               }
            }
         } else {
            if (active) {
               close();
            }
         }
      }
   }

   private static void draw(RenderPass pass, CloverDungeonAmbient.Resident r, GpuBuffer indices, IndexType format, GpuBuffer frame) {
      pass.setPipeline(PIPES[r.batch.type]);
      pass.setUniform("DungeonFrame", frame);
      pass.setVertexBuffer(0, r.buffer.slice());
      pass.setIndexBuffer(indices, format);
      pass.drawIndexed(r.indexCount(), 1, 0, 0, 0);
   }

   private static void close() {
      for (CloverDungeonAmbient.Resident r : residents) {
         r.release();
      }

      if (mask != null) {
         mask.destroyBuffers();
         mask = null;
      }

      if (frames != null) {
         frames.close();
         frames = null;
      }

      visible.clear();
      Arrays.fill(drawn, 0);
      active = false;
      fixed = -1.0;
   }

   public static CloverDungeonAmbient.Stats stats() {
      CloverDungeonAmbientData s = source;
      return s == null
         ? new CloverDungeonAmbient.Stats(0, 0, 0, 0, 0, 0, 0, 0, 0)
         : new CloverDungeonAmbient.Stats(
            s.counts[0] + s.counts[1] + s.counts[2],
            s.falls,
            s.counts[3],
            s.counts[4],
            s.counts[5],
            drawn[0] + drawn[1] + drawn[2],
            drawn[3],
            drawn[4],
            drawn[5] * 3
         );
   }

   public static void setQaClock(double seconds) {
      if (Boolean.getBoolean("blockclover.clientAudit")) {
         fixed = seconds;
      }
   }

   private static final class Resident {
      final CloverDungeonAmbientData.Batch batch;
      GpuBuffer buffer;
      LevelChunk chunk;
      boolean dirty = true;
      int samples;

      Resident(CloverDungeonAmbientData.Batch batch) {
         this.batch = batch;
      }

      void release() {
         if (this.buffer != null) {
            this.buffer.close();
         }

         this.buffer = null;
         this.chunk = null;
         this.dirty = true;
         this.samples = 0;
      }

      void prepare(LevelChunk current) {
         if (current != this.chunk || this.dirty) {
            this.release();
            this.chunk = current;
            this.dirty = false;
            int type = this.batch.type;
            int outQuads = type == 5 ? 3 : 1;
            ByteBuffer packed = MemoryUtil.memAlloc(this.batch.size * outQuads * 4 * 40).order(ByteOrder.nativeOrder());

            try {
               int previous = -1;
               boolean present = false;

               for (int i = 0; i < this.batch.size; i++) {
                  int offset = this.batch.offsets[i];
                  int key = CloverDungeonAmbient.source.data.getInt(offset);
                  if (key != previous) {
                     int x = CloverDungeonAmbientData.x(key);
                     int y = CloverDungeonAmbientData.y(key);
                     int z = CloverDungeonAmbientData.z(key);
                     CloverDungeonAmbient.owner.set(CloverFirstDungeon.ORIGIN_X + z, CloverFirstDungeon.ORIGIN_Y + y, CloverFirstDungeon.ORIGIN_Z - 1 - x);
                     BlockState state = current.getBlockState(CloverDungeonAmbient.owner);
                     if (type > 2) {
                        present = type == 3 ? state.isAir() : CloverDungeonAmbient.gold.contains(state.getBlock());
                     } else {
                        int id = CloverDungeonAmbient.source.wet(key);
                        present = id == 7 ? state.getFluidState().is(Fluids.WATER) : id > 0 && state.is(CloverDungeonAmbient.wet[id]);
                     }

                     previous = key;
                  }

                  if (present) {
                     this.samples++;

                     for (int v = 0; v < 4 * outQuads; v++) {
                        int from = offset + 4 + (type <= 2 ? v : 0) * 40;
                        if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
                           packed.put(CloverDungeonAmbient.source.data.array(), from, 40);
                        } else {
                           for (int c = 0; c < 40; c += 4) {
                              packed.putFloat(CloverDungeonAmbient.source.data.getFloat(from + c));
                           }
                        }
                     }
                  }
               }

               if (this.samples > 0) {
                  this.buffer = RenderSystem.getDevice().createBuffer(() -> "First Dungeon room batch", 32, packed.flip());
               }
            } finally {
               MemoryUtil.memFree(packed);
            }
         }
      }

      int indexCount() {
         return this.samples * (this.batch.type == 5 ? 18 : 6);
      }
   }

   public record Stats(int waterFaces, int falls, int motes, int glints, int haloSources, int lastWaterQuads, int lastMotes, int lastGlints, int lastHaloSlices) {
   }
}
