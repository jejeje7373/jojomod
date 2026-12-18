package com.blockclover.client.ui.customize;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.Customization;
import com.blockclover.appearance.OutfitHeadwear;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.ManaEssenceIcon;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.raceroll.RaceRollPaint;
import com.blockclover.client.ui.sound.CreationSoundRules;
import com.blockclover.economy.OutfitShop;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.economy.WalletState;
import com.blockclover.squad.PlayerSquad;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

public final class CustomizeView {
   private static final CustomizeView.HairFrames HAIR_FRAMES = CustomizeView.HairFrames.load();
   static final String K = "blockclover.screen.customize.";
   static final String SHOP_K = "blockclover.shop.";
   static final String PREMIUM_K = "blockclover.economy.premium";
   private static final Customization.Tab SHOP_TAB = new Customization.Tab("outfits", List.of());
   private static final String WARDROBE = "wardrobe";
   private static final int WARDROBE_PAGE_SIZE = 4;
   private static final int SHOP_HEAD = 17;
   private static final int SHOP_INFO = 74;
   private static final int SHOP_ACT = 38;
   private static final int SHOP_HIST = 26;
   private static final int SHOP_GAP = 6;
   private static final CloverUiThemes.Tones EPIC_RARITY = new CloverUiThemes.Tones(3810400, 6964648, 10846944, 14469370);
   private static final CloverUiThemes.Tones MYTHICAL_RARITY = new CloverUiThemes.Tones(1133132, 2395016, 6546902, 13303796);
   private static final CloverUiThemes.Tones ROYAL_RARITY = new CloverUiThemes.Tones(6821162, 11676227, 15975510, 16773036);
   private static final int DROP = 15;
   private static final int NAME = 20;
   private static final int GAP = 8;
   private static final int RULE = 16;
   private static final int SW_GAP = 3;
   private static final int SW_MAX = 30;
   private static final int STRIP_H = 22;
   private static final int STRIP_GAP = 6;
   private static final int ARROW_W = 20;
   private static final int ARROW_H = 16;
   private static final int REACH = 54;
   private static final double FLIP_S = 0.24;
   private static final double YAW0 = 0.45;
   private static final double FACE_YAW = 0.3;
   static final double TURN = Math.PI / 4;
   private static final Set<String> RAISED_NUB_HAIRS = Set.of("asta", "kaiser", "leopold", "magna", "rades", "rill", "nebra", "mars");
   private static final Map<String, CustomizeView.Cells> CELLS;
   private final Customization baseConfig = Customization.get();
   private Customization config = this.baseConfig;
   private final OutfitShop catalog = OutfitShop.get();
   private final StatSheetPaint.Pal P = StatSheetLayout.pal();
   private final StatSheetLayout.Lang lang;
   private final BiFunction<String, String, List<String>> ramps;
   public final String mode;
   private final List<String> fields;
   private double t;
   private String tab = "";
   private String focus = "";
   @Nullable
   private String keyFocus;
   @Nullable
   private String hover;
   @Nullable
   private StatSheetLayout.Region focusedRegion;
   private CloverAppearance look;
   private final CloverAppearance saved;
   @Nullable
   private String wait;
   private final Map<String, Integer> pageAt = new HashMap<>();
   double yaw = 0.45;
   double yawTo = 0.45;
   double zoom;
   @Nullable
   private String flipField;
   private int flipFrom;
   private int flipDir;
   private double flipT;
   private int dots;
   private boolean dirty = true;
   private PlayerSquad squad = PlayerSquad.NONE;
   private String race = "";
   private String raceBaseMark = "none";
   private String racePreviewKind = "hat";
   private String racePreviewShape = "sash";
   private boolean racePreviewActive;
   private boolean shopSynced;
   private List<OutfitShop.Item> shopOffers = List.of();
   private WalletState wallet = WalletState.EMPTY;
   private long shopSecondsLeft;
   private String shopView = "shop";
   @Nullable
   private String shopSel;
   private boolean hidePreviewPiece;
   private String shopStep = "view";
   private int shopCursor;
   private double shopShown = -1.0;
   private int W;
   private int H;
   private int texel;
   private int[] left = new int[0];
   private int[] right = new int[0];
   private int cx;
   private int rodY;
   private int[] model = new int[0];
   private int[] content = new int[0];
   private int footerY;
   private int swatchHeight;
   private int blockGap;
   private final int[] k = new int[2];
   private CloverTexelSurface base = new CloverTexelSurface(1, 1);
   private CloverTexelSurface sheet = this.base;
   @Nullable
   CustomizeView.OutfitsTab outfitsTab;
   private long outfitsFrame = -1L;
   private List<StatSheetLayout.Region> regions = new ArrayList<>();
   private List<StatSheetLayout.Region> disabledRegions = new ArrayList<>();
   private List<CustomizeView.Layer> layers = new ArrayList<>();
   private List<CustomizeView.Block> grids = new ArrayList<>();
   private Consumer<CreationSoundRules.Cue> soundSink = cue -> {};

   public CustomizeView(String mode, CloverAppearance saved, StatSheetLayout.Lang lang, BiFunction<String, String, List<String>> ramps) {
      this.mode = mode;
      this.saved = saved;
      this.look = saved;
      this.lang = lang;
      this.ramps = ramps;
      this.fields = this.config.modes().get(mode);
      this.setTab(this.tabs().getFirst().id());
   }

   public void setSoundSink(Consumer<CreationSoundRules.Cue> sink) {
      this.soundSink = Objects.requireNonNull(sink);
   }

   private void emit(@Nullable CreationSoundRules.Cue cue) {
      if (cue != null) {
         this.soundSink.accept(cue);
      }
   }

   public CloverAppearance look() {
      return this.look;
   }

   public void setRaceContext(@Nullable String raceId, @Nullable String baseMark) {
      String r = raceId == null ? "" : raceId;
      String m = baseMark != null && !baseMark.isEmpty() ? baseMark : "none";
      if (!r.equals(this.race) || !m.equals(this.raceBaseMark)) {
         this.race = r;
         this.raceBaseMark = m;
         RaceLookRules.MarkShape sh = RaceLookRules.parseShape(m);
         this.racePreviewKind = "devil".equals(this.race) ? "horns" : "hat";
         this.racePreviewShape = "horns".equals(this.racePreviewKind)
            ? (sh != null && "horns".equals(sh.kind()) ? sh.shape() : "ram")
            : (sh != null && "hat".equals(sh.kind()) ? sh.shape() : "sash");
         this.racePreviewActive = !this.edit() || "witch".equals(this.race) || "devil".equals(this.race);
         this.dirty = true;
      }
   }

   public String wornRaceMark() {
      return RaceLookRules.recolorMark(this.raceBaseMark, this.look.hatColor(), this.look.hornColor());
   }

   public String liveRaceMark() {
      if ("race".equals(this.tab) && this.racePreviewActive) {
         List<CustomizeView.RacePreviewEntry> entries = this.racePreviewEntries();

         for (CustomizeView.RacePreviewEntry e : entries) {
            if (e.id().equals(this.racePreviewShape)) {
               return e.mark();
            }
         }

         return entries.isEmpty() ? this.wornRaceMark() : entries.getFirst().mark();
      } else {
         return this.wornRaceMark();
      }
   }

   public boolean hasExplicitLiveMark() {
      return "race".equals(this.tab) && this.racePreviewActive;
   }

   @Nullable
   private RaceLookRules.MarkShape ownRaceShape() {
      if (!this.edit()) {
         return null;
      } else {
         RaceLookRules.MarkShape base = RaceLookRules.parseShape(this.raceBaseMark);
         if ("witch".equals(this.race) && base != null && "hat".equals(base.kind())) {
            return base;
         } else {
            return "devil".equals(this.race) && base != null && "horns".equals(base.kind()) ? base : null;
         }
      }
   }

   @Nullable
   private String raceTryOnNote() {
      if ("race".equals(this.tab) && this.racePreviewActive) {
         RaceLookRules.MarkShape own = this.ownRaceShape();
         if (own != null && own.kind().equals(this.racePreviewKind)) {
            return own.shape().equals(this.racePreviewShape) ? null : this.tr("race_preview_shape");
         } else {
            return this.tr("horns".equals(this.racePreviewKind) ? "race_preview_horns" : "race_preview_hat");
         }
      } else {
         return null;
      }
   }

   private boolean focusRacePreviewFor(String fieldId) {
      RaceLookRules.MarkShape base = RaceLookRules.parseShape(this.raceBaseMark);
      if ("hatColor".equals(fieldId)) {
         this.racePreviewKind = "hat";
         this.racePreviewActive = true;
         if (!"sash".equals(this.racePreviewShape) && !"felt".equals(this.racePreviewShape)) {
            this.racePreviewShape = base != null && "hat".equals(base.kind()) ? base.shape() : "sash";
         }

         return true;
      } else if (!"hornColor".equals(fieldId)) {
         return false;
      } else {
         this.racePreviewKind = "horns";
         this.racePreviewActive = true;
         if (!"nub".equals(this.racePreviewShape) && !"ram".equals(this.racePreviewShape) && !"tall".equals(this.racePreviewShape)) {
            this.racePreviewShape = base != null && "horns".equals(base.kind()) ? base.shape() : "ram";
         }

         return true;
      }
   }

   public CloverAppearance liveLook() {
      String id = this.inShop() && "shop".equals(this.shopView) ? this.shopSel : null;
      OutfitShop.Item item = id == null ? null : this.shopItem(id);
      if (item != null && !item.id().equals(this.look.outfit())) {
         return OutfitHeadwear.wear(this.look, item.id(), !this.hidePreviewPiece);
      } else if (!"race".equals(this.tab)) {
         return this.look;
      } else {
         CloverAppearance preview = this.look.with("headpiece", "none");
         return this.hasExplicitLiveMark() ? preview.with("raceMark", this.liveRaceMark()) : preview;
      }
   }

   private boolean hasHeadwear() {
      return !"race".equals(this.tab) && this.wait == null && OutfitHeadwear.forOutfit(this.liveLook().outfit()) != null;
   }

   private void toggleHeadwear() {
      if (this.hasHeadwear()) {
         if (this.liveLook().outfit().equals(this.look.outfit())) {
            this.setLook(OutfitHeadwear.wear(this.look, this.look.outfit(), "none".equals(this.look.headpiece())));
         } else {
            this.hidePreviewPiece = !this.hidePreviewPiece;
         }

         this.dirty = true;
         this.emit(CreationSoundRules.Cue.PICK);
      }
   }

   public CloverAppearance saved() {
      return this.saved;
   }

   public String tab() {
      return this.tab;
   }

   public boolean inShop() {
      return this.edit() && "outfits".equals(this.tab);
   }

   public String shopView() {
      return this.shopView;
   }

   public String shopStep() {
      return this.shopStep;
   }

   public boolean shopBuyReady() {
      return "ask".equals(this.shopStep) && this.shopShown >= 0.7 && this.hasFocusableButton("shop.yes");
   }

   boolean canOpenStore(String id) {
      return this.inShop() && !this.busy() && ("shop.web".equals(id) || "shop.store".equals(id) && this.hasFocusableButton(id));
   }

   @Nullable
   public String shopSelected() {
      return this.shopSel;
   }

   @Nullable
   public String waitState() {
      return this.wait;
   }

   public void setWait(@Nullable String now) {
      this.wait = now;
      this.dirty = true;
   }

   public boolean waiting() {
      return "waiting".equals(this.wait);
   }

   public boolean shopWaiting() {
      return "waiting".equals(this.shopStep);
   }

   public boolean busy() {
      return this.waiting() || this.shopWaiting();
   }

   private boolean edit() {
      return this.mode.equals("edit");
   }

   public boolean canConfirm() {
      return !this.busy() && (!this.edit() || CustomizeScreenRules.changed(this.config, this.look, this.saved));
   }

   public List<CloverAppearanceRules.Choice> picks() {
      return CustomizeScreenRules.picksOf(this.mode, this.fields, this.saved, this.look);
   }

   private List<Customization.Tab> tabs() {
      List<Customization.Tab> out = CustomizeScreenRules.tabsOf(this.config, this.fields);
      if (this.edit() && !this.catalog.items().isEmpty()) {
         List<Customization.Tab> withShop = new ArrayList<>(out);
         withShop.add(SHOP_TAB);
         return List.copyOf(withShop);
      } else {
         return out;
      }
   }

   private Customization.Tab tabNow() {
      return this.tabs().stream().filter(x -> x.id().equals(this.tab)).findFirst().orElse(this.tabs().getFirst());
   }

   private List<List<String>> rows(Customization.Tab of) {
      List<List<String>> rs = CustomizeScreenRules.rowsOf(of, this.fields);
      return "race".equals(of.id()) && "devil".equals(this.race) && rs.size() == 2 ? List.of(rs.get(1), rs.get(0)) : rs;
   }

   private List<String> options(String field) {
      return this.config.fields().get(field).options();
   }

   private boolean style(String field) {
      return this.config.fields().get(field).style();
   }

   private int perOf(String field) {
      if ("wardrobe".equals(field)) {
         return 4;
      } else {
         return "shop".equals(field)
            ? Math.max(1, this.shopOffers.size())
            : CELLS.get(this.config.tabs().stream().filter(x -> x.rows().stream().anyMatch(r -> r.contains(field))).findFirst().orElseThrow().id()).per();
      }
   }

   private int pagesOf(String field) {
      int n = "wardrobe".equals(field) ? this.ownedItems().size() : ("shop".equals(field) ? this.shopOffers.size() : this.options(field).size());
      return CustomizeScreenRules.pageCount(n, this.perOf(field));
   }

   private int pageNow(String field) {
      return Math.min(this.pageAt.getOrDefault(field, 0), this.pagesOf(field) - 1);
   }

   private String tr(String key, Object... args) {
      return this.lang.tr("blockclover.screen.customize." + key, args);
   }

   private String st(String key, Object... args) {
      return this.lang.tr("blockclover.shop." + key, args);
   }

   private String currencyName() {
      return this.lang.tr("blockclover.economy.premium");
   }

   private String shopItemName(String id) {
      String key = "blockclover.shop.item." + id;
      String label = this.lang.tr(key);
      return label.equals(key) ? id : label;
   }

   private static String up(String s) {
      return s.toUpperCase(Locale.ROOT);
   }

   private boolean owns(String id) {
      return this.wallet.owns(id);
   }

   private boolean isOwnedShopOption(String field, String option) {
      if (!this.edit()) {
         return false;
      } else {
         Customization.Field baseField = this.baseConfig.fields().get(field);
         return baseField != null && !baseField.options().contains(option) && this.owns(option);
      }
   }

