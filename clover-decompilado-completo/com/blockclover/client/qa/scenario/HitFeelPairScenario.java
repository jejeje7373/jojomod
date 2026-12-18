package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientHitFeel;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.HitFeelPairAudit;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class HitFeelPairScenario implements ClientQaScenario {
   private static final Class<ClientAudit.AnyScreen> ANY = ClientAudit.AnyScreen.class;
   private static final String[] TIER_NAMES = new String[]{"light", "heavy", "finisher", "kill"};
   private final String role = System.getProperty("blockclover.qa.role");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final List<String> plans = new ArrayList<>();
   private final List<Double> liveMs = new ArrayList<>();
   private final List<Double> allLiveMs = new ArrayList<>();
   private final boolean[] shot = new boolean[4];
   private ClientAudit.Script script;
   private volatile String pass;
   private double passFrom;
   private double peakTrauma;
   private double peakFov;
   private double peakOffset;
   private int peakVoxels;
   private int marksFrom;
   private int ticks;
   private int sinceCast;
   private int pressedAt;
   private int sprintSign = 1;
   private final int[] streak = new int[]{0};
   private final Consumer<Post> onFrame = e -> this.frame(Minecraft.getInstance());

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
      return "Hit feel with two clients: Mars Harpe and a brawl string PvP, a bystander, the slider at 0, a kill";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      s.waitFor("ready", ANY, 0.0F, 90.0F, mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
      s.action(
         "connect",
         ANY,
         0.0F,
         (mc, x) -> {
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Hit feel pair QA", host, Type.OTHER), false, null
            );
         }
      );
      this.waitFile(s, "base", 240.0F);
      int[] clear = new int[]{0};
      s.waitFor("screens_closed", ANY, 0.0F, 40.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (UnlockMoment.active()) {
               key(mc, 257);
            } else if (mc.gui.screen() != null) {
               mc.gui.screen().onClose();
            }

            clear[0] = mc.gui.screen() == null && !UnlockMoment.active() ? clear[0] + 1 : 0;
            return clear[0] >= 40;
         }
      });
      s.action("hooks", ANY, 0.0F, (mc, x) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         CloverClientConfig.qaHitShakeZoom(1.0);
         ClientHitFeel.qaPlanLog(this.plans);
         ClientHitFeel.qaSpentNanos(true);
         NeoForge.EVENT_BUS.addListener(this.onFrame);
      });
      if (this.role.equals("A")) {
         HageQa.drawBook(s, "mars", "mars");
         HageQa.putAwayReveal(s, "mars");
      }

      this.signal(s, "ready_" + this.role);

      for (int i = 0; i < HitFeelPairAudit.PASSES.size(); i++) {
         this.pass(s, i, HitFeelPairAudit.PASSES.get(i));
      }

      this.waitFile(s, "done", 120.0F);
      s.action(
         "write",
         ANY,
         0.0F,
         (mc, x) -> {
            NeoForge.EVENT_BUS.unregister(this.onFrame);
            CloverClientConfig.qaHitShakeZoom(1.0);
            ClientHitFeel.qaPlanLog(null);
            ClientHitFeel.qaSpentNanos(false);
            double[] all = this.allLiveMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            this.report.put("hit_feel_cost", Map.of("frames_with_live_hits", all.length, "msP50", at(all, 0.5), "msP95", at(all, 0.95), "msMax", at(all, 1.0)));
            HageQa.result(
               x,
               "frame_cost_" + this.role,
               all.length > 10 && at(all, 0.95) < 1.0,
               String.format(
                  Locale.ROOT, "%d frames with live hits: hit feel p50 %.4f p95 %.4f max %.4f ms", all.length, at(all, 0.5), at(all, 0.95), at(all, 1.0)
               )
            );
            Files.writeString(x.output().resolve("hit-feel-pair.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
         }
      );
      this.signal(s, "done_" + this.role);
      s.done(ANY, 0.2F);
   }

   private void pass(ClientAudit.Script s, int i, String name) {
      this.waitFile(s, "pass_" + i, 120.0F);
      s.action(name + "_start", ANY, 0.0F, (mc, x) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         CloverClientConfig.qaHitShakeZoom(this.role.equals("B") && name.equals("slider_off") ? 0.0 : 1.0);
         this.plans.clear();
         this.liveMs.clear();
         Arrays.fill(this.shot, false);
         this.peakTrauma = this.peakFov = this.peakOffset = 0.0;
         this.peakVoxels = 0;
         this.marksFrom = ClientHitFeel.qaMarkDraws();
         this.ticks = 0;
         this.pressedAt = -1;
         this.sinceCast = -1;
         this.passFrom = ClientHitFeel.qaClock();
         this.pass = name;
      });
      if (this.role.equals("A")) {
         s.waitFor(name + "_drive", ANY, 0.0F, 35.0F, mc -> this.casterTick(mc, i, name));
      } else {
         s.waitFor(name + "_move", ANY, 0.0F, 40.0F, mc -> {
            boolean over = Files.exists(this.dir.resolve(i + "_done_A"));
            this.targetTick(mc, name, over);
            return over;
         });
      }

      s.action(name + "_judge", ANY, 0.0F, (mc, x) -> this.judge(x, name));
      this.signal(s, i + "_done_" + this.role);
   }

   private boolean casterTick(Minecraft mc, int i, String name) {
      respawn(mc);
      if (mc.player != null && mc.level != null) {
         this.ticks++;
         Entity target = name.equals("bystander") ? dummy(mc) : player(mc, "CloverQaB");
         if (target != null) {
            ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), this.streak, true);
         }

         if (name.equals("brawl")) {
            if (this.ticks >= 10 && this.ticks <= 70 && this.ticks % 5 == 0) {
               KeyMapping.click(mc.options.keyAttack.getKey());
            }

            return this.ticks >= 100;
         } else if (Files.exists(this.dir.resolve("cast_" + i))) {
            if (this.sinceCast < 0) {
               this.sinceCast = 0;
            }

            this.sinceCast++;
            return this.sinceCast >= 90 && (this.shot[2] || this.shot[3] || this.sinceCast >= 140);
         } else {
            boolean aimed = target != null && this.ticks >= 12 && this.streak[0] >= 3;
            if (this.pressedAt < 0 ? aimed || this.ticks >= 40 : this.ticks - this.pressedAt >= 40) {
               this.pressedAt = this.ticks;
               CloverShoulderAim.resend(mc.player);
               HageQa.castPage(mc, "mars_harpe");
               this.script.log(name + ": Harpe pressed at tick " + this.ticks);
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private void targetTick(Minecraft mc, String name, boolean over) {
      respawn(mc);
      Options o = mc.options;
      if (mc.player != null && mc.level != null && !over) {
         this.ticks++;
         Entity a = player(mc, "CloverQaA");
         Entity dummy = dummy(mc);
         switch (name) {
            case "harpe_strafe":
               if (a != null) {
                  ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter(), this.streak, true);
               }

               boolean left = this.ticks / 20 % 2 == 0;
               o.keyLeft.setDown(left);
               o.keyRight.setDown(!left);
               break;
            case "harpe_sprint":
               if (mc.player.getX() > 5.5) {
                  this.sprintSign = -1;
               }

               if (mc.player.getX() < -4.5) {
                  this.sprintSign = 1;
               }

               mc.player.setYRot(this.sprintSign > 0 ? -90.0F : 90.0F);
               o.keyUp.setDown(true);
               o.keySprint.setDown(true);
               mc.player.setSprinting(true);
               break;
            case "bystander":
               if (dummy != null) {
                  ShoulderAimScenario.aimAt(mc, dummy.getBoundingBox().getCenter(), this.streak, true);
               }
               break;
            default:
               if (a != null) {
                  ShoulderAimScenario.aimAt(mc, a.getBoundingBox().getCenter(), this.streak, true);
               }
         }
      } else {
         for (KeyMapping k : List.of(o.keyLeft, o.keyRight, o.keyUp, o.keySprint)) {
            k.setDown(false);
         }
      }
   }

   private void judge(ClientAudit.Script x, String name) {
      String p = this.pass;
      this.pass = null;
      int marks = ClientHitFeel.qaMarkDraws() - this.marksFrom;
      double[] cost = this.liveMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("role", this.roleIn(name));
      row.put("plans", List.copyOf(this.plans));
      row.put("peakTrauma", this.peakTrauma);
      row.put("peakFovDegrees", this.peakFov);
      row.put("peakCameraOffsetBlocks", this.peakOffset);
      row.put("peakVoxels", this.peakVoxels);
      row.put("markFrames", marks);
      row.put("hitFeelMsP50", at(cost, 0.5));
      row.put("hitFeelMsP95", at(cost, 0.95));
      row.put("slider", CloverClientConfig.hitShakeZoom());
      this.report.put(name, row);
      String summary = String.format(
         Locale.ROOT,
         "%s as %s: %d plans, trauma %.3f, fov %.2f deg, offset %.3f, %d voxels, %d mark frames; plans %s",
         p,
         this.roleIn(name),
         this.plans.size(),
         this.peakTrauma,
         this.peakFov,
         this.peakOffset,
         this.peakVoxels,
         marks,
         this.plans
      );
      boolean any = !this.plans.isEmpty() && this.plans.stream().anyMatch(s -> !s.equals("null"));
      boolean punch = this.peakFov < 0.0 || this.plans.stream().allMatch(s -> s.equals("null") || s.startsWith("light"));
      String var11 = this.roleIn(name);

      boolean ok = switch (var11) {
         case "caster" -> any && this.peakTrauma > 0.0 && punch && this.peakOffset > 0.0 && marks > 0;
         case "bystander" -> any
            && this.peakTrauma == 0.0
            && this.peakFov == 0.0
            && this.peakOffset == 0.0
            && marks == 0
            && this.peakVoxels > 0
            && this.plans.stream().noneMatch(s -> s.contains("impact true") || layers(s).contains("sub") || layers(s).contains("sting"));
         case "target_slider_off" -> any && this.peakFov == 0.0 && this.peakOffset == 0.0 && marks == 0;
         default -> any && this.peakTrauma > 0.0 && punch && this.peakOffset > 0.0 && marks == 0;
      };
      HageQa.result(x, name + "_" + this.role, ok, summary);
      if (name.equals("harpe_kill") && this.role.equals("A")) {
         HageQa.result(x, "kill_plan_A", this.plans.stream().anyMatch(s -> s.startsWith("kill")), "plans " + this.plans);
      }

      CloverClientConfig.qaHitShakeZoom(1.0);
   }

   private String roleIn(String name) {
      if (this.role.equals("A")) {
         return "caster";
      } else {
         return name.equals("bystander") ? "bystander" : (name.equals("slider_off") ? "target_slider_off" : "target");
      }
   }

   private void frame(Minecraft mc) {
      long spent = ClientHitFeel.qaSpentNanos(true);
      String p = this.pass;
      if (p != null && mc.player != null) {
         if (ClientHitFeel.qaLive() > 0) {
            this.liveMs.add(spent * 1.0E-6);
            this.allLiveMs.add(spent * 1.0E-6);
         }

         this.peakTrauma = Math.max(this.peakTrauma, ClientHitFeel.qaTrauma());
         this.peakFov = Math.min(this.peakFov, ClientHitFeel.qaFov());
         this.peakOffset = Math.max(this.peakOffset, ClientHitFeel.qaOffset().length());
         this.peakVoxels = Math.max(this.peakVoxels, ClientHitFeel.qaVoxels());
         double now = ClientHitFeel.qaClock();

         for (int t = p.equals("brawl") ? 1 : 2; t <= 3; t++) {
            double hit = ClientHitFeel.qaLastHitMs(t);
            if (!this.shot[t] && hit > this.passFrom && now >= hit + 50.0) {
               this.shot[t] = true;
               this.script.captureFrame(mc, this.role + "_" + p + "_" + TIER_NAMES[t]);
               this.script.log(p + ": captured " + TIER_NAMES[t] + " at +" + Math.round(now - hit) + " ms");
            }
         }
      }
   }

   private static String layers(String plan) {
      int from = plan.indexOf(91);
      int to = plan.indexOf(93);
      return from >= 0 && to >= from ? "," + plan.substring(from + 1, to).replace(" ", "") + "," : "";
   }

   private static double at(double[] sorted, double q) {
      return sorted.length == 0 ? 0.0 : sorted[(int)Math.min((double)(sorted.length - 1), Math.floor(q * sorted.length))];
   }

   @Nullable
   private static Entity player(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (name.equals(p.getPlainTextName())) {
            return p;
         }
      }

      return null;
   }

   @Nullable
   private static Entity dummy(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e.getType() == EntityTypes.PIG) {
            return e;
         }
      }

      return null;
   }

   private static void respawn(Minecraft mc) {
      if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
         mc.player.respawn();
      }
   }

   private static void key(Minecraft mc, int glfw) {
      try {
         ClientAudit.Script.tapKey(mc, glfw);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }

   private void waitFile(ClientAudit.Script s, String file, float seconds) {
      s.waitFor(file, ANY, 0.0F, seconds, mc -> {
         respawn(mc);
         return Files.exists(this.dir.resolve(file));
      });
   }

   private void signal(ClientAudit.Script s, String file) {
      s.action(file, ANY, 0.0F, (mc, x) -> {
         try {
            Files.writeString(this.dir.resolve(file), "ok");
         } catch (IOException var5) {
            throw new IllegalStateException(var5);
         }
      });
   }
}
