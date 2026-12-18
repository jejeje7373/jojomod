package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverImpactShake;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.skilltree.SkillTreeData;
import com.blockclover.combat.HitFeelRules;
import com.blockclover.mixin.OverlayTextureAccessor;
import com.blockclover.network.HitFeelPayload;
import com.geckolib.constant.DataTickets;
import com.geckolib.event.entity.CompileEntityRenderStateEvent;
import com.geckolib.renderer.base.GeoRenderState;
import com.google.common.reflect.TypeToken;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class ClientHitFeel {
   static final int CASTER = 0;
   static final int TARGET = 1;
   static final int BYSTANDER = 2;
   private static final String[] ROLES = new String[]{"caster", "target", "bystander"};
   private static final int MAX = 64;
   private static final double KEEP_MS = 700.0;
   private static final double TICK_MS = 50.0;
   private static final double IDLE_MS = 2000.0;
   private static final double RELEASE_MS = 200.0;
   private static final int[] ROWS = new int[]{0, 1, 2, 4, 5, 6, 7, 8, 9, 11, 12, 13, 14, 15};
   private static final ContextKey<Integer> FLASH = new ContextKey(BlockClover.id("hit_feel_flash"));
   private static final float[] WHITE = new float[]{1.0F, 1.0F, 1.0F};
   private static final ArrayDeque<ClientHitFeel.Event> QUEUE = new ArrayDeque<>();
   private static final ArrayList<ClientHitFeel.Event> PENDING = new ArrayList<>();
   private static final ArrayList<ClientHitFeel.Hit> LIVE = new ArrayList<>();
   private static final ArrayList<HitFeelRules.CamHit> CAM_HITS = new ArrayList<>();
   private static final Long2DoubleOpenHashMap STAMPS = new Long2DoubleOpenHashMap();
   private static final Map<String, String> FAMILY_NAMES = new HashMap<>();
   private static final Map<String, CloverUiTexture[]> MARKS = new HashMap<>();
   private static final Map<String, CloverTexelSurface[]> MARK_ART = new HashMap<>();
   private static final int[] rowColour = new int[ROWS.length];
   private static final Matrix4f INVERSE = new Matrix4f();
   private static final Matrix4f CLIP = new Matrix4f();
   private static final Vector3f POINT = new Vector3f();
   private static final Vector4f PROJECTED = new Vector4f();
   private static final double[] BACK = new double[3];
   private static final double[] ZERO = new double[3];
   private static CloverUiTexture markProbe;
   private static HitFeelRules.Viewer viewer = HitFeelRules.newViewer();
   private static double lastEventMs = -1.0E12;
   private static double fov;
   private static double now;
   private static boolean flashing;
   private static boolean rowsReady;
   private static boolean warmed;
   private static boolean warming;
   private static boolean enabled = true;
   private static int drawnVoxels;
   private static Vec3 lastOffset = Vec3.ZERO;
   @Nullable
   private static List<String> planLog;
   @Nullable
   private static List<HitFeelPayload> qaTap;
   private static final double[] lastTierMs = new double[]{-1.0E12, -1.0E12, -1.0E12, -1.0E12};
   private static boolean timing;
   private static long spentNanos;
   private static int markDraws;

   private ClientHitFeel() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(HitFeelPayload.TYPE, (payload, context) -> accept(payload)));
      modBus.addListener(e -> e.registerAbove(VanillaGuiLayers.CROSSHAIR, BlockClover.id("hit_feel_mark"), (g, delta) -> {
         long from = timing ? System.nanoTime() : 0L;
         mark(g, delta);
         if (timing) {
            spentNanos = spentNanos + (System.nanoTime() - from);
         }
      }));
      modBus.addListener(e -> e.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, ClientHitFeel::tagFlash));
      ClientHitFeelGpu.register(modBus);
      NeoForge.EVENT_BUS.addListener(e -> {
         long from = timing ? System.nanoTime() : 0L;
         frame();
         if (timing) {
            spentNanos = spentNanos + (System.nanoTime() - from);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, e -> {
         long from = timing ? System.nanoTime() : 0L;
         draw(e);
         if (timing) {
            spentNanos = spentNanos + (System.nanoTime() - from);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOW, e -> {
         HitFeelRules.Cam c = cam(ZERO);
         fov = c != null && !CloverImpactShake.suppressed() ? c.fov() : 0.0;
         if (fov != 0.0) {
            e.setFOV((float)(e.getFOV() + fov));
         }
      });
      NeoForge.EVENT_BUS.addListener(CompileEntityRenderStateEvent.class, ClientHitFeel::tagGeckoFlash);
      NeoForge.EVENT_BUS.addListener(e -> {
         reset();
         ClientHitFeelGpu.clear();
      });
   }

   private static double clock() {
      return System.nanoTime() * 1.0E-6;
   }

   private static void reset() {
      QUEUE.clear();
      PENDING.clear();
      LIVE.clear();
      STAMPS.clear();
      viewer = HitFeelRules.newViewer();
      flashing = false;
      fov = 0.0;
      lastOffset = Vec3.ZERO;
   }

   static void accept(HitFeelPayload hit) {
      if (enabled) {
         if (qaTap != null) {
            qaTap.add(hit);
         }

         double at = clock();
         long pair = (long)hit.attacker() << 32 | hit.victim() & 4294967295L;
         double last = STAMPS.get(pair);
         double ms = at - last < 1000.0 ? last + Math.max(1L, Math.round((at - last) / 50.0)) * 50.0 : at;
         if (STAMPS.size() > 256) {
            STAMPS.clear();
         }

         STAMPS.put(pair, ms);
         HitFeelRules.Row row = HitFeelRules.data().row(hit.move());
         Integer hold = row == null ? null : row.delay().get(hit.contact() == 255 ? "last" : String.valueOf(hit.contact()));
         if (QUEUE.size() >= 64) {
            QUEUE.pollFirst();
         }

         QUEUE.addLast(new ClientHitFeel.Event(hit, ms + (hold == null ? 0.0 : hold.intValue() * 50.0)));
      }
   }

   @Nullable
   public static ClientHitFeel.Event poll() {
      return QUEUE.pollFirst();
   }

   private static void frame() {
      if (!rowsReady) {
         paintRows();
      }

      if (!warmed) {
         warm(Minecraft.getInstance());
      }

      if (!QUEUE.isEmpty() || !PENDING.isEmpty() || !LIVE.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && mc.level != null) {
            now = clock();

            ClientHitFeel.Event e;
            while ((e = poll()) != null) {
               int i = PENDING.size();

               while (i > 0 && PENDING.get(i - 1).ms() > e.ms()) {
                  i--;
               }

               PENDING.add(i, e);
            }

            while (!PENDING.isEmpty() && PENDING.getFirst().ms() <= now) {
               plan(mc, PENDING.removeFirst());
            }

            double flashMs = 0.0;

            for (int i = LIVE.size() - 1; i >= 0; i--) {
               ClientHitFeel.Hit h = LIVE.get(i);
               if (now - h.t > 700.0) {
                  LIVE.remove(i);
               } else {
                  flashMs = Math.max(flashMs, h.t + h.tier.flash() * HitFeelRules.data().flash().frameMs() - now);
               }
            }

            flashing = flashMs > 0.0;
         } else {
            reset();
         }
      }
   }

   private static void plan(Minecraft mc, ClientHitFeel.Event e) {
      HitFeelRules.Data d = HitFeelRules.data();
      HitFeelPayload p = e.hit();
      int me = mc.player.getId();
      int role = p.attacker() == me ? 0 : (p.victim() == me ? 1 : 2);
      Vec3 pos = new Vec3(p.px(), p.py(), p.pz());
      if (e.ms() - lastEventMs > 2000.0) {
         viewer = HitFeelRules.newViewer();
      }

      lastEventMs = e.ms();
      String tier = HitFeelRules.TIERS.get(p.tier());
      HitFeelRules.Plan plan = HitFeelRules.planHit(
         d,
         viewer,
         e.ms(),
         p.attacker(),
         p.victim(),
         p.move(),
         p.contact(),
         tier,
         p.flags(),
         ROLES[role],
         mc.gameRenderer.mainCamera().position().distanceTo(pos)
      );
      if (planLog != null) {
         planLog.add(
            plan == null
               ? "null"
               : String.format(
                  Locale.ROOT,
                  "%s x%.2f step %d pitch %.2f tick %s impact %s %s trauma %.3f",
                  plan.tier(),
                  plan.scale(),
                  plan.step(),
                  plan.pitch(),
                  plan.tick(),
                  plan.impact(),
                  plan.layers(),
                  viewer.trauma
               )
         );
      }

      if (plan != null) {
         lastTierMs[p.tier()] = e.ms();
         HitFeelRules.Row row = d.row(p.move());
         HitFeelRules.Look look = HitFeelRules.lookOf(d, row, element(d, p.move()));
         ClientHitFeelSound.hit(plan, look.tail(), pos, role == 2, !warming);
         HitFeelRules.Role scales = HitFeelRules.roleOf(d, ROLES[role]);
         ClientHitFeel.Hit h = new ClientHitFeel.Hit();
         h.t = e.ms();
         h.role = role;
         h.victim = p.victim();
         h.tierName = tier;
         h.tier = d.tiers().get(tier);
         h.kill = p.tier() == 3;
         h.scale = plan.scale();
         h.impact = plan.impact();
         h.size = h.tier.burst() * (row == null ? 1.0 : row.burst()) * scales.burst() * Math.sqrt(plan.scale());
         h.life = HitFeelRules.burstLife(d, h.size);
         h.light = h.tier.light() * scales.light() * plan.scale();
         h.x = pos.x;
         h.y = pos.y;
         h.z = pos.z;
         h.dir[0] = p.dx();
         h.dir[1] = p.dy();
         h.dir[2] = p.dz();
         h.cam = new HitFeelRules.CamHit(h.t, tier, plan.scale(), h.dir);
         h.seed = hashString(p.move()) + 131 * p.contact();
         h.shape = look.shape();
         h.core = rgb(look.core());
         h.rim = rgb(look.rim());
         h.shade = rgb(look.shade());
         float ink = (float)d.burst().ink();
         h.ink = new float[]{h.shade[0] * ink, h.shade[1] * ink, h.shade[2] * ink};
         float mix = Math.max(h.core[0], Math.max(h.core[1], h.core[2])) < 0.35F ? 1.0F : 0.6F;
         h.flash = new float[]{h.core[0] + (h.rim[0] - h.core[0]) * mix, h.core[1] + (h.rim[1] - h.core[1]) * mix, h.core[2] + (h.rim[2] - h.core[2]) * mix};
         h.rimArgb = Integer.parseInt(look.rim().substring(1), 16);
         h.row = flashRow(d, look.family(), h.flash);
         h.ground = h.light > 0.0 ? ground(mc.level, pos) : pos.y;
         LIVE.add(h);
      }
   }

   private static void warm(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         warmed = true;
         long from = System.nanoTime();
         HitFeelRules.Data d = HitFeelRules.data();
         HitFeelRules.Viewer keepViewer = viewer;
         double keepLast = lastEventMs;
         double[] keepTiers = (double[])lastTierMs.clone();
         List<String> keepLog = planLog;
         planLog = null;
         warming = true;
         viewer = HitFeelRules.newViewer();

         try {
            Vec3 eye = mc.player.getEyePosition();
            Vec3 look = mc.player.getLookAngle();
            Vec3 at = eye.add(look.scale(3.0));
            int me = mc.player.getId();
            int i = 0;
            double t = clock();

            for (String move : d.moves().keySet()) {
               int role = i % 3;
               int tier = i % 4;
               plan(
                  mc,
                  new ClientHitFeel.Event(
                     new HitFeelPayload(
                        role == 0 ? me : -2 - i,
                        role == 1 ? me : -1000 - i,
                        move,
                        i % 2 == 0 ? 0 : 255,
                        tier,
                        (float)at.x,
                        (float)at.y,
                        (float)at.z,
                        (float)look.x,
                        (float)look.y,
                        (float)look.z,
                        0
                     ),
                     t + 100 * i++
                  )
               );
            }

            for (int n = 0; n < LIVE.size(); n++) {
               ClientHitFeel.Hit h = LIVE.get(n);

               for (double age = 0.0; h.size > 0.0 && age < h.life; age += 50.0) {
                  ClientHitFeelGpu.begin();

                  for (int[] v : HitFeelRules.burstVoxels(d, h.shape, h.size, h.seed, age, h.kill)) {
                     ClientHitFeelGpu.voxel(v[0], v[1], v[2], v[3], 0.1F, h.core, h.ink);
                  }
               }

               HitFeelRules.ImpactFrame f = HitFeelRules.impactAt(d, h.tier, 30.0, 1.0);
               if (f != null) {
                  HitFeelRules.impactLines(d, h.seed, f.frame(), 0.0, 0.0, 1.7777777777777777, h.tier.lines(), f.k());
               }

               HitFeelRules.markAt(d, h.tierName, 50.0);
               HitFeelRules.lightAt(d, h.light, 50.0);
               flashOverlay(h.victim);
            }

            cam(BACK);
            ClientHitFeelSound.resolveRelease();
         } catch (RuntimeException var25) {
            BlockClover.LOGGER.warn("Hit feel warm-up failed", var25);
         } finally {
            ClientHitFeelGpu.begin();
            warming = false;
            LIVE.clear();
            viewer = keepViewer;
            lastEventMs = keepLast;
            System.arraycopy(keepTiers, 0, lastTierMs, 0, keepTiers.length);
            planLog = keepLog;
         }

         BlockClover.LOGGER.info("Hit feel warmed in {} ms", (System.nanoTime() - from) / 1000000L);
      }
   }

   @Nullable
   private static String element(HitFeelRules.Data d, String move) {
      if (FAMILY_NAMES.isEmpty()) {
         for (String name : d.families().keySet()) {
            FAMILY_NAMES.put(name.toLowerCase(Locale.ROOT).replace(' ', '_'), name);
         }
      }

      int cut = move.indexOf(95);
      SkillTreeData.BookMeta book = cut <= 0 ? null : SkillTreeData.meta().books().get(move.substring(0, cut));
      return HitFeelRules.elementOf(HitFeelRules.moveElements(), move, book == null ? null : FAMILY_NAMES.get(book.element()));
   }

   private static int hashString(String s) {
      int h = 7;

      for (int i = 0; i < s.length(); i++) {
         h = h * 31 + s.charAt(i);
      }

      return h;
   }

   private static float[] rgb(String hex) {
      int c = Integer.parseInt(hex.substring(1), 16);
      return new float[]{(c >> 16 & 0xFF) / 255.0F, (c >> 8 & 0xFF) / 255.0F, (c & 0xFF) / 255.0F};
   }

   private static double ground(Level level, Vec3 pos) {
      MutableBlockPos at = new MutableBlockPos();

      for (int i = 0; i <= 8; i++) {
         at.set(pos.x, pos.y - i, pos.z);
         VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
         if (!shape.isEmpty() && at.getY() + shape.max(Axis.Y) <= pos.y + 0.01) {
            return at.getY() + shape.max(Axis.Y);
         }
      }

      return pos.y;
   }

   public static Vec3 cameraOffset(Camera camera) {
      Vector3fc forward = camera.forwardVector();
      Vector3fc left = camera.leftVector();
      Vector3fc up = camera.upVector();
      BACK[0] = -forward.x();
      BACK[1] = -forward.y();
      BACK[2] = -forward.z();
      HitFeelRules.Cam c = cam(BACK);
      return c == null
         ? (lastOffset = Vec3.ZERO)
         : (
            lastOffset = new Vec3(
               -left.x() * c.right() + up.x() * c.up() + c.push()[0],
               -left.y() * c.right() + up.y() * c.up() + c.push()[1],
               -left.z() * c.right() + up.z() * c.up() + c.push()[2]
            )
         );
   }

   @Nullable
   private static HitFeelRules.Cam cam(double[] back) {
      double t = clock();
      double release = ClientHitFeelRelease.lastReleaseMs();
      boolean released = t - release < 200.0;
      double slider = CloverClientConfig.hitShakeZoom();
      if ((!LIVE.isEmpty() || released) && !(slider <= 0.0)) {
         HitFeelRules.Data d = HitFeelRules.data();
         CAM_HITS.clear();

         for (int i = 0; i < LIVE.size(); i++) {
            ClientHitFeel.Hit h = LIVE.get(i);
            if (h.role != 2) {
               CAM_HITS.add(h.cam);
            }
         }

         return HitFeelRules.cameraAt(d, CAM_HITS, HitFeelRules.traumaAt(d, viewer, t), released ? release : null, back, t, "caster", slider);
      } else {
         return null;
      }
   }

   private static void draw(AfterLevel event) {
      drawnVoxels = 0;
      if (!ClientHitFeelGpu.ready()) {
         ClientHitFeelGpu.warm(event);
      }

      if (!LIVE.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         HitFeelRules.Data d = HitFeelRules.data();
         Camera camera = mc.gameRenderer.mainCamera();
         Vec3 eye = camera.position();
         double t = clock();
         double near = d.burst().nearCull() * d.burst().nearCull();
         ClientHitFeelGpu.begin();

         for (int n = 0; n < LIVE.size(); n++) {
            ClientHitFeel.Hit h = LIVE.get(n);
            double age = t - h.t;
            if (!(h.size <= 0.0) && !(age < 0.0) && !(age >= h.life)) {
               double zx = h.dir[0];
               double zy = h.dir[1];
               double zz = h.dir[2];
               double xz = -zx;
               double len = Math.sqrt(zz * zz + xz * xz);
               double pool;
               if (len < 0.001) {
                  pool = 1.0;
                  xz = 0.0;
               } else {
                  pool = zz / len;
                  xz /= len;
               }

               double yx = zy * xz;
               double yy = zz * pool - zx * xz;
               double yz = -zy * pool;
               double reach = HitFeelRules.burstReach(d, ROLES[h.role], Math.sqrt(eye.distanceToSqr(h.x, h.y, h.z)));
               double unit = 0.0625 * reach;
               float grow = (float)(d.burst().outline() * unit);

               for (int[] v : HitFeelRules.burstVoxels(d, h.shape, h.size, h.seed, age, h.kill)) {
                  double lx = v[0] * unit;
                  double ly = v[1] * unit;
                  double lz = v[2] * unit;
                  double wx = h.x + pool * lx + yx * ly + zx * lz - eye.x;
                  double wy = h.y + yy * ly + zy * lz - eye.y;
                  double wz = h.z + xz * lx + yz * ly + zz * lz - eye.z;
                  if (!(wx * wx + wy * wy + wz * wz < near)) {
                     ClientHitFeelGpu.voxel(
                        (float)wx,
                        (float)wy,
                        (float)wz,
                        (float)(v[3] * unit / 2.0),
                        grow,
                        v[4] == 0 ? h.core : (v[4] == 1 ? h.rim : (v[4] == 2 ? h.shade : h.ink)),
                        h.ink
                     );
                  }
               }
            }
         }

         int voxels = ClientHitFeelGpu.count();
         drawnVoxels = voxels / 72;
         Vector3fc left = camera.leftVector();
         Vector3fc up = camera.upVector();

         for (int nx = 0; nx < LIVE.size(); nx++) {
            ClientHitFeel.Hit h = LIVE.get(nx);
            double age = t - h.t;
            if (!(age < 0.0)) {
               float x = (float)(h.x - eye.x);
               float y = (float)(h.y - eye.y);
               float z = (float)(h.z - eye.z);
               if (h.size > 0.0 && age < h.life && x * x + y * y + z * z >= near) {
                  double reach = HitFeelRules.burstReach(d, ROLES[h.role], Math.sqrt(x * x + y * y + z * z));
                  float r = (float)(0.75 * Math.sqrt(h.size) * reach);
                  float k = (float)(2.0 * d.burst().glow() * (1.0 - age / h.life));
                  ClientHitFeelGpu.soft(x, y, z, left.x() * r, left.y() * r, left.z() * r, up.x() * r, up.y() * r, up.z() * r, h.rim, k);
               }

               double[] pool = HitFeelRules.lightAt(d, h.light, age);
               if (pool[0] > 0.0) {
                  float r = (float)pool[1];
                  ClientHitFeelGpu.soft(x, (float)(h.ground + 0.03 - eye.y), z, r, 0.0F, 0.0F, 0.0F, 0.0F, r, h.rim, (float)pool[0]);
               }
            }
         }

         int soft = ClientHitFeelGpu.count() - voxels;
         impactFrame(mc, d, event.getModelViewMatrix(), eye, t);
         ClientHitFeelGpu.draw(event, voxels, soft, ClientHitFeelGpu.count() - voxels - soft);
      }
   }

   private static void impactFrame(Minecraft mc, HitFeelRules.Data d, Matrix4fc view, Vec3 eye, double t) {
      if (!CloverImpactShake.suppressed()) {
         double slider = CloverClientConfig.hitShakeZoom();
         double flashSetting = CloverClientConfig.screenFlash();
         double struck = 0.0;
         ClientHitFeel.Hit hit = null;
         ClientHitFeel.Hit struckBy = null;
         HitFeelRules.ImpactFrame frame = null;

         for (int n = 0; n < LIVE.size(); n++) {
            ClientHitFeel.Hit h = LIVE.get(n);
            double age = t - h.t;
            if (!(age < 0.0)) {
               HitFeelRules.ImpactFrame f = h.impact ? HitFeelRules.impactAt(d, h.tier, age, slider) : null;
               if (f != null) {
                  frame = f;
                  hit = h;
               }

               double k = h.role == 1 ? HitFeelRules.flashAt(d, h.tier, age) * h.scale : 0.0;
               if (k > struck) {
                  struck = k;
                  struckBy = h;
               }
            }
         }

         HitFeelRules.ImpactStyle style = frame == null ? null : d.impact().styles().get(frame.style());
         double edge = (style != null ? style.tintK() * frame.k() : struck * d.flash().vignette()) * flashSetting;
         if (style != null || !(edge <= 0.0)) {
            Matrix4fc projection = CloverBookViewProjection.worldProjection();
            float sx = 1.0F / projection.m00();
            float sy = 1.0F / projection.m11();
            view.invert(INVERSE);
            if (edge > 0.0) {
               float[] c = style != null ? tone(hit, style.tint(), d) : struckBy.rim;
               float[] q = new float[12];

               for (int i = 0; i < 4; i++) {
                  INVERSE.transformPosition(POINT.set((i != 1 && i != 2 ? -1 : 1) * sx, (i >= 2 ? 1 : -1) * sy, -1.0F));
                  q[3 * i] = POINT.x;
                  q[3 * i + 1] = POINT.y;
                  q[3 * i + 2] = POINT.z;
               }

               ClientHitFeelGpu.quad(
                  q[0],
                  q[1],
                  q[2],
                  q[3],
                  q[4],
                  q[5],
                  q[6],
                  q[7],
                  q[8],
                  q[9],
                  q[10],
                  q[11],
                  c,
                  (float)edge,
                  (float)(style != null ? d.impact().tintFrom() : 0.55)
               );
            }

            if (style != null) {
               double hx = 0.0;
               double hy = 0.0;
               if (hit.role != 1) {
                  projection.mul(view, CLIP).transform(PROJECTED.set((float)(hit.x - eye.x), (float)(hit.y - eye.y), (float)(hit.z - eye.z), 1.0F));
                  if (PROJECTED.w > 1.0E-4) {
                     hx = PROJECTED.x / PROJECTED.w;
                     hy = PROJECTED.y / PROJECTED.w;
                  }
               }

               Window window = mc.getWindow();
               float alpha = "ink".equals(frame.style()) ? 1.0F : (float)flashSetting;

               for (double[] tri : HitFeelRules.impactLines(
                  d, hit.seed, frame.frame(), hx, hy, (double)window.getWidth() / window.getHeight(), hit.tier.lines(), frame.k()
               )) {
                  float[] c = tone(hit, tri[6] == 0.0 ? style.outer() : style.inner(), d);

                  for (int v = 0; v < 6; v += 2) {
                     INVERSE.transformPosition(POINT.set((float)tri[v] * sx, (float)tri[v + 1] * sy, -1.0F));
                     if (!ClientHitFeelGpu.flat(POINT.x, POINT.y, POINT.z, c, alpha)) {
                        return;
                     }
                  }
               }
            }
         }
      }
   }

   private static float[] tone(ClientHitFeel.Hit h, String name, HitFeelRules.Data d) {
      return switch (name) {
         case "ink" -> h.ink;
         case "rim" -> h.rim;
         case "kill" -> rgb(d.impact().kill());
         default -> WHITE;
      };
   }

   private static void paintRows() {
      HitFeelRules.Data d = HitFeelRules.data();
      int i = 0;

      for (HitFeelRules.Element e : d.elements().values()) {
         if (i >= ROWS.length) {
            break;
         }

         float[] core = rgb(e.core());
         float[] rim = rgb(e.rim());
         float mix = Math.max(core[0], Math.max(core[1], core[2])) < 0.35F ? 1.0F : 0.6F;
         rowColour[i++] = pack(core[0] + (rim[0] - core[0]) * mix, core[1] + (rim[1] - core[1]) * mix, core[2] + (rim[2] - core[2]) * mix);
      }

      uploadRows(-1);
      rowsReady = true;
   }

   private static int pack(float r, float g, float b) {
      return Math.round(r * 255.0F) << 16 | Math.round(g * 255.0F) << 8 | Math.round(b * 255.0F);
   }

   private static void uploadRows(int only) {
      DynamicTexture texture = ((OverlayTextureAccessor)Minecraft.getInstance().gameRenderer.overlayTexture()).blockclover$texture();
      NativeImage pixels = texture.getPixels();
      if (pixels != null) {
         for (int i = 0; i < ROWS.length; i++) {
            if (only < 0 || i == only) {
               for (int x = 0; x < 16; x++) {
                  pixels.setPixel(x, ROWS[i], Math.round((1.0F - x / 15.0F) * 255.0F) << 24 | rowColour[i]);
               }
            }
         }

         texture.upload();
      }
   }

   private static int flashRow(HitFeelRules.Data d, String family, float[] flash) {
      int i = 0;

      for (String name : d.elements().keySet()) {
         if (name.equals(family)) {
            break;
         }

         i++;
      }

      i %= ROWS.length;
      int colour = pack(flash[0], flash[1], flash[2]);
      if (rowColour[i] != colour) {
         rowColour[i] = colour;
         uploadRows(i);
      }

      return i;
   }

   public static int flashOverlay(int entity) {
      HitFeelRules.Data d = HitFeelRules.data();
      double best = 0.0;
      double t = clock();
      int row = 0;

      for (int n = 0; n < LIVE.size(); n++) {
         ClientHitFeel.Hit h = LIVE.get(n);
         if (h.victim == entity) {
            double k = HitFeelRules.flashAt(d, h.tier, t - h.t) * h.scale;
            if (k > best) {
               best = k;
               row = h.row;
            }
         }
      }

      int u = (int)Math.round(Math.min(1.0, best) * 15.0);
      return u <= 0 ? 0 : OverlayTexture.pack(u, ROWS[row]);
   }

   public static boolean flashing() {
      return flashing;
   }

   public static int flashOverlay(EntityRenderState state) {
      Integer overlay = (Integer)state.getRenderData(FLASH);
      return overlay == null ? 0 : overlay;
   }

   private static void tagGeckoFlash(CompileEntityRenderStateEvent e) {
      int overlay = flashing ? flashOverlay(e.getAnimatable().getId()) : 0;
      if (overlay != 0 && e.getRenderState() instanceof GeoRenderState state) {
         state.addGeckolibData(DataTickets.PACKED_OVERLAY, overlay);
         state.addGeckolibData(DataTickets.PACKED_LIGHT, 15728880);
      }
   }

   private static void tagFlash(Entity entity, EntityRenderState state) {
      if (flashing) {
         int overlay = flashOverlay(entity.getId());
         if (overlay != 0) {
            state.setRenderData(FLASH, overlay);
            state.lightCoords = 15728880;
         }
      }
   }

   private static void mark(GuiGraphicsExtractor g, DeltaTracker delta) {
      if (MARKS.isEmpty()) {
         paintMarks();
      } else if (markProbe.id() == null) {
         uploadMarks();
      }

      if (!LIVE.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && !mc.gui.hud.isHidden() && !CloverImpactShake.suppressed()) {
            HitFeelRules.Data d = HitFeelRules.data();
            double t = clock();
            ClientHitFeel.Hit hit = null;
            double[] shown = null;

            for (int n = 0; n < LIVE.size(); n++) {
               ClientHitFeel.Hit h = LIVE.get(n);
               if (h.role == 0 && !(t < h.t)) {
                  double[] m = HitFeelRules.markAt(d, h.tierName, t - h.t);
                  if (m[1] > 0.0) {
                     hit = h;
                     shown = m;
                  }
               }
            }

            CloverUiTexture[] pair = hit == null ? null : MARKS.get(hit.tier.mark());
            if (pair != null) {
               Window window = mc.getWindow();
               int rows = d.marks().get(hit.tier.mark()).size() + 2;
               float texel = (float)(Math.max(2L, Math.round(window.getHeight() / 240.0)) * shown[0] / window.getGuiScale());
               int alpha = (int)Math.round(shown[1] * 255.0) << 24;
               g.pose().pushMatrix();
               g.pose().translate(window.getGuiScaledWidth() / 2.0F, window.getGuiScaledHeight() / 2.0F);
               g.pose().scale(texel);
               g.pose().translate(-rows / 2.0F, -rows / 2.0F);
               pair[0].draw(g, 0, 0, 0, 0, rows, rows, alpha | 16777215);
               pair[1].draw(g, 0, 0, 0, 0, rows, rows, alpha | (hit.kill ? Integer.parseInt(d.mark().kill().substring(1), 16) : hit.rimArgb));
               g.pose().popMatrix();
               markDraws++;
            }
         }
      }
   }

   private static void paintMarks() {
      HitFeelRules.Data d = HitFeelRules.data();
      int main = 0xFF000000 | Integer.parseInt(d.mark().main().substring(1), 16);
      int edge = -654311424 | Integer.parseInt(d.mark().edge().substring(1), 16);

      for (Entry<String, List<String>> e : d.marks().entrySet()) {
         List<String> rows = e.getValue();
         int n = rows.size() + 2;
         CloverTexelSurface base = new CloverTexelSurface(n, n);
         CloverTexelSurface accent = new CloverTexelSurface(n, n);

         for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
               char c = at(rows, x - 1, y - 1);
               if (c == '#') {
                  base.px(x, y, main);
               } else if (c == '+') {
                  accent.px(x, y, -1);
               } else if (at(rows, x, y - 1) != '.' || at(rows, x - 2, y - 1) != '.' || at(rows, x - 1, y) != '.' || at(rows, x - 1, y - 2) != '.') {
                  base.px(x, y, edge);
               }
            }
         }

         MARKS.put(e.getKey(), new CloverUiTexture[]{new CloverUiTexture("hit_mark_" + e.getKey()), new CloverUiTexture("hit_mark_" + e.getKey() + "_accent")});
         MARK_ART.put(e.getKey(), new CloverTexelSurface[]{base, accent});
      }

      markProbe = MARKS.values().iterator().next()[0];
      uploadMarks();
   }

   private static void uploadMarks() {
      for (Entry<String, CloverUiTexture[]> e : MARKS.entrySet()) {
         for (int i = 0; i < 2; i++) {
            e.getValue()[i].upload(MARK_ART.get(e.getKey())[i]);
         }
      }
   }

   private static char at(List<String> rows, int x, int y) {
      return y >= 0 && y < rows.size() && x >= 0 && x < rows.get(y).length() ? rows.get(y).charAt(x) : '.';
   }

   public static void qaEnabled(boolean on) {
      enabled = on;
      if (!on) {
         reset();
      }
   }

   public static void qaPlanLog(@Nullable List<String> log) {
      planLog = log;
   }

   public static void qaTap(@Nullable List<HitFeelPayload> tap) {
      qaTap = tap;
   }

   public static double qaTrauma() {
      return HitFeelRules.traumaAt(HitFeelRules.data(), viewer, clock());
   }

   public static double qaFov() {
      return fov;
   }

   public static int qaVoxels() {
      return drawnVoxels;
   }

   public static Vec3 qaOffset() {
      return lastOffset;
   }

   public static int qaMarkDraws() {
      return markDraws;
   }

   public static int qaLive() {
      return LIVE.size();
   }

   public static double qaLastHitMs(int tier) {
      return lastTierMs[tier];
   }

   public static double qaClock() {
      return clock();
   }

   public static long qaSpentNanos(boolean on) {
      long spent = spentNanos;
      spentNanos = 0L;
      timing = on;
      return spent;
   }

   static {
      STAMPS.defaultReturnValue(-1.0E12);
   }

   public record Event(HitFeelPayload hit, double ms) {
   }

   private static final class Hit {
      double t;
      double scale;
      double size;
      double life;
      double light;
      double x;
      double y;
      double z;
      double ground;
      final double[] dir = new double[3];
      int role;
      int victim;
      int seed;
      int row;
      boolean impact;
      boolean kill;
      String tierName;
      String shape;
      HitFeelRules.Tier tier;
      HitFeelRules.CamHit cam;
      float[] core;
      float[] rim;
      float[] shade;
      float[] ink;
      float[] flash;
      int rimArgb;
   }
}
