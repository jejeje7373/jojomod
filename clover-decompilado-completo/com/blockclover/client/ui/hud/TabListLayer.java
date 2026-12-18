package com.blockclover.client.ui.hud;

import com.blockclover.BlockClover;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.stats.ClientStatusLabels;
import com.blockclover.client.stats.ClientTabListStatuses;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.network.TabListStatusPayloads;
import com.blockclover.stats.StatusLabels;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class TabListLayer {
   private static final CloverUiTexture PANEL_TEXTURE = new CloverUiTexture("tab_list_panel");
   private static boolean frameChecked;
   @Nullable
   private static TabListLayer.Prepared framePrepared;
   @Nullable
   private static TabListLayer.LayoutKey cachedLayoutKey;
   @Nullable
   private static TabListRules.Layout cachedLayout;
   @Nullable
   private static int[] cachedPanelSize;
   @Nullable
   private static TabListLayer.PaintKey paintedKey;
   @Nullable
   private static TabListPaint.Painted painted;
   private static boolean wasOpen;
   private static int currentPage = -1;
   private static int qaPinnedPage = -1;
   private static int lastPageCount = 1;
   @Nullable
   private static TabListLayer.ShownState lastShown;
   @Nullable
   private static TabListLayer.QaOverride qaOverride;

   private TabListLayer() {
   }

   public static void register(IEventBus modBus) {
      TabListFaces.register(modBus);
      modBus.addListener(e -> e.registerAbove(VanillaGuiLayers.TAB_LIST, BlockClover.id("tab_list"), TabListLayer::render));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getName().equals(VanillaGuiLayers.TAB_LIST) && enabled()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         frameChecked = false;
         framePrepared = null;
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, TabListLayer::onMouseScroll);
      NeoForge.EVENT_BUS.addListener(e -> clear());
   }

   public static boolean enabled() {
      if (ClientStatusLabels.enabled()) {
         return true;
      } else {
         ClientPacketListener connection = Minecraft.getInstance().getConnection();
         return connection != null && connection.getListedOnlinePlayers().size() > 80;
      }
   }

   public static boolean qaForcedOpen() {
      TabListLayer.QaOverride qa = qaOverride;
      return qa != null && qa.forceOpen();
   }

   @Nullable
   public static TabListOverlapRules.RectPx boundsPx() {
      if (!enabled()) {
         resetOpenState();
         return null;
      } else {
         TabListLayer.Prepared p = prepareFrame(Minecraft.getInstance());
         return p == null ? null : p.bounds();
      }
   }

   @Nullable
   public static TabListLayer.ShownState shownState() {
      return lastShown;
   }

   public static TabListLayer.FaceStats faceStats() {
      return TabListFaces.stats();
   }

   public static void stageQa(
      List<TabListLayer.QaEntry> entries,
      String server,
      List<List<TabListPaint.StyledPart>> header,
      List<List<TabListPaint.StyledPart>> footer,
      boolean inParty,
      int partyMax,
      boolean forceOpen
   ) {
      qaOverride = new TabListLayer.QaOverride(List.copyOf(entries), server, List.copyOf(header), List.copyOf(footer), inParty, partyMax, forceOpen);
      currentPage = -1;
      qaPinnedPage = -1;
      cachedLayoutKey = null;
      cachedLayout = null;
      cachedPanelSize = null;
      paintedKey = null;
      frameChecked = false;
      framePrepared = null;
   }

   public static void setQaPage(int page) {
      int clamped = Math.max(0, page);
      qaPinnedPage = clamped;
      currentPage = clamped;
      frameChecked = false;
      framePrepared = null;
   }

   public static void clearQa() {
      qaOverride = null;
      currentPage = -1;
      qaPinnedPage = -1;
      cachedLayoutKey = null;
      cachedLayout = null;
      cachedPanelSize = null;
      paintedKey = null;
      frameChecked = false;
      framePrepared = null;
   }

   private static void resetOpenState() {
      wasOpen = false;
      currentPage = -1;
      lastPageCount = 1;
      lastShown = null;
   }

   private static void clear() {
      frameChecked = false;
      framePrepared = null;
      cachedLayoutKey = null;
      cachedLayout = null;
      cachedPanelSize = null;
      paintedKey = null;
      painted = null;
      qaPinnedPage = -1;
      qaOverride = null;
      resetOpenState();
      PANEL_TEXTURE.retire();
   }

   private static void onMouseScroll(MouseScrollingEvent event) {
      if (enabled() && wasOpen && lastPageCount > 1) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.gui.screen() == null && isOpen(mc)) {
            event.setCanceled(true);
            int wheel = event.getAccumulatedScrollY() != 0 ? event.getAccumulatedScrollY() : -event.getAccumulatedScrollX();
            if (wheel != 0) {
               currentPage = TabListRules.turn(Math.max(0, currentPage), -Integer.signum(wheel), lastPageCount);
            }
         }
      }
   }

   private static boolean isOpen(Minecraft mc) {
      if (mc.level == null || mc.player == null || mc.gui.hud.isHidden()) {
         return false;
      } else if (qaForcedOpen()) {
         return true;
      } else {
         return !mc.options.keyPlayerList.isDown()
            ? false
            : !mc.isLocalServer()
               || mc.player.connection.getListedOnlinePlayers().size() > 1
               || mc.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) != null;
      }
   }

   @Nullable
   private static TabListLayer.Prepared prepareFrame(Minecraft mc) {
      if (frameChecked) {
         return framePrepared;
      } else {
         frameChecked = true;
         if (!isOpen(mc)) {
            resetOpenState();
            framePrepared = null;
            return null;
         } else {
            boolean justOpened = !wasOpen;
            wasOpen = true;
            if (justOpened) {
               currentPage = qaPinnedPage >= 0 ? qaPinnedPage : -1;
            }

            CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
            TabListRules.Words words = translatedWords();
            TabListRules.ForeignWidth foreignWidth = cp -> Math.max(1, mc.font.width(Character.toString(cp)));
            Map<String, PlayerPortraitKey> qaLooks = Map.of();
            TabListLayer.QaOverride qa = qaOverride;
            List<TabListRules.PlayerRow> players;
            String serverName;
            List<List<TabListPaint.StyledPart>> headerLines;
            List<List<TabListPaint.StyledPart>> footerLines;
            boolean inParty;
            int partyMax;
            if (qa != null) {
               players = new ArrayList<>(qa.entries().size());
               Map<String, PlayerPortraitKey> looks = new HashMap<>();

               for (TabListLayer.QaEntry e : qa.entries()) {
                  players.add(e.row());
                  if (e.look() != null) {
                     looks.put(e.row().id(), e.look());
                  }
               }

               qaLooks = looks;
               serverName = qa.server();
               headerLines = qa.header();
               footerLines = qa.footer();
               inParty = qa.inParty();
               partyMax = qa.partyMax();
            } else {
               players = collectPlayers(mc);
               serverName = resolveServerName(mc);
               Component rawHeader = null;
               Component rawFooter = null;
               if (mc.gui.hud.getTabList() instanceof TabListBoundsProvider provider) {
                  rawHeader = provider.blockclover$tabHeader();
                  rawFooter = provider.blockclover$tabFooter();
               }

               headerLines = extractLines(rawHeader);
               footerLines = extractLines(rawFooter);
               inParty = ClientParties.inParty();
               partyMax = ClientParties.size();
            }

            List<TabListLayer.RowKey> rowKeys = new ArrayList<>(players.size());

            for (TabListRules.PlayerRow p : players) {
               rowKeys.add(
                  new TabListLayer.RowKey(
                     p.id(), p.name(), p.status(), p.squad(), TabListRules.pingBars(p.ping()), p.party(), p.leader(), p.self(), p.spectator(), p.score()
                  )
               );
            }

            TabListLayer.LayoutKey layoutKey = new TabListLayer.LayoutKey(
               rowKeys, f.cols(), f.rows(), serverName, headerLines, footerLines, inParty, partyMax, words
            );
            int maxW = Math.max(190, f.cols() - 12);
            int[] sz;
            TabListRules.Layout lay;
            if (cachedLayout != null && cachedPanelSize != null && layoutKey.equals(cachedLayoutKey)) {
               lay = cachedLayout;
               sz = cachedPanelSize;
            } else {
               int hh = TabListPaint.headerHeight(headerLines);
               int fh = TabListPaint.footerHeight(footerLines);
               lay = TabListRules.layout(players, f.cols(), f.rows(), hh, fh, 13, words, foreignWidth);
               TabListPaint.Model sizeModel = new TabListPaint.Model(lay, 0, serverName, headerLines, footerLines, maxW, inParty, partyMax);
               sz = TabListPaint.panelSize(sizeModel, foreignWidth);
               cachedLayoutKey = layoutKey;
               cachedLayout = lay;
               cachedPanelSize = sz;
            }

            int pages = lay.pages().size();
            lastPageCount = pages;
            int page = currentPage < 0 ? lay.selfPage() : TabListRules.turn(currentPage, 0, pages);
            currentPage = page;
            TabListPaint.Model model = new TabListPaint.Model(lay, page, serverName, headerLines, footerLines, maxW, inParty, partyMax);
            TabListOverlapRules.RectPx bounds = TabListRules.boundsPx(f.cols(), sz[0], sz[1], f.t());
            TabListLayer.PaintKey paintKey = new TabListLayer.PaintKey(layoutKey, page);
            framePrepared = new TabListLayer.Prepared(f, paintKey, model, words, bounds, qaLooks);
            return framePrepared;
         }
      }
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      if (!enabled()) {
         resetOpenState();
      } else {
         Minecraft mc = Minecraft.getInstance();
         TabListLayer.Prepared prep = prepareFrame(mc);
         if (prep != null) {
            TabListRules.ForeignWidth foreignWidth = cp -> Math.max(1, mc.font.width(Character.toString(cp)));
            if (painted == null || PANEL_TEXTURE.id() == null || !prep.key().equals(paintedKey)) {
               TabListPaint.Painted next = TabListPaint.paint(prep.model(), prep.words(), foreignWidth);
               PANEL_TEXTURE.upload(next.surface());
               painted = next;
               paintedKey = prep.key();
            }

            TabListPaint.Painted p = painted;
            CloverTexelFrame f = prep.frame();
            TabListOverlapRules.RectPx b = prep.bounds();
            g.nextStratum();
            f.push(g.pose(), b.left(), b.top());
            PANEL_TEXTURE.draw(g, 0, 0);

            for (TabListPaint.FaceSlot slot : p.faces()) {
               PlayerPortraitKey override = prep.qaLooks().get(slot.id());
               TabListFaces.draw(g, slot.uuid(), override, slot.x(), slot.y(), slot.size(), f.t(), slot.spectator());
            }

            for (TabListPaint.ForeignRun run : p.foreignRuns()) {
               if (run.shadow() != null) {
                  g.text(mc.font, run.text(), run.x() + 1, run.y() + 1, 0xFF000000 | run.shadow(), false);
               }

               g.text(mc.font, run.text(), run.x(), run.y(), 0xFF000000 | run.colour(), false);
            }

            g.pose().popMatrix();
            TabListRules.Layout lay = prep.model().layout();
            lastShown = new TabListLayer.ShownState(
               true,
               lay.total(),
               lay.count(),
               lay.col(),
               lay.d().row(),
               lay.full(),
               prep.model().page(),
               lay.pages().size(),
               lay.selfPage(),
               p.width(),
               p.height(),
               f.t(),
               b,
               p.foreignRuns().size(),
               p.faces().size(),
               placedRows(lay)
            );
         }
      }
   }

   private static int placedRows(TabListRules.Layout lay) {
      int n = 0;

      for (List<List<TabListRules.Item>> pg : lay.pages()) {
         for (List<TabListRules.Item> column : pg) {
            for (TabListRules.Item item : column) {
               if (item.player() != null) {
                  n++;
               }
            }
         }
      }

      return n;
   }

   private static List<TabListRules.PlayerRow> collectPlayers(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         Collection<PlayerInfo> infos = mc.player.connection.getListedOnlinePlayers();
         UUID selfId = mc.player.getUUID();
         Scoreboard scoreboard = mc.level.getScoreboard();
         Objective objective = scoreboard.getDisplayObjective(DisplaySlot.LIST);
         boolean labels = ClientStatusLabels.enabled();
         List<TabListRules.PlayerRow> out = new ArrayList<>(infos.size());

         for (PlayerInfo info : infos) {
            UUID uuid = info.getProfile().id();
            Component display = info.getTabListDisplayName();
            String rawName = display != null
               ? StatusLabels.strip(display).getString()
               : PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(info.getProfile().name())).getString();
            if (rawName.isBlank()) {
               rawName = info.getProfile().name();
            }

            TabListStatusPayloads.Entry synced = labels ? ClientTabListStatuses.of(uuid) : TabListStatusPayloads.Entry.EMPTY;
            String score = null;
            if (objective != null && objective.getRenderType() != RenderType.HEARTS) {
               ReadOnlyScoreInfo infoScore = scoreboard.getPlayerScoreInfo(ScoreHolder.fromGameProfile(info.getProfile()), objective);
               if (infoScore != null) {
                  NumberFormat fmt = objective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT);
                  String formatted = infoScore.formatValue(fmt).getString();
                  if (!formatted.isBlank()) {
                     score = formatted;
                  }
               }
            }

            boolean self = uuid.equals(selfId);
            boolean party = ClientParties.isMember(uuid);
            boolean leader = party && ClientParties.isLeader(uuid);
            boolean spectator = info.getGameMode() == GameType.SPECTATOR;
            out.add(
               new TabListRules.PlayerRow(
                  uuid.toString(), uuid, rawName, synced.status(), synced.squad(), info.getLatency(), party, leader, self, spectator, score
               )
            );
         }

         return out;
      } else {
         return List.of();
      }
   }

   private static String resolveServerName(Minecraft mc) {
      ServerData data = mc.getCurrentServer();
      if (data != null && data.name != null && !data.name.isBlank()) {
         return data.name;
      } else {
         if (mc.getSingleplayerServer() != null) {
            String levelName = mc.getSingleplayerServer().getWorldData().getLevelName();
            if (levelName != null && !levelName.isBlank()) {
               return levelName;
            }
         }

         return Component.translatable("blockclover.tab.default_server").getString();
      }
   }

   static List<List<TabListPaint.StyledPart>> extractLines(@Nullable Component component) {
      if (component == null) {
         return List.of();
      } else {
         List<List<TabListPaint.StyledPart>> lines = new ArrayList<>();
         List<TabListPaint.StyledPart> current = new ArrayList<>();
         lines.add(current);
         component.visit((style, text) -> {
            TextColor tc = style.getColor();
            Integer rgb = tc != null ? tc.getValue() & 16777215 : null;
            int start = 0;

            for (int i = 0; i <= text.length(); i++) {
               if (i == text.length() || text.charAt(i) == '\n') {
                  String piece = text.substring(start, i);
                  if (!piece.isEmpty()) {
                     lines.get(lines.size() - 1).add(new TabListPaint.StyledPart(piece, rgb));
                  }

                  if (i < text.length()) {
                     lines.add(new ArrayList<>());
                  }

                  start = i + 1;
               }
            }

            return Optional.empty();
         }, Style.EMPTY);

         while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
         }

         return lines.stream().allMatch(List::isEmpty) ? List.of() : lines;
      }
   }

   static TabListRules.Words translatedWords() {
      return new TabListRules.Words(
         tr("blockclover.tablist.one", TabListRules.Words.DEFAULT.one()),
         tr("blockclover.tablist.many", TabListRules.Words.DEFAULT.many()),
         tr("blockclover.tablist.party", TabListRules.Words.DEFAULT.party()),
         ClientStatusLabels.enabled() ? tr("blockclover.tablist.none", TabListRules.Words.DEFAULT.none()) : tr("blockclover.tablist.players", "PLAYERS"),
         tr("blockclover.tablist.more", TabListRules.Words.DEFAULT.more()),
         tr("blockclover.tablist.page", TabListRules.Words.DEFAULT.page()),
         tr("blockclover.tablist.scroll", TabListRules.Words.DEFAULT.scroll()),
         tr("blockclover.tablist.shown", TabListRules.Words.DEFAULT.shown())
      );
   }

   static String tr(String key, String fallback) {
      return Language.getInstance().getOrDefault(key, fallback);
   }

   public record FaceStats(int slots, int scheduled, int uploaded, int pending, int placeholders) {
   }

   private record LayoutKey(
      List<TabListLayer.RowKey> rows,
      int cols,
      int rowsT,
      String server,
      List<List<TabListPaint.StyledPart>> header,
      List<List<TabListPaint.StyledPart>> footer,
      boolean inParty,
      int partyMax,
      TabListRules.Words words
   ) {
   }

   private record PaintKey(TabListLayer.LayoutKey layoutKey, int page) {
   }

   private record Prepared(
      CloverTexelFrame frame,
      TabListLayer.PaintKey key,
      TabListPaint.Model model,
      TabListRules.Words words,
      TabListOverlapRules.RectPx bounds,
      Map<String, PlayerPortraitKey> qaLooks
   ) {
   }

   public record QaEntry(TabListRules.PlayerRow row, @Nullable PlayerPortraitKey look) {
   }

   private record QaOverride(
      List<TabListLayer.QaEntry> entries,
      String server,
      List<List<TabListPaint.StyledPart>> header,
      List<List<TabListPaint.StyledPart>> footer,
      boolean inParty,
      int partyMax,
      boolean forceOpen
   ) {
   }

   private record RowKey(
      String id, String name, String status, String squad, int pingBars, boolean party, boolean leader, boolean self, boolean spectator, @Nullable String score
   ) {
   }

   public record ShownState(
      boolean open,
      int players,
      int columns,
      int colWidth,
      int rowHeight,
      boolean squadWords,
      int page,
      int pages,
      int selfPage,
      int panelW,
      int panelH,
      int texel,
      TabListOverlapRules.RectPx boundsPx,
      int foreignRuns,
      int drawn,
      int placed
   ) {
   }
}
