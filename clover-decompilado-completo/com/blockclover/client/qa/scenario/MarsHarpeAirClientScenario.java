package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientHitFeel;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.RoadTrinketScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.network.HitFeelPayload;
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
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class MarsHarpeAirClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "HarpeQaA";
   private static final String USER_B = "HarpeQaB";
   private static final double FLOOR_Y = 151.0;
   private static final double STRAFE_HALF = 1.4;
   private static final int FINISHER_TICK = 71;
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
   private long phaseServerTick;
   private boolean flyB;
   private int phaseTicks;
   private boolean castSent;
   private int castReqId;
   private long activeCastStart = -1L;
   private boolean dodgeSent;
   private int strafeSign = 1;
   private final List<Boolean> feelLast = new ArrayList<>();
   @Nullable
   private List<HitFeelPayload> feelTap;
   private final Map<String, String> finisherProblems = new LinkedHashMap<>();
   private boolean cameraFreedomVerified;
   private float cameraProbeExpectedPitch = Float.NaN;
   @Nullable
   private ArmorStand observer;
   @Nullable
   private Vec3 obsEye;
   @Nullable
   private Vec3 obsLook;
   @Nullable
   private String pendingGrabName;
   private int pendingGrabTicks;
   private boolean restoreCameraNextTick;
   private CameraType restoreCamType = CameraType.THIRD_PERSON_BACK;
   private boolean shotPrimaryTaken;
   private boolean shotSecondaryTaken;
   private int shotStage;
   private final Map<String, Map<String, Object>> trialMetrics = new LinkedHashMap<>();
   private final List<String> shots = new ArrayList<>();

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
      return "Two-client Mars Harpe Air PvP QA (role=" + this.role + ", server=" + this.server + ")";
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
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_harpe_air_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 360.0F, this::tickClient);
      s.action(
         "write_metrics",
         ANY,
         0.0F,
         (mc, audit) -> {
            this.restoreCamera(mc);
            releaseKeys(mc);
            this.recordCurrentTrial(mc);
            ClientHitFeel.qaTap(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", this.role);
            m.put("cameraFreedomVerified", this.cameraFreedomVerified);
            m.put("trials", this.trialMetrics);
            m.put("screenshots", this.shots);
            Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
            if ("A".equals(this.role)) {
               HageQa.result(audit, "camera_never_locked", this.cameraFreedomVerified, "cameraFreedomVerified=" + this.cameraFreedomVerified);
               HageQa.result(
                  audit, "harpe_finisher_last_blade_only", this.finisherProblems.isEmpty() && !this.trialMetrics.isEmpty(), "problems=" + this.finisherProblems
               );
            }

            HageQa.result(audit, "captures_taken", !this.shots.isEmpty(), "shots=" + this.shots);
         }
      );
      s.done(ANY, 0.2F);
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

         mc.gui.hud.getChat().clearMessages(false);
         mc.gui.toastManager().clear();
         if (mc.gui.screen() instanceof RoadTrinketScreen card) {
            card.onClose();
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
            this.restoreCamera(mc);
            releaseKeys(mc);
            return true;
         } else {
            String raw = readQuiet(this.coordDir.resolve("phase.txt")).trim();
            if (raw.startsWith("DONE:")) {
               this.restoreCamera(mc);
               releaseKeys(mc);
               return true;
            } else {
               if (!raw.isEmpty() && !raw.equals(this.lastPhase)) {
                  this.recordCurrentTrial(mc);
                  this.onNewPhase(mc, raw);
               }

               if (this.trialIdx < 0) {
                  return false;
               } else {
                  this.phaseTicks++;
                  if ("A".equals(this.role)) {
                     this.pollHitFeel(mc);
                  }

                  if (this.restoreCameraNextTick) {
                     this.restoreCameraNextTick = false;
                     this.restoreCamera(mc);
                  }

                  if (this.pendingGrabName != null) {
                     if (this.observer != null && this.obsEye != null && this.obsLook != null) {
                        this.placeObserver();
                     }

                     if (--this.pendingGrabTicks <= 0) {
                        this.grab(mc, this.pendingGrabName);
                        this.pendingGrabName = null;
                        this.restoreCameraNextTick = true;
                     }
                  }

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
      this.restoreCamera(mc);
      releaseKeys(mc);
      String[] parts = raw.split(":");
      this.trialIdx = Integer.parseInt(parts[0]);
      this.trialId = parts[1];
      this.phaseServerTick = parts.length > 2 ? Long.parseLong(parts[2]) : mc.level.getGameTime();
      this.flyB = parts.length > 3 && "1".equals(parts[3]);
      this.phaseTicks = 0;
      this.castSent = false;
      this.activeCastStart = -1L;
      this.dodgeSent = false;
      this.strafeSign = 1;
      this.feelLast.clear();
      if (this.feelTap != null) {
         this.feelTap.clear();
      }

      this.aimStreak[0] = 0;
      this.shotPrimaryTaken = false;
      this.shotSecondaryTaken = false;
      this.shotStage = 0;
      if ("A".equals(this.role)) {
         this.restoreCamType = "flying_steep_fp".equals(this.trialId) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
         mc.options.setCameraType(this.restoreCamType);
      } else {
         mc.options.setCameraType("air_dodge".equals(this.trialId) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
      }
   }

   private void tickCaster(Minecraft mc) {
      AbstractClientPlayer foe = findPlayer(mc, "HarpeQaB");
      if (foe != null) {
         this.resolveCastStart(mc, mc.player.getId());
         long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
         if (this.observer == null && this.pendingGrabName == null) {
            if (Float.isFinite(this.cameraProbeExpectedPitch)) {
               if (Math.abs(mc.player.getXRot() - this.cameraProbeExpectedPitch) < 0.05F) {
                  this.cameraFreedomVerified = true;
               }

               this.cameraProbeExpectedPitch = Float.NaN;
            }

            Vec3 aimPt = foe.position().add(0.0, "ledge_up".equals(this.trialId) ? 1.3 : 0.95, 0.0);
            if ("flying_air_pull".equals(this.trialId)) {
               aimPt = aimPt.add(-0.9, 0.0, 0.0);
            } else if ("air_dodge".equals(this.trialId) && castAge >= 49L && castAge < 54L) {
               aimPt = new Vec3(0.5, 157.45, -6.5);
            }

            if ("flying_overhead".equals(this.trialId) && castAge == 24L) {
               float probe = mc.player.getXRot() - 2.0F;
               mc.player.setXRot(probe);
               mc.player.xRotO = probe;
               this.cameraProbeExpectedPitch = probe;
            } else if ("flying_steep_fp".equals(this.trialId)) {
               float[] rot = CloverAimMath.rotation(aimPt.subtract(mc.player.getEyePosition()));
               mc.player.setYRot(rot[0]);
               mc.player.setXRot(rot[1]);
               mc.player.yRotO = rot[0];
               mc.player.xRotO = rot[1];
               mc.player.setYHeadRot(rot[0]);
            } else {
               ShoulderAimScenario.aimAt(mc, aimPt, this.aimStreak, true);
            }
         }

         if (!this.castSent && this.phaseTicks >= 12) {
            int page = harpePageIndex();
            if (page >= 0) {
               this.castSent = true;
               ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
            }
         }

         if (castAge >= 74L && !this.trialMetrics.containsKey(this.trialId)) {
            this.recordCurrentTrial(mc);
         }

         if (castAge >= 0L) {
            String var10 = this.trialId;
            switch (var10) {
               case "flying_overhead":
                  if (!this.shotPrimaryTaken && castAge >= 53L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "a_flying_overhead_shoulder");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 56L) {
                     this.shotSecondaryTaken = true;
                     this.startSideCapture(mc, new Vec3(-11.0, 154.6, -2.0), new Vec3(0.5, 154.6, -2.0), "a_flying_overhead_side");
                  }
                  break;
               case "flying_steep_fp":
                  if (this.shotStage == 0 && castAge >= 25L) {
                     this.shotStage = 1;
                     this.startSideCapture(mc, new Vec3(-3.6, 152.5, 0.3), new Vec3(0.5, 152.5, 0.3), "a_flying_steep_pose_side_t28");
                  }

                  if (this.shotStage == 1 && castAge >= 44L) {
                     this.shotStage = 2;
                     this.startSideCapture(mc, new Vec3(-3.6, 152.5, 0.3), new Vec3(0.5, 152.5, 0.3), "a_flying_steep_pose_side_t47");
                  }

                  if (!this.shotPrimaryTaken && castAge >= 53L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "a_flying_steep_first");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 59L && this.observer == null && this.pendingGrabName == null) {
                     this.shotSecondaryTaken = true;
                     mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                     this.pendingGrabName = "a_flying_steep_shoulder";
                     this.pendingGrabTicks = 3;
                  }
                  break;
               case "flying_air_pull":
                  if (!this.shotPrimaryTaken && castAge >= 56L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "a_flying_air_pull_shoulder");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 57L) {
                     this.shotSecondaryTaken = true;
                     this.startSideCapture(mc, new Vec3(-8.0, 154.4, -3.0), new Vec3(0.5, 154.2, -3.0), "a_flying_air_pull_side");
                  }
                  break;
               case "jumping_strafe":
                  if (!this.shotPrimaryTaken && castAge >= 54L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "a_jumping_shoulder");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 59L) {
                     this.shotSecondaryTaken = true;
                     this.startSideCapture(mc, new Vec3(-7.5, 152.4, -4.5), new Vec3(0.5, 152.0, -4.0), "a_jumping_side");
                  }
                  break;
               case "ledge_up":
                  if (!this.shotPrimaryTaken && castAge >= 53L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "a_ledge_up_shoulder");
                  }
                  break;
               case "cliff_down":
                  if (this.shotStage == 0 && castAge >= 51L) {
                     this.shotStage = 1;
                     this.grab(mc, "a_cliff_down_shoulder");
                  }

                  if (this.shotStage == 1 && castAge >= 54L) {
                     this.shotStage = 2;
                     Vec3 eye = mc.player.getEyePosition();
                     Vec3 at = foe.position().add(0.0, 0.95, 0.0);
                     this.startSideCapture(mc, eye.add(at.subtract(eye).normalize().scale(1.0)), at, "a_cliff_down_first");
                  }

                  if (!this.shotPrimaryTaken && castAge >= 58L && this.observer == null) {
                     this.shotPrimaryTaken = true;
                     this.startSideCapture(mc, new Vec3(-7.2, 155.6, -2.5), new Vec3(0.5, 155.0, -2.5), "a_cliff_down_side");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 64L) {
                     this.shotSecondaryTaken = true;
                     this.startSideCapture(mc, new Vec3(-7.2, 155.6, -2.5), new Vec3(0.5, 154.6, -2.8), "a_cliff_down_shatter_side");
                  }
                  break;
               case "flat_ground":
                  if (!this.shotPrimaryTaken && castAge >= 53L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "a_flat_ground_shoulder");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 71L) {
                     this.shotSecondaryTaken = true;
                     this.grab(mc, "a_finisher_caster");
                  }
                  break;
               case "air_dodge":
                  if (!this.shotPrimaryTaken && castAge >= 56L) {
                     this.shotPrimaryTaken = true;
                     this.startSideCapture(mc, new Vec3(-7.5, 155.6, -3.5), new Vec3(0.5, 155.5, -5.5), "a_air_dodge_side");
                  }
            }
         }
      }
   }

   private void tickDefender(Minecraft mc) {
      AbstractClientPlayer caster = findPlayer(mc, "HarpeQaA");
      if (caster != null) {
         this.resolveCastStart(mc, caster.getId());
         Vec3 marsChest = caster.position().add(0.0, 1.4, 0.0);
         float[] look = CloverAimMath.rotation(marsChest.subtract(mc.player.getEyePosition()));
         mc.player.setYRot(look[0]);
         mc.player.setXRot(look[1]);
         mc.player.setYHeadRot(look[0]);
      }

      long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
      if (this.flyB) {
         mc.player.getAbilities().mayfly = true;
         mc.player.getAbilities().flying = true;
         if (!"air_dodge".equals(this.trialId) && castAge < 49L) {
            mc.player.setDeltaMovement(Vec3.ZERO);
         }
      }

      if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         String var5 = this.trialId;
         switch (var5) {
            case "jumping_strafe":
               this.strafeAcross(mc, caster);
               mc.options.keyJump.setDown(true);
               break;
            case "ledge_up":
               this.strafeAcross(mc, caster);
               break;
            case "air_dodge":
               if (castAge >= 49L) {
                  if (!this.dodgeSent) {
                     this.dodgeSent = true;
                     ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 1, 0), new CustomPacketPayload[0]);
                  }

                  mc.options.keyRight.setDown(true);
                  mc.options.keyShift.setDown(true);
               }
               break;
            default:
               releaseKeys(mc);
         }

         if (castAge >= 74L && !this.trialMetrics.containsKey(this.trialId)) {
            this.recordCurrentTrial(mc);
         }

         if (castAge >= 0L) {
            var5 = this.trialId;
            switch (var5) {
               case "flying_overhead":
                  if (!this.shotPrimaryTaken && castAge >= 52L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_flying_overhead_target");
                  }
                  break;
               case "flying_steep_fp":
                  if (!this.shotPrimaryTaken && castAge >= 52L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_flying_steep_target");
                  }
                  break;
               case "ledge_up":
                  if (!this.shotPrimaryTaken && castAge >= 52L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_ledge_up_target");
                  }
                  break;
               case "flying_air_pull":
                  if (!this.shotPrimaryTaken && castAge >= 52L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_flying_air_pull_target");
                  }
                  break;
               case "jumping_strafe":
                  if (!this.shotPrimaryTaken && castAge >= 52L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_jumping_target");
                  }

                  if (!this.shotSecondaryTaken && castAge >= 71L) {
                     this.shotSecondaryTaken = true;
                     this.grab(mc, "b_finisher_target_fp");
                  }
                  break;
               case "cliff_down":
                  if (!this.shotPrimaryTaken && castAge >= 53L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_cliff_down_target");
                  }
                  break;
               case "flat_ground":
                  if (!this.shotPrimaryTaken && castAge >= 52L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_flat_ground_target");
                     mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                  }

                  if (!this.shotSecondaryTaken && castAge >= 71L) {
                     this.shotSecondaryTaken = true;
                     this.grab(mc, "b_finisher_target");
                  }
                  break;
               case "air_dodge":
                  if (!this.shotPrimaryTaken && castAge >= 56L) {
                     this.shotPrimaryTaken = true;
                     this.grab(mc, "b_air_dodge_target");
                  }
            }
         }
      }
   }

   private void resolveCastStart(Minecraft mc, int casterId) {
      if (this.activeCastStart < 0L) {
         CloverMarsEventPayload ev = ClientMarsEffects.latest(casterId, "mars_harpe");
         if (ev != null && ev.start() >= this.phaseServerTick - 2L) {
            this.activeCastStart = ev.start();
         }
      }
   }

   private void recordCurrentTrial(Minecraft mc) {
      if (this.trialIdx >= 0 && !this.trialId.isEmpty() && mc.level != null) {
         AbstractClientPlayer caster = findPlayer(mc, "HarpeQaA");
         if (caster != null && this.activeCastStart >= 0L) {
            ClientMarsEffects.Run run = ClientMarsEffects.run(caster.getId(), this.activeCastStart, "mars_harpe");
            if (run != null) {
               int hits = 0;
               int misses = 0;
               int aims = 0;
               double lastTellY = Double.NaN;
               boolean laneShown = false;

               for (CloverMarsEventPayload e : run.events()) {
                  String finishers = e.event();
                  switch (finishers) {
                     case "hit":
                        hits++;
                        break;
                     case "miss":
                        misses++;
                        break;
                     case "aim":
                        aims++;
                        break;
                     case "tell":
                        lastTellY = e.pos().y;
                        Vec3 loc = CloverMarsGeometry.local(e.origin(), e.yaw(), e.pos());
                        laneShown = CloverMarsGeometry.harpeVolleyLaneStart(loc) != null;
                  }
               }

               Map<String, Object> row = new LinkedHashMap<>();
               row.put("castStart", this.activeCastStart);
               row.put("clientHits", hits);
               row.put("clientMisses", misses);
               row.put("aimEvents", aims);
               row.put("tellY", Double.isFinite(lastTellY) ? Math.round(lastTellY * 100.0) / 100.0 : null);
               row.put("volleyLaneShown", laneShown);
               boolean lastBladeHit = run.events().stream().anyMatch(e -> "hit".equals(e.event()) && e.step() == 9);
               int finishers = (int)this.feelLast.stream().filter(b -> b).count();
               boolean finisherOk = lastBladeHit ? finishers == 1 && this.feelLast.get(this.feelLast.size() - 1) : finishers == 0;
               row.put("hitFeelContacts", this.feelLast.size());
               row.put("hitFeelFinishers", finishers);
               row.put("lastBladeHit", lastBladeHit);
               row.put("finisherOnLastBladeOnly", finisherOk);
               if (finisherOk) {
                  this.finisherProblems.remove(this.trialId);
               } else {
                  this.finisherProblems.put(this.trialId, "feel=" + this.feelLast + " lastBladeHit=" + lastBladeHit);
               }

               this.trialMetrics.put(this.trialId, row);
            }
         }
      }
   }

   private void pollHitFeel(Minecraft mc) {
      if (this.feelTap == null) {
         ClientHitFeel.qaTap(this.feelTap = new ArrayList<>());
      }

      for (HitFeelPayload hit : this.feelTap) {
         if (hit.attacker() == mc.player.getId()) {
            this.feelLast.add(hit.contact() == 255);
         }
      }

      this.feelTap.clear();
   }

   private void startSideCapture(Minecraft mc, Vec3 eye, Vec3 look, String name) {
      this.obsEye = eye;
      this.obsLook = look;
      this.observer = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      this.observer.setId(-999999);
      this.placeObserver();
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(this.observer);
      this.pendingGrabName = name;
      this.pendingGrabTicks = 3;
   }

   private void placeObserver() {
      if (this.observer != null && this.obsEye != null && this.obsLook != null) {
         float[] rot = CloverAimMath.rotation(this.obsLook.subtract(this.obsEye));
         this.observer.snapTo(this.obsEye.x, this.obsEye.y - this.observer.getEyeHeight(), this.obsEye.z, rot[0], rot[1]);
         this.observer.setYHeadRot(rot[0]);
      }
   }

   private void restoreCamera(Minecraft mc) {
      this.pendingGrabName = null;
      this.pendingGrabTicks = 0;
      this.restoreCameraNextTick = false;
      this.observer = null;
      this.obsEye = null;
      this.obsLook = null;
      if (mc.player != null) {
         mc.setCameraEntity(mc.player);
         if ("A".equals(this.role)) {
            mc.options.setCameraType(this.restoreCamType);
         }
      }
   }

   private static int harpePageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("mars");
      if (book == null) {
         return -1;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if ("mars_harpe".equals(moves.get(i).id())) {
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

   private void strafeAcross(Minecraft mc, @Nullable AbstractClientPlayer caster) {
      double dx = mc.player.getX() - (caster != null ? caster.getX() : 0.5);
      if (dx <= -1.4) {
         this.strafeSign = 1;
      } else if (dx >= 1.4) {
         this.strafeSign = -1;
      }

      float pitch = caster == null ? 0.0F : CloverAimMath.rotation(caster.position().add(0.0, 1.4, 0.0).subtract(mc.player.getEyePosition()))[1];
      face(mc, 0.0F, pitch);
      mc.options.keyLeft.setDown(this.strafeSign > 0);
      mc.options.keyRight.setDown(this.strafeSign < 0);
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
      mc.options.keyShift.setDown(false);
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
