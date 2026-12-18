package com.blockclover.client.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;
import org.jspecify.annotations.Nullable;

public final class CloverClientConfig {
   public static final ModConfigSpec SPEC;
   private static final DoubleValue LOD1_DISTANCE;
   private static final DoubleValue LOD2_DISTANCE;
   private static final DoubleValue LOD_HYSTERESIS;
   private static final DoubleValue CLOAK_MOTION;
   private static final DoubleValue SCREEN_FLASH;
   private static final DoubleValue HIT_SHAKE_ZOOM;
   private static final DoubleValue MOD_MUSIC_VOLUME;
   private static final BooleanValue SHOULDER_CAMERA;
   private static final DoubleValue SHOULDER_OFFSET;
   private static final DoubleValue CAMERA_HEIGHT;
   private static final IntValue CROSSHAIR_SIZE;
   private static final IntValue ADAPTIVE_SIGHT;
   private static final BooleanValue CHARACTER_OUTLINE;
   private static final BooleanValue STATUS_LABELS;
   public static final int CROSSHAIR_MIN = 50;
   public static final int CROSSHAIR_MAX = 200;
   public static final int CROSSHAIR_STEP = 25;
   public static final int CROSSHAIR_DEFAULT = 100;
   private static final IntValue CAMERA_TILT;
   private static final DoubleValue CAMERA_DISTANCE;
   private static final BooleanValue SMOOTH_CAMERA;
   private static final IntValue KEYBIND_MIGRATION;
   private static final ConfigValue<List<? extends String>> FREED_CLASHING_KEYS;
   @Nullable
   private static CloverClientConfig.Framing framingPreview;
   @Nullable
   private static Integer adaptiveSightPreview;
   @Nullable
   private static Boolean outlinePreview;
   @Nullable
   private static Boolean labelPreview;

   private CloverClientConfig() {
   }

   public static double lod1Distance() {
      return SPEC.isLoaded() ? (Double)LOD1_DISTANCE.get() : (Double)LOD1_DISTANCE.getDefault();
   }

   public static double lod2Distance() {
      return SPEC.isLoaded() ? (Double)LOD2_DISTANCE.get() : (Double)LOD2_DISTANCE.getDefault();
   }

   public static double lodHysteresis() {
      return SPEC.isLoaded() ? (Double)LOD_HYSTERESIS.get() : (Double)LOD_HYSTERESIS.getDefault();
   }

   public static double cloakMotionDistance() {
      return SPEC.isLoaded() ? (Double)CLOAK_MOTION.get() : (Double)CLOAK_MOTION.getDefault();
   }

   public static double hitShakeZoom() {
      return SPEC.isLoaded() ? (Double)HIT_SHAKE_ZOOM.get() : (Double)HIT_SHAKE_ZOOM.getDefault();
   }

   public static void qaHitShakeZoom(double value) {
      if (SPEC.isLoaded()) {
         HIT_SHAKE_ZOOM.set(Math.clamp(value, 0.0, 1.0));
      }
   }

   public static double impactShake() {
      return hitShakeZoom();
   }

   public static double screenFlash() {
      return SPEC.isLoaded() ? (Double)SCREEN_FLASH.get() : (Double)SCREEN_FLASH.getDefault();
   }

   public static double modMusicVolume() {
      return SPEC.isLoaded() ? (Double)MOD_MUSIC_VOLUME.get() : (Double)MOD_MUSIC_VOLUME.getDefault();
   }

   public static void setModMusicVolume(double volume) {
      if (SPEC.isLoaded()) {
         MOD_MUSIC_VOLUME.set(Math.clamp(volume, 0.0, 1.0));
      }
   }

   public static void saveModMusicVolume() {
      if (SPEC.isLoaded()) {
         MOD_MUSIC_VOLUME.save();
      }
   }

   public static boolean shoulderCamera() {
      return framingPreview != null || SPEC.isLoaded() ? (Boolean)SHOULDER_CAMERA.get() : (Boolean)SHOULDER_CAMERA.getDefault();
   }

   public static double shoulderOffset() {
      return framingPreview != null ? framingPreview.shift() : SPEC.isLoaded() ? (Double)SHOULDER_OFFSET.get() : (Double)SHOULDER_OFFSET.getDefault();
   }

