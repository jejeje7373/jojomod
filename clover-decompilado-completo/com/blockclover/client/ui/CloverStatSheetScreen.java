package com.blockclover.client.ui;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.loot.ClientLoot;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.party.PartyTab;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.client.relic.RelicView;
import com.blockclover.client.trade.ClientTrades;
import com.blockclover.client.trade.TradeTab;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.hud.FightingLevelLabel;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.GrimoireBagView;
import com.blockclover.client.ui.paint.GrimoireChoicePaint;
import com.blockclover.client.ui.paint.GrimoirePagesPaint;
import com.blockclover.client.ui.paint.MoveEffectLines;
import com.blockclover.client.ui.paint.PartyPage;
import com.blockclover.client.ui.paint.RelicPagePaint;
import com.blockclover.client.ui.paint.RoadEquipmentPage;
import com.blockclover.client.ui.paint.ScrollRail;
import com.blockclover.client.ui.paint.StatResetPaint;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.TradePage;
import com.blockclover.client.ui.relic.RelicChoiceScreens;
import com.blockclover.client.ui.relic.RelicPageRules;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.client.ui.roll.RaceStatusRollScreen;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.client.ui.tutorial.StatTutorialOverlay;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.PageLocks;
import com.blockclover.network.EquipTrinketPayload;
import com.blockclover.network.RerollActionPayload;
import com.blockclover.network.RerollAnswerPayload;
import com.blockclover.network.SelectGrimoirePayload;
import com.blockclover.network.TrainResultPayload;
import com.blockclover.network.TrainStatPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.net.RelicEquipPayload;
import com.blockclover.relic.net.RelicPickOfferPayload;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import com.blockclover.stats.TrainingRules;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class CloverStatSheetScreen extends Screen {
   private static final String K = "blockclover.screen.stats.";
   private static final CloverUiTexture SHEET = new CloverUiTexture("stat_sheet");
   private static final CloverUiTexture OUTFITS_TEX = new CloverUiTexture("stat_sheet_outfits");
   private static final CloverUiTexture TOP = new CloverUiTexture("stat_sheet_tooltip");
   private static final double NOTICE_OK_SECONDS = 2.5;
   private static final double NOTICE_REFUSED_SECONDS = 3.0;
   private static final double ANSWER_TIMEOUT_SECONDS = 3.0;
   private static final int MODEL_ROWS = 34;
   private static final double PORTRAIT_FILL = 0.84;
   private static final double PORTRAIT_YAW = 0.45;
   private static int nextRequest = 1;
   private final CloverTexelSurface sheet = new CloverTexelSurface(840, 472);
   private final CloverTexelSurface outfitsSurface = new CloverTexelSurface(StatSheetLayout.OUTFITS_OVERLAY_W, StatSheetLayout.OUTFITS_OVERLAY_H);
   private final CloverTexelSurface top = new CloverTexelSurface(840, 472);
   private final long opened = Util.getMillis();
   @Nullable
   private StatSheetLayout.Model paintedSheet;
   private double paintedOutfitsT = Double.NaN;
   private final List<StatSheetLayout.Alert> alerts = new ArrayList<>();
   private boolean paintedNewPages;
   private boolean paintedNewGear;
   private boolean paintedOutfitsHover;
   private boolean paintedOutfitsFresh;
   @Nullable
   private CloverGrimoires.Book displayedBook;
   private ItemStack bookIcon = ItemStack.EMPTY;
   private String drawnBook = "";
   @Nullable
   private StatSheetLayout.Model paintedTop;
   private List<StatSheetPaint.Row> paintedConditions = List.of();
   private List<StatSheetLayout.Region> regions = List.of();
   private List<StatSheetLayout.Region> baseRegions = List.of();
   private final StatResetDialog reset = new StatResetDialog();
   private final ManaPurchase purchase = new ManaPurchase(this);
   @Nullable
   private ManaPurchase.Panel paintedPurchase;
   @Nullable
   private StatResetPaint.Gate paintedGate;
   @Nullable
   private StatResetPaint.Panel paintedReset;
   private final int[] drawn = new int[3];
   private String tab = "status";
   private String gearSlot = "";
   private String gearPiece = "";
   private String gearView = "loadout";
   private String colBase = "";
   private int colFirst;
   private int ownFirst;
   private int dragGrab;
   private boolean revealGear = true;
   private boolean rehover;
   @Nullable
   private String dragRail;
   @Nullable
   private RoadEquipmentPage paintedEquipment;
   private final PartyTab party = new PartyTab();
   @Nullable
   private Object paintedParty;
   private final TradeTab trade = new TradeTab();
   @Nullable
   private Object paintedTrade;
   private RelicPageRules.Page relicPage = RelicPageRules.Page.START;
   @Nullable
   private RelicPagePaint.View paintedRelics;
   @Nullable
   private CloverStatSheetScreen.RelicSent relicSent;
   @Nullable
   private String paintedTradeFocus;
   private StatPoints pending = StatPoints.ZERO;
   private Stat focus = Stat.BODY;
   @Nullable
   private String hover;
   @Nullable
   private int[] pointer;
   private int request = -1;
   private double sentAt;
   private final Map<Stat, Integer> awaiting = new EnumMap<>(Stat.class);
   private final Map<Stat, TrainingRules.Result> answers = new EnumMap<>(Stat.class);
   @Nullable
   private String noticeText;
   private boolean noticeOk;
   private double noticeAt;
   private double noticeUntil;
   private EnumSet<Stat> glowStats = EnumSet.noneOf(Stat.class);
   private double glowAt = Double.NEGATIVE_INFINITY;
   private final StatTutorialOverlay tutorial = new StatTutorialOverlay();
   private boolean quietClose;
   private boolean quietOpen;
   private int bagSelected = -1;
   private int bagConfirm = -1;
   private String grimSection = "pages";
   @Nullable
   private GrimoireBagView paintedBag;
   @Nullable
   private String choice;
   @Nullable
   private String paintedChoice;
   @Nullable
   private StatSheetLayout.Grim grimCache;
   private int grimTick;
   @Nullable
   private CloverGrimoires.Book grimBook;
   private boolean grimSkillAvail;
   private int grimSkillPts;

   public String drawnBook() {
      return this.drawnBook;
   }

   @Nullable
   public String noticeText() {
      return this.noticeText;
   }

   public CloverStatSheetScreen() {
      super(Component.translatable("blockclover.screen.stats.title"));
   }

   public boolean isPauseScreen() {
      return false;
   }

   public StatTutorialOverlay.View tutorialView() {
      return new StatTutorialOverlay.View(this.tab, this.pending.sum(), this.regions, !this.awaiting.isEmpty(), this.pointer);
   }

   public StatTutorialOverlay tutorial() {
      return this.tutorial;
   }

   public void onClose() {
      this.reset.close();
      this.tutorial.closed();
      if (!this.quietClose) {
         StatSheetSounds.play("close");
      }

      super.onClose();
   }

   public void removed() {
      if (this.trade.shouldSendMenuClose()) {
         ClientTrades.menuClosed();
      }

      this.reset.close();
      super.removed();
   }

   public void added() {
      super.added();
      if (!this.quietOpen) {
         StatSheetSounds.play("open");
      }
   }

   @Nullable
   public Boolean saved() {
      return this.noticeText == null ? null : this.noticeOk;
   }

   public int[] drawn() {
      return (int[])this.drawn.clone();
   }

   public int texel(int x, int y) {
      int lx = x - StatSheetLayout.OUTFITS_OVERLAY_X;
      int ly = y - StatSheetLayout.OUTFITS_OVERLAY_Y;
      if (lx >= 0 && ly >= 0 && lx < this.outfitsSurface.w && ly < this.outfitsSurface.h) {
         int c = this.outfitsSurface.data[ly * this.outfitsSurface.w + lx];
         if (c >>> 24 != 0) {
            return c;
         }
      }

      for (StatSheetLayout.Alert a : this.alerts) {
         int c = AlertBadge.pixel(x - a.x(), y - a.y(), this.paintedOutfitsT);
         if (c != 0) {
            return c;
         }
      }

      return this.sheet.get(x, y);
   }

   public boolean outfitsFresh() {
      return this.paintedOutfitsFresh;
   }

   public int topInk() {
      int n = 0;

      for (int c : this.top.data) {
         if (c >>> 24 != 0) {
            n++;
         }
      }

      return n;
   }

   public StatPoints pending() {
      return this.pending;
   }

   public boolean waiting() {
      return !this.awaiting.isEmpty();
   }

   public static void receive(TrainResultPayload payload) {
      if (Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen screen) {
         screen.answer(payload);
      }
   }

   private boolean privateWorld() {
      IntegratedServer server = this.minecraft.getSingleplayerServer();
      return server != null && CloverRerolls.privateWorld(server);
   }

   private void finishChoice(@Nullable String book) {
      CloverGrimoires.Book current = CloverPlayerGrimoire.owned(this.minecraft.player);
      if (this.choice != null && book != null && current != null && !book.equals(current.id()) && this.privateWorld()) {
         ClientPacketDistributor.sendToServer(new RerollActionPayload(RerollRules.Action.CHOOSE_GRIMOIRE.ordinal(), -1, book), new CustomPacketPayload[0]);
         this.bagSelected = this.bagConfirm = -1;
      } else {
         StatSheetSounds.play("click");
      }

      this.choice = this.hover = null;
      this.refresh();
   }

   private GrimoireBagView bagView() {
      RerollState s = CloverRerolls.of(this.minecraft.player);
      if (this.bagSelected >= s.stored().size() || this.bagSelected >= 0 && s.stored().get(this.bagSelected).isEmpty()) {
         this.bagSelected = -1;
      }

      if (this.bagConfirm != this.bagSelected) {
         this.bagConfirm = -1;
      }

      boolean solo = this.privateWorld();
      return new GrimoireBagView(
         solo ? 0 : s.grimoire(),
         s.race(),
         s.status(),
         s.bag(),
         s.slots(),
         s.stored(),
         solo ? "" : s.pending(),
         this.bagSelected,
         this.bagConfirm,
         this.grimSection,
         ManaPurchase.balance(),
         solo
      );
   }

   public static void reroll(RerollAnswerPayload payload) {
      Minecraft mc = Minecraft.getInstance();
      RerollRules.Action action = RerollRules.Action.byId(payload.action());
      String reason = lang("blockclover.screen.stats.reroll." + payload.result());
      boolean ok = payload.result().equals("ok");
      boolean duplicate = action == RerollRules.Action.ROLL_GRIMOIRE && payload.result().equals("duplicate");
      if (!GrimoireRollScreen.answered(action, payload.result(), reason, payload.held())) {
         if (action == RerollRules.Action.BUY) {
            if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
               String text = sheet.purchase.answer(payload.result());
               if (text != null) {
                  sheet.hover = null;
                  sheet.notice(text, ok);
                  sheet.refresh();
               }
            }
         } else {
            if (!ok && (action == RerollRules.Action.ACCEPT || action == RerollRules.Action.STORE)) {
               GrimoireRollScreen.refused(reason);
            }

            boolean ceremony = duplicate
               ? GrimoireRollScreen.duplicate(payload.held())
               : ok && action == RerollRules.Action.ROLL_GRIMOIRE && GrimoireRollScreen.rolled();
            if (action == RerollRules.Action.ROLL_RACE || action == RerollRules.Action.ROLL_STATUS) {
               CloverStatSheetScreen sheetx = mc.gui.screen() instanceof CloverStatSheetScreen s ? s : null;
               if (!ok) {
                  RaceStatusRollScreen.asked("", "");
               } else if (RaceStatusRollScreen.rolled(
                  action == RerollRules.Action.ROLL_STATUS,
                  payload.race(),
                  payload.cls(),
                  sheetx == null ? null : sheetx.tab,
                  lang(
                     "blockclover.screen.stats.reroll.rolled." + (action == RerollRules.Action.ROLL_RACE ? "race" : "status"),
                     lang("blockclover.race." + payload.race()),
                     lang("blockclover.class." + payload.cls())
                  )
               )) {
                  if (sheetx != null) {
                     sheetx.quietClose = true;
                     sheetx.onClose();
                  }

                  return;
               }
            }

            if (mc.gui.screen() instanceof CloverStatSheetScreen screen && action != null) {
               if (action != RerollRules.Action.ROLL_GRIMOIRE || !ok && !duplicate && !payload.result().equals("pending")) {
                  String var16;
                  if (!ok) {
                     var16 = "refused";
                  } else {
                     switch (action) {
                        case BAG_EQUIP:
                        case CHOOSE_GRIMOIRE:
                           var16 = "equip";
                           break;
                        case BAG_DISCARD:
                           var16 = "drop";
                           break;
                        case ROLL_RACE:
                        case ROLL_STATUS:
                           var16 = "reroll";
                           break;
                        default:
                           var16 = "";
                     }
                  }

                  StatSheetSounds.play(var16);
                  if (!ok) {
                     var16 = reason;
                  } else {
                     switch (action) {
                        case BAG_EQUIP:
                        case CHOOSE_GRIMOIRE:
                           var16 = lang("blockclover.screen.stats.reroll.equipped");
                           break;
                        case BAG_DISCARD:
                           var16 = lang("blockclover.screen.stats.reroll.discarded");
                           break;
                        case ROLL_RACE:
                        case ROLL_STATUS:
                           var16 = lang(
                              "blockclover.screen.stats.reroll.rolled." + (action == RerollRules.Action.ROLL_RACE ? "race" : "status"),
                              lang("blockclover.race." + payload.race()),
                              lang("blockclover.class." + payload.cls())
                           );
                           break;
                        default:
                           var16 = reason;
                     }
                  }

                  String text = var16;
                  screen.notice(text, ok);
               } else {
                  if (!ceremony) {
                     StatSheetSounds.play("reroll");
                  }

                  screen.quietClose = true;
                  screen.onClose();
               }
            }
         }
      }
   }

   public static void back(String tab, String text) {
      CloverStatSheetScreen sheet = new CloverStatSheetScreen();
      if (tabs().contains(tab)) {
         sheet.tab = tab;
      }

      sheet.quietOpen = true;
      sheet.notice(text, true);
      Minecraft.getInstance().gui.setScreen(sheet);
   }

   private void notice(String text, boolean ok) {
      double now = this.heldTime();
      this.noticeText = text;
      this.noticeOk = ok;
      this.noticeAt = now;
      this.noticeUntil = now + (ok ? 2.5 : 3.0);
   }

   static boolean showStagesUnlock(Minecraft mc) {
      if (mc.gui.screen() != null) {
         if (mc.gui.screen() instanceof CloverStatSheetScreen sheet
            && !sheet.reset.open()
            && !sheet.purchase.open()
            && sheet.awaiting.isEmpty()
            && !(sheet.heldTime() < sheet.noticeUntil)) {
            sheet.notice(lang("blockclover.screen.stats.stages.notice"), true);
            return true;
         } else {
            return false;
         }
      } else {
         String key = mc.options.keyInventory.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
         QuestHud.postQuietNotice("stages_unlocked", lang("blockclover.screen.stats.stages.unlocked"), lang("blockclover.screen.stats.stages.open", key), 4.5);
         return true;
      }
   }

   public static boolean refused(String text) {
      if (Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen screen) {
         StatSheetSounds.play("refused");
         screen.notice(text, false);
         return true;
      } else {
         return false;
      }
   }

   public static boolean tradeNotice(String text, boolean ok) {
      if (Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen screen) {
         if (!"trade".equals(screen.tab)) {
            return false;
         } else {
            StatSheetSounds.play(ok ? "saved" : "refused");
            screen.notice(text, ok);
            return true;
         }
      } else {
         return false;
      }
   }

   public static void clearTradeNotice() {
      if (Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen screen && "trade".equals(screen.tab)) {
         screen.noticeText = null;
         screen.noticeUntil = 0.0;
      }
   }

   private boolean bagClick(String id) {
      if (id.equals("act.choose_grimoire")) {
         CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(this.minecraft.player);
         if (this.privateWorld() && owned != null) {
            this.choice = owned.id();
            this.hover = null;
            StatSheetSounds.play("click");
            this.refresh();
         }

         return true;
      } else {
         RerollRules.Action send = switch (id) {
            case "act.roll_grimoire" -> RerollRules.Action.ROLL_GRIMOIRE;
            case "act.roll_race" -> RerollRules.Action.ROLL_RACE;
            case "act.roll_status" -> RerollRules.Action.ROLL_STATUS;
            case "act.bag_equip" -> this.bagSelected >= 0 ? RerollRules.Action.BAG_EQUIP : null;
            case "act.bag_discard" -> this.bagSelected >= 0 && this.bagConfirm == this.bagSelected ? RerollRules.Action.BAG_DISCARD : null;
            default -> null;
         };
         if (send != null) {
            if (send == RerollRules.Action.ROLL_RACE || send == RerollRules.Action.ROLL_STATUS) {
               PlayerStats stats = CloverStats.stats(this.minecraft.player);
               RaceStatusRollScreen.asked(stats.race(), stats.cls());
            }

            ClientPacketDistributor.sendToServer(new RerollActionPayload(send.ordinal(), this.bagSelected), new CustomPacketPayload[0]);
            if (send == RerollRules.Action.BAG_DISCARD || send == RerollRules.Action.BAG_EQUIP) {
               this.bagSelected = -1;
            }
         } else if (id.equals("act.bag_discard") || id.equals("act.bag_equip")) {
            this.bagConfirm = this.bagSelected;
            StatSheetSounds.play(this.bagSelected >= 0 ? "click" : "refused");
         } else if (id.startsWith("bagslot.")) {
            int slot = Integer.parseInt(id.substring("bagslot.".length()));
            this.bagSelected = this.bagSelected == slot ? -1 : slot;
            StatSheetSounds.play("click");
         } else if (id.equals("store.open")) {
            StatSheetSounds.play("click");
            StoreLink.open(this);
         } else if (id.startsWith("store.")) {
            if (!this.purchase.open()) {
               this.purchase.show(id.equals("store.slot_bar") ? "slot" : id.substring("store.".length()));
               this.hover = null;
               this.refresh();
            }
         } else if (id.equals("act.to_inventory")) {
            this.setTab("inventory");
         } else if (id.equals("act.to_grimoire")) {
            this.grimSection = "bag";
            this.setTab("grimoire");
         } else if (!id.equals("act.grim_pages") && !id.equals("act.grim_bag")) {
            if (!id.equals("act.skill_tree")) {
               return false;
            }

            this.quietClose = true;
            SkillTreeScreen.openFromSheet();
         } else {
            String section = id.equals("act.grim_pages") ? "pages" : "bag";
            if (!section.equals(this.grimSection)) {
               StatSheetSounds.play("click");
            }

            this.grimSection = section;
         }

         return true;
      }
   }

   private double heldTime() {
      return Math.floor((Util.getMillis() - this.opened) / 1000.0 * 8.0) / 8.0;
   }

   @Nullable
   private StatSheetLayout.Model model() {
      LocalPlayer player = this.minecraft.player;
      if (player == null) {
         return null;
      } else {
         StatsTable table = CloverStats.table();
         PlayerStats stats = CloverStats.stats(player);
         StatRules.Derived d = CloverStats.derived(player);
         double now = this.heldTime();
         StatSheetLayout.Notice notice = this.noticeText != null && now < this.noticeUntil
            ? new StatSheetLayout.Notice(this.noticeText, this.noticeOk, now - this.noticeAt)
            : null;
         StatSheetLayout.Glow glow = now - this.glowAt < 0.75 ? new StatSheetLayout.Glow(EnumSet.copyOf(this.glowStats), now - this.glowAt) : null;
         CloverPlayerGrimoire bound = CloverPlayerGrimoire.of(player);
         if (!StatSheetLayout.rail(RelicSwitch.onHere(), stats.level()).contains(this.tab)) {
            this.tab = "status";
            this.hover = null;
         }

         if (this.paintedSheet != null && StageTabRules.unlocked(this.paintedSheet.level()) != StageTabRules.unlocked(stats.level()) && this.pointer != null) {
            this.hover = null;
            this.rehover = true;
         }

         CloverGrimoires.Book book = this.tab.equals("grimoire") ? CloverPlayerGrimoire.equipped(player) : CloverPlayerGrimoire.owned(player);
         if (book != this.displayedBook) {
            this.displayedBook = book;
            this.bookIcon = book == null ? ItemStack.EMPTY : CloverPlayerGrimoire.stack(book);
         }

         boolean skillAvail = SkillTreeBackend.isAvailable(player);
         int skillPts = skillAvail ? SkillTreeBackend.unspentPoints(player) : 0;
         double syncedMaxHealth = player.getData(CloverAttachments.FIGHTING_LEVEL) > 0 ? player.getMaxHealth() : 0.0;
         double displayMaxHealth = StatSheetLayout.displayMaxHealth(d.health(), syncedMaxHealth);
         return new StatSheetLayout.Model(
            this.tab,
            player.getPlainTextName(),
            stats.race(),
            stats.cls(),
            stats.grimoire(),
            book != null || !stats.grimoire().equals("none"),
            book == null ? "" : book.id(),
            bound.books().size(),
            stats.level(),
            stats.xp(),
            stats.gatesCleared(),
            stats.trained(),
            this.pending,
            StatSheetLayout.displayHealthFrac(player.getHealth(), displayMaxHealth),
            clamp(CloverMana.current(player) / d.mana()),
            CloverMana.of(player).exhausted(),
            CloverStats.antiMagic(player),
            this.hover,
            this.focus,
            this.hover != null ? this.pointer : null,
            !this.awaiting.isEmpty(),
            notice,
            glow,
            0.0,
            this.minecraft.options.keyInventory.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT),
            book != null && this.tab.equals("grimoire") ? this.grim(player, book, stats.level(), skillAvail, skillPts) : null,
            skillPts,
            syncedMaxHealth,
            ClientShop.isOutfitsFreshToday()
         );
      }
   }

   @Nullable
   private StatSheetLayout.Grim grim(LocalPlayer player, CloverGrimoires.Book book, int level, boolean skillAvail, int skillPts) {
      if (this.grimTick != player.tickCount || this.grimBook != book || this.grimSkillAvail != skillAvail || this.grimSkillPts != skillPts) {
         this.grimCache = this.buildGrim(player, book, level, skillAvail, skillPts);
         this.grimTick = player.tickCount;
         this.grimBook = book;
         this.grimSkillAvail = skillAvail;
         this.grimSkillPts = skillPts;
      }

      return this.grimCache;
   }

   @Nullable
   private StatSheetLayout.Grim buildGrim(LocalPlayer player, CloverGrimoires.Book book, int level, boolean skillAvail, int skillPts) {
      List<GrimoireUnlockRules.StepState> steps = ClientUnlocks.steps(player, book.id());
      if (steps.isEmpty()) {
         return !GrimoirePathRules.steps(book.id()).isEmpty()
            ? null
            : new StatSheetLayout.Grim(null, book.moves().stream().map(mv -> moveName(mv.id())).toList(), dodgeKey(book), skillAvail, skillPts);
      } else {
         List<String> keys = new ArrayList<>();

         for (KeyMapping key : this.minecraft.options.keyHotbarSlots) {
            keys.add(key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT));
         }

         String modeKey = ClientModes.SPIRIT_DIVE.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
         return new StatSheetLayout.Grim(
            GrimoirePagesPaint.pages(
               book.id(),
               book.mode(),
               steps,
               ClientUnlocks.locks(player).fresh(),
               keys,
               modeKey,
               id -> moveName(id).toUpperCase(Locale.ROOT),
               ClientUnlocks::line,
               st -> ClientUnlocks.needs(st, level),
               id -> MoveEffectLines.of(id, CloverStatSheetScreen::lang)
            ),
            List.of(),
            dodgeKey(book),
            skillAvail,
            skillPts
         );
      }
   }

   private static String dodgeKey(CloverGrimoires.Book book) {
      return ClientMarsDefense.hasDodge(book) ? ClientMarsDefense.DODGE.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT) : "";
   }

   private static String moveName(String id) {
      String mode = "blockclover.hud.mode." + id;
      return lang(Language.getInstance().has(mode) ? mode : "blockclover.hud.move." + id);
   }

   private static double clamp(double v) {
      return Double.isFinite(v) ? Math.max(0.0, Math.min(1.0, v)) : 0.0;
   }

   private static String lang(String key, Object... args) {
      return Component.translatable(key, args).getString();
   }

   private void refresh() {
      StatSheetLayout.Model m = this.model();
      if (m != null) {
         StatSheetLayout.Model sheetModel = m.sheetOnly();
         StatResetPaint.Gate gate = "status".equals(this.tab) ? this.resetGate() : null;
         StatResetPaint.Panel panel = gate == null ? null : this.reset.view(gate, this.minecraft.player.level().getGameTime());
         ManaPurchase.Panel purchasePanel = this.purchase.view();
         RoadEquipmentPage gear = this.currentEquipment();
         GrimoireBagView bag = this.bagView();
         if (!bag.solo() || m.bookCount() == 0) {
            this.choice = null;
         }

         boolean partyOpen = "party".equals(this.tab);
         PartyPage.State partyState = this.party.state(partyOpen, m.level(), m.notice() != null);
         boolean tradeOpen = "trade".equals(this.tab);
         TradePage.State tradeState = this.trade.state(tradeOpen, this.hover, m.notice() != null);
         Object tradeLook = tradeState.look(tradeOpen);
         RelicPagePaint.View relics = this.relicsView(m);
         PageLocks locks = ClientUnlocks.locks(this.minecraft.player);
         boolean newPages = locks.book().equals(m.boundBook()) && !locks.fresh().isEmpty();
         if ("equipment".equals(this.tab)) {
            ClientLoot.equipmentViewed();
         }

         boolean newGear = ClientLoot.unseenGear();
         if (!sheetModel.equals(this.paintedSheet)
            || !Objects.equals(relics, this.paintedRelics)
            || !partyState.look(partyOpen).equals(this.paintedParty)
            || newPages != this.paintedNewPages
            || newGear != this.paintedNewGear
            || !tradeLook.equals(this.paintedTrade)
            || !gear.equals(this.paintedEquipment)
            || !bag.equals(this.paintedBag)
            || !Objects.equals(gate, this.paintedGate)) {
            this.alerts.clear();
            this.baseRegions = StatSheetLayout.paintSheet(
               this.sheet,
               sheetModel,
               CloverStatSheetScreen::lang,
               CloverStats.table(),
               gear,
               bag,
               gate,
               partyState,
               tradeState,
               relics,
               new StatSheetLayout.Alerts(this.alerts, newPages, newGear)
            );
            this.paintedNewPages = newPages;
            this.paintedNewGear = newGear;
            this.paintedRelics = relics;
            StatSheetLayout.restoreOutfitsBackdrop(this.sheet);
            this.paintedParty = partyState.look(partyOpen);
            this.paintedTrade = tradeLook;
            this.paintedGate = gate;
            this.paintedEquipment = gear;
            this.paintedBag = bag;
            SHEET.upload(this.sheet);
            this.paintedSheet = sheetModel;
            this.paintedTop = null;
            if (tradeOpen && this.pointer != null) {
               String nowHover = StatSheetLayout.hit(this.baseRegions, this.pointer[0], this.pointer[1]);
               if (!Objects.equals(nowHover, this.hover)) {
                  this.rehover = true;
               }
            }
         }

         double shineT = Math.floor((Util.getMillis() - this.opened) * 0.024) / 24.0;
         boolean outfitsHover = "outfits".equals(this.hover);
         boolean outfitsFresh = m.outfitsFresh();
         if (shineT != this.paintedOutfitsT || outfitsHover != this.paintedOutfitsHover || outfitsFresh != this.paintedOutfitsFresh || OUTFITS_TEX.id() == null
            )
          {
            StatSheetLayout.paintOutfitsOverlay(this.outfitsSurface, outfitsHover, outfitsFresh, shineT, CloverStatSheetScreen::lang);
            OUTFITS_TEX.upload(this.outfitsSurface);
            this.paintedOutfitsT = shineT;
            this.paintedOutfitsHover = outfitsHover;
            this.paintedOutfitsFresh = outfitsFresh;
         }

         List<StatSheetPaint.Row> conditions = this.healthConditions();
         String tradeFocus = tradeOpen ? tradeState.view().focus() : null;
         if (!m.equals(this.paintedTop)
            || !conditions.equals(this.paintedConditions)
            || !Objects.equals(panel, this.paintedReset)
            || !Objects.equals(this.choice, this.paintedChoice)
            || !Objects.equals(purchasePanel, this.paintedPurchase)
            || !Objects.equals(tradeFocus, this.paintedTradeFocus)) {
            if (this.choice != null) {
               this.regions = GrimoireChoicePaint.paint(this.top, CloverStatSheetScreen::lang, this.choice, this.hover, m.boundBook(), bag.stored());
            } else if (purchasePanel != null) {
               this.regions = this.purchase.paint(this.top, purchasePanel, this.hover, false);
            } else if (panel == null) {
               this.regions = this.baseRegions;
               StatSheetLayout.paintTop(
                  this.top, m, CloverStatSheetScreen::lang, CloverStats.table(), this.regions, conditions, gear, bag, tradeState, this.trade.regions()
               );
            } else {
               this.regions = StatResetPaint.modal(this.top, panel, this.hover, StatSheetLayout.pal());
            }

            this.paintedChoice = this.choice;
            this.paintedPurchase = purchasePanel;
            this.paintedReset = panel;
            this.paintedTradeFocus = tradeFocus;
            TOP.upload(this.top);
            this.paintedTop = m;
            this.paintedConditions = conditions;
         }
      }
   }

   private List<StatSheetPaint.Row> healthConditions() {
      if ("bar.health".equals(this.hover) && this.minecraft.player != null) {
         List<CloverSekkeStatus.Venom> venom = CloverSekkeStatus.of(this.minecraft.player).venom();
         if (venom.isEmpty()) {
            return List.of();
         } else {
            long now = this.minecraft.player.level().getGameTime();
            ArrayList<StatSheetPaint.Row> rows = new ArrayList<>();

            for (CloverSekkeStatus.Venom source : venom) {
               if (source.until() > now) {
                  Entity caster = this.minecraft.player.level().getEntity(source.source());
                  String name = caster == null ? Component.translatable("blockclover.status.sekke.unknown_source").getString() : caster.getPlainTextName();
                  String text = Component.translatable(
                        "blockclover.status.sekke.source",
                        new Object[]{source.stacks(), NumberFormat.getNumberInstance().format((double)source.perSecond()), (source.until() - now + 19L) / 20L}
                     )
                     .getString();
                  rows.add(new StatSheetPaint.Row(Component.translatable("blockclover.status.sekke.venom_source", new Object[]{name}).getString(), text));
               }
            }

            return rows;
         }
      } else {
         return List.of();
      }
   }

   private CloverTexelFrame frame() {
      return CloverTexelFrame.menu(this.minecraft.getWindow());
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      if (this.minecraft.player == null) {
         this.onClose();
      } else {
         this.refresh();
         if (this.rehover) {
            this.rehover = false;
            if (this.pointer != null) {
               this.hover = StatSheetLayout.hit(this.regions, this.pointer[0], this.pointer[1]);
            } else if (this.hover != null && this.regions.stream().noneMatch(r -> r.id().equals(this.hover))) {
               this.hover = null;
            }
         }

         CloverTexelFrame f = this.frame();
         int ox = f.centreX(840);
         int oy = f.centreY(472);
         f.push(g.pose(), ox, oy);
         f.probe(g.pose(), this.drawn);
         SHEET.draw(g, 0, 0);
         OUTFITS_TEX.draw(g, StatSheetLayout.OUTFITS_OVERLAY_X, StatSheetLayout.OUTFITS_OVERLAY_Y);

         for (StatSheetLayout.Alert a : this.alerts) {
            AlertBadge.draw(g, a.x(), a.y(), this.paintedOutfitsT);
         }

         this.drawnBook = "";
         if (!this.bookIcon.isEmpty()) {
            this.drawnBook = this.displayedBook.id();
            g.nextStratum();
            g.item(this.minecraft.player, this.bookIcon, StatSheetLayout.grimoireIconX(), StatSheetLayout.grimoireIconY(), 0);
         }

         if ("party".equals(this.tab)) {
            this.party.faces(g);
         }

         g.pose().popMatrix();
         this.portrait(g, f, ox, oy);
         g.nextStratum();
         f.push(g.pose(), ox, oy);
         FightingLevelLabel.draw(g, this.minecraft.player, 75, 92);
         TOP.draw(g, 0, 0);
         if (this.choice == null && !this.reset.open() && !this.purchase.open()) {
            this.tutorial.draw(g, this.tutorialView());
         }

         g.pose().popMatrix();
      }
   }

   private void portrait(GuiGraphicsExtractor g, CloverTexelFrame f, int ox, int oy) {
      LocalPlayer player = this.minecraft.player;
      int t = f.t();
      int gs = f.guiScale();
      int[] box = StatSheetLayout.portraitBox();
      int k = Math.max(1, (int)Math.floor(box[3] * 0.84 / 34.0));
      float pxPerBlock = 16.0F * k * t;
      int x0 = Math.floorDiv(ox + box[0] * t, gs);
      int y0 = Math.floorDiv(oy + (box[1] - 14) * t, gs);
      int x1 = -Math.floorDiv(-(ox + (box[0] + box[2]) * t), gs);
      int y1 = -Math.floorDiv(-(oy + (box[1] + box[3]) * t), gs);
      float centreX = ox + (box[0] + box[2] / 2.0F) * t;
      float feetY = oy + StatSheetLayout.feetY() * t;
      float tx = (centreX - (x0 * gs + (x1 - x0) * gs / 2.0F)) / pxPerBlock;
      float ty = (feetY - (y0 * gs + (y1 - y0) * gs / 2.0F)) / pxPerBlock;
      EntityRenderer<? super LocalPlayer, ?> renderer = this.minecraft.getEntityRenderDispatcher().getRenderer(player);
      EntityRenderState state = CharacterRenderer.guiPreview(() -> renderer.createRenderState(player, 1.0F));
      state.shadowPieces.clear();
      state.outlineColor = 0;
      if (state instanceof LivingEntityRenderState living) {
         living.bodyRot = 180.0F - (float)Math.toDegrees(0.45);
         living.yRot = 0.0F;
         living.xRot = 0.0F;
         living.boundingBoxWidth = living.boundingBoxWidth / living.scale;
         living.boundingBoxHeight = living.boundingBoxHeight / living.scale;
         living.scale = 1.0F;
      }

      Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
      g.entity(state, pxPerBlock / gs, new Vector3f(tx, ty, 0.0F), rotation, new Quaternionf(), x0, y0, x1, y1);
   }

   public void setTab(String id) {
      if (tabs().contains(id)) {
         if (!this.tab.equals(id)) {
            StatSheetSounds.play("page");
            this.hover = null;
            if (!"trade".equals(id)) {
               this.trade.clearLeave();
            }
         }

         this.tab = id;
      }
   }

   public static void openEquipment(String pieceId) {
      RoadTrinkets.Piece piece = RoadTrinkets.PIECES.get(pieceId);
      if (piece != null) {
         CloverStatSheetScreen sheet = new CloverStatSheetScreen();
         sheet.gearSlot = piece.slot();
         sheet.gearPiece = pieceId;
         sheet.tab = "equipment";
         Minecraft.getInstance().gui.setScreen(sheet);
      }
   }

   public static void openCollection() {
      CloverStatSheetScreen sheet = new CloverStatSheetScreen();
      sheet.gearView = "collection";
      sheet.tab = "equipment";
      Minecraft.getInstance().gui.setScreen(sheet);
   }

   public static void openGrimoireQuiet() {
      CloverStatSheetScreen sheet = new CloverStatSheetScreen();
      sheet.tab = "grimoire";
      sheet.quietOpen = true;
      Minecraft.getInstance().gui.setScreen(sheet);
   }

   public static void openQuiet() {
      openQuiet(null);
   }

   public static void openQuiet(@Nullable String returnTab) {
      CloverStatSheetScreen sheet = new CloverStatSheetScreen();
      if (returnTab != null && tabs().contains(returnTab)) {
         sheet.tab = returnTab;
      }

      sheet.quietOpen = true;
      Minecraft.getInstance().gui.setScreen(sheet);
   }

   public String equipmentView() {
      return this.gearView;
   }

   @Nullable
   public String hovered() {
      return this.hover;
   }

   public String collectionBase() {
      return this.paintedEquipment == null ? "" : this.paintedEquipment.colChoice();
   }

   private void setGearView(String view) {
      if (!this.gearView.equals(view)) {
         StatSheetSounds.play("click");
      }

      this.gearView = view;
      this.revealGear = true;
   }

   private void collectionEquip() {
      RoadEquipmentPage page = this.currentEquipment();
      String base = page.colChoice();
      String target = page.equipTarget(base);
      LootRules.Base b = LootRules.findBase(LootRules.data(), base);
      if (!target.isEmpty() && b != null) {
         StatSheetSounds.play("equip");
         ClientPacketDistributor.sendToServer(new EquipTrinketPayload(b.slot(), target), new CustomPacketPayload[0]);
      } else {
         StatSheetSounds.play("refused");
         if (b != null && !LootRules.canWear(LootRules.data(), b, RoadTrinkets.wearer(this.minecraft.player))) {
            ClientPacketDistributor.sendToServer(new EquipTrinketPayload(b.slot(), base), new CustomPacketPayload[0]);
         }
      }
   }

   public String selectedEquipment() {
      return this.paintedEquipment == null ? "" : this.paintedEquipment.choice();
   }

   @Nullable
   public RoadEquipmentPage equipmentPage() {
      return this.tab.equals("equipment") ? this.paintedEquipment : null;
   }

   public List<StatSheetLayout.Region> paintedRegions() {
      return this.regions;
   }

   public String[] shown() {
      return this.paintedSheet == null ? new String[]{"", ""} : new String[]{this.paintedSheet.race(), this.paintedSheet.cls()};
   }

   public boolean shownAnti() {
      return this.paintedSheet != null && this.paintedSheet.anti();
   }

   public String grimDodgeKey() {
      return this.grimCache != null ? this.grimCache.dodgeKey() : "";
   }

   private RoadEquipmentPage currentEquipment() {
      RoadTrinkets.Collection collection = RoadTrinkets.of(this.minecraft.player);
      if (this.gearSlot.isEmpty() && this.tab.equals("equipment")) {
         this.gearSlot = RoadEquipmentPage.initialSlot(collection);
      }

      RoadEquipmentPage page = new RoadEquipmentPage(
         collection,
         this.gearSlot,
         this.gearPiece,
         RoadTrinkets.healthy(this.minecraft.player),
         RoadTrinkets.wearer(this.minecraft.player),
         this.gearView,
         this.colBase,
         this.loadoutHover(),
         this.colFirst,
         this.ownFirst
      );
      ScrollRail col = RoadEquipmentPage.colRail();
      ScrollRail own = page.ownRail();
      int c = this.revealGear ? col.reveal(this.colFirst, RoadEquipmentPage.colRow(page.colChoice())) : col.clamp(this.colFirst);
      int o = this.revealGear ? own.reveal(this.ownFirst, page.owned().indexOf(page.choice())) : own.clamp(this.ownFirst);
      if (this.tab.equals("equipment")) {
         this.revealGear = false;
      }

      if (c == this.colFirst && o == this.ownFirst) {
         return page;
      } else {
         this.colFirst = c;
         this.ownFirst = o;
         return page.withScroll(c, o);
      }
   }

   @Nullable
   private String railAt(@Nullable int[] at) {
      if (!this.tab.equals("equipment") || at == null) {
         return null;
      } else if (this.gearView.equals("collection")) {
         return "col";
      } else {
         String id = StatSheetLayout.hit(this.regions, at[0], at[1]);
         return id == null || !id.startsWith("gear.item.") && !id.equals("gear.rail.own") ? null : "own";
      }
   }

   private ScrollRail rail(String which, RoadEquipmentPage page) {
      return which.equals("col") ? RoadEquipmentPage.colRail() : page.ownRail();
   }

   private void scrollTo(String which, int first) {
      if (which.equals("col")) {
         this.colFirst = first;
      } else {
         this.ownFirst = first;
      }

      this.rehover = true;
   }

   private void followThumb(double mouseY) {
      if (this.dragRail != null) {
         CloverTexelFrame f = this.frame();
         this.scrollTo(this.dragRail, this.rail(this.dragRail, this.currentEquipment()).firstAt(f.mouseTexel(mouseY, f.centreY(472)), this.dragGrab));
      }
   }

   @Nullable
   private String loadoutHover() {
      return this.hover == null || !this.gearView.equals("loadout") || !this.hover.startsWith("gear.item.") && !this.hover.startsWith("gear.slot.")
         ? null
         : this.hover;
   }

   private void selectEquipmentSlot(String slot) {
      this.gearSlot = slot;
      this.gearPiece = "";
      this.revealGear = true;
      StatSheetSounds.play("click");
   }

   private void equipSelected(boolean clearSlot) {
      RoadEquipmentPage page = this.currentEquipment();
      String worn = page.wornBase(this.gearSlot);
      String selected = page.choice();
      if ((!clearSlot || worn != null) && (clearSlot || !selected.isEmpty())) {
         LootRules.Base base = clearSlot ? null : LootRules.findBase(LootRules.data(), selected);
         boolean fits = base == null || LootRules.canWear(LootRules.data(), base, RoadTrinkets.wearer(this.minecraft.player));
         StatSheetSounds.play(fits ? "equip" : "refused");
         this.gearPiece = selected;
         String desired = !clearSlot && !selected.equals(worn) ? page.instanceOf(selected) : "";
         ClientPacketDistributor.sendToServer(new EquipTrinketPayload(this.gearSlot, desired), new CustomPacketPayload[0]);
      } else {
         StatSheetSounds.play("refused");
      }
   }

   private boolean equipmentKey(int key) {
      RoadEquipmentPage page = this.currentEquipment();
      if (key == 67) {
         this.setGearView(this.gearView.equals("collection") ? "loadout" : "collection");
         return true;
      } else if (this.gearView.equals("collection")) {
         String at = page.colChoice();
         switch (key) {
            case 65:
            case 263:
               this.colBase = page.neighbour(at, -1, 0);
               break;
            case 68:
            case 262:
               this.colBase = page.neighbour(at, 1, 0);
               break;
            case 83:
            case 264:
               this.colBase = page.neighbour(at, 0, 1);
               break;
            case 87:
            case 265:
               this.colBase = page.neighbour(at, 0, -1);
               break;
            case 257:
            case 335:
               this.collectionEquip();
               return true;
            default:
               return false;
         }

         StatSheetSounds.play("click");
         this.hover = "gear.cell." + this.colBase;
         this.pointer = null;
         this.revealGear = true;
         return true;
      } else {
         switch (key) {
            case 65:
            case 68:
            case 262:
            case 263:
               int direction = key != 263 && key != 65 ? 1 : -1;
               int index = RoadTrinkets.SLOTS.indexOf(this.gearSlot);
               this.selectEquipmentSlot(RoadTrinkets.SLOTS.get(Math.floorMod(index + direction, RoadTrinkets.SLOTS.size())));
               break;
            case 83:
            case 87:
            case 264:
            case 265:
               List<String> owned = page.owned();
               if (!owned.isEmpty()) {
                  int direction = key != 265 && key != 87 ? 1 : -1;
                  this.gearPiece = owned.get(Math.floorMod(owned.indexOf(page.choice()) + direction, owned.size()));
               }

               StatSheetSounds.play(owned.isEmpty() ? "refused" : "click");
               break;
            case 257:
            case 335:
               this.equipSelected(false);
               break;
            case 259:
               this.equipSelected(true);
               break;
            default:
               return false;
         }

         this.hover = null;
         this.pointer = null;
         this.revealGear = true;
         return true;
      }
   }

   public String tab() {
      return this.tab;
   }

   private static List<String> tabs() {
      LocalPlayer player = Minecraft.getInstance().player;
      return StatSheetLayout.rail(RelicSwitch.onHere(), player == null ? 0 : CloverStats.stats(player).level());
   }

   @Nullable
   private RelicPagePaint.View relicsView(StatSheetLayout.Model m) {
      if (!RelicSwitch.onHere()) {
         return null;
      } else {
         RelicView view = RelicView.current(RelicClientState.castingSlotKey(), false).coarse("relics".equals(this.tab) ? 0.25 : 0.0);
         return new RelicPagePaint.View(
            this.relicPage, view, this.hover, m.boundBook().isEmpty() ? null : m.boundBook(), keyName(RelicKeys.TOME), keyName(RelicKeys.SCROLL)
         );
      }
   }

   private static String keyName(KeyMapping key) {
      return key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
   }

   private void relicClick(String id) {
      if (id.equals("relic.act")) {
         this.relicAct();
      } else if (id.equals("relic.pick")) {
         StatSheetSounds.play("click");
         List<RelicPickOfferPayload> offers = RelicClientState.offers();
         if (!offers.isEmpty()) {
            RelicChoiceScreens.openAt(offers.getFirst().dungeon());
         }
      } else {
         this.relicPage = RelicPageRules.click(this.relicPage, id);
         StatSheetSounds.play("click");
      }
   }

   private void relicAct() {
      RelicView view = RelicView.current(RelicClientState.castingSlotKey(), false);
      RelicPageRules.Gate gate = RelicPageRules.gate(this.relicPage, view);
      if (!gate.off() && gate.id() != null) {
         boolean tome = this.relicPage.section().equals("tomes");
         String picked = RelicPageRules.picked(this.relicPage, view);
         this.relicPage = tome ? this.relicPage.withTome(picked) : this.relicPage.withScroll(picked);
         Slot slot = tome ? Slot.TOME : Slot.SCROLL;
         ClientPacketDistributor.sendToServer(new RelicEquipPayload(slot.ordinal(), gate.id()), new CustomPacketPayload[0]);
         this.relicSent = new CloverStatSheetScreen.RelicSent(slot, gate.id(), lang("relic.blockclover." + picked), this.heldTime(), Util.getMillis());
         StatSheetSounds.play("click");
      } else {
         StatSheetSounds.play("refused");
         this.notice(lang(gate.refuse() != null ? gate.refuse() : "blockclover.screen.relics.refused.server"), false);
      }
   }

   private void relicAnswer() {
      CloverStatSheetScreen.RelicSent sent = this.relicSent;
      if (sent != null) {
         String now = sent.slot() == Slot.TOME ? RelicClientState.equippedTome() : RelicClientState.equippedScroll();
         if (sent.id().equals(now)) {
            this.relicSent = null;
            StatSheetSounds.play("equip");
            this.notice(
               lang(sent.id().isEmpty() ? "blockclover.screen.relics.unequipped_notice" : "blockclover.screen.relics.equipped_notice", sent.name()), true
            );
         } else {
            RelicClientState.Refusal refused = RelicClientState.lastRefusal("equip");
            if (refused != null && refused.receivedAtMs() >= sent.sentMs()) {
               this.relicSent = null;
               StatSheetSounds.play("refused");
               this.notice(lang(refused.langKey().isEmpty() ? "blockclover.screen.relics.refused.server" : refused.langKey()), false);
            } else {
               if (this.heldTime() - sent.at() > 3.0) {
                  this.relicSent = null;
               }
            }
         }
      }
   }

   private boolean relicKey(int key) {
      String name = switch (key) {
         case 32 -> " ";
         case 65 -> "a";
         case 68 -> "d";
         case 83 -> "s";
         case 87 -> "w";
         case 257, 335 -> "enter";
         case 262 -> "arrowright";
         case 263 -> "arrowleft";
         case 264 -> "arrowdown";
         case 265 -> "arrowup";
         default -> null;
      };
      if (name == null) {
         return false;
      } else {
         RelicPageRules.KeyResult r = RelicPageRules.key(this.relicPage, RelicView.current(RelicClientState.castingSlotKey(), false), name);
         if (!r.used()) {
            return false;
         } else {
            this.relicPage = r.page();
            if (r.act()) {
               this.relicAct();
            } else {
               StatSheetSounds.play("click");
            }

            return true;
         }
      }
   }

   public static void openRelics() {
      CloverStatSheetScreen sheet = new CloverStatSheetScreen();
      sheet.tab = "relics";
      Minecraft.getInstance().gui.setScreen(sheet);
   }

   private void cycleTab(int dir) {
      List<String> tabs = tabs();
      int i = Math.max(0, tabs.indexOf(this.tab));
      this.setTab(tabs.get((i + dir + tabs.size()) % tabs.size()));
   }

   private void addPoint(Stat stat, int n) {
      LocalPlayer player = this.minecraft.player;
      if (player != null && this.awaiting.isEmpty()) {
         StatPoints before = this.pending;
         StatsTable table = CloverStats.table();
         PlayerStats stats = CloverStats.stats(player);
         int cap = StatRules.capOf(table, StatRules.findRace(table, stats.race()), stat);

         for (int k = 0; k < Math.abs(n); k++) {
            if (n > 0) {
               if (stats.unspent(table) - this.pending.sum() <= 0 || stats.trained().get(stat) + this.pending.get(stat) >= cap) {
                  break;
               }

               this.pending = this.pending.with(stat, this.pending.get(stat) + 1);
            } else {
               if (this.pending.get(stat) <= 0) {
                  break;
               }

               this.pending = this.pending.with(stat, this.pending.get(stat) - 1);
            }
         }

         StatSheetSounds.play(this.pending.equals(before) ? "refused" : (n > 0 ? "add" : "remove"));
      } else {
         StatSheetSounds.play("refused");
      }
   }

   private void undo() {
      StatSheetSounds.play(this.pending.sum() > 0 ? "remove" : "refused");
      this.pending = StatPoints.ZERO;
   }

   private void confirm() {
      if (this.pending.sum() != 0 && this.awaiting.isEmpty()) {
         this.request = nextRequest++;
         this.sentAt = this.heldTime();
         this.answers.clear();

         for (Stat stat : Stat.values()) {
            int points = this.pending.get(stat);
            if (points > 0) {
               this.awaiting.put(stat, points);
               ClientPacketDistributor.sendToServer(new TrainStatPayload(stat.id(), points, this.request), new CustomPacketPayload[0]);
            }
         }
      } else {
         StatSheetSounds.play("refused");
      }
   }

   public void tick() {
      this.relicAnswer();
      if (this.purchase.timedOut()) {
         this.notice(lang("blockclover.screen.stats.reroll.check_balance"), false);
      }

      if (this.reset.open() && this.minecraft.player != null) {
         String refused = this.reset.update(this.minecraft.player, this.minecraft.isWindowActive(), this.resetGate());
         if (refused != null) {
            StatSheetSounds.play("refused");
            this.notice(refused, false);
         }
      }

      double now = this.heldTime();
      if (!this.awaiting.isEmpty() && !(now - this.sentAt < 3.0)) {
         for (Entry<Stat, TrainingRules.Result> e : this.answers.entrySet()) {
            if (e.getValue() == TrainingRules.Result.OK) {
               this.pending = this.pending.with(e.getKey(), 0);
            }
         }

         StatSheetSounds.play("refused");
         this.noticeText = lang("blockclover.screen.stats.train.timeout");
         this.noticeOk = false;
         this.noticeAt = now;
         this.noticeUntil = now + 3.0;
         this.request = -1;
         this.awaiting.clear();
         this.answers.clear();
      }
   }

   private void answer(TrainResultPayload payload) {
      Stat stat = Stat.byId(payload.stat());
      if (payload.request() == this.request && stat != null && this.awaiting.containsKey(stat) && !this.answers.containsKey(stat)) {
         this.answers.put(stat, payload.result());
         if (this.answers.size() >= this.awaiting.size()) {
            double now = this.heldTime();
            int saved = 0;
            EnumSet<Stat> ok = EnumSet.noneOf(Stat.class);
            TrainingRules.Result refused = null;
            boolean unknown = false;

            for (Entry<Stat, TrainingRules.Result> e : this.answers.entrySet()) {
               if (e.getValue() == TrainingRules.Result.OK) {
                  ok.add(e.getKey());
                  saved += this.awaiting.get(e.getKey());
               } else if (e.getValue() == null) {
                  unknown = true;
               } else if (refused == null) {
                  refused = e.getValue();
               }
            }

            if (refused == null && !unknown) {
               StatSheetSounds.play("saved");
               this.noticeText = saved == 1
                  ? lang("blockclover.screen.stats.train.saved.one", saved)
                  : lang("blockclover.screen.stats.train.saved.many", saved);
               this.noticeOk = true;
               this.noticeUntil = now + 2.5;
            } else {
               String reason = refused != null
                  ? lang("blockclover.command.stats.train." + refused.name().toLowerCase(Locale.ROOT))
                  : lang("blockclover.screen.stats.train.unknown_stat");
               this.noticeText = lang("blockclover.screen.stats.train.not_saved", reason);
               this.noticeOk = false;
               this.noticeUntil = now + 3.0;
               StatSheetSounds.play("refused");
            }

            this.noticeAt = now;
            if (!ok.isEmpty()) {
               this.glowStats = ok;
               this.glowAt = now;
            }

            this.awaiting.clear();
            this.answers.clear();
            this.pending = StatPoints.ZERO;
         }
      }
   }

   private StatResetPaint.Gate resetGate() {
      return StatResetDialog.gate(this.minecraft.player, this.pending.sum() != 0 || this.waiting());
   }

   private void click(@Nullable String id, boolean shift) {
      if (id != null) {
         if (id.startsWith("tab.")) {
            this.setTab(id.substring(4));
         } else if (id.startsWith("party.")) {
            this.party.click(id);
         } else if (id.startsWith("relic.") && this.tab.equals("relics")) {
            this.relicClick(id);
         } else if (id.equals("reset.open")) {
            if (this.resetGate().enabled()) {
               this.reset.show(this.minecraft.player);
               this.hover = null;
               this.refresh();
            } else {
               StatSheetSounds.play("refused");
            }
         } else {
            if (this.bagClick(id)) {
               return;
            }

            if (id.startsWith("gear.slot.")) {
               this.selectEquipmentSlot(id.substring("gear.slot.".length()));
            } else if (id.startsWith("gear.item.")) {
               this.gearPiece = id.substring("gear.item.".length());
               StatSheetSounds.play("click");
            } else if (id.equals("gear.apply") && this.tab.equals("equipment")) {
               this.equipSelected(false);
            } else if (id.startsWith("gear.view.")) {
               this.setGearView(id.substring("gear.view.".length()));
            } else if (id.startsWith("gear.cell.")) {
               this.colBase = id.substring("gear.cell.".length());
               StatSheetSounds.play("click");
            } else if (id.equals("gear.col.equip")) {
               this.collectionEquip();
            } else if (id.startsWith("plus.")) {
               this.focus = Stat.byId(id.substring(5));
               this.addPoint(this.focus, shift ? 5 : 1);
            } else if (id.startsWith("minus.")) {
               this.focus = Stat.byId(id.substring(6));
               this.addPoint(this.focus, shift ? -5 : -1);
            } else if (id.startsWith("stat.")) {
               this.focus = Stat.byId(id.substring(5));
               StatSheetSounds.play("click");
            } else if (id.equals("grimoire") && this.minecraft.player != null) {
               List<String> books = CloverPlayerGrimoire.of(this.minecraft.player).books();
               if (books.size() > 1) {
                  ClientPacketDistributor.sendToServer(new SelectGrimoirePayload(books.get(1)), new CustomPacketPayload[0]);
                  StatSheetSounds.play("click");
               }
            } else if (id.equals("confirm")) {
               this.confirm();
            } else if (id.equals("undo")) {
               this.undo();
            } else if (id.equals("edit")) {
               StatSheetSounds.play("click");
               CustomizeScreen.openEdit(this.tab);
            } else if (id.equals("outfits")) {
               this.openOutfits();
            } else if (id.equals("stage") || id.startsWith("stagenode.") || id.startsWith("gate.")) {
               this.setTab("stages");
            } else if (id.equals("race") || id.equals("class") || id.equals("trait")) {
               this.setTab("race");
            }
         }
      }
   }

   @Nullable
   private int[] texelAt(double mouseX, double mouseY) {
      CloverTexelFrame f = this.frame();
      int x = f.mouseTexel(mouseX, f.centreX(840));
      int y = f.mouseTexel(mouseY, f.centreY(472));
      return x >= 0 && y >= 0 && x < 840 && y < 472 ? new int[]{x, y} : null;
   }

   public void mouseMoved(double mouseX, double mouseY) {
      int[] at = this.texelAt(mouseX, mouseY);
      this.pointer = at;
      this.hover = at != null ? StatSheetLayout.hit(this.regions, at[0], at[1]) : null;
      if (this.reset.open() && !"reset.confirm".equals(this.hover)) {
         this.reset.release(StatResetDialog.Hold.POINTER);
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return false;
      } else {
         int[] at = this.texelAt(event.x(), event.y());
         if (this.choice != null) {
            String id = at == null ? null : StatSheetLayout.hit(this.regions, at[0], at[1]);
            if ("choice.back".equals(id)) {
               this.finishChoice(null);
            } else if (!doubleClick && id != null && id.startsWith("choose.")) {
               this.finishChoice(id.substring(7));
            }

            return true;
         } else if (this.purchase.open()) {
            if (!doubleClick && at != null) {
               this.purchase.click(StatSheetLayout.hit(this.regions, at[0], at[1]));
            }

            this.hover = null;
            this.refresh();
            return true;
         } else if (this.reset.open()) {
            String id = at == null ? null : StatSheetLayout.hit(this.regions, at[0], at[1]);
            if ("reset.confirm".equals(id)) {
               this.reset.press(StatResetDialog.Hold.POINTER, this.resetGate());
            } else {
               this.reset.cancel();
            }

            return true;
         } else if (this.tutorial.click(at)) {
            return true;
         } else if (at != null && this.tab.equals("party") && this.party.grab(at[0], at[1])) {
            this.rehover = true;
            return true;
         } else {
            if (at != null && this.tab.equals("trade")) {
               this.refresh();
               if (this.trade.mouseClick(at[0], at[1], this::onClose)) {
                  this.rehover = true;
                  return true;
               }
            }

            String id = at != null ? StatSheetLayout.hit(this.regions, at[0], at[1]) : null;
            if (id != null && id.startsWith("gear.rail.")) {
               this.dragRail = id.substring(10);
               ScrollRail rail = this.rail(this.dragRail, this.currentEquipment());
               int[] t = rail.thumb(this.dragRail.equals("col") ? this.colFirst : this.ownFirst);
               int py = at[1] - rail.y();
               this.dragGrab = t != null && py >= t[0] && py < t[0] + t[1] ? py - t[0] : (t != null ? t[1] / 2 : 0);
               this.followThumb(event.y());
               return true;
            } else {
               this.click(id, event.hasShiftDown());
               return true;
            }
         }
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.choice == null && !this.reset.open() && !this.purchase.open()) {
         CloverTexelFrame f = this.frame();
         if (this.party.drag(f.mouseTexel(event.y(), f.centreY(472)))) {
            this.rehover = true;
            return true;
         } else if (this.trade.drag(f.mouseTexel(event.y(), f.centreY(472)))) {
            this.rehover = true;
            return true;
         } else if (this.dragRail == null) {
            return super.mouseDragged(event, dx, dy);
         } else {
            this.followThumb(event.y());
            return true;
         }
      } else {
         this.mouseMoved(event.x(), event.y());
         return true;
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.reset.open()) {
         if (event.button() == 0) {
            this.reset.release(StatResetDialog.Hold.POINTER);
         }

         return true;
      } else {
         this.dragRail = null;
         this.party.letGo();
         this.trade.letGo();
         return super.mouseReleased(event);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
      if (this.choice == null && !this.reset.open() && !this.purchase.open()) {
         int[] at = this.texelAt(mouseX, mouseY);
         if (this.tab.equals("party") && at != null && scrollY != 0.0 && this.party.wheel(at[0], at[1], -((int)Math.signum(scrollY)))) {
            this.rehover = true;
            return true;
         } else if (this.tab.equals("trade") && at != null && scrollY != 0.0 && this.trade.wheel(at[0], at[1], -((int)Math.signum(scrollY)))) {
            this.rehover = true;
            return true;
         } else {
            String which = this.railAt(at);
            if (which != null && scrollY != 0.0) {
               ScrollRail rail = this.rail(which, this.currentEquipment());
               this.scrollTo(which, rail.clamp((which.equals("col") ? this.colFirst : this.ownFirst) - (int)Math.signum(scrollY)));
               return true;
            } else {
               return false;
            }
         }
      } else {
         return true;
      }
   }

   private void keyFocus() {
      this.hover = "plus." + this.focus.id();
      this.pointer = null;
   }

   public boolean keyReleased(KeyEvent event) {
      if (!this.reset.open()) {
         return super.keyReleased(event);
      } else {
         if (event.key() == 257 || event.key() == 335) {
            this.reset.release(StatResetDialog.Hold.KEY);
         }

         return true;
      }
   }

   public boolean charTyped(CharacterEvent event) {
      if (!this.reset.open() && this.tab.equals("party") && this.party.typed(event)) {
         return true;
      } else {
         return !this.reset.open() && this.tab.equals("trade") && this.trade.typed(event) ? true : super.charTyped(event);
      }
   }

   public PartyTab party() {
      return this.party;
   }

   public TradeTab trade() {
      return this.trade;
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.choice != null) {
         int key = event.key();
         String current = GrimoireChoicePaint.focus(this.choice, this.hover);
         int dx = key == 263 ? -1 : (key == 262 ? 1 : 0);
         int dy = key == 265 ? -1 : (key == 264 ? 1 : 0);
         if (dx != 0 || dy != 0) {
            this.choice = GrimoireChoicePaint.move(current, dx, dy);
            this.hover = null;
            this.refresh();
         } else if (!CloverPressGate.repeating(event)) {
            if (event.isEscape() || this.minecraft.options.keyInventory.matches(event)) {
               this.finishChoice(null);
            } else if (key == 257 || key == 335) {
               this.finishChoice(current);
            }
         }

         return true;
      } else if (this.purchase.open()) {
         if (!CloverPressGate.repeating(event)) {
            this.purchase.key(event.isEscape() || this.minecraft.options.keyInventory.matches(event), event.key() == 257 || event.key() == 335);
            this.hover = null;
            this.refresh();
         }

         return true;
      } else if (this.reset.open()) {
         if (CloverPressGate.repeating(event)) {
            return true;
         } else {
            if (!event.isEscape() && !this.minecraft.options.keyInventory.matches(event)) {
               if (event.key() == 257 || event.key() == 335) {
                  this.reset.press(StatResetDialog.Hold.KEY, this.resetGate());
               }
            } else {
               this.reset.cancel();
            }

            return true;
         }
      } else if (this.tab.equals("party") && this.party.key(event)) {
         this.rehover = true;
         return true;
      } else {
         boolean invKey = this.minecraft.options.keyInventory.matches(event);
         boolean menuKey = event.isEscape() || invKey && (!this.tab.equals("trade") || !this.trade.typing());
         if (this.tab.equals("trade")) {
            this.refresh();
            if (this.trade.swallowRecentTyping(event)) {
               return true;
            }

            if (this.trade.leaveOpen()) {
               this.hover = null;
               this.pointer = null;
               this.trade.key(event, menuKey, this::onClose);
               this.rehover = true;
               return true;
            }
         }

         if (menuKey && this.trade.openTrade()) {
            boolean repeat = CloverPressGate.repeating(event);
            if (!invKey || CloverPressGate.pressed(this.minecraft.options.keyInventory, event) || repeat) {
               this.hover = null;
               this.pointer = null;
               this.trade.interceptMenuClose(event.isEscape(), this.tab.equals("trade"), repeat, () -> this.setTab("trade"));
               this.rehover = true;
            }

            return true;
         } else if (this.tab.equals("trade") && this.trade.key(event, menuKey, this::onClose)) {
            if (!this.trade.typing()) {
               this.hover = null;
               this.pointer = null;
            }

            this.rehover = true;
            return true;
         } else if (invKey) {
            if (CloverPressGate.pressed(this.minecraft.options.keyInventory, event)) {
               this.onClose();
            }

            return true;
         } else if (event.isEscape()) {
            if (this.tab.equals("trade") && this.trade.recentEsc(event)) {
               return true;
            } else {
               this.onClose();
               return true;
            }
         } else {
            int key = event.key();
            boolean shift = event.hasShiftDown();
            boolean status = this.tab.equals("status");
            Stat[] ids = Stat.values();
            if (key == 258) {
               this.cycleTab(shift ? -1 : 1);
            } else if (key >= 49 && key < 49 + tabs().size()) {
               this.setTab(tabs().get(key - 49));
            } else {
               if (this.tab.equals("equipment") && this.equipmentKey(key)) {
                  return true;
               }

               if (this.tab.equals("relics") && this.relicKey(key)) {
                  return true;
               }

               if (!status || key != 265 && key != 87) {
                  if (!status || key != 264 && key != 83) {
                     if (!status || key != 262 && key != 68 && key != 61 && key != 334) {
                        if (!status || key != 263 && key != 65 && key != 45 && key != 333) {
                           if (key == 79
                              && !CloverPressGate.repeating(event)
                              && !event.hasControlDown()
                              && !event.hasAltDown()
                              && !this.trade.openTrade()
                              && !this.trade.typing()
                              && !this.trade.leaveOpen()
                              && (!this.tab.equals("party") || !this.party.ui().focused())
                              && this.awaiting.isEmpty()) {
                              this.openOutfits();
                           } else if (key != 257 && key != 335) {
                              if (key != 259) {
                                 return false;
                              }

                              this.undo();
                           } else {
                              this.confirm();
                           }
                        } else {
                           this.addPoint(this.focus, shift ? -5 : -1);
                           this.keyFocus();
                        }
                     } else {
                        this.addPoint(this.focus, shift ? 5 : 1);
                        this.keyFocus();
                     }
                  } else {
                     this.focus = ids[(this.focus.ordinal() + 1) % 3];
                     StatSheetSounds.play("click");
                     this.keyFocus();
                  }
               } else {
                  this.focus = ids[(this.focus.ordinal() + 2) % 3];
                  StatSheetSounds.play("click");
                  this.keyFocus();
               }
            }

            return true;
         }
      }
   }

   private void openOutfits() {
      if (this.awaiting.isEmpty() && !this.trade.openTrade()) {
         StatSheetSounds.play("click");
         CustomizeScreen.openOutfits(this.tab);
      } else {
         StatSheetSounds.play("refused");
      }
   }

   private record RelicSent(Slot slot, String id, String name, double at, long sentMs) {
   }
}
