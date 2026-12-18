package com.blockclover.client.loot;

import com.blockclover.client.quest.ProgressCues;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketCompare;
import com.blockclover.network.EquipTrinketPayload;
import com.blockclover.network.LootRevealPayload;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class LootRevealScreen extends Screen {
   private static final CloverUiTexture PLATE = new CloverUiTexture("loot_reveal_plate");
   private static final CloverUiTexture CARDS = new CloverUiTexture("loot_reveal_cards");
   private static final long BURST_MS = Math.round(800.0);
   private static final int SCRIM = 591621;
   @Nullable
   private static StatSheetPaint.Pal pal;
   private final ClientLoot.Reveal reveal;
   private final long opened = Util.getMillis();
   private final Set<Integer> held = new HashSet<>();
   private List<LootRevealPaint.Item> items = List.of();
   @Nullable
   private LootRevealPaint.Layout layout;
   private int[] drawn = new int[4];
   private int originX;
   private int originY;
   private boolean skipped;
   @Nullable
   private List<LootPopupRules.Item> paintedWorn;
   @Nullable
   private Object paintedPlate;
   @Nullable
   private Object paintedCards;
   @Nullable
   private String hovered;
   @Nullable
   private String keyFocus;

   private LootRevealScreen(ClientLoot.Reveal reveal) {
      super(Component.translatable("blockclover.loot.popup.title"));
      this.reveal = reveal;
   }

   static void showPending(Minecraft mc) {
      ClientLoot.Reveal next = ClientLoot.PENDING.peekFirst();
      if (next != null && mc.gui.screen() == null && QuestClientModel.dialogue() == null && mc.player != null && mc.player.isAlive()) {
         if (!next.payload().chest() || Util.getMillis() - next.received() >= BURST_MS) {
            ClientLoot.PENDING.removeFirst();
            if (!next.payload().pieces().isEmpty()) {
               mc.gui.setScreen(new LootRevealScreen(next));
               ProgressCues.request("receipt");
            }
         }
      }
   }

   @Nullable
   public static LootRevealScreen current() {
      return Minecraft.getInstance().gui.screen() instanceof LootRevealScreen s ? s : null;
   }

   public List<LootRevealPayload.Piece> pieces() {
      return this.reveal.payload().pieces();
   }

   public int[] drawn() {
      return (int[])this.drawn.clone();
   }

   public long[] openDelay() {
      return new long[]{this.opened - this.reveal.received(), BURST_MS};
   }

   public boolean showing() {
      return this.time() >= LootRevealPaint.arrivedAt(this.pieces().size(), QuestHud.reducedMotion());
   }

   public boolean guarded() {
      return (Util.getMillis() - this.opened) / 1000.0 < 0.5;
   }

   @Nullable
   public double[] controlCentre(String id) {
      CloverTexelFrame f = QuestHud.frame();

      for (LootRevealPaint.Control c : this.live()) {
         if (c.id().equals(id)) {
            return new double[]{(this.originX + (c.x() + c.w() / 2.0) * f.t()) / f.guiScale(), (this.originY + (c.y() + c.h() / 2.0) * f.t()) / f.guiScale()};
         }
      }

      return null;
   }

   public void equip(int index) {
      if (index >= 0 && index < this.pieces().size()) {
         LootRevealPayload.Piece piece = this.pieces().get(index);
         LootRules.Base base = LootRules.findBase(LootRules.data(), piece.base());
         if (base != null) {
            StatSheetSounds.play("equip");
            ClientPacketDistributor.sendToServer(new EquipTrinketPayload(base.slot(), piece.id()), new CustomPacketPayload[0]);
         }
      }
   }

   public void viewCollection() {
      CloverStatSheetScreen.openCollection();
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      this.minecraft.gui.setScreen(null);
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
   }

   public void added() {
      super.added();
      this.held.clear();
      long window = Minecraft.getInstance().getWindow().handle();
      Key inventory = Minecraft.getInstance().options.keyInventory.getKey();
      List<Integer> keys = new ArrayList<>(List.of(256, 258, 257, 335, 32));
      if (inventory.getType() == Type.KEYSYM && inventory.getValue() > 0) {
         keys.add(inventory.getValue());
      }

      for (int key : keys) {
         if (GLFW.glfwGetKey(window, key) == 1) {
            this.held.add(key);
         }
      }
   }

   public void removed() {
      PLATE.retire();
      CARDS.retire();
      this.paintedPlate = this.paintedCards = null;
   }

   private double time() {
      return this.skipped ? Double.POSITIVE_INFINITY : (Util.getMillis() - this.opened) / 1000.0;
   }

   private static String tr(String key, Object... args) {
      return Component.translatable(key, args).getString();
   }

   private static StatSheetPaint.Pal pal() {
      if (pal == null) {
         pal = new StatSheetPaint.Pal(CloverUiThemes.grimoire());
      }

      return pal;
   }

   private LootRevealPaint.Words words() {
      String pool = this.reveal.payload().pool();
      String title = !pool.equals("event") && !pool.startsWith("event_") ? "blockclover.loot.popup.title" : "blockclover.loot.event.title";
      String bonus = pool.startsWith("event_") ? tr("blockclover.loot.event." + pool.substring(6)) : "";
      return new LootRevealPaint.Words(
         tr(title),
         tr("blockclover.loot.popup.collection"),
         tr("blockclover.loot.popup.close"),
         tr("blockclover.screen.loot_reveal.hint.before"),
         tr("blockclover.screen.loot_reveal.hint.after"),
         tr("blockclover.screen.loot_reveal.key.esc"),
         bonus,
         tr("blockclover.loot.event.destination"),
         this.scrollRows()
      );
   }

   private List<LootRevealPaint.ScrollRow> scrollRows() {
      List<LootRevealPaint.ScrollRow> out = new ArrayList<>();

      for (LootRevealPayload.Scroll scroll : this.reveal.payload().scrolls()) {
         out.add(
            new LootRevealPaint.ScrollRow(
               scroll.id(), tr("relic.blockclover." + scroll.id()), tr(scroll.waiting() ? "blockclover.loot.scroll.waiting" : "blockclover.relic.stored.title")
            )
         );
      }

      return out;
   }

   private List<LootPopupRules.Item> worn() {
      List<LootPopupRules.Item> out = new ArrayList<>();
      if (this.minecraft != null && this.minecraft.player != null) {
         RoadTrinkets.Collection collection = RoadTrinkets.of(this.minecraft.player);

         for (String slot : RoadTrinkets.SLOTS) {
            RoadTrinkets.Owned o = collection.piece(collection.worn().get(slot));
            if (o != null) {
               out.add(new LootPopupRules.Item(o.id(), o.base(), o.rarity()));
            }
         }

         return out;
      } else {
         return out;
      }
   }

   private void describe(List<LootPopupRules.Item> worn) {
      LootRules.Data d = LootRules.data();
      LootRules.Wearer wearer = RoadTrinkets.wearer(this.minecraft.player);
      List<LootRevealPaint.Item> out = new ArrayList<>();

      for (LootRevealPayload.Piece p : this.pieces()) {
         LootPopupRules.Item piece = new LootPopupRules.Item(p.id(), p.base(), p.rarity());
         String pool = this.reveal.payload().pool();
         LootPopupRules.Card card = LootPopupRules.describe(
            d, wearer, pool.startsWith("event_") ? "event" : pool, worn, this.reveal.ownedBefore(), piece, LootRevealScreen::tr
         );
         TrinketCompare.Compare compare = TrinketCompare.compare(d, LootRevealScreen::tr, wearer, worn, piece);
         LootRules.Rarity rarity = LootRules.findRarity(d, card.tier());
         CloverUiThemes.Tones tones = rarity == null
            ? pal().goldDim
            : StatSheetPaint.tones(rarity.tone("d"), rarity.tone("b"), rarity.tone("l"), rarity.tone("h"));
         boolean bound = card.base().isBound();
         out.add(
            new LootRevealPaint.Item(
               p.base(),
               LootRules.rarityOrder(d, card.tier()),
               tones,
               card.name(),
               card.tierName(),
               card.tagText(),
               card.tag() == LootPopupRules.Tag.UPGRADE,
               bound ? card.plate() : null,
               bound,
               card.action() == LootPopupRules.Action.WORN,
               card.meta(),
               card.fits(),
               card.fit(),
               new LootRevealPaint.Swap(compare.state(), compare.deltas(), compare.note(), compare.swapTitle()),
               card.action() == LootPopupRules.Action.EQUIP,
               card.actionText(),
               card.action().tone
            )
         );
      }

      this.items = out;
   }

   private List<LootRevealPaint.Control> live() {
      return this.layout != null && this.showing() ? this.layout.controls() : List.of();
   }

   @Nullable
   private String hit(double mx, double my) {
      CloverTexelFrame f = QuestHud.frame();
      int x = f.mouseTexel(mx, this.originX);
      int y = f.mouseTexel(my, this.originY);

      for (LootRevealPaint.Control c : this.live()) {
         if (x >= c.x() && x < c.x() + c.w() && y >= c.y() && y < c.y() + c.h()) {
            return c.id();
         }
      }

      return null;
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
      if (this.minecraft.player == null) {
         this.onClose();
      } else {
         CloverTexelFrame f = QuestHud.frame();
         List<LootPopupRules.Item> worn = this.worn();
         if (!worn.equals(this.paintedWorn)) {
            this.describe(worn);
            this.paintedWorn = worn;
            this.paintedPlate = this.paintedCards = null;
         }

         LootRevealPaint.Words words = this.words();
         LootRevealPaint.Layout L = this.layout = LootRevealPaint.layout(f.rows(), this.items, words);
         this.originX = f.centreX(L.w()) - L.ox() * f.t();
         this.originY = f.centreY(L.h()) - L.oy() * f.t();
         if (this.keyFocus != null && this.live().stream().noneMatch(c -> c.id().equals(this.keyFocus))) {
            this.keyFocus = null;
         }

         this.hovered = this.hit(mx, my);
         String focus = this.keyFocus != null ? this.keyFocus : this.hovered;
         boolean hint = !this.guarded();
         Object plateKey = List.of(f.rows(), words, hint, focus != null && !focus.startsWith("equip") ? focus : "");
         if (!plateKey.equals(this.paintedPlate) || PLATE.id() == null) {
            CloverTexelSurface s = new CloverTexelSurface(L.sw(), L.sh());
            LootRevealPaint.paintPlate(s, L, this.items, pal(), words, focus, hint);
            PLATE.upload(s);
            this.paintedPlate = plateKey;
         }

         int h = L.card().h();
         int w = 196;
         Object cardsKey = List.of(L.card(), focus != null && focus.startsWith("equip") ? focus : "");
         if (!cardsKey.equals(this.paintedCards) || CARDS.id() == null) {
            CloverTexelSurface s = new CloverTexelSurface(w, h * this.items.size());

            for (int i = 0; i < this.items.size(); i++) {
               LootRevealPaint.paintCard(s, 0, i * h, this.items.get(i), L.card(), pal(), ("equip" + i).equals(focus));
            }

            CARDS.upload(s);
            this.paintedCards = cardsKey;
         }

         this.drawn = new int[]{this.originX + L.ox() * f.t(), this.originY + L.oy() * f.t(), L.w() * f.t(), L.h() * f.t()};
         boolean reduced = QuestHud.reducedMotion();
         double t = this.time();
         double in = LootRevealPaint.plateArrival(t, reduced);
         g.fill(0, 0, this.width, this.height, (int)Math.round(0.42 * in * 255.0) << 24 | 591621);
         f.push(g.pose(), this.originX, this.originY);
         PLATE.draw(g, 0, 0, 0, 0, L.sw(), L.sh(), (int)Math.round(in * 255.0) << 24 | 16777215);

         for (int i = 0; i < this.items.size(); i++) {
            double[] a = LootRevealPaint.arrival(i, t, reduced);
            int alpha = (int)Math.round(a[0] * 255.0);
            if (alpha > 0) {
               CARDS.draw(g, L.slots().get(i)[0], L.slots().get(i)[1] + (int)a[1], 0, i * h, w, h, alpha << 24 | 16777215);
            }
         }

         g.pose().popMatrix();
      }
   }

   private void activate(String id) {
      if (id.equals("close")) {
         this.onClose();
      } else if (id.equals("collection")) {
         this.viewCollection();
      } else if (id.startsWith("equip")) {
         this.equip(Integer.parseInt(id.substring(5)));
      }
   }

   public boolean keyPressed(KeyEvent key) {
      if (!this.held.add(key.key()) || this.guarded()) {
         return true;
      } else if (key.isEscape()) {
         this.onClose();
         return true;
      } else if (key.key() == 258) {
         List<LootRevealPaint.Control> live = this.live();
         if (!live.isEmpty()) {
            int at = -1;
            int n = live.size();

            for (int i = 0; i < n; i++) {
               if (live.get(i).id().equals(this.keyFocus)) {
                  at = i;
               }
            }

            this.keyFocus = live.get(at < 0 ? (key.hasShiftDown() ? n - 1 : 0) : (at + (key.hasShiftDown() ? n - 1 : 1)) % n).id();
         }

         return true;
      } else {
         boolean enter = key.key() == 257 || key.key() == 335 || key.key() == 32;
         if (!enter && !this.minecraft.options.keyInventory.matches(key)) {
            return false;
         } else {
            if (!this.showing()) {
               this.skipped = true;
            } else if (enter) {
               this.activate(Objects.requireNonNullElse(this.keyFocus, "collection"));
            } else {
               this.viewCollection();
            }

            return true;
         }
      }
   }

   public boolean keyReleased(KeyEvent key) {
      this.held.remove(key.key());
      return super.keyReleased(key);
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0 || this.guarded() || this.layout == null) {
         return true;
      } else if (!this.showing()) {
         this.skipped = true;
         return true;
      } else {
         String id = this.hit(event.x(), event.y());
         if (id != null) {
            this.activate(id);
         } else {
            this.onClose();
         }

         return true;
      }
   }
}
