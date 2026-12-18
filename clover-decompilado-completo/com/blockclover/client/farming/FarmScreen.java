package com.blockclover.client.farming;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.FoodCooldowns;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.platform.Window;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

public final class FarmScreen extends Screen {
   private final Map<String, FarmScreen.Control> controls = new LinkedHashMap<>();
   private String note = "";
   private int hovered = -1;
   private int[] pockets;
   private int selected;
   private int r;
   private int t;
   private int rw;
   private int sheetW;
   private int sheetH;
   private int scroll;
   private int maxScroll;
   private float scale;
   private float originX;
   private float originY;
   private CloverTexelFrame layoutFrame;
   private boolean narrow;
   private boolean awaiting;
   private boolean dismissed;
   private boolean lastNear;
   private boolean lastCanEat;
   private long sentAt;
   private FarmStatePayload state;
   private String hoverControl;

   public FarmScreen(FarmStatePayload state) {
      super(FarmPaint.words("basket.title"));
      this.state = state;
      this.pockets = state.asBasket().pockets();
      this.selectOccupied();
   }

   public int selectedSlot() {
      return this.pockets[this.selected];
   }

   private void selectOccupied() {
      if (this.selectedSlot() < 0) {
         int start = this.selected < FarmCatalog.SECTION_SLOTS ? 0 : FarmCatalog.SECTION_SLOTS;

         for (int i = this.selected - 1; i >= start; i--) {
            if (this.pockets[i] >= 0) {
               this.selected = i;
               return;
            }
         }

         this.selected = this.pockets[0] < 0 && !this.state.slots().isEmpty() ? FarmCatalog.SECTION_SLOTS : 0;
      }
   }

   public CloverTexelFrame layoutFrame() {
      return this.layoutFrame;
   }

   public boolean hasControl(String id) {
      return this.controls.containsKey(id);
   }

