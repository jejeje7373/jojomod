package com.blockclover.client.qa.scenario;

import com.blockclover.client.party.ClientParties;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.party.PartyPayloads;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.net.RelicEnterPayload;
import com.blockclover.relic.net.RelicPickPayload;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class RelicPartyClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String VAULT = "vault_three_vows";
   private static final String KILN = "hideout_cinder_kiln";
   private final String role = System.getProperty("blockclover.qa.role", "A");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private int done;
   private String written = "";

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
      return "Two-player relic dungeon party client (" + this.role + ")";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action("ready_signal", ANY, 0.0F, (mc, audit) -> Files.writeString(this.dir.resolve("loading" + this.role), "ok"));
      s.waitFor("serve_relic_party_audit", ANY, 0.0F, 380.0F, this::pump);
      s.done(ANY, 0.2F);
   }

   private boolean pump(Minecraft mc) {
      try {
         if (mc.player != null) {
            if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
            } else if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }
         }

         Path commands = this.dir.resolve("cmd_" + this.role + ".txt");
         List<String> lines = Files.exists(commands) ? Files.readAllLines(commands) : List.of();

         while (this.done < lines.size()) {
            String raw = lines.get(this.done++).trim();
            if (!raw.isEmpty()) {
               this.run(mc, raw.split("\\s+"));
            }
         }

         this.writeView(mc);
         return Files.exists(this.dir.resolve("done"));
      } catch (AccessDeniedException var5) {
         return false;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   private void run(Minecraft mc, String[] c) {
      String var3 = c[0];
      switch (var3) {
         case "connect":
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Relic Party QA", host, Type.OTHER), false, null
            );
            break;
         case "party_invite":
            ClientParties.send(PartyPayloads.Action.INVITE, UUID.fromString(c[1]));
            break;
         case "party_accept":
            ClientParties.send(PartyPayloads.Action.ACCEPT, UUID.fromString(c[1]));
            break;
         case "relic_enter":
            ClientPacketDistributor.sendToServer(RelicEnterPayload.enter(c[1]), new CustomPacketPayload[0]);
            break;
         case "relic_pick":
            ClientPacketDistributor.sendToServer(new RelicPickPayload(c[1], Integer.parseInt(c[2])), new CustomPacketPayload[0]);
            break;
         default:
            throw new IllegalArgumentException("Unknown command: " + String.join(" ", c));
      }
   }

   private void writeView(Minecraft mc) throws IOException {
      Map<String, Object> view = new LinkedHashMap<>();
      view.put("done", this.done);
      view.put("connected", mc.player != null && mc.level != null);
      view.put("partySize", ClientParties.named().size());
      RelicState state = RelicClientState.state();
      view.put("ownedTomes", List.copyOf(state.ownedTomes().keySet()));
      view.put("seenScrolls", List.copyOf(state.seenScrolls()));
      view.put("relicCounts", state.counts());
      view.put("pickCount", state.picks().size());
      view.put("firstPickId", state.picks().isEmpty() ? "" : state.picks().getFirst().pickId());
      view.put("firstPickOptions", state.picks().isEmpty() ? List.of() : state.picks().getFirst().options());
      Map<String, RelicState.Lockout> locks = RelicClientState.lockouts();
      RelicState.Lockout vLock = locks.get("vault_three_vows");
      view.put("vaultLockReason", vLock == null ? "" : vLock.reason().name());
      view.put("vaultLockMins", vLock == null ? -1L : RelicClientState.lockoutLeftMs("vault_three_vows") / 60000L);
      RelicState.Lockout kLock = locks.get("hideout_cinder_kiln");
      view.put("kilnLockReason", kLock == null ? "" : kLock.reason().name());
      view.put("kilnLockMins", kLock == null ? -1L : RelicClientState.lockoutLeftMs("hideout_cinder_kiln") / 60000L);
      RelicClientState.Refusal doorRef = RelicClientState.lastRefusal("door");
      view.put("doorRefusalCode", doorRef == null ? "" : doorRef.code());
      view.put("doorRefusalScope", doorRef == null ? "" : doorRef.scope());
      String json = new Gson().toJson(view);
      if (!json.equals(this.written)) {
         Path temp = this.dir.resolve("view_" + this.role + ".tmp");
         Files.writeString(temp, json);
         Files.move(temp, this.dir.resolve("view_" + this.role + ".json"), StandardCopyOption.REPLACE_EXISTING);
         this.written = json;
      }
   }
}
