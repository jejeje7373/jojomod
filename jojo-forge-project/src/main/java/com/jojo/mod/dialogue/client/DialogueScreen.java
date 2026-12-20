package com.jojo.mod.dialogue.client;

import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.dialogue.network.C2SDialogueActionPacket;
import com.jojo.mod.dialogue.network.S2COpenDialoguePacket;
import com.jojo.mod.network.ModNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

/**
 * Bottom-anchored RPG dialogue screen for interacting with SmartBrainLib NPCs (Habitantes, Yefri, Fuko, Silas),
 * featuring typewriter text animation, pitch-varied voice blips, fast-forward on click/Space/Enter, and auto-close.
 */
public final class DialogueScreen extends Screen {
   private static final int MAX_BOX_WIDTH = 504;
   private static final int LEFT_PANE_W = 98;

   private S2COpenDialoguePacket data;
   private boolean closedByServer = false;
   private int boxLeft;
   private int boxTop;
   private int boxWidth;
   private int boxHeight;
   private int bodyBottom;

   private float revealedCharsFloat = 0.0F;
   private int revealedChars = 0;
   private int lastSpokenCharIndex = -3;
   private boolean textFinished = false;
   private int promptTick = 0;
   private final List<Button> optionButtons = new ArrayList<>();

   public DialogueScreen(S2COpenDialoguePacket data) {
      super(Component.literal(data.speakerName()));
      this.data = data;
      this.resetTypewriter();
   }

   public static void handlePacket(S2COpenDialoguePacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (packet == null || packet.entityId() < 0) {
         if (mc.screen instanceof DialogueScreen existing) {
            existing.closedByServer = true;
            mc.setScreen(null);
         }
         return;
      }
      if (mc.screen instanceof DialogueScreen existing && existing.data.entityId() == packet.entityId()) {
         existing.updateData(packet);
      } else {
         if (mc.screen instanceof DialogueScreen old) {
            old.closedByServer = true;
         }
         mc.setScreen(new DialogueScreen(packet));
      }
   }

   public void updateData(S2COpenDialoguePacket packet) {
      this.data = packet;
      this.closedByServer = false;
      this.resetTypewriter();
      this.rebuildWidgets();
   }

   private void resetTypewriter() {
      this.revealedCharsFloat = 0.0F;
      this.revealedChars = 0;
      this.lastSpokenCharIndex = -3;
      String body = this.data.bodyText() == null ? "" : this.data.bodyText();
      this.textFinished = body.isEmpty();
   }

   private void finishTypewriter() {
      String body = this.data.bodyText() == null ? "" : this.data.bodyText();
      this.revealedChars = body.length();
      this.revealedCharsFloat = (float)this.revealedChars;
      this.textFinished = true;
      for (Button btn : this.optionButtons) {
         btn.visible = true;
         btn.active = true;
      }
   }