   public boolean press(String id) {
      FarmScreen.Control c = this.controls.get(id);
      if (c != null && c.button.active) {
         c.button.onPress(new KeyEvent(257, 0, 0));
         return true;
      } else {
         return false;
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   protected void init() {
      Window window = this.minecraft.getWindow();
      CloverTexelFrame f = CloverTexelFrame.menu(window);
      this.layoutFrame = f;
      int pixelsW = f.width();
      int pixelsH = f.height();
      int gui = f.guiScale();
      this.narrow = pixelsW < 530;
      this.hovered = -1;
      this.sheetW = this.narrow ? 286 : 520;
      this.sheetH = this.narrow ? 592 : 301;
      int texel = f.t();
      this.scale = (float)texel / gui;
      this.maxScroll = Math.max(0, this.sheetH - (pixelsH - 4) / texel);
      this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll);
      this.originX = (float)f.centreX(this.sheetW) / gui;
      this.originY = (float)(this.maxScroll > 0 ? 2 : f.centreY(this.sheetH)) / gui - this.scroll * this.scale;
      this.r = this.narrow ? 7 : 291;
      this.t = this.narrow ? 302 : 8;
      this.rw = this.narrow ? 270 : 216;
      this.refresh();
   }

   private void syncLayout() {
      if (this.minecraft != null) {
         CloverTexelFrame now = CloverTexelFrame.menu(this.minecraft.getWindow());
         if (!now.equals(this.layoutFrame)) {
            this.init();
         }
      }
   }

   public boolean mouseScrolled(double x, double y, double dx, double dy) {
      if (this.maxScroll <= 0) {
         return super.mouseScrolled(x, y, dx, dy);
      } else {
         this.scroll = Mth.clamp(this.scroll - (int)Math.signum(dy) * 32, 0, this.maxScroll);
         this.init();
         return true;
      }
   }

   void receive(FarmStatePayload next) {
      this.state = next;
      this.pockets = next.asBasket().pockets();
      this.awaiting = false;
      this.note = next.notice();
      if (this.note.startsWith("ate|") || this.note.equals("dropped") || this.note.equals("received")) {
         this.selectOccupied();
      }

      if (this.width > 0) {
         this.refresh();
      }
   }

   private void request(String action, String value, int slot) {
      this.awaiting = true;
      this.sentAt = this.minecraft.level.getGameTime();
      ClientFarming.send(action, value, slot);
   }

   void dismiss() {
      this.dismissed = true;
      this.minecraft.gui.setScreen(null);
   }

   public void removed() {
      if (!this.dismissed) {
         ClientFarming.send("close", "", -1);
      }

      this.dismissed = true;
      super.removed();
   }

   public void tick() {
      super.tick();
      if (this.minecraft.player != null && this.minecraft.level != null) {
         long tick = this.minecraft.level.getGameTime();
         if (this.awaiting && tick - this.sentAt >= 60L) {
            this.awaiting = false;
            this.note = "stale";
            this.refresh();
         } else if (tick % 5L == 0L && (this.lastNear != this.canOffer() || this.lastCanEat != this.canEat(this.selectedItem()))) {
            this.refresh();
         }
      } else {
         this.dismiss();
      }
   }

   private boolean canOffer() {
      LocalPlayer player = this.minecraft.player;
      return player != null && this.minecraft.level != null
         ? !this.minecraft.level.getEntitiesOfClass(Player.class, player.getBoundingBox().inflate(5.3), p -> CloverFarming.canOfferTo(player, p)).isEmpty()
         : false;
   }

   private boolean canEat(String id) {
      FarmCatalog.Item item = FarmCatalog.items().get(id);
      LocalPlayer p = this.minecraft.player;
      return p != null
         && item != null
         && !item.kind().equals("ingredient")
         && (p.getFoodData().getFoodLevel() < 20 || item.healing() > 0.0F && p.getHealth() < p.getMaxHealth())
         && FoodCooldowns.secondsLeft(p, id) == 0;
   }

   private FarmBasket.Slot selectedSlotData() {
      return this.selectedSlot() < 0 ? null : this.state.slots().get(this.selectedSlot());
   }

   private String selectedItem() {
      FarmBasket.Slot slot = this.selectedSlotData();
      return slot == null ? "" : slot.item();
   }

   private void refresh() {
      String focused = this.controls.entrySet().stream().filter(e -> e.getValue().button == this.getFocused()).map(Entry::getKey).findFirst().orElse("");
      this.clearWidgets();
      this.clearFocus();
      this.controls.clear();
      this.lastNear = this.canOffer();
      this.lastCanEat = this.canEat(this.selectedItem());
      this.basketControls();
      this.chip("close", FarmPaint.words("control.close"), this.r + this.rw - 21, this.t + 7, 13, 13, true, false, true);
      if (this.controls.containsKey(focused) && this.controls.get(focused).button.active) {
         this.setFocused(this.controls.get(focused).button);
      }
   }

   private void chip(String id, Component message, int x, int y, int w, int h, boolean enabled, boolean primary, boolean painted) {
      int left = Math.round(this.originX + x * this.scale);
      int top = Math.round(this.originY + y * this.scale);
      Button button = Button.builder(message, b -> this.activate(id))
         .bounds(
            left, top, Math.max(1, Math.round(this.originX + (x + w) * this.scale) - left), Math.max(1, Math.round(this.originY + (y + h) * this.scale) - top)
         )
         .build();
      button.active = enabled;
      this.controls.put(id, new FarmScreen.Control((Button)this.addWidget(button), x, y, w, h, painted, primary));
   }

   private void action(String id, String label, int x, int y, int w, int h, boolean enabled, boolean primary) {
      this.chip(id, FarmPaint.words(label), x, y, w, h, enabled && !this.awaiting, primary, true);
   }

   private void basketControls() {
      for (int i = 0; i < FarmCatalog.CAPACITY; i++) {
         int row = i / FarmCatalog.SECTION_SLOTS;
         int column = i % FarmCatalog.SECTION_SLOTS;
         FarmBasket.Slot slot = this.pockets[i] < 0 ? null : this.state.slots().get(this.pockets[i]);
         Component label = slot == null
            ? FarmPaint.words("access.place", column + 1)
            : FarmPaint.words("access.portion_stack", FarmPaint.item(slot.item()), slot.count(), FarmCatalog.MAX_STACK, column + 1);
         Component section = FarmPaint.words(row == 0 ? "basket.ingredients" : "basket.food");
         this.chip("slot-" + i, section.copy().append(" ").append(label), 21 + column * 41, 94 + row * 81, 38, 53, true, false, false);
      }

      int x = this.r + 14;
      int y = this.t + 238;
      int w = (this.rw - 34) / 2;
      if (!this.state.offerItem().isEmpty()) {
         if (this.state.incoming()) {
            this.action("accept", "basket.accept", x, y, w, 22, this.state.roomFor(this.state.offerItem()) > 0, true);
            this.action("decline", "basket.decline", this.r + this.rw / 2 + 2, y, w, 22, true, false);
         } else {
            this.action("decline", "basket.withdraw", x, y, this.rw - 28, 22, true, false);
         }
      } else if (!this.selectedItem().isEmpty()) {
         FarmCatalog.Item food = FarmCatalog.items().get(this.selectedItem());
         int third = (this.rw - 38) / 3;
         if (food != null && !food.kind().equals("ingredient")) {
            this.action("eat", food.kind().equals("drink") ? "basket.drink" : "basket.eat", x, y, third, 22, this.lastCanEat, true);
            this.action("offer", "basket.offer", x + 5 + third, y, third, 22, this.lastNear, false);
         } else {
            this.action("offer", "basket.offer_portion", x, y, 2 * third + 5, 22, this.lastNear, true);
         }

         this.action("drop", "basket.drop", x + 2 * (third + 5), y, third, 22, true, false);
      }

      if (this.minecraft.player != null
         && this.minecraft.level != null
         && this.minecraft.level.dimension() == HageWorld.LEVEL
         && CloverServerConfig.farmingEnabled()
         && (FarmGuide.active() || !this.state.slots().isEmpty() || ClientFarming.nearby != null)
         && FarmSites.STAND.distanceToSqr(this.minecraft.player.position()) > 16.0) {
         this.chip("guide", FarmPaint.words(FarmGuide.active() ? "guide.stop" : "guide.find"), 64, 271, 157, 15, true, false, true);
      }
   }

   private void activate(String id) {
      this.note = "";
      if (id.equals("close")) {
         this.onClose();
      } else if (id.startsWith("slot-")) {
         this.selected = Integer.parseInt(id.substring(5));
         this.refresh();
      } else if (id.equals("guide")) {
         if (FarmGuide.active()) {
            FarmGuide.stop();
         } else {
            FarmGuide.start(this.minecraft.player.position());
         }

         this.onClose();
      } else {
         String value = "";
         int slot = -1;
         switch (id) {
            case "eat":
            case "offer":
            case "drop":
            case "drop_all":
               value = this.selectedItem();
               slot = this.selectedSlot();
            default:
               this.request(id, value, slot);
               this.refresh();
         }
      }
   }

   public void mouseMoved(double mx, double my) {
      this.syncLayout();
      this.hovered = -1;
      int px = (int)Math.floor((mx - this.originX) / this.scale);
      int py = (int)Math.floor((my - this.originY) / this.scale);

      for (int i = 0; i < this.pockets.length; i++) {
         if (inside(this.controls.get("slot-" + i), px, py)) {
            this.hovered = i;
         }
      }

      String next = null;

      for (Entry<String, FarmScreen.Control> entry : this.controls.entrySet()) {
         if (entry.getValue().button.active && inside(entry.getValue(), px, py)) {
            next = entry.getKey();
            break;
         }
      }

      StatSheetSounds.hover(this.hoverControl, next);
      this.hoverControl = next;
   }

   public boolean keyPressed(KeyEvent e) {
      if (ClientFarming.BASKET.matches(e)) {
         if (CloverPressGate.pressed(ClientFarming.BASKET, e)) {
            this.onClose();
         }

         return true;
      } else if (this.minecraft.options.keyDrop.matches(e)) {
         if (this.hovered >= 0) {
            if (this.pockets[this.hovered] < 0) {
               return true;
            }

            this.selected = this.hovered;
         }

         if (!this.awaiting && !this.selectedItem().isEmpty()) {
            this.activate(e.hasControlDown() ? "drop_all" : "drop");
         }

         return true;
      } else {
         this.hovered = -1;
         String key = this.controls.entrySet().stream().filter(entry -> entry.getValue().button == this.getFocused()).map(Entry::getKey).findFirst().orElse("");
         int dx = e.key() == 263 ? -1 : (e.key() == 262 ? 1 : 0);
         int dy = e.key() == 265 ? -1 : (e.key() == 264 ? 1 : 0);
         if ((dx != 0 || dy != 0) && key.startsWith("slot-")) {
            String next = "slot-" + Mth.clamp(Integer.parseInt(key.substring(5)) + dx + FarmCatalog.SECTION_SLOTS * dy, 0, this.pockets.length - 1);
            this.activate(next);
            this.setFocused(this.controls.get(next).button);
            return true;
         } else {
            boolean handled = super.keyPressed(e);
            if (handled && this.maxScroll > 0) {
               FarmScreen.Control c = this.controls.values().stream().filter(control -> control.button == this.getFocused()).findFirst().orElse(null);
               if (c != null && (c.y < this.scroll || c.y + c.h > this.scroll + this.sheetH - this.maxScroll)) {
                  this.scroll = Mth.clamp(c.y - 25, 0, this.maxScroll);
                  this.init();
               }
            }

            return handled;
         }
      }
   }

   public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
      g.fill(0, 0, this.width, this.height, 1714629153);
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
      this.syncLayout();
      g.pose().pushMatrix();
      g.pose().translate(this.originX, this.originY);
      g.pose().scale(this.scale);
      FarmPaint.image(g, "basket" + (this.narrow ? "_narrow" : ""), 0, 0, this.sheetW, this.sheetH);
      int px = (int)Math.floor((mx - this.originX) / this.scale);
      int py = (int)Math.floor((my - this.originY) / this.scale);
      this.drawBasket(g, px, py);

      for (Entry<String, FarmScreen.Control> e : this.controls.entrySet()) {
         FarmScreen.Control c = e.getValue();
         boolean highlight = this.highlighted(c, px, py);
         if (c.painted) {
            boolean enabled = c.button.active;
            int body = !enabled ? -3753835 : (c.primary ? (highlight ? -11635372 : -13083325) : (highlight ? -1385538 : -2372697));
            FarmPaint.bevel(g, c.x, c.y, c.w, c.h, !enabled ? -5201022 : (c.primary ? -13940939 : -7045028), c.primary && enabled ? -9928092 : -1319494, body);
            FarmPaint.centered(
               g,
               (Component)(e.getKey().equals("close") ? Component.literal("x") : c.button.getMessage()),
               FarmPaint.Face.TEXT,
               c.x + c.w / 2,
               c.y + (c.h - 7) / 2,
               !enabled ? -10395824 : (c.primary ? -596035 : -13620448)
            );
         }

         if (c.button.isFocused() && this.minecraft.getLastInputType().isKeyboard()) {
            g.outline(c.x - 1, c.y - 1, c.w + 2, c.h + 2, -668053);
         }
      }

      g.pose().popMatrix();
   }

