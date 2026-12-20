package com.jojo.mod.client.screen;

import com.jojo.mod.network.C2SNpcDialogueChoicePacket;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.network.S2COpenNpcDialoguePacket;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class NpcDialogueScreen extends Screen {
   private static final int BOX_WIDTH = 388;
   private static final int BOX_HEIGHT = 256;
   private static final int LEFT_PANE_W = 108;

   private S2COpenNpcDialoguePacket data;

   public NpcDialogueScreen(S2COpenNpcDialoguePacket data) {
      super(Component.literal(data.speakerName()));
      this.data = data;
   }

   public static void handlePacket(S2COpenNpcDialoguePacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (packet == null || packet.entityId() < 0) {
         if (mc.screen instanceof NpcDialogueScreen) {
            mc.setScreen(null);
         }
         return;
      }
      if (mc.screen instanceof NpcDialogueScreen existing) {
         existing.updateData(packet);
      } else {
         mc.setScreen(new NpcDialogueScreen(packet));
      }
   }

   public void updateData(S2COpenNpcDialoguePacket packet) {
      this.data = packet;
      this.rebuildWidgets();
   }

   @Override
   protected void init() {
      this.clearWidgets();
      int left = (this.width - BOX_WIDTH) / 2;
      int top = (this.height - BOX_HEIGHT) / 2;
      int rightX = left + LEFT_PANE_W + 14;
      int rightW = BOX_WIDTH - LEFT_PANE_W - 26;

      List<S2COpenNpcDialoguePacket.Option> options = this.data.options();
      int btnHeight = 18;
      int gap = 3;
      int totalH = options.size() * (btnHeight + gap);
      int startY = top + BOX_HEIGHT - 10 - totalH;

      for (int i = 0; i < options.size(); i++) {
         S2COpenNpcDialoguePacket.Option opt = options.get(i);
         int y = startY + i * (btnHeight + gap);
         String prefix = switch (opt.style()) {
            case S2COpenNpcDialoguePacket.STYLE_QUEST -> "★ ";
            case S2COpenNpcDialoguePacket.STYLE_DANGER -> "⚠ ";
            case S2COpenNpcDialoguePacket.STYLE_CLOSE -> "✕ ";
            default -> "▸ ";
         };
         Button btn = Button.builder(Component.literal(prefix + opt.label()), ignored -> {
            if ("close".equals(opt.id())) {
               this.onClose();
               return;
            }
            ModNetwork.sendToServer(new C2SNpcDialogueChoicePacket(this.data.entityId(), opt.id()));
         }).bounds(rightX, y, rightW, btnHeight).build();
         this.addRenderableWidget(btn);
      }
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      int left = (this.width - BOX_WIDTH) / 2;
      int top = (this.height - BOX_HEIGHT) / 2;

      // Outer shadow + Western/JoJo frame
      graphics.fill(left + 5, top + 6, left + BOX_WIDTH + 5, top + BOX_HEIGHT + 6, 0x88000000);
      graphics.fill(left, top, left + BOX_WIDTH, top + BOX_HEIGHT, 0xFFD4A44C);
      graphics.fill(left + 2, top + 2, left + BOX_WIDTH - 2, top + BOX_HEIGHT - 2, 0xFF1A1412);
      graphics.fill(left + 4, top + 4, left + LEFT_PANE_W + 4, top + BOX_HEIGHT - 4, 0xFF241B17);
      graphics.fill(left + LEFT_PANE_W + 5, top + 4, left + LEFT_PANE_W + 6, top + BOX_HEIGHT - 4, 0xAA8E6B32);

      // Left portrait area
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         Entity entity = mc.level.getEntity(this.data.entityId());
         if (entity instanceof LivingEntity living) {
            int entityX = left + 56;
            int entityY = top + 114;
            InventoryScreen.renderEntityInInventoryFollowsMouse(
               graphics, entityX, entityY, 40, (float)(entityX - mouseX), (float)(entityY - 64 - mouseY), living
            );
         }
      }

      // Speaker name & subtitle & badge on left pane
      int leftCenter = left + 4 + LEFT_PANE_W / 2;
      graphics.drawCenteredString(this.font, this.data.speakerName(), leftCenter, top + 128, 0xFFF3C969);
      if (!this.data.subtitle().isEmpty()) {
         graphics.drawCenteredString(this.font, this.data.subtitle(), leftCenter, top + 140, 0xFFBEB29B);
      }
      if (!this.data.badgeText().isEmpty()) {
         int bw = Math.min(LEFT_PANE_W - 8, this.font.width(this.data.badgeText()) + 10);
         int bx = leftCenter - bw / 2;
         int by = top + 156;
         graphics.fill(bx, by, bx + bw, by + 16, 0xAA000000);
         graphics.fill(bx, by, bx + bw, by + 1, this.data.badgeColor());
         graphics.fill(bx, by + 15, bx + bw, by + 16, this.data.badgeColor());
         graphics.drawCenteredString(this.font, this.data.badgeText(), leftCenter, by + 4, this.data.badgeColor());
      }

      // Companion Joy / Affinity Meter (Medidor de Alegria)
      int joy = this.data.affinityScore();
      if (joy >= 0) {
         int barW = LEFT_PANE_W - 18;
         int barX = leftCenter - barW / 2;
         int labelY = top + 184;
         int fillColor = joyColor(joy);
         graphics.drawCenteredString(this.font, "♥ Alegría: " + joy + "%", leftCenter, labelY, 0xFFFFDCE6);
         int barY = labelY + 12;
         graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + 8, 0xFFB8903D);
         graphics.fill(barX, barY, barX + barW, barY + 7, 0xFF120C10);
         int fillW = Math.round(barW * Mth.clamp(joy / 100.0F, 0.0F, 1.0F));
         if (fillW > 0) {
            graphics.fill(barX, barY, barX + fillW, barY + 7, fillColor);
            graphics.fill(barX, barY, barX + fillW, barY + 2, 0x55FFFFFF);
         }
         String tier = this.data.affinityLabel() == null ? "" : this.data.affinityLabel();
         if (!tier.isEmpty()) {
            graphics.drawCenteredString(this.font, tier, leftCenter, barY + 12, fillColor);
         }
      }

      // Right dialogue body box
      int rightX = left + LEFT_PANE_W + 14;
      int rightW = BOX_WIDTH - LEFT_PANE_W - 26;
      int optionsH = Math.max(24, this.data.options().size() * 21 + 10);
      int bodyBottom = top + BOX_HEIGHT - 10 - optionsH;
      graphics.fill(rightX - 4, top + 12, rightX + rightW + 4, bodyBottom, 0xFF281F1A);
      graphics.fill(rightX - 4, top + 12, rightX + rightW + 4, top + 13, 0x66D4A44C);

      List<FormattedCharSequence> lines = this.font.split(Component.literal(this.data.bodyText()), rightW - 8);
      int y = top + 18;
      for (FormattedCharSequence line : lines) {
         if (y + 10 > bodyBottom - 4) {
            break;
         }
         graphics.drawString(this.font, line, rightX + 2, y, 0xFFF5ECD8, false);
         y += 11;
      }

      super.render(graphics, mouseX, mouseY, partialTick);
   }

   private static int joyColor(int score) {
      if (score < 20) {
         return 0xFFE05252;
      } else if (score < 40) {
         return 0xFFE69148;
      } else if (score < 60) {
         return 0xFFD4B85A;
      } else if (score < 80) {
         return 0xFF6CD67A;
      } else {
         return 0xFF5CE1FF;
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
