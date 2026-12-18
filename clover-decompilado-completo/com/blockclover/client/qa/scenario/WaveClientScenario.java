package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.render.CloverPipelineHealth;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.stats.ClientStatReset;
import com.blockclover.client.stats.ClientStatusLabels;
import com.blockclover.client.stats.ClientTabListStatuses;
import com.blockclover.client.stats.SocialNameplates;
import com.blockclover.client.trade.ClientTrades;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.HudVitalsModel;
import com.blockclover.client.ui.hud.TabListLayer;
import com.blockclover.client.ui.skilltree.SkillTreeNotices;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.combat.Combat;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.network.ResetResultPayload;
import com.blockclover.network.SetAppearancePayload;
import com.blockclover.network.TabListStatusPayloads;
import com.blockclover.party.PartyPayloads;
import com.blockclover.quest.QuestView;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.stats.StatusLabels;
import com.blockclover.trade.TradePayloads;
import com.blockclover.worldevent.EventDispatch;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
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
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderNameTagEvent.DoRender;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class WaveClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Gson GSON = new Gson();
   private final String role = System.getProperty("blockclover.qa.role", "A");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final List<String> capturesDone = new ArrayList<>();
   private final Set<Integer> watchedPeerIds = new LinkedHashSet<>();
   private final Map<Integer, String> observedHeadLabels = new TreeMap<>();
   private final Set<Integer> ghostNameTagsRendered = new LinkedHashSet<>();
   private int done;
   private int pumpTicks;
   private String written = "";
   private boolean sized;
   private boolean stayDead;
   private String wantScreen = "none";
   private long disconnectAtMs;
   private int checkGhostId = -1;
   private long checkGhostKey;
   private float checkGhostScale = 1.0F;
   private int lastStatResetReq;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 4800L;
   }

   @Override
   public String description() {
      return "Combined December 10 wave (Wave 2) multiplayer QA client " + this.role;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 300.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action("register_observers", ANY, 0.0F, (mc, audit) -> {
         Files.createDirectories(this.dir.resolve("screenshots"));
         this.registerHeadObserver();
         Files.writeString(this.dir.resolve("loading" + this.role), "ok");
      });
      s.waitFor("serve_wave_audit", ANY, 0.0F, 4500.0F, this::pump);
      s.action("restore_camera", ANY, 0.0F, (mc, audit) -> CloverTaskCamera.setQaAllowFirstPerson(false));
      s.done(ANY, 0.2F);
   }

   private void registerHeadObserver() {
      try {
         Field field = ClientStatusLabels.class.getDeclaredField("HEAD_LABEL");
         field.setAccessible(true);
         ContextKey<Component> labelKey = (ContextKey<Component>)field.get(null);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, DoRender.class, event -> {
            if (event.getEntityRenderState() instanceof AvatarRenderState avatar) {
               if (ClientFightGroups.hasGhost(avatar.id)) {
                  if (!event.isCanceled()) {
                     this.ghostNameTagsRendered.add(avatar.id);
                  }
               } else if (event.getContent() == avatar.nameTag) {
                  Component label = (Component)avatar.getRenderData(labelKey);
                  if (label != null) {
                     String hex = firstGlyphCodeHex(label.getVisualOrderText());
                     if (!hex.isEmpty()) {
                        this.observedHeadLabels.put(avatar.id, hex);
                     }
                  }
               }
            }
         });
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException("Could not hook ClientStatusLabels.HEAD_LABEL", var3);
      }
   }

   private boolean pump(Minecraft mc) {
      try {
         this.pumpTicks++;
         boolean connected = mc.player != null && mc.level != null && !mc.hasSingleplayerServer();
         if (connected) {
            if (!this.sized) {
               GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
               mc.options.guiScale().set(2);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               this.sized = true;
            }

            if (this.disconnectAtMs > 0L && Util.getMillis() >= this.disconnectAtMs) {
               this.disconnectAtMs = 0L;
               this.wantScreen = "none";
               mc.disconnectFromWorld(Component.empty());
               connected = false;
            } else if (mc.player.isDeadOrDying()) {
               if (!this.stayDead) {
                  mc.player.respawn();
               }
            } else if (!"none".equals(this.wantScreen)) {
               if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
                  if (!this.wantScreen.equals(sheet.tab())) {
                     sheet.setTab(this.wantScreen);
                  }
               } else if (mc.gui.screen() != null) {
                  mc.gui.setScreen(null);
               } else {
                  try {
                     ClientAudit.Script.tapKey(mc, 69);
                  } catch (ReflectiveOperationException var7) {
                     throw new IllegalStateException(var7);
                  }
               }
            } else if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }
         }

         Path commands = this.dir.resolve("cmd_" + this.role + ".txt");
         List<String> lines = Files.exists(commands) ? Files.readAllLines(commands) : List.of();

         while (this.done < lines.size()) {
            String line = lines.get(this.done++).trim();
            if (!line.isEmpty()) {
               this.run(mc, line);
            }
         }

         if (this.pumpTicks % 2 == 0 || !connected) {
            String json = GSON.toJson(this.buildView(mc, connected));
            if (!json.equals(this.written)) {
               Path temp = this.dir.resolve("view_" + this.role + ".tmp");
               Files.writeString(temp, json);
               Files.move(temp, this.dir.resolve("view_" + this.role + ".json"), StandardCopyOption.REPLACE_EXISTING);
               this.written = json;
            }
         }

         return Files.exists(this.dir.resolve("done"));
      } catch (AccessDeniedException var8) {
         return false;
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }
   }

   private void run(Minecraft mc, String rawLine) {
      String[] c = rawLine.split(" ");
      String var4 = c[0];
      switch (var4) {
         case "connect":
            this.wantScreen = "none";
            this.disconnectAtMs = 0L;
            ClientTrades.dismiss();
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Wave QA", host, Type.OTHER), false, null);
            break;
         case "disconnect":
            this.wantScreen = "none";
            this.disconnectAtMs = 0L;
            if (mc.level != null) {
               mc.disconnectFromWorld(Component.empty());
            }
            break;
         case "stay_dead":
            this.stayDead = Boolean.parseBoolean(c[1]);
            break;
         case "camera":
            mc.options.setCameraType(CameraType.valueOf(c[1]));
            break;
         case "open_screen":
            this.wantScreen = c[1];
            break;
         case "party":
            ClientParties.send(PartyPayloads.Action.valueOf(c[1]), UUID.fromString(c[2]));
            break;
         case "trade_req":
            ClientTrades.request(TradePayloads.Action.valueOf(c[1]), "-".equals(c[2]) ? null : UUID.fromString(c[2]));
            break;
         case "trade_act":
            ClientTrades.act(TradePayloads.Action.valueOf(c[1]), "-".equals(c[2]) ? "" : c[2], Long.parseLong(c[3]));
            break;
         case "trade_dismiss":
            ClientTrades.dismiss();
            break;
         case "trade_accept_and_disconnect":
            ClientTrades.act(TradePayloads.Action.ACCEPT, "", 0L);
            this.disconnectAtMs = Util.getMillis() + 60L;
            break;
         case "shop_req":
            ClientShop.request();
            break;
         case "shop_buy":
            ClientShop.buy(c[1], Integer.parseInt(c[2]));
            break;
         case "equip_outfit":
            ClientPacketDistributor.sendToServer(SetAppearancePayload.of("outfit", c[1]), new CustomPacketPayload[0]);
            break;
         case "set_appearance":
            ClientPacketDistributor.sendToServer(SetAppearancePayload.of(c[1], c[2]), new CustomPacketPayload[0]);
            break;
         case "clear_skill_notices":
            SkillTreeNotices.clear();
            break;
         case "chat":
            if (mc.player != null) {
               String msg = rawLine.length() > 5 ? rawLine.substring(5) : "";
               mc.player.connection.sendChat(msg);
            }
            break;
         case "cmd":
            if (mc.player != null) {
               String cmd = rawLine.length() > 4 ? rawLine.substring(4) : "";
               mc.player.connection.sendCommand(cmd);
            }
            break;
         case "stat_reset":
            this.lastStatResetReq = ClientStatReset.request();
            break;
         case "skill_confirm":
            Set<String> nodes = new LinkedHashSet<>();
            if (c.length > 1 && !"-".equals(c[1]) && !c[1].isEmpty()) {
               nodes.addAll(Arrays.asList(c[1].split(",")));
            }

            ClientSkills.request(nodes, ClientSkills.revision());
            break;
         case "watch_peers":
            this.watchedPeerIds.clear();
            if (c.length > 1 && !"-".equals(c[1])) {
               for (String s : c[1].split(",")) {
                  if (!s.isEmpty()) {
                     this.watchedPeerIds.add(Integer.parseInt(s));
                  }
               }
            }
            break;
         case "check_ghost_look":
            this.checkGhostId = Integer.parseInt(c[1]);
            this.checkGhostKey = Long.parseLong(c[2]);
            this.checkGhostScale = Float.parseFloat(c[3]);
            break;
         case "clear_head_obs":
            this.observedHeadLabels.clear();
            this.ghostNameTagsRendered.clear();
            break;
         case "capture":
            String name = c[1];
            Screenshot.grab(this.dir.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> {
               if (!this.capturesDone.contains(name)) {
                  this.capturesDone.add(name);
               }
            }));
            break;
         default:
            throw new IllegalArgumentException("Unknown WaveClientScenario command: " + rawLine);
      }
   }

   private Map<String, Object> buildView(Minecraft mc, boolean connected) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("done", this.done);
      out.put("connected", connected);
      out.put("shaderPackInUse", CharacterOutline.shaderPackInUse());
      CloverPipelineHealth.Report pipeReport = CloverPipelineHealth.lastReport();
      out.put("pipelineChecked", pipeReport != null);
      out.put("pipelineHealthy", pipeReport != null && pipeReport.allHealthy());
      out.put("pipelineBarPath", pipeReport != null ? pipeReport.barPath() : "");
      out.put("captures", List.copyOf(this.capturesDone));
      if (connected && mc.player != null && mc.level != null) {
         out.put("dimension", mc.level.dimension().identifier().toString());
         out.put("alive", mc.player.isAlive());
         out.put("maxHealth", mc.player.getMaxHealth());
         out.put("partyMembers", ClientParties.named().stream().map(m -> m.name() + ":" + m.online()).toList());
         out.put("partyLeader", String.valueOf(ClientParties.leader() == null ? new UUID(0L, 0L) : ClientParties.leader()));
         out.put("partyIn", ClientParties.invites().stream().filter(i -> i.incoming()).map(i -> i.name()).toList());
         out.put("partyOut", ClientParties.invites().stream().filter(i -> !i.incoming()).map(i -> i.name()).toList());
         List<Integer> trackedIds = new ArrayList<>();
         Map<String, String> trackedKits = new TreeMap<>();
         List<Integer> trackedChests = new ArrayList<>();
         Map<String, String> statusByUuid = new TreeMap<>();

         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity) {
               trackedIds.add(entity.getId());
               String kit = Combat.kitOf(entity);
               if (kit != null && !kit.isEmpty()) {
                  trackedKits.put(Integer.toString(entity.getId()), kit);
               }
            }

            if (entity instanceof RewardChestEntity) {
               trackedChests.add(entity.getId());
            }

            if (entity instanceof Player p) {
               statusByUuid.put(p.getUUID().toString(), StatusLabels.id(p));
            }
         }

         trackedIds.sort(Integer::compareTo);
         trackedChests.sort(Integer::compareTo);
         out.put("trackedEntityIds", trackedIds);
         out.put("trackedKits", trackedKits);
         out.put("trackedRewardChests", trackedChests);
         out.put("statusLabels", statusByUuid);
         List<Integer> activeGhosts = new ArrayList<>();

         for (Integer id : this.watchedPeerIds) {
            if (ClientFightGroups.hasGhost(id)) {
               activeGhosts.add(id);
            }
         }

         out.put("ghostIds", activeGhosts);
         out.put("ghostLookMatch", this.checkGhostId >= 0 && ClientFightGroups.matchesGhostLook(this.checkGhostId, this.checkGhostKey, this.checkGhostScale));
         out.put("hasArena", ClientFightGroups.hasArena());
         out.put("drewGhostAndBarrier", ClientFightGroups.drewGhostAndBarrier());
         out.put("ghostNameTagsRendered", List.copyOf(this.ghostNameTagsRendered));
         out.put("fightingLevel", mc.player.getData(CloverAttachments.FIGHTING_LEVEL));
         HudVitalsModel painted = CloverHudLayers.paintedVitals();
         out.put("fightingTagText", painted != null && painted.fightingTag() != null ? painted.fightingTag().text() : "");
         CloverHudLayers.Rect vRect = CloverHudLayers.vitalsRect();
         out.put("vitalsBottom", vRect.y() + vRect.h());
         out.put("partyFramesBottom", PartyFrames.bottom());
         out.put("partyFramesCount", PartyFrames.visibleCount());
         out.put("partyFramesHasRect", PartyFrames.rect() != null);
         out.put("partyFramesHiddenByTab", PartyFrames.hiddenByTabList());
         out.put("openStatSheetTab", mc.gui.screen() instanceof CloverStatSheetScreen sheet ? sheet.tab() : "");
         out.put("shownEnemyBarIds", EnemyBars.shown().stream().map(EnemyBars.Shown::entity).sorted().toList());
         out.put("shownPlayerPlateIds", SocialNameplates.shownPlates().stream().map(SocialNameplates.ShownPlate::entityId).sorted().toList());
         TradePayloads.TradeView trade = ClientTrades.trade();
         out.put("tradeActive", trade != null);
         out.put("tradeVersion", trade != null ? trade.version() : 0);
         out.put("tradeCooldown", ClientTrades.cooldownTicks());
         out.put("tradeConfirm", trade != null && trade.confirm());
         TradePayloads.NoticePayload outcome = ClientTrades.outcome();
         out.put("tradeOutcomeKind", outcome != null ? outcome.kind() : "");
         out.put("tradeOutcomeReason", outcome != null ? outcome.reason() : "");
         TradePayloads.NoticePayload notice = ClientTrades.notice();
         out.put("tradeNoticeKey", notice != null ? notice.key() : "");
         out.put("tradeNoticeReason", notice != null ? notice.reason() : "");
         out.put("shopStateVersion", ClientShop.stateVersion());
         out.put("shopAnswerVersion", ClientShop.answerVersion());
         ShopPayloads.State shopState = ClientShop.state();
         out.put("shopWallet", shopState != null ? shopState.wallet().premium() : -1L);
         out.put("shopOwnedCount", shopState != null ? shopState.wallet().owned().size() : 0);
         if (shopState != null && !shopState.offers().isEmpty()) {
            out.put("shopFirstOfferId", shopState.offers().getFirst().id());
            out.put("shopFirstOfferPrice", shopState.offers().getFirst().price());
         } else {
            out.put("shopFirstOfferId", "");
            out.put("shopFirstOfferPrice", 0);
         }

         ShopPayloads.Answer shopAnswer = ClientShop.answer();
         out.put("shopLastAnswer", shopAnswer != null ? shopAnswer.id() + ":" + shopAnswer.result().name() : "");
         Map<String, Map<String, Object>> appearances = new TreeMap<>();
         Map<String, String> tabLabelGlyphHex = new TreeMap<>();
         Map<String, String> tabListStatuses = new TreeMap<>();
         if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
               UUID u = info.getProfile().id();
               CloverAppearance eff = ClientAppearances.effective(u);
               PlayerSquad sq = ClientAppearances.squad(u);
               Map<String, Object> row = new LinkedHashMap<>();
               row.put("outfit", eff.get("outfit"));
               row.put("squadRobe", eff.get("squadRobe"));
               row.put("raceMark", eff.get("raceMark"));
               String hatColor = eff.get("hatColor");
               if (hatColor != null) {
                  row.put("hatColor", hatColor);
               }

               String hornColor = eff.get("hornColor");
               if (hornColor != null) {
                  row.put("hornColor", hornColor);
               }

               row.put("squad", sq.squad());
               row.put("showRobe", sq.showRobe());
               appearances.put(u.toString(), row);
               Component tabDrawn = mc.gui.hud.getTabList().getNameForDisplay(info);
               tabLabelGlyphHex.put(info.getProfile().name(), firstGlyphCodeHex(tabDrawn.getVisualOrderText()));
               TabListStatusPayloads.Entry tabStatus = ClientTabListStatuses.of(u);
               tabListStatuses.put(info.getProfile().name(), tabStatus.status() + ":" + tabStatus.squad());
            }
         }

         out.put("appearances", appearances);
         out.put("tabGlyphs", tabLabelGlyphHex);
         out.put("tabListStatuses", tabListStatuses);
         out.put("tabListEnabled", TabListLayer.enabled());
         Map<String, String> headByStr = new TreeMap<>();
         this.observedHeadLabels.forEach((k, v) -> headByStr.put(Integer.toString(k), v));
         out.put("headGlyphs", headByStr);
         out.put("waveChatGlyphs", readWaveChatGlyphs(mc));
         EventDispatch dispatch = FieldDispatchHud.current();
         out.put("eventKind", dispatch.kind());
         out.put("eventPhase", dispatch.phase());
         out.put("eventMember", dispatch.member());
         out.put("eventWave", dispatch.wave());
         out.put("eventRallyPinShown", FieldDispatchHud.rallyPinShown());
         out.put("eventBearing", FieldDispatchHud.lastBearing());
         QuestView questView = QuestClientModel.view();
         out.put("storyDay", questView != null ? questView.day() : -1);
         out.put("storyPeriod", questView != null ? questView.periodId() : "");
         out.put("storyStarted", questView != null && questView.started());
         out.put("skillEnabled", ClientSkills.enabled());
         out.put("skillRevision", ClientSkills.revision());
         out.put("skillBook", ClientSkills.equippedBook());
         out.put("skillNodes", ClientSkills.own().nodes().stream().sorted().toList());
         out.put("skillPointsTotal", ClientSkills.pointsTotal());
         out.put("skillPointsUnspent", ClientSkills.pointsUnspent());
         out.put("skillInCombat", ClientSkills.inCombat());
         out.put("skillRefusal", ClientSkills.lastRefusal() == null ? "" : ClientSkills.lastRefusal());
         long refundNotices = SkillTreeNotices.history().stream().filter(n -> n.kind() == SkillTreeNotices.Kind.SKILL_REFUNDED).count();
         out.put("skillRefundNoticeCount", (int)refundNotices);
         out.put("statResetLastReq", this.lastStatResetReq);
         ResetResultPayload lastReset = ClientStatReset.last();
         out.put("statResetAnswerReq", lastReset != null ? lastReset.request() : 0);
         out.put("statResetResult", lastReset != null && lastReset.result() != null ? lastReset.result().name() : "");
         out.put("statResetUnspent", lastReset != null ? lastReset.unspent() : -1);
         return out;
      } else {
         return out;
      }
   }

   private static String firstGlyphCodeHex(FormattedCharSequence text) {
      String[] found = new String[]{""};
      text.accept((index, style, code) -> {
         if (found[0].isEmpty() && StatusLabels.FONT.equals(style.getFont())) {
            found[0] = Integer.toHexString(code);
         }

         return true;
      });
      return found[0];
   }

   private static List<String> readWaveChatGlyphs(Minecraft mc) {
      List<String> out = new ArrayList<>();

      try {
         Field field = ChatComponent.class.getDeclaredField("allMessages");
         field.setAccessible(true);

         for (GuiMessage m : (List)field.get(mc.gui.hud.getChat())) {
            String raw = m.content().getString();
            if (raw.contains("WAVE_LABEL_CHAT")) {
               String glyph = "";

               for (FormattedCharSequence line : m.splitLines(mc.font, 700)) {
                  glyph = firstGlyphCodeHex(line);
                  if (!glyph.isEmpty()) {
                     break;
                  }
               }

               out.add(raw + "|" + glyph);
            }
         }
      } catch (ReflectiveOperationException var10) {
      }

      return out;
   }
}
