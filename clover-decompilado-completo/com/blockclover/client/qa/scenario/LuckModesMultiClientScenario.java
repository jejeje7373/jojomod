package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.AstaStrainSurface;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.vfx.CloverLuckWorldVisuals;
import com.blockclover.client.magic.vfx.CloverMarsWorldVisuals;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class LuckModesMultiClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "CloverQaA";
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25590");
   private final String role = System.getProperty("blockclover.qa.role", "B").toUpperCase(Locale.ROOT);
   private final Path coord = Path.of(
      System.getProperty("blockclover.qa.coordDir", System.getenv("CLOVER_QA_COORD_DIR") != null ? System.getenv("CLOVER_QA_COORD_DIR") : "coord")
   );
   private final Set<String> acked = new HashSet<>();
   private String activePhase = "";
   private int phaseTicks;
   private long sampleStartBoots;
   private long sampleStartGloves;
   private long sampleStartArmor;
   private long sampleStartTitan;
   private boolean disconnected;
   private boolean reconnecting;
   private boolean captureInFlight;

   @Override
   public String description() {
      return "Wave 2 Points 9 & 14 three-client audit (role=" + this.role + ")";
   }

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title_ready", ANY, 0.3F, 60.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() != null && mc.level == null);
      s.action(
         "connect",
         ANY,
         0.2F,
         (mc, a) -> ConnectScreen.startConnecting(
            new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_luck_3p", this.server, Type.OTHER), false, null
         )
      );
      s.waitFor("joined", ANY, 0.0F, 90.0F, mc -> {
         if (mc.level != null && mc.player != null && mc.getSingleplayerServer() == null) {
            Screen scr = mc.gui.screen();
            if (scr != null && !(scr instanceof ConnectScreen) && !(scr instanceof LevelLoadingScreen)) {
               mc.gui.setScreen(null);
               return false;
            } else {
               return scr == null;
            }
         } else {
            return false;
         }
      });
      s.action("setup_view", ANY, 0.2F, (mc, a) -> {
         CharacterRenderMode.set(CharacterOutline.shaderPackInUse() ? CharacterRenderMode.FULL_OUTLINE : CharacterRenderMode.FULL);
         CloverTaskCamera.setQaAllowFirstPerson(true);
         CloverShoulderCamera.setQaDisableShoulder(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(65);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         this.writeAck("ready", Map.of("ok", true));
      });
      s.waitFor("phase_loop", ANY, 0.0F, 560.0F, mc -> this.tickLoop(mc, s));
      s.done(ANY, 0.2F);
   }

   private boolean tickLoop(Minecraft mc, ClientAudit.Script a) {
      if (this.captureInFlight) {
         return false;
      } else {
         String phase = this.readPhase();
         if (phase.isEmpty()) {
            return false;
         } else if ("done".equals(phase)) {
            this.writeAck("done", Map.of("ok", true));
            return true;
         } else {
            if (!phase.equals(this.activePhase)) {
               this.activePhase = phase;
               this.phaseTicks = 0;
               this.disconnected = false;
               this.reconnecting = false;
            }

            if (this.acked.contains(phase)) {
               return false;
            } else if ("A".equals(this.role)) {
               if (phase.endsWith("_respawn_a")) {
                  if (mc.player == null || !mc.player.isDeadOrDying() && !(mc.gui.screen() instanceof DeathScreen)) {
                     if (mc.player != null && mc.player.isAlive() && mc.gui.screen() == null) {
                        this.writeAck(phase, Map.of("ok", true));
                     }
                  } else {
                     mc.player.respawn();
                  }
               } else if (phase.endsWith("_disconnect_a")) {
                  if (!this.disconnected && mc.level != null) {
                     this.disconnected = true;
                     mc.disconnect(new TitleScreen(), false);
                  } else if (this.disconnected && mc.level == null) {
                     this.writeAck(phase, Map.of("ok", true));
                  }
               } else if (phase.endsWith("_reconnect_a")) {
                  if (!this.reconnecting && mc.level == null) {
                     this.reconnecting = true;
                     ConnectScreen.startConnecting(
                        new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_luck_3p", this.server, Type.OTHER), false, null
                     );
                  } else if (mc.level != null && mc.player != null) {
                     Screen scr = mc.gui.screen();
                     if (scr != null && !(scr instanceof ConnectScreen) && !(scr instanceof LevelLoadingScreen)) {
                        mc.gui.setScreen(null);
                     } else if (scr == null) {
                        this.writeAck(phase, Map.of("ok", true));
                     }
                  }
               }

               return false;
            } else {
               boolean isMyCheck = "B".equals(this.role) && (phase.endsWith("_observe_b") || phase.endsWith("_confirm_on") || phase.endsWith("_check_b"))
                  || "C".equals(this.role) && (phase.endsWith("_observe_c") || phase.endsWith("_check_c"));
               if (isMyCheck && mc.level != null && mc.player != null) {
                  AbstractClientPlayer target = this.findActor(mc);
                  if (target != null) {
                     this.lookAt(mc, target);
                  }

                  if (this.phaseTicks == 0) {
                     this.sampleStartBoots = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots");
                     this.sampleStartGloves = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves");
                     this.sampleStartArmor = CloverMarsWorldVisuals.drawn("mars_nemean_armor");
                     this.sampleStartTitan = CloverMarsWorldVisuals.drawn("mars_heavy_armored_titan");
                  }

                  this.phaseTicks++;
                  if (this.phaseTicks < 14) {
                     return false;
                  } else {
                     long dBoots = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") - this.sampleStartBoots;
                     long dGloves = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves") - this.sampleStartGloves;
                     long dArmor = CloverMarsWorldVisuals.drawn("mars_nemean_armor") - this.sampleStartArmor;
                     long dTitan = CloverMarsWorldVisuals.drawn("mars_heavy_armored_titan") - this.sampleStartTitan;
                     double now = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                     int tid = target == null ? -1 : target.getId();
                     boolean statusBoots = target != null && CloverLuckStatus.of(target).boots();
                     boolean statusGloves = target != null && CloverLuckStatus.of(target).gloves();
                     boolean statusArmor = target != null && CloverMarsStatus.of(target).armorHp() > 0.0F;
                     boolean statusTitan = target != null && CloverMarsStatus.of(target).titanHp() > 0.0F;
                     boolean modeActive = tid >= 0 && ClientModes.has(tid);
                     boolean strainActive = target != null && (CloverDemonSlayerRpg.active(target) || AstaStrainSurface.amount(target, now) > 0.01F);
                     boolean bones = tid >= 0 && CloverModeBones.get(tid) != null;
                     boolean ok;
                     if (phase.startsWith("p9_gloves_other")) {
                        ok = target != null && statusGloves && dGloves > 0L && bones;
                     } else if (phase.endsWith("_confirm_on")) {
                        if (phase.contains("_boots_")) {
                           ok = target != null && statusBoots && dBoots > 0L;
                        } else if (phase.contains("_gloves_")) {
                           ok = target != null && statusGloves && dGloves > 0L;
                        } else if (phase.contains("_mars_armor_")) {
                           ok = target != null && statusArmor && dArmor > 0L;
                        } else if (phase.contains("_mars_titan_")) {
                           ok = target != null && statusTitan && dTitan > 0L;
                        } else if (phase.contains("_asta_")) {
                           ok = target != null && (modeActive || strainActive);
                        } else {
                           ok = true;
                        }
                     } else if (phase.contains("_boots_")) {
                        ok = !statusBoots && dBoots == 0L;
                     } else if (phase.contains("_gloves_")) {
                        ok = !statusGloves && dGloves == 0L;
                     } else if (phase.contains("_mars_armor_")) {
                        ok = !statusArmor && dArmor == 0L;
                     } else if (phase.contains("_mars_titan_")) {
                        ok = !statusTitan && dTitan == 0L;
                     } else if (phase.contains("_asta_")) {
                        ok = !modeActive && !strainActive;
                     } else {
                        ok = true;
                     }

                     Map<String, Object> payload = new LinkedHashMap<>();
                     payload.put("ok", ok);
                     payload.put("role", this.role);
                     payload.put("targetPresent", target != null);
                     payload.put("dBoots", dBoots);
                     payload.put("dGloves", dGloves);
                     payload.put("dArmor", dArmor);
                     payload.put("dTitan", dTitan);
                     payload.put("statusBoots", statusBoots);
                     payload.put("statusGloves", statusGloves);
                     payload.put("statusArmor", statusArmor);
                     payload.put("statusTitan", statusTitan);
                     payload.put("modeActive", modeActive);
                     payload.put("strainActive", strainActive);
                     payload.put("bonesPresent", bones);
                     boolean shouldSnap = phase.startsWith("p9_gloves_other")
                        || phase.equals("p14_boots_toggle_confirm_on")
                        || phase.equals("p14_boots_toggle_check_b")
                        || phase.equals("p14_boots_death_respawn_check_b")
                        || phase.equals("p14_boots_logout_relogin_check_b")
                        || phase.equals("p14_boots_dimension_check_b")
                        || phase.equals("p14_boots_leave_off_return_check_b")
                        || phase.equals("p14_boots_leave_return_toggle_check_b")
                        || phase.equals("p14_boots_fightgroup_ghost_check_b")
                        || phase.equals("p14_boots_book_switch_check_b")
                        || phase.equals("p14_mars_armor_leave_off_return_check_b")
                        || phase.equals("p14_mars_titan_leave_off_return_check_b")
                        || phase.equals("p14_asta_death_and_dim_check_b");
                     if (shouldSnap) {
                        this.captureInFlight = true;
                        Path shots = this.coord.resolve("screenshots");

                        try {
                           Files.createDirectories(shots);
                        } catch (IOException var29) {
                        }

                        String file = this.role + "_" + phase + ".png";
                        Screenshot.grab(this.coord.toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> {
                           this.writeAck(phase, payload);
                           this.captureInFlight = false;
                        });
                     } else {
                        this.writeAck(phase, payload);
                     }

                     return false;
                  }
               } else {
                  return false;
               }
            }
         }
      }
   }

   @Nullable
   private AbstractClientPlayer findActor(Minecraft mc) {
      if (mc.level == null) {
         return null;
      } else {
         for (AbstractClientPlayer p : mc.level.players()) {
            if ("CloverQaA".equals(p.getPlainTextName())) {
               return p;
            }
         }

         return null;
      }
   }

   private void lookAt(Minecraft mc, AbstractClientPlayer target) {
      Vec3 from = mc.player.getEyePosition();
      Vec3 to = target.position().add(0.0, 1.0, 0.0);
      Vec3 d = to.subtract(from);
      float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
      mc.player.setYRot(yaw);
      mc.player.yRotO = yaw;
      mc.player.setYHeadRot(yaw);
      mc.player.yHeadRotO = yaw;
      mc.player.setXRot(pitch);
      mc.player.xRotO = pitch;
   }

   private String readPhase() {
      Path p = this.coord.resolve("phase.txt");
      if (!Files.isRegularFile(p)) {
         return "";
      } else {
         try {
            return Files.readString(p).trim();
         } catch (IOException var3) {
            return "";
         }
      }
   }

   private void writeAck(String phase, Map<String, Object> data) {
      this.acked.add(phase);

      try {
         Files.createDirectories(this.coord);
         Files.writeString(this.coord.resolve("ack_" + this.role + "_" + phase + ".json"), new GsonBuilder().create().toJson(data));
      } catch (IOException var4) {
         throw new IllegalStateException(var4);
      }
   }
}
