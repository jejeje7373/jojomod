package net.arna.jcraft.client.gui.hud;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientGuiEvent.RenderHud;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Function;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.client.JClientConfig;
import net.arna.jcraft.client.JCraftClient;
import net.arna.jcraft.common.util.ColorUtils;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

public final class JCraftAbilityHud {
   public static final ResourceLocation GUI_ICONS_TEXTURE = new ResourceLocation("textures/gui/icons.png");
   private static final ResourceLocation BORDER = JCraft.id("textures/gui/ability_icons/border.png");
   private static final ResourceLocation OVERLAY = JCraft.id("textures/gui/ability_icons/overlay.png");
   static final JCraftAbilityHud.IconPos ICON = new JCraftAbilityHud.IconPos("icon", 10, 72);
   private static final int iconSpacing = 8;
   private static final JCraftAbilityHud.IconPos LIGHT = new JCraftAbilityHud.IconPos("light", 0, 16);
   private static final JCraftAbilityHud.IconPos HEAVY = new JCraftAbilityHud.IconPos("heavy", 0, 40);
   private static final JCraftAbilityHud.IconPos BARRAGE = new JCraftAbilityHud.IconPos("barrage", 0, 64);
   private static final JCraftAbilityHud.IconPos ULT = new JCraftAbilityHud.IconPos("ult", 0, 184);
   private static final JCraftAbilityHud.IconPos SPECIAL_1 = new JCraftAbilityHud.IconPos("special1", 0, 112);
   private static final JCraftAbilityHud.IconPos SPECIAL_2 = new JCraftAbilityHud.IconPos("special2", 0, 136);
   private static final JCraftAbilityHud.IconPos SPECIAL_3 = new JCraftAbilityHud.IconPos("special3", 0, 160);
   private static final JCraftAbilityHud.IconPos UTILITY = new JCraftAbilityHud.IconPos("utility", 0, 88);
   private static final JCraftAbilityHud.IconPos MID_SPECIAL_1 = new JCraftAbilityHud.IconPos("special1", 24, 88);
   private static final JCraftAbilityHud.IconPos MID_SPECIAL_2 = new JCraftAbilityHud.IconPos("special2", 24, 112);
   private static final JCraftAbilityHud.IconPos MID_SPECIAL_3 = new JCraftAbilityHud.IconPos("special3", 24, 136);
   private static final JCraftAbilityHud.IconPos MID_ULT = new JCraftAbilityHud.IconPos("ult", 24, 160);
   private static final JCraftAbilityHud.IconPos COMBO_BREAKER = new JCraftAbilityHud.IconPos("combobreaker", 24, 16);
   private static final JCraftAbilityHud.IconPos COOLDOWN_CANCEL = new JCraftAbilityHud.IconPos("cooldowncancel", 24, 40);
   private static final JCraftAbilityHud.IconPos DASH = new JCraftAbilityHud.IconPos("dash", 24, 64);
   private static final JCraftAbilityHud.IconPos MANDOM_UTILITY = new JCraftAbilityHud.IconPos("utility", 24, 88);
   private static final JCraftAbilityHud.IconPos MANDOM_ULT = new JCraftAbilityHud.IconPos("ult", 24, 112);
   private static final JCraftAbilityHud.IconPos SPEC_HEAVY = new JCraftAbilityHud.IconPos("heavy", 0, 40);
   private static final JCraftAbilityHud.IconPos SPEC_BARRAGE = new JCraftAbilityHud.IconPos("barrage", 0, 64);
   private static final JCraftAbilityHud.IconPos SPEC_SPECIAL_1 = new JCraftAbilityHud.IconPos("special1", 0, 88);
   private static final JCraftAbilityHud.IconPos SPEC_SPECIAL_2 = new JCraftAbilityHud.IconPos("special2", 0, 112);
   private static final JCraftAbilityHud.IconPos SPEC_SPECIAL_3 = new JCraftAbilityHud.IconPos("special3", 0, 136);
   private static final JCraftAbilityHud.IconPos SPEC_ULT = new JCraftAbilityHud.IconPos("ult", 0, 160);
   private static final Map<CooldownType, JCraftAbilityHud.IconPos> STAND_ICONS = ImmutableMap.<CooldownType, JCraftAbilityHud.IconPos>builder()
      .put(CooldownType.STAND_LIGHT, LIGHT)
      .put(CooldownType.STAND_HEAVY, HEAVY)
      .put(CooldownType.STAND_BARRAGE, BARRAGE)
      .put(CooldownType.STAND_ULTIMATE, ULT)
      .put(CooldownType.STAND_SP1, SPECIAL_1)
      .put(CooldownType.STAND_SP2, SPECIAL_2)
      .put(CooldownType.STAND_SP3, SPECIAL_3)
      .put(CooldownType.UTILITY, UTILITY)
      .build();
   private static final Map<CooldownType, JCraftAbilityHud.IconPos> STAND_ICONS_MID = ImmutableMap.<CooldownType, JCraftAbilityHud.IconPos>builder()
      .put(CooldownType.STAND_LIGHT, LIGHT)
      .put(CooldownType.STAND_HEAVY, HEAVY)
      .put(CooldownType.STAND_BARRAGE, BARRAGE)
      .put(CooldownType.STAND_ULTIMATE, MID_ULT)
      .put(CooldownType.STAND_SP1, MID_SPECIAL_1)
      .put(CooldownType.STAND_SP2, MID_SPECIAL_2)
      .put(CooldownType.STAND_SP3, MID_SPECIAL_3)
      .put(CooldownType.UTILITY, UTILITY)
      .build();
   private static final Map<CooldownType, JCraftAbilityHud.IconPos> UNIVERSAL_ICONS = ImmutableMap.<CooldownType, JCraftAbilityHud.IconPos>builder()
      .put(CooldownType.COMBO_BREAKER, COMBO_BREAKER)
      .put(CooldownType.COOLDOWN_CANCEL, COOLDOWN_CANCEL)
      .put(CooldownType.DASH, DASH)
      .build();
   private static final Map<CooldownType, JCraftAbilityHud.IconPos> SPEC_ICONS = ImmutableMap.<CooldownType, JCraftAbilityHud.IconPos>builder()
      .put(CooldownType.HEAVY, SPEC_HEAVY)
      .put(CooldownType.BARRAGE, SPEC_BARRAGE)
      .put(CooldownType.SPECIAL1, SPEC_SPECIAL_1)
      .put(CooldownType.SPECIAL2, SPEC_SPECIAL_2)
      .put(CooldownType.SPECIAL3, SPEC_SPECIAL_3)
      .build();
   private static final Map<CooldownType, JCraftAbilityHud.IconPos> MANDOM_WITH_SPEC_ICONS = ImmutableMap.<CooldownType, JCraftAbilityHud.IconPos>builder()
      .put(CooldownType.HEAVY, SPEC_HEAVY)
      .put(CooldownType.BARRAGE, SPEC_BARRAGE)
      .put(CooldownType.SPECIAL1, SPEC_SPECIAL_1)
      .put(CooldownType.SPECIAL2, SPEC_SPECIAL_2)
      .put(CooldownType.SPECIAL3, SPEC_SPECIAL_3)
      .put(CooldownType.STAND_ULTIMATE, MANDOM_ULT)
      .put(CooldownType.UTILITY, MANDOM_UTILITY)
      .build();
   private static final ResourceLocation UNIVERSAL_ID = JCraft.id("universal");
   static int timeSinceNoCooldowns = 100;

