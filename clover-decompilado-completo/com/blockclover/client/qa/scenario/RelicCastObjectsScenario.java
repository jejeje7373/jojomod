package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxMove;
import com.blockclover.client.magic.vfx.CloverVfxSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.Slot;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class RelicCastObjectsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1303;
   private static final int HOME_Z = -1288;
   private static final String TOME = "demo_tome_cast";
   private static final String SCROLL = "demo_scroll_cast";
   private static final String WATER = "scroll_cast_water";
   private static final String TOME_WALK = "demo_tome_cast_walk";
   private static final String SCROLL_WALK = "demo_scroll_cast_walk";
   private static final List<String> MOVES = List.of("demo_tome_cast", "demo_scroll_cast", "scroll_cast_water", "demo_tome_cast_walk", "demo_scroll_cast_walk");
   private static final int[] TOME_BEATS = new int[]{4, 9, 14, 18, 44};
   private static final int[] SCROLL_BEATS = new int[]{3, 12, 30, 46, 58};
   private static final Set<String> STRICT_CROSSHAIR = Set.of(
      "demo_tome_cast_t4",
      "demo_tome_cast_t9",
      "demo_tome_cast_t14",
      "demo_tome_cast_t44",
      "demo_scroll_cast_t3",
      "demo_scroll_cast_t30",
      "demo_scroll_cast_t46",
      "demo_scroll_cast_t58",
      "scroll_cast_water_t3",
      "scroll_cast_water_t12",
      "scroll_cast_water_t30",
      "scroll_cast_water_t46",
      "scroll_cast_water_t58"
   );
   private static final String[] VIEWS = new String[]{"fp", "shoulder", "side", "onlooker"};
   private static final double[][] LENSES = new double[][]{{-4.0, 1.3, 0.0}, {3.0, 1.6, 5.0}};
   private ArmorStand lens;
   private Vec3 spot = Vec3.ZERO;
   private CastStartPayload cast;
   private CloverCastTable savedTable;
   private final List<String[]> pairs = new ArrayList<>();
   private int settle;

   @Override
   public String description() {
      return "Tome and scroll cast objects in game: tome at the left hand, scroll burn/char/crumble, no pure white, crosshair clear";
   }

   @Override
   public long timeoutSeconds() {
      return 280L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.command("unfreeze_first", GAME, 0.3F, "tick unfreeze");
      int[] n = new int[]{0};

      for (String c : List.of(
         "time set noon",
         "weather clear",
         "gamerule advance_time false",
         "gamemode adventure @p",
         "clear @p",
         "effect give @p minecraft:resistance 600 4 true",
         "effect give @p minecraft:saturation 600 1 true"
      )) {
         s.command("stage_" + n[0]++, GAME, 0.4F, c);
      }

      s.action("safe_ground", GAME, 0.6F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(81, -81).getHeight(Types.MOTION_BLOCKING, 1303, -1288) + 1;

         for (int x = 1295; x <= 1311; x++) {
            for (int z = -1298; z <= -1280; z++) {
               level.setBlockAndUpdate(new BlockPos(x, y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

               for (int h = 0; h < 4; h++) {
                  level.setBlockAndUpdate(new BlockPos(x, y + h, z), Blocks.AIR.defaultBlockState());
               }
            }
         }

         p.teleportTo(level, 1303.5, y, -1287.5, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         return null;
      }));
      s.waitFor(
         "on_ground", GAME, 0.2F, 8.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getX() - 1303.5) < 0.3 && Math.abs(mc.player.getZ() - -1287.5) < 0.3
      );
      s.action("spot_and_rows", GAME, 0.3F, (mc, a) -> {
         this.spot = mc.player.position();
         this.injectRows(a);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.action("exact_tick", GAME, 0.0F, (mc, a) -> CloverMoveVfxRenderer.qaExactTick(true));
      this.standing(s, "demo_tome_cast", Slot.TOME, TOME_BEATS);
      this.standing(s, "demo_scroll_cast", Slot.SCROLL, SCROLL_BEATS);
      this.standing(s, "scroll_cast_water", Slot.SCROLL, SCROLL_BEATS);
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.action("live_tick", GAME, 0.0F, (mc, a) -> CloverMoveVfxRenderer.qaExactTick(false));
      this.walking(s, "demo_tome_cast_walk", Slot.TOME, 18);
      this.walking(s, "demo_scroll_cast_walk", Slot.SCROLL, 12);
      s.waitFor("frames_written", GAME, 0.5F, 15.0F, mc -> this.pairs.stream().allMatch(p -> Files.exists(shot(s, p[0])) && Files.exists(shot(s, p[1]))));
      s.action("pixels", GAME, 0.5F, (mc, a) -> this.pixels(a));
      s.action("restore", GAME, 0.0F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   private void standing(ClientAudit.Script s, String move, Slot slot, int[] ticks) {
      s.command(move + "_freeze", GAME, 0.0F, "tick freeze");
      s.action(move + "_home", GAME, 0.2F, (mc, a) -> this.home(mc, 0.0));
      s.waitFor(move + "_home_settled", GAME, 0.2F, 4.0F, mc -> mc.player.position().distanceTo(this.spot) < 0.05);
      s.action(move + "_start", GAME, 0.2F, (mc, a) -> this.start(mc, a, move, slot));
      int at = 0;

      for (int t : ticks) {
         s.command(move + "_step_" + t, GAME, 0.0F, "tick step " + (t - at));
         at = t;
         s.waitFor(move + "_t" + t + "_reached", GAME, 0.0F, 6.0F, mc -> mc.level.getGameTime() - this.cast.startTick() >= t);
         s.action(move + "_t" + t + "_layers", GAME, 0.1F, (mc, a) -> this.layers(mc, a, move, t));

         for (String view : VIEWS) {
            this.shoot(s, move + "_t" + t, view);
         }
      }

      s.action(move + "_view_reset", GAME, 0.0F, (mc, a) -> this.view(mc, a, "shoulder"));
   }

   private void walking(ClientAudit.Script s, String move, Slot slot, int beat) {
      for (String view : VIEWS) {
         String id = move + "_t" + beat + "_" + view;
         s.action(id + "_back", GAME, 0.1F, (mc, a) -> this.home(mc, -5.5));
         s.waitFor(id + "_back_settled", GAME, 0.2F, 4.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getZ() - (this.spot.z - 5.5)) < 0.1);
         s.action(id + "_view", GAME, 0.0F, (mc, a) -> this.view(mc, a, view.equals("fp") ? "fp" : "shoulder"));
         s.action(id + "_walk", GAME, 0.6F, (mc, a) -> mc.options.keyUp.setDown(true));
         s.waitFor(id + "_walking", GAME, 0.0F, 3.0F, mc -> mc.player.getDeltaMovement().horizontalDistance() > 0.1);
         s.action(id + "_start", GAME, 0.0F, (mc, a) -> this.start(mc, a, move, slot));
         s.waitFor(id + "_beat", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.cast.startTick() >= beat);
         s.action(id + "_layers", GAME, 0.0F, (mc, a) -> {
            if (!view.equals("fp") && !view.equals("shoulder")) {
               this.view(mc, a, view);
            }

            this.layers(mc, a, move + "_" + view, beat);
            a.log(String.format(Locale.ROOT, "%s still walking at the beat: speed %.3f b/t", id, mc.player.getDeltaMovement().horizontalDistance()));
         });
         this.pair(s, id, 0.0F, 0.1F);
         s.action(id + "_stop", GAME, 0.15F, (mc, a) -> mc.options.keyUp.setDown(false));
         s.waitFor(id + "_cast_over", GAME, 0.0F, 6.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      }

      s.action(move + "_view_reset", GAME, 0.0F, (mc, a) -> this.view(mc, a, "shoulder"));
   }

   private void shoot(ClientAudit.Script s, String shot, String view) {
      String id = shot + "_" + view;
      s.action(id + "_view", GAME, 0.0F, (mc, a) -> {
         this.view(mc, a, view);
         this.settle = 0;
      });
      s.waitFor(id + "_settled", GAME, 0.0F, 3.0F, mc -> ++this.settle >= 14);
      s.action(id + "_drawn", GAME, 0.0F, (mc, a) -> this.drawn(a, id));
      this.pair(s, id, 0.0F, 0.2F);
   }

   private void pair(ClientAudit.Script s, String id, float shown, float hidden) {
      this.pairs.add(new String[]{id, id + "_hidden"});
      s.capture(id, GAME, shown);
      s.action(id + "_hide", GAME, shown + 0.05F, (mc, a) -> CloverMoveVfxRenderer.qaHide(true));
      s.capture(id + "_hidden", GAME, hidden + 0.05F);
      s.action(id + "_unhide", GAME, hidden + 0.1F, (mc, a) -> CloverMoveVfxRenderer.qaHide(false));
   }

   private void view(Minecraft mc, ClientAudit.Script a, String view) {
      a.log(
         String.format(
            Locale.ROOT,
            "view %s: player %.2f %.2f %.2f (spot %.2f %.2f %.2f), health %.1f",
            view,
            mc.player.getX(),
            mc.player.getY(),
            mc.player.getZ(),
            this.spot.x,
            this.spot.y,
            this.spot.z,
            mc.player.getHealth()
         )
      );
      boolean lensView = !view.equals("fp") && !view.equals("shoulder");
      if (mc.gui.hud.isHidden() != lensView) {
         mc.gui.hud.toggle();
      }

      switch (view) {
         case "fp":
            mc.setCameraEntity(mc.player);
            CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            break;
         case "shoulder":
            CloverClientConfig.clearFramingPreview();
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            break;
         default:
            double[] o = LENSES[view.equals("side") ? 0 : 1];
            Vec3 eye = mc.player.position().add(o[0], o[1], o[2]);
            Vec3 to = mc.player.position().add(0.0, 1.1, 0.0).subtract(eye);
            float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
            if (this.lens == null || this.lens.level() != mc.level) {
               this.lens = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            }

            this.lens.snapTo(eye.x, eye.y - this.lens.getEyeHeight(), eye.z, yaw, pitch);
            this.lens.setYHeadRot(yaw);
            this.lens.xRotO = pitch;
            this.lens.yRotO = yaw;
            this.lens.yHeadRotO = yaw;
            CloverClientConfig.clearFramingPreview();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(this.lens);
      }
   }

   private void home(Minecraft mc, double dz) throws Exception {
      HageQa.onServer(mc, p -> {
         p.teleportTo(p.level().getServer().overworld(), this.spot.x, this.spot.y, this.spot.z + dz, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         return null;
      });
   }

   private void start(Minecraft mc, ClientAudit.Script a, String move, Slot slot) throws Exception {
      LocalPlayer p = mc.player;
      long now = mc.level.getGameTime();
      Vec3 aim = p.getEyePosition().add(p.getLookAngle().scale(8.0));
      this.cast = new CastStartPayload(p.getId(), move, now, p.position(), p.getYRot(), p.getXRot(), aim, p.getY(), 7, slot.ordinal());
      Method start = ClientCasts.class.getDeclaredMethod("start", CastStartPayload.class, boolean.class);
      start.setAccessible(true);
      start.invoke(null, this.cast, true);
      CastStartPayload running = ClientCasts.active(p.getId(), now);
      CloverActiveCasts.Cast drawn = CloverActiveCasts.get(p.getId());
      HageQa.result(
         a,
         move + "_started",
         running != null && move.equals(running.moveId()) && drawn != null && move.equals(drawn.move().id()),
         "client cast " + (running != null) + ", vfx cast " + (drawn != null) + ", move known " + (CloverGrimoires.move(move) != null)
      );
   }

   private void layers(Minecraft mc, ClientAudit.Script a, String name, int tick) {
      CloverActiveCasts.Cast c = CloverActiveCasts.get(mc.player.getId());
      if (c == null) {
         a.fail(name + "_t" + tick + ": no vfx cast");
      } else {
         final List<CloverVfxMove.Layer> ids = c.move().layers();
         final Set<String> visible = new LinkedHashSet<>();
         final double[] mouth = new double[3];
         final boolean[] mouthSeen = new boolean[]{false};
         c.source()
            .evaluate(
               tick,
               new CloverVfxSource.Sink() {
                  {
                     Objects.requireNonNull(RelicCastObjectsScenario.this);
                  }

                  @Override
                  public void particle(
                     int l,
                     double x,
                     double y,
                     double z,
                     int sizePx,
                     int frame,
                     String palA,
                     String palB,
                     double mix,
                     int shift,
                     double dissolve,
                     int seed,
                     int rot,
                     double[] span
                  ) {
                     visible.add(ids.get(l).id());
                  }

                  @Override
                  public void sprite(
                     int l,
                     double x,
                     double y,
                     double z,
                     int w,
                     int h,
                     int frame,
                     String palA,
                     String palB,
                     double mix,
                     int shift,
                     double dissolve,
                     boolean hasSpan,
                     double sx,
                     double sy,
                     double sz,
                     double revealed
                  ) {
                     visible.add(ids.get(l).id());
                  }

                  @Override
                  public void model(
                     int l,
                     double x,
                     double y,
                     double z,
                     double rx,
                     double ry,
                     double rz,
                     boolean hasFacing,
                     double yaw,
                     double pitch,
                     double roll,
                     double scale,
                     String clip,
                     double clipTime,
                     int frame,
                     String palA,
                     String palB,
                     double mix,
                     int shift,
                     double dissolve
                  ) {
                     visible.add(ids.get(l).id());
                     if (ids.get(l).id().equals("source_mouth")) {
                        mouth[0] = x;
                        mouth[1] = y;
                        mouth[2] = z;
                        mouthSeen[0] = true;
                     }
                  }

                  @Override
                  public void screen(int l, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
                     visible.add(ids.get(l).id());
                  }
               }
            );
         a.log(name + "_t" + tick + " layers " + visible);
         HageQa.result(a, name + "_t" + tick + "_source_mouth", mouthSeen[0], "source_mouth evaluated");
         if (name.startsWith("demo_tome") && tick == 9) {
            boolean openOk = visible.contains("src_open_ring")
               && visible.contains("src_open_ground_light")
               && visible.contains("src_open_book_ring")
               && visible.contains("src_open_wave")
               && !visible.contains("src_open_spiral");
            HageQa.result(a, name + "_t" + tick + "_tome_opening", openOk, "opening writing/rings/wave (no shut-cover clip) evaluated: " + visible);
         }

         if (name.startsWith("demo_tome") && tick == 14) {
            boolean openOk = visible.contains("src_open_ring")
               && visible.contains("src_open_ground_light")
               && visible.contains("src_open_book_ring")
               && visible.contains("src_open_spiral")
               && visible.contains("src_open_face_light")
               && visible.contains("src_open_hand_light");
            HageQa.result(a, name + "_t" + tick + "_tome_opening", openOk, "open-pages spiral/face+hand light evaluated: " + visible);
         }

         if (name.startsWith("demo_tome") && tick == 18) {
            boolean drawInOk = visible.contains("src_open_spiral") && visible.contains("src_open_ring");
            HageQa.result(a, name + "_t" + tick + "_tome_opening_draw_in", drawInOk, "letters/script drawing back into book & spell at emerge: " + visible);
         }

         if (name.startsWith("demo_tome") && tick == 44) {
            boolean doneOk = !visible.contains("src_open_ring") && !visible.contains("src_open_spiral");
            HageQa.result(a, name + "_t" + tick + "_tome_opening_done", doneOk, "opening finished cleanly: " + visible);
         }

         if (name.startsWith("demo_scroll") || name.startsWith("scroll_cast")) {
            HageQa.result(a, name + "_t" + tick + "_scroll_sign", visible.contains("scroll_sign"), "scroll_sign evaluated: " + visible);
         }

         if (mouthSeen[0]) {
            CloverCastRig rig = CloverCastRig.of(this.cast);
            if (rig == null) {
               a.fail(name + ": no rig");
            } else {
               double left = dist(mouth, rig.frame("left_hand", tick).at());
               double right = dist(mouth, rig.frame("right_hand", tick).at());
               String detail = String.format(Locale.ROOT, "source_mouth %.2f blocks from the left hand, %.2f from the right", left, right);
               if (name.startsWith("demo_tome")) {
                  HageQa.result(a, name + "_t" + tick + "_tome_at_left_hand", left < 0.6 && left < right, detail);
               } else {
                  a.log(name + "_t" + tick + " " + detail);
               }
            }
         }
      }
   }

   private void drawn(ClientAudit.Script a, String id) {
      CloverActiveCasts.Cast c = CloverActiveCasts.get(Minecraft.getInstance().player.getId());
      if (c == null) {
         a.fail(id + ": no vfx cast");
      } else {
         CloverVfxMove.Layer layer = c.move().layers().getFirst();
         String path = c.move().textures().get(layer.slot()).sheet().getPath();
         String sheet = path.substring(path.lastIndexOf(47) + 1);
         int quads = CloverMoveVfxRenderer.lastQuads(sheet) + CloverMoveVfxRenderer.lastHandQuads(sheet);
         HageQa.result(a, id + "_object_drawn", quads > 0, quads + " quads on " + sheet + ", " + CloverMoveVfxRenderer.lastQuads() + " in all");

         for (CloverVfxMove.Layer l : c.move().layers()) {
            if ("scroll_sign".equals(l.id())) {
               String sp = c.move().textures().get(l.slot()).sheet().getPath();
               String signSheet = sp.substring(sp.lastIndexOf(47) + 1);
               int sq = CloverMoveVfxRenderer.lastQuads(signSheet) + CloverMoveVfxRenderer.lastHandQuads(signSheet);
               if (!id.contains("_t12_") && !id.contains("_t30_")) {
                  a.log(id + " sign quads: " + sq + " on " + signSheet);
                  break;
               }

               HageQa.result(a, id + "_sign_drawn", sq > 0, sq + " quads on " + signSheet);
               break;
            }
         }
      }
   }

   private void pixels(ClientAudit.Script a) throws Exception {
      for (String[] p : this.pairs) {
         BufferedImage on = ImageIO.read(shot(a, p[0]).toFile());
         BufferedImage off = ImageIO.read(shot(a, p[1]).toFile());
         if (on != null && off != null && on.getWidth() == off.getWidth() && on.getHeight() == off.getHeight()) {
            int w = on.getWidth();
            int h = on.getHeight();
            int effect = 0;
            int white = 0;
            int box = 0;
            int covered = 0;
            int bx0 = (int)(w * 0.475);
            int bx1 = (int)(w * 0.525);
            int by0 = (int)(h * 0.475);
            int by1 = (int)(h * 0.525);

            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  int c = on.getRGB(x, y) & 16777215;
                  int d = off.getRGB(x, y) & 16777215;
                  boolean changed = Math.abs((c >> 16) - (d >> 16)) > 20
                     || Math.abs((c >> 8 & 0xFF) - (d >> 8 & 0xFF)) > 20
                     || Math.abs((c & 0xFF) - (d & 0xFF)) > 20;
                  boolean inBox = x >= bx0 && x < bx1 && y >= by0 && y < by1;
                  if (inBox) {
                     box++;
                  }

                  if (changed) {
                     effect++;
                     if (c == 16777215 && d != 16777215) {
                        white++;
                     }

                     if (inBox) {
                        covered++;
                     }
                  }
               }
            }

            HageQa.result(a, p[0] + "_no_pure_white", white <= 4, white + " pure-white pixels among " + effect + " effect pixels");
            if (p[0].endsWith("_fp")) {
               String shot = p[0].substring(0, p[0].length() - 3);
               double frac = (double)covered / Math.max(1, box);
               String detail = String.format(Locale.ROOT, "%.1f%% of the centre 5%% box changed by the effects", frac * 100.0);
               if (STRICT_CROSSHAIR.contains(shot)) {
                  HageQa.result(a, p[0] + "_crosshair_clear", frac < 0.15, detail);
               } else {
                  a.log(p[0] + " (spell out, not gated) " + detail);
               }
            }
         } else {
            a.fail(p[0] + ": unreadable frames");
         }
      }
   }

   private static Path shot(ClientAudit.Script s, String name) {
      return s.output().resolve("screenshots").resolve(name + ".png");
   }

   private static double dist(double[] u, double[] v) {
      return Math.sqrt((u[0] - v[0]) * (u[0] - v[0]) + (u[1] - v[1]) * (u[1] - v[1]) + (u[2] - v[2]) * (u[2] - v[2]));
   }

   private void injectRows(ClientAudit.Script a) throws Exception {
      this.savedTable = CloverCastTable.get();
      JsonObject json = this.savedTable.json().deepCopy();
      JsonObject casts = json.getAsJsonObject("casts");
      List<String> added = new ArrayList<>();

      for (String move : MOVES) {
         CloverCastTable.CastRow existing = this.savedTable.cast(move);
         if (existing != null) {
            String geo = "/assets/blockclover/geckolib/models/grimoire/" + existing.grimoire() + ".geo.json";
            if (CloverCastTable.class.getResource(geo) == null) {
               a.log(
                  "GAME BUG: cast row "
                     + move
                     + " names grimoire '"
                     + existing.grimoire()
                     + "' but "
                     + geo
                     + " is missing (no rig, no VFX); this run draws it on hage_three_leaf instead"
               );
               casts.getAsJsonObject(move).addProperty("grimoire", "hage_three_leaf");
               added.add(move + " (grimoire)");
            }
         } else {
            JsonObject cast;
            try (InputStream in = CloverCastTable.class.getResourceAsStream("/assets/blockclover/moves/" + move + ".json")) {
               if (in == null) {
                  a.fail(move + ": move file missing");
                  continue;
               }

               cast = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("cast");
            }

            JsonObject row = new JsonObject();
            row.addProperty("id", cast.get("id").getAsString());
            row.addProperty("label", move);
            row.addProperty("look", "commoner");
            row.addProperty("grimoire", "hage_three_leaf");
            row.addProperty("targetDistance", cast.get("targetDistance").getAsDouble());
            row.add("beats", cast.getAsJsonObject("beats").deepCopy());
            row.add("book", cast.getAsJsonObject("book").deepCopy());
            casts.add(cast.get("id").getAsString(), row);
            added.add(move);
         }
      }

      a.log(
         "cast rows already in casts.json: "
            + MOVES.stream().filter(m -> this.savedTable.cast(m) != null).toList()
            + "; added or patched in memory for this run: "
            + added
      );
      if (added.isEmpty()) {
         this.savedTable = null;
      } else {
         swapTable(CloverCastTable.parse(json));
      }
   }

   private static void swapTable(CloverCastTable table) throws Exception {
      Field instance = CloverCastTable.class.getDeclaredField("instance");
      instance.setAccessible(true);
      instance.set(null, table);
      Field loaded = CloverGrimoires.class.getDeclaredField("loaded");
      loaded.setAccessible(true);
      loaded.set(null, null);
   }

   @Override
   public void cleanup(Minecraft mc) {
      try {
         ClientAudit.Script.runCommand(mc, "tick unfreeze");
      } catch (RuntimeException var4) {
      }

      CloverMoveVfxRenderer.qaExactTick(false);
      CloverMoveVfxRenderer.qaHide(false);
      CloverClientConfig.clearFramingPreview();
      mc.options.keyUp.setDown(false);
      if (mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      if (mc.player != null) {
         mc.setCameraEntity(mc.player);
      }

      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      if (this.savedTable != null) {
         try {
            swapTable(this.savedTable);
         } catch (Exception var3) {
         }

         this.savedTable = null;
      }
   }
}