   private List<String> offerIds() {
      return this.shopOffers.stream().map(OutfitShop.Item::id).toList();
   }

   @Nullable
   private OutfitShop.Item shopItem(String id) {
      for (OutfitShop.Item item : this.shopOffers) {
         if (item.id().equals(id)) {
            return item;
         }
      }

      OutfitShop.Item known = this.catalog.item(id);
      if (known != null) {
         return known;
      } else {
         for (CloverAppearanceRules.Choice choice : this.catalog.wearable(List.of(id))) {
            AppearanceCatalog.Field field = AppearanceCatalog.get().field(choice.field());
            if (field != null && field.hasOption(choice.option())) {
               return new OutfitShop.Item(id, choice.field(), "common", 0);
            }
         }

         return null;
      }
   }

   private List<OutfitShop.Item> ownedItems() {
      List<OutfitShop.Item> out = new ArrayList<>();
      Set<String> seen = new HashSet<>();

      for (OutfitShop.Item item : this.catalog.items()) {
         if (this.owns(item.id())) {
            out.add(item);
            seen.add(item.id());
         }
      }

      for (String id : this.wallet.owned()) {
         if (seen.add(id)) {
            OutfitShop.Item retired = this.shopItem(id);
            if (retired != null) {
               out.add(retired);
            }
         }
      }

      return out;
   }

   private void ownConfig() {
      this.config = this.edit() ? CustomizeScreenRules.withOwned(this.baseConfig, this.catalog, this.wallet.owned()) : this.baseConfig;
   }

   public void setShopState(@Nullable ShopPayloads.State state, long secondsLeft) {
      if (state != null) {
         List<String> oldIds = this.offerIds();
         List<String> newIds = state.offers().stream().map(OutfitShop.Item::id).toList();
         boolean offersChanged = this.shopSynced && !oldIds.isEmpty() && !oldIds.equals(newIds);
         boolean purchaseChanged = this.wallet.premium() != state.wallet().premium()
            || !this.shopOffers.equals(state.offers())
            || this.shopSel != null && this.owns(this.shopSel) != state.wallet().owns(this.shopSel);
         boolean changed = !this.shopSynced
            || !this.shopOffers.equals(state.offers())
            || !this.wallet.equals(state.wallet())
            || this.shopSecondsLeft != Math.max(0L, secondsLeft);
         this.shopSynced = true;
         this.shopOffers = List.copyOf(state.offers());
         this.wallet = state.wallet();
         this.shopSecondsLeft = Math.max(0L, secondsLeft);
         this.ownConfig();
         if (offersChanged && !this.shopWaiting() && !CustomizeScreenRules.shelfMoved(this.shopStep)) {
            this.shopSel = null;
            this.shopCursor = 0;
            this.shopStep = this.inShop() && "shop".equals(this.shopView) ? "rolled" : "view";
            this.shopShown = -1.0;
            if (this.keyFocus != null && this.keyFocus.startsWith("shop.") && !this.keyFocus.equals("shop.web")) {
               this.setKeyFocus("shopgrid");
            }

            changed = true;
         } else if (this.shopSel != null && !newIds.contains(this.shopSel) && !this.shopWaiting() && !CustomizeScreenRules.shelfMoved(this.shopStep)) {
            this.shopSel = null;
            this.shopCursor = 0;
            this.shopStep = "view";
            this.shopShown = -1.0;
            changed = true;
         } else if (this.shopSel != null && purchaseChanged && !this.shopWaiting()) {
            if ("ask".equals(this.shopStep) && !this.hasFocusableButton("shop.store")) {
               this.shopStep = "view";
               this.shopShown = -1.0;
            }

            if (this.keyFocus != null && this.keyFocus.startsWith("shop.") && !this.keyFocus.equals("shop.web") && !this.hasFocusableButton(this.keyFocus)) {
               this.setKeyFocus(this.shopAction());
            }
         }

         if ("ok".equals(this.shopStep) && "shopgrid".equals(this.keyFocus) && this.hasFocusableButton("shop.equip")) {
            this.setKeyFocus("shop.equip");
            changed = true;
         }

         if (changed) {
            this.dirty = true;
         }
      }
   }

   public void setShopSecondsLeft(long secondsLeft) {
      long clamped = Math.max(0L, secondsLeft);
      if (clamped != this.shopSecondsLeft) {
         this.shopSecondsLeft = clamped;
         if (this.inShop() && "shop".equals(this.shopView)) {
            this.dirty = true;
         }
      }
   }

   public void shopAnswer(String step) {
      if (this.shopWaiting()) {
         this.shopStep = step;
         this.shopShown = -1.0;
         if (CustomizeScreenRules.shelfMoved(step)) {
            this.shopSel = null;
            this.shopCursor = 0;
         }

         if (this.keyFocus != null) {
            if ("ok".equals(step)) {
               this.setKeyFocus(this.hasFocusableButton("shop.equip") ? "shop.equip" : "shopgrid");
            } else {
               this.setKeyFocus(this.shopAction());
            }
         }

         this.emit(CreationSoundRules.shopAnswerCue(step));
         this.dirty = true;
      }
   }

   @Nullable
   private String tryOn() {
      return this.inShop() && "shop".equals(this.shopView) && this.shopSel != null && !this.owns(this.shopSel) ? this.shopSel : null;
   }

   private void openShop() {
      this.shopView = "shop";
      this.shopSel = null;
      this.shopStep = "view";
      this.shopCursor = 0;
      this.shopShown = -1.0;
      this.pageAt.put("wardrobe", 0);
   }

   private void showPage(String field, int page, boolean slide) {
      int from = this.pageNow(field);
      if (page != from) {
         this.pageAt.put(field, page);
         this.flipField = slide ? field : null;
         this.flipFrom = from;
         this.flipDir = Integer.signum(page - from);
         this.flipT = 0.0;
         this.dirty = true;
      }
   }

   private int pickPage(String field, CloverAppearance of) {
      return CustomizeScreenRules.pageOf(this.options(field).indexOf(of.get(field)), this.perOf(field));
   }

   private void setLook(CloverAppearance next) {
      if (!next.equals(this.look)) {
         for (String id : this.config.fields().keySet()) {
            if (this.style(id) && !Objects.equals(next.get(id), this.look.get(id))) {
               this.showPage(id, this.pickPage(id, next), id.equals(this.openGrid()));
            }
         }

         this.look = next;
         if (!this.waiting()) {
            this.wait = null;
         }

         this.dirty = true;
      }
   }

   private boolean pickQuiet(String field, String option) {
      if (this.busy()) {
         return false;
      } else {
         this.focus = field;
         this.focusRacePreviewFor(field);
         CloverAppearance next = CustomizeScreenRules.choose(this.config, this.fields, this.look, field, option);
         boolean changed = !next.equals(this.look);
         this.setLook(next);
         this.dirty = true;
         return changed;
      }
   }

   public void pick(String field, String option) {
      String prevKind = this.racePreviewKind;
      boolean prevActive = this.racePreviewActive;
      if (this.pickQuiet(field, option) || !prevKind.equals(this.racePreviewKind) || prevActive != this.racePreviewActive) {
         this.emit(CreationSoundRules.Cue.PICK);
      }
   }

   public void random(int seed) {
      if (!this.busy()) {
         this.setLook(CustomizeScreenRules.rollLookForContext(this.config, this.fields, this.look, seed, this.tab, this.race));
         this.emit(CreationSoundRules.Cue.PICK);
      }
   }

   public void turn(int dir, double amount) {
      if (!this.busy() && dir != 0) {
         this.yawTo += dir < 0 ? -amount : amount;
      }
   }

   public boolean setTab(String id) {
      Customization.Tab next = this.tabs().stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
      if (next == null) {
         return false;
      } else {
         boolean changed = !id.equals(this.tab);
         this.tab = id;
         this.focus = "outfits".equals(id) ? "shopgrid" : this.rows(next).getFirst().getFirst();
         if (this.keyFocus != null) {
            this.keyFocus = "tab";
         }

         if ("outfits".equals(id)) {
            this.openShop();
         } else if ("race".equals(id)) {
            RaceLookRules.MarkShape base = RaceLookRules.parseShape(this.raceBaseMark);
            this.racePreviewKind = "devil".equals(this.race) ? "horns" : "hat";
            this.racePreviewShape = "horns".equals(this.racePreviewKind)
               ? (base != null && "horns".equals(base.kind()) ? base.shape() : "ram")
               : (base != null && "hat".equals(base.kind()) ? base.shape() : "sash");
            this.racePreviewActive = !this.edit() || "witch".equals(this.race) || "devil".equals(this.race);
         } else {
            String grid = this.rows(next).getFirst().getFirst();
            this.showPage(grid, id.equals("hair") ? 0 : this.pickPage(grid, this.look), false);
         }

         this.flipField = null;
         if (id.equals("face")) {
            this.yawTo = 0.3 + Math.round((this.yawTo - 0.3) / (Math.PI * 2)) * 2L * Math.PI;
         }

         this.dirty = true;
         return changed;
      }
   }

   public void cycleTab(int dir) {
      List<String> ids = this.tabs().stream().map(Customization.Tab::id).toList();
      this.setTab(ids.get(Math.floorMod(ids.indexOf(this.tabNow().id()) + dir, ids.size())));
   }

   String styleField() {
      if (this.inShop()) {
         return "shopgrid";
      } else {
         return "race".equals(this.tab) ? "racePreview" : this.rows(this.tabNow()).getFirst().getFirst();
      }
   }

   @Nullable
   String openGrid() {
      if (this.inShop()) {
         return "wardrobe".equals(this.shopView) ? "wardrobe" : null;
      } else {
         return "race".equals(this.tab) ? null : this.rows(this.tabNow()).getFirst().getFirst();
      }
   }

   private List<String> focusStops() {
      if (this.inShop()) {
         return this.shopStops();
      } else if ("race".equals(this.tab)) {
         List<String> stops = new ArrayList<>();
         stops.add("tab");
         stops.add("racePreview");
         this.rows(this.tabNow()).forEach(stops::addAll);
         stops.add("random");
         if (this.edit()) {
            stops.add("cancel");
         }

         if (this.canConfirm()) {
            stops.add("confirm");
         }

         return stops;
      } else {
         String grid = this.styleField();
         int page = this.pageNow(grid);
         List<String> stopsx = new ArrayList<>();
         stopsx.add("tab");
         stopsx.add(grid);
         if (grid.equals("outfit") && this.squad.inSquad()) {
            stopsx.add("squad_robe");
         }

         if (page > 0) {
            stopsx.add("page." + grid + ".-1");
         }

         if (page + 1 < this.pagesOf(grid)) {
            stopsx.add("page." + grid + ".1");
         }

         this.rows(this.tabNow()).forEach(row -> row.stream().filter(field -> !field.equals(grid)).forEach(stops::add));
         if (this.hasHeadwear()) {
            stopsx.add("headwear");
         }

         stopsx.add("random");
         if (this.edit()) {
            stopsx.add("cancel");
         }

         if (this.canConfirm()) {
            stopsx.add("confirm");
         }

         return stopsx;
      }
   }

   private int focusIndex(String field) {
      int index = this.options(field).indexOf(this.look.get(field));
      return !this.style(field) || index >= 0 && CustomizeScreenRules.pageOf(index, this.perOf(field)) == this.pageNow(field)
         ? Math.max(0, index)
         : this.pageNow(field) * this.perOf(field);
   }

   @Nullable
   public String focusedControl() {
      if (this.keyFocus == null || this.busy()) {
         return null;
      } else if (this.keyFocus.equals("tab")) {
         return "tab." + this.tab;
      } else if (this.keyFocus.equals("shopgrid")) {
         return this.shopCursorId();
      } else if (this.keyFocus.equals("racePreview")) {
         return "racepreview." + this.racePreviewShape;
      } else {
         return this.config.fields().containsKey(this.keyFocus)
            ? "pick." + this.keyFocus + "." + this.options(this.keyFocus).get(this.focusIndex(this.keyFocus))
            : this.keyFocus;
      }
   }

   void setKeyFocus(String id) {
      this.keyFocus = id;
      if (this.config.fields().containsKey(id)) {
         this.focus = id;
      }

      if ("race".equals(this.tab) && !this.focusRacePreviewFor(id) && "racePreview".equals(id)) {
         this.racePreviewActive = true;
      }

      this.hover = null;
      this.dirty = true;
   }

   void cycleFocus(int dir) {
      List<String> stops = this.focusStops();
      int i = stops.indexOf(this.keyFocus);
      String next = stops.get(i < 0 ? (dir > 0 ? 0 : stops.size() - 1) : Math.floorMod(i + dir, stops.size()));
      this.setKeyFocus(next);
   }

   public void arrow(int dx, int dy) {
      if (!this.busy()) {
         if (this.keyFocus == null) {
            this.setKeyFocus(this.focus);
         }

         if (this.keyFocus.equals("tab") && dx != 0) {
            this.cycleTab(dx);
         } else if (this.keyFocus.equals("shopgrid") && dx != 0) {
            this.shopStep(dx);
         } else if (this.keyFocus.equals("racePreview")) {
            if (dx != 0) {
               List<CustomizeView.RacePreviewEntry> entries = this.racePreviewEntries();
               int cur = 0;

               for (int i = 0; i < entries.size(); i++) {
                  if (entries.get(i).id().equals(this.racePreviewShape)) {
                     cur = i;
                     break;
                  }
               }

               CustomizeView.RacePreviewEntry next = entries.get(Math.floorMod(cur + dx, entries.size()));
               this.racePreviewShape = next.id();
               this.racePreviewActive = true;
               this.dirty = true;
            } else if (dy != 0) {
               this.cycleFocus(dy);
            }
         } else if (!this.config.fields().containsKey(this.keyFocus)) {
            this.cycleFocus(dx != 0 ? dx : dy);
         } else {
            int index = this.focusIndex(this.keyFocus);
            String option = this.options(this.keyFocus).get(index);
            if (!option.equals(this.look.get(this.keyFocus))) {
               this.pickQuiet(this.keyFocus, option);
               return;
            }

            int cols = CELLS.containsKey(this.tab) ? CELLS.get(this.tab).cols() : 4;
            CustomizeScreenRules.Focus to = CustomizeScreenRules.move(this.config, this.rows(this.tabNow()), this.keyFocus, index, cols, dx, dy);
            if (to.field().equals(this.keyFocus) && to.index() == index && dy != 0) {
               this.cycleFocus(dy);
            } else {
               this.setKeyFocus(to.field());
               if (to.index() >= 0) {
                  this.pickQuiet(to.field(), this.options(to.field()).get(to.index()));
               }
            }
         }
      }
   }

