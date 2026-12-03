package net.samuel.softandwet.fabric.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class SoftAndWetConfigScreen extends Screen {
   private final Screen parent;

   public SoftAndWetConfigScreen(Screen parent) {
      super(Component.translatable("config.softandwet.title"));
      this.parent = parent;
   }

   protected void init() {
      int buttonWidth = Math.min(300, this.width - 24);
      this.addRenderableWidget(
         CycleButton.<SoftAndWetClientConfig.PlunderMenuMode>builder(
               mode -> Component.translatable("config.softandwet.plunder_mode." + mode.name().toLowerCase(Locale.ROOT))
            )
            .withValues(SoftAndWetClientConfig.PlunderMenuMode.values())
            .withInitialValue(SoftAndWetClientConfig.get().plunderMenuMode)
            .create(
               (this.width - buttonWidth) / 2,
               this.height / 2 - 32,
               buttonWidth,
               20,
               Component.translatable("config.softandwet.plunder_mode"),
               (button, value) -> SoftAndWetClientConfig.get().plunderMenuMode = value
            )
      );
      this.addRenderableWidget(
         CycleButton.onOffBuilder(SoftAndWetClientConfig.get().plunderWithoutStand)
            .create(
               (this.width - buttonWidth) / 2,
               this.height / 2 - 8,
               buttonWidth,
               20,
               Component.translatable("config.softandwet.plunder_without_stand"),
               (button, value) -> SoftAndWetClientConfig.get().plunderWithoutStand = value
            )
      );
      this.addRenderableWidget(
         CycleButton.onOffBuilder(SoftAndWetClientConfig.get().allBubblesAreBlue)
            .create(
               (this.width - buttonWidth) / 2,
               this.height / 2 + 16,
               buttonWidth,
               20,
               Component.translatable("config.softandwet.all_bubbles_blue"),
               (button, value) -> SoftAndWetClientConfig.get().allBubblesAreBlue = value
            )
      );
      this.addRenderableWidget(
         Button.builder(CommonComponents.GUI_DONE, button -> this.onClose()).bounds((this.width - 150) / 2, this.height - 32, 150, 20).build()
      );
   }

   public void onClose() {
      SoftAndWetClientConfig.save();
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }
   }

   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      graphics.drawCenteredString(this.font, this.title, this.width / 2, 24, -1);
      super.render(graphics, mouseX, mouseY, partialTick);
   }
}