   @Override
   protected void init() {
      this.clearWidgets();
      this.optionButtons.clear();
      this.boxWidth = Math.min(this.width - 12, MAX_BOX_WIDTH);
      int rightXOffset = LEFT_PANE_W + 14;
      int rightW = Math.max(180, this.boxWidth - LEFT_PANE_W - 22);

      List<S2COpenDialoguePacket.OptionData> options = this.data.options();
      int btnHeight = options.size() > 4 ? 17 : 19;
      int gap = options.size() > 4 ? 2 : 3;
      int optionsH = Math.max(24, options.size() * (btnHeight + gap) + 4);

      String fullBody = this.data.bodyText() == null ? "" : this.data.bodyText();
      List<FormattedCharSequence> wrappedBody = this.font.split(Component.literal(fullBody), rightW - 10);
      int textH = Math.max(48, Math.min(92, wrappedBody.size() * 10 + 18));
      int headerH = 22;
      int minLeftH = this.data.affinityScore() >= 0 ? 188 : 162;

      this.boxHeight = Math.min(this.height - 10, Math.max(minLeftH, headerH + textH + optionsH + 14));
      this.boxLeft = (this.width - this.boxWidth) / 2;
      this.boxTop = Math.max(6, this.height - this.boxHeight - 8);
      int rightX = this.boxLeft + rightXOffset;

      int startY = this.boxTop + this.boxHeight - 6 - options.size() * (btnHeight + gap);
      this.bodyBottom = startY - 4;

      for (int i = 0; i < options.size(); i++) {
         S2COpenDialoguePacket.OptionData opt = options.get(i);
         int y = startY + i * (btnHeight + gap);
         String prefix = switch (opt.style()) {
            case DialogueOption.STYLE_FRIENDLY -> "✦ ";
            case DialogueOption.STYLE_QUEST -> "★ ";
            case DialogueOption.STYLE_DANGER -> "⚠ ";
            case DialogueOption.STYLE_CLOSE -> "✕ ";
            default -> "▸ ";
         };
         String fullText = prefix + opt.label();
         int maxTextW = Math.max(40, rightW - 14);
         String displayText = fullText;
         boolean truncated = false;
         if (this.font.width(fullText) > maxTextW) {
            int ellipsisW = this.font.width("…");
            displayText = this.font.plainSubstrByWidth(fullText, Math.max(12, maxTextW - ellipsisW)) + "…";
            truncated = true;
         }
         Button btn = Button.builder(Component.literal(displayText), ignored -> {
            if (!this.textFinished) {
               this.finishTypewriter();
               return;
            }
            if (C2SDialogueActionPacket.ACTION_CLOSE.equals(opt.id())) {
               this.onClose();
               return;
            }
            ModNetwork.sendToServer(new C2SDialogueActionPacket(this.data.entityId(), this.data.nodeId(), opt.id()));
         }).bounds(rightX, y, rightW, btnHeight).build();
         if (truncated) {
            btn.setTooltip(Tooltip.create(Component.literal(opt.label())));
         }
         btn.visible = this.textFinished;
         btn.active = this.textFinished;
         this.optionButtons.add(btn);
         this.addRenderableWidget(btn);
      }
   }