   private static boolean inside(FarmScreen.Control c, int px, int py) {
      return px >= c.x && px < c.x + c.w && py >= c.y && py < c.y + c.h;
   }

   private boolean highlighted(FarmScreen.Control c, int px, int py) {
      return inside(c, px, py) || c.button.isFocused() && this.minecraft.getLastInputType().isKeyboard();
   }

   private void band(GuiGraphicsExtractor g, Component label, Component summary) {
      g.pose().pushMatrix();
      g.pose().translate(142.0F, 26.0F);
      g.pose().scale(2.0F);
      FarmPaint.centered(g, label, FarmPaint.Face.DISPLAY, 0, 0, -596035);
      g.pose().popMatrix();
      FarmPaint.centered(g, summary, FarmPaint.Face.TEXT, 142, 49, -926551);
   }

   private void tag(GuiGraphicsExtractor g, Component eyebrow, Component title) {
      FarmPaint.line(g, eyebrow, FarmPaint.Face.MICRO, this.r + 15, this.t + 14, -10134200);
      boolean longTitle = this.font.width(FarmPaint.face(title, FarmPaint.Face.DISPLAY)) > this.rw - 28;
      FarmPaint.wrap(g, title, FarmPaint.Face.DISPLAY, this.r + 14, this.t + (longTitle ? 24 : 30), this.rw - 28, 2, 12, -13620448);
   }