   @Nullable
   public OutfitShop.Item click(String id) {
      if (this.busy()) {
         return null;
      } else if (!id.startsWith("view.") && !id.startsWith("offer.") && !id.startsWith("wear.") && !id.startsWith("shop.")) {
         String[] p = id.split("\\.", 3);
         String var3 = p[0];
         switch (var3) {
            case "turn":
               this.turn(p[1].equals("l") ? -1 : 1, Math.PI / 4);
               this.emit(CreationSoundRules.Cue.PICK);
               break;
            case "tab":
               if (this.setTab(p[1])) {
                  this.emit(CreationSoundRules.Cue.PICK);
               }
               break;
            case "headwear":
               this.toggleHeadwear();
               break;
            case "racepreview":
               String shape = p[1];
               if (!shape.equals(this.racePreviewShape) || !this.racePreviewActive) {
                  this.racePreviewShape = shape;
                  this.racePreviewActive = true;
                  this.emit(CreationSoundRules.Cue.PICK);
                  this.dirty = true;
               }
               break;
            case "page":
               if (p[1].equals(this.openGrid()) && this.turnPage(p[1], Integer.parseInt(p[2]))) {
                  this.emit(CreationSoundRules.Cue.PICK);
               }
               break;
            case "pick":
               this.pick(p[1], p[2]);
         }

         return null;
      } else {
         return this.clickShop(id);
      }
   }

   public boolean turnPage(@Nullable String field, int d) {
      if (field != null && !this.busy()) {
         int from = this.pageNow(field);
         int to = CustomizeScreenRules.turnPage(from, d, this.pagesOf(field));
         this.showPage(field, to, true);
         if (this.keyFocus != null && this.keyFocus.startsWith("page.") && !this.focusStops().contains(this.keyFocus)) {
            this.setKeyFocus("wardrobe".equals(field) ? "shopgrid" : field);
         }

         return to != from;
      } else {
         return false;
      }
   }

   public boolean wheel(int x, int y, int d) {
      if (this.busy()) {
         return false;
      } else {
         for (CustomizeView.Block g : this.grids) {
            int bottom = g.gy + g.gh + ("wardrobe".equals(g.field) ? 44 : 22);
            if (d != 0 && x >= g.x && x < g.x + g.w && y >= g.gy && y < bottom) {
               int from = this.pageNow(g.field);
               int to = CustomizeScreenRules.turnPage(from, d, this.pagesOf(g.field));
               if (to != from) {
                  this.turnPage(g.field, d);
               }

               return true;
            }
         }

         return false;
      }
   }

   @Nullable
   public String hit(int x, int y) {
      for (StatSheetLayout.Region r : this.regions.reversed()) {
         if (x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h()) {
            return r.id();
         }
      }

      return null;
   }

   @Nullable
   public String hitDisabled(int x, int y) {
      for (StatSheetLayout.Region r : this.disabledRegions.reversed()) {
         if (x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h()) {
            return r.id();
         }
      }

      return null;
   }

   public void setSquad(PlayerSquad next) {
      if (!this.squad.equals(next)) {
         this.squad = next;
         if (!next.inSquad() && "squad_robe".equals(this.keyFocus)) {
            this.setKeyFocus(this.styleField());
         }

         this.dirty = true;
      }
   }

   public void setHover(@Nullable String id) {
      if (this.keyFocus != null || !Objects.equals(id, this.hover)) {
         this.keyFocus = null;
         this.hover = id;
         this.dirty = true;
      }
   }

   private static double ease(double from, double to, double rate, double dt) {
      return Math.abs(to - from) < 0.001 ? to : from + (to - from) * (1.0 - Math.exp(-dt * rate));
   }

   void paletteChanged() {
      this.dirty = true;
   }

   public boolean step(double dt) {
      this.t += dt;
      this.yaw = ease(this.yaw, this.yawTo, 9.0, dt);
      this.zoom = ease(this.zoom, this.tab.equals("face") ? 1.0 : 0.0, 6.0, dt);
      if (this.flipField != null && (this.flipT += dt / 0.24) >= 1.0) {
         this.flipField = null;
         this.dirty = true;
      }

      boolean held = this.shopShown < 0.7;
      this.shopShown = CustomizeScreenRules.askShown(this.shopStep, this.shopShown, dt);
      if (held != this.shopShown < 0.7) {
         this.dirty = true;
      }

      int d = this.busy() ? (int)Math.floor(this.t * 2.5) : 0;
      if (d != this.dots) {
         this.dots = d;
         this.dirty = true;
      }

      if (!this.dirty) {
         return false;
      } else {
         this.dirty = false;
         this.paintSheet();
         return true;
      }
   }

   public boolean resize(int windowW, int windowH) {
      int tx = CloverTexelFrame.menu(windowW, windowH, 1).t();
      int w = fit(windowW, tx, 640, 840);
      int h = fit(windowH, tx, 360, 472);
      if (w == this.W && h == this.H && tx == this.texel) {
         return false;
      } else {
         this.texel = tx;
         this.W = w;
         this.H = h;
         int lw = this.W < 840 ? (int)Math.round(this.W * 286.0 / 840.0) : 286 + (int)Math.round((this.W - 840) * 0.3);
         this.left = new int[]{14, 14, lw, this.H - 28};
         this.right = new int[]{lw + 24, 14, this.W - lw - 38, this.H - 28};
         this.cx = 14 + (lw >> 1);
         int titleScale = CloverTexelSurface.measure(this.tr("title"), "display", 2, 2) + 66 <= this.left[2] - 12 ? 2 : 1;
         int top = titleScale == 2 ? 70 : 60;
         int mh = this.H - 116 - top & -2;
         this.model = new int[]{20, top, lw - 12 & -2, mh};
         this.rodY = top + mh;
         this.content = new int[]{this.right[0] + 10, 50, this.right[2] - 20, this.H - 56};
         this.footerY = this.H - 54;
         this.swatchHeight = this.H < 420 ? 18 : 26;
         this.blockGap = this.H < 420 ? 8 : 14;
         this.k[0] = (int)Math.floor(mh / 35.5);
         this.k[1] = (int)Math.floor(this.k[0] * 1.8);
         this.base = RaceRollPaint.book(this.W, this.H, this.left, this.right, this.footerY, this.P);
         this.dirty = true;
         return true;
      }
   }

   private static int fit(int pixels, int texelSize, int compactMin, int normalSize) {
      return Math.max(compactMin, Math.min(normalSize, pixels / texelSize));
   }

   public List<StatSheetLayout.Region> regions() {
      return List.copyOf(this.regions);
   }

   @Nullable
   StatSheetLayout.Region focusedRegion() {
      return this.focusedRegion;
   }

   int focusColour() {
      return 0xFF000000 | this.P.gold.hOrL();
   }

   public int sheetW() {
      return this.W;
   }

   public int texel() {
      return this.texel;
   }

   public int sheetH() {
      return this.H;
   }

   public CloverTexelSurface sheet() {
      return this.sheet;
   }

   public List<CustomizeView.Layer> layers() {
      return this.layers;
   }

   public int[] modelBox() {
      return (int[])this.model.clone();
   }

   @Nullable
   private CustomizeScreenRules.HairBounds markBoundsFor(@Nullable String mark, @Nullable String hairStyle) {
      if (mark != null && !mark.isEmpty() && !"none".equals(mark)) {
         RaceLookRules.MarkShape sh = RaceLookRules.parseShape(mark);
         if (sh != null && "horns".equals(sh.kind()) && "nub".equals(sh.shape()) && hairStyle != null && RAISED_NUB_HAIRS.contains(hairStyle)) {
            CustomizeScreenRules.HairBounds raised = HAIR_FRAMES.marks.get("devil_horns_nub_raised");
            return raised != null ? raised : new CustomizeScreenRules.HairBounds(6.2, 29.0, 37.11);
         } else {
            CustomizeScreenRules.HairBounds b = HAIR_FRAMES.marks.get(mark);
            if (b == null && sh != null) {
               if ("hat".equals(sh.kind())) {
                  b = HAIR_FRAMES.marks.get("felt".equals(sh.shape()) ? "witch_hat_felt_umber" : "witch_hat_plum");
               } else if ("horns".equals(sh.kind())) {
                  b = HAIR_FRAMES.marks.get("devil_horns_" + sh.shape() + "_black");
               }
            }

            return b;
         }
      } else {
         return null;
      }
   }

   private double bodyTopPx(String raceMark) {
      CustomizeScreenRules.HairBounds style = HAIR_FRAMES.styles.get(this.look.hairStyle());
      double hairTop = style != null ? style.top() : 34.0;
      CustomizeScreenRules.HairBounds mark = this.markBoundsFor(raceMark, this.look.hairStyle());
      double markTop = mark != null
         ? mark.top()
         : (raceMark != null && raceMark.startsWith("witch_hat") ? 41.5 : (raceMark != null && raceMark.startsWith("devil_horns_tall") ? 38.8 : 0.0));
      return Math.max(38.0, Math.ceil((Math.max(hairTop, markTop) + 2.0) * 2.0) / 2.0);
   }

   private CustomizeView.Cells cellsOf(Customization.Tab of) {
      CustomizeView.Cells c = CELLS.get(of.id());
      int spare = this.content[3] - this.content[1] - 8 - 16 - 22 - (this.rows(of).size() - 1) * (16 + this.swatchHeight + 4 + this.blockGap);
      int cw = Math.floorDiv(this.content[2] - (c.cols - 1) * 8, c.cols);
      int img = Math.floorDiv(spare - (c.lines - 1) * 8, c.lines) - 20;
      int scale = Math.max(1, (int)Math.floor(c.k * Math.min((double)cw / c.leastW, (double)img / c.leastH) + 0.12));
      int foot = c.foot;
      if (foot >= 0) {
         double topPx = this.bodyTopPx(this.wornRaceMark());
         if (img < 140) {
            foot = 4;
         }

         scale = Math.max(1, Math.min(scale, (int)Math.floor((img - foot) / topPx)));
         img = Math.min(img, (int)Math.ceil(topPx * scale) + foot);
      }

      return new CustomizeView.Cells(c.cols, c.lines, c.leastW, c.leastH, scale, c.cy, foot, c.yaw, cw & -2, img & -2);
   }

   private List<CustomizeView.Block> blocksOf(Customization.Tab of) {
      CustomizeView.Cells c = this.cellsOf(of);
      int x = this.content[0];
      int w = this.content[2];
      int ch = c.img + 20;
      int gh = c.lines * ch + (c.lines - 1) * 8;
      int all = -this.blockGap;

      for (List<String> row : this.rows(of)) {
         all += (this.style(row.getFirst()) ? 16 + gh + 22 : 16 + this.swatchHeight + 4) + this.blockGap;
      }

      int y = this.content[1] + Math.max(0, this.content[3] - this.content[1] - all >> 1);
      List<CustomizeView.Block> out = new ArrayList<>();

      for (List<String> row : this.rows(of)) {
         String field = row.getFirst();
         if (this.style(field)) {
            List<String> opts = this.options(field);
            int gw = c.cols * c.w + (c.cols - 1) * 8;
            int gx = x + (w - gw >> 1);
            List<CustomizeView.Cell> cells = new ArrayList<>();

            for (int i = 0; i < opts.size(); i++) {
               int at = i % c.per();
               cells.add(
                  new CustomizeView.Cell(
                     field, opts.get(i), CustomizeScreenRules.pageOf(i, c.per()), gx + at % c.cols * (c.w + 8), y + 16 + at / c.cols * (ch + 8), c.w, ch, c.img
                  )
               );
            }

            out.add(new CustomizeView.Block(field, gx, y, gw, y + 16, gh, this.pagesOf(field), cells, List.of()));
            y += 16 + gh + 22 + this.blockGap;
         } else {
            int n = row.stream().mapToInt(idx -> this.options(idx).size()).sum();
            int gaps = (row.size() - 1) * 14;
            int sw = Math.min(30, Math.floorDiv(w - gaps + 3, n) - 3);
            int sx = x + (w - (n * (sw + 3) - 3 + gaps) >> 1);
            List<CustomizeView.Group> groups = new ArrayList<>();

            for (String id : row) {
               List<String> opts = this.options(id);
               List<CustomizeView.Cell> cells = new ArrayList<>();

               for (int i = 0; i < opts.size(); i++) {
                  cells.add(new CustomizeView.Cell(id, opts.get(i), 0, sx + i * (sw + 3), y + 16, sw, this.swatchHeight, 0));
               }

               int width = opts.size() * (sw + 3) - 3;
               groups.add(new CustomizeView.Group(id, sx, width, cells));
               sx += width + 3 + 14;
            }

            out.add(new CustomizeView.Block(null, x, y, w, 0, 0, 0, List.of(), groups));
            y += 16 + this.swatchHeight + 4 + this.blockGap;
         }
      }

      return out;
   }

   public List<CustomizeView.Want> wants() {
      List<CustomizeView.Want> out = new ArrayList<>();
      if ("race".equals(this.tab)) {
         CustomizeView.RaceLayout rb = this.raceBlocks();
         List<CustomizeView.RacePreviewEntry> entries = this.racePreviewEntries();

         for (int i = 0; i < rb.cells().size() && i < entries.size(); i++) {
            CustomizeView.Cell c = rb.cells().get(i);
            out.add(new CustomizeView.Want(c, this.look.with("headpiece", "none").with("raceMark", entries.get(i).mark()), true));
         }
      }

      List<Customization.Tab> order = new ArrayList<>(this.tabs());
      order.remove(this.tabNow());
      order.addFirst(this.tabNow());

      for (Customization.Tab of : order) {
         if (!"race".equals(of.id())) {
            boolean here = of == order.getFirst();

            for (CustomizeView.Block b : "outfits".equals(of.id()) ? this.shopGrids() : this.blocksOf(of)) {
               if (b.field != null) {
                  int now = this.pageNow(b.field);
                  List<Integer> pages = new ArrayList<>(here ? CustomizeScreenRules.nearPages(now, b.pages) : List.of(now));
                  boolean turning = here && b.field.equals(this.flipField);
                  if (turning && !pages.contains(this.flipFrom)) {
                     pages.add(this.flipFrom);
                  }

                  for (int p : pages) {
                     b.cells
                        .stream()
                        .filter(c -> c.page == p)
                        .forEach(c -> out.add(new CustomizeView.Want(c, this.cardLook(c), here && (p == now || turning && p == this.flipFrom))));
                  }
               }
            }
         }
      }

      return out;
   }

   private CloverAppearance cardLook(CustomizeView.Cell c) {
      return "outfit".equals(c.wears) ? OutfitHeadwear.wear(this.look, c.option, true) : this.look.with(c.wears, c.option).with("headpiece", "none");
   }

