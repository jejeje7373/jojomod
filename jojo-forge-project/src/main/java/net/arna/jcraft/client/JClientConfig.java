package net.arna.jcraft.client;

import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Gui.Excluded;

@Config(
   name = "jcraft"
)
public class JClientConfig implements ConfigData {
   @Excluded
   private static JClientConfig instance;
   private JClientConfig.UIPos uiPosition = JClientConfig.UIPos.RIGHT;
   private JClientConfig.UIDuration uiDuration = JClientConfig.UIDuration.COOLDOWN;
   private int horizontalHudOffset = 0;
   private int verticalHudOffset = 0;
   private boolean iconHudPeekAllMoves = true;
   private boolean iconHud = true;
   private boolean standAuras = true;
   private boolean disableNarrator = true;
   private boolean timeEraseShader = true;
   private boolean epitaphOverlay = true;
   private int dummyDamageIndicatorColor = -48060;
   private int dummyDamageIndicatorColorShadow = -12578800;
   private boolean comboCounter = true;
   private boolean dynamicFirstPersonStandOpacity = true;
   private float firstPersonStandOpacityMult = 1.0F;
   private boolean showStandUserWarningPlayer = true;
   private boolean showStandUserWarningMob = true;
   private boolean disableMihAfterimages = true;

   public static void load() {
      instance = (JClientConfig)AutoConfig.getConfigHolder(JClientConfig.class).getConfig();
   }

   public JClientConfig.UIPos getUiPosition() {
      return this.uiPosition;
   }

   public JClientConfig.UIDuration getUiDuration() {
      return this.uiDuration;
   }

   public int getHorizontalHudOffset() {
      return this.horizontalHudOffset;
   }

   public int getVerticalHudOffset() {
      return this.verticalHudOffset;
   }

   public boolean isIconHudPeekAllMoves() {
      return this.iconHudPeekAllMoves;
   }

   public boolean isIconHud() {
      return this.iconHud;
   }

   public boolean isStandAuras() {
      return this.standAuras;
   }

   public boolean isDisableNarrator() {
      return this.disableNarrator;
   }

   public boolean isTimeEraseShader() {
      return this.timeEraseShader;
   }

   public boolean isEpitaphOverlay() {
      return this.epitaphOverlay;
   }

   public int getDummyDamageIndicatorColor() {
      return this.dummyDamageIndicatorColor;
   }

   public int getDummyDamageIndicatorColorShadow() {
      return this.dummyDamageIndicatorColorShadow;
   }

   public boolean isComboCounter() {
      return this.comboCounter;
   }

   public boolean isDynamicFirstPersonStandOpacity() {
      return this.dynamicFirstPersonStandOpacity;
   }

   public float getFirstPersonStandOpacityMult() {
      return this.firstPersonStandOpacityMult;
   }

   public boolean isShowStandUserWarningPlayer() {
      return this.showStandUserWarningPlayer;
   }

   public boolean isShowStandUserWarningMob() {
      return this.showStandUserWarningMob;
   }

   public boolean isDisableMihAfterimages() {
      return this.disableMihAfterimages;
   }

   public static JClientConfig getInstance() {
      return instance;
   }

   public static enum UIDuration {
      ALWAYS,
      COOLDOWN,
      NEVER;
   }

   public static enum UIPos {
      LEFT,
      RIGHT,
      MIDDLE;
   }
}