   @Override
   public void tick() {
      super.tick();
      this.promptTick++;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null || !mc.player.isAlive()) {
         this.closedByServer = true;
         mc.setScreen(null);
         return;
      }
      Entity entity = mc.level.getEntity(this.data.entityId());
      if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.distanceToSqr(mc.player) > 68.0) {
         this.onClose();
         return;
      }

      if (!this.textFinished) {
         String body = this.data.bodyText() == null ? "" : this.data.bodyText();
         float speed = Math.max(0.4F, this.data.typewriterSpeed());
         this.revealedCharsFloat = Math.min((float)body.length(), this.revealedCharsFloat + speed);
         int nextRevealed = Math.min(body.length(), Mth.floor(this.revealedCharsFloat));
         if (nextRevealed > this.revealedChars) {
            this.revealedChars = nextRevealed;
            if (this.revealedChars - this.lastSpokenCharIndex >= 2) {
               char ch = body.charAt(this.revealedChars - 1);
               if (!Character.isWhitespace(ch)) {
                  this.lastSpokenCharIndex = this.revealedChars;
                  this.playVoiceBlip(mc);
               }
            }
         }
         if (this.revealedChars >= body.length()) {
            this.finishTypewriter();
         }
      }
   }

   private void playVoiceBlip(Minecraft mc) {
      ResourceLocation soundLoc = this.data.voiceSoundId() != null && !this.data.voiceSoundId().isEmpty()
         ? ResourceLocation.tryParse(this.data.voiceSoundId())
         : null;
      SoundEvent sound = soundLoc != null ? ForgeRegistries.SOUND_EVENTS.getValue(soundLoc) : null;
      if (sound == null) {
         sound = SoundEvents.NOTE_BLOCK_HARP.value();
      }
      float randSigned = mc.level != null ? mc.level.random.nextFloat() * 2.0F - 1.0F : 0.0F;
      float pitch = Mth.clamp(this.data.voiceBasePitch() + randSigned * this.data.voicePitchVariance(), 0.5F, 2.0F);
      float volume = Mth.clamp(this.data.voiceVolume(), 0.05F, 0.6F);
      mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
   }

   @Override
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (!this.textFinished && button == 0
         && mouseX >= this.boxLeft && mouseX <= this.boxLeft + this.boxWidth
         && mouseY >= this.boxTop && mouseY <= this.boxTop + this.boxHeight) {
         this.finishTypewriter();
         return true;
      }
      return super.mouseClicked(mouseX, mouseY, button);
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (!this.textFinished
         && (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
         this.finishTypewriter();
         return true;
      }
      return super.keyPressed(keyCode, scanCode, modifiers);
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      // Subtle lower-screen scrim so player can still see the world behind the mob.
      graphics.fillGradient(0, this.boxTop - 24, this.width, this.height, 0x00000000, 0x99000000);

      int left = this.boxLeft;
      int top = this.boxTop;
      int w = this.boxWidth;
      int h = this.boxHeight;

      // Outer shadow + Western/JoJo golden border
      graphics.fill(left + 4, top + 4, left + w + 4, top + h + 4, 0x99000000);
      graphics.fill(left, top, left + w, top + h, 0xFFD4A44C);
      graphics.fill(left + 2, top + 2, left + w - 2, top + h - 2, 0xEE181210);
      graphics.fill(left + 4, top + 4, left + LEFT_PANE_W + 4, top + h - 4, 0xEE231A16);
      graphics.fill(left + LEFT_PANE_W + 5, top + 4, left + LEFT_PANE_W + 6, top + h - 4, 0xAA8E6B32);

      // Left portrait area (optional assigned texture or live 3D entity render)
      Minecraft mc = Minecraft.getInstance();
      ResourceLocation portraitLoc = this.data.portraitTexture() != null && !this.data.portraitTexture().isEmpty()
         ? ResourceLocation.tryParse(this.data.portraitTexture())
         : null;
      if (portraitLoc != null) {
         graphics.blit(portraitLoc, left + 20, top + 12, 0.0F, 0.0F, 64, 64, 64, 64);
      } else if (mc.level != null) {
         Entity entity = mc.level.getEntity(this.data.entityId());
         if (entity instanceof LivingEntity living) {
            int entityX = left + 4 + LEFT_PANE_W / 2;
            int entityY = top + 76;
            InventoryScreen.renderEntityInInventoryFollowsMouse(
               graphics, entityX, entityY, 28, (float)(entityX - mouseX), (float)(entityY - 46 - mouseY), living
            );
         }
      }

      // Reputation meter & optional Companion Joy meter in left pane
      int leftCenter = left + 4 + LEFT_PANE_W / 2;
      int rep = this.data.reputation();
      int repColor = reputationColor(rep);
      String repText = "Rep: " + (rep > 0 ? "+" + rep : Integer.toString(rep)) + " (" + this.data.reputationLabel() + ")";
      graphics.drawCenteredString(this.font, repText, leftCenter, top + 84, repColor);

      int barW = LEFT_PANE_W - 16;
      int barX = leftCenter - barW / 2;
      int repBarY = top + 95;
      graphics.fill(barX - 1, repBarY - 1, barX + barW + 1, repBarY + 6, 0xFF8E6B32);
      graphics.fill(barX, repBarY, barX + barW, repBarY + 5, 0xFF120C10);
      int repFill = Math.round(barW * Mth.clamp((rep + 100.0F) / 200.0F, 0.0F, 1.0F));
      if (repFill > 0) {
         graphics.fill(barX, repBarY, barX + repFill, repBarY + 5, repColor);
      }

      if (!this.data.badgeText().isEmpty()) {
         int bw = Math.min(LEFT_PANE_W - 8, this.font.width(this.data.badgeText()) + 8);
         int bx = leftCenter - bw / 2;
         int by = top + 107;
         graphics.fill(bx, by, bx + bw, by + 13, 0xAA000000);
         graphics.fill(bx, by, bx + bw, by + 1, this.data.badgeColor());
         graphics.fill(bx, by + 12, bx + bw, by + 13, this.data.badgeColor());
         graphics.drawCenteredString(this.font, this.data.badgeText(), leftCenter, by + 3, this.data.badgeColor());
      }

      int joy = this.data.affinityScore();
      if (joy >= 0) {
         int joyColor = joyColor(joy);
         int labelY = top + 128;
         graphics.drawCenteredString(this.font, "♥ Alegría: " + joy + "%", leftCenter, labelY, 0xFFFFDCE6);
         int barY = labelY + 11;
         graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + 6, 0xFFB8903D);
         graphics.fill(barX, barY, barX + barW, barY + 5, 0xFF120C10);
         int fillW = Math.round(barW * Mth.clamp(joy / 100.0F, 0.0F, 1.0F));
         if (fillW > 0) {
            graphics.fill(barX, barY, barX + fillW, barY + 5, joyColor);
         }
         String tier = this.data.affinityLabel() == null ? "" : this.data.affinityLabel();
         if (!tier.isEmpty()) {
            graphics.drawCenteredString(this.font, tier, leftCenter, barY + 9, joyColor);
         }
      }

      // Right pane header (Speaker + Subtitle)
      int rightX = left + LEFT_PANE_W + 14;
      int rightW = Math.max(180, w - LEFT_PANE_W - 22);
      graphics.drawString(this.font, this.data.speakerName(), rightX, top + 8, 0xFFF3C969, false);
      if (!this.data.subtitle().isEmpty()) {
         int subW = this.font.width(this.data.subtitle());
         graphics.drawString(this.font, this.data.subtitle(), rightX + rightW - subW, top + 8, 0xFFBEB29B, false);
      }

      // Dialogue text panel
      int bodyTop = top + 20;
      graphics.fill(rightX - 4, bodyTop, rightX + rightW + 4, this.bodyBottom, 0xEE281F1A);
      graphics.fill(rightX - 4, bodyTop, rightX + rightW + 4, bodyTop + 1, 0x66D4A44C);

      String fullBody = this.data.bodyText() == null ? "" : this.data.bodyText();
      String visibleBody = this.textFinished
         ? fullBody
         : fullBody.substring(0, Mth.clamp(this.revealedChars, 0, fullBody.length()));
      List<FormattedCharSequence> lines = this.font.split(Component.literal(visibleBody), rightW - 8);
      int y = bodyTop + 5;
      for (FormattedCharSequence line : lines) {
         if (y + 9 > this.bodyBottom - 3) {
            break;
         }
         graphics.drawString(this.font, line, rightX + 1, y, 0xFFF5ECD8, false);
         y += 10;
      }

      if (!this.textFinished && (this.promptTick / 8) % 2 == 0) {
         String hint = "▼ Clic / Espacio";
         int hintW = this.font.width(hint);
         graphics.drawString(this.font, hint, rightX + rightW - hintW, this.bodyBottom - 11, 0xFFD4A44C, false);
      }

      super.render(graphics, mouseX, mouseY, partialTick);
   }

   @Override
   public void onClose() {
      if (!this.closedByServer && this.data != null && this.data.entityId() >= 0) {
         ModNetwork.sendToServer(
            new C2SDialogueActionPacket(this.data.entityId(), this.data.nodeId(), C2SDialogueActionPacket.ACTION_CLOSE)
         );
      }
      super.onClose();
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private static int reputationColor(int rep) {
      if (rep <= -40) {
         return 0xFFE05252;
      } else if (rep <= -20) {
         return 0xFFE69148;
      } else if (rep < 20) {
         return 0xFFD4B85A;
      } else if (rep < 50) {
         return 0xFF6CD67A;
      } else {
         return 0xFF5CE1FF;
      }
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
}
