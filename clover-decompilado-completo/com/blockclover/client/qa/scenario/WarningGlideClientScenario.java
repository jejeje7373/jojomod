package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.WarningMotion;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class WarningGlideClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "WarnQaA";
   private static final String USER_B = "WarnQaB";
   private static final double FLOOR_Y = 151.0;
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25596");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private boolean signalledReady;
   private boolean bookDrawn;
   private String lastPhase = "";
   private int trialIdx = -1;
   private String trialId = "";
   private boolean flyB;
   private int phaseTicks;
   private boolean castSent;
   private int castReqId;
   private long activeCastStart = -1L;
   private int casterOwnWarningFrames;
   private int shotStep;
   private final List<Map<String, Object>> currentFrames = new ArrayList<>();
   private final Map<String, Object> trialData = new LinkedHashMap<>();
   private final List<String> shots = new ArrayList<>();
   private int burstLeft;
   private int burstIdx;
   private final List<Map<String, Object>> burst = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public String description() {
      return "Two-client Moving Warnings Glide QA (role=" + this.role + ", server=" + this.server + ")";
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
            ClientWarnings.observe(this::onWarningDrawn);
            NeoForge.EVENT_BUS.addListener(Post.class, e -> this.grabBurstFrame());
            audit.log("Role " + this.role + " connecting to " + this.server);
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_warning_glide_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 360.0F, this::tickClient);
      s.action("write_metrics", ANY, 0.0F, (mc, audit) -> {
         ClientWarnings.observe(null);
         releaseKeys(mc);
         this.flushCurrentTrial();
         Map<String, Object> out = new LinkedHashMap<>();
         out.put("role", this.role);
         out.put("casterOwnWarningFrames", this.casterOwnWarningFrames);
         out.put("trials", this.trialData);
         out.put("screenshots", this.shots);
         Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(out));
         if ("A".equals(this.role)) {
            HageQa.result(audit, "caster_hidden", this.casterOwnWarningFrames == 0, "casterOwnWarningFrames=" + this.casterOwnWarningFrames);
         } else {
            HageQa.result(audit, "target_frames_recorded", !this.trialData.isEmpty(), "trials=" + this.trialData.keySet());
            HageQa.result(audit, "captures_taken", !this.shots.isEmpty(), "shots=" + this.shots);
         }
      });
      s.done(ANY, 0.2F);
   }

   private void onWarningDrawn(int casterId, long castStart, String key, double now, WarningMotion.State state) {
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && mc.player != null && !this.trialId.isEmpty()) {
         if ("A".equals(this.role)) {
            if (casterId == mc.player.getId()) {
               this.casterOwnWarningFrames++;
            }
         } else {
            WarningMotion.Sample raw = ClientWarnings.latestSample(casterId, castStart, key);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("t", round4(now));
            row.put("key", key);
            row.put("castStart", castStart);
            row.put("x", round4(state.x()));
            row.put("y", round4(state.y()));
            row.put("z", round4(state.z()));
            row.put("yaw", round4(state.yaw()));
            row.put("size", round4(state.size()));
            row.put("size2", round4(state.size2()));
            row.put("alpha", round4(state.alpha()));
            row.put("locked", state.locked());
            row.put("px", round4(mc.player.getX()));
            row.put("py", round4(mc.player.getY()));
            row.put("pz", round4(mc.player.getZ()));
            row.put("hurt", mc.player.hurtTime);
            if (raw != null) {
               row.put("rawTick", round4(raw.tick()));
               row.put("rawArrive", round4(raw.arrive()));
               row.put("rawX", round4(raw.x()));
               row.put("rawY", round4(raw.y()));
               row.put("rawZ", round4(raw.z()));
               row.put("rawYaw", round4(raw.yaw()));
               row.put("rawLocked", raw.locked());
            }

            this.currentFrames.add(row);
         }
      }
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType("A".equals(this.role) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            this.sized = true;
         }

         if ("A".equals(this.role) && !this.bookDrawn) {
            if (!BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            if (!BattleMode.bookDrawn(mc.player) || !CloverBookFloatRenderer.drawn(mc.player.getId())) {
               return false;
            }

            this.bookDrawn = true;
         }

         if (!this.signalledReady) {
            this.signalledReady = true;
            writeQuiet(this.coordDir.resolve("ready" + this.role), "ok");
         }

         if (Files.exists(this.coordDir.resolve("done"))) {
            releaseKeys(mc);
            return true;
         } else {
            String raw = readQuiet(this.coordDir.resolve("phase.txt")).trim();
            if (raw.startsWith("DONE:")) {
               releaseKeys(mc);
               return true;
            } else {
               if (!raw.isEmpty() && !raw.equals(this.lastPhase)) {
                  this.flushCurrentTrial();
                  this.onNewPhase(mc, raw);
               }

               if (this.trialIdx < 0) {
                  return false;
               } else {
                  this.phaseTicks++;
                  if ("A".equals(this.role)) {
                     this.tickCaster(mc);
                  } else {
                     this.tickDefender(mc);
                  }

                  return false;
               }
            }
         }
      } else {
         return Files.exists(this.coordDir.resolve("done"));
      }
   }

   private void onNewPhase(Minecraft mc, String raw) {
      this.lastPhase = raw;
      releaseKeys(mc);
      String[] parts = raw.split(":");
      this.trialIdx = Integer.parseInt(parts[0]);
      this.trialId = parts[1];
      this.flyB = parts.length > 3 && "1".equals(parts[3]);
      this.phaseTicks = 0;
      this.castSent = false;
      this.activeCastStart = -1L;
      this.aimStreak[0] = 0;
      this.shotStep = 0;
      this.currentFrames.clear();
      this.burstLeft = 0;
      this.burstIdx = 0;
      this.burst.clear();
      if ("B".equals(this.role)) {
         mc.options
            .setCameraType(
               !"harpe_ground_strafe".equals(this.trialId) && !"tell_step_reverse".equals(this.trialId)
                  ? CameraType.FIRST_PERSON
                  : CameraType.THIRD_PERSON_BACK
            );
      }
   }

   private void tickCaster(Minecraft mc) {
      if (ClientTells.auditWarning(mc.player.getId(), mc.level.getGameTime())) {
         this.casterOwnWarningFrames++;
      }

      AbstractClientPlayer foe = findPlayer(mc, "WarnQaB");
      if (foe != null) {
         boolean harpe = this.trialId.startsWith("harpe_");
         if (harpe) {
            Vec3 aimPt = foe.position().add(0.0, 0.95, 0.0);
            ShoulderAimScenario.aimAt(mc, aimPt, this.aimStreak, true);
            if (!this.castSent && this.phaseTicks >= 12) {
               int page = harpePageIndex();
               if (page >= 0) {
                  this.castSent = true;
                  ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
               }
            }
         }
      }
   }

   private void tickDefender(Minecraft mc) {
      AbstractClientPlayer caster = findPlayer(mc, "WarnQaA");
      if (caster != null) {
         if (this.activeCastStart < 0L && this.trialId.startsWith("harpe_")) {
            CloverMarsEventPayload latest = ClientMarsEffects.latest(caster.getId(), "mars_harpe");
            if (latest != null) {
               this.activeCastStart = latest.start();
            }
         }

         Vec3 focus = "tell_step_reverse".equals(this.trialId)
            ? new Vec3(0.5, 151.3, -6.0)
            : ("tell_airborne_line".equals(this.trialId) ? new Vec3(0.5, 154.2, -2.5) : caster.position().add(0.0, 1.1, 0.0));
         float[] look = CloverAimMath.rotation(focus.subtract(mc.player.getEyePosition()));
         mc.player.setYRot(look[0]);
         mc.player.setXRot(Math.clamp(look[1] + ("harpe_ground_strafe".equals(this.trialId) ? 16.0F : 0.0F), -80.0F, 80.0F));
         mc.player.setYHeadRot(look[0]);
      }

      if (this.flyB) {
         mc.player.getAbilities().mayfly = true;
         mc.player.getAbilities().flying = true;
      }

      if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
         String var5 = this.trialId;
         switch (var5) {
            case "harpe_ground_strafe":
               if (castAge >= 35L && this.burstIdx == 0 && this.burst.isEmpty()) {
                  this.burstLeft = 12;
               }

               if (castAge >= 36L && this.shotStep == 0) {
                  this.shotStep = 1;
                  this.grab(mc, "b_harpe_ground_glide_1");
               } else if (castAge >= 46L && this.shotStep == 1) {
                  this.shotStep = 2;
                  this.grab(mc, "b_harpe_ground_glide_2");
               } else if (castAge >= 61L && this.shotStep == 2) {
                  this.shotStep = 3;
                  this.grab(mc, "b_harpe_ground_locked");
               }
               break;
            case "harpe_airborne":
               if (castAge >= 42L && this.shotStep == 0) {
                  this.shotStep = 1;
                  this.grab(mc, "b_harpe_airborne_glide");
               } else if (castAge >= 61L && this.shotStep == 1) {
                  this.shotStep = 2;
                  this.grab(mc, "b_harpe_airborne_locked");
               }
               break;
            case "tell_step_reverse":
               if (this.phaseTicks == 21 && this.burst.isEmpty()) {
                  this.burstLeft = 12;
               }

               if (this.phaseTicks == 30 && this.shotStep == 0) {
                  this.shotStep = 1;
                  this.grab(mc, "b_tell_step_crossing");
               } else if (this.phaseTicks == 52 && this.shotStep == 1) {
                  this.shotStep = 2;
                  this.grab(mc, "b_tell_step_locked");
               }
               break;
            case "tell_airborne_line":
               if (this.phaseTicks == 32 && this.shotStep == 0) {
                  this.shotStep = 1;
                  this.grab(mc, "b_tell_airborne_line");
               }
         }
      }
   }

   private void flushCurrentTrial() {
      if (!this.trialId.isEmpty() && "B".equals(this.role)) {
         Map<String, Object> summary = new LinkedHashMap<>();
         summary.put("frameCount", this.currentFrames.size());
         summary.put("frames", new ArrayList<>(this.currentFrames));
         summary.put("burst", new ArrayList<>(this.burst));
         this.trialData.put(this.trialId, summary);
      }
   }

   private void grabBurstFrame() {
      if (this.burstLeft > 0 && "B".equals(this.role) && !this.currentFrames.isEmpty()) {
         this.burstLeft--;
         String name = String.format(Locale.ROOT, "b_%s_f%02d", this.trialId, this.burstIdx++);
         Map<String, Object> at = new LinkedHashMap<>();
         at.put("name", name + ".png");
         at.put("row", this.currentFrames.size() - 1);
         at.put("t", this.currentFrames.getLast().get("t"));
         this.burst.add(at);
         this.grab(Minecraft.getInstance(), name);
      }
   }

   private void grab(Minecraft mc, String name) {
      this.shots.add(name + ".png");
      Screenshot.grab(this.coordDir.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
   }

   private static int harpePageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("mars");
      if (book == null) {
         return -1;
      } else {
         for (int i = 0; i < book.moves().size(); i++) {
            if ("mars_harpe".equals(book.moves().get(i).id())) {
               return i;
            }
         }

         return -1;
      }
   }

   @Nullable
   private static AbstractClientPlayer findPlayer(Minecraft mc, String name) {
      if (mc.level == null) {
         return null;
      } else {
         for (AbstractClientPlayer p : mc.level.players()) {
            if (name.equals(p.getPlainTextName())) {
               return p;
            }
         }

         return null;
      }
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.keySprint.setDown(false);
   }

   private static double round4(double v) {
      return Double.isFinite(v) ? Math.round(v * 10000.0) / 10000.0 : 0.0;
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
         if (p.getParent() != null) {
            Files.createDirectories(p.getParent());
         }

         Files.writeString(p, s);
      } catch (IOException var3) {
      }
   }
}
