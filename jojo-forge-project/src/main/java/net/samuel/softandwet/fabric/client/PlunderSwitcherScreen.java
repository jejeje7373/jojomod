package net.samuel.softandwet.fabric.client;

import dev.architectury.networking.NetworkManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.util.SoftAndWetNetworking;

public class PlunderSwitcherScreen extends Screen {
   private static final int BUTTON_WIDTH = 96;
   private static final int BUTTON_HEIGHT = 20;
   private static final int BUTTON_GAP = 4;
   private BubbleKind selected;

   public PlunderSwitcherScreen(BubbleKind selected) {
      super(Component.translatable("screen.softandwet.plunder"));
      this.selected = selected;
   }

   protected void init() {
      this.rebuildButtons();
   }

   private void rebuildButtons() {
      this.clearWidgets();
      int totalWidth = BubbleKind.values().length * 96 + (BubbleKind.values().length - 1) * 4;
      int startX = (this.width - totalWidth) / 2;
      int y = this.height / 2 - 10;

      for (BubbleKind kind : BubbleKind.values()) {
         int x = startX + kind.ordinal() * 100;
         this.addRenderableWidget(Button.builder(this.buttonLabel(kind), button -> {
            this.selected = kind;
            this.sendSelectionAndClose();
         }).bounds(x, y, 96, 20).build());
      }
   }

   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      int y = this.height / 2 - 10;
      graphics.drawCenteredString(this.font, Component.translatable("screen.softandwet.plunder.title", new Object[]{"Plunder"}), this.width / 2, y - 28, -1);
      graphics.drawCenteredString(this.font, this.selected.displayName(), this.width / 2, y + 20 + 12, -6225992);
      super.render(graphics, mouseX, mouseY, partialTick);
   }

   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (keyCode == 263 || keyCode == 65) {
         this.selected = BubbleKind.byId((this.selected.ordinal() + BubbleKind.values().length - 1) % BubbleKind.values().length);
         this.rebuildButtons();
         return true;
      } else if (keyCode == 262 || keyCode == 68 || keyCode == 258) {
         this.selected = this.selected.next();
         this.rebuildButtons();
         return true;
      } else if (keyCode >= 49 && keyCode <= 52) {
         this.selected = BubbleKind.byId(keyCode - 49);
         this.sendSelectionAndClose();
         return true;
      } else if (keyCode != 257 && keyCode != 335) {
         return super.keyPressed(keyCode, scanCode, modifiers);
      } else {
         this.sendSelectionAndClose();
         return true;
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   private Component buttonLabel(BubbleKind kind) {
      return (Component)(kind != this.selected ? kind.displayName() : Component.literal("> ").append(kind.displayName()).append(" <"));
   }

   private void sendSelectionAndClose() {
      NetworkManager.sendToServer(SoftAndWetNetworking.C2S_SET_PLUNDER_KIND, SoftAndWetNetworking.writePlunderKind(this.selected));
      if (this.minecraft != null) {
         this.minecraft.setScreen(null);
      }
   }
}
