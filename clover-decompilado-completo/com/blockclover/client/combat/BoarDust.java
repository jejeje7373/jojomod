package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class BoarDust {
   private static final int MAX_KICKS = 384;
   private static final int MAX_DODGES = 64;
   private static final int MAX_QUADS = 2048;
   private static final double DETAIL = 40.0;
   private static final double FAR = 96.0;
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("Shape", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Axis", GpuFormat.RGBA32_FLOAT)
      .addAttribute("Tint", GpuFormat.RGBA32_FLOAT)
      .build();
   private static final int FLOATS_PER_QUAD = 4 * (FORMAT.getVertexSize() / 4);
   private static final RenderPipeline PIPELINE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/boar_dust"))
      .withVertexShader(BlockClover.id("core/boar_dust"))
      .withFragmentShader(BlockClover.id("core/boar_dust"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("CloverVfx", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 7))
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .withCull(false)
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .build();
   private static final float[] CORNERS = new float[]{-1.0F, 1.0F, 1.0F, 1.0F, 1.0F, -1.0F, -1.0F, -1.0F};
   private static final float[] DUST = new float[]{0.8F, 0.73F, 0.6F};
   private static final int TINT_TICKS = 4;
   private static final long NEVER = -4611686018427387904L;
   private static final int[] DODGE_DUST_RGB = new int[]{13944491, 11904137, 9272936, 15458505};
   private static final int[] DODGE_WATER_RGB = new int[]{13098214, 9417412, 15661050, 11981020};
   private static final int DODGE_CLOTH_RGB = 16117468;
   private static final Map<Integer, BoarDust.Track> TRACKS = new HashMap<>();
   private static final List<BoarDustMotion.Kick> KICKS = new ArrayList<>();
   private static final List<BoarDust.DodgeBurst> DODGES = new ArrayList<>();
   private static final Matrix4f MATRIX = new Matrix4f();
   private static final MutableBlockPos POS = new MutableBlockPos();
   private static final MutableBlockPos WALL = new MutableBlockPos();
   @Nullable
   private static MappableRingBuffer vertices;
   @Nullable
   private static MappableRingBuffer uniforms;
   private static float[] data = new float[FLOATS_PER_QUAD * 256];
   private static int quads;
   private static boolean disabled;
   private static BoarDustMotion.Kick writing;
   private static double camX;
   private static double camY;
   private static double camZ;
   private static long lastNanos;
   private static int lastQuads;
   private static int lastDodgeQuads;
   private static int dodgesEmitted;
   private static final int[] thrown = new int[4];
   private static final BoarDustMotion.Sink SINK = new BoarDustMotion.Sink() {
      @Override
      public void puff(double x, double y, double z, double radius, double age, double roll, int seed) {
         BoarDust.quad(x, y, z, radius * 1.6, age, seed, 0, roll);
      }

      @Override
      public void clod(double x, double y, double z, double radius, int seed) {
         BoarDust.quad(x, y, z, radius, 0.0, seed, 1, 0.0);
      }

      @Override
      public void streak(double x, double y, double z, double halfLength, double halfWidth, double fade) {
         BoarDust.quad(x, y, z, halfWidth, fade, 0, 2, halfLength);
      }
   };

   private BoarDust() {
   }

   static void register(IEventBus modBus) {
      modBus.addListener(event -> event.registerPipeline(PIPELINE));
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide() && event.getEntity() instanceof CloverBeast beast && beast.getType() == CloverNpcs.BOAR.get()) {
            TRACKS.put(beast.getId(), new BoarDust.Track(beast));
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide()) {
            TRACKS.remove(event.getEntity().getId());
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> tick());
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BoarDust::onAfterLevel);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> {
         TRACKS.clear();
         clear();
      });
      NeoForge.EVENT_BUS.addListener(Unload.class, event -> {
         if (event.getLevel().isClientSide()) {
            TRACKS.values().removeIf(t -> t.beast.level() == event.getLevel());
            clear();
         }
      });
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !mc.isPaused()) {
         long now = mc.level.getGameTime();
         DODGES.removeIf(d -> now - d.startTick() >= 10.0);
         if (!TRACKS.isEmpty()) {
            KICKS.removeIf(k -> now - k.tick() >= k.life());
            Iterator var3 = TRACKS.values().iterator();

            while (true) {
               BoarDust.Track t;
               CloverBeast b;
               Vec3 facing;
               int kind;
               while (true) {
                  if (!var3.hasNext()) {
                     return;
                  }

                  t = (BoarDust.Track)var3.next();
                  b = t.beast;
                  double mx = b.getX() - b.xo;
                  double mz = b.getZ() - b.zo;
                  double moved = Math.hypot(mx, mz);
                  facing = Vec3.directionFromRotation(0.0F, b.yBodyRot);
                  boolean rushed = t.tracker.rushing();
                  if (moved > 0.05 && !rushed) {
                     t.dx = mx / moved;
                     t.dz = mz / moved;
                  }

                  boolean forward = b.isAlive() && moved > 0.0 && (mx * facing.x + mz * facing.z) / moved > 0.6;
                  int clipTick = b.isAlive() && b.action().equals("charge") ? b.actionTick() : -1;
                  kind = t.tracker.step(clipTick, moved * 20.0, forward);
                  if (kind >= 0) {
                     if (KICKS.size() < 384) {
                        break;
                     }

                     if (kind != 0) {
                        int oldest = 0;

                        while (oldest < KICKS.size() - 1 && KICKS.get(oldest).kind() != 0) {
                           oldest++;
                        }

                        KICKS.remove(KICKS.get(oldest).kind() == 0 ? oldest : 0);
                        break;
                     }
                  }
               }

               double s = b.getScale();
               double dx = t.dx;
               double dz = t.dz;
               double x = b.getX();
               double y = b.getY();
               double z = b.getZ();
               double half = b.getBbWidth() / 2.0F;
               if (kind == 1) {
                  dx = facing.x;
                  dz = facing.z;
               }

               BlockPos under = POS.set((int)Math.floor(x), (int)Math.floor(y - 0.2), (int)Math.floor(z));
               switch (kind) {
                  case 0:
                     x -= dx * half * 0.8;
                     z -= dz * half * 0.8;
                     break;
                  case 1:
                     double side = b.actionTick() < 15 ? 0.22 : -0.22;
                     x += dx * half * 0.55 + dz * side * s;
                     z += dz * half * 0.55 - dx * side * s;
                     break;
                  default:
                     WALL.set((int)Math.floor(x + dx * (half + 0.55)), (int)Math.floor(y + 0.6 * s), (int)Math.floor(z + dz * (half + 0.55)));
                     if (!mc.level.getBlockState(WALL).getCollisionShape(mc.level, WALL).isEmpty()) {
                        kind = 3;
                        under = WALL;
                        x += dx * (half + 0.1);
                        y += 0.75 * s;
                        z += dz * (half + 0.1);
                     } else {
                        x += dx * half * 0.7;
                        z += dz * half * 0.7;
                     }
               }

               float[] c = t.tint;
               if (kind == 3 || now - t.tintAt >= 4L) {
                  colour(mc, mc.level, under, b.getX(), b.getY(), b.getZ(), c);
                  t.tintAt = kind == 3 ? -4611686018427387904L : now;
               }

               int n = kind == 0 ? t.tracker.count() - 1 : 0;
               KICKS.add(new BoarDustMotion.Kick(kind, now, x, y, z, dx, dz, s, BoarDustMotion.seed(b.getId(), now) & 65535, n, c[0], c[1], c[2], c[3]));
               thrown[kind]++;
            }
         }
      }
   }

   private static void colour(Minecraft mc, ClientLevel level, BlockPos ground, double x, double y, double z, float[] out) {
      BlockState state = level.getBlockState(ground);
      MapColor map = state.getMapColor(level, ground);
      int rgb = map == MapColor.NONE ? 9929322 : (map == MapColor.GRASS ? MapColor.DIRT.col : map.col);
      BlockPos at = BlockPos.containing(x, y + 0.6, z);
      float block = level.getBrightness(LightLayer.BLOCK, at) / 15.0F;
      float sky = level.getBrightness(LightLayer.SKY, at) / 15.0F;
      EnvironmentAttributeProbe probe = mc.gameRenderer.mainCamera().attributeProbe();
      Vector3f light = ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, 1.0F));
      light.add(
         ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.SKY_LIGHT_COLOR, 1.0F))
            .mul(curve(sky) * (Float)probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1.0F))
      );
      float white = 0.9F * (2.0F * block - 1.0F) * (2.0F * block - 1.0F);
      light.add(
         ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.BLOCK_LIGHT_TINT, 1.0F)).lerp(new Vector3f(1.0F), white).mul(curve(block) * 1.4F)
      );
      light.min(new Vector3f(1.0F)).max(new Vector3f(0.0F));
      float peak = Math.max(light.x, Math.max(light.y, light.z));
      if (peak > 0.0F) {
         float dark = 1.0F - peak;
         float lifted = (1.0F - dark * dark * dark * dark) / peak;
         light.lerp(new Vector3f(light).mul(lifted), ((Double)mc.options.gamma().get()).floatValue());
      }

      peak = Math.max(light.x, Math.max(light.y, light.z));
      float night = 0.62F + 0.38F * peak;

      for (int i = 0; i < 3; i++) {
         float base = (rgb >> 16 - 8 * i & 0xFF) / 255.0F;
         out[i] = (base + (DUST[i] - base) * 0.5F) * light.get(i) * night;
      }

      out[3] = peak * night;
   }

   private static float curve(float level) {
      return level / (4.0F - 3.0F * level);
   }

   private static void quad(double x, double y, double z, double extent, double age, int seed, int kind, double w) {
      if (quads < 2048) {
         if ((quads + 1) * FLOATS_PER_QUAD > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
         }

         BoarDustMotion.Kick k = writing;
         int at = quads++ * FLOATS_PER_QUAD;

         for (int corner = 0; corner < 4; corner++) {
            data[at++] = (float)(x - camX);
            data[at++] = (float)(y - camY);
            data[at++] = (float)(z - camZ);
            data[at++] = CORNERS[corner * 2];
            data[at++] = CORNERS[corner * 2 + 1];
            data[at++] = (float)extent;
            data[at++] = (float)age;
            data[at++] = seed & 65535;
            data[at++] = kind;
            data[at++] = (float)k.dx();
            data[at++] = 0.0F;
            data[at++] = (float)k.dz();
            data[at++] = (float)w;
            data[at++] = k.r();
            data[at++] = k.g();
            data[at++] = k.b();
            data[at++] = k.light();
         }
      }
   }

   public static void emitDefaultDodge(Vec3 origin, Vec3 travel, long startTick, boolean water, int seed) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level != null) {
         if (DODGES.size() >= 64) {
            DODGES.removeFirst();
         }

         double len = Math.hypot(travel.x, travel.z);
         double dx = len > 1.0E-6 ? travel.x / len : 0.0;
         double dz = len > 1.0E-6 ? travel.z / len : -1.0;
         float[] light = new float[4];
         sampleLight(mc, level, origin.x, origin.y, origin.z, light);
         DODGES.add(
            new BoarDust.DodgeBurst(
               startTick, origin.x, origin.y, origin.z, travel.x, travel.z, dx, dz, water, seed & 65535, light[0], light[1], light[2], light[3]
            )
         );
         dodgesEmitted++;
      }
   }

   private static void sampleLight(Minecraft mc, ClientLevel level, double x, double y, double z, float[] out) {
      BlockPos at = BlockPos.containing(x, y + 0.6, z);
      float block = level.getBrightness(LightLayer.BLOCK, at) / 15.0F;
      float sky = level.getBrightness(LightLayer.SKY, at) / 15.0F;
      EnvironmentAttributeProbe probe = mc.gameRenderer.mainCamera().attributeProbe();
      Vector3f light = ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, 1.0F));
      light.add(
         ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.SKY_LIGHT_COLOR, 1.0F))
            .mul(curve(sky) * (Float)probe.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1.0F))
      );
      float white = 0.9F * (2.0F * block - 1.0F) * (2.0F * block - 1.0F);
      light.add(
         ARGB.vector3fFromRGB24((Integer)probe.getValue(EnvironmentAttributes.BLOCK_LIGHT_TINT, 1.0F)).lerp(new Vector3f(1.0F), white).mul(curve(block) * 1.4F)
      );
      light.min(new Vector3f(1.0F)).max(new Vector3f(0.0F));
      float peak = Math.max(light.x, Math.max(light.y, light.z));
      if (peak > 0.0F) {
         float dark = 1.0F - peak;
         float lifted = (1.0F - dark * dark * dark * dark) / peak;
         light.lerp(new Vector3f(light).mul(lifted), ((Double)mc.options.gamma().get()).floatValue());
      }

      peak = Math.max(light.x, Math.max(light.y, light.z));
      float night = 0.65F + 0.35F * peak;
      out[0] = light.x * night;
      out[1] = light.y * night;
      out[2] = light.z * night;
      out[3] = peak * night;
   }

   private static void emitDodgePieces(BoarDust.DodgeBurst b, double age, boolean detail) {
      double acrossX = -b.dz();
      double acrossZ = b.dx();
      int[] pal = b.water() ? DODGE_WATER_RGB : DODGE_DUST_RGB;
      double dustLife = 7.6;
      if (age < dustLife) {
         double u = age / dustLife;
         int count = detail ? 16 : 8;

         for (int i = 0; i < count; i++) {
            int s = b.seed() * 31 + i * 197 & 65535;
            double r1 = hash01(s, 1);
            double r2 = hash01(s, 2);
            double r3 = hash01(s, 3);
            double back = 0.08 + r1 * 0.34 + u * (0.36 + r2 * 0.42);
            double side = (r2 - 0.5) * (0.48 + u * 0.4);
            double rise = 0.06 + r3 * 0.22 + (b.water() ? 0.38 * u - 0.42 * u * u : 0.28 * u);
            double px = b.ox() - b.dx() * back + acrossX * side;
            double py = b.oy() + Math.max(0.04, rise);
            double pz = b.oz() - b.dz() * back + acrossZ * side;
            int rgb = pal[i & 3];
            float cr = (rgb >> 16 & 0xFF) / 255.0F * b.lightR();
            float cg = (rgb >> 8 & 0xFF) / 255.0F * b.lightG();
            float cb = (rgb & 0xFF) / 255.0F * b.lightB();
            boolean droplet = b.water() ? i % 3 != 0 : i >= 12;
            double radius = droplet ? (0.045 + r3 * 0.03) * (1.0 - 0.45 * u) : (0.095 + r3 * 0.075) * (0.75 + 0.55 * u);
            quadDirect(px, py, pz, droplet ? radius : radius * 1.6, u, s, droplet ? 1 : 0, r1 * 6.2831853, b.dx(), b.dz(), cr, cg, cb, b.peak());
         }
      }

      double clothLife = 5.2;
      if (age < clothLife) {
         double u = age / clothLife;
         float cr = 0.9607843F * b.lightR();
         float cg = 0.93333334F * b.lightG();
         float cb = 0.8627451F * b.lightB();
         double travelDist = Math.hypot(b.tx(), b.tz());

         for (int r = 0; r < 2; r++) {
            double frac = Math.min(0.88, 0.22 + u * 0.65);
            double lateral = (r == 0 ? 0.24 : -0.24) * (1.0 - 0.25 * u);
            double y = b.oy() + (r == 0 ? 0.78 : 0.98) + Math.sin(u * Math.PI) * 0.08;
            double px = b.ox() + b.tx() * frac + acrossX * lateral;
            double pz = b.oz() + b.tz() * frac + acrossZ * lateral;
            double halfLen = Math.max(0.28, Math.min(0.56, travelDist * 0.24));
            quadDirect(px, y, pz, 0.14, u, b.seed() + r * 37, 2, halfLen, b.dx(), b.dz(), cr, cg, cb, b.peak());
         }
      }

      if (detail && age >= 4.4 && age < 8.0) {
         double u = (age - 4.4) / 3.6;

         for (int i = 0; i < 4; i++) {
            int s = b.seed() * 53 + i * 97 + 701 & 65535;
            double r1 = hash01(s, 4);
            double r2 = hash01(s, 5);
            double side = (r1 - 0.5) * (0.42 + u * 0.3);
            double fwd = (r2 - 0.3) * (0.2 + u * 0.24);
            double px = b.ox() + b.tx() + b.dx() * fwd + acrossX * side;
            double py = b.oy() + 0.07 + u * 0.16;
            double pz = b.oz() + b.tz() + b.dz() * fwd + acrossZ * side;
            int rgb = pal[i + 1 & 3];
            float cr = (rgb >> 16 & 0xFF) / 255.0F * b.lightR();
            float cg = (rgb >> 8 & 0xFF) / 255.0F * b.lightG();
            float cb = (rgb & 0xFF) / 255.0F * b.lightB();
            double radius = (0.07 + r2 * 0.045) * (0.8 + 0.4 * u);
            quadDirect(px, py, pz, radius * 1.6, u, s, 0, r1 * 6.2831853, b.dx(), b.dz(), cr, cg, cb, b.peak());
         }
      }
   }

   private static double hash01(int seed, int salt) {
      int h = seed * 668265261 ^ salt * 374761393;
      h = (h ^ h >>> 15) * -2048144789;
      h ^= h >>> 13;
      return (h >>> 8 & 16777215) / 1.6777216E7;
   }

   private static void quadDirect(
      double x, double y, double z, double extent, double age, int seed, int kind, double w, double dx, double dz, float r, float g, float b, float light
   ) {
      if (quads < 2048) {
         if ((quads + 1) * FLOATS_PER_QUAD > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
         }

         int at = quads++ * FLOATS_PER_QUAD;

         for (int corner = 0; corner < 4; corner++) {
            data[at++] = (float)(x - camX);
            data[at++] = (float)(y - camY);
            data[at++] = (float)(z - camZ);
            data[at++] = CORNERS[corner * 2];
            data[at++] = CORNERS[corner * 2 + 1];
            data[at++] = (float)extent;
            data[at++] = (float)age;
            data[at++] = seed & 65535;
            data[at++] = kind;
            data[at++] = (float)dx;
            data[at++] = 0.0F;
            data[at++] = (float)dz;
            data[at++] = (float)w;
            data[at++] = r;
            data[at++] = g;
            data[at++] = b;
            data[at++] = light;
         }
      }
   }

   private static void onAfterLevel(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      lastQuads = 0;
      lastDodgeQuads = 0;
      if ((!KICKS.isEmpty() || !DODGES.isEmpty()) && !disabled && mc.level != null) {
         long began = System.nanoTime();
         double now = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 cam = event.getLevelRenderState().cameraRenderState.pos;
         camX = cam.x;
         camY = cam.y;
         camZ = cam.z;
         boolean all = mc.options.particles().get() != ParticleStatus.MINIMAL;
         quads = 0;

         for (BoarDustMotion.Kick k : KICKS) {
            double age = now - k.tick();
            double far = cam.distanceToSqr(k.x(), k.y(), k.z());
            if (age >= 0.0 && age < k.life() && far < 9216.0) {
               writing = k;
               BoarDustMotion.pieces(k, age, all && far < 1600.0, SINK);
            }
         }

         int beforeDodges = quads;

         for (BoarDust.DodgeBurst b : DODGES) {
            double age = now - b.startTick();
            double far = cam.distanceToSqr(b.ox(), b.oy(), b.oz());
            if (age >= 0.0 && age < 9.0 && far < 9216.0) {
               emitDodgePieces(b, age, all && far < 1600.0);
            }
         }

         lastDodgeQuads = quads - beforeDodges;
         if (quads != 0) {
            try {
               draw(mc, event);
            } catch (RuntimeException var15) {
               disabled = true;
               BlockClover.LOGGER.error("Boar dust: drawing failed; it is off for this session", var15);
            }

            lastQuads = quads;
            lastNanos = System.nanoTime() - began;
         }
      }
   }

   private static void draw(Minecraft mc, AfterLevel event) {
      RenderTarget main = mc.gameRenderer.mainRenderTarget();
      if (main.getColorTextureView() != null && main.getDepthTextureView() != null) {
         if (vertices == null) {
            vertices = new MappableRingBuffer(() -> "Block Clover boar dust", 34, 2048 * FLOATS_PER_QUAD * 4);
            uniforms = new MappableRingBuffer(() -> "Block Clover boar dust matrix", 130, 80);
         }

         GpuBuffer vb = vertices.currentBuffer();
         GpuBuffer ubo = uniforms.currentBuffer();
         MappedView mapped = vb.map(false, true);

         try {
            FloatBuffer out = mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer();
            out.put(data, 0, quads * FLOATS_PER_QUAD);
         } catch (Throwable var15) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var12) {
                  var15.addSuppressed(var12);
               }
            }

            throw var15;
         }

         if (mapped != null) {
            mapped.close();
         }

         mapped = ubo.map(false, true);

         try {
            Std140Builder.intoBuffer(mapped.data())
               .putMat4f(MATRIX.set(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix()))
               .putVec4(RenderSystem.getDevice().getDeviceInfo().isZZeroToOne() ? 1.0F : 0.0F, 0.0F, 0.0F, 0.0F);
         } catch (Throwable var14) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var11) {
                  var14.addSuppressed(var11);
               }
            }

            throw var14;
         }

         if (mapped != null) {
            mapped.close();
         }

         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         GpuBuffer indexBuffer = indices.getBuffer(quads * 6);
         RenderPass pass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "Block Clover boar dust", main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty());

         try {
            pass.setPipeline(PIPELINE);
            pass.setUniform("CloverVfx", ubo);
            pass.setVertexBuffer(0, vb.slice());
            pass.setIndexBuffer(indexBuffer, indices.type());
            pass.drawIndexed(quads * 6, 1, 0, 0, 0);
         } catch (Throwable var13) {
            if (pass != null) {
               try {
                  pass.close();
               } catch (Throwable var10) {
                  var13.addSuppressed(var10);
               }
            }

            throw var13;
         }

         if (pass != null) {
            pass.close();
         }

         vertices.rotate();
         uniforms.rotate();
      }
   }

   private static void clear() {
      KICKS.clear();
      DODGES.clear();
      if (vertices != null) {
         vertices.close();
         vertices = null;
      }

      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }

   public static boolean rushing(int entityId) {
      BoarDust.Track t = TRACKS.get(entityId);
      return t != null && t.tracker.rushing();
   }

   public static String stats() {
      return "boars "
         + TRACKS.size()
         + " kicks "
         + KICKS.size()
         + " quads "
         + lastQuads
         + " draws "
         + (lastQuads > 0 ? 1 : 0)
         + " cpu_us "
         + lastNanos / 1000L
         + " thrown trail/scrape/skid/crash "
         + thrown[0]
         + "/"
         + thrown[1]
         + "/"
         + thrown[2]
         + "/"
         + thrown[3]
         + (disabled ? " DISABLED" : "");
   }

   public static int thrown(int kind) {
      return thrown[kind];
   }

   public static int lastQuads() {
      return lastQuads;
   }

   public static int lastDodgeQuads() {
      return lastDodgeQuads;
   }

   public static int dodgesEmitted() {
      return dodgesEmitted;
   }

   public static boolean failed() {
      return disabled;
   }

   private record DodgeBurst(
      long startTick,
      double ox,
      double oy,
      double oz,
      double tx,
      double tz,
      double dx,
      double dz,
      boolean water,
      int seed,
      float lightR,
      float lightG,
      float lightB,
      float peak
   ) {
      static final double LIFE = 9.0;
   }

   private static final class Track {
      final CloverBeast beast;
      final BoarDustMotion.Tracker tracker = new BoarDustMotion.Tracker();
      final float[] tint = new float[4];
      long tintAt = -4611686018427387904L;
      double dx;
      double dz = 1.0;

      Track(CloverBeast beast) {
         this.beast = beast;
      }
   }
}
