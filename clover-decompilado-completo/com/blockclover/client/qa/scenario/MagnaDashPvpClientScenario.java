package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.MarsDefensePayload;
import com.blockclover.skill.CastSkillMovePayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class MagnaDashPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "DashQaA";
   private static final String USER_B = "DashQaB";
   private static final String MOVE = "magna_cinder_step";
   private static final Set<String> AIM_STRAIGHT = Set.of("blast", "trail", "punch");
   private static final Set<String> SHOTS = Set.of("stand_1", "sprint_strafe_1", "blast_1", "punch_1");
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25596");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private boolean signalledReady;
   private int clearScreenTicks;
   private String lastPhase = "";
   private int trialIdx = -1;
   private String mode = "";
   private String trialId = "";
   private int phaseTicks;
   private int request;
   private int lastAttack = -100;
   private boolean castSent;
   private boolean dodgeSent;
   private long castStart = -1L;
   private int warnTicks;
   @Nullable
   private Vec3 centre;
   private final Set<String> shotsTaken = new HashSet<>();
   private final List<String> shots = new ArrayList<>();
   private final List<Map<String, Object>> rows = new ArrayList<>();
   private int attacks;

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
      return "Two-client Magna Flame Dash PvP QA (role=" + this.role + ", server=" + this.server + ")";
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
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_dash_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 540.0F, this::tickClient);
      s.action("write_metrics", ANY, 0.0F, (mc, audit) -> {
         releaseKeys(mc);
         this.endRow();
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("role", this.role);
         m.put("attacks", this.attacks);
         m.put("trials", this.rows);
         m.put("screenshots", this.shots);
         Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
         long launched = this.rows.stream().filter(r -> (Boolean)r.get("cast")).count();
         long warned = this.rows.stream().filter(r -> (Integer)r.get("warnTicks") > 0).count();
         if ("A".equals(this.role)) {
            HageQa.result(audit, "caster_never_sees_blast_warning", launched > 0L && warned == 0L, "casts=" + launched + " trialsWithWarning=" + warned);
         } else {
            HageQa.result(audit, "target_sees_blast_warning", launched > 0L && warned == launched, "casts=" + launched + " trialsWithWarning=" + warned);
         }
      });
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType("A".equals(this.role) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0E-5);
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
            if (this.clearScreenTicks < 20) {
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
               String cast = readQuiet(this.coordDir.resolve("cast.txt")).trim();
               if (this.castStart < 0L && cast.startsWith(this.trialIdx + ":")) {
                  this.castStart = Long.parseLong(cast.substring(cast.indexOf(58) + 1));
               }

               long age = this.castStart >= 0L ? mc.level.getGameTime() - this.castStart : -1L;
               AbstractClientPlayer a = findPlayer(mc, "DashQaA");
               AbstractClientPlayer b = findPlayer(mc, "DashQaB");
               if (a != null && age >= 0L && age <= 20L && ClientTells.auditWarning(a.getId(), mc.level.getGameTime())) {
                  this.warnTicks++;
                  Vec3 c = ClientTells.auditMovingCentre(a.getId());
                  if (c != null) {
                     this.centre = c;
                  }
               }

               if ("A".equals(this.role)) {
                  this.tickCaster(mc, b, age);
               } else {
                  this.tickTarget(mc, a, age);
               }

               if (SHOTS.contains(this.trialId)) {
                  for (long at : new long[]{8L, 13L}) {
                     String name = this.role.toLowerCase(Locale.ROOT) + "_" + this.trialId + "_t" + at;
                     if (age >= at && this.shotsTaken.add(name)) {
                        this.grab(mc, name);
                     }
                  }
               }

               return false;
            }
         } else {
            releaseKeys(mc);
            return true;
         }
      } else {
         return Files.exists(this.coordDir.resolve("done"));
      }
   }

   private void onNewPhase(Minecraft mc, String raw) {
      this.endRow();
      this.lastPhase = raw;
      releaseKeys(mc);
      String[] parts = raw.split(":");
      this.trialIdx = Integer.parseInt(parts[0]);
      this.mode = parts[1];
      this.trialId = parts[2];
      this.phaseTicks = 0;
      this.castSent = this.dodgeSent = false;
      this.castStart = -1L;
      this.warnTicks = 0;
      this.centre = null;
      this.lastAttack = -100;
      this.aimStreak[0] = 0;
   }

   private void endRow() {
      if (this.trialIdx >= 0 && !this.trialId.isEmpty()) {
         Map<String, Object> row = new LinkedHashMap<>();
         row.put("trial", this.trialId);
         row.put("cast", this.castStart >= 0L);
         row.put("warnTicks", this.warnTicks);
         row.put("lastDrawnCentre", this.centre == null ? null : List.of(r2(this.centre.x), r2(this.centre.y), r2(this.centre.z)));
         this.rows.add(row);
         this.trialId = "";
      }
   }

   private void tickCaster(Minecraft mc, @Nullable AbstractClientPlayer foe, long age) {
      if (foe != null) {
         Vec3 target = AIM_STRAIGHT.contains(this.mode) ? new Vec3(0.5, mc.player.getY() + 1.0, 14.5) : foe.position().add(0.0, 1.0, 0.0);
         ShoulderAimScenario.aimAt(mc, target, this.aimStreak, true);
         if ((this.castSent || this.phaseTicks < 10) && (!this.castSent || age >= 0L || this.phaseTicks % 15 != 0 || this.phaseTicks > 70)) {
            if (this.castSent && (age < 0L || age <= 4L)) {
               CloverShoulderAim.resend(mc.player);
            }
         } else {
            this.castSent = true;
            CloverShoulderAim.resend(mc.player);
            ClientPacketDistributor.sendToServer(new CastSkillMovePayload("magna_cinder_step", ++this.request), new CustomPacketPayload[0]);
         }
      }
   }

   private void tickTarget(Minecraft mc, @Nullable AbstractClientPlayer caster, long age) {
      if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         String var5 = this.mode;
         switch (var5) {
            case "walk_strafe":
            case "dodge":
               run(mc, -90.0F, false, false);
               break;
            case "sprint_strafe":
               run(mc, -90.0F, true, false);
               break;
            case "sprint_jump":
               run(mc, -90.0F, true, true);
               break;
            case "sprint_away":
               run(mc, 0.0F, true, false);
               break;
            default:
               releaseKeys(mc);
               face(mc, "punch".equals(this.mode) ? 90.0F : 180.0F, 20.0F);
         }

         if ("dodge".equals(this.mode) && age >= 4L && !this.dodgeSent) {
            this.dodgeSent = true;
            ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 0, 1), new CustomPacketPayload[0]);
         }

         if ("punch".equals(this.mode)
            && caster != null
            && age >= 4L
            && age <= 12L
            && this.phaseTicks - this.lastAttack >= 4
            && mc.player.getEyePosition().distanceTo(caster.getBoundingBox().getCenter()) <= 2.6) {
            this.lastAttack = this.phaseTicks;
            this.attacks++;
            mc.gameMode.attack(mc.player, caster);
            mc.player.swing(InteractionHand.MAIN_HAND);
         }
      }
   }

   private static void run(Minecraft mc, float yaw, boolean sprint, boolean jump) {
      face(mc, yaw, 15.0F);
      mc.options.keyUp.setDown(true);
      mc.options.keySprint.setDown(sprint);
      if (sprint) {
         mc.player.setSprinting(true);
      }

      mc.options.keyJump.setDown(jump && mc.player.onGround());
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

   private static double r2(double v) {
      return Math.round(v * 100.0) / 100.0;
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
