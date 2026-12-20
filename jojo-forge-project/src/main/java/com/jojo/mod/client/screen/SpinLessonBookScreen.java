package com.jojo.mod.client.screen;

import com.jojo.mod.client.util.GoldenRatioGeometry;
import com.jojo.mod.network.C2SSpinBookPagePacket;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.spin.SpinManager;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class SpinLessonBookScreen extends Screen {
   private static final int BOOK_WIDTH = 338;
   private static final int BOOK_HEIGHT = 224;
   private static final int CONTENT_LEFT = 49;
   private static final int CONTENT_TOP = 66;
   private static final int CONTENT_WIDTH = 246;
   private static final int CONTENT_BOTTOM_PADDING = 37;
   private static final int CONTENT_GAP = 7;
   private static final int SCROLL_STEP = 18;
   private static final int COVER = -14018798;
   private static final int COVER_EDGE = -15529207;
   private static final int PAPER = -924742;
   private static final int PAPER_LIGHT = -463411;
   private static final int INK = -13293794;
   private static final int MUTED_INK = -9413304;
   private static final int GOLD = -4814035;
   private static final int GOLD_DARK = -9022182;
   private static final int GOLD_LIGHT = -9878;
   private static final int GOLD_GLOW = 1442828874;
   private static final int GOLDEN_RATIO_ORANGE = -34278;
   private static final int WARNING = -7723230;
   private static final int COMPLETE = -12027828;
   private final int completedLessons;
   private final boolean corpseBound;
   private final boolean sunflowerObserved;
   private final boolean nautilusObserved;
   private final int unlockedTuskAct;
   private final int[] scrollByPage = new int[8];
   private int page = 1;
   private int measuredContentHeight;
   private Button previousButton;
   private Button nextButton;

   public SpinLessonBookScreen(int completedLessons, boolean corpseBound, boolean sunflowerObserved, boolean nautilusObserved, int unlockedTuskAct) {
      super(Component.translatable("screen.jojo.spin_lesson_note"));
      this.completedLessons = Mth.clamp(completedLessons, 0, 5);
      this.corpseBound = corpseBound;
      this.sunflowerObserved = sunflowerObserved;
      this.nautilusObserved = nautilusObserved;
      this.unlockedTuskAct = Mth.clamp(unlockedTuskAct, 0, 4);
   }

   protected void init() {
      int left = (this.width - 338) / 2;
      int top = (this.height - 224) / 2;
      this.previousButton = (Button)this.addRenderableWidget(
         Button.builder(Component.literal("‹"), ignored -> this.changePage(-1)).bounds(left + 20, top + 224 - 29, 34, 19).build()
      );
      this.nextButton = (Button)this.addRenderableWidget(
         Button.builder(Component.literal("›"), ignored -> this.changePage(1)).bounds(left + 338 - 54, top + 224 - 29, 34, 19).build()
      );
      this.measuredContentHeight = this.measurePageContentHeight();
      this.clampScroll();
      this.updateButtons();
      this.sendPageViewed();
   }

   private void changePage(int delta) {
      int next = Mth.clamp(this.page + delta, 1, this.highestUnlockedPage());
      if (next != this.page) {
         this.page = next;
         this.measuredContentHeight = this.measurePageContentHeight();
         this.clampScroll();
         this.updateButtons();
         this.sendPageViewed();
      }
   }

   private int highestUnlockedPage() {
      return SpinManager.highestUnlockedBookPage(this.completedLessons, this.unlockedTuskAct);
   }

   private void updateButtons() {
      if (this.previousButton != null) {
         this.previousButton.active = this.page > 1;
      }

      if (this.nextButton != null) {
         this.nextButton.active = this.page < this.highestUnlockedPage();
      }
   }

   private void sendPageViewed() {
      ModNetwork.sendToServer(new C2SSpinBookPagePacket(this.page));
   }

   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      int left = (this.width - 338) / 2;
      int top = (this.height - 224) / 2;
      this.drawBook(graphics, left, top);
      this.drawPageTabs(graphics, left, top);
      this.drawHeader(graphics, left, top);
      this.drawScrollablePageContent(graphics, left, top);
      this.drawFooter(graphics, left, top);
      super.render(graphics, mouseX, mouseY, partialTick);
      this.renderLockedTabTooltip(graphics, left, top, mouseX, mouseY);
   }

   private void drawBook(GuiGraphics graphics, int left, int top) {
      graphics.fill(left + 8, top + 9, left + 338 + 8, top + 224 + 9, 1694498816);
      graphics.fill(left, top, left + 338, top + 224, -15529207);
      graphics.fill(left + 3, top + 3, left + 338 - 3, top + 224 - 3, -14018798);
      graphics.fill(left + 7, top + 7, left + 338 - 7, top + 224 - 7, -11851234);
      graphics.fill(left + 15, top + 12, left + 338 - 15, top + 224 - 13, -924742);
      graphics.fill(left + 18, top + 15, left + 338 - 18, top + 224 - 16, -463411);

      for (int line = 0; line < 9; line++) {
         int y = top + 24 + line * 20;
         graphics.fill(left + 20, y, left + 338 - 20, y + 1, 258690354);
      }

      graphics.fill(left + 31, top + 13, left + 34, top + 224 - 14, -2143279334);
      graphics.fill(left + 34, top + 13, left + 35, top + 224 - 14, 1358950857);

      for (int stitch = 0; stitch < 9; stitch++) {
         int y = top + 22 + stitch * 21;
         graphics.fill(left + 25, y, left + 30, y + 2, -4617142);
      }

      drawOutline(graphics, left + 49 - 8, top + 29, left + 49 + 246 + 8, top + 224 - 34, 1430138144);
   }

   private void drawHeader(GuiGraphics graphics, int left, int top) {
      int contentX = left + 49;
      int headerColor = this.page == 1 ? -7723230 : -9022182;
      String kicker;
      if (this.page == 1) {
         kicker = Component.translatable("book.jojo.spin.warning_kicker").getString();
      } else if (this.page == 6) {
         kicker = Component.translatable("book.jojo.spin.act3_kicker").getString();
      } else if (this.page == 7) {
         kicker = Component.translatable("book.jojo.spin.lesson_kicker", new Object[]{5}).getString();
      } else {
         kicker = Component.translatable("book.jojo.spin.lesson_kicker", new Object[]{this.page - 1}).getString();
      }
      graphics.drawString(this.font, kicker, contentX, top + 21, headerColor, false);
      List<FormattedCharSequence> titleLines = this.font.split(this.titleForPage(), 246);
      int titleY = top + 34;
      int shownTitleLines = Math.min(2, titleLines.size());

      for (int i = 0; i < shownTitleLines; i++) {
         graphics.drawString(this.font, titleLines.get(i), contentX, titleY + i * 11, -13293794, false);
      }

      int ruleY = titleY + shownTitleLines * 11 + 2;
      graphics.fill(contentX, ruleY, contentX + 246, ruleY + 1, -4814035);
      graphics.fill(contentX, ruleY + 1, contentX + 56, ruleY + 2, -9022182);
      this.drawStatusChip(graphics, contentX + 246, top + 20);
   }

   private void drawStatusChip(GuiGraphics graphics, int right, int y) {
      Component label;
      int color;
      if (this.page == 1) {
         label = Component.translatable("book.jojo.spin.status.warning");
         color = -7723230;
      } else if (this.isCurrentPageComplete()) {
         label = Component.translatable("book.jojo.spin.status.complete");
         color = -12027828;
      } else {
         label = Component.translatable("book.jojo.spin.status.current");
         color = -9022182;
      }

      int chipWidth = this.font.width(label) + 10;
      int x = right - chipWidth;
      graphics.fill(x, y, right, y + 13, 1075976466);
      drawOutline(graphics, x, y, right, y + 13, color);
      graphics.drawString(this.font, label, x + 5, y + 3, color, false);
   }

   private boolean isCurrentPageComplete() {
      return switch (this.page) {
         case 5 -> this.completedLessons >= 4 && (this.unlockedTuskAct == 0 || this.unlockedTuskAct >= 2);
         case 6 -> this.unlockedTuskAct >= 3;
         case 7 -> this.completedLessons >= 5;
         default -> this.completedLessons >= this.page - 1;
      };
   }

   private void drawScrollablePageContent(GuiGraphics graphics, int left, int top) {
      int x = left + 49;
      int viewportTop = top + 66;
      int viewportBottom = top + 224 - 37;
      int viewportHeight = viewportBottom - viewportTop;
      this.measuredContentHeight = this.measurePageContentHeight();
      this.clampScroll();
      int scroll = this.scrollByPage[this.page];
      graphics.enableScissor(x - 1, viewportTop, x + 246 + 1, viewportBottom);
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, (float)(-scroll), 0.0F);
      int endY = this.page == 1 ? this.drawWarningPage(graphics, x, viewportTop) : this.drawLessonPage(graphics, x, viewportTop);
      this.measuredContentHeight = Math.max(viewportHeight, endY - viewportTop);
      graphics.pose().popPose();
      graphics.disableScissor();
      this.drawScrollBar(graphics, x, viewportTop, viewportBottom);
   }

   private int drawLessonPage(GuiGraphics graphics, int x, int y) {
      Component quote = this.quoteForPage().copy().withStyle(ChatFormatting.ITALIC);
      y = this.drawQuoteBox(graphics, x, y, quote) + 7;
      y = this.drawSection(graphics, x, y, Component.translatable("book.jojo.spin.section.instruction"), this.instructionForPage(), -1517655) + 7;
      if (this.page == 4) {
         y = this.drawLessonThreeObjective(graphics, x, y, this.objectiveForPage()) + 7;
      } else if (this.page == 5) {
         y = this.drawLessonFourObjective(graphics, x, y, this.objectiveForPage()) + 7;
      } else if (this.page == 6) {
         y = this.drawTuskAct3Objective(graphics, x, y, this.objectiveForPage()) + 7;
      } else {
         y = this.drawSection(graphics, x, y, Component.translatable("book.jojo.spin.section.objective"), this.objectiveForPage(), -1715812) + 7;
      }

      return this.drawUnlockLine(graphics, x, y, this.unlockForPage()) + 5;
   }

   private int drawWarningPage(GuiGraphics graphics, int x, int y) {
      List<FormattedCharSequence> warningLines = this.font.split(Component.translatable("book.jojo.spin.page_1.warning"), 198);
      int warningHeight = Math.max(38, 8 + warningLines.size() * 11);
      int sealX = x + 4;
      int sealY = y + 3;
      graphics.fill(sealX, sealY, sealX + 30, sealY + 30, 814360354);
      drawOutline(graphics, sealX, sealY, sealX + 30, sealY + 30, -7723230);
      graphics.drawCenteredString(this.font, "!", sealX + 15, sealY + 10, -7723230);
      this.drawLines(graphics, warningLines, x + 42, y + 2, -13293794, 11);
      int acceptY = y + warningHeight + 10;
      Component acceptBody = Component.translatable("book.jojo.spin.warning_accept_body");
      List<FormattedCharSequence> acceptLines = this.font.split(acceptBody, 230);
      int acceptHeight = 25 + acceptLines.size() * 10;
      graphics.fill(x, acceptY, x + 246, acceptY + acceptHeight, 899889967);
      drawOutline(graphics, x, acceptY, x + 246, acceptY + acceptHeight, -7723230);
      graphics.drawString(this.font, Component.translatable("book.jojo.spin.warning_accept_title"), x + 8, acceptY + 7, -7723230, false);
      this.drawLines(graphics, acceptLines, x + 8, acceptY + 19, -9413304, 10);
      return acceptY + acceptHeight + 5;
   }

   private int drawQuoteBox(GuiGraphics graphics, int x, int y, Component quote) {
      List<FormattedCharSequence> lines = this.font.split(quote, 228);
      int height = 10 + Math.max(1, lines.size()) * 10;
      graphics.fill(x, y, x + 246, y + height, 648313131);
      graphics.fill(x, y, x + 3, y + height, -4814035);
      this.drawLines(graphics, lines, x + 10, y + 5, -9413304, 10);
      return y + height;
   }

   private int drawSection(GuiGraphics graphics, int x, int y, Component heading, Component body, int background) {
      List<FormattedCharSequence> lines = this.font.split(body, 230);
      int height = 20 + Math.max(1, lines.size()) * 10;
      graphics.fill(x, y, x + 246, y + height, background);
      graphics.fill(x, y, x + 246, y + 1, 1433619998);
      graphics.drawString(this.font, heading, x + 7, y + 5, -9022182, false);
      this.drawLines(graphics, lines, x + 8, y + 16, -13293794, 10);
      return y + height;
   }

   private int drawLessonThreeObjective(GuiGraphics graphics, int x, int y, Component objective) {
      List<FormattedCharSequence> objectiveLines = this.font.split(objective, 230);
      int textHeight = 20 + Math.max(1, objectiveLines.size()) * 10;
      int height = textHeight + 28;
      graphics.fill(x, y, x + 246, y + height, -1715812);
      graphics.fill(x, y, x + 246, y + 1, 1433619998);
      graphics.drawString(this.font, Component.translatable("book.jojo.spin.section.objective"), x + 7, y + 5, -9022182, false);
      this.drawLines(graphics, objectiveLines, x + 8, y + 16, -13293794, 10);

      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      boolean inDesert = this.corpseBound
         || mc.player != null && mc.player.level().getBiome(mc.player.blockPosition()).is(net.minecraft.world.level.biome.Biomes.DESERT);
      boolean hasRightArmAndSpin = this.corpseBound
         || mc.player != null
            && com.jojo.mod.client.spin.SpinClientData.isSpinUser()
            && mc.player.getInventory().contains(new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item)com.jojo.mod.registry.ModItems.SAINTS_CORPSE_RIGHT_ARM.get()));

      int clueY = y + textHeight + 2;
      this.drawClue(graphics, x + 8, clueY, Component.translatable("book.jojo.spin.clue.devils_palm"), inDesert);
      this.drawClue(graphics, x + 8, clueY + 12, Component.translatable("book.jojo.spin.clue.corpse_right_arm"), hasRightArmAndSpin);
      return y + height;
   }

   private int drawLessonFourObjective(GuiGraphics graphics, int x, int y, Component objective) {
      List<FormattedCharSequence> objectiveLines = this.font.split(objective, 136);
      int textHeight = 20 + Math.max(1, objectiveLines.size()) * 10;
      int height = Math.max(70, textHeight + 16);
      graphics.fill(x, y, x + 246, y + height, -1715812);
      graphics.fill(x, y, x + 246, y + 1, 1433619998);
      graphics.drawString(this.font, Component.translatable("book.jojo.spin.section.objective"), x + 7, y + 5, -9022182, false);
      this.drawLines(graphics, objectiveLines, x + 8, y + 16, -13293794, 10);
      int clueX = x + 146;
      this.drawClue(graphics, clueX, y + 16, Component.translatable("book.jojo.spin.clue.sunflower"), this.sunflowerObserved);
      this.drawClue(graphics, clueX, y + 29, Component.translatable("book.jojo.spin.clue.nautilus"), this.nautilusObserved);
      boolean act2PassDone = this.completedLessons >= 4 && (this.unlockedTuskAct == 0 || this.unlockedTuskAct >= 2);
      this.drawClue(graphics, x + 8, y + height - 13, Component.translatable("book.jojo.spin.clue.act2_mounted_shot"), act2PassDone);
      this.renderGoldenRatioClues(graphics, x + 246 - 28, y + height - 18);
      return y + height;
   }

   private int drawTuskAct3Objective(GuiGraphics graphics, int x, int y, Component objective) {
      List<FormattedCharSequence> objectiveLines = this.font.split(objective, 230);
      int textHeight = 20 + Math.max(1, objectiveLines.size()) * 10;
      int height = textHeight + 42;
      graphics.fill(x, y, x + 246, y + height, -1715812);
      graphics.fill(x, y, x + 246, y + 1, 1433619998);
      graphics.drawString(this.font, Component.translatable("book.jojo.spin.section.objective"), x + 7, y + 5, -9022182, false);
      this.drawLines(graphics, objectiveLines, x + 8, y + 16, -13293794, 10);

      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      boolean prereqDone = this.completedLessons >= 4 && this.unlockedTuskAct >= 2;
      boolean lowHpOnFoot = this.unlockedTuskAct >= 3
         || mc.player != null && !mc.player.isPassenger() && mc.player.getHealth() <= mc.player.getMaxHealth() * 0.3F;
      boolean selfShotDone = this.unlockedTuskAct >= 3;

      int clueY = y + textHeight + 2;
      this.drawClue(graphics, x + 8, clueY, Component.translatable("book.jojo.spin.clue.act3_prereq"), prereqDone);
      this.drawClue(graphics, x + 8, clueY + 12, Component.translatable("book.jojo.spin.clue.act3_low_hp"), lowHpOnFoot);
      this.drawClue(graphics, x + 8, clueY + 24, Component.translatable("book.jojo.spin.clue.act3_self_shot"), selfShotDone);
      return y + height;
   }

   private void drawClue(GuiGraphics graphics, int x, int y, Component label, boolean found) {
      int color = found ? -12027828 : -9413304;
      graphics.drawString(this.font, found ? "◆" : "◇", x, y, color, false);
      graphics.drawString(this.font, label, x + 10, y, color, false);
   }

   private int drawUnlockLine(GuiGraphics graphics, int x, int y, Component unlock) {
      Component heading = Component.translatable("book.jojo.spin.section.unlock");
      int labelWidth = this.font.width(heading);
      List<FormattedCharSequence> lines = this.font.split(unlock, 246 - labelWidth - 18);
      int height = Math.max(20, 10 + lines.size() * 10);
      graphics.fill(x, y, x + 246, y + height, 807933712);
      graphics.drawString(this.font, heading, x + 6, y + 5, -9022182, false);
      this.drawLines(graphics, lines, x + labelWidth + 11, y + 5, -13293794, 10);
      return y + height;
   }

   private void drawScrollBar(GuiGraphics graphics, int contentX, int top, int bottom) {
      int viewportHeight = bottom - top;
      int maximum = this.maxScroll();
      if (maximum > 0) {
         int trackX = contentX + 246 + 4;
         graphics.fill(trackX, top, trackX + 3, bottom, 807933712);
         int thumbHeight = Math.max(18, Mth.floor((float)viewportHeight * ((float)viewportHeight / (float)this.measuredContentHeight)));
         int travel = viewportHeight - thumbHeight;
         int thumbY = top + Mth.floor((float)travel * ((float)this.scrollByPage[this.page] / (float)maximum));
         graphics.fill(trackX - 1, thumbY, trackX + 4, thumbY + thumbHeight, -9022182);
         graphics.fill(trackX, thumbY + 1, trackX + 3, thumbY + thumbHeight - 1, -4814035);
      }
   }

   private int measurePageContentHeight() {
      if (this.font == null) {
         return 1;
      } else if (this.page == 1) {
         int warning = Math.max(38, 8 + this.font.split(Component.translatable("book.jojo.spin.page_1.warning"), 198).size() * 11);
         int acceptance = 25 + this.font.split(Component.translatable("book.jojo.spin.warning_accept_body"), 230).size() * 10;
         return warning + 10 + acceptance + 5;
      } else {
         int height = 10 + Math.max(1, this.font.split(this.quoteForPage(), 228).size()) * 10;
         height += 7;
         height += 20 + Math.max(1, this.font.split(this.instructionForPage(), 230).size()) * 10;
         height += 7;
         if (this.page == 4) {
            int objectiveText = 20 + Math.max(1, this.font.split(this.objectiveForPage(), 230).size()) * 10;
            height += objectiveText + 28;
         } else if (this.page == 5) {
            int objectiveText = 20 + Math.max(1, this.font.split(this.objectiveForPage(), 136).size()) * 10;
            height += Math.max(70, objectiveText + 16);
         } else if (this.page == 6) {
            int objectiveText = 20 + Math.max(1, this.font.split(this.objectiveForPage(), 230).size()) * 10;
            height += objectiveText + 42;
         } else {
            height += 20 + Math.max(1, this.font.split(this.objectiveForPage(), 230).size()) * 10;
         }

         height += 7;
         Component unlockHeading = Component.translatable("book.jojo.spin.section.unlock");
         int unlockWidth = 246 - this.font.width(unlockHeading) - 18;
         height += Math.max(20, 10 + this.font.split(this.unlockForPage(), unlockWidth).size() * 10);
         return height + 5;
      }
   }

   private int viewportHeight() {
      return 121;
   }

   private int maxScroll() {
      return Math.max(0, this.measuredContentHeight - this.viewportHeight());
   }

   private void clampScroll() {
      this.scrollByPage[this.page] = Mth.clamp(this.scrollByPage[this.page], 0, this.maxScroll());
   }

   private void scrollBy(int amount) {
      this.measuredContentHeight = this.measurePageContentHeight();
      this.scrollByPage[this.page] = Mth.clamp(this.scrollByPage[this.page] + amount, 0, this.maxScroll());
   }

   private boolean isInsideContent(double mouseX, double mouseY) {
      int left = (this.width - 338) / 2;
      int top = (this.height - 224) / 2;
      int x = left + 49;
      int y = top + 66;
      return mouseX >= (double)x && mouseX <= (double)(x + 246 + 8) && mouseY >= (double)y && mouseY <= (double)(top + 224 - 37);
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
      if (this.isInsideContent(mouseX, mouseY) && this.maxScroll() > 0) {
         this.scrollBy((int)Math.round(-delta * 18.0));
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, delta);
      }
   }

   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      switch (keyCode) {
         case 264:
            this.scrollBy(18);
            return true;
         case 265:
            this.scrollBy(-18);
            return true;
         case 266:
            this.scrollBy(-this.viewportHeight());
            return true;
         case 267:
            this.scrollBy(this.viewportHeight());
            return true;
         case 268:
            this.scrollByPage[this.page] = 0;
            return true;
         case 269:
            this.measuredContentHeight = this.measurePageContentHeight();
            this.scrollByPage[this.page] = this.maxScroll();
            return true;
         default:
            return super.keyPressed(keyCode, scanCode, modifiers);
      }
   }

   private void drawPageTabs(GuiGraphics graphics, int left, int top) {
      int tabX = left + 338 - 13;

      for (int tab = 1; tab <= 7; tab++) {
         int tabY = top + 20 + (tab - 1) * 25;
         boolean unlocked = tab <= this.highestUnlockedPage();
         boolean selected = tab == this.page;
         int color = selected ? -4814035 : (unlocked ? -8693204 : -12963800);
         graphics.fill(tabX, tabY, tabX + 17, tabY + 19, color);
         graphics.fill(tabX + 1, tabY + 1, tabX + 16, tabY + 18, selected ? -1784713 : (unlocked ? -4614827 : -10332339));
         String marker = unlocked ? Integer.toString(tab) : "×";
         graphics.drawCenteredString(this.font, marker, tabX + 8, tabY + 6, unlocked ? -13819881 : -4674142);
      }
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0) {
         int left = (this.width - 338) / 2;
         int top = (this.height - 224) / 2;
         int tabX = left + 338 - 13;

         for (int tab = 1; tab <= this.highestUnlockedPage(); tab++) {
            int tabY = top + 20 + (tab - 1) * 25;
            if (mouseX >= (double)tabX && mouseX < (double)(tabX + 17) && mouseY >= (double)tabY && mouseY < (double)(tabY + 19)) {
               if (this.page != tab) {
                  this.page = tab;
                  this.measuredContentHeight = this.measurePageContentHeight();
                  this.clampScroll();
                  this.updateButtons();
                  this.sendPageViewed();
               }

               return true;
            }
         }
      }

      return super.mouseClicked(mouseX, mouseY, button);
   }

   private void renderLockedTabTooltip(GuiGraphics graphics, int left, int top, int mouseX, int mouseY) {
      int tabX = left + 338 - 13;

      for (int tab = this.highestUnlockedPage() + 1; tab <= 7; tab++) {
         int tabY = top + 20 + (tab - 1) * 25;
         if (mouseX >= tabX && mouseX < tabX + 17 && mouseY >= tabY && mouseY < tabY + 19) {
            Component tip;
            if (tab == 6) {
               tip = Component.translatable("book.jojo.spin.page_locked_act2");
            } else if (tab == 7 && this.unlockedTuskAct > 0 && this.unlockedTuskAct < 3) {
               tip = Component.translatable("book.jojo.spin.page_locked_act3");
            } else if (tab == 7) {
               tip = Component.translatable("book.jojo.spin.page_locked", new Object[]{4});
            } else {
               tip = Component.translatable("book.jojo.spin.page_locked", new Object[]{tab - 2});
            }
            graphics.renderTooltip(this.font, tip, mouseX, mouseY);
            return;
         }
      }
   }

   private void drawFooter(GuiGraphics graphics, int left, int top) {
      graphics.drawCenteredString(this.font, Component.translatable("book.jojo.spin.page_number", new Object[]{this.page, 7}), left + 169, top + 224 - 23, -9413304);
      graphics.drawString(this.font, Component.translatable("book.jojo.spin.signature"), left + 51, top + 224 - 23, -9022182, false);
   }

   private String pageKeyPrefix() {
      if (this.page == 6) {
         return "book.jojo.spin.page_act3";
      }
      int mappedPage = this.page == 7 ? 6 : this.page;
      return "book.jojo.spin.page_" + mappedPage;
   }

   private Component titleForPage() {
      return Component.translatable(this.pageKeyPrefix() + ".title");
   }

   private Component quoteForPage() {
      return Component.translatable(this.pageKeyPrefix() + ".quote");
   }

   private Component instructionForPage() {
      return this.page == 4
         ? Component.translatable(this.corpseBound ? "book.jojo.spin.page_4.instruction_bound" : "book.jojo.spin.page_4.instruction_unbound")
         : Component.translatable(this.pageKeyPrefix() + ".instruction");
   }

   private Component objectiveForPage() {
      MutableComponent objective = Component.translatable(this.pageKeyPrefix() + ".objective");
      if (this.page == 3) {
         objective.append(" ").append(Component.translatable("book.jojo.spin.page_3.companion_note"));
      }

      return objective;
   }

   private Component unlockForPage() {
      return Component.translatable(this.pageKeyPrefix() + ".unlock");
   }

   private void renderGoldenRatioClues(GuiGraphics graphics, int centerX, int centerY) {
      if (this.sunflowerObserved || this.nautilusObserved) {
         double geometryWidth = 34.0;
         double geometryHeight = geometryWidth / GoldenRatioGeometry.PHI;
         double scale = 40.0 / geometryWidth;
         int halfWidth = Mth.floor(geometryWidth * scale * 0.5);
         int halfHeight = Mth.floor(geometryHeight * scale * 0.5);
         int left = centerX - halfWidth;
         int right = centerX + halfWidth;
         int top = centerY - halfHeight;
         int bottom = centerY + halfHeight;
         drawGlowingOutline(graphics, left, top, right, bottom);
         GoldenRatioGeometry.Construction construction = GoldenRatioGeometry.build(geometryWidth, geometryHeight, 8);

         for (GoldenRatioGeometry.Line line : construction.divisions()) {
            drawGlowingLine(
               graphics,
               goldenRatioScreenX(centerX, scale, line.x0()),
               goldenRatioScreenY(centerY, scale, line.y0()),
               goldenRatioScreenX(centerX, scale, line.x1()),
               goldenRatioScreenY(centerY, scale, line.y1())
            );
         }

         if (this.sunflowerObserved && this.nautilusObserved) {
            for (GoldenRatioGeometry.Arc arc : construction.arcs()) {
               drawGoldenQuarterArc(graphics, centerX, centerY, scale, arc);
            }
         }

         drawOutline(graphics, left - 1, top - 1, right + 1, bottom + 1, -34278);
      }
   }

   private static void drawGoldenQuarterArc(GuiGraphics graphics, int centerX, int centerY, double scale, GoldenRatioGeometry.Arc arc) {
      int steps = Math.max(5, Mth.ceil(arc.radius() * scale * 1.8));
      double previousAngle = arc.startRadians();
      int previousX = goldenRatioScreenX(centerX, scale, arc.centerX() + Math.cos(previousAngle) * arc.radius());
      int previousY = goldenRatioScreenY(centerY, scale, arc.centerY() + Math.sin(previousAngle) * arc.radius());

      for (int step = 1; step <= steps; step++) {
         double progress = (double)step / (double)steps;
         double angle = Mth.lerp(progress, arc.startRadians(), arc.endRadians());
         int nextX = goldenRatioScreenX(centerX, scale, arc.centerX() + Math.cos(angle) * arc.radius());
         int nextY = goldenRatioScreenY(centerY, scale, arc.centerY() + Math.sin(angle) * arc.radius());
         drawGlowingLine(graphics, previousX, previousY, nextX, nextY);
         previousX = nextX;
         previousY = nextY;
      }
   }

   private static int goldenRatioScreenX(int center, double scale, double value) {
      return center + (int)Math.round(value * scale);
   }

   private static int goldenRatioScreenY(int center, double scale, double value) {
      return center - (int)Math.round(value * scale);
   }

   private static void drawGlowingOutline(GuiGraphics graphics, int left, int top, int right, int bottom) {
      drawOutline(graphics, left - 1, top - 1, right + 1, bottom + 1, 1442828874);
      drawOutline(graphics, left, top, right, bottom, -9878);
   }

   private static void drawGlowingLine(GuiGraphics graphics, int x0, int y0, int x1, int y1) {
      drawLine(graphics, x0 - 1, y0, x1 - 1, y1, 1442828874);
      drawLine(graphics, x0 + 1, y0, x1 + 1, y1, 1442828874);
      drawLine(graphics, x0, y0 - 1, x1, y1 - 1, 1442828874);
      drawLine(graphics, x0, y0 + 1, x1, y1 + 1, 1442828874);
      drawLine(graphics, x0, y0, x1, y1, -9878);
   }

   private void drawLines(GuiGraphics graphics, List<FormattedCharSequence> lines, int x, int y, int color, int lineHeight) {
      for (int i = 0; i < lines.size(); i++) {
         graphics.drawString(this.font, lines.get(i), x, y + i * lineHeight, color, false);
      }
   }

   private static void drawOutline(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
      graphics.hLine(left, right - 1, top, color);
      graphics.hLine(left, right - 1, bottom - 1, color);
      graphics.vLine(left, top, bottom - 1, color);
      graphics.vLine(right - 1, top, bottom - 1, color);
   }

   private static void drawLine(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
      int dx = Math.abs(x1 - x0);
      int dy = Math.abs(y1 - y0);
      int sx = x0 < x1 ? 1 : -1;
      int sy = y0 < y1 ? 1 : -1;
      int error = dx - dy;

      while (true) {
         graphics.fill(x0, y0, x0 + 1, y0 + 1, color);
         if (x0 == x1 && y0 == y1) {
            return;
         }

         int twiceError = error * 2;
         if (twiceError > -dy) {
            error -= dy;
            x0 += sx;
         }

         if (twiceError < dx) {
            error += dx;
            y0 += sy;
         }
      }
   }

   public boolean isPauseScreen() {
      return false;
   }
}
