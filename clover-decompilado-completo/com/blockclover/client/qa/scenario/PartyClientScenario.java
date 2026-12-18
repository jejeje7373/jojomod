package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.client.appearance.ClientPlayerPortraits;
import com.blockclover.client.appearance.PlayerPortraitFaces;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.worldevent.ClientWorldEventAllies;
import com.blockclover.party.PartyPayloads;
import com.blockclover.quest.QuestState;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class PartyClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final String role = System.getProperty("blockclover.qa.role");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final List<String> notices = new ArrayList<>();
   private boolean stayDead;
   private boolean keepScreen;
   private int denyTicks;
   private int done;
   private String written = "";
   private final Set<String> captured = new LinkedHashSet<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 6600L;
   }

   @Override
   public String description() {
      return "Party paths and friendly fire on a dedicated server, player " + this.role;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 180.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action("listen", ANY, 0.0F, (mc, audit) -> {
         QuestClientModel.listen(new QuestClientModel.Listener() {
            {
               Objects.requireNonNull(PartyClientScenario.this);
            }

            @Override
            public void notice(QuestState.Notice notice) {
               if (notice.key() != null && (notice.key().startsWith("blockclover.party.") || notice.key().startsWith("worldevent.blockclover."))) {
                  PartyClientScenario.this.notices.add(notice.key());
               }
            }
         });
         Files.writeString(this.dir.resolve("loading" + this.role), "ok");
      });
      s.waitFor("serve_the_server_audit", ANY, 0.0F, 6500.0F, this::pump);
      s.done(ANY, 0.2F);
   }

   private boolean pump(Minecraft mc) {
      try {
         if (mc.player != null) {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (mc.player.isDeadOrDying()) {
               if (!this.stayDead) {
                  mc.player.respawn();
               }
            } else if (!this.keepScreen && mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }

            if (this.denyTicks > 0) {
               mc.options.keyShift.setDown(true);
               if (this.denyTicks == 2) {
                  tap(mc, 89);
               }

               if (--this.denyTicks == 0) {
                  mc.options.keyShift.setDown(false);
               }
            }
         }

         Path commands = this.dir.resolve("cmd_" + this.role + ".txt");
         List<String> lines = Files.exists(commands) ? Files.readAllLines(commands) : List.of();

         while (this.done < lines.size()) {
            this.run(mc, lines.get(this.done++).split(" "));
         }

         Map<String, Object> view = new LinkedHashMap<>();
         view.put("done", this.done);
         view.put("connected", mc.player != null && mc.level != null);
         view.put("leader", String.valueOf(ClientParties.leader() == null ? new UUID(0L, 0L) : ClientParties.leader()));
         view.put("members", ClientParties.named().stream().map(m -> m.name() + ":" + m.online()).toList());
         view.put("in", ClientParties.invites().stream().filter(i -> i.incoming()).map(i -> i.name()).toList());
         view.put("out", ClientParties.invites().stream().filter(i -> !i.incoming()).map(i -> i.name()).toList());
         view.put("seconds", ClientParties.invites().stream().map(i -> i.secondsLeft()).toList());
         view.put("blocked", ClientParties.blocked().stream().map(m -> m.name()).toList());
         view.put("notices", this.notices);
         view.put("partySize", ClientParties.size());
         view.put("partyFramesBottom", PartyFrames.bottom());
         PartyFramesLayout.Rect rect = PartyFrames.rect();
         view.put("partyFramesRect", rect == null ? "" : rect.x() + "," + rect.y() + "," + rect.w() + "," + rect.h());
         view.put("partyFramesVisible", PartyFrames.visibleCount());
         view.put("partyFramesHiddenByTab", PartyFrames.hiddenByTabList());
         CloverTexelFrame tf = CloverTexelFrame.of(mc.getWindow());
         view.put("screenCols", tf.cols());
         view.put("screenRows", tf.rows());
         Map<String, String> portraits = new LinkedHashMap<>();
         Map<String, Boolean> eventAllied = new LinkedHashMap<>();
         Set<UUID> knownIds = new LinkedHashSet<>();
         if (mc.player != null) {
            knownIds.add(mc.player.getUUID());
         }

         if (mc.getConnection() != null) {
            for (PlayerInfo pi : mc.getConnection().getListedOnlinePlayers()) {
               knownIds.add(pi.getProfile().id());
            }
         }

         for (PartyPayloads.Member m : ClientParties.named()) {
            knownIds.add(m.id());
         }

         for (UUID u : knownIds) {
            PlayerPortraitKey pk = ClientPlayerPortraits.keyOf(u);
            portraits.put(u.toString(), pk.lo() + ":" + pk.hi() + ":" + PlayerPortraitFaces.ready(pk));
            if (mc.player != null) {
               eventAllied.put(u.toString(), ClientWorldEventAllies.allied(mc.player.getUUID(), u));
            }
         }

         view.put("portraits", portraits);
         view.put("eventAllied", eventAllied);
         view.put("captures", List.copyOf(this.captured));
         String json = new Gson().toJson(view);
         if (!json.equals(this.written)) {
            Path temp = this.dir.resolve("view_" + this.role + ".tmp");
            Files.writeString(temp, json);
            Files.move(temp, this.dir.resolve("view_" + this.role + ".json"), StandardCopyOption.REPLACE_EXISTING);
            this.written = json;
         }

         return Files.exists(this.dir.resolve("done"));
      } catch (AccessDeniedException var13) {
         return false;
      } catch (IOException var14) {
         throw new UncheckedIOException(var14);
      }
   }

   private void run(Minecraft mc, String[] c) {
      String var3 = c[0];
      switch (var3) {
         case "connect":
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Party QA", host, Type.OTHER), false, null);
            break;
         case "disconnect":
            mc.disconnectFromWorld(Component.empty());
            break;
         case "send":
            for (int i = 0; i < Integer.parseInt(c[3]); i++) {
               ClientParties.send(PartyPayloads.Action.valueOf(c[1]), UUID.fromString(c[2]));
            }
            break;
         case "stay_dead":
            this.stayDead = Boolean.parseBoolean(c[1]);
            break;
         case "key_accept":
            tap(mc, 89);
            break;
         case "key_deny":
            this.denyTicks = 3;
            break;
         case "raw":
            ClientPacketDistributor.sendToServer(new PartyPayloads.ActionPayload(Integer.parseInt(c[1]), UUID.fromString(c[2])), new CustomPacketPayload[0]);
            break;
         case "cmd":
            if (mc.player != null && mc.player.connection != null) {
               mc.player.connection.sendCommand(String.join(" ", Arrays.copyOfRange(c, 1, c.length)));
            }
            break;
         case "open_party":
            this.keepScreen = true;
            CloverStatSheetScreen sheet = new CloverStatSheetScreen();
            mc.gui.setScreen(sheet);
            sheet.setTab("party");
            break;
         case "close_screen":
            this.keepScreen = false;
            mc.gui.setScreen(null);
            break;
         case "tab_hold":
            mc.options.keyPlayerList.setDown(Boolean.parseBoolean(c[1]));
            break;
         case "capture":
            String name = c[1];
            Screenshot.grab(this.dir.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> this.captured.add(name)));
            break;
         default:
            throw new IllegalArgumentException(String.join(" ", c));
      }
   }

   private static void tap(Minecraft mc, int key) {
      try {
         ClientAudit.Script.tapKey(mc, key);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }
}
