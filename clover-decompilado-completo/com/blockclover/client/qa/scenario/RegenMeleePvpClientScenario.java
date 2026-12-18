package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.combat.MeleeComboChain;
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
import org.lwjgl.glfw.GLFW;

public final class RegenMeleePvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_B = "RegenQaB";
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25595");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] clickTicks = buildClicks();
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private boolean signalledReady;
   private String lastPhase = "";
   private String mode = "";
   private int phaseTicks;
   private boolean shotHitTaken;
   private boolean shotTrickleTaken;
   private boolean shotRefillTaken;
   private final List<String> shots = new ArrayList<>();
   private final List<String> hudReadings = new ArrayList<>();

   private static int[] buildClicks() {
      int[] out = new int[5];
      int start = 0;
      out[0] = 10;

      for (int i = 0; i + 1 < out.length; i++) {
         int handoff = start + (int)MeleeComboChain.playerFrames(MeleeComboChain.chainFrames(i));
         int press = (start + handoff) / 2;
         out[i + 1] = 10 + Math.ceilDiv(press, 3);
         start = handoff;
      }

      return out;
   }

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public String description() {
      return "Two-client PvP regen & unarmed M1 QA (role=" + this.role + ")";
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
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_regen_m1_pvp", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_pvp", ANY, 0.0F, 260.0F, this::tickClient);
      s.action("write_metrics", ANY, 0.0F, (mc, audit) -> {
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("role", this.role);
         m.put("screenshots", this.shots);
         m.put("hudReadings", this.hudReadings);
         Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
         HageQa.result(audit, "pvp_client_" + this.role + "_completed", !this.shots.isEmpty(), "shots=" + this.shots);
      });
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         RoadQuestScenario.closeChapterCards(mc);
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType("A".equals(this.role) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            this.sized = true;
         }

         if (!this.signalledReady) {
            if ("A".equals(this.role) && !BattleMode.on()) {
               if (mc.gui.screen() == null) {
                  KeyMapping.click(BattleMode.KEY.getKey());
               }

               return false;
            }

            this.signalledReady = true;
            writeQuiet(this.coordDir.resolve("ready" + this.role), "ok");
         }

         if (Files.exists(this.coordDir.resolve("done"))) {
            return true;
         } else {
            String raw = readQuiet(this.coordDir.resolve("phase.txt")).trim();
            if (raw.startsWith("DONE:")) {
               return true;
            } else {
               if (!raw.isEmpty() && !raw.equals(this.lastPhase)) {
                  this.lastPhase = raw;
                  String[] parts = raw.split(":");
                  this.mode = parts.length > 1 ? parts[1] : "";
                  this.phaseTicks = 0;
                  this.shotHitTaken = false;
                  this.shotTrickleTaken = false;
                  this.shotRefillTaken = false;
                  this.aimStreak[0] = 0;
               }

               if (this.mode.isEmpty()) {
                  return false;
               } else {
                  this.phaseTicks++;
                  if ("m1_pvp".equals(this.mode)) {
                     if ("A".equals(this.role)) {
                        AbstractClientPlayer foe = findPlayer(mc, "RegenQaB");
                        if (foe != null) {
                           ShoulderAimScenario.aimAt(mc, foe.position().add(0.0, 1.1, 0.0), this.aimStreak, true);
                        }

                        for (int click : this.clickTicks) {
                           if (this.phaseTicks == click) {
                              KeyMapping.click(mc.options.keyAttack.getKey());
                           }
                        }

                        if (!this.shotHitTaken && this.phaseTicks == this.clickTicks[2] + 3) {
                           this.shotHitTaken = true;
                           this.grab(mc, "pvp_m1_caster");
                        }
                     } else if (!this.shotHitTaken && this.phaseTicks == this.clickTicks[2] + 3) {
                        this.shotHitTaken = true;
                        this.grab(mc, "pvp_m1_target");
                     }
                  } else if ("pvp_regen".equals(this.mode) && "B".equals(this.role)) {
                     if (!this.shotTrickleTaken && this.phaseTicks == 110) {
                        this.shotTrickleTaken = true;
                        this.recordHud("trickle_6s", mc);
                        this.grab(mc, "pvp_regen_trickle_6s");
                     }

                     if (!this.shotRefillTaken && this.phaseTicks == 215) {
                        this.shotRefillTaken = true;
                        this.recordHud("refill_12s", mc);
                        this.grab(mc, "pvp_regen_refill_12s");
                     }
                  }

                  return false;
               }
            }
         }
      } else {
         return Files.exists(this.coordDir.resolve("done"));
      }
   }

   private void recordHud(String label, Minecraft mc) {
      double hudHp = CloverHudLayers.inputs() == null ? -1.0 : CloverHudLayers.inputs().health();
      this.hudReadings
         .add(
            label
               + ":hp="
               + String.format(Locale.ROOT, "%.2f", mc.player.getHealth())
               + ",hud="
               + String.format(Locale.ROOT, "%.2f", hudHp)
               + ",food="
               + mc.player.getFoodData().getFoodLevel()
         );
   }

   private void grab(Minecraft mc, String name) {
      String file = name + ".png";
      Screenshot.grab(this.coordDir.toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
      this.shots.add(file);
   }

   private static AbstractClientPlayer findPlayer(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (p.getGameProfile().name().equals(name)) {
            return p;
         }
      }

      return null;
   }

   private static void writeQuiet(Path p, String s) {
      try {
         Files.writeString(p, s);
      } catch (IOException var3) {
      }
   }

   private static String readQuiet(Path p) {
      try {
         return Files.exists(p) ? Files.readString(p) : "";
      } catch (IOException var2) {
         return "";
      }
   }
}