   private static double outfitScale(CustomizeView.Cell cell, int foot, int scale) {
      OutfitHeadwear.Entry piece = OutfitHeadwear.forOutfit(cell.option);
      return piece != null && piece.top() > 0.0 && foot >= 0 ? Math.min((double)scale, (cell.img - foot) / (piece.top() + 2.0)) : scale;
   }

   public CustomizeView.Framing cellView(CustomizeView.Cell cell, String raceMark) {
      if (!"racePreview".equals(cell.field)) {
         if (!"shop".equals(cell.field) && !"wardrobe".equals(cell.field)) {
            CustomizeView.Cells c = this.cellsOf(this.tabNow());
            double scale = outfitScale(cell, c.foot, c.k);
            double cy = c.foot >= 0 ? (c.img / 2.0 - c.foot) / scale : c.cy;
            CustomizeScreenRules.HairBounds bounds = cell.field.equals("hairStyle") ? HAIR_FRAMES.styles.get(cell.option) : null;
            if (bounds != null) {
               bounds = bounds.with(this.markBoundsFor(raceMark, cell.option));
               int hairScale = bounds.scale(cell.w, cell.img, c.k);
               cy = bounds.centerY(cy, cell.img, hairScale);
               scale = hairScale;
            }

            return new CustomizeView.Framing(cell.w * this.texel, cell.img * this.texel, 16.0 * scale * this.texel, cy / 16.0, c.yaw);
         } else {
            CustomizeView.ShopMetrics a = this.shopLayout(cell.field);
            double scale = outfitScale(cell, a.foot, a.k);
            double cy = (cell.img / 2.0 - a.foot) / scale;
            return new CustomizeView.Framing(cell.w * this.texel, cell.img * this.texel, 16.0 * scale * this.texel, cy / 16.0, a.yaw);
         }
      } else {
         boolean isHat = "sash".equals(cell.option) || "felt".equals(cell.option);
         int scale = Math.max(3, (int)Math.floor(cell.img / (isHat ? 22.5 : 19.5)));
         return new CustomizeView.Framing(cell.w * this.texel, cell.img * this.texel, 16.0 * scale * this.texel, (isHat ? 32.8 : 30.8) / 16.0, 0.48);
      }
   }

   public CustomizeView.Framing liveView() {
      return this.liveView(this.liveRaceMark());
   }

   public CustomizeView.Framing liveView(String raceMark) {
      CustomizeScreenRules.HairBounds style = HAIR_FRAMES.styles.get(this.look.hairStyle());
      double styleTop = style != null ? style.top() : 34.0;
      CustomizeScreenRules.HairBounds mark = this.markBoundsFor(raceMark, this.look.hairStyle());
      double markTop = mark != null
         ? mark.top()
         : (raceMark != null && raceMark.startsWith("witch_hat_") ? 41.5 : (raceMark != null && raceMark.startsWith("devil_horns_tall_") ? 38.8 : 0.0));
      CloverAppearance preview = this.liveLook();
      OutfitHeadwear.Entry piece = "none".equals(preview.headpiece()) ? null : OutfitHeadwear.forOutfit(preview.outfit());
      double pieceTop = piece != null ? piece.top() : 0.0;
      double topPx = Math.max(35.5, Math.max(styleTop, Math.max(markTop, pieceTop)) + 1.5);
      int k0 = Math.max(1, Math.min(this.k[0], (int)Math.floor(this.model[3] / topPx)));
      double z = this.zoom * this.zoom * (3.0 - 2.0 * this.zoom);
      double scale = k0 * Math.pow((double)this.k[1] / k0, z);
      double body = this.model[3] / 2.0 / k0 / 16.0;
      return new CustomizeView.Framing(this.model[2] * this.texel, this.model[3] * this.texel, 16.0 * scale * this.texel, body + (1.59375 - body) * z, this.yaw);
   }

   public int slideOf(CustomizeView.Layer layer) {
      if (!layer.field.equals(this.flipField)) {
         return 0;
      } else {
         double e = 1.0 - Math.pow(1.0 - this.flipT, 3.0);
         return (int)Math.round((layer.page == this.flipFrom ? -e : 1.0 - e) * this.flipDir * layer.span);
      }
   }

   private static int type(CloverTexelSurface s, String text, double x, int y, CloverTexelSurface.Text o) {
      return StatSheetPaint.type(s, text, x, y, o);
   }

   private static int measure(String text, String face, @Nullable Integer tracking) {
      return CloverTexelSurface.measure(text, face, tracking, 1);
   }

   private CloverTexelSurface.Text note() {
      return CloverTexelSurface.Text.of("text").colour(this.P.textMute).shadow(null);
   }

   private CloverTexelSurface.Text disp() {
      return CloverTexelSurface.Text.of("display").colour(this.P.text).shadow(this.P.textShadow).tracking(1);
   }

   private void region(String id, int x, int y, int w, int h) {
      this.regions.add(new StatSheetLayout.Region(id, x, y, w, h));
   }

   private void disabledRegion(String id, int x, int y, int w, int h) {
      this.disabledRegions.add(new StatSheetLayout.Region(id, x, y, w, h));
   }