   public static void swapShoulder() {
      if (SPEC.isLoaded()) {
         SHOULDER_OFFSET.set(-(Double)SHOULDER_OFFSET.get());
         SHOULDER_OFFSET.save();
      }
   }

   public static double cameraHeight() {
      return framingPreview != null ? framingPreview.height() : SPEC.isLoaded() ? (Double)CAMERA_HEIGHT.get() : (Double)CAMERA_HEIGHT.getDefault();
   }

   public static int cameraTilt() {
      return SPEC.isLoaded() ? (Integer)CAMERA_TILT.get() : (Integer)CAMERA_TILT.getDefault();
   }

   public static double cameraDistance() {
      return framingPreview != null ? framingPreview.distance() : SPEC.isLoaded() ? (Double)CAMERA_DISTANCE.get() : (Double)CAMERA_DISTANCE.getDefault();
   }

   public static CloverClientConfig.Framing savedFraming() {
      return SPEC.isLoaded()
         ? new CloverClientConfig.Framing((Double)CAMERA_DISTANCE.get(), (Double)SHOULDER_OFFSET.get(), (Double)CAMERA_HEIGHT.get())
         : CloverClientConfig.Framing.DEFAULTS;
   }

   public static boolean previewingFraming() {
      return framingPreview != null;
   }

   public static void previewFraming(CloverClientConfig.Framing draft) {
      framingPreview = draft;
   }

   public static void clearFramingPreview() {
      framingPreview = null;
   }

   public static int crosshairSize() {
      return SPEC.isLoaded() ? (Integer)CROSSHAIR_SIZE.get() : (Integer)CROSSHAIR_SIZE.getDefault();
   }

   public static int adaptiveSight() {
      return adaptiveSightPreview != null ? adaptiveSightPreview : savedAdaptiveSight();
   }

   public static int savedAdaptiveSight() {
      return SPEC.isLoaded() ? (Integer)ADAPTIVE_SIGHT.get() : (Integer)ADAPTIVE_SIGHT.getDefault();
   }

   public static void previewAdaptiveSight(int percent) {
      adaptiveSightPreview = Math.clamp((long)percent, 0, 100);
   }

   public static void clearAdaptiveSightPreview() {
      adaptiveSightPreview = null;
   }

   public static void saveAdaptiveSight(int percent) {
      int value = Math.clamp((long)percent, 0, 100);
      if (SPEC.isLoaded() && value != (Integer)ADAPTIVE_SIGHT.get()) {
         ADAPTIVE_SIGHT.set(value);
         SPEC.save();
      }
   }

   public static boolean characterOutline() {
      return outlinePreview != null ? outlinePreview : SPEC.isLoaded() ? (Boolean)CHARACTER_OUTLINE.get() : (Boolean)CHARACTER_OUTLINE.getDefault();
   }

   public static boolean statusLabels() {
      return labelPreview != null ? labelPreview : SPEC.isLoaded() ? (Boolean)STATUS_LABELS.get() : (Boolean)STATUS_LABELS.getDefault();
   }

   public static void previewStatusLabels(@Nullable Boolean enabled) {
      boolean before = statusLabels();
      labelPreview = enabled;
      if (before != statusLabels()) {
         refreshChatLabels();
      }
   }

   public static void saveStatusLabels(boolean enabled) {
      if (SPEC.isLoaded() && (Boolean)STATUS_LABELS.get() != enabled) {
         boolean before = statusLabels();
         STATUS_LABELS.set(enabled);
         SPEC.save();
         if (before != statusLabels()) {
            refreshChatLabels();
         }
      }
   }

