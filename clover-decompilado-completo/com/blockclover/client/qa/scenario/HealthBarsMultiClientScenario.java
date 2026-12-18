package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.render.CloverPipelineHealth;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.party.PartyPayloads;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.lwjgl.glfw.GLFW;

public final class HealthBarsMultiClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final String role = System.getProperty("blockclover.qa.role", "A");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final Gson gson = new Gson();
   private int done;
   private boolean connectedStarted;
   private String written = "";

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
      return "3-client health bars visibility & isolation QA, player " + this.role;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 180.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action("connect", ANY, 0.0F, (mc, audit) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
         Files.writeString(this.dir.resolve("loading" + this.role), "ok");
         String host = System.getProperty("blockclover.qa.server");
         ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Health Bars QA", host, Type.OTHER), false, null);
         this.connectedStarted = true;
      });
      s.waitFor("serve", ANY, 0.0F, 500.0F, this::pump);
      s.done(ANY, 0.2F);
   }

   private boolean pump(Minecraft mc) {
      try {
         if (mc.player != null) {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }
         }

         Path commands = this.dir.resolve("cmd_" + this.role + ".txt");
         List<String> lines = Files.exists(commands) ? Files.readAllLines(commands) : List.of();

         while (this.done < lines.size()) {
            this.run(mc, lines.get(this.done++).split(" "));
         }

         if (mc.player != null && mc.level != null) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("connected", true);
            view.put("done", this.done);
            List<Map<String, Object>> bars = new ArrayList<>();

            for (EnemyBars.Shown b : EnemyBars.shown()) {
               Map<String, Object> row = new LinkedHashMap<>();
               row.put("entity", b.entity());
               row.put("name", b.name());
               row.put("level", b.level());
               row.put("tier", b.tier());
               row.put("cover", b.cover());
               row.put("health", b.health());
               row.put("texel", b.texel());
               row.put("x", b.x());
               row.put("y", b.y());
               bars.add(row);
            }

            view.put("bars", bars);
            view.put("partyFramesVisible", PartyFrames.visibleCount());
            view.put("vitalsTexel", CloverHudLayers.drawn()[2]);
            CloverPipelineHealth.Report report = CloverPipelineHealth.lastReport();
            view.put("pipelineHealthy", report != null && report.allHealthy());
            String json = this.gson.toJson(view);
            if (!json.equals(this.written)) {
               Path tmp = this.dir.resolve("view_" + this.role + ".tmp");
               Files.writeString(tmp, json);
               Files.move(tmp, this.dir.resolve("view_" + this.role + ".json"), StandardCopyOption.REPLACE_EXISTING);
               this.written = json;
            }
         }

         return this.connectedStarted && Files.exists(this.dir.resolve("done"));
      } catch (AccessDeniedException var9) {
         return false;
      } catch (IOException var10) {
         throw new UncheckedIOException(var10);
      }
   }

   private void run(Minecraft mc, String[] c) {
      String var3 = c[0];
      switch (var3) {
         case "party_invite":
            ClientParties.send(PartyPayloads.Action.INVITE, UUID.fromString(c[1]));
            break;
         case "party_accept":
            ClientParties.send(PartyPayloads.Action.ACCEPT, UUID.fromString(c[1]));
            break;
         case "capture":
            try {
               Files.createDirectories(this.dir.resolve("screenshots"));
            } catch (IOException var6) {
            }

            Screenshot.grab(this.dir.toFile(), c[1] + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
            break;
         default:
            throw new IllegalArgumentException(String.join(" ", c));
      }
   }
}