   private void rule(CloverTexelSurface s, int x, int y, int w, String label, @Nullable String value, boolean lit) {
      StatSheetPaint.rule(s, x, y, w - (value != null ? measure(value, "text", null) + 6 : 0), label, this.P, null, null, "display");
      if (lit) {
         type(
            s,
            up(label),
            x + 10,
            y + 2 - CloverTexelSurface.capOf("display", 1) / 2,
            CloverTexelSurface.Text.of("display").tracking(2).colour(this.P.hi).shadow(this.P.textShadow)
         );
      }

      if (value != null) {
         type(s, value, x + w, y - 1, this.note().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textDim));
      }
   }

   private void paintSheet() {
      CloverTexelSurface s = new CloverTexelSurface(this.W, this.H);
      System.arraycopy(this.base.data, 0, s.data, 0, s.data.length);
      this.regions = new ArrayList<>();
      this.disabledRegions = new ArrayList<>();
      this.paintLeft(s);
      this.paintTabs(s);
      this.paintContent(s);
      this.paintFooter(s);
      String control = this.focusedControl();
      this.focusedRegion = this.regions.stream().filter(r -> r.id().equals(control)).findFirst().orElse(null);
      this.sheet = s;
   }

   private void headwearButton(CloverTexelSurface s) {
      boolean on = !"none".equals(this.liveLook().headpiece());
      int w = 124;
      int h = 21;
      int x = this.cx - (w >> 1);
      int y = this.H - 100;
      int ink = StatSheetPaint.button(s, x, y, w, h, this.P, this.busy() ? "off" : ("headwear".equals(this.hover) ? "hover" : "idle"), "", "text");
      type(s, this.st("headwear"), x + 10, y + 6, CloverTexelSurface.Text.of("text").colour(ink).tracking(1).shadow(this.P.textShadow));
      int a = x + w - 48;
      this.band(s, new CustomizeView.Cell("headwear", "", "", 0, a, y + 3, 43, 15, 0), on ? this.P.rowOn : this.P.band, false);
      type(
         s,
         this.st(on ? "on" : "off"),
         a + (on ? 13 : 28),
         y + 6,
         this.note().align(CloverTexelSurface.Align.CENTRE).colour(on ? this.P.up : this.P.textDim).shadow(this.P.ink)
      );
      StatSheetPaint.diamond(s, a + (on ? 30 : 5), y + 8, this.P, true);
      if (!this.busy()) {
         this.region("headwear", x, y, w, h);
      }
   }

   private void paintLeft(CloverTexelSurface s) {
      type(
         s,
         this.tr(this.edit() ? "kicker_edit" : "kicker_start"),
         this.cx,
         25,
         this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.head).tracking(3)
      );
      String title = this.tr("title");
      int titleScale = CloverTexelSurface.measure(title, "display", 2, 2) + 66 <= this.left[2] - 12 ? 2 : 1;
      RaceRollPaint.banner(s, this.cx, 38, title, this.P, titleScale, 16);

      for (int i = -30; i <= 30; i++) {
         int e = Math.abs(i);
         if (e <= 22 || CloverTexelSurface.hash01(this.cx + i, this.rodY - 1, 95) < (30 - e) / 9.0) {
            s.px(this.cx + i, this.rodY - 1, this.P.shadow);
         }
      }

      int[] rod = new int[]{this.P.ink, this.P.gold.l(), this.P.gold.b(), this.P.gold.d(), this.P.ink};

      for (int ix = 0; ix < rod.length; ix++) {
         s.hline(this.cx - 58, this.rodY + ix, 117, rod[ix]);
      }

      StatSheetPaint.diamond(s, this.cx - 62, this.rodY, this.P, true);
      StatSheetPaint.diamond(s, this.cx + 58, this.rodY, this.P, true);
      StatSheetPaint.leaf(s, this.cx - 48.5, this.rodY + 6, -0.6, 0.8, 6.0, 1.7, this.P, null);
      StatSheetPaint.leaf(s, this.cx + 49.5, this.rodY + 6, 0.6, 0.8, 6.0, 1.7, this.P, null);
      this.region("model", this.model[0], this.model[1], this.model[2], this.model[3]);

      for (int d = -1; d <= 1; d += 2) {
         String id = d < 0 ? "turn.l" : "turn.r";
         boolean hov = id.equals(this.hover);
         int x = this.cx + d * 84 - 11;
         int y = this.rodY - 9;
         StatSheetPaint.button(s, x, y, 22, 22, this.P, hov ? "hover" : "idle", "", "display");

         for (int ix = 0; ix < 5; ix++) {
            s.vline(x + 11 + d * (ix - 2), y + 6 + ix, 10 - 2 * ix, hov ? this.P.gold.hOrL() : this.P.gold.l());
         }

         this.region(id, x, y, 22, 22);
      }

      boolean busy = this.busy();
      if (this.hasHeadwear()) {
         this.headwearButton(s);
      } else if (this.wait == null && this.tryOn() != null) {
         type(s, this.st("trying_short"), this.cx, this.H - 90, this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.gold.l()).shadow(this.P.ink));
      } else if (this.wait == null) {
         String raceNote = this.raceTryOnNote();
         if (raceNote != null) {
            type(s, raceNote, this.cx, this.H - 90, this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.gold.l()).shadow(this.P.ink));
         }
      }

      if (this.wait != null) {
         boolean saving = this.waiting();
         String status = saving ? this.tr("waiting") + ".".repeat(1 + this.dots % 3) : this.tr(this.wait);
         List<String> lines = StatSheetPaint.wrapWords(status, "text", this.left[2] - 20, null);

         for (int ix = 0; ix < lines.size(); ix++) {
            type(
               s,
               lines.get(ix),
               this.cx,
               this.H - 90 - (lines.size() - 1) * 5 + ix * 10,
               this.note().align(CloverTexelSurface.Align.CENTRE).colour(saving ? this.P.gold.l() : this.P.down).shadow(this.P.ink)
            );
         }
      }

      List<String> actions = this.edit() ? List.of("random", "cancel") : List.of("random");
      int w = Math.min(104, (this.left[2] - 24 - 8 * (actions.size() - 1)) / actions.size());
      int x = this.cx - (actions.size() * (w + 8) - 8 >> 1);

      for (String action : actions) {
         StatSheetPaint.button(s, x, this.H - 74, w, 30, this.P, busy ? "off" : (action.equals(this.hover) ? "hover" : "idle"), this.tr(action), "display");
         if (!busy) {
            this.region(action, x, this.H - 74, w, 30);
         } else {
            this.disabledRegion(action, x, this.H - 74, w, 30);
         }

         x += w + 8;
      }
   }

   boolean paintOutfitsTab(boolean force) {
      CustomizeView.OutfitsTab tab = this.outfitsTab;
      long frame = (long)Math.floor(this.t * 24.0);
      if (tab != null && (force || frame != this.outfitsFrame)) {
         this.outfitsFrame = frame;
         CloverTexelSurface s = tab.surface();
         Arrays.fill(s.data, 0);
         StatSheetPaint.outfitsTab(s, 0, 0, s.w, s.h - 2, this.P, tab.hover(), tab.on(), frame / 24.0, tab.label(), tab.tracking());
         return true;
      } else {
         return false;
      }
   }

   private void paintTabs(CloverTexelSurface s) {
      int y = 22;
      int h = 17;
      RaceRollPaint.hair(s, this.right[0] + 6, y + h, this.right[2] - 12, this.P.gold.b(), 5);
      RaceRollPaint.hair(s, this.right[0] + 6, y + h + 1, this.right[2] - 12, this.P.ink, 6);
      List<Customization.Tab> list = this.tabs();
      int balanceReserve = this.inShop() ? measure(CustomizeScreenRules.groupDigits(this.wallet.premium()), "display", 1) + 15 + 24 : 12;
      int avail = this.right[0] + this.right[2] - (this.right[0] + 12) - balanceReserve;
      int track = 1;
      int gap = 2;
      int textTotal = this.measureTabs(list, track, gap);
      int pad = Math.min(28, Math.floorDiv(avail - textTotal, Math.max(1, list.size())));
      if (pad < 8) {
         track = 0;
         gap = 1;
         textTotal = this.measureTabs(list, track, gap);
         pad = Math.max(4, Math.min(28, Math.floorDiv(avail - textTotal, Math.max(1, list.size()))));
      }

      this.outfitsTab = null;
      this.outfitsFrame = -1L;
      int x = this.right[0] + 12;

      for (Customization.Tab of : list) {
         String id = "tab." + of.id();
         boolean on = this.tab.equals(of.id());
         boolean hov = id.equals(this.hover);
         String label = up("outfits".equals(of.id()) ? this.st("tab") : this.tr(id));
         int w = measure(label, "display", track) + pad;
         int top = on ? y : y + 2;
         if ("outfits".equals(of.id())) {
            this.outfitsTab = new CustomizeView.OutfitsTab(x, y, label, track, hov, on, new CloverTexelSurface(w, h + 2));
         } else {
            StatSheetPaint.tab(s, x, y, w, h, this.P, on ? "on" : (hov ? "hover" : "idle"), "");
            int colour = on
               ? this.P.hi
               : (
                  hov
                     ? (this.P.button.ink() != null ? this.P.button.ink() : this.P.text)
                     : (this.P.button.inkDim() != null ? this.P.button.inkDim() : this.P.textDim)
               );
            type(
               s,
               label,
               x + w / 2.0,
               top + Math.floorDiv(y + h - top - 9, 2) + (on ? 1 : 0),
               CloverTexelSurface.Text.of("display").tracking(track).align(CloverTexelSurface.Align.CENTRE).shadow(on ? null : this.P.ink).colour(colour)
            );
         }

         this.region(id, x, y, w, h);
         x += w + gap;
      }

      if (this.inShop()) {
         String text = CustomizeScreenRules.groupDigits(this.wallet.premium());
         int rightEdge = this.right[0] + this.right[2] - 14;
         type(s, text, rightEdge, y + 4, this.disp().align(CloverTexelSurface.Align.RIGHT).colour(this.P.hi));
         ManaEssenceIcon.draw(s, rightEdge - measure(text, "display", 1) - 15 - 4, y + 1, 15);
      }
   }

   private int measureTabs(List<Customization.Tab> list, int track, int gap) {
      int sum = Math.max(0, list.size() - 1) * gap;

      for (Customization.Tab of : list) {
         String label = up("outfits".equals(of.id()) ? this.st("tab") : this.tr("tab." + of.id()));
         sum += measure(label, "display", track);
      }

      return sum;
   }

   private void swatch(CloverTexelSurface s, CustomizeView.Cell c, boolean picked, boolean hov) {
      CustomizeScreenRules.RaceSwatch rs = CustomizeScreenRules.raceColorSwatch(c.field, c.option, this.raceBaseMark);
      List<String> ramp = rs != null ? rs.ramp() : this.ramps.apply(c.field, c.option);
      if (!ramp.isEmpty()) {
         int[] r = new int[4];
         double[] at = new double[]{0.12, 0.3, 0.6, 0.85};

         for (int i = 0; i < r.length; i++) {
            r[i] = Integer.parseInt(ramp.get((int)Math.round(at[i] * (ramp.size() - 1))).substring(1), 16);
         }

         int y = c.y - (picked ? 2 : 0);
         int edge = picked ? this.P.gold.l() : (hov ? this.P.gold.b() : this.P.ink);
         s.rect(c.x + 1, y, c.w - 2, c.h, edge);
         s.rect(c.x, y + 1, c.w, c.h - 2, edge);
         s.rect(c.x + 1, y + 1, c.w - 2, c.h - 2, r[1]);
         s.rect(c.x + 1, y + 1, c.w - 2, 3, r[0]);
         s.dither(c.x + 1, y + 4, c.w - 2, 2, r[0], 0.5, 41);
         s.dither(c.x + 1, y + c.h - 10, c.w - 2, 3, r[2], 0.5, 43);
         s.rect(c.x + 1, y + c.h - 7, c.w - 2, 6, r[2]);
         s.hline(c.x + 1, y + c.h - 2, c.w - 2, r[3]);
         if (rs != null && rs.accent() != null) {
            int acc = Integer.parseInt(rs.accent().substring(1), 16);
            s.hline(c.x + 1, y + c.h - 4, c.w - 2, CloverTexelSurface.shade(acc, -0.35));
            s.hline(c.x + 1, y + c.h - 3, c.w - 2, acc);
         }

         if ("default".equals(c.option)) {
            int dx = c.x + c.w - 6;
            int dy = y + 2;
            s.px(dx + 2, dy, this.P.ink);
            s.px(dx + 1, dy + 1, this.P.ink);
            s.px(dx + 2, dy + 1, this.P.gold.hOrL());
            s.px(dx + 3, dy + 1, this.P.ink);
            s.px(dx, dy + 2, this.P.ink);
            s.px(dx + 1, dy + 2, this.P.gold.hOrL());
            s.px(dx + 2, dy + 2, this.P.hi);
            s.px(dx + 3, dy + 2, this.P.gold.l());
            s.px(dx + 4, dy + 2, this.P.ink);
            s.px(dx + 1, dy + 3, this.P.ink);
            s.px(dx + 2, dy + 3, this.P.gold.b());
            s.px(dx + 3, dy + 3, this.P.ink);
            s.px(dx + 2, dy + 4, this.P.ink);
         }

         if (picked) {
            s.rect(c.x + 2, y + c.h + 2, c.w - 4, 2, this.P.leaf.l());
            s.hline(c.x + 2, y + c.h + 3, c.w - 4, this.P.leaf.b());
         }
      }
   }

   private void band(CloverTexelSurface s, CustomizeView.Cell c, int colour, boolean corners) {
      StatSheetPaint.band(s, c.x, c.y, c.w, c.h, this.P, corners);
      CloverTexelSurface key = new CloverTexelSurface(2, 1);
      key.px(0, 0, this.P.band);
      key.px(1, 0, CloverTexelSurface.shade(this.P.band, -0.35));

      for (int y = c.y; y < c.y + c.h; y++) {
         for (int x = c.x; x < c.x + c.w; x++) {
            int now = s.data[y * this.W + x];
            if (now == key.data[0] || now == key.data[1] && y == c.y + 1) {
               s.px(x, y, now == key.data[0] ? colour : CloverTexelSurface.shade(colour, -0.35));
            }
         }
      }
   }

   private static CustomizeView.OutfitName outfitName(String label, int w) {
      int maxW = w - 6;
      String upper = up(label);

      for (String face : List.of("display", "text")) {
         for (int tracking : new int[]{1, 0}) {
            List<String> lines = StatSheetPaint.wrapWords(upper, face, maxW, tracking);
            if (lines.size() <= 2 && lines.stream().allMatch(line -> measure(line, face, tracking) <= maxW)) {
               return new CustomizeView.OutfitName(face, tracking, lines);
            }
         }
      }

      return new CustomizeView.OutfitName("micro", 1, StatSheetPaint.wrapWords(upper, "micro", maxW, 1).stream().limit(2L).toList());
   }

   private void cellName(CloverTexelSurface s, CustomizeView.Cell c, String label, CloverTexelSurface.Text o) {
      int tracking = measure(label, "display", 1) <= c.w - 2 ? 1 : (measure(label, "display", 0) <= c.w - 2 ? 0 : -1);
      if (tracking >= 0) {
         type(s, label, c.x + (c.w >> 1), c.y + c.img + 3, o.tracking(tracking));
      } else if (c.field.equals("outfit")) {
         CustomizeView.OutfitName name = outfitName(label, c.w);
         int step = "display".equals(name.face) ? 12 : 10;

         for (int i = 0; i < name.lines.size(); i++) {
            type(
               s,
               name.lines.get(i),
               c.x + (c.w >> 1),
               c.y + c.img + 6 - (name.lines.size() - 1 - i) * step,
               CloverTexelSurface.Text.of(name.face).tracking(name.tracking).align(CloverTexelSurface.Align.CENTRE).colour(o.colour()).shadow(o.shadow())
            );
         }
      } else {
         List<String> lines = StatSheetPaint.wrapWords(up(label), "text", c.w - 2, null);

         for (int i = 0; i < lines.size(); i++) {
            type(
               s,
               lines.get(i),
               c.x + (c.w >> 1),
               c.y + c.img + (lines.size() > 1 ? 1 + i * 9 : 5),
               CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.CENTRE).colour(o.colour()).shadow(o.shadow())
            );
         }
      }
   }

   private CustomizeView.Layer paintPage(CustomizeView.Block b, int page, boolean live) {
      CloverTexelSurface s = new CloverTexelSurface(this.W, this.H);
      List<CustomizeView.Cell> shown = b.cells.stream().filter(cx -> cx.page == page).toList();

      for (CustomizeView.Cell c : shown) {
         String id = "pick." + c.id();
         boolean picked = c.option.equals(this.look.get(c.field));
         boolean hov = id.equals(this.hover);
         this.band(s, c, picked ? this.P.rowOn : (hov ? this.P.rowHover : this.P.band), picked);
         if (picked) {
            s.rect(c.x + 6, c.y + c.h - 3, c.w - 12, 2, this.P.leaf.l());
            s.hline(c.x + 6, c.y + c.h - 2, c.w - 12, this.P.leaf.b());
         }

         boolean ownedShop = this.isOwnedShopOption(c.field, c.option);
         String label = ownedShop ? this.shopItemName(c.option) : this.tr(c.id());
         CloverTexelSurface.Text o = CloverTexelSurface.Text.of("display")
            .align(CloverTexelSurface.Align.CENTRE)
            .colour(picked ? this.P.hi : (hov ? this.P.text : this.P.textDim))
            .shadow(picked ? this.P.ink : null);
         this.cellName(s, c, label, o);
         if (ownedShop) {
            this.ownedTag(s, c);
         }

         if (live) {
            this.region(id, c.x, c.y, c.w, c.h);
         }
      }

      return new CustomizeView.Layer(b.field, page, shown, s, b.x, b.gy, b.w, b.gh, b.w + 8);
   }

   private void paintStrip(CloverTexelSurface s, CustomizeView.Block b, int page) {
      if (b.pages >= 2) {
         int y = b.gy + b.gh + 6;
         int mid = b.x + (b.w >> 1);

         for (int d = -1; d <= 1; d += 2) {
            String id = "page." + b.field + "." + d;
            int x = mid + d * 54 - 10;
            boolean on = CustomizeScreenRules.turnPage(page, d, b.pages) != page;
            boolean hov = on && id.equals(this.hover);
            StatSheetPaint.button(s, x, y, 20, 16, this.P, !on ? "off" : (hov ? "hover" : "idle"), "", "display");

            for (int i = 0; i < 4; i++) {
               s.vline(x + 10 + d * (i - 2) + (d > 0 ? 0 : -1), y + 4 + i, 8 - 2 * i, !on ? this.P.textMute : (hov ? this.P.gold.hOrL() : this.P.gold.l()));
            }

            if (on) {
               this.region(id, x, y, 20, 16);
            } else {
               this.disabledRegion(id, x, y, 20, 16);
            }

            int x0 = d < 0 ? b.x : x + 20 + 6;
            RaceRollPaint.hair(s, x0, y + 8, (d < 0 ? x - 6 : b.x + b.w) - x0, this.P.gold.d(), 11 + d);
         }

         type(s, this.tr("page", page + 1, b.pages), mid, y + 4, this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textDim));
      }
   }

   private List<CustomizeView.RacePreviewEntry> racePreviewEntries() {
      String hatCol = this.look.hatColor();
      String hornCol = this.look.hornColor();
      RaceLookRules.MarkShape base = RaceLookRules.parseShape(this.raceBaseMark);
      if ("horns".equals(this.racePreviewKind)) {
         String defCol = base != null && "horns".equals(base.kind()) ? base.color() : "black";
         return List.of(
            new CustomizeView.RacePreviewEntry("nub", this.tr("race.shape.nub"), RaceLookRules.recolorMark("devil_horns_nub_" + defCol, hatCol, hornCol)),
            new CustomizeView.RacePreviewEntry("ram", this.tr("race.shape.ram"), RaceLookRules.recolorMark("devil_horns_ram_" + defCol, hatCol, hornCol)),
            new CustomizeView.RacePreviewEntry("tall", this.tr("race.shape.tall"), RaceLookRules.recolorMark("devil_horns_tall_" + defCol, hatCol, hornCol))
         );
      } else {
         String defSash = base != null && "hat".equals(base.kind()) && "sash".equals(base.shape()) ? base.color() : "plum";
         String defFelt = base != null && "hat".equals(base.kind()) && "felt".equals(base.shape()) ? base.color() : "umber";
         return List.of(
            new CustomizeView.RacePreviewEntry("sash", this.tr("race.shape.sash"), RaceLookRules.recolorMark("witch_hat_" + defSash, hatCol, hornCol)),
            new CustomizeView.RacePreviewEntry("felt", this.tr("race.shape.felt"), RaceLookRules.recolorMark("witch_hat_felt_" + defFelt, hatCol, hornCol))
         );
      }
   }

   private CustomizeView.RaceLayout raceBlocks() {
      int x = this.content[0];
      int y = this.content[1];
      int w = this.content[2];
      int bottom = this.content[3];
      List<CustomizeView.RacePreviewEntry> entries = this.racePreviewEntries();
      List<String> rowIds = this.rows(this.tabNow()).stream().map(List::getFirst).toList();
      int swH = this.swatchHeight;
      int swBlockH = 16 + swH + 4;
      int noteH = 26;
      int gap = Math.min(10, this.blockGap);
      int availCard = Math.max(82, bottom - y - 16 - rowIds.size() * (swBlockH + gap) - noteH - gap);
      int ch = Math.min(132, availCard);
      int img = Math.max(58, ch - 20 & -2);
      int n = entries.size();
      int cw = Math.min(180, Math.floorDiv(w - (n - 1) * 8, n)) & -2;
      int gw = n * cw + (n - 1) * 8;
      int gx = x + (w - gw >> 1);
      int totalH = 16 + ch + gap + rowIds.size() * (swBlockH + gap) + noteH;
      int y0 = y + Math.max(0, bottom - y - totalH >> 1);
      List<CustomizeView.Cell> cells = new ArrayList<>();

      for (int i = 0; i < n; i++) {
         CustomizeView.RacePreviewEntry e = entries.get(i);
         cells.add(new CustomizeView.Cell("racePreview", "raceMark", e.id(), 0, gx + i * (cw + 8), y0 + 16, cw, ch, img));
      }

      int sy = y0 + 16 + ch + gap;
      List<CustomizeView.RaceSwatchGroup> swatches = new ArrayList<>();

      for (String fieldId : rowIds) {
         List<String> opts = this.options(fieldId);
         int sep = 6;
         int sw = Math.min(30, Math.floorDiv(w - sep + 3, opts.size()) - 3);
         int tw = opts.size() * (sw + 3) - 3 + sep;
         int sx = x + (w - tw >> 1);
         int sepX = sx + sw + (3 + sep >> 1);
         List<CustomizeView.Cell> swCells = new ArrayList<>();

         for (int i = 0; i < opts.size(); i++) {
            swCells.add(new CustomizeView.Cell(fieldId, opts.get(i), 0, sx + i * (sw + 3) + (i > 0 ? sep : 0), sy + 16, sw, swH, 0));
         }

         swatches.add(new CustomizeView.RaceSwatchGroup(fieldId, sy, sx, tw, sepX, swCells));
         sy += swBlockH + gap;
      }

      return new CustomizeView.RaceLayout(y0, gx, gw, y0 + 16, ch, cells, swatches, sy);
   }

   private void paintRaceTab(CloverTexelSurface s) {
      CustomizeView.RaceLayout rb = this.raceBlocks();
      boolean isHorns = "horns".equals(this.racePreviewKind);
      RaceLookRules.MarkShape own = this.ownRaceShape();
      boolean matchesOwnKind = own != null && own.kind().equals(this.racePreviewKind);
      boolean viewingOtherShape = matchesOwnKind && this.racePreviewActive && !own.shape().equals(this.racePreviewShape);
      String previewLabel = this.tr(isHorns ? "race.preview.horns" : "race.preview.hats");
      String previewNote = !this.racePreviewActive
         ? this.tr("race.note.click_try")
         : (matchesOwnKind ? this.tr(viewingOtherShape ? "race.note.preview_unsaved" : "race.note.your_feature") : this.tr("race.note.click_shape"));
      this.rule(s, this.content[0], rb.y0() + 2, this.content[2], previewLabel, previewNote, "racePreview".equals(this.keyFocus));
      CloverTexelSurface cardSurf = new CloverTexelSurface(this.W, this.H);
      List<CustomizeView.RacePreviewEntry> entries = this.racePreviewEntries();

      for (int i = 0; i < rb.cells().size() && i < entries.size(); i++) {
         CustomizeView.Cell c = rb.cells().get(i);
         CustomizeView.RacePreviewEntry e = entries.get(i);
         String id = "racepreview." + c.option;
         boolean hov = id.equals(this.hover);
         boolean isOwned = own != null && own.kind().equals(this.racePreviewKind) && own.shape().equals(c.option);
         boolean isViewing = this.racePreviewActive && c.option.equals(this.racePreviewShape);
         boolean lit = isViewing || isOwned && !this.racePreviewActive;
         this.band(cardSurf, c, lit ? this.P.rowOn : (hov ? this.P.rowHover : this.P.band), isOwned || isViewing);
         if (isOwned && isViewing) {
            cardSurf.rect(c.x + 6, c.y + c.h - 3, c.w - 12, 2, this.P.leaf.l());
            cardSurf.hline(c.x + 6, c.y + c.h - 2, c.w - 12, this.P.leaf.b());
         } else if (isViewing) {
            cardSurf.hline(c.x + 6, c.y + c.h - 2, c.w - 12, this.P.gold.b());
         }

         CloverTexelSurface.Text o = CloverTexelSurface.Text.of("display")
            .align(CloverTexelSurface.Align.CENTRE)
            .colour(lit ? this.P.hi : (hov ? this.P.text : this.P.textDim))
            .shadow(lit ? this.P.ink : null);
         this.cellName(cardSurf, c, e.label(), o);
         String badge = isOwned ? this.tr("race.badge.yours") : (isViewing && this.edit() ? this.tr("race.badge.preview") : null);
         if (badge != null) {
            int bw = measure(badge, "micro", 1) + 8;
            int bx = c.x + c.w - bw - 4;
            int by = c.y + 4;
            cardSurf.rect(bx, by, bw, 9, this.P.ink);
            cardSurf.rect(bx + 1, by + 1, bw - 2, 7, isOwned ? this.P.leaf.d() : this.P.gold.d());
            type(
               cardSurf,
               badge,
               bx + bw / 2.0,
               by + 2,
               CloverTexelSurface.Text.of("micro").tracking(1).align(CloverTexelSurface.Align.CENTRE).colour(isOwned ? this.P.hi : this.P.gold.hOrL())
            );
         }

         this.region(id, c.x, c.y, c.w, c.h);
      }

      this.layers.add(new CustomizeView.Layer("racePreview", 0, rb.cells(), cardSurf, rb.gx(), rb.gy(), rb.gw(), rb.gh(), rb.gw()));

      for (CustomizeView.RaceSwatchGroup g : rb.swatches()) {
         String curId = this.look.get(g.field());
         String rightText = curId != null && this.options(g.field()).contains(curId) ? up(this.tr(g.field() + "." + curId)) : null;
         if ("default".equals(curId)) {
            CustomizeScreenRules.RaceSwatch rs = CustomizeScreenRules.raceColorSwatch(g.field(), "default", this.raceBaseMark);
            boolean matchesRace = "hatColor".equals(g.field()) && "witch".equals(this.race) || "hornColor".equals(g.field()) && "devil".equals(this.race);
            rightText = matchesRace && rs != null
               ? up(this.tr(g.field() + ".default")) + " (" + up(this.tr(g.field() + "." + rs.resolvedId())) + ")"
               : up(this.tr(g.field() + ".default"));
         }

         this.rule(s, this.content[0], g.y() + 2, this.content[2], this.tr("field." + g.field()), rightText, g.field().equals(this.focus));
         s.vline(g.sepX(), g.y() + 16 + 3, this.swatchHeight - 6, this.P.gold.d());

         for (CustomizeView.Cell cx : g.cells()) {
            String idx = "pick." + cx.id();
            this.swatch(s, cx, cx.option.equals(curId), idx.equals(this.hover));
            this.region(idx, cx.x, cx.y - 2, cx.w, cx.h + 6);
         }
      }

      String var10000;
      if (this.edit() && !this.race.isEmpty() && !"none".equals(this.race)) {
         String var27 = this.race;
         switch (var27) {
            case "witch":
            case "devil":
            case "elf":
            case "dwarf":
            case "human":
               var10000 = "race_note_" + this.race;
               break;
            default:
               var10000 = "race_note_start";
         }
      } else {
         var10000 = "race_note_start";
      }

      String noteKey = var10000;
      List<String> lines = StatSheetPaint.wrapWords(this.tr(noteKey), "text", this.content[2] - 8, null);

      for (int i = 0; i < Math.min(2, lines.size()); i++) {
         type(
            s,
            lines.get(i),
            this.content[0] + (this.content[2] >> 1),
            rb.noteY() + i * 10,
            this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textDim)
         );
      }
   }

   private void paintContent(CloverTexelSurface s) {
      this.layers = new ArrayList<>();
      this.grids = new ArrayList<>();
      if (this.inShop()) {
         this.paintShop(s);
      } else if ("race".equals(this.tab)) {
         this.paintRaceTab(s);
      } else {
         for (CustomizeView.Block b : this.blocksOf(this.tabNow())) {
            if (b.field != null) {
               int page = this.pageNow(b.field);
               boolean chip = this.squad.inSquad() && b.field.equals("outfit");
               int chipW = chip ? this.squadRobeChip(s, b.x + b.w, b.y - 6) + 6 : 0;
               this.rule(
                  s,
                  b.x,
                  b.y + 2,
                  b.w - chipW,
                  this.tr("field." + b.field),
                  chip ? null : this.tr("count", this.options(b.field).size()),
                  this.focus.equals(b.field)
               );
               this.layers.add(this.paintPage(b, page, true));
               if (b.field.equals(this.flipField) && this.flipFrom != page) {
                  this.layers.add(this.paintPage(b, this.flipFrom, false));
               }

               this.paintStrip(s, b, page);
               this.grids.add(b);
            }

            for (CustomizeView.Group g : b.groups) {
               String now = this.look.get(g.field);
               this.rule(
                  s,
                  g.x,
                  b.y + 2,
                  g.w,
                  this.tr("field." + g.field),
                  this.options(g.field).contains(now) ? up(this.tr(g.field + "." + now)) : null,
                  this.focus.equals(g.field)
               );

               for (CustomizeView.Cell c : g.cells) {
                  String id = "pick." + c.id();
                  this.swatch(s, c, c.option.equals(now), id.equals(this.hover));
                  this.region(id, c.x, c.y - 2, c.w, c.h + 6);
               }
            }
         }
      }
   }

   private int squadRobeChip(CloverTexelSurface s, int right, int y) {
      String label = this.tr(this.squad.showRobe() ? "squad_robe.on" : "squad_robe.off");
      int w = measure(label, "display", null) + 16;
      int x = right - w;
      boolean busy = this.busy();
      StatSheetPaint.button(s, x, y, w, 17, this.P, busy ? "off" : ("squad_robe".equals(this.hover) ? "hover" : "idle"), label, "display");
      if (!busy) {
         this.region("squad_robe", x, y, w, 17);
      } else {
         this.disabledRegion("squad_robe", x, y, w, 17);
      }

      return w;
   }

   private CloverUiThemes.Tones rarityTones(String rarity) {
      if ("royal".equals(rarity)) {
         return ROYAL_RARITY;
      } else if ("mythical".equals(rarity)) {
         return MYTHICAL_RARITY;
      } else {
         return "epic".equals(rarity) ? EPIC_RARITY : this.P.rarity.getOrDefault(rarity, this.P.rarity.get("common"));
      }
   }

   private void mythicalFrame(CloverTexelSurface s, CustomizeView.Cell c) {
      CloverUiThemes.Tones r = MYTHICAL_RARITY;
      s.hline(c.x, c.y + 1, c.w, r.b());
      s.hline(c.x, c.y + c.h - 2, c.w, r.b());

      for (int dir : new int[]{1, -1}) {
         int cx = dir > 0 ? c.x : c.x + c.w - 1;
         s.vline(cx, c.y + 1, c.h - 2, r.b());
         s.vline(cx + dir, c.y + 6, c.h - 12, r.d());

         for (int dy : new int[]{1, -1}) {
            int cy = dy > 0 ? c.y : c.y + c.h - 1;

            for (int k = 0; k <= 6; k++) {
               int half = 3 - Math.abs(k - 3);
               int row = cy + k * dy;
               s.hline(cx + 3 * dir - half, row, half * 2 + 1, r.d());
               s.px(cx + (3 - half) * dir, row, r.l());
               s.px(cx + (3 + half) * dir, row, r.l());
            }

            s.px(cx + 3 * dir, cy + 3 * dy, r.hOrL());
         }
      }
   }

   private void royalFrame(CloverTexelSurface s, CustomizeView.Cell c) {
      CloverUiThemes.Tones r = ROYAL_RARITY;
      s.hline(c.x + 2, c.y, c.w - 4, r.l());
      s.hline(c.x + 2, c.y + 1, c.w - 4, r.b());
      s.hline(c.x + 2, c.y + c.h - 2, c.w - 4, r.d());
      s.hline(c.x + 2, c.y + c.h - 1, c.w - 4, this.P.gold.b());

      for (int dir : new int[]{1, -1}) {
         int cx = dir > 0 ? c.x : c.x + c.w - 1;
         s.vline(cx, c.y + 2, c.h - 4, dir > 0 ? r.l() : this.P.gold.b());
         s.vline(cx + dir, c.y + 2, c.h - 4, r.b());

         for (int dy : new int[]{1, -1}) {
            int cy = dy > 0 ? c.y : c.y + c.h - 1;

            for (int k = 0; k < 6; k++) {
               s.px(cx + dir * (k + 1), cy + dy, r.l());
               s.px(cx + dir, cy + dy * (k + 1), r.l());
               s.px(cx + dir * (k + 1), cy + dy * (6 - k), this.P.gold.b());
            }

            s.px(cx + 2 * dir, cy + 2 * dy, r.hOrL());
            s.px(cx + 3 * dir, cy + 3 * dy, r.b());
         }
      }
   }

   private void ownedTag(CloverTexelSurface s, CustomizeView.Cell c) {
      type(s, this.st("owned"), c.x + 5, c.y + 6, CloverTexelSurface.Text.of("text").colour(this.P.up).shadow(this.P.ink));
      ManaEssenceIcon.draw(s, c.x + c.w - 15 - 4, c.y + 3, 15);
   }

   private CustomizeView.ShopMetrics shopLayout(String field) {
      int x = this.content[0];
      int y = this.content[1];
      int w = this.content[2];
      int bottom = this.content[3];
      int per = this.perOf(field);
      int gutters = (per - 1) * 8;
      int cw = Math.floorDiv(w - gutters, per) & -2;
      int gw = per * cw + gutters;
      int room = bottom - y - 17 - 74 - 38 - 26 - 18;
      double topPx = this.bodyTopPx(this.wornRaceMark());
      int foot = room < 140 ? 4 : 10;
      int scale = Math.max(1, Math.min((int)Math.floor((room - foot) / topPx), (int)Math.floor(6.0 * cw / 118.0 + 0.12)));
      int img = Math.min(room, (int)Math.ceil(topPx * scale) + foot) & -2;
      int gap = 6 + Math.floorDiv(room - img, 3);
      int ch = img + 74;
      int gy = y + 17 + gap;
      int ay = gy + ch + gap;
      int hy = ay + 38 + gap;
      return new CustomizeView.ShopMetrics(x + (w - gw >> 1), gw, per, cw, img, scale, ch, foot, 0.45, y, gy, ay, hy);
   }

   private List<CustomizeView.Block> shopGrids() {
      boolean ward = this.inShop() && "wardrobe".equals(this.shopView);
      String field = ward ? "wardrobe" : "shop";
      CustomizeView.ShopMetrics a = this.shopLayout(field);
      List<OutfitShop.Item> items = ward ? this.ownedItems() : this.shopOffers;
      List<CustomizeView.Cell> cells = new ArrayList<>();

      for (int i = 0; i < items.size(); i++) {
         OutfitShop.Item item = items.get(i);
         cells.add(
            new CustomizeView.Cell(field, item.kind(), item.id(), CustomizeScreenRules.pageOf(i, a.per), a.x + i % a.per * (a.cw + 8), a.gy, a.cw, a.ch, a.img)
         );
      }

      return List.of(new CustomizeView.Block(field, a.x, a.head, a.w, a.gy, a.ch, CustomizeScreenRules.pageCount(items.size(), a.per), cells, List.of()));
   }

   private CustomizeView.Layer shopPage(CustomizeView.Block b, int page, boolean live) {
      CloverTexelSurface s = new CloverTexelSurface(this.W, this.H);
      List<CustomizeView.Cell> shown = b.cells.stream().filter(cx -> cx.page == page).toList();
      boolean ward = "wardrobe".equals(b.field);

      for (CustomizeView.Cell c : shown) {
         OutfitShop.Item item = this.shopItem(c.option);
         if (item != null) {
            String id = (ward ? "wear." : "offer.") + item.id();
            boolean own = this.owns(item.id());
            boolean worn = own && item.id().equals(this.look.get(c.wears));
            boolean picked = ward ? worn : item.id().equals(this.shopSel);
            boolean hov = id.equals(this.hover);
            this.band(s, c, picked ? this.P.rowOn : (hov ? this.P.rowHover : this.P.band), picked);
            if ("royal".equals(item.rarity())) {
               this.royalFrame(s, c);
            } else if ("mythical".equals(item.rarity())) {
               this.mythicalFrame(s, c);
            }

            if (picked) {
               s.rect(c.x + 6, c.y + c.h - 3, c.w - 12, 2, this.P.leaf.l());
               s.hline(c.x + 6, c.y + c.h - 2, c.w - 12, this.P.leaf.b());
            }

            int mid = c.x + (c.w >> 1);
            int ny = c.y + c.img + 3;
            CustomizeView.OutfitName name = outfitName(this.shopItemName(item.id()), c.w);
            boolean display = "display".equals(name.face);
            int topOff = name.lines.size() > 1 ? (display ? 0 : 2) : (display ? 6 : 7);

            for (int i = 0; i < name.lines.size(); i++) {
               type(
                  s,
                  name.lines.get(i),
                  mid,
                  ny + topOff + i * (display ? 12 : 10),
                  CloverTexelSurface.Text.of(name.face)
                     .tracking(name.tracking)
                     .align(CloverTexelSurface.Align.CENTRE)
                     .colour(picked ? this.P.hi : (hov ? this.P.text : this.P.textDim))
                     .shadow(picked ? this.P.ink : null)
               );
            }

            OutfitHeadwear.Entry piece = OutfitHeadwear.forOutfit(item.id());
            if (piece != null) {
               String line = this.st("includes", this.st("headwear." + piece.id()));
               String face = measure(line, "text", null) <= c.w - 6 ? "text" : "micro";
               type(s, line, mid, ny + 26, CloverTexelSurface.Text.of(face).align(CloverTexelSurface.Align.CENTRE).colour(this.P.gold.l()).shadow(this.P.ink));
            }

            CloverUiThemes.Tones rarityTone = this.rarityTones(item.rarity());
            String rarityLabel = this.st("rarity." + item.rarity());
            int rw = 13 + measure(rarityLabel, "text", 1);
            RaceRollPaint.gem(s, mid - (rw >> 1) + 5, ny + 43, 4, rarityTone, this.P.ink);
            type(s, rarityLabel, mid - (rw >> 1) + 13, ny + 39, CloverTexelSurface.Text.of("text").colour(rarityTone.l()).shadow(this.P.ink).tracking(1));
            int py = ny + 54;
            if (own) {
               String label = this.st(worn ? "worn" : "owned");
               int lw = 10 + measure(label, "display", 1);
               StatSheetPaint.cloverBullet(s, mid - (lw >> 1), py + 2, this.P);
               type(s, label, mid - (lw >> 1) + 10, py, this.disp().colour(this.P.up));
            } else {
               String price = CustomizeScreenRules.groupDigits(item.price());
               int pw = 19 + measure(price, "display", 1);
               ManaEssenceIcon.draw(s, mid - (pw >> 1), py - 3, 15);
               type(s, price, mid - (pw >> 1) + 15 + 4, py, this.disp().colour(this.P.hi));
            }

            if (live) {
               this.region(id, c.x, c.y, c.w, c.h);
            }
         }
      }

      return new CustomizeView.Layer(b.field, page, shown, s, b.x, b.gy, b.w, b.gh, b.w + 8);
   }

   private void priceButton(CloverTexelSurface s, int x, int y, int w, int h, String lookState, int price) {
      int ink = StatSheetPaint.button(s, x, y, w, h, this.P, lookState, "", "display");
      if ("off".equals(lookState)) {
         s.rect(x + 1, y + 1, w - 2, h - 2, this.P.primary.down());
         ink = this.P.textDim;
      }

      String label = this.st("buy");
      String num = CustomizeScreenRules.groupDigits(price);
      int lw = measure(label, "display", 1);
      int tw = lw + 8 + 15 + 4 + measure(num, "display", 1);
      int tx = x + (w - tw >> 1);
      int ty = y + (h - 9 >> 1);
      Integer sh = "off".equals(lookState) ? this.P.ink : null;
      type(s, label, tx, ty, CloverTexelSurface.Text.of("display").tracking(1).colour(ink).shadow(sh));
      ManaEssenceIcon.draw(s, tx + lw + 8, ty - 3, 15);
      type(s, num, tx + lw + 12 + 15, ty, CloverTexelSurface.Text.of("display").tracking(1).colour(ink).shadow(sh));
   }

   private List<CustomizeScreenRules.ShopButton> shopButtons() {
      OutfitShop.Item item = this.shopSel == null ? null : this.shopItem(this.shopSel);
      boolean own = item != null && this.owns(item.id());
      boolean worn = own && item.id().equals(this.look.get(item.kind()));
      long missing = item == null ? 0L : CustomizeScreenRules.missingSeals(item.price(), this.wallet.premium());
      return CustomizeScreenRules.shopButtons(this.shopView, this.shopStep, item == null ? null : item.id(), own, worn, missing, this.shopShown);
   }

   private boolean hasFocusableButton(String id) {
      return this.shopButtons().stream().anyMatch(b -> b.id().equals(id) && !"off".equals(b.look()));
   }

   private String shopAction() {
      return this.shopButtons().stream().filter(b -> b.look().equals("primary")).map(CustomizeScreenRules.ShopButton::id).findFirst().orElse("shopgrid");
   }

   private String actionLabel(String id) {
      return id.equals("shop.store") ? this.lang.tr("blockclover.store.open") : this.st(id.substring(5));
   }

   private static List<CustomizeView.Line> wrapAction(List<CustomizeView.Line> lines, int maxW) {
      List<CustomizeView.Line> wrapped = new ArrayList<>();

      for (CustomizeView.Line line : lines) {
         for (String part : StatSheetPaint.wrapWords(line.text(), "text", maxW, null)) {
            wrapped.add(new CustomizeView.Line(part, line.colour()));
         }
      }

      return wrapped;
   }

   private void paintAction(CloverTexelSurface s, CustomizeView.ShopMetrics a) {
      boolean ward = "wardrobe".equals(this.shopView);
      String id = ward ? null : this.shopSel;
      OutfitShop.Item item = id == null ? null : this.shopItem(id);
      List<CustomizeScreenRules.ShopButton> btns = this.shopButtons();
      int price = item == null ? 0 : item.price();
      long missing = CustomizeScreenRules.missingSeals(price, this.wallet.premium());
      boolean own = item != null && this.owns(item.id());
      List<CustomizeView.Line> lines = new ArrayList<>();
      String title;
      if (ward) {
         title = this.st("wardrobe_hint_title");
         lines.add(new CustomizeView.Line(this.st("wardrobe_hint"), this.P.textDim));
      } else if (CustomizeScreenRules.shelfMoved(this.shopStep)) {
         title = this.st("rolled_title");
         lines.add(
            "rolled".equals(this.shopStep)
               ? new CustomizeView.Line(this.st("rolled"), this.P.gold.l())
               : new CustomizeView.Line(this.st("result." + this.shopStep), this.P.down)
         );
      } else if (item == null) {
         title = this.st("hint_title");
         lines.add(new CustomizeView.Line(this.st("hint"), this.P.textDim));
      } else {
         String itemName = this.shopItemName(item.id());
         title = itemName;
         if ("waiting".equals(this.shopStep)) {
            lines.add(new CustomizeView.Line(this.st("waiting") + ".".repeat(1 + this.dots % 3), this.P.gold.l()));
         } else if ("ask".equals(this.shopStep) && missing == 0L) {
            lines.add(new CustomizeView.Line(this.st("ask", itemName, CustomizeScreenRules.groupDigits(price), this.currencyName()), this.P.hi));
            lines.add(
               new CustomizeView.Line(this.st("ask_note", CustomizeScreenRules.groupDigits(Math.max(0L, this.wallet.premium() - price))), this.P.textDim)
            );
         } else if (CustomizeScreenRules.SHOP_ANSWERS.contains(this.shopStep)) {
            lines.add(new CustomizeView.Line(this.st("result." + this.shopStep, this.currencyName()), "ok".equals(this.shopStep) ? this.P.up : this.P.down));
         } else if (own) {
            lines.add(new CustomizeView.Line(this.st(item.id().equals(this.look.get(item.kind())) ? "equipped" : "own"), this.P.textDim));
         } else if ("no_answer".equals(this.shopStep)) {
            lines.add(new CustomizeView.Line(this.st("no_answer", this.currencyName()), this.P.down));
         } else if (missing == 0L) {
            lines.add(new CustomizeView.Line(this.st("trying"), this.P.textDim));
         }

         if (btns.stream().anyMatch(b -> b.id().equals("shop.store"))) {
            lines.add(new CustomizeView.Line(this.st("poor", CustomizeScreenRules.groupDigits(missing), this.currencyName()), this.P.down));
         }
      }

      int bh = 26;
      int by = a.ay + (38 - bh >> 1);
      int[] widths = new int[btns.size()];
      int totalButtonsWidth = 0;
      int pad = a.w < 400 ? 20 : 28;

      for (int i = 0; i < btns.size(); i++) {
         CustomizeScreenRules.ShopButton b = btns.get(i);
         widths[i] = b.priced()
            ? pad + 28 + measure(this.st("buy") + CustomizeScreenRules.groupDigits(price), "display", 1)
            : pad + measure(this.actionLabel(b.id()), "display", 1);
         totalButtonsWidth += widths[i] + 6;
      }

      int textRight = a.x + a.w - totalButtonsWidth;
      int bx = textRight + 6;

      for (int i = 0; i < btns.size(); i++) {
         CustomizeScreenRules.ShopButton b = btns.get(i);
         int bw = widths[i];
         boolean off = "off".equals(b.look()) || "held".equals(b.look());
         String lit = off ? "off" : (b.id().equals(this.hover) ? ("primary".equals(b.look()) ? "primaryHover" : "hover") : b.look());
         if (b.priced()) {
            this.priceButton(s, bx, by, bw, bh, lit, price);
         } else {
            StatSheetPaint.button(s, bx, by, bw, bh, this.P, lit, this.actionLabel(b.id()), "display");
         }

         if (!"off".equals(b.look())) {
            this.region(b.id(), bx, by, bw, bh);
         } else {
            this.disabledRegion(b.id(), bx, by, bw, bh);
         }

         bx += bw + 6;
      }

      int maxTextW = Math.max(24, textRight - 4 - a.x);
      List<CustomizeView.Line> wrapped = wrapAction(lines, maxTextW);
      if ("ask".equals(this.shopStep) && missing == 0L && wrapped.size() > 3) {
         String remaining = CustomizeScreenRules.groupDigits(Math.max(0L, this.wallet.premium() - price));
         lines.set(1, new CustomizeView.Line(this.st("ask_note_short", remaining), this.P.textDim));
         wrapped = wrapAction(lines, maxTextW);
      }

      int stepY = wrapped.size() > 3 ? 9 : 10;
      int top = a.ay + (24 - wrapped.size() * stepY >> 1);
      boolean display = measure(title, "display", 1) <= maxTextW;
      CloverTexelSurface.Text titleStyle = display ? this.disp() : CloverTexelSurface.Text.of("text").tracking(1).shadow(this.P.textShadow);
      type(s, title, a.x, top, titleStyle.colour(this.P.hi));

      for (int i = 0; i < wrapped.size(); i++) {
         CustomizeView.Line line = wrapped.get(i);
         type(s, line.text(), a.x, top + 14 + i * stepY, this.note().colour(line.colour()));
      }
   }

   private void paintHistory(CloverTexelSurface s, CustomizeView.ShopMetrics a) {
      this.rule(s, a.x, a.hy + 2, a.w, this.st("history"), null, false);
      List<WalletState.Entry> all = this.wallet.history();
      int count = Math.min(3, all.size());
      int col = Math.floorDiv(a.w, 3);
      int y = a.hy + 16;
      if (count == 0) {
         type(s, this.st("history_none"), a.x, y, this.note());
      } else {
         for (int i = 0; i < count; i++) {
            WalletState.Entry e = all.get(all.size() - 1 - i);
            int x = a.x + i * col;
            long amt = e.amount();
            String amountText = amt > 0L ? "+" + CustomizeScreenRules.groupDigits(amt) : (amt < 0L ? CustomizeScreenRules.groupDigits(amt) : "0");
            int amountColour = amt > 0L ? this.P.up : (amt < 0L ? this.P.gold.l() : this.P.textDim);
            int w = type(s, amountText, x, y, CloverTexelSurface.Text.of("text").colour(amountColour).shadow(this.P.ink));
            String maxW = e.kind();

            String subject = switch (maxW) {
               case "purchase", "buy" -> this.shopItemName(e.subject());
               case "grant" -> this.st("history_grant");
               case "take" -> this.st("history_take");
               default -> this.st(amt >= 0L ? "history_grant" : "history_take");
            };
            int maxW = Math.max(8, col - w - 12);
            if (measure(subject, "text", null) <= maxW) {
               type(s, subject, x + w + 5, y, this.note().colour(this.P.textDim));
            } else {
               List<String> parts = StatSheetPaint.wrapWords(subject, "micro", maxW, 1);

               for (int j = 0; j < Math.min(2, parts.size()); j++) {
                  type(s, parts.get(j), x + w + 5, y - 3 + j * 7, CloverTexelSurface.Text.of("micro").tracking(1).colour(this.P.textDim).maxWidth(maxW));
               }
            }
         }
      }
   }

   private void paintShop(CloverTexelSurface s) {
      CustomizeView.ShopMetrics a = this.shopLayout(this.shopView);
      boolean ward = "wardrobe".equals(this.shopView);
      CustomizeView.Block b = this.shopGrids().getFirst();
      String[][] viewPairs = new String[][]{{"shop", this.st("view_shop")}, {"wardrobe", this.st("view_wardrobe")}};
      String timeText = ward ? null : CustomizeScreenRules.countdownText(this.shopSecondsLeft);
      int dw = 0;

      for (int d = 0; d <= 9; d++) {
         dw = Math.max(dw, measure(Integer.toString(d), "display", 1));
      }

      int timeW = 0;
      if (timeText != null) {
         for (int i = 0; i < timeText.length(); i++) {
            timeW += timeText.charAt(i) == ':' ? 5 : dw + 1;
         }
      }

      String countLabel = ward ? this.st("owned_count", this.ownedItems().size()) : this.st("countdown");
      String storeLabel = this.lang.tr("blockclover.store.open");
      int storeW = measure(storeLabel, "text", 1) + 18;
      int rightNeedFull = storeW + 12 + measure(countLabel, "text", null) + (ward ? 0 : timeW + 6);
      String viewFace = "display";
      int viewPad = 14;
      boolean showCountLabel = true;
      int viewsW = measure(viewPairs[0][1], viewFace, 1) + viewPad + measure(viewPairs[1][1], viewFace, 1) + viewPad + 4;
      if (viewsW + 10 + rightNeedFull > a.w) {
         viewFace = "text";
         viewsW = measure(viewPairs[0][1], viewFace, 1) + viewPad + measure(viewPairs[1][1], viewFace, 1) + viewPad + 4;
      }

      if (!ward && viewsW + 10 + rightNeedFull > a.w) {
         showCountLabel = false;
      }

      int vx = a.x;

      for (String[] pair : viewPairs) {
         String rid = "view." + pair[0];
         int w = measure(pair[1], viewFace, 1) + viewPad;
         String state = this.shopView.equals(pair[0]) ? "on" : (rid.equals(this.hover) ? "hover" : "idle");
         StatSheetPaint.button(s, vx, a.head, w, 17, this.P, state, pair[1], viewFace);
         this.region(rid, vx, a.head, w, 17);
         vx += w + 4;
      }

      int storeX = a.x + a.w - storeW;
      StatSheetPaint.button(s, storeX, a.head, storeW, 17, this.P, "shop.web".equals(this.hover) ? "primaryHover" : "primary", storeLabel, "text");
      this.region("shop.web", storeX, a.head, storeW, 17);
      int rightEdge = storeX - 12;
      int ty = a.head + 4;
      if (ward) {
         type(s, countLabel, rightEdge, ty + 1, this.note().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textDim));
      } else {
         int tx = rightEdge;

         for (int i = timeText.length() - 1; i >= 0; i--) {
            char ch = timeText.charAt(i);
            int cw = ch == ':' ? 5 : dw + 1;
            tx -= cw;
            type(
               s,
               String.valueOf(ch),
               tx + (cw >> 1),
               ty,
               CloverTexelSurface.Text.of("display")
                  .tracking(0)
                  .align(CloverTexelSurface.Align.CENTRE)
                  .colour(ch == ':' ? this.P.gold.b() : this.P.hi)
                  .shadow(this.P.textShadow)
            );
         }

         if (showCountLabel) {
            type(s, countLabel, tx - 6, ty + 1, this.note().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textDim));
         }
      }

      if (b.cells.isEmpty()) {
         if (ward) {
            int mid = a.x + (a.w >> 1);
            int cy = a.gy + (a.ch >> 1);
            ManaEssenceIcon.draw(s, mid - 15, cy - 59, 31);
            type(s, this.st("wardrobe_empty"), mid, cy - 8, this.disp().align(CloverTexelSurface.Align.CENTRE).scale(2).tracking(2).colour(this.P.head));
            List<String> lines = StatSheetPaint.wrapWords(this.st("wardrobe_empty_note"), "text", Math.min(300, a.w - 40), null);

            for (int i = 0; i < lines.size(); i++) {
               type(s, lines.get(i), mid, cy + 20 + i * 11, this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textDim));
            }
         } else {
            this.paintAction(s, a);
         }
      } else {
         int page = this.pageNow(b.field);
         this.layers.add(this.shopPage(b, page, true));
         if (b.field.equals(this.flipField) && this.flipFrom != page) {
            this.layers.add(this.shopPage(b, this.flipFrom, false));
         }

         if (ward) {
            this.grids.add(b);
         }

         if (ward && b.pages > 1) {
            CustomizeView.Block stripBlock = new CustomizeView.Block(
               b.field, b.x, b.y, b.w, b.gy, b.gh + 11 + (a.ay - a.gy - a.ch) - 6, b.pages, b.cells, b.groups
            );
            this.paintStrip(s, stripBlock, this.pageNow("wardrobe"));
         } else {
            this.paintAction(s, a);
         }
      }

      this.paintHistory(s, a);
   }

   private void tryItem(String id) {
      if (!id.equals(this.shopSel)) {
         this.hidePreviewPiece = false;
      }

      this.shopSel = id;
      this.shopStep = "view";
      this.shopShown = -1.0;
      this.shopCursor = Math.max(0, this.offerIds().indexOf(id));
      this.dirty = true;
   }

   private void wear(String id, boolean clicked) {
      OutfitShop.Item item = this.shopItem(id);
      if (item != null) {
         boolean hide = "shop".equals(this.shopView) && id.equals(this.shopSel) && this.hidePreviewPiece;
         boolean changed = this.pickQuiet(item.kind(), item.id());
         if (hide && id.equals(this.look.outfit())) {
            this.setLook(OutfitHeadwear.wear(this.look, id, false));
         }

         this.focus = "shopgrid";
         if (changed && clicked) {
            this.emit(CreationSoundRules.Cue.PICK);
         }
      }
   }

   @Nullable
   private OutfitShop.Item clickShop(String id) {
      if (!this.inShop()) {
         return null;
      } else {
         boolean keys = this.keyFocus != null;
         if ("shop.yes".equals(id)) {
            this.shopShown = CustomizeScreenRules.askPressed(this.shopStep, this.shopShown);
         }

         List<CustomizeScreenRules.ShopButton> buttons = this.shopButtons();
         List<String> offers = this.offerIds();
         if (!CustomizeScreenRules.shopAllows(this.shopView, offers, this.wallet.owned(), buttons, id)) {
            return null;
         } else {
            if (id.startsWith("view.")) {
               String nextView = id.substring(5);
               boolean changed = !nextView.equals(this.shopView);
               this.shopView = nextView;
               this.shopSel = null;
               this.shopStep = "view";
               this.shopShown = -1.0;
               this.shopCursor = 0;
               this.pageAt.put("wardrobe", 0);
               this.flipField = null;
               if (changed) {
                  this.emit(CreationSoundRules.Cue.PICK);
               }

               this.dirty = true;
            } else if (id.startsWith("offer.")) {
               String itemId = id.substring(6);
               String nextButton = buttons.stream()
                  .filter(b -> b.look().equals("primary") && !b.id().equals("shop.yes"))
                  .map(CustomizeScreenRules.ShopButton::id)
                  .findFirst()
                  .orElse(null);
               if (keys && "shopgrid".equals(this.keyFocus) && itemId.equals(this.shopSel) && nextButton != null) {
                  this.setKeyFocus(nextButton);
               } else {
                  boolean changed = !itemId.equals(this.shopSel);
                  this.tryItem(itemId);
                  if (changed) {
                     this.emit(CreationSoundRules.Cue.PICK);
                  }
               }
            } else if (id.startsWith("wear.")) {
               this.wear(id.substring(5), true);
            } else if ("shop.buy".equals(id)) {
               this.shopStep = "ask";
               this.shopShown = -1.0;
               if (keys) {
                  this.setKeyFocus("shop.back");
               }

               this.emit(CreationSoundRules.Cue.PICK);
               this.dirty = true;
            } else if ("shop.back".equals(id)) {
               this.shopStep = "view";
               this.shopShown = -1.0;
               if (keys) {
                  this.setKeyFocus(this.shopAction());
               }

               this.dirty = true;
            } else if ("shop.yes".equals(id)) {
               OutfitShop.Item item = this.shopSel == null ? null : this.shopItem(this.shopSel);
               if (item != null) {
                  this.shopStep = "waiting";
                  this.shopShown = -1.0;
                  this.dirty = true;
                  return item;
               }
            } else if ("shop.equip".equals(id) && this.shopSel != null) {
               this.wear(this.shopSel, true);
               this.shopStep = "view";
               this.shopShown = -1.0;
               if (keys) {
                  this.setKeyFocus(this.canConfirm() ? "confirm" : "shopgrid");
               }

               this.dirty = true;
            }

            return null;
         }
      }
   }

   private List<String> shopStops() {
      List<String> stops = new ArrayList<>();
      stops.add("tab");
      stops.add("view.shop");
      stops.add("view.wardrobe");
      stops.add("shop.web");
      if (this.shopCursorId() != null) {
         stops.add("shopgrid");
      }

      for (CustomizeScreenRules.ShopButton b : this.shopButtons()) {
         if (!"off".equals(b.look())) {
            stops.add(b.id());
         }
      }

      if ("wardrobe".equals(this.shopView)) {
         int page = this.pageNow("wardrobe");
         int pages = this.pagesOf("wardrobe");
         if (CustomizeScreenRules.turnPage(page, -1, pages) != page) {
            stops.add("page.wardrobe.-1");
         }

         if (CustomizeScreenRules.turnPage(page, 1, pages) != page) {
            stops.add("page.wardrobe.1");
         }
      }

      if (this.hasHeadwear()) {
         stops.add("headwear");
      }

      stops.add("random");
      stops.add("cancel");
      if (this.canConfirm()) {
         stops.add("confirm");
      }

      return stops;
   }

   private int wardrobeIndex() {
      List<OutfitShop.Item> items = this.ownedItems();
      int at = -1;

      for (int i = 0; i < items.size(); i++) {
         OutfitShop.Item item = items.get(i);
         if (item.id().equals(this.look.get(item.kind()))) {
            at = i;
            break;
         }
      }

      int page = this.pageNow("wardrobe");
      return at >= 0 && CustomizeScreenRules.pageOf(at, 4) == page ? at : page * 4;
   }

   @Nullable
   private String shopCursorId() {
      if (!"wardrobe".equals(this.shopView)) {
         return this.shopOffers.isEmpty() ? null : "offer." + this.shopOffers.get(Math.min(this.shopCursor, this.shopOffers.size() - 1)).id();
      } else {
         List<OutfitShop.Item> items = this.ownedItems();
         int idx = this.wardrobeIndex();
         return idx >= 0 && idx < items.size() ? "wear." + items.get(idx).id() : null;
      }
   }

   private void shopStep(int dx) {
      if ("wardrobe".equals(this.shopView)) {
         List<OutfitShop.Item> items = this.ownedItems();
         if (items.isEmpty()) {
            return;
         }

         int i = Math.min(this.wardrobeIndex(), items.size() - 1);
         OutfitShop.Item cur = items.get(i);
         int to = cur.id().equals(this.look.get(cur.kind())) ? Math.max(0, Math.min(items.size() - 1, i + dx)) : i;
         this.showPage("wardrobe", CustomizeScreenRules.pageOf(to, 4), true);
         this.wear(items.get(to).id(), false);
      } else if (!this.shopOffers.isEmpty() && !"ask".equals(this.shopStep)) {
         int i = Math.min(this.shopCursor, this.shopOffers.size() - 1);
         int to = this.shopSel != null ? Math.max(0, Math.min(this.shopOffers.size() - 1, i + dx)) : i;
         String nextId = this.shopOffers.get(to).id();
         this.tryItem(nextId);
      }

      this.dirty = true;
   }

   private void paintFooter(CloverTexelSurface s) {
      int x = this.right[0] + this.right[2] - 12 - 132;
      int y = this.H - 50;
      boolean ok = this.canConfirm();
      StatSheetPaint.button(s, x, y, 132, 30, this.P, !ok ? "off" : ("confirm".equals(this.hover) ? "primaryHover" : "primary"), this.tr("confirm"), "display");
      if (ok) {
         this.region("confirm", x, y, 132, 30);
      } else {
         this.disabledRegion("confirm", x, y, 132, 30);
      }

      int textX = this.right[0] + 12;
      String help = this.inShop() ? this.st("help") : ("race".equals(this.tab) ? this.tr("help_race") : this.tr(this.edit() ? "help_edit" : "help_start"));
      List<String> lines = StatSheetPaint.wrapWords(help, "text", x - 8 - textX, null);

      for (int i = 0; i < lines.size(); i++) {
         type(s, lines.get(i), textX, y + Math.floorDiv(30 - lines.size() * 9, 2) + i * 9, this.note().colour(this.P.textDim));
      }

      if (this.hasHeadwear() && this.tryOn() != null) {
         type(s, this.st("trying_short"), this.cx, this.H - 33, this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.gold.l()).shadow(this.P.ink));
      } else {
         String[][] keys = new String[][]{{"TAB", this.tr("key_focus")}, {"ENTER", this.tr("key_use")}, {"A D", this.tr("key_turn")}};
         int hintsWidth = -8;

         for (String[] key : keys) {
            hintsWidth += measure(key[0], "text", null) + 12 + measure(key[1], "text", null) + 8;
         }

         int hx = this.cx - (hintsWidth >> 1);

         for (String[] key : keys) {
            int kw = measure(key[0], "text", null) + 8;
            RaceRollPaint.keycap(s, hx, this.H - 35, kw, key[0], this.P);
            hx += kw + 4;
            hx += type(s, key[1], hx, this.H - 33, this.note()) + 8;
         }
      }
   }

   static {
      CELLS = Map.of(
         "hair",
         new CustomizeView.Cells(4, 2, 118, 112, 7, 28.2, -1, HAIR_FRAMES.yaw, 0, 0),
         "face",
         new CustomizeView.Cells(4, 2, 118, 112, 9, 27.6, -1, 0.3, 0, 0),
         "clothing",
         new CustomizeView.Cells(4, 1, 118, 228, 6, 0.0, 10, 0.45, 0, 0)
      );
   }

   private record Block(
      @Nullable String field, int x, int y, int w, int gy, int gh, int pages, List<CustomizeView.Cell> cells, List<CustomizeView.Group> groups
   ) {
   }

   public record Cell(String field, String wears, String option, int page, int x, int y, int w, int h, int img) {
      Cell(String field, String option, int page, int x, int y, int w, int h, int img) {
         this(field, field, option, page, x, y, w, h, img);
      }

      public String id() {
         return this.field + "." + this.option;
      }
   }

   private record Cells(int cols, int lines, int leastW, int leastH, int k, double cy, int foot, double yaw, int w, int img) {
      int per() {
         return this.cols * this.lines;
      }
   }

   public record Framing(int w, int h, double ppb, double cy, double yaw) {
   }

   private record Group(String field, int x, int w, List<CustomizeView.Cell> cells) {
   }

   private record HairFrames(double yaw, Map<String, CustomizeScreenRules.HairBounds> styles, Map<String, CustomizeScreenRules.HairBounds> marks) {
      static CustomizeView.HairFrames load() {
         String file = "/blockclover/customize_hair_frames.json";

         try {
            CustomizeView.HairFrames var2;
            try (InputStreamReader input = new InputStreamReader(
                  Objects.requireNonNull(CustomizeView.class.getResourceAsStream(file), file), StandardCharsets.UTF_8
               )) {
               var2 = (CustomizeView.HairFrames)new Gson().fromJson(input, CustomizeView.HairFrames.class);
            }

            return var2;
         } catch (IOException var6) {
            throw new IllegalStateException("Could not read " + file, var6);
         }
      }
   }

   public record Layer(String field, int page, List<CustomizeView.Cell> cells, CloverTexelSurface surface, int x, int y, int w, int h, int span) {
   }

   private record Line(String text, int colour) {
   }

   private record OutfitName(String face, int tracking, List<String> lines) {
   }

   record OutfitsTab(int x, int y, String label, int tracking, boolean hover, boolean on, CloverTexelSurface surface) {
   }

   private record RaceLayout(int y0, int gx, int gw, int gy, int gh, List<CustomizeView.Cell> cells, List<CustomizeView.RaceSwatchGroup> swatches, int noteY) {
   }

   private record RacePreviewEntry(String id, String label, String mark) {
   }

   private record RaceSwatchGroup(String field, int y, int x, int w, int sepX, List<CustomizeView.Cell> cells) {
   }

   private record ShopMetrics(int x, int w, int per, int cw, int img, int k, int ch, int foot, double yaw, int head, int gy, int ay, int hy) {
   }

   public record Want(CustomizeView.Cell cell, CloverAppearance look, boolean shown) {
   }
}