   public static int getHudX(int scaledX, int rightOffset) {
      return switch (JClientConfig.getInstance().getUiPosition()) {
         case LEFT -> 2;
         case RIGHT -> scaledX - rightOffset;
         case MIDDLE -> (int)((float)scaledX * 0.55F);
      };
   }

   public static void init() {
      ClientGuiEvent.RENDER_HUD.register((RenderHud)(ctx, tickDelta) -> render(ctx));
   }

   public static void render(GuiGraphics ctx) {
   }

   public static String cooldownTypeToKeybind(CooldownType type, boolean makeShort) {
      return switch (type) {
         case LIGHT, STAND_LIGHT -> "M1";
         case HEAVY, STAND_HEAVY -> JCraftClient.generateName(JCraftClient.HEAVY_KEY.getParent(), makeShort);
         case BARRAGE, STAND_BARRAGE -> JCraftClient.generateName(JCraftClient.BARRAGE_KEY.getParent(), makeShort);
         case ULTIMATE, STAND_ULTIMATE -> JCraftClient.generateName(JCraftClient.ULT_KEY.getParent(), makeShort);
         case SPECIAL1, STAND_SP1 -> JCraftClient.generateName(JCraftClient.SPECIAL1_KEY.getParent(), makeShort);
         case SPECIAL2, STAND_SP2 -> JCraftClient.generateName(JCraftClient.SPECIAL2_KEY.getParent(), makeShort);
         case SPECIAL3, STAND_SP3 -> JCraftClient.generateName(JCraftClient.SPECIAL3_KEY.getParent(), makeShort);
         case UTILITY, STAND_TOSS -> JCraftClient.generateName(JCraftClient.UTILITY_KEY.getParent(), makeShort);
         case COMBO_BREAKER -> makeShort ? "CB" : "Combo Breaker";
         case COOLDOWN_CANCEL -> JCraftClient.generateName(JCraftClient.COOLDOWN_CANCEL_KEY.getParent(), makeShort);
         case DASH -> JCraftClient.generateName(JCraftClient.DASH_KEY.getParent(), makeShort);
      };
   }

