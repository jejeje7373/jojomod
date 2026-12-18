package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.worldevent.FieldBoundary;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.WarningMotion;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.network.CloverSekkeEventPayload;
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
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class ClientTells {
   private static final double CELL = 0.5;
   private static final int MAX = 48;
   private static final int MAX_CELLS = 4096;
   private static final int MAX_ALL = 16384;
   private static final int FADE_IN = 3;
   private static final int STAY = 5;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("Shape", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Life", GpuFormat.RG32_FLOAT)
      .build();
   private static final int BYTES_PER_QUAD = FORMAT.getVertexSize() * 4;
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/combat_tell"))
      .withVertexShader(BlockClover.id("core/combat_tell"))
      .withFragmentShader(BlockClover.id("core/combat_tell"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("CloverVfx", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
      .withCull(false)
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .build();
   private static final double[] EMPTY_CELLS = new double[0];
   private static final ClientTells.Warnings WARNINGS = new ClientTells.Warnings();
   private static final List<ClientTells.Tell> TELLS = new ArrayList<>();
   private static final List<ClientTells.Tell> FRAME = new ArrayList<>();
   private static final Matrix4f MATRIX = new Matrix4f();
   @Nullable
   private static MappableRingBuffer vertices;
   @Nullable
   private static MappableRingBuffer viewProj;
   private static int capacity;
   private static boolean disabled;
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static int auditPeakFallbacks;

   public static int auditPeakFallbacks() {
      return auditPeakFallbacks;
   }

   @Nullable
   public static Vec3 auditMovingCentre(int caster) {
      for (ClientTells.Tell t : TELLS) {
         if (t.payload().caster() == caster && t.moving && !t.airborne) {
            return t.drawnShape.origin();
         }
      }

      return null;
   }

   public static boolean auditWarning(int caster, long now) {
      if (disabled) {
         return false;
      } else {
         ClientTells.Warnings.Warning authored = WARNINGS.byCaster.get(caster);
         return authored != null && now >= authored.payload.startTick() && now < authored.payload.startTick() + authored.payload.ticks()
            ? true
            : TELLS.stream()
               .anyMatch(
                  t -> t.payload().caster() == caster
                     && (t.moving || t.airborne || t.cells().length > 0)
                     && t.age(now) >= 0.0
                     && t.age(now) < t.payload().duration()
               );
      }
   }

   public static long auditCircles(int caster, long now, int holdTicks) {
      return disabled
         ? 0L
         : TELLS.stream()
            .filter(
               t -> t.payload().caster() == caster
                  && !t.moving
                  && t.cells().length > 0
                  && t.payload().shape().kind() == TellShape.Kind.CIRCLE
                  && t.payload().holdTicks() == holdTicks
                  && t.age(now) >= 0.0
                  && t.age(now) < t.payload().duration()
            )
            .map(t -> t.payload().shape())
            .distinct()
            .count();
   }

   private ClientTells() {
   }

   static void register(IEventBus modBus) {
      modBus.addListener(ClientTells::pipelines);
      NeoForge.EVENT_BUS.addListener(ClientTells::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> clear());
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   private static void pipelines(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PIPELINE);
   }

   static void receive(TellPayload payload) {
      receive(payload, null);
   }

   public static void sekke(CloverSekkeEventPayload event) {
      if (event.move().equals("sekke_magnum_cannonball")) {
         ClientTells.Shot key = new ClientTells.Shot(event.casterId(), event.start(), event.index());
         if (event.event().equals("body") || event.event().equals("expired")) {
            TELLS.removeIf(t -> key.equals(t.shot));
         } else if (event.event().equals("footprint")) {
            CloverSekkeKit.Splash splash = CloverSekkeKit.page(event.move()).splash();
            int ticks = event.path().size() - 1;
            ClientLevel level = Minecraft.getInstance().level;
            if (ticks > 0 && level != null && level.getGameTime() <= event.tick() + ticks) {
               receive(
                  new TellPayload(
                     event.casterId(), TellShape.circle(event.pos(), event.index() == 7 ? splash.lobRadius() : splash.radius()), event.tick() - 1L, ticks
                  ),
                  key
               );
            }
         }
      }
   }

   private static void receive(TellPayload payload, @Nullable ClientTells.Shot shot) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && (mc.player == null || payload.caster() != mc.player.getId()) && !ClientFightGroups.hasGhost(payload.caster())) {
         store(mc, payload, shot);
      }
   }

   public static void qaObserverTell(int caster, @Nullable TellPayload tell) {
      Minecraft mc = Minecraft.getInstance();
      if (Boolean.getBoolean("blockclover.clientAudit") && mc.player != null && mc.player.getId() == caster) {
         conceal(caster);
         if (tell != null && tell.caster() == caster && mc.level != null && mc.getCameraEntity() != mc.player) {
            store(mc, tell, null);
         }
      }
   }

   static boolean cacheNeedsReset(long lastTick, long tick, int count) {
      return lastTick == Long.MIN_VALUE || tick < lastTick || tick - lastTick >= 10L || count > 1920;
   }

   static double shapeSize(TellShape s) {
      return s.kind() == TellShape.Kind.CIRCLE ? s.radius() : s.length();
   }

   static double shapeSize2(TellShape s) {
      return switch (s.kind()) {
         case CIRCLE -> s.length();
         case LINE -> s.radius();
         case CONE -> s.halfAngle();
      };
   }

   static TellShape shapeFromState(TellShape.Kind kind, WarningMotion.State st) {
      Vec3 origin = new Vec3(st.x(), st.y(), st.z());

      return switch (kind) {
         case CIRCLE -> new TellShape(TellShape.Kind.CIRCLE, origin, (float)st.yaw(), st.size2(), st.size(), 0.0);
         case LINE -> new TellShape(TellShape.Kind.LINE, origin, (float)st.yaw(), st.size(), st.size2(), 0.0);
         case CONE -> new TellShape(TellShape.Kind.CONE, origin, (float)st.yaw(), st.size(), 0.0, st.size2());
      };
   }

   private static void store(Minecraft mc, TellPayload payload, @Nullable ClientTells.Shot shot) {
      if (payload.ticks() == 0) {
         WARNINGS.byCaster.remove(payload.caster());
         Iterator<ClientTells.Tell> it = TELLS.iterator();

         while (it.hasNext()) {
            ClientTells.Tell t = it.next();
            if (t.shot == null && t.payload().caster() == payload.caster()) {
               ClientWarnings.drop(t.payload().caster(), t.rawStartTick, "tell");
               it.remove();
            }
         }
      } else {
         long now = mc.level.getGameTime();
         long rawStart = payload.startTick();
         long start = Math.clamp(rawStart, now - 200L, now + 3L);
         if (payload.authored() != null) {
            if (now < start + payload.ticks()) {
               WARNINGS.put(new TellPayload(payload.caster(), payload.shape(), start, payload.ticks(), payload.authored()));
            }
         } else {
            TellPayload stored = new TellPayload(
               payload.caster(),
               payload.shape(),
               start,
               payload.ticks(),
               null,
               payload.holdTicks(),
               payload.sampleTick(),
               payload.lockTick(),
               payload.locked(),
               payload.airborne()
            );
            double arrive = ClientWarnings.now();
            if (shot == null) {
               for (ClientTells.Tell existing : TELLS) {
                  if (existing.shot == null && existing.payload.caster() == payload.caster() && existing.rawStartTick == rawStart) {
                     if (stored.moving() || existing.moving) {
                        if (existing.payload.locked()) {
                           return;
                        }

                        if (!existing.moving) {
                           TellShape prev = existing.payload.shape();
                           ClientWarnings.sample(
                              payload.caster(),
                              rawStart,
                              "tell",
                              existing.payload.sampleTick(),
                              existing.seenAt,
                              prev.origin(),
                              prev.yaw(),
                              shapeSize(prev),
                              shapeSize2(prev),
                              existing.payload.locked()
                           );
                           existing.moving = true;
                           existing.cells = EMPTY_CELLS;
                        }

                        existing.airborne = stored.airborne();
                        if (!existing.airborne && existing.cache == null) {
                           existing.cache = new ClientTells.ColumnCache();
                        }

                        existing.payload = stored;
                        existing.goneAt = Double.POSITIVE_INFINITY;
                        TellShape next = stored.shape();
                        ClientWarnings.sample(
                           payload.caster(),
                           rawStart,
                           "tell",
                           stored.sampleTick(),
                           arrive,
                           next.origin(),
                           next.yaw(),
                           shapeSize(next),
                           shapeSize2(next),
                           stored.locked()
                        );
                        return;
                     }

                     if (existing.payload.shape().equals(stored.shape())) {
                        return;
                     }
                  }
               }
            }

            if (TELLS.size() < 48) {
               boolean moving = shot == null && stored.moving();
               if (moving) {
                  TellShape s = stored.shape();
                  ClientWarnings.sample(
                     payload.caster(), rawStart, "tell", stored.sampleTick(), arrive, s.origin(), s.yaw(), shapeSize(s), shapeSize2(s), stored.locked()
                  );
                  TELLS.add(new ClientTells.Tell(rawStart, stored, EMPTY_CELLS, null, arrive, true, stored.airborne()));
               } else {
                  double[] cells = stored.airborne() ? EMPTY_CELLS : cells(mc.level, stored.shape());
                  int need = stored.airborne() ? 1 : cells.length / 3;
                  if (need + quads() <= 16384) {
                     TELLS.add(new ClientTells.Tell(rawStart, stored, cells, shot, arrive, false, stored.airborne()));
                  }
               }
            }
         }
      }
   }

   private static double[] cells(ClientLevel level, TellShape shape) {
      Vec3 o = shape.origin();
      double reach = Math.max(shape.radius(), shape.length() + shape.radius()) + 0.5;
      List<double[]> cells = new ArrayList<>();
      MutableBlockPos scratch = new MutableBlockPos();

      for (double x = Math.floor((o.x - reach) / 0.5) * 0.5; x < o.x + reach; x += 0.5) {
         for (double z = Math.floor((o.z - reach) / 0.5) * 0.5; z < o.z + reach; z += 0.5) {
            if (cells.size() < 4096 && shape.distance(x + 0.25, z + 0.25) < 0.5) {
               cells.add(new double[]{x, ground(level, x + 0.25, z + 0.25, o.y, scratch), z});
            }
         }
      }

      double[] out = new double[cells.size() * 3];

      for (int i = 0; i < cells.size(); i++) {
         System.arraycopy(cells.get(i), 0, out, i * 3, 3);
      }

      return out;
   }

   private static int fillMovingCells(ClientTells.Tell t, TellShape shape) {
      ClientTells.ColumnCache cache = t.cache;
      if (cache == null) {
         cache = new ClientTells.ColumnCache();
         t.cache = cache;
      }

      Vec3 o = shape.origin();
      double reach = Math.max(shape.radius(), shape.length() + shape.radius()) + 0.5;
      int n = 0;
      double[] buf = t.frameCells;

      for (double x = Math.floor((o.x - reach) / 0.5) * 0.5; x < o.x + reach; x += 0.5) {
         for (double z = Math.floor((o.z - reach) / 0.5) * 0.5; z < o.z + reach; z += 0.5) {
            if (n < 4096 && shape.distance(x + 0.25, z + 0.25) < 0.5) {
               int idx = n * 3;
               if (idx + 3 > buf.length) {
                  buf = Arrays.copyOf(buf, Math.max(192, buf.length * 2));
               }

               buf[idx] = x;
               buf[idx + 1] = cache.y(x + 0.25, z + 0.25, o.y);
               buf[idx + 2] = z;
               n++;
            }
         }
      }

      t.frameCells = buf;
      return n;
   }

   public static double ground(ClientLevel level, double x, double z, double hintY) {
      return ground(level, x, z, hintY, new MutableBlockPos());
   }

   private static double ground(ClientLevel level, double x, double z, double hintY, MutableBlockPos pos) {
      double solid = groundSolid(level, (int)Math.floor(x), (int)Math.floor(z), (int)Math.floor(hintY + 1.0), pos);
      return Double.isNaN(solid) ? hintY : solid;
   }

   private static double groundSolid(ClientLevel level, int bx, int bz, int top, MutableBlockPos pos) {
      for (int y = top; y >= top - 4; y--) {
         VoxelShape solid = level.getBlockState(pos.set(bx, y, bz)).getCollisionShape(level, pos);
         if (!solid.isEmpty()) {
            return y + solid.max(Axis.Y);
         }
      }

      return Double.NaN;
   }

   private static void onAfterLevel(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      if (!disabled && mc.level != null) {
         int boundary = FieldBoundary.prepare(mc);
         if (!TELLS.isEmpty() || !WARNINGS.byCaster.isEmpty() || boundary != 0) {
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            double now = (double)mc.level.getGameTime() + partial;
            double clockNow = ClientWarnings.clock(partial);
            long clockTick = (long)Math.floor(clockNow);
            Iterator<ClientTells.Tell> it = TELLS.iterator();

            while (it.hasNext()) {
               ClientTells.Tell t = it.next();
               if (t.age(now) > t.payload().duration() + 5) {
                  if (t.moving) {
                     ClientWarnings.drop(t.payload().caster(), t.rawStartTick, "tell");
                  }

                  it.remove();
               } else if (!prepareTell(mc.level, t, now, clockNow, clockTick)) {
                  it.remove();
               } else if (t.frameQuads > 0) {
                  FRAME.add(t);
               }
            }

            int[] fallbacks = new int[]{0};

            try {
               WARNINGS.missing(now, p -> {
                  if (mc.level.getEntity(p.caster()) != null && !ClientFightGroups.hasGhost(p.caster())) {
                     TellPayload.Authored cast = p.authored();
                     return CloverMoveVfxRenderer.suppressed() || CloverActiveCasts.get(p.caster(), cast.castStart(), cast.moveId()) == null;
                  } else {
                     return false;
                  }
               }, w -> {
                  ClientTells.Tell fallback = w.terrain(mc.level);
                  if (prepareTell(mc.level, fallback, now, clockNow, clockTick) && fallback.frameQuads > 0) {
                     FRAME.add(fallback);
                     fallbacks[0]++;
                  }
               });
               int first = 0;
               int quads = boundary;

               for (int i = 0; i < FRAME.size(); i++) {
                  int size = FRAME.get(i).frameQuads;
                  if (quads > 0 && quads + size > 16384) {
                     draw(mc, event, now, quads, first, i, boundary > 0);
                     first = i;
                     quads = 0;
                     boundary = 0;
                  }

                  quads += size;
               }

               if (quads > 0) {
                  draw(mc, event, now, quads, first, FRAME.size(), boundary > 0);
                  if (AUDIT) {
                     auditPeakFallbacks = Math.max(auditPeakFallbacks, fallbacks[0]);
                  }
               }
            } catch (RuntimeException var19) {
               disabled = true;
               BlockClover.LOGGER.error("Tells: drawing failed; ground tells are off for this session", var19);
            } finally {
               FRAME.clear();
            }
         }
      }
   }

   private static boolean prepareTell(ClientLevel level, ClientTells.Tell t, double now, double clockNow, long clockTick) {
      double age = t.age(now);
      int duration = t.payload().duration();
      if (t.moving) {
         WarningMotion.State st;
         if (t.airborne) {
            st = ClientWarnings.drawnAir(t.payload().caster(), t.rawStartTick, "tell", clockNow);
         } else {
            if (t.cache == null) {
               t.cache = new ClientTells.ColumnCache();
            }

            ClientTells.ColumnCache cache = t.cache;
            cache.prepare(level, clockTick);
            st = ClientWarnings.drawn(t.payload().caster(), t.rawStartTick, "tell", clockNow, cache);
         }

         if (st == null) {
            t.frameQuads = 0;
            return false;
         } else {
            t.drawnShape = shapeFromState(t.payload().shape().kind(), st);
            double lifeAlpha = age < 0.0 ? 0.0 : (age < duration ? 1.0 : Math.clamp(1.0 - (age - duration) / 5.0, 0.0, 1.0));
            t.frameAlpha = (float)(lifeAlpha * st.alpha());
            if (t.frameAlpha <= 0.0F) {
               t.frameQuads = 0;
               return true;
            } else {
               t.frameQuads = t.airborne ? 1 : fillMovingCells(t, t.drawnShape);
               return true;
            }
         }
      } else {
         if (t.shot == null) {
            if (t.payload().caster() < 0 || level.getEntity(t.payload().caster()) != null) {
               t.goneAt = Double.POSITIVE_INFINITY;
            } else if (Double.isInfinite(t.goneAt)) {
               t.goneAt = clockNow;
            }

            if (clockNow >= t.goneAt + 4.0) {
               t.frameQuads = 0;
               return false;
            }
         }

         t.drawnShape = t.payload().shape();
         double localAlpha = Math.clamp((clockNow - t.seenAt) / 4.0, 0.0, 1.0);
         if (Double.isFinite(t.goneAt)) {
            localAlpha *= Math.clamp(1.0 - (clockNow - t.goneAt) / 4.0, 0.0, 1.0);
         }

         double lifeAlpha = age < 0.0 ? 0.0 : (age < duration ? 1.0 : Math.clamp(1.0 - (age - duration) / 5.0, 0.0, 1.0));
         t.frameAlpha = (float)(lifeAlpha * localAlpha);
         t.frameQuads = t.frameAlpha <= 0.0F ? 0 : (t.airborne ? 1 : t.cells.length / 3);
         return true;
      }
   }

   private static int quads() {
      int quads = 0;

      for (ClientTells.Tell t : TELLS) {
         quads += t.airborne ? 1 : (t.moving ? t.frameQuads : t.cells().length / 3);
      }

      return quads;
   }

   private static void draw(Minecraft mc, AfterLevel event, double now, int quads, int first, int end, boolean boundary) {
      RenderTarget main = mc.gameRenderer.mainRenderTarget();
      if (main.getColorTextureView() != null && main.getDepthTextureView() != null) {
         if (vertices == null || capacity < quads) {
            if (vertices != null) {
               vertices.close();
            }

            capacity = Math.max(1024, Integer.highestOneBit(quads) << 1);
            vertices = new MappableRingBuffer(() -> "Block Clover tells", 34, capacity * BYTES_PER_QUAD);
         }

         if (viewProj == null) {
            viewProj = new MappableRingBuffer(() -> "Block Clover tells matrix", 130, 64);
         }

         CameraRenderState cam = event.getLevelRenderState().cameraRenderState;
         GpuBuffer vb = vertices.currentBuffer();
         GpuBuffer ubo = viewProj.currentBuffer();
         MappedView mapped = vb.map(false, true);

         try {
            FloatBuffer out = mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer();

            for (int i = first; i < end; i++) {
               ClientTells.Tell t = FRAME.get(i);
               write(out, t, t.age(now), cam.pos);
            }

            if (boundary) {
               FieldBoundary.write(out, cam.pos);
            }
         } catch (Throwable var22) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var19) {
                  var22.addSuppressed(var19);
               }
            }

            throw var22;
         }

         if (mapped != null) {
            mapped.close();
         }

         mapped = ubo.map(false, true);

         try {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(MATRIX.set(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix()));
         } catch (Throwable var21) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var18) {
                  var21.addSuppressed(var18);
               }
            }

            throw var21;
         }

         if (mapped != null) {
            mapped.close();
         }

         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         GpuBuffer indexBuffer = indices.getBuffer(quads * 6);
         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Block Clover tells", main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty());

         try {
            pass.setPipeline(PIPELINE);
            pass.setUniform("CloverVfx", ubo);
            pass.setVertexBuffer(0, vb.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.drawIndexed(quads * 6, 1, 0, 0, 0);
         } catch (Throwable var20) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var17) {
                  var20.addSuppressed(var17);
               }
            }

            throw var20;
         }

         if (pass != null) {
            pass.close();
         }

         vertices.rotate();
         viewProj.rotate();
      }
   }

   private static void write(FloatBuffer out, ClientTells.Tell t, double age, Vec3 cam) {
      if (t.frameQuads > 0) {
         TellShape s = t.drawnShape;
         int ticks = t.payload().ticks();
         float fill = (float)Math.max(0.0, Math.min(1.0, age / ticks));
         float alpha = t.frameAlpha;
         double yaw = Math.toRadians(s.yaw());
         double sin = Math.sin(yaw);
         double cos = Math.cos(yaw);
         if (t.airborne) {
            double reach = Math.max(s.radius(), s.length() + s.radius()) + 0.5;
            double ox = s.origin().x;
            double oy = s.origin().y + 0.02;
            double oz = s.origin().z;
            double minX = ox - reach;
            double minZ = oz - reach;
            double span = reach * 2.0;

            for (int corner = 0; corner < 4; corner++) {
               double x = minX + (corner != 1 && corner != 2 ? 0.0 : span);
               double z = minZ + (corner >= 2 ? span : 0.0);
               double dx = x - ox;
               double dz = z - oz;
               out.put((float)(x - cam.x)).put((float)(oy - cam.y)).put((float)(z - cam.z));
               out.put((float)(cos * dx + sin * dz)).put((float)(-sin * dx + cos * dz));
               out.put(s.kind().ordinal()).put((float)s.length()).put((float)s.radius()).put((float)Math.toRadians(s.halfAngle()));
               out.put(fill).put(alpha);
            }
         } else {
            double[] cells = t.moving ? t.frameCells : t.cells();
            int limit = t.frameQuads * 3;

            for (int i = 0; i < limit; i += 3) {
               for (int corner = 0; corner < 4; corner++) {
                  double x = cells[i] + (corner != 1 && corner != 2 ? 0.0 : 0.5);
                  double z = cells[i + 2] + (corner >= 2 ? 0.5 : 0.0);
                  double dx = x - s.origin().x;
                  double dz = z - s.origin().z;
                  out.put((float)(x - cam.x)).put((float)(cells[i + 1] + 0.02 - cam.y)).put((float)(z - cam.z));
                  out.put((float)(cos * dx + sin * dz)).put((float)(-sin * dx + cos * dz));
                  out.put(s.kind().ordinal()).put((float)s.length()).put((float)s.radius()).put((float)Math.toRadians(s.halfAngle()));
                  out.put(fill).put(alpha);
               }
            }
         }
      }
   }

   public static void conceal(int caster) {
      WARNINGS.byCaster.remove(caster);
      TELLS.removeIf(t -> t.payload().caster() == caster);
      ClientWarnings.dropCaster(caster);
   }

   private static void clear() {
      auditPeakFallbacks = 0;
      FieldBoundary.clear();
      WARNINGS.byCaster.clear();
      FRAME.clear();
      TELLS.clear();
      if (vertices != null) {
         vertices.close();
         vertices = null;
      }

      if (viewProj != null) {
         viewProj.close();
         viewProj = null;
      }

      capacity = 0;
   }

   static class ColumnCache implements WarningMotion.Ground {
      private static final int FRAME_COLUMNS = 1152;
      private static final int SIZE = 4096;
      private static final int LIMIT = 3072;
      static final int KEEP = 1920;
      private static final int MASK = 4095;
      private final long[] keys = new long[4096];
      private final double[] vals = new double[4096];
      private final boolean[] used = new boolean[4096];
      private final MutableBlockPos scratch = new MutableBlockPos();
      private int count;
      private long lastTick = Long.MIN_VALUE;
      @Nullable
      private ClientLevel level;

      void prepare(@Nullable ClientLevel level, long tick) {
         this.level = level;
         if (ClientTells.cacheNeedsReset(this.lastTick, tick, this.count)) {
            Arrays.fill(this.used, false);
            this.count = 0;
            this.lastTick = tick;
         }
      }

      double solid(int bx, int bz, int top) {
         return this.level == null ? Double.NaN : ClientTells.groundSolid(this.level, bx, bz, top, this.scratch);
      }

      @Override
      public double y(double x, double z, double hintY) {
         int bx = (int)Math.floor(x);
         int bz = (int)Math.floor(z);
         int top = (int)Math.floor(hintY + 1.0);
         long key = bx & 67108863L | (bz & 67108863L) << 26 | (long)(top & 4095) << 52;
         int slot = (int)((key ^ key >>> 33) * -49064778989728563L) & 4095;

         for (int probe = 0; probe < 4096; probe++) {
            int idx = slot + probe & 4095;
            if (!this.used[idx]) {
               double solid = this.solid(bx, bz, top);
               if (this.count < 3072) {
                  this.used[idx] = true;
                  this.keys[idx] = key;
                  this.vals[idx] = solid;
                  this.count++;
               }

               return Double.isNaN(solid) ? hintY : solid;
            }

            if (this.keys[idx] == key) {
               double solid = this.vals[idx];
               return Double.isNaN(solid) ? hintY : solid;
            }
         }

         double solid = this.solid(bx, bz, top);
         return Double.isNaN(solid) ? hintY : solid;
      }
   }

   private record Shot(int caster, long start, int index) {
   }

   private static final class Tell {
      final long rawStartTick;
      TellPayload payload;
      double[] cells;
      @Nullable
      final ClientTells.Shot shot;
      final double seenAt;
      double goneAt = Double.POSITIVE_INFINITY;
      boolean moving;
      boolean airborne;
      @Nullable
      ClientTells.ColumnCache cache;
      TellShape drawnShape;
      double[] frameCells = ClientTells.EMPTY_CELLS;
      int frameQuads;
      float frameAlpha;

      Tell(long rawStartTick, TellPayload payload, double[] cells, @Nullable ClientTells.Shot shot, double seenAt, boolean moving, boolean airborne) {
         this.rawStartTick = rawStartTick;
         this.payload = payload;
         this.cells = cells;
         this.shot = shot;
         this.seenAt = seenAt;
         this.moving = moving;
         this.airborne = airborne;
         this.drawnShape = payload.shape();
         if (moving && !airborne) {
            this.cache = new ClientTells.ColumnCache();
         }
      }

      TellPayload payload() {
         return this.payload;
      }

      double[] cells() {
         return this.cells;
      }

      double age(double now) {
         return now - this.payload.startTick();
      }
   }

   static final class Warnings {
      private final Map<Integer, ClientTells.Warnings.Warning> byCaster = new HashMap<>();

      void put(TellPayload payload) {
         this.byCaster.put(payload.caster(), new ClientTells.Warnings.Warning(payload));
      }

      void missing(double now, Predicate<TellPayload> needsFallback, Consumer<ClientTells.Warnings.Warning> draw) {
         Iterator<ClientTells.Warnings.Warning> entries = this.byCaster.values().iterator();

         while (entries.hasNext()) {
            ClientTells.Warnings.Warning warning = entries.next();
            TellPayload p = warning.payload;
            if (now >= p.startTick() + p.ticks()) {
               entries.remove();
            } else if (now >= p.startTick() && needsFallback.test(p)) {
               draw.accept(warning);
            }
         }
      }

      static final class Warning {
         final TellPayload payload;
         @Nullable
         private ClientTells.Tell terrain;

         Warning(TellPayload payload) {
            this.payload = payload;
         }

         ClientTells.Tell terrain(ClientLevel level) {
            if (this.terrain == null) {
               this.terrain = new ClientTells.Tell(
                  this.payload.startTick(),
                  this.payload,
                  this.payload.airborne() ? ClientTells.EMPTY_CELLS : ClientTells.cells(level, this.payload.shape()),
                  null,
                  ClientWarnings.now(),
                  false,
                  this.payload.airborne()
               );
            }

            return this.terrain;
         }
      }
   }
}
