package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverLotusEventPayload;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class LotusCrossPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "CrossQaA";
   private static final String USER_B = "CrossQaB";
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25595");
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
   private boolean reactedToLock;
   private boolean dodgeSent;
   private int activeCasterId = -1;
   private long activeCastStart = -1L;
   private boolean sawCasterWarningBug;
   private int defenderWarningTicks;
   private int maxSteerCount;
   private boolean sawLockedSteer;
   private long prevDrawnCastStart = Long.MIN_VALUE;
   @Nullable
   private Vec3 prevDrawnCenter;
   private double maxFrameJump;
   private int smoothFrameSamples;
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
      return "Two-client Lotus Cross PvP QA (role=" + this.role + ", server=" + this.server + ")";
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
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_cross_qa", this.server, Type.OTHER), false, null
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
            m.put("sawCasterWarningBug", this.sawCasterWarningBug);
            m.put("defenderWarningTicks", this.defenderWarningTicks);
            m.put("maxSteerCount", this.maxSteerCount);
            m.put("sawLockedSteer", this.sawLockedSteer);
            m.put("smoothFrameSamples", this.smoothFrameSamples);
            m.put("maxFrameJump", Math.round(this.maxFrameJump * 1000.0) / 1000.0);
            m.put("screenshots", this.shots);
            Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
            HageQa.result(
               audit, "caster_warning_hidden", !"A".equals(this.role) || !this.sawCasterWarningBug, "sawCasterWarningBug=" + this.sawCasterWarningBug
            );
            if ("B".equals(this.role)) {
               HageQa.result(audit, "defender_saw_warning", this.defenderWarningTicks > 0, "defenderWarningTicks=" + this.defenderWarningTicks);
               HageQa.result(
                  audit, "defender_saw_locked_steer", this.sawLockedSteer, "maxSteerCount=" + this.maxSteerCount + ", sawLockedSteer=" + this.sawLockedSteer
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
            mc.options.setCameraType("A".equals(this.role) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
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
            if (this.clearScreenTicks < 5) {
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
      this.reactedToLock = false;
      this.dodgeSent = false;
      this.activeCasterId = -1;
      this.activeCastStart = -1L;
      this.prevDrawnCastStart = Long.MIN_VALUE;
      this.prevDrawnCenter = null;
      this.shotLockTaken = false;
      this.shotImpactTaken = false;
      this.aimStreak[0] = 0;
      if ("B".equals(this.role)) {
         mc.options
            .setCameraType(
               !"sprint_strafe_1".equals(this.trialId) && !"escape_reverse180_1".equals(this.trialId) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK
            );
      }
   }

   private void tickCaster(Minecraft mc) {
      if (!this.mode.startsWith("npc_")) {
         AbstractClientPlayer foe = findPlayer(mc, "CrossQaB");
         if (foe != null) {
            Vec3 targetPt;
            if ("bad_aim".equals(this.mode)) {
               targetPt = foe.position().add(2.6, 1.0, 0.0);
            } else if ("chest_slip".equals(this.mode)) {
               targetPt = foe.position().add(-0.38, 1.0, 0.0);
            } else {
               targetPt = foe.position().add(0.0, 1.0, 0.0);
            }

            ShoulderAimScenario.aimAt(mc, targetPt, this.aimStreak, true);
            if (!this.castSent && this.phaseTicks >= 10) {
               int page = crossPageIndex();
               if (page >= 0) {
                  this.castSent = true;
                  CloverShoulderAim.resend(mc.player);
                  ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
               }
            }

            if (this.castSent && ClientTells.auditWarning(mc.player.getId(), mc.level.getGameTime())) {
               this.sawCasterWarningBug = true;
            }

            if ("sprint_strafe_1".equals(this.trialId) && this.castSent && !this.shotImpactTaken && this.phaseTicks >= 39) {
               this.shotImpactTaken = true;
               this.grab(mc, "a_sprint_t29_shoulder");
            }
         }
      }
   }

   private void tickDefender(Minecraft mc) {
      this.resolveActiveCast(mc);
      List<CloverLotusEventPayload> events = this.activeCasterId >= 0 && this.activeCastStart >= 0L
         ? ClientLotusEffects.events(this.activeCasterId, this.activeCastStart)
         : List.of();
      long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
      int steers = 0;
      boolean lockedSeen = false;

      for (CloverLotusEventPayload e : events) {
         if ("steer".equals(e.event())) {
            steers++;
            if (e.value() != 0) {
               lockedSeen = true;
            }
         }
      }

      if (steers > this.maxSteerCount) {
         this.maxSteerCount = steers;
      }

      if (lockedSeen) {
         this.sawLockedSteer = true;
      }

      if (this.activeCasterId >= 0 && castAge >= 15L && castAge <= 27L && ClientTells.auditWarning(this.activeCasterId, mc.level.getGameTime())) {
         this.defenderWarningTicks++;
      }

      if (this.activeCasterId >= 0 && this.activeCastStart >= 0L && castAge >= 15L && castAge <= 25L) {
         Vec3 drawn = ClientLotusEffects.auditDrawnCenter(this.activeCasterId, this.activeCastStart);
         if (drawn != null) {
            if (this.prevDrawnCastStart == this.activeCastStart && this.prevDrawnCenter != null) {
               double jump = drawn.subtract(this.prevDrawnCenter).horizontalDistance();
               if (jump > this.maxFrameJump) {
                  this.maxFrameJump = jump;
               }

               this.smoothFrameSamples++;
            }

            this.prevDrawnCastStart = this.activeCastStart;
            this.prevDrawnCenter = drawn;
         }
      }

      if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         boolean lockReact = lockedSeen || this.activeCastStart >= 0L && castAge >= 22L;
         String var13 = this.mode;
         switch (var13) {
            case "walk_strafe":
            case "chest_slip":
               face(mc, -90.0F, 0.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_strafe":
            case "npc_sprint":
               face(mc, -90.0F, 0.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_jump":
               face(mc, -90.0F, 0.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(mc.player.onGround());
               break;
            case "escape_reverse180":
            case "npc_reverse180":
               if (lockReact) {
                  this.reactedToLock = true;
               }

               face(mc, this.reactedToLock ? 90.0F : -90.0F, 0.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "escape_cut90":
               if (lockReact) {
                  this.reactedToLock = true;
               }

               face(mc, this.reactedToLock ? 180.0F : -90.0F, 0.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "escape_dodge":
               face(mc, -90.0F, 0.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               if (lockReact && !this.dodgeSent) {
                  this.dodgeSent = true;
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 1, 0), new CustomPacketPayload[0]);
               }
               break;
            default:
               releaseKeys(mc);
         }

         if ("sprint_strafe_1".equals(this.trialId)) {
            if (!this.shotLockTaken && (lockedSeen || castAge == 21L)) {
               this.shotLockTaken = true;
               this.grab(mc, "b_sprint_t22_lock");
            }

            if (!this.shotImpactTaken && castAge >= 29L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_sprint_t29_caught");
            }
         } else if ("escape_reverse180_1".equals(this.trialId) && !this.shotImpactTaken && castAge >= 29L) {
            this.shotImpactTaken = true;
            this.grab(mc, "b_reverse_t29_escaped");
         }
      }
   }

   private void resolveActiveCast(Minecraft mc) {
      if (this.activeCasterId < 0 || this.activeCastStart < 0L) {
         if (this.mode.startsWith("npc_")) {
            String raw = readQuiet(this.coordDir.resolve("npc_cast_" + this.trialIdx)).trim();
            if (!raw.isEmpty() && raw.contains(":")) {
               String[] p = raw.split(":");
               this.activeCasterId = Integer.parseInt(p[0]);
               this.activeCastStart = Long.parseLong(p[1]);
            }
         } else {
            AbstractClientPlayer caster = findPlayer(mc, "CrossQaA");
            if (caster != null) {
               long now = mc.level.getGameTime();

               for (long t = Math.max(this.phaseServerTick, now - 40L); t <= now + 2L; t++) {
                  List<CloverLotusEventPayload> evs = ClientLotusEffects.events(caster.getId(), t);
                  if (!evs.isEmpty()) {
                     this.activeCasterId = caster.getId();
                     this.activeCastStart = t;
                     return;
                  }
               }
            }
         }
      }
   }

   private static int crossPageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("lotus");
      if (book == null) {
         return -1;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if ("lotus_smoke_binding_cross_prison".equals(moves.get(i).id())) {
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