   private static void refreshChatLabels() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         mc.gui.hud.getChat().rescaleChat();
      }
   }

   public static void previewCharacterOutline(boolean enabled) {
      outlinePreview = enabled;
   }

   public static void clearCharacterOutlinePreview() {
      outlinePreview = null;
   }

   public static void saveCharacterOutline(boolean enabled) {
      if (SPEC.isLoaded() && (Boolean)CHARACTER_OUTLINE.get() != enabled) {
         CHARACTER_OUTLINE.set(enabled);
         SPEC.save();
      }
   }

   public static void saveCrosshair(int percent) {
      int value = Math.clamp((long)percent, 50, 200);
      if (SPEC.isLoaded() && value != (Integer)CROSSHAIR_SIZE.get()) {
         CROSSHAIR_SIZE.set(value);
         SPEC.save();
      }
   }

   public static void saveFraming(CloverClientConfig.Framing framing) {
      if (SPEC.isLoaded() && !framing.equals(savedFraming())) {
         CAMERA_DISTANCE.set(framing.distance());
         SHOULDER_OFFSET.set(framing.shift());
         CAMERA_HEIGHT.set(framing.height());
         SPEC.save();
      }
   }

   public static boolean smoothCamera() {
      return SPEC.isLoaded() ? (Boolean)SMOOTH_CAMERA.get() : (Boolean)SMOOTH_CAMERA.getDefault();
   }

   public static int keybindMigration() {
      return SPEC.isLoaded() ? (Integer)KEYBIND_MIGRATION.get() : (Integer)KEYBIND_MIGRATION.getDefault();
   }

   public static void setKeybindMigration(int version) {
      if (SPEC.isLoaded() && (Integer)KEYBIND_MIGRATION.get() != version) {
         KEYBIND_MIGRATION.set(version);
         SPEC.save();
      }
   }

   public static Set<String> freedClashingKeys() {
      return !SPEC.isLoaded() ? Set.of() : Set.copyOf((Collection<? extends String>)FREED_CLASHING_KEYS.get());
   }

   public static void rememberFreedClashingKeys(Collection<String> names) {
      if (SPEC.isLoaded() && !names.isEmpty()) {
         Set<String> merged = new LinkedHashSet<>((Collection<? extends String>)FREED_CLASHING_KEYS.get());
         boolean changed = false;

         for (String name : names) {
            if (name != null && !name.isEmpty() && merged.add(name)) {
               changed = true;
            }
         }

         if (changed) {
            FREED_CLASHING_KEYS.set(new ArrayList<>(merged));
            SPEC.save();
         }
      }
   }

   static {
      Builder builder = new Builder();
      builder.push("characterLod");
      LOD1_DISTANCE = builder.comment(
            new String[]{
               "Distance in blocks where players and mannequins switch from the full portrait to the middle tier,",
               "for a 1080-pixel-tall window at FOV 70. Scaled by the window height and field of view in game, so a",
               "4K screen or a spyglass keeps detail further out. Used in the 'lod' render mode."
            }
         )
         .translation("blockclover.config.lod1_distance")
         .defineInRange("lod1Distance", 5.0, 0.0, 512.0);
      LOD2_DISTANCE = builder.comment("Distance in blocks (1080p, FOV 70 reference) where the 256 tier switches to the 128 tier (D-025).")
         .translation("blockclover.config.lod2_distance")
         .defineInRange("lod2Distance", 20.0, 0.0, 512.0);
      LOD_HYSTERESIS = builder.comment("Blocks of hysteresis on each side of a switch distance, so a figure on the line does not flicker.")
         .translation("blockclover.config.lod_hysteresis")
         .defineInRange("lodHysteresis", 0.5, 0.0, 16.0);
      CLOAK_MOTION = builder.comment(
            "Blocks from the camera within which cloaks trail, sway and settle; further out they only bend with the limbs. 0 (the default for now) is off; 32 is a good start."
         )
         .translation("blockclover.config.cloak_motion")
         .defineInRange("cloakMotionDistance", 0.0, 0.0, 128.0);
      builder.pop();
      builder.push("magic");
      SCREEN_FLASH = builder.comment("Strength of the white impact flash some moves draw over the screen: 0 is off, 1 is full.")
         .translation("blockclover.config.screen_flash")
         .defineInRange("screenFlash", 1.0, 0.0, 1.0);
      HIT_SHAKE_ZOOM = builder.comment(
            new String[]{
               "Screen shake and zoom: the hit feel's camera shake, kick, recoil and FOV punch, the impact frame's lines,",
               "and the moves' own shakes. 0 is off, 1 full."
            }
         )
         .translation("blockclover.config.hit_shake_zoom")
         .defineInRange("hitShakeZoom", 1.0, 0.0, 1.0);
      builder.pop();
      builder.push("audio");
      MOD_MUSIC_VOLUME = builder.comment(
            new String[]{
               "Volume of scene music in Clover Kingdom: Rebirth (tower ceremony, Kikka scenes), 0 to 1.",
               "Master also scales the 'Clover Kingdom: Rebirth Music' slider in Options > Music & Sounds."
            }
         )
         .translation("blockclover.options.scene_music")
         .defineInRange("modMusicVolume", 1.0, 0.0, 1.0);
      builder.pop();
      builder.translation("blockclover.config.camera").push("camera");
      SHOULDER_CAMERA = builder.comment(
            new String[]{
               "The third-person shoulder camera: a set spot over the shoulder, the crosshair on the point you hit.",
               "Off gives the vanilla third-person camera back."
            }
         )
         .translation("blockclover.config.shoulder_camera")
         .define("shoulderCamera", true);
      SHOULDER_OFFSET = builder.comment("Sideways shift of the back camera in blocks: negative left, positive right. The Swap Shoulder key flips it.")
         .translation("blockclover.config.shoulder_offset")
         .defineInRange("shoulderShift", CloverClientConfig.Framing.DEFAULTS.shift(), -1.5, 1.5);
      CAMERA_HEIGHT = builder.comment(
            "Maximum rise above the shoulder in blocks. Less lift at close zoom; each quarter-block setting tips the lens down one degree."
         )
         .translation("blockclover.config.camera_height")
         .defineInRange("cameraHeight", CloverClientConfig.Framing.DEFAULTS.height(), 0.0, 1.5);
      CAMERA_TILT = builder.comment("Degrees the back camera orbits above your look (0 is vanilla); it eases out toward straight up and down.")
         .translation("blockclover.config.camera_tilt")
         .defineInRange("cameraTilt", 23, 0, 35);
      CAMERA_DISTANCE = builder.comment("Back camera distance in blocks at normal scale (vanilla is 4).")
         .translation("blockclover.config.camera_distance")
         .defineInRange("cameraDistance", 4.5, 1.0, 8.0);
      CROSSHAIR_SIZE = builder.comment("Size of the shoulder camera's crosshair in percent (Camera setup); every 25 % step draws a different width.")
         .translation("blockclover.config.crosshair_size")
         .defineInRange("crosshairSize", 100, 50, 200);
      ADAPTIVE_SIGHT = builder.comment(
            new String[]{
               "Strength of Adaptive Sight in percent (0 = Off, 70 = Balanced default, 100 = Strong).",
               "Gently lifts deep shadows in caves, dungeons, the Demon Skull and night without washing daylight, skies or spells."
            }
         )
         .translation("blockclover.config.adaptive_sight")
         .defineInRange("adaptiveSight", 70, 0, 100);
      CHARACTER_OUTLINE = builder.comment("Draw the character outline on players and Clover characters.")
         .translation("blockclover.config.character_outline")
         .define("characterOutline", true);
      STATUS_LABELS = builder.comment("Show status and squad labels over heads, in chat and in the tab list (this client only).")
         .translation("blockclover.config.status_labels")
         .define("statusLabels", true);
      SMOOTH_CAMERA = builder.comment("Steps, slopes and landings glide instead of jolting the view, and a camera pushed in by a wall eases back out.")
         .translation("blockclover.config.smooth_camera")
         .define("smoothCamera", true);
      builder.pop();
      builder.push("controls");
      KEYBIND_MIGRATION = builder.comment("One-time keybind updates (0 = pending, 1 = B battle / Z basket, 2 = C scroll checked).")
         .defineInRange("keybindMigration", 0, 0, 100);
      FREED_CLASHING_KEYS = builder.comment("Key mappings already unbound once to free protected keys for Clover Kingdom: Rebirth. Manual rebindings are kept.")
         .defineListAllowEmpty("freedClashingKeys", List.of(), () -> "", o -> o instanceof String s && !s.isEmpty());
      builder.pop();
      SPEC = builder.build();
   }

   public record Framing(double distance, double shift, double height) {
      public static final CloverClientConfig.Framing DEFAULTS = new CloverClientConfig.Framing(4.5, 1.5, 0.0);
   }
}
