package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.stats.SocialNameplates;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.TabListLayer;
import com.blockclover.client.ui.hud.TabListOverlapRules;
import com.blockclover.client.ui.hud.TabListPaint;
import com.blockclover.client.ui.hud.TabListRules;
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
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class SocialUiWave2ClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String[] STATUSES = new String[]{
      "royal", "noble", "commoner", "peasant", "devil_highest", "devil_high", "devil_mid", "devil_low", "devil_lowest", ""
   };
   private static final String[] SQUADS = new String[]{
      "golden_dawn", "silver_eagles", "black_bulls", "crimson_lion", "blue_rose", "green_mantis", "coral_peacock", "purple_orca", "aqua_deer"
   };
   private final String role = System.getProperty("blockclover.qa.role", "A");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final Gson gson = new Gson();
   private int done;
   private boolean quitRequested;
   private boolean holdLiveTab;
   private boolean forceSneak;
   private boolean vanillaFallbackOk;
   private int toggleOffCountdown;
   private float targetYaw;
   private float targetPitch;
   private boolean hasLook;
   private String written = "";
   private List<PlayerPortraitKey> lookPool;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public String description() {
      return "Wave 2 Social UI (Tab list + player health bars) QA, player " + this.role;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 180.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action(
         "connect",
         ANY,
         0.0F,
         (mc, audit) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            CloverClientConfig.saveStatusLabels(true);
            Files.writeString(this.dir.resolve("loading" + this.role), "ok");
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Clover Kingdom: Rebirth", host, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("serve", ANY, 0.0F, 860.0F, this::pump);
      s.done(ANY, 0.2F);
   }

   private boolean pump(Minecraft mc) {
      try {
         if (mc.player != null) {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
            if (mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }

            if (this.hasLook) {
               mc.player.setYRot(this.targetYaw);
               mc.player.yRotO = this.targetYaw;
               mc.player.setXRot(this.targetPitch);
               mc.player.xRotO = this.targetPitch;
            }

            mc.options.keyPlayerList.setDown(this.holdLiveTab);
            mc.options.keyShift.setDown(this.forceSneak);
         }

         if (this.toggleOffCountdown > 0) {
            this.toggleOffCountdown--;
            if (this.toggleOffCountdown == 5) {
               this.vanillaFallbackOk = !TabListLayer.enabled() && CloverHudLayers.tabListBoundsPx() != null;
            } else if (this.toggleOffCountdown == 0) {
               this.holdLiveTab = false;
               CloverClientConfig.saveStatusLabels(true);
            }
         }

         Path commands = this.dir.resolve("cmd_" + this.role + ".txt");
         List<String> lines = Files.exists(commands) ? Files.readAllLines(commands) : List.of();

         while (this.done < lines.size()) {
            this.run(mc, lines.get(this.done++).split(" "));
         }

         if (mc.player != null && mc.level != null) {
            this.publishView(mc);
         }

         return this.quitRequested;
      } catch (AccessDeniedException var4) {
         return false;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   private void run(Minecraft mc, String[] parts) throws IOException {
      if (parts.length != 0 && !parts[0].isEmpty()) {
         String var3 = parts[0];
         switch (var3) {
            case "look":
               this.targetYaw = Float.parseFloat(parts[1]);
               this.targetPitch = Float.parseFloat(parts[2]);
               this.hasLook = true;
               break;
            case "clear_chat":
               mc.gui.hud.getChat().clearMessages(true);
               break;
            case "sneak":
               this.forceSneak = "on".equals(parts[1]);
               break;
            case "party_invite":
               ClientParties.send(PartyPayloads.Action.INVITE, UUID.fromString(parts[1]));
               break;
            case "party_accept":
               ClientParties.send(PartyPayloads.Action.ACCEPT, UUID.fromString(parts[1]));
               break;
            case "tab_live_open":
               TabListLayer.clearQa();
               this.holdLiveTab = true;
               break;
            case "tab_live_close":
               this.holdLiveTab = false;
               break;
            case "tab_stage":
               this.holdLiveTab = false;
               this.stageSynthetic(Integer.parseInt(parts[1]));
               break;
            case "tab_page":
               TabListLayer.setQaPage(Integer.parseInt(parts[1]));
               break;
            case "tab_toggle_off_check":
               TabListLayer.clearQa();
               CloverClientConfig.saveStatusLabels(false);
               this.holdLiveTab = true;
               this.toggleOffCountdown = 12;
               break;
            case "capture":
               this.capture(mc, parts[1]);
               break;
            case "window":
               CloverTexelFrame.setQaMonitorHeight(Integer.parseInt(parts[3]));
               GLFW.glfwSetWindowSize(mc.getWindow().handle(), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
               break;
            case "quit":
               CloverTexelFrame.clearQaMonitorHeight();
               TabListLayer.clearQa();
               this.holdLiveTab = false;
               this.forceSneak = false;
               CloverClientConfig.saveStatusLabels(true);
               this.quitRequested = true;
         }
      }
   }

   private void stageSynthetic(int count) {
      List<PlayerPortraitKey> pool = this.portraitPool();
      List<TabListLayer.QaEntry> entries = new ArrayList<>(count);
      entries.add(
         new TabListLayer.QaEntry(new TabListRules.PlayerRow("self", null, "Yuno", "royal", "golden_dawn", 22, true, true, true, false, null), pool.get(0))
      );
      String[][] featured = new String[][]{
         {"Ásta_Niño", "peasant", "black_bulls", "1", "0", "45"},
         {"Noelle", "royal", "black_bulls", "1", "0", "38"},
         {"Éclair", "noble", "silver_eagles", "1", "0", "64"},
         {"Юно_K", "commoner", "crimson_lion", "0", "0", "120"},
         {"アスタ", "peasant", "green_mantis", "0", "0", "180"},
         {"Übel", "devil_highest", "", "0", "0", "240"},
         {"Mimosa", "royal", "golden_dawn", "0", "0", "28"},
         {"Charlotte", "noble", "blue_rose", "0", "0", "52"},
         {"Dorothy", "noble", "coral_peacock", "0", "0", "320"},
         {"Rill", "noble", "aqua_deer", "0", "0", "410"},
         {"Watcher", "devil_mid", "", "0", "1", "680"}
      };

      for (int i = 0; i < featured.length && entries.size() < count; i++) {
         String[] f = featured[i];
         entries.add(
            new TabListLayer.QaEntry(
               new TabListRules.PlayerRow("f" + i, null, f[0], f[1], f[2], Integer.parseInt(f[5]), "1".equals(f[3]), false, false, "1".equals(f[4]), null),
               pool.get((i + 1) % pool.size())
            )
         );
      }

      String[] stems = new String[]{
         "Ash",
         "Bram",
         "Cinder",
         "Dove",
         "Ember",
         "Flint",
         "Garnet",
         "Haw",
         "Iron",
         "Jasper",
         "Kestrel",
         "Lark",
         "Moss",
         "Nettle",
         "Oak",
         "Pike",
         "Quill",
         "Rowan",
         "Sable",
         "Thorn",
         "Umber",
         "Vale",
         "Wren",
         "Zephyr"
      };
      String[] ends = new String[]{"bark", "wing", "heart", "field", "storm", "lock", "mane", "blade", "song", "vine"};

      for (int i = entries.size(); i < count; i++) {
         int sIdx = switch (i % 20) {
            case 0 -> 0;
            case 1, 2, 3 -> 1;
            case 4, 5, 6, 7, 8, 9 -> 2;
            case 10, 11, 12, 13, 14 -> 3;
            case 15 -> 4;
            case 16 -> 5;
            case 17 -> 6;
            case 18 -> 7 + i / 20 % 2;
            default -> 9;
         };
         String status = STATUSES[sIdx];
         boolean isDevil = status.startsWith("devil_");
         String squad = !isDevil && !status.isEmpty() && i % 3 == 0 ? SQUADS[i % SQUADS.length] : "";
         String name = stems[i % stems.length] + ends[i / stems.length % ends.length] + (i >= 100 ? i % 10 : "");

         int ping = switch (i % 7) {
            case 0, 1, 2 -> 35;
            case 3 -> 190;
            case 4 -> 420;
            case 5 -> 780;
            default -> 1150;
         };
         boolean spectator = i % 23 == 0;
         entries.add(
            new TabListLayer.QaEntry(
               new TabListRules.PlayerRow("p" + i, null, name, status, squad, ping, false, false, false, spectator, null), pool.get(i % pool.size())
            )
         );
      }

      List<List<TabListPaint.StyledPart>> header = count == 12
         ? List.of(List.of(new TabListPaint.StyledPart("Clover Kingdom ", 16769146), new TabListPaint.StyledPart("· 王国", 10148000)))
         : List.of();
      TabListLayer.stageQa(entries, "CLOVER KINGDOM: REBIRTH", header, List.of(), true, Math.max(4, ClientParties.size()), true);
   }

   private List<PlayerPortraitKey> portraitPool() {
      if (this.lookPool != null) {
         return this.lookPool;
      } else {
         AppearanceCatalog catalog = AppearanceCatalog.get();
         List<String> skins = optionIds(catalog, "skinTone", List.of("fair", "light", "warm", "tan"));
         List<String> hairs = optionIds(catalog, "hairStyle", List.of("yuno", "asta", "noelle", "mimosa"));
         List<String> hairCols = optionIds(catalog, "hairColor", List.of("black", "ash", "silver", "blonde", "brown", "rose_pink"));
         List<String> eyeShapes = optionIds(catalog, "eyeShape", List.of("sharp"));
         List<String> eyeCols = optionIds(catalog, "eyeColor", List.of("amber", "green", "blue", "violet", "brown"));
         List<String> outfits = optionIds(catalog, "outfit", List.of("hage_peasant", "commoner_tunic", "noble_coat"));
         List<String> raceMarks = optionIds(catalog, "raceMark", List.of("none"));
         List<PlayerPortraitKey> pool = new ArrayList<>(16);

         for (int i = 0; i < 16; i++) {
            String rm = i % 5 == 4 && raceMarks.size() > 1 ? raceMarks.get(1 + i % (raceMarks.size() - 1)) : "none";
            CloverAppearance look = new CloverAppearance(
               1,
               skins.get(i % skins.size()),
               hairs.get(i % hairs.size()),
               hairCols.get(i * 3 % hairCols.size()),
               eyeShapes.get(i % eyeShapes.size()),
               eyeCols.get(i * 2 % eyeCols.size()),
               outfits.get(i % outfits.size()),
               "none",
               "none",
               "none",
               rm,
               "none"
            );
            pool.add(PlayerPortraitKey.pack(look));
         }

         this.lookPool = List.copyOf(pool);
         return this.lookPool;
      }
   }

   private static List<String> optionIds(AppearanceCatalog catalog, String fieldId, List<String> fallback) {
      for (AppearanceCatalog.Field f : catalog.fields()) {
         if (fieldId.equals(f.id()) && !f.options().isEmpty()) {
            return f.optionIds();
         }
      }

      return fallback;
   }

   private void publishView(Minecraft mc) throws IOException {
      Map<String, Object> view = new LinkedHashMap<>();
      view.put("connected", true);
      view.put("done", this.done);
      view.put("partyFrames", PartyFrames.visibleCount());
      view.put("partyHiddenByTab", PartyFrames.hiddenByTabList());
      view.put("vanillaFallbackOk", this.vanillaFallbackOk);
      List<Map<String, Object>> plates = new ArrayList<>();

      for (SocialNameplates.ShownPlate p : SocialNameplates.shownPlates()) {
         Map<String, Object> row = new LinkedHashMap<>();
         row.put("entity", p.entityId());
         row.put("name", p.name());
         row.put("cover", p.cover());
         row.put("lift", p.lift());
         row.put("fill", p.fill());
         row.put("trail", p.trail());
         row.put("low", p.low());
         row.put("party", p.party());
         row.put("occluded", p.occluded());
         row.put("unit", p.unit());
         plates.add(row);
      }

      view.put("plates", plates);
      TabListLayer.ShownState st = TabListLayer.shownState();
      if (st != null) {
         Map<String, Object> tab = new LinkedHashMap<>();
         tab.put("open", st.open());
         tab.put("players", st.players());
         tab.put("columns", st.columns());
         tab.put("rowHeight", st.rowHeight());
         tab.put("squadWords", st.squadWords());
         tab.put("page", st.page());
         tab.put("pages", st.pages());
         tab.put("panelW", st.panelW());
         tab.put("panelH", st.panelH());
         tab.put("foreignRuns", st.foreignRuns());
         tab.put("drawn", st.drawn());
         tab.put("placed", st.placed());
         tab.put("texel", st.texel());
         TabListOverlapRules.RectPx b = st.boundsPx();
         tab.put("bounds", List.of(b.left(), b.top(), b.right(), b.bottom()));
         view.put("tab", tab);
      }

      view.put("window", List.of(mc.getWindow().getWidth(), mc.getWindow().getHeight()));
      CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
      CloverHudLayers.Rect v = CloverHudLayers.vitalsRect();
      Map<String, Object> hud = new LinkedHashMap<>();
      hud.put("vitals", px(f, new PartyFramesLayout.Rect(v.x(), v.y(), v.w(), v.h())));
      hud.put("tracker", px(f, QuestHud.trackerRectTexels(f)));
      hud.put("party", px(f, PartyFrames.rect()));
      view.put("hud", hud);
      String text = this.gson.toJson(view);
      if (!text.equals(this.written)) {
         Path tmp = this.dir.resolve("view_" + this.role + ".tmp");
         Files.writeString(tmp, text);
         Files.move(tmp, this.dir.resolve("view_" + this.role + ".json"), StandardCopyOption.REPLACE_EXISTING);
         this.written = text;
      }
   }

   @Nullable
   private static List<Integer> px(CloverTexelFrame f, @Nullable PartyFramesLayout.Rect r) {
      int t = f.t();
      return r == null ? null : List.of(r.x() * t, r.y() * t, (r.x() + r.w()) * t, (r.y() + r.h()) * t);
   }

   private void capture(Minecraft mc, String label) throws IOException {
      Files.createDirectories(this.dir.resolve("screenshots"));
      Screenshot.grab(this.dir.toFile(), label + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
   }
}
