package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.paint.CloverUiThemes;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record HudVitalsModel(
   int stage,
   String stageLabel,
   @Nullable Double glow,
   boolean badge,
   boolean tagsAbove,
   List<HudVitalsModel.Tag> tags,
   double cover,
   @Nullable String ribbon,
   HudVitalsModel.Gear gear,
   HudVitalsModel.Row health,
   HudVitalsModel.Row mana,
   HudVitalsModel.Row food,
   HudVitalsModel.Xp xp,
   @Nullable HudVitalsModel.Tag fightingTag
) {
   public HudVitalsModel(
      int stage,
      String stageLabel,
      @Nullable Double glow,
      boolean badge,
      boolean tagsAbove,
      List<HudVitalsModel.Tag> tags,
      double cover,
      @Nullable String ribbon,
      HudVitalsModel.Gear gear,
      HudVitalsModel.Row health,
      HudVitalsModel.Row mana,
      HudVitalsModel.Row food,
      HudVitalsModel.Xp xp
   ) {
      this(stage, stageLabel, glow, badge, tagsAbove, tags, cover, ribbon, gear, health, mana, food, xp, null);
   }

   public HudVitalsModel.Row row(String id) {
      return switch (id) {
         case "health" -> this.health;
         case "mana" -> this.mana;
         default -> this.food;
      };
   }

   public record Air(int full, int pop, CloverUiThemes.Tones tones) {
   }

   public record Gear(int points, List<HudVitalsModel.Slot> slots, @Nullable HudVitalsModel.Air air) {
   }

   public record Row(
      String icon,
      CloverUiThemes.Tones iconTones,
      @Nullable CloverUiThemes.Tones lowTones,
      double frac,
      String ramp,
      boolean low,
      int glow,
      int alarmTone,
      @Nullable String chipRamp,
      boolean sealed,
      @Nullable String sweep,
      @Nullable Double preview,
      String now,
      int nowColour,
      String max,
      int maxColour,
      boolean tick,
      double cap
   ) {
   }

   public record Slot(CloverUiThemes.Tones tones, double dur, @Nullable Integer edge) {
   }

   public record Tag(@Nullable String key, String text, int colour) {
   }

   public record Xp(double frac, CloverUiThemes.Tones tones, boolean sealed, @Nullable Double preview, double t, String text, int colour) {
   }
}