   private static void renderIcons(
      GuiGraphics ctx, Map<CooldownType, JCraftAbilityHud.IconPos> icons, int selectedX, int selectedY, Function<CooldownType, ResourceLocation> type
   ) {
      JClientConfig.UIDuration uiDuration = JClientConfig.getInstance().getUiDuration();
      if (uiDuration != JClientConfig.UIDuration.NEVER) {
         Font textRenderer = Minecraft.getInstance().gui.getFont();

         for (Entry<CooldownType, JCraftAbilityHud.IconPos> entry : icons.entrySet()) {
            CooldownType cooldownType = entry.getKey();
            JCraftAbilityHud.IconPos iconPos = entry.getValue();
            int iconX = iconPos.x() + selectedX;
            int iconY = iconPos.y() + selectedY;
            double cd = getCooldownProgress(cooldownType);
            boolean coolingDown = cd > 0.0;
            float alpha = JClientConfig.getInstance().isIconHudPeekAllMoves() ? 0.1F : 0.0F;
            if (coolingDown) {
               timeSinceNoCooldowns = 0;
               alpha = 1.0F;
            }

            if ((timeSinceNoCooldowns < 100 || uiDuration != JClientConfig.UIDuration.COOLDOWN) && !(alpha <= 0.0F)) {
               RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
               renderBorder(ctx, iconX, iconY);
               renderIcon(ctx, iconX, iconY, type.apply(cooldownType), iconPos.name());
               if (coolingDown) {
                  renderCooldown(ctx, cd, iconX, iconY);
               }

               RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
               String finalText = cooldownTypeToKeybind(cooldownType, true);
               ctx.drawString(
                  textRenderer, finalText, iconX, iconY, ColorUtils.HSBAtoRGBA(0.3F - (float)cd * 10.0F / 720.0F, cd < 1.6 ? 0.0F : 1.0F, 1.0F, alpha * 2.0F)
               );
            }
         }
      }
   }

   public static void renderIcon(GuiGraphics ctx, int x, int y, ResourceLocation type, String icon) {
      ResourceLocation texture = type.withPath(p -> "textures/gui/ability_icons/" + p + "/" + icon + ".png");
      renderAbsIcon(ctx, x, y, texture, icon);
   }

   public static void renderAbsIcon(GuiGraphics ctx, int x, int y, ResourceLocation texture, String fallback) {
      PoseStack matrices = ctx.pose();
      matrices.pushPose();
      if (!isTextureAvailable(texture)) {
         texture = JCraft.id("textures/gui/ability_icons/fallback/" + fallback + ".png");
      }

      RenderSystem.enableBlend();
      ctx.blit(texture, x + 2, y + 2, 0.0F, 0.0F, 18, 18, 18, 18);
      RenderSystem.depthMask(true);
      RenderSystem.disableBlend();
      matrices.popPose();
   }

   public static void renderBorder(GuiGraphics ctx, int x, int y) {
      PoseStack matrices = ctx.pose();
      matrices.pushPose();
      RenderSystem.enableBlend();
      ctx.blit(BORDER, x, y, 0.0F, 0.0F, 22, 22, 22, 22);
      RenderSystem.setShaderTexture(0, GUI_ICONS_TEXTURE);
      RenderSystem.depthMask(true);
      RenderSystem.disableBlend();
      matrices.popPose();
   }

   private static boolean isTextureAvailable(ResourceLocation textureLocation) {
      ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();

      try {
         return resourceManager.getResource(textureLocation).isPresent();
      } catch (Exception var3) {
         return false;
      }
   }

   private static double getCooldownProgress(CooldownType type) {
      CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(Minecraft.getInstance().player);
      int cooldown = cooldowns.getCooldown(type);
      int initialDuration = cooldowns.getInitialDuration(type);
      return cooldown > 0 && initialDuration != 0 ? normalize((double)cooldown, 0.0, (double)initialDuration) : -1.0;
   }

   public static void renderCooldown(GuiGraphics ctx, double cd, int x, int y) {
      PoseStack matrices = ctx.pose();
      matrices.pushPose();
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      RenderSystem.enableBlend();
      ctx.blit(OVERLAY, x, y + Mth.floor(22.0 * (1.0 - cd)), 0.0F, (float)Math.floor((1.0 - cd) * 22.0), 22, Mth.ceil(22.0 * cd), 22, 22);
      RenderSystem.setShaderTexture(0, GUI_ICONS_TEXTURE);
      RenderSystem.depthMask(true);
      RenderSystem.disableBlend();
      matrices.popPose();
   }

   private static double normalize(double value, double min, double max) {
      return (value - min) / (max - min);
   }

   private JCraftAbilityHud() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }

   private static record IconPos(String name, int x, int y) {
   }
}
