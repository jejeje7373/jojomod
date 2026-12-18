package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientHitFeel;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.Strike;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

public final class HitFeelScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 SPOT = new Vec3(460.5, -60.0, 460.5);
   private static final String[] GOLDEN = new String[]{
      "heavy x1.00 step 0 pitch 1.00 tick false impact false",
      "null",
      "light x0.35 step 1 pitch 1.06 tick true impact false",
      "null",
      "light x0.35 step 2 pitch 1.12 tick true impact false",
      "null",
      "light x0.35 step 3 pitch 1.18 tick true impact false",
      "null",
      "light x0.35 step 4 pitch 1.24 tick true impact false",
      "finisher x1.00 step 4 pitch 1.24 tick false impact true"
   };
   private static volatile IntPredicate volley;
   private static int step;
   private static boolean listening;
   private static HitFeelScenario live;
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final List<String> plans = new ArrayList<>();
   private final List<double[]> frames = new ArrayList<>();
   private ClientAudit.Script script;
   private String shot;
   private double shotAt = Double.NaN;
   private double volleyAt;
   private double peakTrauma;
   private double peakFov;
   private double peakOffset;
   private double yawDrift;
   private int shotTier;
   private int peakVoxels;
   private boolean measuring;
   private long frameFrom;
   private long costFrom;

   @Override
   public String description() {
      return "Hit feel: Harpe's volley and a brawl string for the caster, the struck player and a bystander; golden plans, free look, frame cost";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      live = this;
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.frame(Minecraft.getInstance());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            IntPredicate v = volley;
            if (v != null && !v.test(step++)) {
               volley = null;
            }
         });
      }

      int[] clear = new int[]{0};
      s.waitFor("load", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 460.5 -60 460.5 0 5");
      s.waitFor("in_flat_world", GAME, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.getX() > 450.0);
      s.action("stage", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         p.setHealth(p.getMaxHealth());
         return p.teleportTo(p.level(), SPOT.x, SPOT.y, SPOT.z, Set.of(), 0.0F, 5.0F, true);
      }));
      s.command("clear_pigs", GAME, 0.1F, "kill @e[type=minecraft:pig]");
      this.view(s, "caster", CameraType.THIRD_PERSON_BACK, 0, false, 2);
      this.view(s, "caster_kill", CameraType.THIRD_PERSON_BACK, 0, true, 3);
      this.view(s, "target", CameraType.FIRST_PERSON, 1, false, 2);
      this.view(s, "bystander", CameraType.FIRST_PERSON, 2, false, 2);
      this.brawl(s);
      this.cost(s);
      s.action("write", GAME, 0.1F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         ClientHitFeel.qaEnabled(true);
         ClientHitFeel.qaPlanLog(null);
         Files.writeString(a.output().resolve("hit-feel.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
      });
      s.command("tidy", GAME, 0.1F, "kill @e[type=minecraft:pig]");
      s.done(GAME, 0.4F);
   }

   private void view(ClientAudit.Script s, String name, CameraType camera, int who, boolean kill, int tier) {
      double[] offset = new double[]{700.0};

      for (boolean on : new boolean[]{true, false}) {
         String id = name + (on ? "_on" : "_off");
         s.action(id + "_volley", GAME, 0.6F, (mc, a) -> {
            mc.options.setCameraType(camera);
            ClientHitFeel.qaEnabled(on);
            this.plans.clear();
            ClientHitFeel.qaPlanLog(this.plans);
            this.peakTrauma = this.peakFov = this.peakOffset = this.yawDrift = 0.0;
            this.peakVoxels = 0;
            this.shot = id;
            this.shotTier = tier;
            this.shotAt = on ? Double.NaN : ClientHitFeel.qaClock() + offset[0];
            this.volleyAt = ClientHitFeel.qaClock();
            if (id.equals("caster_on")) {
               this.frames.clear();
               ClientHitFeel.qaSpentNanos(true);
               this.frameFrom = System.nanoTime();
               this.measuring = true;
            }

            HageQa.onServer(mc, p -> {
               ServerLevel level = p.level();
               p.setHealth(p.getMaxHealth());
               LivingEntity a0 = (LivingEntity)(who == 0 ? p : this.dummy(level, who == 1 ? 0.0 : -3.0, who == 1 ? 3.0 : 6.0));
               LivingEntity v0 = (LivingEntity)(who == 1 ? p : this.dummy(level, 0.0, 6.0));
               step = 0;
               volley = i -> {
                  HitFeelKey.next("mars_harpe", i, i == 9);
                  Combat.strike(a0, v0, new Strike(i == 9 && kill ? 200.0F : 0.2F, 0, 0.0, Strike.Kind.MOVE, 0.0, null));
                  return i < 9;
               };
               return null;
            });
         });
         s.waitFor(id + "_shot", GAME, 0.1F, 6.0F, mc -> this.shot == null);
         s.action(
            id + "_check",
            GAME,
            0.6F,
            (mc, a) -> {
               if (on) {
                  offset[0] = ClientHitFeel.qaLastHitMs(tier) + 50.0 - this.volleyAt;
               }

               Map<String, Object> row = new LinkedHashMap<>();
               row.put("plans", List.copyOf(this.plans));
               row.put("peakTrauma", this.peakTrauma);
               row.put("peakFovDegrees", this.peakFov);
               row.put("peakCameraOffsetBlocks", this.peakOffset);
               row.put("peakVoxels", this.peakVoxels);
               row.put("cameraYawDrift", this.yawDrift);
               if (id.equals("caster_on")) {
                  this.measuring = false;
                  ClientHitFeel.qaSpentNanos(false);
                  Map<String, Object> first = this.costRow();
                  row.put("firstPass", first);
                  HageQa.result(
                     a,
                     "first_pass_cost",
                     (Double)first.get("hitFeelMsP95") < 1.0 && (Double)first.get("hitFeelMsMax") < 3.0,
                     "the session's first hits (first use included): " + first
                  );
               }

               this.report.put(id, row);
               if (on && name.equals("caster")) {
                  List<String> got = this.plans.stream().map(x -> x.replaceAll(" \\[.*", "")).toList();
                  HageQa.result(a, "harpe_plan_equals_lab_golden", got.equals(Arrays.asList(GOLDEN)), "caster plans " + this.plans);
               }

               boolean camera1 = who != 2;
               boolean ok = !on
                  ? this.peakTrauma == 0.0 && this.peakVoxels == 0 && this.peakOffset == 0.0
                  : this.plans.stream().anyMatch(x -> x.startsWith(kill ? "kill" : "finisher"))
                     && (camera1 ? this.peakTrauma > 0.5 && this.peakOffset > 0.01 && this.peakFov < -1.0 : this.peakTrauma == 0.0 && this.peakOffset == 0.0)
                     && (who == 1 ? this.peakVoxels == 0 : this.peakVoxels > 20)
                     && this.yawDrift < 0.01;
               HageQa.result(
                  a,
                  id,
                  ok,
                  String.format(
                     Locale.ROOT,
                     "trauma %.3f, fov %.2f deg, offset %.3f blocks, %d voxels, yaw drift %.4f, %d plans",
                     this.peakTrauma,
                     this.peakFov,
                     this.peakOffset,
                     this.peakVoxels,
                     this.yawDrift,
                     this.plans.size()
                  )
               );
            }
         );
         s.command(id + "_tidy", GAME, 0.1F, "kill @e[type=minecraft:pig]");
      }
   }

   private void brawl(ClientAudit.Script s) {
      s.action("brawl_string", GAME, 0.6F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         ClientHitFeel.qaEnabled(true);
         this.plans.clear();
         ClientHitFeel.qaPlanLog(this.plans);
         this.peakTrauma = this.peakFov = this.peakOffset = this.yawDrift = 0.0;
         this.peakVoxels = 0;
         this.shot = "brawl_on";
         this.shotTier = 1;
         this.shotAt = Double.NaN;
         this.volleyAt = ClientHitFeel.qaClock();
         HageQa.onServer(mc, p -> {
            LivingEntity victim = this.dummy(p.level(), 0.0, 2.0);
            step = 0;
            volley = i -> {
               if (i % 6 == 0) {
                  HitFeelKey.next("combo_basic_brawl", i / 6, i == 24);
                  Combat.strike(p, victim, Strike.hand(0.2, 0, 0.0));
               }

               return i < 24;
            };
            return null;
         });
      });
      s.waitFor("brawl_shot", GAME, 0.1F, 6.0F, mc -> this.shot == null);
      s.action(
         "brawl_check",
         GAME,
         0.6F,
         (mc, a) -> {
            this.report.put("brawl", Map.of("plans", List.copyOf(this.plans), "peakTrauma", this.peakTrauma, "peakVoxels", this.peakVoxels));
            long light = this.plans.stream().filter(x -> x.startsWith("light x1.00")).count();
            long heavy = this.plans.stream().filter(x -> x.startsWith("heavy x1.00")).count();
            HageQa.result(
               a,
               "brawl_string",
               light == 4L && heavy == 1L && this.peakTrauma <= 0.6001,
               "plans " + this.plans + String.format(Locale.ROOT, ", peak trauma %.3f", this.peakTrauma)
            );
         }
      );
      s.command("brawl_tidy", GAME, 0.1F, "kill @e[type=minecraft:pig]");
   }

   private void cost(ClientAudit.Script s) {
      for (String mode : new String[]{"on", "off", "idle"}) {
         s.action("cost_" + mode, GAME, 0.4F, (mc, a) -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            ClientHitFeel.qaEnabled(!mode.equals("off"));
            ClientHitFeel.qaPlanLog(null);
            this.frames.clear();
            ClientHitFeel.qaSpentNanos(true);
            this.frameFrom = this.costFrom = System.nanoTime();
            this.measuring = true;
            if (!mode.equals("idle")) {
               HageQa.onServer(mc, p -> {
                  LivingEntity victim = this.dummy(p.level(), 0.0, 6.0);
                  step = 0;
                  volley = i -> {
                     if (i % 20 < 10) {
                        HitFeelKey.next("mars_harpe", i % 20, i % 20 == 9);
                        Combat.strike(p, victim, new Strike(0.2F, 0, 0.0, Strike.Kind.MOVE, 0.0, null));
                     }

                     return i < 59;
                  };
                  return null;
               });
            }
         });
         s.waitFor("cost_" + mode + "_run", GAME, 0.1F, 8.0F, mc -> System.nanoTime() - this.costFrom > 3500000000L);
         s.action(
            "cost_" + mode + "_read",
            GAME,
            0.1F,
            (mc, a) -> {
               this.measuring = false;
               ClientHitFeel.qaSpentNanos(false);
               double[] whole = this.frames.stream().mapToDouble(f -> f[0]).sorted().toArray();
               double[] own = this.frames.stream().mapToDouble(f -> f[1]).sorted().toArray();
               Map<String, Object> row = this.costRow();
               this.report.put("cost_" + mode, row);
               HageQa.result(
                  a,
                  "cost_" + mode,
                  whole.length > 30 && at(own, 0.95) < (mode.equals("on") ? 1.0 : 0.05),
                  String.format(
                     Locale.ROOT,
                     "%d frames: frame p50 %.3f p95 %.3f ms; hit feel hooks p50 %.4f p95 %.4f max %.4f ms",
                     whole.length,
                     at(whole, 0.5),
                     at(whole, 0.95),
                     at(own, 0.5),
                     at(own, 0.95),
                     at(own, 1.0)
                  )
               );
            }
         );
         s.command("cost_" + mode + "_tidy", GAME, 0.1F, "kill @e[type=minecraft:pig]");
      }
   }

   private Map<String, Object> costRow() {
      double[] whole = this.frames.stream().mapToDouble(f -> f[0]).sorted().toArray();
      double[] own = this.frames.stream().mapToDouble(f -> f[1]).sorted().toArray();
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("frames", whole.length);
      row.put("frameMsP50", at(whole, 0.5));
      row.put("frameMsP95", at(whole, 0.95));
      row.put("frameMsMax", at(whole, 1.0));
      row.put("hitFeelMsP50", at(own, 0.5));
      row.put("hitFeelMsP95", at(own, 0.95));
      row.put("hitFeelMsMax", at(own, 1.0));
      return row;
   }

   private static double at(double[] sorted, double q) {
      return sorted.length == 0 ? 0.0 : sorted[(int)Math.min((double)(sorted.length - 1), Math.floor(q * sorted.length))];
   }

   private LivingEntity dummy(ServerLevel level, double right, double ahead) {
      Pig pig = (Pig)EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
      pig.snapTo(SPOT.x - right, SPOT.y, SPOT.z + ahead, 180.0F, 0.0F);
      pig.setNoAi(true);
      pig.setSilent(true);
      level.addFreshEntity(pig);
      return pig;
   }

   private void frame(Minecraft mc) {
      if (mc.player != null) {
         if (this.measuring) {
            long t = System.nanoTime();
            this.frames.add(new double[]{(t - this.frameFrom) * 1.0E-6, ClientHitFeel.qaSpentNanos(true) * 1.0E-6});
            this.frameFrom = t;
         }

         if (this.shot != null) {
            this.peakTrauma = Math.max(this.peakTrauma, ClientHitFeel.qaTrauma());
            this.peakFov = Math.min(this.peakFov, ClientHitFeel.qaFov());
            this.peakOffset = Math.max(this.peakOffset, ClientHitFeel.qaOffset().length());
            this.peakVoxels = Math.max(this.peakVoxels, ClientHitFeel.qaVoxels());
            this.yawDrift = Math.max(
               this.yawDrift,
               (double)Math.abs(
                  Mth.wrapDegrees(mc.gameRenderer.mainCamera().yRot() - mc.player.getViewYRot(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)))
               )
            );
            double now = ClientHitFeel.qaClock();
            double due = Double.isNaN(this.shotAt) ? ClientHitFeel.qaLastHitMs(this.shotTier) + 50.0 : this.shotAt;
            if (due > this.volleyAt && now >= due) {
               this.script.captureFrame(mc, "hit_feel_" + this.shot);
               this.shot = null;
            }
         }
      }
   }
}
