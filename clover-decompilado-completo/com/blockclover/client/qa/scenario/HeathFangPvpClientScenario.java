package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.vfx.CloverHeathSource;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.network.MarsDefensePayload;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class HeathFangPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "FangQaA";
   private static final String USER_B = "FangQaB";
   private static final boolean PRE_WAVE2 = "1".equals(System.getenv("CLOVER_QA_HEATH_PRE_WAVE2"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25596");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private int clearScreenTicks;
   private boolean signalledReady;
   private String lastPhase = "";
   private int trialIdx = -1;
   private String mode = "";
   private String trialId = "";
   private long phaseServerTick;
   private int phaseTicks;
   private boolean castSent;
   private int castReqId;
   private boolean dodgeSent;
   private int activeCasterId = -1;
   private long activeCastStart = -1L;
   private boolean sheetsWarmBeforeFirstCast;
   private boolean checkedWarmup;
   private boolean sawCasterTargetWarningBug;
   private int defenderWarningTicks;
   private boolean defenderSawLockFlash;
   private boolean lockSoundDecoded;
   private double maxLockSoundError = -1.0;
   private double maxEruptSoundError = -1.0;
   private long prevDrawnStart = Long.MIN_VALUE;
   @Nullable
   private Vec3 prevDrawnAim;
   private double maxWarningFrameJump;
   private int smoothSamples;
   private boolean shotPreTaken;
   private boolean shotLockTaken;
   private boolean shotImpactTaken;
   private final List<String> shots = new ArrayList<>();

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
      return "Two-client Heath Fang PvP QA (role=" + this.role + ", server=" + this.server + ")";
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
            audit.log("Role " + this.role + " connecting to " + this.server);
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_fang_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 540.0F, this::tickClient);
      s.action(
         "write_metrics",
         ANY,
         0.0F,
         (mc, audit) -> {
            releaseKeys(mc);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", this.role);
            m.put("preWave2", PRE_WAVE2);
            m.put("sheetsWarmBeforeFirstCast", this.sheetsWarmBeforeFirstCast);
            m.put("sawCasterTargetWarningBug", this.sawCasterTargetWarningBug);
            m.put("defenderWarningTicks", this.defenderWarningTicks);
            m.put("defenderSawLockFlash", this.defenderSawLockFlash);
            m.put("lockSoundDecoded", this.lockSoundDecoded);
            m.put("maxLockSoundError", r3(this.maxLockSoundError));
            m.put("maxEruptSoundError", r3(this.maxEruptSoundError));
            m.put("smoothSamples", this.smoothSamples);
            m.put("maxWarningFrameJump", r3(this.maxWarningFrameJump));
            m.put("screenshots", this.shots);
            Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
            HageQa.result(
               audit,
               "caster_warning_hidden",
               !"A".equals(this.role) || !this.sawCasterTargetWarningBug,
               "sawCasterTargetWarningBug=" + this.sawCasterTargetWarningBug
            );
            if (!PRE_WAVE2 && "A".equals(this.role)) {
               HageQa.result(audit, "sheets_warm_before_cast", this.sheetsWarmBeforeFirstCast, "sheetsWarm=" + this.sheetsWarmBeforeFirstCast);
               HageQa.result(
                  audit,
                  "caster_lock_sound",
                  this.lockSoundDecoded && this.maxLockSoundError >= 0.0 && this.maxLockSoundError <= 0.35,
                  "decoded=" + this.lockSoundDecoded + ", err=" + r3(this.maxLockSoundError)
               );
            }

            if (!PRE_WAVE2 && "B".equals(this.role)) {
               HageQa.result(
                  audit,
                  "defender_saw_warning_and_flash",
                  this.defenderWarningTicks > 0 && this.defenderSawLockFlash,
                  "ticks=" + this.defenderWarningTicks + ", flash=" + this.defenderSawLockFlash
               );
               HageQa.result(
                  audit,
                  "defender_lock_sound",
                  this.lockSoundDecoded && this.maxLockSoundError >= 0.0 && this.maxLockSoundError <= 0.35,
                  "decoded=" + this.lockSoundDecoded + ", err=" + r3(this.maxLockSoundError)
               );
            }
         }
      );
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0E-5);
            mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(1.0);
            this.sized = true;
         }

         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
            this.clearScreenTicks = 0;
            if (!this.signalledReady) {
               return false;
            }
         } else {
            this.clearScreenTicks++;
         }

         if (!this.signalledReady) {
            if (this.clearScreenTicks < 10 || !CloverMoveVfxRenderer.sheetsWarmForAudit() && this.clearScreenTicks < 200) {
               return false;
            }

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
      this.mode = parts[1];
      this.trialId = parts[2];
      this.phaseServerTick = parts.length > 3 ? Long.parseLong(parts[3]) : mc.level.getGameTime();
      this.phaseTicks = 0;
      this.castSent = false;
      this.dodgeSent = false;
      this.activeCasterId = -1;
      this.activeCastStart = -1L;
      this.prevDrawnStart = Long.MIN_VALUE;
      this.prevDrawnAim = null;
      this.shotPreTaken = false;
      this.shotLockTaken = false;
      this.shotImpactTaken = false;
      this.aimStreak[0] = 0;
      if ("B".equals(this.role)) {
         mc.options
            .setCameraType(
               !"walk_strafe_1".equals(this.trialId)
                     && !"sprint_strafe_1".equals(this.trialId)
                     && !"step_1b_1".equals(this.trialId)
                     && !"ledge_2b_1".equals(this.trialId)
                     && !"escape_dodge_1".equals(this.trialId)
                  ? CameraType.FIRST_PERSON
                  : CameraType.THIRD_PERSON_BACK
            );
      }
   }

   private void tickCaster(Minecraft mc) {
      AbstractClientPlayer foe = findPlayer(mc, "FangQaB");
      if (foe != null) {
         Vec3 targetPt = "bad_aim".equals(this.mode) ? foe.position().add(3.5, 1.0, 0.0) : foe.position().add(0.0, 1.0, 0.0);
         ShoulderAimScenario.aimAt(mc, targetPt, this.aimStreak, true);
         if (!this.castSent && this.phaseTicks >= 10) {
            if (!this.checkedWarmup) {
               this.checkedWarmup = true;
               this.sheetsWarmBeforeFirstCast = CloverMoveVfxRenderer.sheetsWarmForAudit();
            }

            int page = fangPageIndex();
            if (page >= 0) {
               this.castSent = true;
               CloverShoulderAim.resend(mc.player);
               ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
            }
         } else if (this.castSent) {
            CloverShoulderAim.resend(mc.player);
         }

         this.resolveActiveCast(mc, mc.player.getId());
         if (this.activeCasterId >= 0 && this.activeCastStart >= 0L) {
            CloverHeathSource.FangVisual vis = CloverHeathSource.qaFang(this.activeCasterId, this.activeCastStart);
            if (vis != null && !vis.own()) {
               this.sawCasterTargetWarningBug = true;
            }

            this.sampleAudioMetrics(this.activeCasterId, this.activeCastStart);
            long castAge = mc.level.getGameTime() - this.activeCastStart;
            if (("sprint_strafe_1".equals(this.trialId) || "ledge_2b_1".equals(this.trialId)) && !this.shotLockTaken && castAge >= 21L) {
               this.shotLockTaken = true;
               this.grab(mc, "a_" + this.trialId + "_lock");
            }

            if (("sprint_strafe_1".equals(this.trialId) || "ledge_2b_1".equals(this.trialId)) && !this.shotImpactTaken && castAge >= 27L) {
               this.shotImpactTaken = true;
               this.grab(mc, "a_" + this.trialId + "_impact");
            }
         }
      }
   }

   private void tickDefender(Minecraft mc) {
      AbstractClientPlayer caster = findPlayer(mc, "FangQaA");
      if (caster != null) {
         this.resolveActiveCast(mc, caster.getId());
      }

      List<CloverHeathEventPayload> events = this.activeCasterId >= 0 && this.activeCastStart >= 0L
         ? ClientHeathEffects.events(this.activeCasterId, this.activeCastStart)
         : List.of();
      long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
      boolean lockedEvent = false;

      for (CloverHeathEventPayload e : events) {
         if ("lock".equals(e.event())) {
            lockedEvent = true;
         }
      }

      if (this.activeCasterId >= 0 && this.activeCastStart >= 0L) {
         CloverHeathSource.FangVisual vis = CloverHeathSource.qaFang(this.activeCasterId, this.activeCastStart);
         if (vis != null && !vis.own()) {
            if (castAge >= 10L && castAge <= 25L) {
               this.defenderWarningTicks++;
            }

            if (vis.flash()) {
               this.defenderSawLockFlash = true;
            }

            if (castAge >= 11L && castAge <= 22L) {
               if (this.prevDrawnStart == this.activeCastStart && this.prevDrawnAim != null) {
                  double jump = vis.aim().subtract(this.prevDrawnAim).horizontalDistance();
                  if (jump > this.maxWarningFrameJump) {
                     this.maxWarningFrameJump = jump;
                  }

                  this.smoothSamples++;
               }

               this.prevDrawnStart = this.activeCastStart;
               this.prevDrawnAim = vis.aim();
            }
         }

         this.sampleAudioMetrics(this.activeCasterId, this.activeCastStart);
      }

      if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         boolean lockReact = lockedEvent || this.activeCastStart >= 0L && castAge >= 22L;
         String var13 = this.mode;
         switch (var13) {
            case "walk_strafe":
            case "step_1b":
            case "ledge_2b":
               face(mc, -90.0F, 18.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_strafe":
               face(mc, -90.0F, 18.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_away":
               face(mc, 0.0F, 15.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_jump":
               face(mc, -90.0F, 18.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(mc.player.onGround());
               break;
            case "escape_dodge":
               face(mc, -90.0F, 18.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               if (lockReact && !this.dodgeSent) {
                  this.dodgeSent = true;
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 0, 1), new CustomPacketPayload[0]);
               }
               break;
            case "escape_sprint_dodge":
               face(mc, -90.0F, 18.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               if (lockReact && !this.dodgeSent) {
                  this.dodgeSent = true;
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 0, 1), new CustomPacketPayload[0]);
               }
               break;
            default:
               releaseKeys(mc);
         }

         if ("sprint_strafe_1".equals(this.trialId)
            || "step_1b_1".equals(this.trialId)
            || "ledge_2b_1".equals(this.trialId)
            || "escape_dodge_1".equals(this.trialId)) {
            if (!this.shotPreTaken && castAge == 19L) {
               this.shotPreTaken = true;
               this.grab(mc, "b_" + this.trialId + "_pre");
            }

            CloverHeathSource.FangVisual lockVis = this.activeCasterId >= 0 && this.activeCastStart >= 0L
               ? CloverHeathSource.qaFang(this.activeCasterId, this.activeCastStart)
               : null;
            if (!this.shotLockTaken && (lockVis != null && lockVis.locked() || castAge >= 24L)) {
               this.shotLockTaken = true;
               this.grab(mc, "b_" + this.trialId + "_lock");
            }

            if (!this.shotImpactTaken && castAge >= 27L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_" + this.trialId + "_impact");
            }
         }
      }
   }

   private void sampleAudioMetrics(int casterId, long start) {
      Vec3 lockedAim = null;

      for (CloverHeathEventPayload e : ClientHeathEffects.events(casterId, start)) {
         if ("lock".equals(e.event())) {
            lockedAim = e.pos();
         }
      }

      if (lockedAim != null) {
         if (ClientHeathEffects.decoded(casterId, start, "heath/heath_fang_lock")) {
            this.lockSoundDecoded = true;
         }

         Vec3 lockPos = ClientHeathEffects.playedPos(casterId, start, "heath/heath_fang_lock");
         if (lockPos != null) {
            double err = lockPos.distanceTo(lockedAim);
            if (err > this.maxLockSoundError) {
               this.maxLockSoundError = err;
            }
         }

         Vec3 eruptPos = ClientHeathEffects.playedPos(casterId, start, "heath/heath_fang_eruption");
         if (eruptPos != null) {
            double err = eruptPos.distanceTo(lockedAim);
            if (err > this.maxEruptSoundError) {
               this.maxEruptSoundError = err;
            }
         }
      }
   }

   private void resolveActiveCast(Minecraft mc, int casterId) {
      if (this.activeCasterId < 0 || this.activeCastStart < 0L) {
         long now = mc.level.getGameTime();

         for (long t = Math.max(this.phaseServerTick, now - 40L); t <= now + 2L; t++) {
            List<CloverHeathEventPayload> evs = ClientHeathEffects.events(casterId, t);
            if (!evs.isEmpty()) {
               this.activeCasterId = casterId;
               this.activeCastStart = t;
               return;
            }
         }
      }
   }

   private static int fangPageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("heath");
      if (book == null) {
         return -1;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if ("heath_heavenly_ice_fang".equals(moves.get(i).id())) {
               return i;
            }
         }

         return -1;
      }
   }

   @Nullable
   private static AbstractClientPlayer findPlayer(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (name.equals(p.getPlainTextName())) {
            return p;
         }
      }

      return null;
   }

   private static void face(Minecraft mc, float yaw, float pitch) {
      mc.player.setYRot(yaw);
      mc.player.setYHeadRot(yaw);
      mc.player.setYBodyRot(yaw);
      mc.player.setXRot(pitch);
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
   }

   private void grab(Minecraft mc, String name) {
      this.shots.add(name + ".png");
      Screenshot.grab(this.coordDir.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
   }

   private static double r3(double v) {
      return Math.round(v * 1000.0) / 1000.0;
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
