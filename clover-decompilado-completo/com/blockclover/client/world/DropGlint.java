package com.blockclover.client.world;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverSounds;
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
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class DropGlint {
   private static final int MAX_DROPS = 64;
   private static final int LAND_BY = 40;
   private static final int UNSEEN = 200;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("Shape", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Extra", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Tint", GpuFormat.RGBA32_FLOAT)
      .build();
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/drop_glint"))
      .withVertexShader(BlockClover.id("core/drop_glint"))
      .withFragmentShader(BlockClover.id("core/drop_glint"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("CloverVfx", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA)), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .build();
   private static final DropGlintMotion.Config CONFIG = DropGlintMotion.Config.load();
   private static final Map<Integer, DropGlint.Drop> DROPS = new HashMap<>();
   private static final List<String> LANDINGS = new ArrayList<>();
   private static final Matrix4f MATRIX = new Matrix4f();
   private static final float[] DATA = new float[13056];
   @Nullable
   private static MappableRingBuffer vertices;
   @Nullable
   private static MappableRingBuffer uniforms;
   private static boolean disabled;
   private static int lastQuads;

   private DropGlint() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(event -> event.registerPipeline(PIPELINE));
      QuestClientModel.listen(
         new QuestClientModel.Listener() {
            @Override
            public void notice(QuestState.Notice n) {
               Minecraft mc = Minecraft.getInstance();
               if (n.kind().equals("drop_spawned")
                  && n.key() != null
                  && mc.level != null
                  && DropGlint.DROPS.size() < 64
                  && !DropGlint.DROPS.containsKey((int)n.amount())) {
                  DropGlint.DROPS.put((int)n.amount(), new DropGlint.Drop(n.key(), n.level() == 1, mc.level.getGameTime()));
               }
            }
         }
      );
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide()) {
            DROPS.remove(event.getEntity().getId());
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> tick());
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, DropGlint::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> clear());
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !mc.isPaused() && !DROPS.isEmpty()) {
         long now = mc.level.getGameTime();
         DROPS.entrySet()
            .removeIf(
               entry -> {
                  DropGlint.Drop d = entry.getValue();
                  Entity entity = mc.level.getEntity(entry.getKey());
                  if (entity instanceof ItemEntity item) {
                     if (Double.isNaN(d.seen)) {
                        d.seen = now;
                     }

                     if (Double.isNaN(d.landed)) {
                        if (!d.fresh) {
                           d.landed = now - 4.0 * CONFIG.landTicks();
                        } else if (item.onGround() || now - d.noticed > 40L) {
                           d.landed = now;
                           if (LANDINGS.size() >= 256) {
                              LANDINGS.remove(0);
                           }

                           LANDINGS.add(d.item + "#" + entry.getKey() + "@" + now);
                           mc.level
                              .playLocalSound(
                                 item.getX(), item.getY(), item.getZ(), (SoundEvent)CloverSounds.DROP_LAND.get(), SoundSource.NEUTRAL, 1.0F, 1.0F, false
                              );
                        }
                     }

                     if ((now + entry.getKey().intValue()) % 10L == 0L || d.seen == now) {
                        d.light = light(mc, mc.level, item);
                     }

                     return false;
                  } else {
                     return entity != null || now - d.noticed > 200L;
                  }
               }
            );
      }
   }

   private static float light(Minecraft mc, ClientLevel level, ItemEntity item) {
      BlockPos at = BlockPos.containing(item.getX(), item.getY() + 0.5, item.getZ());
      float day = (Float)mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1.0F);
      return Mth.clamp(Math.max(level.getBrightness(LightLayer.BLOCK, at) / 15.0F, level.getBrightness(LightLayer.SKY, at) / 15.0F * day), 0.0F, 1.0F);
   }

   private static void onAfterLevel(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      lastQuads = 0;
      if (!DROPS.isEmpty() && !disabled && mc.level != null) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double now = (double)mc.level.getGameTime() + partial;
         Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
         int at = 0;

         for (Entry<Integer, DropGlint.Drop> entry : DROPS.entrySet()) {
            DropGlint.Drop d = entry.getValue();
            if (!Double.isNaN(d.seen) && mc.level.getEntity(entry.getKey()) instanceof ItemEntity item) {
               Vec3 p = item.getPosition(partial).subtract(cam);
               if (p.lengthSqr() < CONFIG.hide() * CONFIG.hide()) {
                  at = DropGlintMotion.write(
                     CONFIG,
                     DATA,
                     at,
                     p.x,
                     p.y,
                     p.z,
                     Double.isNaN(d.landed) ? -1.0 : now - d.landed,
                     now,
                     entry.getKey(),
                     d.rgb,
                     d.light,
                     Math.min(1.0, (now - d.seen) / 4.0)
                  );
               }
            }
         }

         if (at != 0) {
            try {
               draw(mc, event, at);
               lastQuads = at / 68;
            } catch (RuntimeException var12) {
               disabled = true;
               BlockClover.LOGGER.error("Drop glint: drawing failed; it is off for this session", var12);
            }
         }
      }
   }

   private static void draw(Minecraft mc, AfterLevel event, int floats) {
      RenderTarget main = mc.gameRenderer.mainRenderTarget();
      if (main.getColorTextureView() != null && main.getDepthTextureView() != null) {
         if (vertices == null) {
            vertices = new MappableRingBuffer(() -> "Block Clover drop glint", 34, DATA.length * 4);
            uniforms = new MappableRingBuffer(() -> "Block Clover drop glint matrix", 130, 80);
         }

         GpuBuffer vb = vertices.currentBuffer();
         GpuBuffer ubo = uniforms.currentBuffer();
         MappedView mapped = vb.map(false, true);

         try {
            mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer().put(DATA, 0, floats);
         } catch (Throwable var17) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var14) {
                  var17.addSuppressed(var14);
               }
            }

            throw var17;
         }

         if (mapped != null) {
            mapped.close();
         }

         mapped = ubo.map(false, true);

         try {
            Std140Builder.intoBuffer(mapped.data())
               .putMat4f(MATRIX.set(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix()))
               .putVec4(RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1.0F : 0.0F, 0.0F, 0.0F, 0.0F);
         } catch (Throwable var16) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var13) {
                  var16.addSuppressed(var13);
               }
            }

            throw var16;
         }

         if (mapped != null) {
            mapped.close();
         }

         int quads = floats / 68;
         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         GpuBuffer indexBuffer = indices.getBuffer(quads * 6);
         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Block Clover drop glint", main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty());

         try {
            pass.setPipeline(PIPELINE);
            pass.setUniform("CloverVfx", ubo);
            pass.setVertexBuffer(0, vb.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.drawIndexed(quads * 6, 1, 0, 0, 0);
         } catch (Throwable var15) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var12) {
                  var15.addSuppressed(var12);
               }
            }

            throw var15;
         }

         if (pass != null) {
            pass.close();
         }

         vertices.rotate();
         uniforms.rotate();
      }
   }

   private static void clear() {
      DROPS.clear();
      if (vertices != null) {
         vertices.close();
         vertices = null;
      }

      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }

   public static List<String> tracked() {
      return DROPS.entrySet().stream().map(e -> e.getValue().item + "#" + e.getKey() + (Double.isNaN(e.getValue().landed) ? " flying" : " landed")).toList();
   }

   public static List<String> landings() {
      return List.copyOf(LANDINGS);
   }

   public static int lastQuads() {
      return lastQuads;
   }

   public static float lightOf(int entityId) {
      DropGlint.Drop d = DROPS.get(entityId);
      return d == null ? -1.0F : d.light;
   }

   public static boolean failed() {
      return disabled;
   }

   private static final class Drop {
      final String item;
      final float[] rgb;
      final boolean fresh;
      final long noticed;
      double landed = Double.NaN;
      double seen = Double.NaN;
      float light = 1.0F;

      Drop(String item, boolean fresh, long noticed) {
         this.item = item;
         this.rgb = DropGlintMotion.tint(DropGlint.CONFIG, item);
         this.fresh = fresh;
         this.noticed = noticed;
      }
   }
}
