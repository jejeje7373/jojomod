package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverYunoCrescentSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CastStartPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class KamaitachiPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "KamaQaA";
   private static final String USER_B = "KamaQaB";
   private static final int TRAVEL = 14;
   private static final int WINDOW = 14 + YunoCrescentKamaitachiMotion.AIM_UNTIL;
   private static final int MAX_LAG = 3;
   private static final double SWEEP_DEG = 20.0;
   private static final double HEADING_TOLERANCE = 4.0;
   private static final double BLOCKER_TOLERANCE = 10.0;
   private static final double ONLOOKER_TOLERANCE = 6.0;
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25596");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private boolean signalledReady;
   private String lastPhase = "";
   private String mode = "";
   private String trialId = "";
   private int trialIdx = -1;
   private int phaseTicks;
   private int castReqId;
   private long phaseServerTick;
   private boolean castSent;
   private boolean measured;
   private long castStart = -1L;
   private final Map<Long, Vec3> goals = new HashMap<>();
   private final Map<Long, Vec3> foe = new HashMap<>();
   private final List<Map<String, Object>> blades = new ArrayList<>();
   private final Map<String, Map<Long, Float>> yawLog = new LinkedHashMap<>();
   private static final int[] SHOT_AGES = new int[]{6, 12, 15, 19, 22};
   private final List<String> shots = new ArrayList<>();
   private final List<String> missingBlades = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public String description() {
      return "Two-client Crescent Kamaitachi live-aim PvP QA (role=" + this.role + ", server=" + this.server + ")";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action(
         "connect",
         ANY,
         0.0F,
         (mc, audit) -> {
            Files.createDirectories(this.coordDir.resolve("screenshots"));
            Files.writeString(this.coordDir.resolve("loading" + this.role), "ok");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_kama_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 560.0F, this::tickClient);
      s.action("write_yaw", ANY, 0.0F, (mc, audit) -> {
         releaseKeys(mc);
         Files.writeString(this.coordDir.resolve("castyaw_" + this.role + ".json"), JSON.toJson(this.yawLog));
      });
      s.waitFor("other_yaw", ANY, 0.0F, 60.0F, mc -> Files.exists(this.coordDir.resolve("castyaw_" + ("A".equals(this.role) ? "B" : "A") + ".json")));
      s.action(
         "write_metrics",
         ANY,
         0.0F,
         (mc, audit) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", this.role);
            m.put("screenshots", this.shots);
            if ("A".equals(this.role)) {
               double worstSweep = 0.0;
               double worstBlocker = 0.0;
               int sweepBlades = 0;
               int blockerBlades = 0;

               for (Map<String, Object> b : this.blades) {
                  String mode = (String)b.get("mode");
                  if (mode.equals("sweep")) {
                     sweepBlades++;
                     worstSweep = Math.max(worstSweep, (Double)b.get("crosshairErr"));
                  }

                  if (mode.equals("near_post") || mode.equals("ally_stand")) {
                     blockerBlades++;
                     worstBlocker = Math.max(worstBlocker, (Double)b.get("toTargetErr"));
                  }
               }

               m.put("worstSweepHeadingErr", worstSweep);
               m.put("worstBlockerHeadingErr", worstBlocker);
               m.put("blades", this.blades);
               m.put("missingBlades", this.missingBlades);
               HageQa.result(
                  audit,
                  "blade_follows_crosshair",
                  sweepBlades >= 12 && worstSweep <= 4.0 && this.missingBlades.isEmpty(),
                  "sweep blades=" + sweepBlades + " worst=" + fmt(worstSweep) + " deg (tolerance 4.0), missing=" + this.missingBlades
               );
               HageQa.result(
                  audit,
                  "near_blocker_not_sideways",
                  blockerBlades >= 8 && worstBlocker <= 10.0,
                  "blocker blades=" + blockerBlades + " worst=" + fmt(worstBlocker) + " deg off B"
               );
            } else {
               Map<String, double[]> onlooker = this.onlooker(mc);
               m.put("onlooker", onlooker);
               double worst = 0.0;
               double range = 360.0;

               for (double[] row : onlooker.values()) {
                  worst = Math.max(worst, row[0]);
                  if (row[2] > 0.0) {
                     range = Math.min(range, row[1]);
                  }
               }

               HageQa.result(
                  audit,
                  "onlooker_sees_turn",
                  !onlooker.isEmpty() && worst <= 6.0 && range >= 20.0,
                  "trials=" + onlooker.size() + " worst mean diff=" + fmt(worst) + " deg, smallest sweep range=" + fmt(range)
               );
            }

            Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
         }
      );
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.sized = true;
         }

         if (!this.signalledReady) {
            if (player(mc, "KamaQaA") == null || player(mc, "KamaQaB") == null) {
               return false;
            }

            this.signalledReady = true;
            writeQuiet(this.coordDir.resolve("ready" + this.role), "ok");
         }

         String raw = readQuiet(this.coordDir.resolve("phase.txt")).trim();
         if (!Files.exists(this.coordDir.resolve("done")) && !raw.startsWith("DONE:")) {
            if (!raw.isEmpty() && !raw.equals(this.lastPhase)) {
               this.onNewPhase(mc, raw);
            }

            if (this.trialIdx < 0) {
               return false;
            } else {
               this.phaseTicks++;
               AbstractClientPlayer caster = player(mc, "KamaQaA");
               AbstractClientPlayer other = player(mc, "KamaQaB");
               if (caster != null && other != null) {
                  long now = mc.level.getGameTime();
                  CastStartPayload cast = ClientCasts.active(caster.getId(), now);
                  if (cast != null && "yuno_crescent_kamaitachi".equals(cast.moveId()) && this.castStart < 0L && cast.startTick() >= this.phaseServerTick) {
                     this.castStart = cast.startTick();
                  }

                  long age = this.castStart < 0L ? -1L : now - this.castStart;
                  if (cast != null && age >= 0L && age <= WINDOW) {
                     this.yawLog.computeIfAbsent(this.trialId, k -> new LinkedHashMap<>()).put(now, cast.yaw());
                  }

                  if ("A".equals(this.role) && age >= WINDOW + 4) {
                     this.measure(mc, false);
                  }

                  if ("A".equals(this.role)) {
                     this.tickCaster(mc, other, age);
                  } else {
                     this.tickDefender(mc, caster, age);
                  }

                  this.shoot(mc, age);
                  return false;
               } else {
                  return false;
               }
            }
         } else {
            if ("A".equals(this.role)) {
               this.measure(mc, true);
            }

            releaseKeys(mc);
            return true;
         }
      } else {
         return Files.exists(this.coordDir.resolve("done"));
      }
   }

   private void onNewPhase(Minecraft mc, String raw) {
      String[] parts = raw.split(":");
      if (parts.length >= 3) {
         if ("A".equals(this.role)) {
            this.measure(mc, true);
         }

         this.lastPhase = raw;
         releaseKeys(mc);
         this.trialIdx = Integer.parseInt(parts[0]);
         this.mode = parts[1];
         this.trialId = parts[2];
         this.phaseServerTick = parts.length > 3 ? Long.parseLong(parts[3]) : mc.level.getGameTime();
         this.phaseTicks = 0;
         if ("A".equals(this.role)) {
            boolean first = this.trialId.equals("sweep_2") || this.trialId.equals("still_2");
            CloverTaskCamera.setQaAllowFirstPerson(first);
            mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
         }

         this.castSent = false;
         this.measured = false;
         this.castStart = -1L;
         this.goals.clear();
         this.foe.clear();
         this.aimStreak[0] = 0;
      }
   }

   private void tickCaster(Minecraft mc, AbstractClientPlayer target, long age) {
      Vec3 chest = target.position().add(0.0, 1.0, 0.0);
      Vec3 eye = mc.player.getEyePosition();
      Vec3 aim = chest;
      if (this.mode.equals("sweep") && age >= 0L && age <= WINDOW) {
         double turn = Math.toRadians(20.0 * Math.sin((Math.PI * 2) * age / WINDOW));
         double c = Math.cos(turn);
         double s = Math.sin(turn);
         Vec3 d = chest.subtract(eye);
         aim = eye.add(d.x * c - d.z * s, d.y, d.x * s + d.z * c);
      }

      boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
      if (firstPerson) {
         float[] r = CloverAimMath.rotation(aim.subtract(eye));
         mc.player.setYRot(r[0]);
         mc.player.setYHeadRot(r[0]);
         mc.player.setXRot(r[1]);
         mc.player.yRotO = r[0];
         mc.player.xRotO = r[1];
      } else {
         ShoulderAimScenario.aimAt(mc, aim, this.aimStreak, true);
      }

      long now = mc.level.getGameTime();
      Vec3 goal = firstPerson ? plainLookGoal(mc) : CloverShoulderAim.shotTarget(mc.player, 1.0F, 16.0);
      if (goal != null) {
         this.goals.put(now, goal);
      }

      this.foe.put(now, target.position());
      if (!this.castSent && this.phaseTicks >= 12) {
         int page = page();
         if (page >= 0) {
            this.castSent = true;
            CloverShoulderAim.resend(mc.player);
            ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
         }
      }
   }

   private void tickDefender(Minecraft mc, AbstractClientPlayer caster, long age) {
      if (this.phaseTicks >= 8 && !this.mode.equals("sweep") && !this.mode.equals("still")) {
         boolean ad = this.phaseTicks / 8 % 2 == 0;
         String var6 = this.mode;
         switch (var6) {
            case "strafe_walk":
               walk(mc, -90.0F, false);
               break;
            case "strafe_sprint":
               walk(mc, -90.0F, true);
               break;
            case "strafe_ad":
               walk(mc, ad ? -90.0F : 90.0F, false);
               break;
            case "juke_walk":
            case "juke_sprint":
               walk(mc, age > 14L ? 90.0F : -90.0F, this.mode.equals("juke_sprint"));
               break;
            case "sidestep_after_lock":
               if (age >= 14L) {
                  walk(mc, -90.0F, true);
               } else {
                  releaseKeys(mc);
               }
               break;
            default:
               releaseKeys(mc);
         }
      } else {
         releaseKeys(mc);
         if (this.mode.equals("sweep") || this.mode.equals("still")) {
            faceCaster(mc, caster);
         }
      }
   }

   private void measure(Minecraft mc, boolean force) {
      if (!this.measured && this.castStart >= 0L && mc.player != null) {
         long age = mc.level.getGameTime() - this.castStart;
         boolean all = true;

         for (int n = 0; n < 5; n++) {
            all &= CloverYunoCrescentSource.end(mc.player.getId(), this.castStart, n) != null;
         }

         if (all || force || age >= WINDOW + 10) {
            this.measured = true;

            for (int n = 0; n < 5; n++) {
               Vec3 end = CloverYunoCrescentSource.end(mc.player.getId(), this.castStart, n);
               long launch = this.castStart + 14L + YunoCrescentKamaitachiMotion.launchOf(n);
               Vec3 at = CloverYunoCrescentSource.origin(mc.player.getId(), this.castStart, n);
               if (end != null && at != null) {
                  double blade = yaw(end.subtract(at));
                  double atLaunch = Double.NaN;
                  double best = Double.POSITIVE_INFINITY;
                  int bestLag = -1;

                  for (int lag = 0; lag <= 3; lag++) {
                     Vec3 goal = this.goals.get(launch - lag);
                     if (goal != null) {
                        double err = Math.abs(Mth.wrapDegrees(blade - yaw(goal.subtract(at))));
                        if (lag == 0) {
                           atLaunch = err;
                        }

                        if (err < best) {
                           best = err;
                           bestLag = lag;
                        }
                     }
                  }

                  Vec3 b = this.foe.get(launch);
                  Map<String, Object> row = new LinkedHashMap<>();
                  row.put("trial", this.trialId);
                  row.put("mode", this.mode);
                  row.put("blade", n);
                  row.put("contact", CloverYunoCrescentSource.contact(mc.player.getId(), this.castStart, n));
                  row.put("crosshairErr", round(best));
                  row.put("crosshairErrAtLaunch", round(atLaunch));
                  row.put("lagTicks", bestLag);
                  row.put("from", List.of(round(at.x), round(at.y), round(at.z)));
                  row.put("end", List.of(round(end.x), round(end.y), round(end.z)));
                  row.put("toTargetErr", b == null ? Double.NaN : round(Math.abs(Mth.wrapDegrees(blade - yaw(b.subtract(at))))));
                  this.blades.add(row);
               } else {
                  this.missingBlades.add(this.trialId + "#" + n);
               }
            }
         }
      }
   }

   private static Vec3 plainLookGoal(Minecraft mc) {
      LocalPlayer p = mc.player;
      Vec3 eye = p.getEyePosition();
      Vec3 look = CloverCastRules.lookVector(p.getYRot(), p.getXRot());
      Vec3 end = CloverCastRules.aimEnd(eye, look);
      BlockHitResult block = SpellClip.clip(mc.level, eye, end, p);
      Vec3 blockHit = block.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? null : block.getLocation();
      Vec3 to = blockHit != null ? blockHit : end;
      EntityHitResult hit = ProjectileUtil.getEntityHitResult(
         p,
         eye,
         to,
         p.getBoundingBox().expandTowards(to.subtract(eye)).inflate(1.0),
         e -> !e.isSpectator() && e.isPickable() && e.isAlive(),
         eye.distanceToSqr(to)
      );
      Vec3 point = CloverCastRules.pickAim(eye, look, blockHit, hit == null ? null : hit.getLocation());
      return CloverAimMath.shotGoal(
         eye, eye, point, 16.0, hit != null && hit.getEntity() instanceof LivingEntity ? CloverAimMath.Under.TARGET : CloverAimMath.Under.NOTHING
      );
   }

   private Map<String, double[]> onlooker(Minecraft mc) {
      Map<String, double[]> out = new LinkedHashMap<>();

      JsonObject caster;
      try {
         caster = JsonParser.parseString(Files.readString(this.coordDir.resolve("castyaw_A.json"))).getAsJsonObject();
      } catch (RuntimeException | IOException var22) {
         return out;
      }

      for (Entry<String, Map<Long, Float>> trial : this.yawLog.entrySet()) {
         String id = trial.getKey();
         if ((id.startsWith("sweep") || id.startsWith("near_post")) && caster.has(id)) {
            JsonObject own = caster.getAsJsonObject(id);
            double best = Double.POSITIVE_INFINITY;
            double lo = 360.0;
            double hi = -360.0;
            Float first = null;

            for (float y : trial.getValue().values()) {
               if (first == null) {
                  first = y;
               }

               double u = Mth.wrapDegrees(y - first);
               lo = Math.min(lo, u);
               hi = Math.max(hi, u);
            }

            for (int lag = 0; lag <= 4; lag++) {
               double sum = 0.0;
               int count = 0;

               for (Entry<Long, Float> e : trial.getValue().entrySet()) {
                  String key = Long.toString(e.getKey() - lag);
                  if (own.has(key)) {
                     sum += Math.abs(Mth.wrapDegrees(e.getValue() - own.get(key).getAsFloat()));
                     count++;
                  }
               }

               if (count >= 10) {
                  best = Math.min(best, sum / count);
               }
            }

            out.put(id, new double[]{round(best), round(hi - lo), id.startsWith("sweep") ? 1.0 : 0.0});
         }
      }

      return out;
   }

   private static void faceCaster(Minecraft mc, AbstractClientPlayer caster) {
      float[] r = CloverAimMath.rotation(caster.position().add(0.0, 1.2, 0.0).subtract(mc.player.getEyePosition()));
      mc.player.setYRot(r[0]);
      mc.player.setYHeadRot(r[0]);
      mc.player.setXRot(r[1]);
   }

   private void shoot(Minecraft mc, long age) {
      if (age >= 0L && (this.trialId.equals("sweep_1") || this.trialId.equals("sweep_2") || this.trialId.equals("still_1") || this.trialId.equals("still_2"))) {
         for (int a : SHOT_AGES) {
            String name = this.role.toLowerCase(Locale.ROOT) + "_" + this.trialId + "_t" + a + ".png";
            if (age >= a && age <= a + 2 && !this.shots.contains(name)) {
               this.shots.add(name);
               Screenshot.grab(this.coordDir.toFile(), name, mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
            }
         }
      }
   }

   private static void walk(Minecraft mc, float yaw, boolean sprint) {
      mc.player.setYRot(yaw);
      mc.player.setYHeadRot(yaw);
      mc.player.setXRot(10.0F);
      mc.options.keyUp.setDown(true);
      mc.options.keySprint.setDown(sprint);
      mc.player.setSprinting(sprint);
   }

   private static double yaw(Vec3 d) {
      return CloverAimMath.rotation(d)[0];
   }

   private static double round(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private static int page() {
      CloverGrimoires.Book book = CloverGrimoires.book("yuno");
      if (book == null) {
         return -1;
      } else {
         for (int i = 0; i < book.moves().size(); i++) {
            if ("yuno_crescent_kamaitachi".equals(book.moves().get(i).id())) {
               return i;
            }
         }

         return -1;
      }
   }

   @Nullable
   private static AbstractClientPlayer player(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (name.equals(p.getPlainTextName())) {
            return p;
         }
      }

      return null;
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.keyShift.setDown(false);
   }

   private static String readQuiet(Path p) {
      try {
         return Files.exists(p) ? Files.readString(p) : "";
      } catch (IOException var2) {
         return "";
      }
   }

   private static void writeQuiet(Path p, String s) {
      try {
         Files.createDirectories(p.getParent());
         Files.writeString(p, s);
      } catch (IOException var3) {
      }
   }
}
