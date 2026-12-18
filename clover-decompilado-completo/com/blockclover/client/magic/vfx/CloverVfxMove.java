package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverMoveDef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class CloverVfxMove {
   public static final int STEPS = 6;
   public static final int BLEND_NONE = 0;
   public static final int BLEND_ALPHA = 1;
   public static final int BLEND_ADD = 2;
   private static final Set<String> GROUND_PATHS = Set.of(
      "path:foot", "path:slam", "path:rake", "path:stake", "path:landing", "path:ground", "path:tile", "path:crack"
   );
   private final String id;
   private final double density;
   private final double eyeFade;
   private final double impactFade;
   private final double impactBeat;
   private final int glowFrom;
   private final double lastTick;
   private final List<CloverVfxMove.Tex> textures;
   private final List<CloverVfxMove.Layer> layers;
   private final Map<String, Integer> paletteRows;
   private final byte[] paletteRgba;

   public double eyeFade() {
      return this.eyeFade;
   }

   public double impactFade() {
      return this.impactFade;
   }

   public double impactBeat() {
      return this.impactBeat;
   }

   private CloverVfxMove(
      String id,
      double density,
      double eyeFade,
      double impactFade,
      double impactBeat,
      int glowFrom,
      double lastTick,
      List<CloverVfxMove.Tex> textures,
      List<CloverVfxMove.Layer> layers,
      Map<String, Integer> paletteRows,
      byte[] paletteRgba
   ) {
      this.id = id;
      this.density = density;
      this.eyeFade = eyeFade;
      this.impactFade = impactFade;
      this.impactBeat = impactBeat;
      this.glowFrom = glowFrom;
      this.lastTick = lastTick;
      this.textures = textures;
      this.layers = layers;
      this.paletteRows = paletteRows;
      this.paletteRgba = paletteRgba;
   }

   public static CloverVfxMove parse(JsonObject json, CloverVfxMove.Files files) {
      String id = json.get("id").getAsString();
      double density = num(json, "density", 64.0);
      int glowFrom = json.has("glow") && json.get("glow").isJsonObject() && json.getAsJsonObject("glow").has("from")
         ? json.getAsJsonObject("glow").get("from").getAsInt()
         : 5;
      Map<String, Integer> texSlots = new HashMap<>();
      List<CloverVfxMove.Tex> textures = new ArrayList<>();
      if (json.has("textures")) {
         for (Entry<String, JsonElement> e : json.getAsJsonObject("textures").entrySet()) {
            JsonObject t = e.getValue().getAsJsonObject();
            JsonArray frame = t.getAsJsonArray("frame");
            texSlots.put(e.getKey(), textures.size());
            textures.add(
               new CloverVfxMove.Tex(
                  BlockClover.id("textures/moves/" + folder(json, t.get("png").getAsString()) + "/" + t.get("png").getAsString()),
                  frame.get(0).getAsInt(),
                  frame.get(1).getAsInt(),
                  (int)num(t, "frames", 1.0),
                  (int)num(t, "cols", 1.0),
                  (int)num(t, "gutter", 1.0),
                  t.has("color") && t.get("color").getAsBoolean(),
                  num(t, "glowLuma", 0.75),
                  "alpha".equals(str(t, "blend")) ? 1 : ("add".equals(str(t, "blend")) ? 2 : 0),
                  "back".equals(str(t, "faces")),
                  num(t, "halo", 0.0)
               )
            );
         }
      }

      Map<String, Integer> rows = new LinkedHashMap<>();
      JsonObject palettes = json.has("palettes") ? json.getAsJsonObject("palettes") : new JsonObject();
      byte[] rgba = new byte[6 * Math.max(1, palettes.size()) * 4];
      int r = 0;

      for (Entry<String, JsonElement> e : palettes.entrySet()) {
         rows.put(e.getKey(), r);
         JsonArray ramp = e.getValue().getAsJsonArray();

         for (int i = 0; i < 6 && i < ramp.size(); i++) {
            int rgb = Integer.parseInt(ramp.get(i).getAsString().substring(1), 16);
            int o = (r * 6 + i) * 4;
            rgba[o] = (byte)(rgb >> 16);
            rgba[o + 1] = (byte)(rgb >> 8);
            rgba[o + 2] = (byte)rgb;
            rgba[o + 3] = -1;
         }

         r++;
      }

      List<CloverVfxMove.Layer> layers = new ArrayList<>();

      record ModelFiles(String geometry, String animation) {
      }

      Map<ModelFiles, CloverVfxModels.Model> modelAssets = new HashMap<>();

      for (JsonElement element : json.getAsJsonArray("layers")) {
         JsonObject l = element.getAsJsonObject();
         String kind = l.get("kind").getAsString();
         String layerId = l.get("id").getAsString();
         String texture = str(l, "texture");
         String face = str(l, "face");
         String anchor = str(l, "anchor");
         JsonObject views = l.has("views") && l.get("views").isJsonObject() ? l.getAsJsonObject("views") : null;
         CloverVfxModels.Model model = null;
         if ("model".equals(kind) && str(l, "geo") != null) {
            ModelFiles key = new ModelFiles(str(l, "geo"), str(l, "animation"));
            model = modelAssets.computeIfAbsent(key, asset -> {
               JsonObject geo = files.geo(asset.geometry());
               if (geo != null) {
                  return CloverVfxModels.Model.build(geo, asset.animation() == null ? null : files.animation(asset.animation()));
               } else {
                  BlockClover.LOGGER.warn("Move VFX {}: layer {} has no geo {}", new Object[]{id, layerId, asset.geometry()});
                  return null;
               }
            });
         }

         double[] offset = new double[3];
         if (l.has("offset") && l.get("offset").isJsonArray() && l.getAsJsonArray("offset").size() == 3) {
            for (int k = 0; k < 3; k++) {
               offset[k] = l.getAsJsonArray("offset").get(k).getAsDouble();
            }
         }

         boolean ground = "target_feet".equals(anchor)
            || GROUND_PATHS.contains(String.valueOf(anchor))
            || "up".equals(face)
            || layerId.startsWith("ground")
            || layerId.startsWith("furrow")
            || layerId.startsWith("scorch");
         if (id.equals("mage_tide_ward")) {
            ground = switch (layerId) {
               case "pool", "mark", "wet", "foot_ripples", "crash_foam", "ripples" -> true;
               default -> false;
            };
         }

         if (id.equals("magna_burn")) {
            ground = layerId.startsWith("scorch");
         }

         if (id.startsWith("sekke_") && !layerId.equals("track")) {
            ground = false;
         }

         if (id.equals("mimosa_flowerbud_shot")) {
            ground = false;
         }

         if (id.equals("lotus_smoke_garden") || id.equals("lotus_smoke_binding_cross_prison")) {
            ground = "path:runner".equals(anchor) || "path:tile".equals(anchor) || "path:front".equals(anchor);
         }

         if (id.equals("lotus_degenerate_kings_smoke_prison") || id.equals("lotus_hermits_thick_smoke") || id.equals("lotus_bustling_lazy_vehicle")) {
            ground = false;
         }

         if (id.equals("magna_flame_rope_binding") && "target_feet".equals(anchor) && !"up".equals(face)) {
            ground = false;
         }

         if (id.equals("revchi_iron_chain_binding") && "bind".equals(layerId)) {
            ground = false;
         }

         if (id.equals("noelle_water_shield")) {
            ground = switch (layerId) {
               case "pool", "wash", "crash", "foot_spray", "landing", "crash_drops", "crash_mist" -> true;
               default -> false;
            };
         }

         if (id.equals("noelle_sea_dragons_nest")) {
            ground = layerId.equals("pool") || layerId.equals("rain_ripples");
         }

         if (id.equals("noelle_sea_dragons_waterball")) {
            ground = false;
         }

         if (id.startsWith("heath_")) {
            ground = "up".equals(face) || id.equals("heath_ground_freeze") && "path:iceCluster".equals(anchor);
         }

         if (id.equals("yuno_wind_blades_shower")
            || id.equals("yuno_towering_tornado")
            || id.equals("yuno_swift_white_hawk")
            || id.equals("yuno_crescent_kamaitachi")) {
            ground = false;
         }

         CloverVfxGrowth growth = null;
         if (model != null && l.has("radialGrowth") && l.get("radialGrowth").isJsonObject()) {
            JsonObject spec = l.getAsJsonObject("radialGrowth");
            if (num(spec, "cleavage", 0.0) > 0.0 && texSlots.containsKey(texture)) {
               CloverVfxMove.Tex base = textures.get(texSlots.get(texture));
               int frames = CloverVfxGrowth.frames(spec);
               growth = model.growth(spec, textures.size());
               textures.add(
                  new CloverVfxMove.Tex(
                     BlockClover.id("textures/moves/" + id + "/" + layerId + "_growth.png"),
                     base.frameW(),
                     base.frameH(),
                     frames,
                     (int)Math.ceil(Math.sqrt(frames)),
                     base.gutter(),
                     true,
                     base.glowLuma(),
                     base.blend(),
                     base.back(),
                     base.halo()
                  )
               );
            }
         }

         JsonObject kit = l.has("kit") && l.get("kit").isJsonObject() ? l.getAsJsonObject("kit") : null;
         layers.add(
            new CloverVfxMove.Layer(
               layerId,
               kind,
               texture == null ? -1 : texSlots.getOrDefault(texture, -1),
               face == null ? "camera" : face,
               num(l, "toward", 0.0),
               num(l, "density", 0.0),
               l.has("seed") ? (int)l.get("seed").getAsLong() : 0,
               views != null && views.has("firstPerson") && !views.get("firstPerson").getAsBoolean(),
               views != null && views.has("thirdPerson") && !views.get("thirdPerson").getAsBoolean(),
               views != null && views.has("caster") && !views.get("caster").getAsBoolean(),
               views != null && views.has("others") && !views.get("others").getAsBoolean(),
               ground,
               model,
               growth,
               l.has("morph") && l.get("morph").getAsBoolean(),
               num(l, "cullNear", 0.0),
               "model".equals(kind) && "frame".equals(str(l, "orient")) ? anchor : null,
               offset,
               l.has("overArm") && l.get("overArm").getAsBoolean(),
               num(l, "start", 0.0),
               num(l, "recipientEyeFade", 0.0),
               num(l, "impactFade", 0.0),
               CloverMoveDef.parseDefenderSightline(l.get("defenderSightline")),
               kit != null && kit.has("hideRecipientEyes") && kit.get("hideRecipientEyes").getAsBoolean(),
               kit != null && kit.has("onlyRecipientEyes") && kit.get("onlyRecipientEyes").getAsBoolean(),
               l.has("keepNearEye") && l.get("keepNearEye").getAsBoolean(),
               num(l, "recipientMaxScreenPx", 0.0),
               num(l, "cullNearWithin", 0.0)
            )
         );
      }

      JsonObject nearEye = json.has("nearEye") && json.get("nearEye").isJsonObject() ? json.getAsJsonObject("nearEye") : null;
      JsonObject beats = json.has("beats") && json.get("beats").isJsonObject() ? json.getAsJsonObject("beats") : null;
      double impactBeat = beats != null && beats.has("impact") ? num(beats, "impact", Double.NaN) : Double.NaN;
      return new CloverVfxMove(
         id,
         density,
         nearEye == null ? 0.0 : num(nearEye, "fade", 0.0),
         nearEye == null ? 0.0 : num(nearEye, "impactFade", 0.0),
         impactBeat,
         glowFrom,
         num(json, "lastTick", 0.0),
         List.copyOf(textures),
         List.copyOf(layers),
         Map.copyOf(rows),
         rgba
      );
   }

   static String folder(JsonObject json, String file) {
      JsonObject sources = json.has("assetSources") ? json.getAsJsonObject("assetSources") : null;
      return sources != null && sources.has(file)
         ? sources.get(file).getAsString()
         : (json.has("assets") ? json.get("assets").getAsString() : json.get("id").getAsString());
   }

   private static double num(JsonObject o, String key, double fallback) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : fallback;
   }

   @Nullable
   private static String str(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
   }

   public String id() {
      return this.id;
   }

   public double pxToBlocks(CloverVfxMove.Layer layer, double px) {
      return Math.max(1L, Math.round(px)) / (layer.density() > 0.0 ? layer.density() : this.density);
   }

   public int glowFrom() {
      return this.glowFrom;
   }

   public double lastTick() {
      return this.lastTick;
   }

   public List<CloverVfxMove.Tex> textures() {
      return this.textures;
   }

   public List<CloverVfxMove.Layer> layers() {
      return this.layers;
   }

   public int paletteRow(@Nullable String name) {
      if (name == null) {
         return 0;
      } else {
         Integer row = this.paletteRows.get(name);
         return row == null ? 0 : row;
      }
   }

   public int paletteRowCount() {
      return Math.max(1, this.paletteRows.size());
   }

   public byte[] paletteRgba() {
      return this.paletteRgba;
   }

   public interface Files {
      @Nullable
      JsonObject geo(String var1);

      @Nullable
      JsonObject animation(String var1);
   }

   public record Layer(
      String id,
      String kind,
      int slot,
      String face,
      double toward,
      double density,
      int seed,
      boolean hideFirstPerson,
      boolean hideThirdPerson,
      boolean hideCaster,
      boolean hideOthers,
      boolean ground,
      @Nullable CloverVfxModels.Model model,
      @Nullable CloverVfxGrowth growth,
      boolean morph,
      double cullNear,
      @Nullable String worn,
      double[] offset,
      boolean overArm,
      double start,
      double recipientEyeFade,
      double impactFade,
      @Nullable CloverMoveDef.DefenderSightline defenderSightline,
      boolean hideRecipientEyes,
      boolean onlyRecipientEyes,
      boolean keepNearEye,
      double recipientMaxScreenPx,
      double cullNearWithin
   ) {
   }

   public record Tex(
      Identifier sheet, int frameW, int frameH, int frames, int cols, int gutter, boolean color, double glowLuma, int blend, boolean back, double halo
   ) {
      public int sheetW() {
         return this.gutter + Math.max(1, this.cols) * (this.frameW + this.gutter);
      }

      public int sheetH() {
         return this.gutter + (this.frames + Math.max(1, this.cols) - 1) / Math.max(1, this.cols) * (this.frameH + this.gutter);
      }

      public boolean glows() {
         return this.blend == 0 && (!this.color || this.glowLuma <= 1.0) || this.translucentGlow();
      }

      public boolean translucentGlow() {
         return this.blend == 1 && this.color && this.halo > 0.0 && this.glowLuma <= 1.0;
      }

      public int originX(int k) {
         return this.gutter + Math.floorMod(k, Math.max(1, this.cols)) * (this.frameW + this.gutter);
      }

      public int originY(int k) {
         return this.gutter + Math.floorDiv(k, Math.max(1, this.cols)) * (this.frameH + this.gutter);
      }
   }
}
