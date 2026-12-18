package com.blockclover.client.ui.customize;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.Customization;
import com.blockclover.appearance.OutfitHeadwear;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.economy.OutfitShop;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public final class CustomizeScreenRules {
   public static final double ASK_GUARD_SECONDS = 0.7;
   public static final Set<String> SHOP_ANSWERS = Set.of("ok", "busy", "dead", "unknown", "owned", "off_shelf", "price_changed", "poor");
   public static final Map<String, CustomizeScreenRules.HatPalette> HAT_PALETTES = Map.ofEntries(
      Map.entry(
         "plum",
         new CustomizeScreenRules.HatPalette(
            "plum", List.of("#9772b4", "#775296", "#5b3a78", "#42285a", "#2c1a3a"), List.of("#efe0a8", "#dcc67a", "#c2a652", "#96803a", "#6a5a2a")
         )
      ),
      Map.entry(
         "midnight",
         new CustomizeScreenRules.HatPalette(
            "midnight", List.of("#6079b8", "#41589c", "#2c3e7a", "#1e2b58", "#141c3a"), List.of("#e6ebf0", "#cdd4dc", "#aeb6c0", "#838a94", "#5a6068")
         )
      ),
      Map.entry(
         "forest",
         new CustomizeScreenRules.HatPalette(
            "forest", List.of("#66a26e", "#458451", "#2e663c", "#1f4a2c", "#14301e"), List.of("#e0bc94", "#c89868", "#ac7646", "#845632", "#5c3a22")
         )
      ),
      Map.entry(
         "wine",
         new CustomizeScreenRules.HatPalette(
            "wine", List.of("#b85c66", "#9c3a4a", "#7c2436", "#5a1828", "#3a0f1c"), List.of("#a89ea6", "#857a82", "#625860", "#443c42", "#2a2428")
         )
      ),
      Map.entry(
         "charcoal",
         new CustomizeScreenRules.HatPalette(
            "charcoal", List.of("#6c6b7a", "#4f4e5c", "#383743", "#26252e", "#17161c"), List.of("#dc929a", "#c66470", "#aa3e4a", "#822a36", "#5a1c26")
         )
      ),
      Map.entry(
         "umber",
         new CustomizeScreenRules.HatPalette(
            "umber", List.of("#9c7250", "#7e5438", "#603c27", "#44291b", "#2a1a12"), List.of("#e8d49c", "#d2b470", "#b5944e", "#886e38", "#5d4a26")
         )
      ),
      Map.entry(
         "slate",
         new CustomizeScreenRules.HatPalette(
            "slate", List.of("#748a9a", "#566c7e", "#3e5162", "#2b3a48", "#1c2630"), List.of("#c8dae6", "#a1b8cc", "#7b94aa", "#586d82", "#3c4b5c")
         )
      ),
      Map.entry(
         "crimson",
         new CustomizeScreenRules.HatPalette(
            "crimson", List.of("#d25852", "#b23438", "#8a1e2a", "#5c1420", "#360c14"), List.of("#f2d996", "#dfb868", "#c49644", "#946e2e", "#684c20")
         )
      ),
      Map.entry(
         "amethyst",
         new CustomizeScreenRules.HatPalette(
            "amethyst", List.of("#9a7cd4", "#7654b6", "#563694", "#3a226c", "#241646"), List.of("#dfd8ee", "#beb6d6", "#9990b4", "#6e6688", "#4a445e")
         )
      ),
      Map.entry(
         "teal",
         new CustomizeScreenRules.HatPalette(
            "teal", List.of("#5aa29c", "#398282", "#246266", "#18444a", "#0f2b30"), List.of("#ebdaa8", "#d6bd7a", "#ba9d56", "#8e773e", "#64532a")
         )
      ),
      Map.entry(
         "ivory",
         new CustomizeScreenRules.HatPalette(
            "ivory", List.of("#eae0cf", "#cfc1ae", "#b0a08d", "#8a7a6a", "#66584c"), List.of("#cc7484", "#ae4e62", "#8e3248", "#682234", "#421622")
         )
      )
   );
   public static final Map<String, CustomizeScreenRules.HornPalette> HORN_PALETTES = Map.ofEntries(
      Map.entry("black", new CustomizeScreenRules.HornPalette("black", List.of("#6d7682", "#4a5058", "#2b2d35", "#1a1a1e", "#0b0b0f"))),
      Map.entry("olive", new CustomizeScreenRules.HornPalette("olive", List.of("#a2a27a", "#7a7a55", "#4a4a30", "#33331f", "#1e1e14"))),
      Map.entry("crimson", new CustomizeScreenRules.HornPalette("crimson", List.of("#b65a49", "#933031", "#6a1a21", "#451019", "#26080e"))),
      Map.entry("bone", new CustomizeScreenRules.HornPalette("bone", List.of("#dad0b8", "#b29b80", "#86705a", "#5e4c3e", "#3c3028"))),
      Map.entry("ashen", new CustomizeScreenRules.HornPalette("ashen", List.of("#bcc3d0", "#8a91a0", "#5e6472", "#3c404b", "#23252c"))),
      Map.entry("violet", new CustomizeScreenRules.HornPalette("violet", List.of("#9670be", "#6d4898", "#482a70", "#2d1a4a", "#180e28"))),
      Map.entry("bronze", new CustomizeScreenRules.HornPalette("bronze", List.of("#c99c56", "#996d34", "#6b4922", "#452e16", "#26190c"))),
      Map.entry("jade", new CustomizeScreenRules.HornPalette("jade", List.of("#62a290", "#3a786c", "#23524c", "#163634", "#0c1e1e")))
   );

   private CustomizeScreenRules() {
   }

   public static CloverAppearance choose(Customization config, List<String> fields, CloverAppearance look, String field, String option) {
      if (fields.contains(field) && config.fields().get(field).options().contains(option)) {
         return "outfit".equals(field) && !option.equals(look.outfit()) ? OutfitHeadwear.wear(look, option, true) : look.with(field, option);
      } else {
         return look;
      }
   }

   public static boolean changed(Customization config, CloverAppearance a, CloverAppearance b) {
      return !a.headpiece().equals(b.headpiece()) || config.fields().keySet().stream().anyMatch(id -> !Objects.equals(a.get(id), b.get(id)));
   }

   public static List<List<String>> rowsOf(Customization.Tab tab, List<String> fields) {
      return tab.rows().stream().map(row -> row.stream().filter(fields::contains).toList()).filter(row -> !row.isEmpty()).toList();
   }

   public static List<Customization.Tab> tabsOf(Customization config, List<String> fields) {
      return config.tabs().stream().filter(tab -> !rowsOf(tab, fields).isEmpty()).toList();
   }

   public static CustomizeScreenRules.Focus move(Customization config, List<List<String>> rows, String focus, int index, int cols, int dx, int dy) {
      int r = 0;

      while (!rows.get(r).contains(focus)) {
         r++;
      }

      List<String> row = rows.get(r);
      int n = config.fields().get(focus).options().size();
      if (dx != 0) {
         int to = index + dx;
         int k = row.indexOf(focus) + dx;
         if (to >= 0 && to < n) {
            return new CustomizeScreenRules.Focus(focus, to);
         } else {
            return k >= 0 && k < row.size()
               ? new CustomizeScreenRules.Focus(row.get(k), dx > 0 ? 0 : config.fields().get(row.get(k)).options().size() - 1)
               : new CustomizeScreenRules.Focus(focus, index);
         }
      } else {
         if (config.fields().get(focus).style()) {
            int to = index + dy * cols;
            if (to >= 0 && to < n) {
               return new CustomizeScreenRules.Focus(focus, to);
            }

            if (dy > 0 && Math.floorDiv(index, cols) < (n - 1) / cols) {
               return new CustomizeScreenRules.Focus(focus, n - 1);
            }
         }

         int other = r + dy;
         return other >= 0 && other < rows.size()
            ? new CustomizeScreenRules.Focus(rows.get(other).getFirst(), -1)
            : new CustomizeScreenRules.Focus(focus, index);
      }
   }

   public static int pageOf(int index, int per) {
      return Math.max(0, index) / per;
   }

   public static int pageCount(int n, int per) {
      return Math.max(1, Math.ceilDiv(n, per));
   }

   public static int turnPage(int page, int d, int pages) {
      return Math.max(0, Math.min(pages - 1, page + d));
   }

   public static List<Integer> nearPages(int page, int pages) {
      return Stream.of(page, page + 1, page - 1).filter(p -> p >= 0 && p < pages).toList();
   }

   public static CloverAppearance rollLook(Customization config, List<String> fields, CloverAppearance look, int seed) {
      CloverAppearance out = look;

      for (int i = 0; i < fields.size(); i++) {
         List<String> ids = config.fields().get(fields.get(i)).options();
         out = out.with(fields.get(i), ids.get(Integer.remainderUnsigned(CloverAppearanceRules.hash32(seed, i), ids.size())));
      }

      return out.outfit().equals(look.outfit()) ? out : OutfitHeadwear.wear(out, out.outfit(), true);
   }

   public static List<CloverAppearanceRules.Choice> picksOf(String mode, List<String> fields, CloverAppearance saved, CloverAppearance look) {
      List<CloverAppearanceRules.Choice> out = new ArrayList<>();

      for (String id : fields) {
         if (mode.equals("start") || !Objects.equals(look.get(id), saved.get(id))) {
            out.add(new CloverAppearanceRules.Choice(id, look.get(id)));
         }
      }

      if (fields.contains("outfit")
         && OutfitHeadwear.forOutfit(look.outfit()) != null
         && (mode.equals("start") || !look.outfit().equals(saved.outfit()) || !look.headpiece().equals(saved.headpiece()))) {
         out.add(new CloverAppearanceRules.Choice("headpiece", look.headpiece()));
      }

      return out;
   }

   public static String countdownText(long seconds) {
      long s = Math.max(0L, seconds);
      return String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600L, s / 60L % 60L, s % 60L);
   }

   public static String groupDigits(long n) {
      String digits = Long.toUnsignedString(n < 0L ? -n : n);
      StringBuilder out = new StringBuilder(digits.length() + digits.length() / 3 + 1);
      if (n < 0L) {
         out.append('-');
      }

      int len = digits.length();

      for (int i = 0; i < len; i++) {
         if (i > 0 && (len - i) % 3 == 0) {
            out.append(',');
         }

         out.append(digits.charAt(i));
      }

      return out.toString();
   }

   public static long missingSeals(long price, long balance) {
      return Math.max(0L, price - balance);
   }

   public static double askShown(String step, double shown, double dt) {
      if (!"ask".equals(step)) {
         return -1.0;
      } else {
         return shown < 0.0 ? 0.0 : shown + Math.min(dt, 0.1);
      }
   }

   public static double askPressed(String step, double shown) {
      return "ask".equals(step) && shown < 0.7 ? -1.0 : shown;
   }

   public static boolean shelfMoved(String step) {
      return "rolled".equals(step) || "off_shelf".equals(step) || "unknown".equals(step);
   }

   public static List<CustomizeScreenRules.ShopButton> shopButtons(
      String view, String step, @Nullable String sel, boolean own, boolean worn, long missing, double shown
   ) {
      if (!"shop".equals(view) || sel == null || shelfMoved(step)) {
         return List.of();
      } else if ("waiting".equals(step)) {
         return List.of(new CustomizeScreenRules.ShopButton("shop.yes", "off"));
      } else if (own) {
         return worn ? List.of() : List.of(new CustomizeScreenRules.ShopButton("shop.equip", "primary"));
      } else {
         boolean asking = "ask".equals(step);
         CustomizeScreenRules.ShopButton action = missing > 0L
            ? new CustomizeScreenRules.ShopButton("shop.store", "primary")
            : (
               asking
                  ? new CustomizeScreenRules.ShopButton("shop.yes", shown >= 0.7 ? "primary" : "held")
                  : new CustomizeScreenRules.ShopButton("shop.buy", "primary")
            );
         return asking ? List.of(new CustomizeScreenRules.ShopButton("shop.back", "idle"), action) : List.of(action);
      }
   }

   public static boolean shopAllows(String view, List<String> offers, List<String> owned, List<CustomizeScreenRules.ShopButton> buttons, String id) {
      if (id.startsWith("view.")) {
         return true;
      } else if (id.startsWith("offer.")) {
         return "shop".equals(view) && offers.contains(id.substring(6));
      } else {
         return !id.startsWith("wear.")
            ? buttons.stream().anyMatch(b -> b.id().equals(id) && ("primary".equals(b.look()) || "idle".equals(b.look())))
            : "wardrobe".equals(view) && owned.contains(id.substring(5));
      }
   }

   public static Customization withOwned(Customization config, OutfitShop shop, List<String> owned) {
      List<OutfitShop.Item> mine = shop.items()
         .stream()
         .filter(
            itemx -> owned.contains(itemx.id())
               && config.fields().containsKey(itemx.kind())
               && !config.fields().get(itemx.kind()).options().contains(itemx.id())
         )
         .toList();
      if (mine.isEmpty()) {
         return config;
      } else {
         Map<String, Customization.Field> fields = new LinkedHashMap<>(config.fields());

         for (OutfitShop.Item item : mine) {
            Customization.Field field = fields.get(item.kind());
            List<String> opts = new ArrayList<>(field.options());
            opts.add(item.id());
            fields.put(item.kind(), new Customization.Field(field.id(), field.style(), List.copyOf(opts)));
         }

         return new Customization(config.startingLook(), Map.copyOf(fields), config.modes(), config.tabs(), config.headwear());
      }
   }

   @Nullable
   public static CustomizeScreenRules.RaceSwatch raceColorSwatch(String fieldId, String optionId, @Nullable String baseMark) {
      RaceLookRules.MarkShape parsed = RaceLookRules.parseShape(baseMark);
      if ("hatColor".equals(fieldId)) {
         String fallback = parsed != null && "hat".equals(parsed.kind()) && HAT_PALETTES.containsKey(parsed.color()) ? parsed.color() : "plum";
         String key = !"default".equals(optionId) && HAT_PALETTES.containsKey(optionId) ? optionId : fallback;
         CustomizeScreenRules.HatPalette pal = HAT_PALETTES.get(key);
         boolean showSash = parsed == null || !"hat".equals(parsed.kind()) || "sash".equals(parsed.shape());
         return new CustomizeScreenRules.RaceSwatch(pal.felt(), showSash ? pal.silk().get(1) : null, key);
      } else if (!"hornColor".equals(fieldId)) {
         return null;
      } else {
         String fallback = parsed != null && "horns".equals(parsed.kind()) && HORN_PALETTES.containsKey(parsed.color()) ? parsed.color() : "black";
         String key = !"default".equals(optionId) && HORN_PALETTES.containsKey(optionId) ? optionId : fallback;
         CustomizeScreenRules.HornPalette pal = HORN_PALETTES.get(key);
         return new CustomizeScreenRules.RaceSwatch(pal.tones(), null, key);
      }
   }

   public static CloverAppearance rollLookForContext(
      Customization config, List<String> fields, CloverAppearance look, int seed, @Nullable String tab, @Nullable String race
   ) {
      CloverAppearance rolled = rollLook(config, fields, look, seed);
      if (!"race".equals(tab) && !"witch".equals(race) && look.get("hatColor") != null) {
         rolled = rolled.with("hatColor", look.hatColor());
      }

      if (!"race".equals(tab) && !"devil".equals(race) && look.get("hornColor") != null) {
         rolled = rolled.with("hornColor", look.hornColor());
      }

      return rolled;
   }

   public static CustomizeScreenRules.OutfitsShine outfitsShineState(double t, boolean fresh) {
      double period = fresh ? 2.8 : 5.5;
      double phase = (t / period % 1.0 + 1.0) % 1.0;
      return new CustomizeScreenRules.OutfitsShine(fresh, phase, period, fresh ? 0.14 : 0.08, fresh ? 1.0 : 0.0, fresh, phase * 1.65 - 0.12);
   }

   public record Focus(String field, int index) {
   }

   public record HairBounds(double halfWidth, double bottom, double top) {
      int scale(int w, int h, int preferred) {
         return Math.max(
            1, Math.min(preferred, Math.min((int)Math.floor(w / (2.0 * this.halfWidth + 1.0)), (int)Math.floor(h / (this.top - this.bottom + 1.0))))
         );
      }

      double centerY(double preferred, int h, int k) {
         double halfHeight = h / (2.0 * k);
         return Math.min(this.bottom - 0.5 + halfHeight, Math.max(preferred, this.top + 0.5 - halfHeight));
      }

      CustomizeScreenRules.HairBounds with(@Nullable CustomizeScreenRules.HairBounds mark) {
         return mark == null
            ? this
            : new CustomizeScreenRules.HairBounds(Math.max(this.halfWidth, mark.halfWidth), Math.min(this.bottom, mark.bottom), Math.max(this.top, mark.top));
      }
   }

   public record HatPalette(String id, List<String> felt, List<String> silk) {
   }

   public record HornPalette(String id, List<String> tones) {
   }

   public record OutfitsShine(boolean fresh, double phase, double period, double arcHalf, double halo, boolean sparkles, double sheenX) {
   }

   public record RaceSwatch(List<String> ramp, @Nullable String accent, String resolvedId) {
   }

   public record ShopButton(String id, String look) {
      public boolean priced() {
         return this.id.equals("shop.buy") || this.id.equals("shop.yes");
      }
   }
}
