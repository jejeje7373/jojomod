package com.blockclover.client.quest;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.RoadEquipmentPage;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.loot.RoadTrinkets;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class RoadTrinketScreen extends Screen {
   private static final ArrayDeque<RoadTrinketScreen.Receipt> PENDING = new ArrayDeque<>();
   private static final CloverUiTexture CARD = new CloverUiTexture("road_trinket_receipt");
   private static final String KEY = "blockclover.gear.";
   private final RoadTrinketScreen.Receipt receipt;
   @Nullable
   private final Screen returnTo;
   private final long opened = Util.getMillis();
   private int paintedWidth;
   private int paintedFocus = -1;
   private int cardHeight;
   private long lastFrame = this.opened;
   private long remaining = 8000L;
   private int keyFocus;
   private int equipmentLeft;
   private int dismissLeft;
   private boolean keyboard;

   private RoadTrinketScreen(RoadTrinketScreen.Receipt receipt, @Nullable Screen returnTo) {
      super(Component.translatable("blockclover.gear." + receipt.item.id()));
      this.receipt = receipt;
      this.returnTo = returnTo;
   }

   static void enqueue(@Nullable String item, @Nullable String source) {
      if (item != null && source != null) {
         RoadTrinkets.Piece piece = RoadTrinkets.PIECES.get(item);
         if (piece != null && RoadTrinkets.source(source).isPresent()) {
            PENDING.add(new RoadTrinketScreen.Receipt(piece, source));
         }
      }
   }

   static void showPending(Minecraft mc) {
      if (!PENDING.isEmpty() && mc.gui.screen() == null && QuestClientModel.dialogue() == null && mc.player != null && mc.player.isAlive()) {
         mc.gui.setScreen(new RoadTrinketScreen(PENDING.remove(), null));
         ProgressCues.request("receipt");
      }
   }

   @Nullable
   static String savedPiece(Minecraft mc, String quest) {
      return mc.player == null
         ? null
         : RoadTrinkets.questSource(quest)
            .map(source -> RoadTrinkets.of(mc.player).receipts().get(source.id()))
            .filter(RoadTrinkets.PIECES::containsKey)
            .orElse(null);
   }

   static void replay(Minecraft mc, String quest, Screen returnTo) {
      String id = savedPiece(mc, quest);
      if (id != null) {
         RoadTrinkets.questSource(quest)
            .ifPresent(source -> mc.gui.setScreen(new RoadTrinketScreen(new RoadTrinketScreen.Receipt(RoadTrinkets.PIECES.get(id), source.id()), returnTo)));
      }
   }

   public void onClose() {
      this.minecraft.gui.setScreen(this.returnTo);
   }

   static void clear() {
      PENDING.clear();
   }

   public String pieceId() {
      return this.receipt.item.id();
   }

   public void viewEquipment() {
      CloverStatSheetScreen.openEquipment(this.pieceId());
   }

   public boolean isPauseScreen() {
      return false;
   }

   private int cardWidth(CloverTexelFrame frame) {
      return Math.min(496, Math.max(1, frame.cols() - 20));
   }

   private int left(CloverTexelFrame frame, int width) {
      return frame.cols() >= 1080 ? frame.width() - (width + 14) * frame.t() : frame.centreX(width);
   }

   private int top(CloverTexelFrame frame) {
      double arrival = QuestHud.reducedMotion() ? 0.0 : Math.max(0.0, 1.0 - (Util.getMillis() - this.opened) / 360.0);
      return frame.centreY(this.cardHeight) - Math.min(34 * frame.t(), frame.height() / 28) + (int)Math.round(7 * frame.t() * arrival * arrival);
   }

   private int control(int x, int y, int width) {
      if (y < this.cardHeight - 18 || y >= this.cardHeight - 1) {
         return 0;
      } else if (x >= this.dismissLeft - 4 && x < width - 10) {
         return 2;
      } else {
         return x >= this.equipmentLeft - 12 && x < this.dismissLeft - 10 ? 1 : 0;
      }
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
      CloverTexelFrame frame = QuestHud.frame();
      int width = this.cardWidth(frame);
      if (this.paintedWidth != width || CARD.id() == null) {
         this.paint(width, 0);
      }

      int left = this.left(frame, width);
      int top = this.top(frame);
      int x = frame.mouseTexel(mx, left);
      int y = frame.mouseTexel(my, top);
      int focus = this.keyboard ? this.keyFocus : this.control(x, y, width);
      if (this.paintedFocus != focus) {
         this.paint(width, focus);
      }

      long now = Util.getMillis();
      if (!this.keyboard && (x < 0 || x >= width || y < 0 || y >= this.cardHeight) && this.minecraft.isWindowActive()) {
         this.remaining = this.remaining - (now - this.lastFrame);
      }

      this.lastFrame = now;
      if (this.remaining <= 0L) {
         this.onClose();
      } else {
         frame.push(g.pose(), left, top);
         CARD.draw(g, 0, 0);
         g.pose().popMatrix();
      }
   }

   private static String label(String key) {
      return Component.translatable("blockclover.gear." + key).getString();
   }

   public String effect() {
      return label(this.pieceId() + ".effect");
   }

   public static CloverTexelSurface cardArt(String plate) {
      CloverTexelSurface frame = new CloverTexelSurface(500, 140);
      QuestPaint.dialogue(frame, new QuestPaint.Dialogue(plate, List.of(), 0, false, "", "", "", " ".repeat(500)));
      return frame;
   }

   private void paint(int width, int focus) {
      RoadTrinkets.Piece item = this.receipt.item;
      int x = 106;
      int textWidth = Math.max(8, width - x - 19);
      int titleWidth = textWidth + 4;
      String name = label(item.id());
      int scale = CloverTexelSurface.measure(name, "display", null, 2) <= titleWidth ? 2 : 1;
      List<String> titles = StatSheetPaint.wrapWords(name, "display", titleWidth / scale, null);
      List<String> details = StatSheetPaint.wrapWords(
         item.tier() + " " + label(item.slot()) + "  /  " + label("source." + this.receipt.source), "micro", textWidth, 1
      );
      List<String> effects = StatSheetPaint.wrapWords(this.effect(), "text", textWidth, null);
      int titleHeight = 12 * scale * titles.size();
      int textHeight = titleHeight + details.size() * 8 + 12 + effects.size() * 11;
      int extension = Math.max(0, textHeight - 75);
      this.cardHeight = 122 + extension;
      CloverTexelSurface s = new CloverTexelSurface(width, this.cardHeight);
      CloverTexelSurface frame = cardArt(label("receipt"));

      for (int col = 0; col < width; col++) {
         int srcX = col < 168 ? col : col + 496 - width;
         int split = col < 94 ? 104 : 73;

         for (int row = 0; row < this.cardHeight; row++) {
            int srcY = row < split ? row : Math.max(split, row - extension);
            s.data[row * width + col] = frame.data[(14 + srcY) * frame.w + srcX];
         }
      }

      RoadEquipmentPage.icon(s, item.id(), 18, 33, 4, false, 0);
      int y = 25 + Math.max(0, (75 - textHeight) / 2);
      CloverTexelSurface.Text title = CloverTexelSurface.Text.of("display").colour(15918795).shadow(854793).scale(scale);

      for (String line : titles) {
         s.type(line, x, y, title);
         y += 12 * scale;
      }

      y++;
      CloverTexelSurface.Text micro = CloverTexelSurface.Text.of("micro").tracking(1);

      for (String line : details) {
         s.type(line, x, y, micro.colour(14468746));
         y += 8;
      }

      s.hline(x, y + 2, textWidth, 7429432);
      y += 10;
      CloverTexelSurface.Text text = CloverTexelSurface.Text.of("text").colour(15525068).shadow(854793);

      for (String line : effects) {
         s.type(line, x, y, text);
         y += 11;
      }

      int foot = this.cardHeight - 14;
      String dismiss = label("dismiss");
      String view = label("view");
      int keyWidth = CloverTexelSurface.measure("ESC", "micro", null, 1) + 6;
      this.dismissLeft = width - 14 - keyWidth - 4 - CloverTexelSurface.measure(dismiss, micro);
      this.equipmentLeft = this.dismissLeft - 14 - CloverTexelSurface.measure(view, micro);
      s.rect(this.dismissLeft + 1, foot, keyWidth - 2, 9, 1512207);
      s.rect(this.dismissLeft, foot + 1, keyWidth, 7, 1512207);
      s.rect(this.dismissLeft + 1, foot + 1, keyWidth - 2, 6, 14666656);
      s.rect(this.dismissLeft + 1, foot + 7, keyWidth - 2, 1, 9601636);
      s.type("ESC", this.dismissLeft + 3, foot + 2, CloverTexelSurface.Text.of("micro").colour(2827293));
      s.type(dismiss, this.dismissLeft + keyWidth + 4, foot + 2, micro.colour(focus == 2 ? 16772015 : 13089698));
      s.type(view, this.equipmentLeft, foot + 2, micro.colour(focus == 1 ? 16772539 : 15785632));
      s.hline(this.equipmentLeft - 7, foot + 3, 3, 14468746);
      s.hline(this.equipmentLeft - 8, foot + 4, 5, 14468746);
      s.hline(this.equipmentLeft - 7, foot + 5, 3, 14468746);
      CARD.upload(s);
      this.paintedWidth = width;
      this.paintedFocus = focus;
   }

   public boolean keyPressed(KeyEvent key) {
      if (key.isEscape()) {
         this.onClose();
         return true;
      } else if (key.key() == 258) {
         this.keyboard = true;
         this.keyFocus = this.keyFocus == 1 ? 2 : 1;
         return true;
      } else if (key.key() != 257 && key.key() != 32 && !this.minecraft.options.keyInventory.matches(key)) {
         return super.keyPressed(key);
      } else if (CloverPressGate.repeating(key)) {
         return true;
      } else {
         if (this.keyFocus == 2) {
            this.onClose();
         } else {
            this.viewEquipment();
         }

         return true;
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return false;
      } else {
         CloverTexelFrame f = QuestHud.frame();
         int w = this.cardWidth(f);
         int x = f.mouseTexel(event.x(), this.left(f, w));
         int y = f.mouseTexel(event.y(), this.top(f));
         switch (this.control(x, y, w)) {
            case 1:
               this.viewEquipment();
               break;
            case 2:
               this.onClose();
               break;
            default:
               return false;
         }

         return true;
      }
   }

   private record Receipt(RoadTrinkets.Piece item, String source) {
   }
}