   private Component nourishment(FarmCatalog.Item item) {
      return FarmPaint.words("basket.satiety", item.hunger(), FarmPaint.number(item.saturation()));
   }

   private void stackBadge(GuiGraphicsExtractor g, int x, int y, int count) {
      boolean full = count >= FarmCatalog.MAX_STACK;
      int edge = full ? -10861792 : -14404568;
      int body = full ? -3761324 : -13547720;
      int top = full ? -1520253 : -11375788;
      FarmPaint.step(g, x, y, 19, 10, edge, 1);
      g.fill(x + 1, y + 1, x + 18, y + 9, body);
      g.fill(x + 2, y + 1, x + 17, y + 2, top);
      FarmPaint.type(g, Component.literal(count + "/" + FarmCatalog.MAX_STACK), FarmPaint.Face.MICRO, x + 9, y + 3, full ? -13620448 : -596035, 1, 0);
   }

   private void drawBasket(GuiGraphicsExtractor g, int px, int py) {
      this.band(g, FarmPaint.words("basket.title"), FarmPaint.words("basket.count", this.state.totalPortions(), FarmCatalog.MAX_PORTIONS));
      boolean selectedRowFull = false;

      for (int row = 0; row < 2; row++) {
         int start = row * FarmCatalog.SECTION_SLOTS;
         int y = 78 + 81 * row;
         int used = 0;
         int portions = 0;

         for (int i = start; i < start + FarmCatalog.SECTION_SLOTS; i++) {
            FarmScreen.Control c = this.controls.get("slot-" + i);
            FarmPaint.image(g, "pocket_" + (i == this.selected ? "on" : (this.highlighted(c, px, py) ? "hover" : "plain")), c.x, c.y, 39, 55);
            if (this.pockets[i] >= 0) {
               FarmBasket.Slot slot = this.state.slots().get(this.pockets[i]);
               used++;
               portions += slot.count();
               FarmPaint.portion(g, slot.item(), c.x + 3, c.y + 3, 32);
               this.stackBadge(g, c.x + 10, c.y + 35, slot.count());
            } else {
               for (int j = -7; j <= 7; j += 3) {
                  g.fill(c.x + 19 + j, c.y + 26, c.x + 21 + j, c.y + 27, -8878230);
               }
            }
         }

         FarmPaint.line(g, FarmPaint.words(row == 0 ? "basket.ingredients" : "basket.food"), FarmPaint.Face.TEXT, 33, y, -596035);
         FarmPaint.type(g, FarmPaint.words("basket.places", used, FarmCatalog.SECTION_SLOTS), FarmPaint.Face.TEXT, 251, y, -926551, 2, 0);
         if (this.selected / FarmCatalog.SECTION_SLOTS == row) {
            selectedRowFull = portions == FarmCatalog.SECTION_SLOTS * FarmCatalog.MAX_STACK;
         }
      }

      int hunger = this.minecraft.player.getFoodData().getFoodLevel();
      FarmPaint.line(g, FarmPaint.words("basket.hunger"), FarmPaint.Face.MICRO, 36, 251, -596035);

      for (int ix = 0; ix < 10; ix++) {
         int x = 78 + ix * 12;
         FarmPaint.bevel(g, x, 248, 10, 11, -14209500, -10062755, -10062755);
         int fill = Mth.clamp(hunger - ix * 2, 0, 2) * 4;
         g.fill(x + 1, 249, x + 1 + fill, 257, -3761324);
         g.fill(x + 1, 250, x + 1 + fill, 252, -1786508);
      }

      FarmPaint.line(g, Component.literal(hunger + " / 20"), FarmPaint.Face.TEXT, 207, 250, -596035);
      boolean offer = !this.state.offerItem().isEmpty();
      FarmBasket.Slot chosen = offer ? null : this.selectedSlotData();
      String id = offer ? this.state.offerItem() : this.selectedItem();
      FarmCatalog.Item portion = FarmCatalog.items().get(id);
      boolean meal = portion != null && !portion.kind().equals("ingredient");
      String category = offer ? (this.state.incoming() ? "incoming_tag" : "outgoing_tag") : (portion == null ? "place" : (meal ? "meal" : "ingredient"));
      this.tag(
         g,
         FarmPaint.words("basket." + category),
         portion == null ? FarmPaint.words(this.state.slots().isEmpty() ? "basket.empty" : "basket.empty_place") : FarmPaint.item(id)
      );
      if (chosen != null) {
         FarmPaint.type(
            g,
            FarmPaint.words("basket.stack", chosen.count(), FarmCatalog.MAX_STACK),
            FarmPaint.Face.MICRO,
            this.r + this.rw - 25,
            this.t + 14,
            chosen.count() >= FarmCatalog.MAX_STACK ? -11967938 : -10134200,
            2,
            0
         );
      }

      FarmPaint.plate(g, this.r + this.rw / 2, this.t + 68, id);
      Component detail = portion == null
         ? FarmPaint.words(
            this.selected >= FarmCatalog.SECTION_SLOTS ? "basket.food_hint" : (this.state.slots().isEmpty() ? "basket.empty_hint" : "basket.free_hint")
         )
         : FarmPaint.words("item." + id + ".description");
      FarmPaint.wrap(g, detail, FarmPaint.Face.TEXT, this.r + 15, this.t + 128, this.rw - 30, 3, 12, -13620448);
      if (portion != null) {
         FarmPaint.line(g, FarmPaint.words(meal ? "basket.nourishment" : "basket.uses"), FarmPaint.Face.MICRO, this.r + 15, this.t + 174, -10134200);
         MutableComponent uses = Component.empty();

         for (Entry<String, FarmCatalog.Recipe> entry : FarmCatalog.recipes().entrySet()) {
            if (entry.getValue().ingredients().contains(id)) {
               if (!uses.getSiblings().isEmpty()) {
                  uses.append(", ");
               }

               uses.append(FarmPaint.item(entry.getKey()));
            }
         }

         FarmPaint.wrap(g, (Component)(meal ? this.nourishment(portion) : uses), FarmPaint.Face.TEXT, this.r + 15, this.t + 187, this.rw - 30, 2, 10, -13620448);
         if (portion.healing() > 0.0F) {
            FarmPaint.line(
               g,
               FarmPaint.words("basket.health", FarmPaint.health(this.minecraft.player.getHealth()), FarmPaint.health(this.minecraft.player.getMaxHealth())),
               FarmPaint.Face.TEXT,
               this.r + 15,
               this.t + 199,
               -11967938
            );
         }
      }

      Component hint = null;
      if (offer) {
         hint = FarmPaint.words(this.state.incoming() ? "offer.from" : "offer.to", this.state.partner());
      } else if (!this.note.isEmpty()) {
         hint = FarmPaint.notice(this.note);
      } else if (meal && FoodCooldowns.secondsLeft(this.minecraft.player, id) > 0) {
         hint = FarmPaint.words("basket.cooldown", FoodCooldowns.secondsLeft(this.minecraft.player, id));
      } else if (meal && !this.lastCanEat) {
         hint = FarmPaint.words(portion.healing() > 0.0F ? "basket.full_health_hunger" : "basket.full_hunger");
      } else if (selectedRowFull) {
         hint = FarmPaint.words(meal ? "basket.capacity_hint" : "basket.raw_capacity_hint");
      } else if (portion != null && !this.lastNear) {
         hint = FarmPaint.words("basket.nearby_hint");
      }

      if (hint != null) {
         FarmPaint.wrap(g, hint, FarmPaint.Face.TEXT, this.r + 15, this.t + 213, this.rw - 30, 2, 10, -10134200);
      }
   }

   private record Control(Button button, int x, int y, int w, int h, boolean painted, boolean primary) {
   }
}
