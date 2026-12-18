package com.blockclover.client.camera;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ScreenEvent.Init.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class CloverCameraSetupScreen extends Screen {
   private static final String KEY = "blockclover.camera_setup.";
   private static final StatSheetPaint.Pal PALETTE = new StatSheetPaint.Pal(CloverUiThemes.grimoire());
   private final PauseScreen parent;
   private final CloverCameraPreviewFrame frame = new CloverCameraPreviewFrame();
   private final CloverUiTexture chrome = new CloverUiTexture("camera_setup");
   private final CloverCameraSetupScreen.FramingSlider[] sliders = new CloverCameraSetupScreen.FramingSlider[CloverCameraSetupScreen.Setting.values().length];
   private final NumberFormat number;
   private CameraType previousCamera;
   private CloverClientConfig.Framing draft;
   private int crosshair = 100;
   private int adaptiveSight = 70;
   private boolean outline;
   private CloverCameraSetupScreen.Box outlineBox;
   private CloverCameraSetupScreen.ActionButton outlineButton;
   private boolean labels;
   private CloverCameraSetupScreen.Box labelsBox;
   private CloverCameraSetupScreen.ActionButton labelsButton;
   private CloverTexelSurface paper;
   private CloverTexelFrame layoutFrame;
   private int originX;
   private int originY;
   private int bookWidth;
   private int bookHeight;
   private CloverCameraSetupScreen.Box preview;
   private CloverCameraSetupScreen.Box sidebar;

   public CloverCameraSetupScreen(PauseScreen parent) {
      super(tr("title"));
      this.parent = parent;
      this.draft = CloverClientConfig.savedFraming();
      this.crosshair = CloverClientConfig.crosshairSize();
      this.adaptiveSight = CloverClientConfig.savedAdaptiveSight();
      this.outline = CloverClientConfig.characterOutline();
      this.labels = CloverClientConfig.statusLabels();
      this.number = NumberFormat.getNumberInstance(Locale.forLanguageTag(this.minecraft.getLanguageManager().getSelected().replace('_', '-')));
      this.number.setMaximumFractionDigits(2);
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(CloverCameraPreviewFrame::register);
      NeoForge.EVENT_BUS.addListener(CloverCameraSetupScreen::addMenuEntry);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (Minecraft.getInstance().gui.screen() instanceof CloverCameraSetupScreen screen) {
            screen.frame.capture();
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (Minecraft.getInstance().gui.screen() instanceof CloverCameraSetupScreen) {
            event.setCanceled(true);
         }
      });
   }

   private static void addMenuEntry(Post event) {
      if (event.getScreen() instanceof PauseScreen pause && pause.showsPauseMenu() && Minecraft.getInstance().player != null) {
         int bottom = event.getListenersList()
            .stream()
            .filter(AbstractWidget.class::isInstance)
            .map(AbstractWidget.class::cast)
            .mapToInt(w -> w.getY() + w.getHeight())
            .max()
            .orElse(pause.height / 2);
         event.addListener(
            Button.builder(tr("title"), b -> Minecraft.getInstance().gui.setScreen(new CloverCameraSetupScreen(pause)))
               .bounds(pause.width / 2 - 102, Math.min(bottom + 4, pause.height - 21), 204, 20)
               .build()
         );
      }
   }

   private static Component tr(String key, Object... args) {
      return Component.translatable("blockclover.camera_setup." + key, args);
   }

   public void added() {
      this.previousCamera = this.minecraft.options.getCameraType();
      this.minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      CloverClientConfig.previewFraming(this.draft);
      CloverClientConfig.previewAdaptiveSight(this.adaptiveSight);
   }

   public void removed() {
      CloverClientConfig.clearFramingPreview();
      CloverClientConfig.clearAdaptiveSightPreview();
      CloverClientConfig.clearCharacterOutlinePreview();
      CloverClientConfig.previewStatusLabels(null);
      this.minecraft.options.setCameraType(CloverTaskCamera.sanitizeRestore(this.previousCamera));
      this.frame.retire();
      this.chrome.dispose();
   }

   public CloverTexelFrame layoutFrame() {
      return this.layoutFrame;
   }

   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }

   protected void init() {
      this.layoutFrame = CloverTexelFrame.menu(this.minecraft.getWindow());
      this.bookWidth = Math.min(680, Math.max(200, this.layoutFrame.cols() - 10));
      this.bookHeight = Math.min(350, Math.max(180, this.layoutFrame.rows() - 12));
      this.originX = this.layoutFrame.centreX(this.bookWidth);
      this.originY = this.layoutFrame.centreY(this.bookHeight);
      int top = 30;
      int margin = 7;
      int gap = 5;
      boolean stack = this.bookWidth < 370 && this.bookHeight >= 300;
      if (stack) {
         int controlHeight = 173;
         this.sidebar = new CloverCameraSetupScreen.Box(margin, this.bookHeight - margin - controlHeight, this.bookWidth - 2 * margin, controlHeight);
         this.preview = new CloverCameraSetupScreen.Box(margin, top, this.sidebar.w, this.sidebar.y - gap - top);
      } else {
         int controlWidth = Math.max(143, (this.bookWidth - 2 * margin - gap) * 38 / 100);
         this.sidebar = new CloverCameraSetupScreen.Box(this.bookWidth - margin - controlWidth, top, controlWidth, this.bookHeight - top - margin);
         this.preview = new CloverCameraSetupScreen.Box(margin, top, this.sidebar.x - gap - margin, this.sidebar.h);
      }

      this.paper = new CloverTexelSurface(this.bookWidth, this.bookHeight);
      StatSheetPaint.panel(this.paper, 0, 0, this.bookWidth, this.bookHeight, PALETTE, "cover", null, false, 41, 5, false);
      StatSheetPaint.medallion(this.paper, 18, 15, 9, PALETTE, PALETTE.glow.b());
      StatSheetPaint.cloverSprig(this.paper, 18, 15, PALETTE, null);
      this.paper.type(this.title.getString(), 35, 10, CloverTexelSurface.Text.of("display").colour(PALETTE.hi));
      this.paper.rect(this.preview.x - 1, this.preview.y - 1, this.preview.w + 2, this.preview.h + 2, PALETTE.gold.b());
      StatSheetPaint.panel(this.paper, this.sidebar.x, this.sidebar.y, this.sidebar.w, this.sidebar.h, PALETTE, "parchment", null, false, 29, 3, true);
      int left = this.sidebar.x + 9;
      int innerW = this.sidebar.w - 18;
      int buttonY = this.sidebar.y + this.sidebar.h - 23;
      int resetY = buttonY - 18;
      int labelsY = resetY - 18;
      int outlineY = labelsY - 18;
      int stride = (outlineY - this.sidebar.y - 8) / CloverCameraSetupScreen.Setting.values().length;

      for (CloverCameraSetupScreen.Setting setting : CloverCameraSetupScreen.Setting.values()) {
         int rowY = this.sidebar.y + 6 + setting.ordinal() * stride;
         this.paper.type(tr(setting.label).getString(), left, rowY, CloverTexelSurface.Text.of("text").colour(PALETTE.parchInk));
         int barY = rowY + Math.min(19, stride - 13);
         CloverCameraSetupScreen.Box bar = new CloverCameraSetupScreen.Box(left, barY, innerW, 10);
         this.sliders[setting.ordinal()] = (CloverCameraSetupScreen.FramingSlider)this.addRenderableWidget(
            new CloverCameraSetupScreen.FramingSlider(setting, bar)
         );
         CloverTexelSurface.Text ends = CloverTexelSurface.Text.of("text").colour(6640180);
         if (stride >= 34) {
            this.paper.type(tr(setting.low).getString(), left, barY + 11, ends);
            this.paper.type(tr(setting.high).getString(), left + innerW, barY + 11, ends.align(CloverTexelSurface.Align.RIGHT));
            if (setting == CloverCameraSetupScreen.Setting.SHOULDER) {
               this.paper.type(tr("center").getString(), left + innerW / 2, barY + 11, ends.align(CloverTexelSurface.Align.CENTRE));
            }
         }
      }

      this.paper.hline(left, outlineY - 2, innerW, PALETTE.goldDim.b());
      this.outlineBox = new CloverCameraSetupScreen.Box(left, outlineY, innerW, 15);
      this.outlineButton = (CloverCameraSetupScreen.ActionButton)this.addRenderableWidget(
         new CloverCameraSetupScreen.ActionButton(this.outlineBox, Component.empty(), () -> this.previewOutline(!this.outline))
      );
      this.paintOutlineButton();
      this.labelsBox = new CloverCameraSetupScreen.Box(left, labelsY, innerW, 15);
      this.labelsButton = (CloverCameraSetupScreen.ActionButton)this.addRenderableWidget(
         new CloverCameraSetupScreen.ActionButton(this.labelsBox, Component.empty(), () -> this.previewLabels(!this.labels))
      );
      this.paintLabelsButton();
      this.addAction("defaults", new CloverCameraSetupScreen.Box(left, resetY, innerW, 15), () -> {
         this.crosshair = 100;
         this.adaptiveSight = 70;
         CloverClientConfig.previewAdaptiveSight(this.adaptiveSight);
         this.previewOutline(true);
         this.previewLabels(true);
         this.apply(CloverClientConfig.Framing.DEFAULTS);
      });
      int half = (innerW - 4) / 2;
      this.addAction("cancel", new CloverCameraSetupScreen.Box(left, buttonY, half, 16), this::onClose);
      this.addAction("save", new CloverCameraSetupScreen.Box(left + half + 4, buttonY, innerW - half - 4, 16), () -> {
         CloverClientConfig.saveFraming(this.draft);
         CloverClientConfig.saveCrosshair(this.crosshair);
         CloverClientConfig.saveAdaptiveSight(this.adaptiveSight);
         CloverClientConfig.saveCharacterOutline(this.outline);
         CloverClientConfig.saveStatusLabels(this.labels);
         this.onClose();
      });
      this.chrome.upload(this.paper);
   }

   private int guiX(int texelX) {
      return Math.round((float)(this.originX + texelX * this.layoutFrame.t()) / this.layoutFrame.guiScale());
   }

   private int guiY(int texelY) {
      return Math.round((float)(this.originY + texelY * this.layoutFrame.t()) / this.layoutFrame.guiScale());
   }

   private int guiW(int texelX, int texelW) {
      return Math.max(1, this.guiX(texelX + texelW) - this.guiX(texelX));
   }

   private int guiH(int texelY, int texelH) {
      return Math.max(1, this.guiY(texelY + texelH) - this.guiY(texelY));
   }

   private void addAction(String key, CloverCameraSetupScreen.Box box, Runnable action) {
      Component label = tr(key);
      StatSheetPaint.button(this.paper, box.x, box.y, box.w, box.h, PALETTE, key.equals("save") ? "primary" : "normal", label.getString(), "text");
      this.addRenderableWidget(new CloverCameraSetupScreen.ActionButton(box, label, action));
   }

   private void previewOutline(boolean enabled) {
      this.outline = enabled;
      CloverClientConfig.previewCharacterOutline(enabled);
      this.paintOutlineButton();
      this.chrome.upload(this.paper);
   }

   private void paintOutlineButton() {
      Component label = tr("outline", Component.translatable(this.outline ? "options.on" : "options.off"));
      this.outlineButton.setMessage(label);
      StatSheetPaint.button(
         this.paper, this.outlineBox.x, this.outlineBox.y, this.outlineBox.w, this.outlineBox.h, PALETTE, "normal", label.getString(), "text"
      );
   }

   private void previewLabels(boolean enabled) {
      this.labels = enabled;
      CloverClientConfig.previewStatusLabels(enabled);
      this.paintLabelsButton();
      this.chrome.upload(this.paper);
   }

   private void paintLabelsButton() {
      Component label = tr("status_labels", Component.translatable(this.labels ? "options.on" : "options.off"));
      this.labelsButton.setMessage(label);
      StatSheetPaint.button(this.paper, this.labelsBox.x, this.labelsBox.y, this.labelsBox.w, this.labelsBox.h, PALETTE, "normal", label.getString(), "text");
   }

   private void apply(CloverClientConfig.Framing value) {
      this.draft = value;
      CloverClientConfig.previewFraming(value);

      for (CloverCameraSetupScreen.FramingSlider slider : this.sliders) {
         slider.sync();
      }
   }

   private double selected(CloverCameraSetupScreen.Setting setting) {
      return switch (setting) {
         case DISTANCE -> this.draft.distance();
         case SHOULDER -> this.draft.shift();
         case HEIGHT -> this.draft.height();
         case CROSSHAIR -> this.crosshair;
         case ADAPTIVE_SIGHT -> this.adaptiveSight;
      };
   }

   private Component readout(CloverCameraSetupScreen.Setting setting) {
      double v = this.selected(setting);

      return switch (setting) {
         case DISTANCE -> this.blocks(v);
         case SHOULDER -> v == 0.0 ? tr("center") : tr(v < 0.0 ? "left_value" : "right_value", this.number.format(Math.abs(v)));
         case HEIGHT -> tr(
            "height_value", this.blocks(CloverCameraMath.cameraRise(this.draft.distance(), v)), this.number.format(CloverCameraMath.heightTilt(v))
         );
         case CROSSHAIR -> tr("percent", (int)v);
         case ADAPTIVE_SIGHT -> v <= 0.0 ? tr("off") : tr("percent", (int)Math.round(v));
      };
   }

   private Component blocks(double amount) {
      return tr(amount == 1.0 ? "block" : "blocks", this.number.format(amount));
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      g.fill(0, 0, this.width, this.height, -1105782769);
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      CloverTexelFrame now = CloverTexelFrame.menu(this.minecraft.getWindow());
      if (!now.equals(this.layoutFrame)) {
         this.rebuildWidgets();
      }

      if (this.chrome.id() == null) {
         this.chrome.upload(this.paper);
      }

      this.layoutFrame.push(g.pose(), this.originX, this.originY);
      this.chrome.draw(g, 0, 0);
      g.nextStratum();
      this.frame.draw(g, this.preview.x, this.preview.y, this.preview.w, this.preview.h);
      g.nextStratum();
      Component caption = tr("preview");
      int left = this.preview.x + 4;
      int bottom = this.preview.y + this.preview.h - 4;
      g.fill(left, bottom - 12, left + this.font.width(caption) + 7, bottom, -618322146);
      g.text(this.font, caption, left + 3, bottom - 10, -661816, false);
      g.pose().popMatrix();
      CloverCrosshair.drawAt(g, this.guiX(this.preview.x + this.preview.w / 2), this.guiY(this.preview.y + this.preview.h / 2), this.crosshair);
      super.extractRenderState(g, mouseX, mouseY, partial);
   }

   private final class ActionButton extends Button {
      private final CloverCameraSetupScreen.Box box;

      ActionButton(CloverCameraSetupScreen.Box box, Component label, Runnable action) {
         Objects.requireNonNull(CloverCameraSetupScreen.this);
         super(
            CloverCameraSetupScreen.this.guiX(box.x),
            CloverCameraSetupScreen.this.guiY(box.y),
            CloverCameraSetupScreen.this.guiW(box.x, box.w),
            CloverCameraSetupScreen.this.guiH(box.y, box.h),
            label,
            b -> action.run(),
            DEFAULT_NARRATION
         );
         this.box = box;
      }

      protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
         if (this.isHoveredOrFocused()) {
            CloverCameraSetupScreen.this.layoutFrame.push(g.pose(), CloverCameraSetupScreen.this.originX, CloverCameraSetupScreen.this.originY);
            g.outline(this.box.x, this.box.y, this.box.w, this.box.h, -2307688);
            g.pose().popMatrix();
         }
      }
   }

   private record Box(int x, int y, int w, int h) {
   }

   private final class FramingSlider extends AbstractSliderButton {
      private final CloverCameraSetupScreen.Setting setting;
      private final CloverCameraSetupScreen.Box box;
      private Component display;

      FramingSlider(CloverCameraSetupScreen.Setting setting, CloverCameraSetupScreen.Box b) {
         Objects.requireNonNull(CloverCameraSetupScreen.this);
         super(
            CloverCameraSetupScreen.this.guiX(b.x),
            CloverCameraSetupScreen.this.guiY(b.y),
            CloverCameraSetupScreen.this.guiW(b.x, b.w),
            CloverCameraSetupScreen.this.guiH(b.y, b.h),
            CloverCameraSetupScreen.tr(setting.label),
            0.0
         );
         this.display = Component.empty();
         this.setting = setting;
         this.box = b;
         this.sync();
      }

      void sync() {
         this.value = (CloverCameraSetupScreen.this.selected(this.setting) - this.setting.min) / (this.setting.max - this.setting.min);
         this.updateMessage();
      }

      protected void updateMessage() {
         this.display = CloverCameraSetupScreen.this.readout(this.setting);
         this.setMessage(CloverCameraSetupScreen.tr("slider", CloverCameraSetupScreen.tr(this.setting.label), this.display));
      }

      protected void applyValue() {
         double v = this.setting.min + Math.round(this.value * (this.setting.max - this.setting.min) / this.setting.step) * this.setting.step;
         if (this.setting == CloverCameraSetupScreen.Setting.CROSSHAIR) {
            CloverCameraSetupScreen.this.crosshair = (int)Math.round(v);
            this.updateMessage();
         } else if (this.setting == CloverCameraSetupScreen.Setting.ADAPTIVE_SIGHT) {
            CloverCameraSetupScreen.this.adaptiveSight = (int)Math.round(v);
            CloverClientConfig.previewAdaptiveSight(CloverCameraSetupScreen.this.adaptiveSight);
            this.updateMessage();
         } else {
            CloverCameraSetupScreen.this.apply(switch (this.setting) {
               case DISTANCE -> new CloverClientConfig.Framing(v, CloverCameraSetupScreen.this.draft.shift(), CloverCameraSetupScreen.this.draft.height());
               case SHOULDER -> new CloverClientConfig.Framing(CloverCameraSetupScreen.this.draft.distance(), v, CloverCameraSetupScreen.this.draft.height());
               case HEIGHT -> new CloverClientConfig.Framing(CloverCameraSetupScreen.this.draft.distance(), CloverCameraSetupScreen.this.draft.shift(), v);
               case CROSSHAIR, ADAPTIVE_SIGHT -> CloverCameraSetupScreen.this.draft;
            });
         }
      }

      private void setValueFromTexelMouse(MouseButtonEvent event) {
         double tx = (event.x() * CloverCameraSetupScreen.this.layoutFrame.guiScale() - CloverCameraSetupScreen.this.originX)
            / CloverCameraSetupScreen.this.layoutFrame.t();
         this.setValue((tx - (this.box.x + 4)) / Math.max(1.0, (double)(this.box.w - 8)));
      }

      public void onClick(MouseButtonEvent event, boolean doubleClick) {
         this.dragging = this.active;
         this.setValueFromTexelMouse(event);
      }

      protected void onDrag(MouseButtonEvent event, double dx, double dy) {
         this.setValueFromTexelMouse(event);
      }

      public boolean keyPressed(KeyEvent event) {
         double step = this.setting.step / (this.setting.max - this.setting.min);
         switch (event.key()) {
            case 262:
            case 265:
               this.setValue(this.value + step);
               break;
            case 263:
            case 264:
               this.setValue(this.value - step);
               break;
            case 266:
            case 267:
            default:
               return super.keyPressed(event);
            case 268:
               this.setValue(0.0);
               break;
            case 269:
               this.setValue(1.0);
         }

         return true;
      }

      public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
         CloverCameraSetupScreen.this.layoutFrame.push(g.pose(), CloverCameraSetupScreen.this.originX, CloverCameraSetupScreen.this.originY);
         int left = this.box.x;
         int top = this.box.y;
         int right = left + this.box.w;
         int mid = top + this.box.h / 2;
         g.fill(left, mid - 2, right, mid + 2, -11319506);
         g.fill(left + 1, mid - 1, right - 1, mid + 1, -7834292);
         int center = left + 4 + (int)Math.round(this.value * (this.box.w - 8));
         g.fill(center - 3, top, center + 3, top + this.box.h, -14600151);
         g.fill(center - 2, top + 1, center + 2, top + this.box.h - 1, -10910363);
         if (this.isHoveredOrFocused()) {
            g.outline(left - 1, top - 1, this.box.w + 2, this.box.h + 2, -11570348);
         }

         g.text(CloverCameraSetupScreen.this.font, this.display, right - CloverCameraSetupScreen.this.font.width(this.display), top - 9, -14072528, false);
         g.pose().popMatrix();
      }
   }

   private static enum Setting {
      DISTANCE("distance", 1.0, 8.0, 0.5, "near", "far"),
      SHOULDER("shoulder", -1.5, 1.5, 0.25, "left", "right"),
      HEIGHT("height", 0.0, 1.5, 0.25, "default", "high"),
      CROSSHAIR("crosshair", 50.0, 200.0, 25.0, "small", "large"),
      ADAPTIVE_SIGHT("adaptive_sight", 0.0, 100.0, 5.0, "off", "strong");

      final String label;
      final String low;
      final String high;
      final double min;
      final double max;
      final double step;

      private Setting(String label, double min, double max, double step, String low, String high) {
         this.label = label;
         this.min = min;
         this.max = max;
         this.step = step;
         this.low = low;
         this.high = high;
      }
   }
}
