package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverSekkeEventPayload;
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

public final class SekkeLizardPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "SekkeQaA";
   private static final String USER_B = "SekkeQaB";
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25596");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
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
   private boolean sawCasterWarningBug;
   private int defenderWarningTicks;
   private boolean shotLockTaken;
   private boolean shotImpactTaken;
   private final List<String> shots = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 960L;
   }

   @Override
   public String description() {
      return "Two-client Sekke Poison Lizard close-range PvP QA (role=" + this.role + ", server=" + this.server + ")";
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
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_sekke_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 900.0F, this::tickClient);
      s.action("write_metrics", ANY, 0.0F, (mc, audit) -> {
         releaseKeys(mc);
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("role", this.role);
         m.put("sawCasterWarningBug", this.sawCasterWarningBug);
         m.put("defenderWarningTicks", this.defenderWarningTicks);
         m.put("screenshots", this.shots);
         Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
         HageQa.result(audit, "caster_warning_hidden", !"A".equals(this.role) || !this.sawCasterWarningBug, "sawCasterWarningBug=" + this.sawCasterWarningBug);
         if ("B".equals(this.role)) {
            HageQa.result(audit, "defender_saw_warning", this.defenderWarningTicks > 0, "defenderWarningTicks=" + this.defenderWarningTicks);
         }
      });
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.sized = true;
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
      String[] parts = raw.split(":");
      if (parts.length >= 3) {
         this.lastPhase = raw;
         releaseKeys(mc);
         this.trialIdx = Integer.parseInt(parts[0]);
         this.mode = parts[1];
         this.trialId = parts[2];
         this.phaseServerTick = parts.length > 3 ? Long.parseLong(parts[3]) : mc.level.getGameTime();
         this.phaseTicks = 0;
         this.castSent = false;
         this.dodgeSent = false;
         this.activeCasterId = -1;
         this.activeCastStart = -1L;
         this.shotLockTaken = false;
         this.shotImpactTaken = false;
         this.aimStreak[0] = 0;
         if ("A".equals(this.role)) {
            mc.options.setCameraType("point_blank_1".equals(this.trialId) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
         } else {
            mc.options
               .setCameraType(
                  !"close_beside_crouch_1".equals(this.trialId)
                        && !"step_climb_1".equals(this.trialId)
                        && !"pillar_corner_1".equals(this.trialId)
                        && !"escape_mars_dodge_1".equals(this.trialId)
                        && !"escape_sprint_juke_1".equals(this.trialId)
                     ? CameraType.FIRST_PERSON
                     : CameraType.THIRD_PERSON_BACK
               );
         }
      }
   }

   private void tickCaster(Minecraft mc) {
      AbstractClientPlayer foe = findPlayer(mc, "SekkeQaB");
      if (foe != null) {
         Vec3 targetPt = foe.position().add(0.0, 1.0, 0.0);
         ShoulderAimScenario.aimAt(mc, targetPt, this.aimStreak, true);
         if (!this.castSent && this.phaseTicks >= 10) {
            int page = lizardPageIndex();
            if (page >= 0) {
               this.castSent = true;
               CloverShoulderAim.resend(mc.player);
               ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
            }
         }

         if (this.castSent && ClientTells.auditWarning(mc.player.getId(), mc.level.getGameTime())) {
            this.sawCasterWarningBug = true;
         }

         if ("walk_strafe_1".equals(this.trialId) && this.castSent && !this.shotLockTaken && this.phaseTicks >= 48) {
            this.shotLockTaken = true;
            this.grab(mc, "a_walk_strafe_t38_shoulder");
         }

         if ("point_blank_1".equals(this.trialId) && this.castSent && !this.shotImpactTaken && this.phaseTicks >= 54) {
            this.shotImpactTaken = true;
            this.grab(mc, "a_point_blank_t44_fp");
         }

         String age = this.trialId;

         int shotAt = switch (age) {
            case "close_beside_crouch_2" -> 45;
            case "step_climb_1", "pillar_corner_1" -> 42;
            case "escape_sprint_juke_1" -> 45;
            default -> -1;
         };
         long age = this.casterCastAge(mc);
         if (shotAt > 0 && !this.shotImpactTaken && age >= shotAt) {
            this.shotImpactTaken = true;
            this.grab(mc, "a_" + this.trialId + "_t" + shotAt + "_shoulder");
         }
      }
   }

   private long casterCastAge(Minecraft mc) {
      if (this.activeCastStart < 0L) {
         long now = mc.level.getGameTime();

         for (long t = Math.max(this.phaseServerTick, now - 55L); t <= now + 2L; t++) {
            if (!ClientSekkeEffects.events(mc.player.getId(), t).isEmpty()) {
               this.activeCastStart = t;
               break;
            }
         }
      }

      return this.activeCastStart < 0L ? -1L : mc.level.getGameTime() - this.activeCastStart;
   }

   private void tickDefender(Minecraft mc) {
      this.resolveActiveCast(mc);
      long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
      if (this.activeCasterId >= 0 && castAge >= 29L && castAge <= 43L && ClientTells.auditWarning(this.activeCasterId, mc.level.getGameTime())) {
         this.defenderWarningTicks++;
      }

      if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         String var4 = this.mode;
         switch (var4) {
            case "close_beside_crouch":
               boolean facesCaster = "close_beside_crouch_2".equals(this.trialId);
               face(mc, facesCaster ? 0.0F : -90.0F, facesCaster ? 8.0F : 18.0F);
               if (castAge >= 38L && castAge <= 41L) {
                  (facesCaster ? mc.options.keyLeft : mc.options.keyUp).setDown(true);
                  mc.options.keyShift.setDown(false);
               } else if (castAge >= 42L) {
                  mc.options.keyUp.setDown(false);
                  mc.options.keyLeft.setDown(false);
                  mc.options.keyShift.setDown(true);
               } else {
                  releaseKeys(mc);
               }
               break;
            case "walk_strafe":
               face(mc, -90.0F, 12.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               mc.options.keyJump.setDown(false);
               break;
            case "step_climb":
               face(mc, -90.0F, 18.0F);
               mc.options.keyUp.setDown(castAge >= 24L);
               mc.options.keySprint.setDown(false);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_strafe":
               face(mc, -90.0F, 10.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "pillar_corner":
               face(mc, 90.0F, 12.0F);
               mc.options.keyUp.setDown(castAge >= 24L && castAge <= 33L);
               mc.options.keySprint.setDown(false);
               break;
            case "escape_mars_dodge":
               face(mc, -90.0F, 14.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               if (castAge >= 38L && !this.dodgeSent) {
                  this.dodgeSent = true;
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 1, 0), new CustomPacketPayload[0]);
               }
               break;
            case "escape_sprint_juke":
               if (castAge < 24L) {
                  releaseKeys(mc);
                  face(mc, -90.0F, 12.0F);
               } else {
                  face(mc, castAge >= 34L ? 90.0F : -90.0F, 12.0F);
                  mc.options.keyUp.setDown(true);
                  mc.options.keySprint.setDown(true);
                  mc.player.setSprinting(true);
                  mc.options.keyJump.setDown(false);
               }
               break;
            default:
               releaseKeys(mc);
         }

         if ("close_beside_crouch_1".equals(this.trialId)) {
            if (!this.shotLockTaken && castAge >= 38L && castAge <= 40L) {
               this.shotLockTaken = true;
               this.grab(mc, "b_close_crouch_t38_warn");
            }

            if (!this.shotImpactTaken && castAge >= 47L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_close_crouch_t47_burst");
            }
         } else if ("step_climb_1".equals(this.trialId)) {
            if (!this.shotLockTaken && castAge >= 38L && castAge <= 40L) {
               this.shotLockTaken = true;
               this.grab(mc, "b_step_climb_t38_warn");
            }

            if (!this.shotImpactTaken && castAge >= 46L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_step_climb_t46_hit");
            }
         } else if ("close_beside_crouch_2".equals(this.trialId) && !this.shotLockTaken && castAge >= 38L && castAge <= 40L) {
            this.shotLockTaken = true;
            this.grab(mc, "b_close_crouch_t38_target_eyes");
         } else if ("pillar_corner_1".equals(this.trialId)) {
            if (!this.shotLockTaken && castAge >= 38L && castAge <= 40L) {
               this.shotLockTaken = true;
               this.grab(mc, "b_pillar_corner_t38_warn");
            }

            if (!this.shotImpactTaken && castAge >= 46L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_pillar_corner_t46_hit");
            }
         } else if ("escape_mars_dodge_1".equals(this.trialId) && !this.shotImpactTaken && castAge >= 46L) {
            this.shotImpactTaken = true;
            this.grab(mc, "b_mars_dodge_t46_escaped");
         } else if ("escape_sprint_juke_1".equals(this.trialId)) {
            if (!this.shotLockTaken && castAge >= 38L && castAge <= 40L) {
               this.shotLockTaken = true;
               this.grab(mc, "b_sprint_juke_t38_warn");
            }

            if (!this.shotImpactTaken && castAge >= 46L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_sprint_juke_t46_escaped");
            }
         }
      }
   }

   private void resolveActiveCast(Minecraft mc) {
      if (this.activeCasterId < 0 || this.activeCastStart < 0L) {
         AbstractClientPlayer caster = findPlayer(mc, "SekkeQaA");
         if (caster != null) {
            long now = mc.level.getGameTime();

            for (long t = Math.max(this.phaseServerTick, now - 55L); t <= now + 2L; t++) {
               List<CloverSekkeEventPayload> evs = ClientSekkeEffects.events(caster.getId(), t);
               if (!evs.isEmpty()) {
                  this.activeCasterId = caster.getId();
                  this.activeCastStart = t;
                  return;
               }
            }
         }
      }
   }

   private static int lizardPageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("sekke");
      if (book == null) {
         return -1;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if ("sekke_poison_lizard".equals(moves.get(i).id())) {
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
