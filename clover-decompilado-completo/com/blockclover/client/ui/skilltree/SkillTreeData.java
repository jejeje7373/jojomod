package com.blockclover.client.ui.skilltree;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class SkillTreeData {
   public static final List<String> TREE_BOOKS = List.of("asta", "yuno", "mimosa", "noelle", "sekke", "lotus", "mars", "magna", "heath", "luck", "revchi");
   public static final int SUMMARY_MAX = 160;
   public static final int MAX_POINTS = 10;
   public static final int BAR_SLOTS = 9;
   public static final String MODE_KEY_DEFAULT = "G";
   public static final List<String> DEFAULT_SLOT_KEYS = List.of("1", "2", "3", "4", "5", "6", "7", "8", "9");
   private static final String CORE_DIR = "/blockclover/skill_trees/";
   private static final String UI_DIR = "/assets/blockclover/ui/skill_tree/";
   private static final Map<String, List<String>> EFFECT_TARGETS = Map.ofEntries(
      Map.entry("heath_white_minute", List.of("heath_heavenly_ice_fang")),
      Map.entry("heath_measured_breath", List.of("heath_heavenly_ice_fang")),
      Map.entry("heath_last_grain", List.of("heath_heavenly_ice_fang")),
      Map.entry("heath_second_hand", List.of("heath_heavenly_ice_fang")),
      Map.entry("lotus_coughing_fit", List.of("lotus_smoke_garden")),
      Map.entry("mars_diamond_salute", List.of("mars_harpe")),
      Map.entry("mars_quarry_sense", List.of("mars_harpe")),
      Map.entry("mars_shard_counterweight", List.of("mars_nemean_armor")),
      Map.entry("revchi_appraisers_eye", List.of("revchi_iron_chain_binding")),
      Map.entry("revchi_spare_loop", List.of("revchi_iron_chain_binding")),
      Map.entry("revchi_careful_measure", List.of("revchi_pitless_viper")),
      Map.entry("sekke_little_watchman", List.of("sekke_poison_lizard")),
      Map.entry("luck_rain_runner", List.of("luck_thunder_god_boots")),
      Map.entry("luck_heel_turn", List.of("luck_thunder_god_boots")),
      Map.entry("luck_dry_ground", List.of("luck_thunder_god_boots")),
      Map.entry("luck_blue_afterglow", List.of("luck_thunder_god_boots", "luck_thunder_god_gloves"))
   );
   private static final Set<String> SHARED_SPARK = Set.of("luck_far_conductor", "luck_current_break", "luck_forked_anklet");
   private static final Map<String, String> WIND_CARD_LABELS = Map.of(
      "Feather time", "Mark duration", "Focused pair", "Foe hit by both slashes", "Split pair", "Other foes"
   );
   private static final Map<String, SkillTreeData.UnitConv> V1_UNITS = Map.of(
      "ticks",
      new SkillTreeData.UnitConv("s", 0.05),
      "tick",
      new SkillTreeData.UnitConv("", 1.0),
      "blocks",
      new SkillTreeData.UnitConv("blocks", 1.0),
      "hp",
      new SkillTreeData.UnitConv("hp", 1.0),
      "pct",
      new SkillTreeData.UnitConv("pct", 1.0),
      "mana",
      new SkillTreeData.UnitConv("mana", 1.0),
      "degrees",
      new SkillTreeData.UnitConv("deg", 1.0),
      "deg",
      new SkillTreeData.UnitConv("deg", 1.0)
   );
   @Nullable
   private static SkillTreeData.Meta cachedMeta;
   @Nullable
   private static JsonObject cachedShortEffects;
   private static final Map<String, JsonObject> RAW_TREES = new HashMap<>();

   private SkillTreeData() {
   }

   public static synchronized SkillTreeData.Meta meta() {
      if (cachedMeta == null) {
         JsonObject obj = loadJson("/assets/blockclover/ui/skill_tree/meta.json");
         List<String> order = new ArrayList<>();

         for (JsonElement e : obj.getAsJsonArray("booksOrder")) {
            order.add(e.getAsString());
         }

         List<SkillTreeData.Milestone> ms = new ArrayList<>();

         for (JsonElement e : obj.getAsJsonArray("milestones")) {
            JsonObject m = e.getAsJsonObject();
            String quest = m.has("quest") && !m.get("quest").isJsonNull() ? m.get("quest").getAsString() : null;
            ms.add(new SkillTreeData.Milestone(m.get("id").getAsString(), m.get("name").getAsString(), quest));
         }

         Map<String, SkillTreeData.BookMeta> books = new LinkedHashMap<>();

         for (Entry<String, JsonElement> e : obj.getAsJsonObject("books").entrySet()) {
            JsonObject b = e.getValue().getAsJsonObject();
            int[] tones = new int[6];
            JsonArray ta = b.getAsJsonArray("tones");

            for (int i = 0; i < 6; i++) {
               tones[i] = ta.get(i).getAsInt();
            }

            List<SkillTreeData.PageMeta> pages = new ArrayList<>();

            for (JsonElement pe : b.getAsJsonArray("pages")) {
               JsonObject po = pe.getAsJsonObject();
               pages.add(
                  new SkillTreeData.PageMeta(
                     po.get("id").getAsString(),
                     po.get("numbered").getAsBoolean(),
                     po.get("level").getAsInt(),
                     po.get("milestone").getAsString(),
                     po.get("milestoneName").getAsString()
                  )
               );
            }

            books.put(
               e.getKey(),
               new SkillTreeData.BookMeta(
                  b.get("magic").getAsString(), b.get("element").getAsString(), tones, b.get("modeOnBar").getAsBoolean(), List.copyOf(pages)
               )
            );
         }

         cachedMeta = new SkillTreeData.Meta(List.copyOf(order), List.copyOf(ms), Collections.unmodifiableMap(books));
      }

      return cachedMeta;
   }

   public static synchronized JsonObject shortEffects() {
      if (cachedShortEffects == null) {
         cachedShortEffects = loadJsonWithFallback("/blockclover/skill_trees/short_effects.json", "/assets/blockclover/ui/skill_tree/short_effects.json");
      }

      return cachedShortEffects;
   }

   public static synchronized JsonObject rawTree(String book) {
      return RAW_TREES.computeIfAbsent(
         book, b -> loadJsonWithFallback("/blockclover/skill_trees/" + b + ".json", "/assets/blockclover/ui/skill_tree/" + b + ".json")
      );
   }

   public static boolean hasTree(@Nullable String book) {
      return book != null && TREE_BOOKS.contains(book);
   }

   public static Map<String, SkillTreeData.Tree> loadAll(SkillTreeText text, Function<String, String> moveName, @Nullable String dodgeName) {
      Map<String, SkillTreeData.Tree> out = new LinkedHashMap<>();

      for (String book : TREE_BOOKS) {
         out.put(book, loadBook(book, text, moveName, dodgeName));
      }

      return Collections.unmodifiableMap(out);
   }

   public static SkillTreeData.Tree loadBook(String book, SkillTreeText text, Function<String, String> moveName, @Nullable String dodgeName) {
      SkillTreeData.Meta meta = meta();
      SkillTreeData.BookMeta bm = meta.books().get(book);
      if (bm == null) {
         throw new IllegalArgumentException("Unknown skill-tree book: " + book);
      } else {
         JsonObject raw = rawTree(book);
         Map<String, String> milestones = meta.milestoneNames();
         JsonObject seRoot = shortEffects();
         JsonObject bookShort = seRoot.has(book) && seRoot.get(book).isJsonObject() ? seRoot.getAsJsonObject(book) : new JsonObject();
         Map<String, String> actives = new HashMap<>();
         JsonArray rawNodes = raw.getAsJsonArray("nodes");

         for (JsonElement ne : rawNodes) {
            JsonObject n = ne.getAsJsonObject();
            if ("active".equals(n.get("type").getAsString())) {
               String nid = n.get("id").getAsString();
               actives.put(book + "_" + nid, resolveNodeName(book, nid, n.get("name").getAsString(), text));
            }
         }

         Function<String, String> nameOf = move -> {
            if ("dodge".equals(move)) {
               return dodgeName != null ? dodgeName : text.dodge();
            } else {
               String act = actives.get(move);
               return act != null ? act.toUpperCase(Locale.ROOT) : moveName.apply(move);
            }
         };
         JsonArray rawBranches = raw.getAsJsonArray("branches");
         List<JsonObject> branchObjs = new ArrayList<>();
         Map<String, Integer> branchIndex = new HashMap<>();

         for (int i = 0; i < rawBranches.size(); i++) {
            JsonObject bo = rawBranches.get(i).getAsJsonObject();
            branchObjs.add(bo);
            branchIndex.put(bo.get("id").getAsString(), i);
         }

         List<SkillTreeData.MutableNode> mNodes = new ArrayList<>();

         for (JsonElement nex : rawNodes) {
            JsonObject n = nex.getAsJsonObject();
            String nid = n.get("id").getAsString();
            String branchId = n.get("branch").getAsString();
            Integer bIdx = branchIndex.get(branchId);
            if (bIdx == null) {
               throw new IllegalStateException("skill tree " + book + ": unknown branch " + branchId);
            }

            String type = n.get("type").getAsString();
            String own = "active".equals(type) ? book + "_" + nid : null;
            String named = n.has("modifies") && !n.get("modifies").isJsonNull() ? n.get("modifies").getAsString() : null;
            List<String> effectsTargets = new ArrayList<>();
            if (named != null) {
               effectsTargets.add(named);
            } else {
               for (JsonElement ee : n.getAsJsonArray("effects")) {
                  String hook = ee.getAsJsonObject().get("hook").getAsString();
                  List<String> mapped = EFFECT_TARGETS.get(hook);
                  if (mapped != null) {
                     effectsTargets.addAll(mapped);
                  }
               }
            }

            for (JsonElement eex : n.getAsJsonArray("effects")) {
               if (SHARED_SPARK.contains(eex.getAsJsonObject().get("hook").getAsString())) {
                  effectsTargets.add("luck_thunder_god_boots");
                  effectsTargets.add("luck_thunder_god_gloves");
                  break;
               }
            }

            LinkedHashSet<String> idSet = new LinkedHashSet<>();
            if (own != null) {
               idSet.add(own);
            } else {
               idSet.addAll(effectsTargets);
            }

            List<SkillTreeData.Target> targets = new ArrayList<>();

            for (String tid : idSet) {
               targets.add(new SkillTreeData.Target(tid, nameOf.apply(tid)));
            }

            String role = own != null ? "newMove" : (!targets.isEmpty() ? "upgrade" : "passive");
            String move = targets.isEmpty() ? null : targets.getFirst().id();
            String moveLabel = targets.isEmpty() ? null : targets.getFirst().name();
            String name = resolveNodeName(book, nid, n.get("name").getAsString(), text);
            String summary = resolveNodeSummary(book, nid, cardCopy(n), text);
            String shortLine = bookShort.has(nid) && !bookShort.get(nid).isJsonNull() ? bookShort.get(nid).getAsString() : "";
            shortLine = resolveShortEffect(book, nid, shortLine.trim().isEmpty() ? "" : shortLine, text);
            List<SkillTreeData.ParamRow> params = new ArrayList<>();

            for (JsonElement eexx : n.getAsJsonArray("effects")) {
               params.addAll(effectRows(eexx.getAsJsonObject(), text));
            }

            List<SkillTreeData.CompareRow> compare = new ArrayList<>();
            if (n.has("compare") && n.get("compare").isJsonArray()) {
               for (JsonElement ce : n.getAsJsonArray("compare")) {
                  compare.add(compareRow(ce.getAsJsonObject(), book, text));
               }
            }

            List<String> reqs = stringList(n.getAsJsonArray("requires"));
            List<String> pgs = stringList(n.getAsJsonArray("pages"));
            String excl = n.has("exclusive") && !n.get("exclusive").isJsonNull() ? n.get("exclusive").getAsString() : null;
            String msId = n.get("milestone").getAsString();
            String msName = milestones.getOrDefault(msId, msId);
            mNodes.add(
               new SkillTreeData.MutableNode(
                  nid,
                  name,
                  type,
                  bIdx,
                  n.get("level").getAsInt(),
                  msId,
                  msName,
                  reqs,
                  pgs,
                  excl,
                  summary,
                  role,
                  List.copyOf(targets),
                  shortLine,
                  List.copyOf(params),
                  List.copyOf(compare),
                  move,
                  moveLabel
               )
            );
         }

         Map<String, SkillTreeData.MutableNode> byId = new HashMap<>();

         for (SkillTreeData.MutableNode mn : mNodes) {
            byId.put(mn.id, mn);
         }

         Map<String, Integer> depth = new HashMap<>();

         for (SkillTreeData.MutableNode mn : mNodes) {
            List<SkillTreeData.MutableNode> ps = inBranch(mn, byId);
            if (ps.isEmpty()) {
               mn.also = new ArrayList<>(mn.requires);
            } else {
               SkillTreeData.MutableNode first = ps.getFirst();
               int firstDepth = depthOf(first, byId, depth, new HashSet<>());

               for (int i = 1; i < ps.size(); i++) {
                  SkillTreeData.MutableNode cand = ps.get(i);
                  int cd = depthOf(cand, byId, depth, new HashSet<>());
                  if (cd > firstDepth) {
                     first = cand;
                     firstDepth = cd;
                  }
               }

               Set<String> above = new HashSet<>();
               climb(first, byId, above);
               mn.parent = first.id;
               List<String> also = new ArrayList<>();

               for (String r : mn.requires) {
                  if (!above.contains(r)) {
                     also.add(r);
                  }
               }

               mn.also = also;
            }
         }

         List<SkillTreeData.Node> nodes = mNodes.stream().map(SkillTreeData.MutableNode::freeze).toList();
         List<SkillTreeData.Branch> branches = new ArrayList<>();

         for (int b = 0; b < branchObjs.size(); b++) {
            JsonObject bo = branchObjs.get(b);
            String bid = bo.get("id").getAsString();
            String bname = bo.get("name").getAsString();
            String purpose = bo.has("purpose") && !bo.get("purpose").isJsonNull() ? bo.get("purpose").getAsString() : "";
            SkillTreeData.Origin origin = null;
            if (bo.has("origin") && bo.get("origin").isJsonObject()) {
               JsonObject oo = bo.getAsJsonObject("origin");
               origin = new SkillTreeData.Origin(oo.get("name").getAsString(), stringList(oo.getAsJsonArray("pages")));
            }

            LinkedHashMap<String, Integer> freq = new LinkedHashMap<>();
            List<SkillTreeData.Target> newMoves = new ArrayList<>();

            for (SkillTreeData.Node nx : nodes) {
               if (nx.branch() == b) {
                  for (SkillTreeData.Target t : nx.targets()) {
                     freq.merge(t.id(), 1, Integer::sum);
                  }

                  if ("newMove".equals(nx.role())) {
                     newMoves.addAll(nx.targets());
                  }
               }
            }

            List<Entry<String, Integer>> sorted = new ArrayList<>(freq.entrySet());
            sorted.sort((a, c) -> Integer.compare(c.getValue(), a.getValue()));
            List<SkillTreeData.Target> bTargets = new ArrayList<>();

            for (Entry<String, Integer> e : sorted) {
               bTargets.add(new SkillTreeData.Target(e.getKey(), nameOf.apply(e.getKey())));
            }

            boolean movement = "magna".equals(book) && "cinder_runner".equals(bid) || "luck".equals(book) && "footwork".equals(bid);
            branches.add(new SkillTreeData.Branch(bid, bname, purpose, origin, List.copyOf(bTargets), List.copyOf(newMoves), movement ? text.movement() : null));
         }

         List<SkillTreeData.Build> builds = new ArrayList<>();
         if (raw.has("builds") && raw.get("builds").isJsonArray()) {
            for (JsonElement be : raw.getAsJsonArray("builds")) {
               JsonObject bo = be.getAsJsonObject();
               builds.add(new SkillTreeData.Build(bo.get("name").getAsString(), stringList(bo.getAsJsonArray("order"))));
            }
         }

         List<SkillTreeData.Page> pages = new ArrayList<>();

         for (SkillTreeData.PageMeta pm : bm.pages()) {
            pages.add(new SkillTreeData.Page(pm.id(), moveName.apply(pm.id()), pm.numbered(), pm.level(), pm.milestone(), pm.milestoneName()));
         }

         return new SkillTreeData.Tree(
            book,
            raw.get("role").getAsString(),
            bm.magic(),
            bm.element(),
            (int[])bm.tones().clone(),
            bm.modeOnBar(),
            List.copyOf(branches),
            List.copyOf(nodes),
            List.copyOf(builds),
            List.copyOf(pages)
         );
      }
   }

   public static String closedPageText(List<SkillTreeData.Page> pages, int level, Predicate<String> completed, SkillTreeText text, @Nullable String key) {
      int requiredLevel = 0;
      LinkedHashSet<String> steps = new LinkedHashSet<>();

      for (SkillTreeData.Page page : pages) {
         if (page.level() > requiredLevel) {
            requiredLevel = page.level();
         }

         if (!completed.test(page.milestone())) {
            steps.add(page.milestoneName() != null ? page.milestoneName() : page.milestone());
         }
      }

      List<String> parts = new ArrayList<>();
      parts.add(key == null ? text.branchLocked() : text.branchKeyLocked(key));
      if (level < requiredLevel) {
         parts.add(text.needLevel(requiredLevel));
      }

      parts.addAll(steps);
      return String.join(". ", parts) + ".";
   }

   public static String nodeHeading(SkillTreeData.Node n, Function<String, String> keyForMove, SkillTreeText text) {
      if (n.targets().isEmpty()) {
         return text.role(n.role());
      } else {
         List<String> names = new ArrayList<>();

         for (SkillTreeData.Target t : n.targets()) {
            String key = keyForMove.apply(t.id());
            names.add(key == null ? t.name() : text.keyTarget(t.name(), key));
         }

         return text.namedRole(text.role(n.role()), String.join(" / ", names));
      }
   }

   public static String num(double v) {
      double r = Math.round(v * 100.0) / 100.0;
      if (r == Math.rint(r) && Math.abs(r) < 1.0E15) {
         return Long.toString((long)r);
      } else {
         String s = String.format(Locale.ROOT, "%.2f", r);

         while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
         }

         if (s.endsWith(".")) {
            s = s.substring(0, s.length() - 1);
         }

         return s;
      }
   }

   private static String shown(double v, String unit) {
      return num("ticks".equals(unit) ? v / 20.0 : v);
   }

   public static String unitText(double v, String unit, SkillTreeText text) {
      return text.unit(unit, shown(v, unit));
   }

   public static String cardCopy(JsonObject n) {
      if (n.has("playerSummary") && !n.get("playerSummary").isJsonNull()) {
         return n.get("playerSummary").getAsString();
      } else {
         String s = n.get("summary").getAsString();
         if (s.length() <= 160) {
            return s;
         } else {
            String cut = s.substring(0, 158);
            int at = cut.lastIndexOf(32);
            String head = at > 0 ? cut.substring(0, at) : cut.substring(0, 157);
            return head.replaceAll("[\\s,;:.–-]+$", "") + "...";
         }
      }
   }

   private static List<SkillTreeData.ParamRow> effectRows(JsonObject e, SkillTreeText text) {
      List<SkillTreeData.ParamRow> out = new ArrayList<>();
      JsonObject params = e.getAsJsonObject("params");
      if (e.has("paramDisplay") && e.get("paramDisplay").isJsonObject()) {
         JsonObject pd = e.getAsJsonObject("paramDisplay");

         for (Entry<String, JsonElement> entry : pd.entrySet()) {
            JsonObject d = entry.getValue().getAsJsonObject();
            if (d.get("visible").getAsBoolean() && params.has(entry.getKey())) {
               double val = params.get(entry.getKey()).getAsDouble();
               out.add(new SkillTreeData.ParamRow(d.get("label").getAsString(), unitText(val, d.get("unit").getAsString(), text)));
            }
         }

         return out;
      } else {
         for (Entry<String, JsonElement> entryx : params.entrySet()) {
            if (entryx.getValue().isJsonPrimitive() && entryx.getValue().getAsJsonPrimitive().isNumber()) {
               out.add(paramRow(entryx.getKey(), entryx.getValue().getAsDouble(), text));
            }
         }

         return out;
      }
   }

   private static SkillTreeData.ParamRow paramRow(String key, double value, SkillTreeText text) {
      String[] parts = key.split("_");
      List<String> words = new ArrayList<>(List.of(parts));
      SkillTreeData.UnitConv u = V1_UNITS.get(words.getLast());
      if (u != null && words.size() > 1) {
         words.removeLast();
      }

      String label = String.join(" ", words);
      if (!label.isEmpty()) {
         label = Character.toUpperCase(label.charAt(0)) + label.substring(1);
      }

      String uKey = u != null ? u.unit() : "";
      double scaled = value * (u != null ? u.scale() : 1.0);
      return new SkillTreeData.ParamRow(label, text.unit(uKey, num(scaled)));
   }

   private static SkillTreeData.CompareRow compareRow(JsonObject c, String book, SkillTreeText text) {
      String rawLabel = c.get("label").getAsString();
      String label = "yuno".equals(book) ? WIND_CARD_LABELS.getOrDefault(rawLabel, rawLabel) : rawLabel;
      double before = c.get("before").getAsDouble();
      double after = c.get("after").getAsDouble();
      String unit = c.get("unit").getAsString();
      String better = c.get("better").getAsString();
      Boolean gain = "neutral".equals(better) ? null : after > before == "up".equals(better);
      return new SkillTreeData.CompareRow(label, text.arrow(shown(before, unit), unitText(after, unit, text)), gain);
   }

   private static String resolveNodeName(String book, String nodeId, String fallback, SkillTreeText text) {
      String key = "blockclover.skill." + book + "." + nodeId + ".name";
      return text.has(key) ? text.raw(key) : fallback;
   }

   private static String resolveNodeSummary(String book, String nodeId, String fallback, SkillTreeText text) {
      String key = "blockclover.skill." + book + "." + nodeId + ".summary";
      return text.has(key) ? text.raw(key) : fallback;
   }

   private static String resolveShortEffect(String book, String nodeId, String fallback, SkillTreeText text) {
      String key = "blockclover.skill." + book + "." + nodeId + ".short";
      return text.has(key) ? text.raw(key) : fallback;
   }

   private static List<SkillTreeData.MutableNode> inBranch(SkillTreeData.MutableNode n, Map<String, SkillTreeData.MutableNode> byId) {
      List<SkillTreeData.MutableNode> out = new ArrayList<>();

      for (String r : n.requires) {
         SkillTreeData.MutableNode p = byId.get(r);
         if (p != null && p.branch == n.branch) {
            out.add(p);
         }
      }

      return out;
   }

   private static int depthOf(SkillTreeData.MutableNode n, Map<String, SkillTreeData.MutableNode> byId, Map<String, Integer> depth, Set<String> seen) {
      if (seen.contains(n.id)) {
         throw new IllegalStateException("Cycle at skill node " + n.id);
      } else {
         Integer cached = depth.get(n.id);
         if (cached != null) {
            return cached;
         } else {
            Set<String> nextSeen = new HashSet<>(seen);
            nextSeen.add(n.id);
            int best = -1;

            for (SkillTreeData.MutableNode p : inBranch(n, byId)) {
               best = Math.max(best, depthOf(p, byId, depth, nextSeen));
            }

            int d = best + 1;
            depth.put(n.id, d);
            return d;
         }
      }
   }

   private static void climb(SkillTreeData.MutableNode p, Map<String, SkillTreeData.MutableNode> byId, Set<String> above) {
      if (above.add(p.id)) {
         for (String r : p.requires) {
            SkillTreeData.MutableNode q = byId.get(r);
            if (q != null) {
               climb(q, byId, above);
            }
         }
      }
   }

   private static List<String> stringList(@Nullable JsonArray a) {
      if (a == null) {
         return List.of();
      } else {
         List<String> out = new ArrayList<>(a.size());

         for (JsonElement e : a) {
            out.add(e.getAsString());
         }

         return List.copyOf(out);
      }
   }

   private static JsonObject loadJsonWithFallback(String primary, String fallback) {
      InputStream in = SkillTreeData.class.getResourceAsStream(primary);
      String chosen = primary;
      if (in == null) {
         in = SkillTreeData.class.getResourceAsStream(fallback);
         chosen = fallback;
      }

      if (in == null) {
         throw new IllegalStateException("Missing resource " + primary + " (and fallback " + fallback + "): run node tools/gui-lab/export_skill_tree.mjs");
      } else {
         try {
            JsonObject var5;
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               var5 = JsonParser.parseReader(reader).getAsJsonObject();
            }

            return var5;
         } catch (IOException var9) {
            throw new UncheckedIOException("Failed reading " + chosen, var9);
         }
      }
   }

   private static JsonObject loadJson(String path) {
      InputStream in = SkillTreeData.class.getResourceAsStream(path);
      if (in == null) {
         throw new IllegalStateException("Missing resource " + path + ": run node tools/gui-lab/export_skill_tree.mjs");
      } else {
         try {
            JsonObject var3;
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               var3 = JsonParser.parseReader(reader).getAsJsonObject();
            }

            return var3;
         } catch (IOException var7) {
            throw new UncheckedIOException("Failed reading " + path, var7);
         }
      }
   }

   public record BookMeta(String magic, String element, int[] tones, boolean modeOnBar, List<SkillTreeData.PageMeta> pages) {
   }

   public record Branch(
      String id,
      String name,
      String purpose,
      @Nullable SkillTreeData.Origin origin,
      List<SkillTreeData.Target> targets,
      List<SkillTreeData.Target> newMoves,
      @Nullable String focusLabel
   ) {
   }

   public record Build(String name, List<String> order) {
   }

   public record CompareRow(String label, String text, @Nullable Boolean gain) {
   }

   public record Meta(List<String> booksOrder, List<SkillTreeData.Milestone> milestones, Map<String, SkillTreeData.BookMeta> books) {
      public Map<String, String> milestoneNames() {
         Map<String, String> out = new LinkedHashMap<>();

         for (SkillTreeData.Milestone m : this.milestones) {
            out.put(m.id(), m.name());
         }

         return out;
      }

      public Map<String, String> questToMilestone() {
         Map<String, String> out = new LinkedHashMap<>();

         for (SkillTreeData.Milestone m : this.milestones) {
            if (m.quest() != null && !m.quest().isEmpty()) {
               out.put(m.quest(), m.id());
            }
         }

         return out;
      }
   }

   public record Milestone(String id, String name, @Nullable String quest) {
   }

   private static final class MutableNode {
      final String id;
      final String name;
      final String type;
      final String milestone;
      final String milestoneName;
      final String summary;
      final String role;
      final String shortEffect;
      final int branch;
      final int level;
      final List<String> requires;
      final List<String> pages;
      @Nullable
      final String exclusive;
      @Nullable
      final String move;
      @Nullable
      final String moveName;
      final List<SkillTreeData.Target> targets;
      final List<SkillTreeData.ParamRow> params;
      final List<SkillTreeData.CompareRow> compare;
      @Nullable
      String parent;
      List<String> also = List.of();

      MutableNode(
         String id,
         String name,
         String type,
         int branch,
         int level,
         String milestone,
         String milestoneName,
         List<String> requires,
         List<String> pages,
         @Nullable String exclusive,
         String summary,
         String role,
         List<SkillTreeData.Target> targets,
         String shortEffect,
         List<SkillTreeData.ParamRow> params,
         List<SkillTreeData.CompareRow> compare,
         @Nullable String move,
         @Nullable String moveName
      ) {
         this.id = id;
         this.name = name;
         this.type = type;
         this.branch = branch;
         this.level = level;
         this.milestone = milestone;
         this.milestoneName = milestoneName;
         this.requires = requires;
         this.pages = pages;
         this.exclusive = exclusive;
         this.summary = summary;
         this.role = role;
         this.targets = targets;
         this.shortEffect = shortEffect;
         this.params = params;
         this.compare = compare;
         this.move = move;
         this.moveName = moveName;
      }

      SkillTreeData.Node freeze() {
         return new SkillTreeData.Node(
            this.id,
            this.name,
            this.type,
            this.branch,
            this.level,
            this.milestone,
            this.milestoneName,
            this.requires,
            this.pages,
            this.exclusive,
            this.summary,
            this.role,
            this.targets,
            this.shortEffect,
            this.params,
            this.compare,
            this.move,
            this.moveName,
            this.move,
            this.moveName,
            this.parent,
            List.copyOf(this.also)
         );
      }
   }

   public record Node(
      String id,
      String name,
      String type,
      int branch,
      int level,
      String milestone,
      String milestoneName,
      List<String> requires,
      List<String> pages,
      @Nullable String exclusive,
      String summary,
      String role,
      List<SkillTreeData.Target> targets,
      String shortEffect,
      List<SkillTreeData.ParamRow> params,
      List<SkillTreeData.CompareRow> compare,
      @Nullable String move,
      @Nullable String moveName,
      @Nullable String improves,
      @Nullable String improvesName,
      @Nullable String parent,
      List<String> also
   ) {
   }

   public record Origin(String name, List<String> pages) {
   }

   public record Page(String id, String name, boolean numbered, int level, String milestone, String milestoneName) {
   }

   public record PageMeta(String id, boolean numbered, int level, String milestone, String milestoneName) {
   }

   public record ParamRow(String label, String text) {
   }

   public record Target(String id, String name) {
   }

   public record Tree(
      String book,
      String role,
      String magic,
      String element,
      int[] tones,
      boolean modeOnBar,
      List<SkillTreeData.Branch> branches,
      List<SkillTreeData.Node> nodes,
      List<SkillTreeData.Build> builds,
      List<SkillTreeData.Page> pages
   ) {
      @Nullable
      public SkillTreeData.Node node(@Nullable String id) {
         if (id == null) {
            return null;
         } else {
            for (SkillTreeData.Node n : this.nodes) {
               if (n.id().equals(id)) {
                  return n;
               }
            }

            return null;
         }
      }

      @Nullable
      public SkillTreeData.Page page(String id) {
         for (SkillTreeData.Page p : this.pages) {
            if (p.id().equals(id)) {
               return p;
            }
         }

         return null;
      }
   }

   private record UnitConv(String unit, double scale) {
   }
}
