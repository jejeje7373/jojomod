package com.blockclover.skill;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class SkillTreeRules {
   public static final List<String> MILESTONES = List.of("grimoire", "church_hearth", "first_lesson", "oath", "july");
   public static final Map<String, String> MILESTONE_QUESTS = Map.of(
      "grimoire", "prelude/m6", "church_hearth", "prelude/m3", "first_lesson", "prelude/m4", "oath", "prelude/m5", "july", "prelude/jul_wolves"
   );
   public static final List<String> TYPES = List.of("minor", "notable", "keystone", "modifier", "active");
   public static final List<String> EVENTS = List.of("hit", "hitTaken", "dodge", "cast", "kill");
   public static final List<String> BRIEF_KEYS = List.of("purpose", "visual", "audio", "animation", "geometry", "timing", "telegraph");
   public static final int HAGE_CAP = 10;
   public static final Map<String, Integer> HAGE_FIXTURE = Map.of("grimoire", 1, "church_hearth", 3, "first_lesson", 4, "oath", 5, "july", 8);
   public static final int MIN_NODES_BY_10 = 15;
   public static final List<String> UNITS = List.of("hp", "mana", "blocks", "s", "ticks", "pct", "deg", "count");
   public static final List<String> BETTER = List.of("up", "down", "neutral");
   public static final int PLAYER_SUMMARY_MAX = 160;
   private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9_]*$");
   private static final Pattern NON_SPACE = Pattern.compile("\\S");
   private static final Pattern HYPHEN_OR_DASH = Pattern.compile("[-\\u2010-\\u2015]");
   private static final Map<String, String> UNIT_TEXT = Map.of(
      "hp", " HP", "mana", " mana", "blocks", " blocks", "s", " s", "pct", "%", "deg", "°", "count", ""
   );
   private static final Set<String> TREE_KEYS = Set.of("version", "book", "role", "branches", "nodes", "builds", "retired");
   private static final Set<String> RETIRED_KEYS = Set.of("id", "name", "replacedBy");
   private static final Set<String> BRANCH_KEYS = Set.of("id", "name", "origin", "purpose");
   private static final Set<String> ORIGIN_KEYS = Set.of("name", "pages");
   private static final Set<String> NODE_KEYS = Set.of(
      "id",
      "name",
      "branch",
      "type",
      "level",
      "milestone",
      "requires",
      "pages",
      "exclusive",
      "summary",
      "playerSummary",
      "modifies",
      "compare",
      "effects",
      "brief"
   );
   private static final Set<String> COMPARE_KEYS = Set.of("label", "before", "after", "unit", "better");
   private static final Set<String> EFFECT_KEYS = Set.of("hook", "params", "rule", "paramDisplay");
   private static final Set<String> PARAM_DISPLAY_KEYS = Set.of("label", "visible", "unit");
   private static final Set<String> BRIEF_KEY_SET = Set.copyOf(BRIEF_KEYS);
   private static final Set<String> BUILD_KEYS = Set.of("name", "order");

   private SkillTreeRules() {
   }

   private static String trim(double value) {
      double rounded = Math.round(value * 100.0) / 100.0;
      if (rounded == 0.0) {
         return "0";
      } else if (rounded == Math.rint(rounded) && Math.abs(rounded) < 1.0E15) {
         return Long.toString((long)rounded);
      } else {
         String s = Double.toString(rounded);
         return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
      }
   }

   public static String formatValue(double value, String unit) {
      return "ticks".equals(unit) ? trim(value / 20.0) + " s" : trim(value) + UNIT_TEXT.getOrDefault(unit, "");
   }

   public static List<Entry<String, String>> shownParams(SkillTreeDef.Effect effect) {
      List<Entry<String, String>> out = new ArrayList<>();

      for (Entry<String, Double> entry : effect.params().entrySet()) {
         String key = entry.getKey();
         double value = entry.getValue();
         SkillTreeDef.ParamDisplay display = effect.paramDisplay() == null ? null : effect.paramDisplay().get(key);
         if (display != null) {
            if (display.visible()) {
               out.add(Map.entry(display.label(), formatValue(value, display.unit())));
            }
         } else {
            out.add(Map.entry(key.replace('_', ' '), trim(value)));
         }
      }

      return List.copyOf(out);
   }

   public static boolean reached(String milestone, String at) {
      int need = MILESTONES.indexOf(milestone);
      int have = MILESTONES.indexOf(at);
      return need >= 0 && have >= 0 && need <= have;
   }

   public static Set<String> cumulativeMilestones(@Nullable String at) {
      int idx = at == null ? -1 : MILESTONES.indexOf(at);
      return idx < 0 ? Set.of() : Set.copyOf(MILESTONES.subList(0, idx + 1));
   }

   public static Set<String> milestonesFromQuests(boolean hasBook, Predicate<String> questFinished) {
      Set<String> out = new LinkedHashSet<>();
      if (hasBook || questFinished.test(MILESTONE_QUESTS.get("grimoire"))) {
         out.add("grimoire");
      }

      for (String milestone : MILESTONES) {
         if (!"grimoire".equals(milestone)) {
            String quest = MILESTONE_QUESTS.get(milestone);
            if (quest != null && questFinished.test(quest)) {
               out.addAll(cumulativeMilestones(milestone));
            }
         }
      }

      return Set.copyOf(out);
   }

   public static String highestMilestone(Set<String> milestones) {
      String best = "";

      for (String m : MILESTONES) {
         if (milestones.contains(m)) {
            best = m;
         }
      }

      return best;
   }

   private static boolean isId(@Nullable JsonElement el) {
      return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() && ID.matcher(el.getAsString()).matches();
   }

   private static boolean isIdStr(@Nullable String s) {
      return s != null && ID.matcher(s).matches();
   }

   private static boolean isText(@Nullable JsonElement el) {
      return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString() && NON_SPACE.matcher(el.getAsString()).find();
   }

   private static boolean isNum(@Nullable JsonElement el) {
      if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
         double v = el.getAsDouble();
         return Double.isFinite(v);
      } else {
         return false;
      }
   }

   private static boolean isInt(@Nullable JsonElement el) {
      if (!isNum(el)) {
         return false;
      } else {
         double v = el.getAsDouble();
         return v == Math.rint(v) && v >= -2.1474836E9F && v <= 2.147483647E9;
      }
   }

   private static boolean isIdList(@Nullable JsonElement el) {
      if (el != null && el.isJsonArray()) {
         JsonArray arr = el.getAsJsonArray();
         Set<String> seen = new HashSet<>();

         for (JsonElement item : arr) {
            if (!isId(item) || !seen.add(item.getAsString())) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static void checkExtra(JsonObject obj, Set<String> allowed, String at, List<String> bad) {
      for (String k : obj.keySet()) {
         if (!allowed.contains(k)) {
            bad.add(at + ": unknown field " + k);
         }
      }
   }

   private static List<String> stringList(JsonArray arr) {
      List<String> out = new ArrayList<>(arr.size());

      for (JsonElement e : arr) {
         out.add(e.getAsString());
      }

      return List.copyOf(out);
   }

   public static SkillTreeDef.Tree normalizeTree(@Nullable JsonElement root) {
      List<String> bad = new ArrayList<>();
      if (root != null && root.isJsonObject()) {
         JsonObject json = root.getAsJsonObject();
         String bookLabel = isId(json.get("book")) ? json.get("book").getAsString() : "?";
         checkExtra(json, TREE_KEYS, "tree", bad);
         int version = isInt(json.get("version")) ? json.get("version").getAsInt() : -1;
         if (version != 1 && version != 2) {
            bad.add("version: must be 1 or 2");
         }

         boolean v2 = version == 2;
         if (!isId(json.get("book"))) {
            bad.add("book: must be a lowercase id");
         }

         if (!isText(json.get("role"))) {
            bad.add("role: missing");
         }

         JsonArray rawBranches = json.get("branches") != null && json.get("branches").isJsonArray() ? json.getAsJsonArray("branches") : null;
         if (rawBranches == null) {
            bad.add("branches: must be a list");
         } else {
            if (rawBranches.size() < 2 || rawBranches.size() > 3) {
               bad.add("branches: two or three");
            }

            for (int i = 0; i < rawBranches.size(); i++) {
               JsonElement el = rawBranches.get(i);
               JsonObject b = el.isJsonObject() ? el.getAsJsonObject() : null;
               if (b == null || !isId(b.get("id"))) {
                  bad.add("branches[" + i + "]: id must be a lowercase id");
               }

               if (b == null || !isText(b.get("name"))) {
                  bad.add("branches[" + i + "]: name missing");
               }

               if (b != null) {
                  checkExtra(b, BRANCH_KEYS, "branches[" + i + "]", bad);
                  if (b.has("purpose") && !isText(b.get("purpose"))) {
                     bad.add("branches[" + i + "]: purpose must be text");
                  }

                  if (b.has("origin")) {
                     JsonObject orig = b.get("origin").isJsonObject() ? b.getAsJsonObject("origin") : null;
                     if (orig != null && isText(orig.get("name")) && isIdList(orig.get("pages"))) {
                        checkExtra(orig, ORIGIN_KEYS, "branches[" + i + "].origin", bad);
                     } else {
                        bad.add("branches[" + i + "]: origin needs a name and page ids");
                     }
                  }
               }
            }
         }

         JsonArray rawNodes = json.get("nodes") != null && json.get("nodes").isJsonArray() ? json.getAsJsonArray("nodes") : null;
         if (rawNodes == null) {
            bad.add("nodes: must be a list");
         } else {
            if (rawNodes.size() < 15) {
               bad.add("nodes: at least 15");
            }

            for (int i = 0; i < rawNodes.size(); i++) {
               JsonElement elx = rawNodes.get(i);
               JsonObject n = elx.isJsonObject() ? elx.getAsJsonObject() : null;
               String at = "nodes[" + i + "]" + (n != null && isId(n.get("id")) ? " " + n.get("id").getAsString() : "");
               if (n == null) {
                  bad.add(at + ": not an object");
               } else {
                  checkExtra(n, NODE_KEYS, at, bad);
                  if (v2 || n.has("playerSummary")) {
                     JsonElement ps = n.get("playerSummary");
                     boolean ok = isText(ps) && ps.getAsString().length() <= 160 && ps.getAsString().chars().noneMatch(ch -> ch < 32);
                     if (!ok) {
                        bad.add(at + ": playerSummary must be text of at most 160 characters");
                     }
                  }

                  String typeStr = isText(n.get("type")) ? n.get("type").getAsString() : "";
                  if (v2 && "modifier".equals(typeStr) || n.has("modifies") || n.has("compare")) {
                     if (!isId(n.get("modifies"))) {
                        bad.add(at + ": modifies must be the full move id");
                     }

                     JsonElement compEl = n.get("compare");
                     if (compEl != null && compEl.isJsonArray() && !compEl.getAsJsonArray().isEmpty()) {
                        JsonArray comps = compEl.getAsJsonArray();

                        for (int j = 0; j < comps.size(); j++) {
                           String cat = at + " compare[" + j + "]";
                           if (!comps.get(j).isJsonObject()) {
                              bad.add(cat + ": not an object");
                           } else {
                              JsonObject c = comps.get(j).getAsJsonObject();
                              checkExtra(c, COMPARE_KEYS, cat, bad);
                              if (!isText(c.get("label"))) {
                                 bad.add(cat + ": label missing");
                              }

                              if (!isNum(c.get("before")) || !isNum(c.get("after"))) {
                                 bad.add(cat + ": before and after must be numbers");
                              }

                              if (!isText(c.get("unit")) || !UNITS.contains(c.get("unit").getAsString())) {
                                 bad.add(cat + ": unit must be one of " + String.join(", ", UNITS));
                              }

                              if (!isText(c.get("better")) || !BETTER.contains(c.get("better").getAsString())) {
                                 bad.add(cat + ": better must be one of " + String.join(", ", BETTER));
                              }
                           }
                        }
                     } else {
                        bad.add(at + ": compare must be a non-empty list");
                     }
                  }

                  if (!isId(n.get("id"))) {
                     bad.add(at + ": id must be a lowercase id");
                  }

                  if (!isText(n.get("name")) || HYPHEN_OR_DASH.matcher(n.get("name").getAsString()).find()) {
                     bad.add(at + ": name missing or has a hyphen or dash");
                  }

                  if (!isId(n.get("branch"))) {
                     bad.add(at + ": branch must be a lowercase id");
                  }

                  if (!TYPES.contains(typeStr)) {
                     bad.add(at + ": type must be one of " + String.join(", ", TYPES));
                  }

                  if (!isInt(n.get("level")) || n.get("level").getAsInt() < 1 || n.get("level").getAsInt() > 10) {
                     bad.add(at + ": level must be a whole number 1..10");
                  }

                  if (!isText(n.get("milestone")) || !MILESTONES.contains(n.get("milestone").getAsString())) {
                     bad.add(at + ": milestone must be one of " + String.join(", ", MILESTONES));
                  }

                  if (!isIdList(n.get("requires"))) {
                     bad.add(at + ": requires must be a list of unique ids");
                  }

                  if (!isIdList(n.get("pages"))) {
                     bad.add(at + ": pages must be a list of unique ids");
                  }

                  JsonElement ex = n.get("exclusive");
                  if (ex == null || !ex.isJsonNull() && !isId(ex)) {
                     bad.add(at + ": exclusive must be null or a lowercase id");
                  }

                  if (!isText(n.get("summary"))) {
                     bad.add(at + ": summary missing");
                  }

                  JsonElement effEl = n.get("effects");
                  if (effEl != null && effEl.isJsonArray() && !effEl.getAsJsonArray().isEmpty()) {
                     JsonArray effs = effEl.getAsJsonArray();

                     for (int jx = 0; jx < effs.size(); jx++) {
                        String eat = at + " effects[" + jx + "]";
                        if (!effs.get(jx).isJsonObject()) {
                           bad.add(eat + ": not an object");
                        } else {
                           JsonObject e = effs.get(jx).getAsJsonObject();
                           checkExtra(e, EFFECT_KEYS, eat, bad);
                           JsonObject pObj = e.get("params") != null && e.get("params").isJsonObject() ? e.getAsJsonObject("params") : null;
                           if (v2 || e.has("paramDisplay")) {
                              JsonElement pdEl = e.get("paramDisplay");
                              if (pdEl != null && pdEl.isJsonObject()) {
                                 JsonObject pd = pdEl.getAsJsonObject();
                                 Set<String> pKeys = pObj == null ? Set.of() : pObj.keySet();

                                 for (String k : pKeys) {
                                    if (!pd.has(k)) {
                                       bad.add(eat + ": paramDisplay." + k + " missing");
                                    }
                                 }

                                 for (String kx : pd.keySet()) {
                                    if (!pKeys.contains(kx)) {
                                       bad.add(eat + ": paramDisplay." + kx + " has no param");
                                    } else {
                                       JsonObject dv = pd.get(kx).isJsonObject() ? pd.getAsJsonObject(kx) : null;
                                       if (dv != null
                                          && isText(dv.get("label"))
                                          && dv.get("visible") != null
                                          && dv.get("visible").isJsonPrimitive()
                                          && dv.get("visible").getAsJsonPrimitive().isBoolean()
                                          && isText(dv.get("unit"))
                                          && UNITS.contains(dv.get("unit").getAsString())) {
                                          checkExtra(dv, PARAM_DISPLAY_KEYS, eat + " paramDisplay." + kx, bad);
                                       } else {
                                          bad.add(eat + ": paramDisplay." + kx + " needs {label, visible, unit (" + String.join(", ", UNITS) + ")}");
                                       }
                                    }
                                 }
                              } else {
                                 bad.add(eat + ": paramDisplay must be an object");
                              }
                           }

                           if (!isId(e.get("hook"))) {
                              bad.add(eat + ": hook must be a lowercase id");
                           }

                           if (pObj != null && !pObj.isEmpty()) {
                              for (String kxx : pObj.keySet()) {
                                 if (!isIdStr(kxx) || !isNum(pObj.get(kxx))) {
                                    bad.add(eat + ": params." + kxx + " must be a number under a lowercase id");
                                 }
                              }
                           } else {
                              bad.add(eat + ": params must hold at least one number");
                           }

                           if (!isText(e.get("rule"))) {
                              bad.add(eat + ": rule missing");
                           }
                        }
                     }
                  } else {
                     bad.add(at + ": effects must be a non-empty list");
                  }

                  if (n.has("brief") || "active".equals(typeStr)) {
                     JsonObject brief = n.get("brief") != null && n.get("brief").isJsonObject() ? n.getAsJsonObject("brief") : null;
                     if (brief == null) {
                        bad.add(at + ": an active needs a brief");
                     } else {
                        checkExtra(brief, BRIEF_KEY_SET, at + " brief", bad);

                        for (String kxxx : BRIEF_KEYS) {
                           if (!isText(brief.get(kxxx))) {
                              bad.add(at + ": brief." + kxxx + " missing");
                           }
                        }
                     }
                  }
               }
            }
         }

         JsonArray rawBuilds = json.get("builds") != null && json.get("builds").isJsonArray() ? json.getAsJsonArray("builds") : null;
         if (rawBuilds == null) {
            bad.add("builds: must be a list");
         } else {
            if (rawBuilds.size() < 2 || rawBuilds.size() > 3) {
               bad.add("builds: two or three");
            }

            for (int ix = 0; ix < rawBuilds.size(); ix++) {
               JsonObject bx = rawBuilds.get(ix).isJsonObject() ? rawBuilds.get(ix).getAsJsonObject() : null;
               if (bx == null || !isText(bx.get("name"))) {
                  bad.add("builds[" + ix + "]: name missing");
               }

               if (bx == null || !isIdList(bx.get("order")) || bx.getAsJsonArray("order").size() != 10) {
                  bad.add("builds[" + ix + "]: order must be 10 unique node ids");
               }

               if (bx != null) {
                  checkExtra(bx, BUILD_KEYS, "builds[" + ix + "]", bad);
               }
            }
         }

         JsonArray rawRetired = null;
         if (json.has("retired")) {
            if (!json.get("retired").isJsonArray()) {
               bad.add("retired: must be a list");
            } else {
               rawRetired = json.getAsJsonArray("retired");

               for (int ix = 0; ix < rawRetired.size(); ix++) {
                  JsonObject r = rawRetired.get(ix).isJsonObject() ? rawRetired.get(ix).getAsJsonObject() : null;
                  if (r == null) {
                     bad.add("retired[" + ix + "]: not an object");
                  } else {
                     checkExtra(r, RETIRED_KEYS, "retired[" + ix + "]", bad);
                     if (!isId(r.get("id"))) {
                        bad.add("retired[" + ix + "]: id must be a lowercase id");
                     }

                     if (!isText(r.get("name"))) {
                        bad.add("retired[" + ix + "]: name missing");
                     }

                     if (r.has("replacedBy") && !r.get("replacedBy").isJsonNull() && !isId(r.get("replacedBy"))) {
                        bad.add("retired[" + ix + "]: replacedBy must be a lowercase id");
                     }
                  }
               }
            }
         }

         if (!bad.isEmpty()) {
            throw new SkillTreeRules.ValidationException("skill tree " + bookLabel + ":\n  " + String.join("\n  ", bad), bad);
         } else {
            List<SkillTreeDef.Branch> branches = new ArrayList<>(rawBranches.size());

            for (JsonElement elx : rawBranches) {
               JsonObject bxx = elx.getAsJsonObject();
               SkillTreeDef.Origin origin = null;
               if (bxx.has("origin")) {
                  JsonObject o = bxx.getAsJsonObject("origin");
                  origin = new SkillTreeDef.Origin(o.get("name").getAsString(), stringList(o.getAsJsonArray("pages")));
               }

               branches.add(
                  new SkillTreeDef.Branch(
                     bxx.get("id").getAsString(), bxx.get("name").getAsString(), origin, bxx.has("purpose") ? bxx.get("purpose").getAsString() : null
                  )
               );
            }

            List<SkillTreeDef.Node> nodes = new ArrayList<>(rawNodes.size());
            Map<String, Integer> index = new LinkedHashMap<>();

            for (int ixx = 0; ixx < rawNodes.size(); ixx++) {
               JsonObject n = rawNodes.get(ixx).getAsJsonObject();
               String id = n.get("id").getAsString();
               index.putIfAbsent(id, ixx);
               List<SkillTreeDef.Compare> compares = new ArrayList<>();
               if (n.has("compare")) {
                  for (JsonElement ce : n.getAsJsonArray("compare")) {
                     JsonObject cx = ce.getAsJsonObject();
                     compares.add(
                        new SkillTreeDef.Compare(
                           cx.get("label").getAsString(),
                           cx.get("before").getAsDouble(),
                           cx.get("after").getAsDouble(),
                           cx.get("unit").getAsString(),
                           cx.get("better").getAsString()
                        )
                     );
                  }
               }

               List<SkillTreeDef.Effect> effects = new ArrayList<>();

               for (JsonElement ee : n.getAsJsonArray("effects")) {
                  JsonObject exx = ee.getAsJsonObject();
                  Map<String, Double> params = new LinkedHashMap<>();

                  for (Entry<String, JsonElement> pe : exx.getAsJsonObject("params").entrySet()) {
                     params.put(pe.getKey(), pe.getValue().getAsDouble());
                  }

                  Map<String, SkillTreeDef.ParamDisplay> pdMap = null;
                  if (exx.has("paramDisplay")) {
                     pdMap = new LinkedHashMap<>();

                     for (Entry<String, JsonElement> pde : exx.getAsJsonObject("paramDisplay").entrySet()) {
                        JsonObject dv = pde.getValue().getAsJsonObject();
                        pdMap.put(
                           pde.getKey(),
                           new SkillTreeDef.ParamDisplay(dv.get("label").getAsString(), dv.get("visible").getAsBoolean(), dv.get("unit").getAsString())
                        );
                     }
                  }

                  effects.add(new SkillTreeDef.Effect(exx.get("hook").getAsString(), params, exx.get("rule").getAsString(), pdMap));
               }

               SkillTreeDef.Brief brief = null;
               if (n.has("brief")) {
                  JsonObject br = n.getAsJsonObject("brief");
                  brief = new SkillTreeDef.Brief(
                     br.get("purpose").getAsString(),
                     br.get("visual").getAsString(),
                     br.get("audio").getAsString(),
                     br.get("animation").getAsString(),
                     br.get("geometry").getAsString(),
                     br.get("timing").getAsString(),
                     br.get("telegraph").getAsString()
                  );
               }

               String summary = n.get("summary").getAsString();
               String playerSummary = n.has("playerSummary") ? n.get("playerSummary").getAsString() : summary;
               String exclusive = n.get("exclusive").isJsonNull() ? null : n.get("exclusive").getAsString();
               nodes.add(
                  new SkillTreeDef.Node(
                     id,
                     n.get("name").getAsString(),
                     n.get("branch").getAsString(),
                     n.get("type").getAsString(),
                     n.get("level").getAsInt(),
                     n.get("milestone").getAsString(),
                     stringList(n.getAsJsonArray("requires")),
                     stringList(n.getAsJsonArray("pages")),
                     exclusive,
                     summary,
                     playerSummary,
                     n.has("modifies") ? n.get("modifies").getAsString() : null,
                     compares,
                     effects,
                     brief
                  )
               );
            }

            List<SkillTreeDef.Preset> builds = new ArrayList<>(rawBuilds.size());

            for (JsonElement elx : rawBuilds) {
               JsonObject bxx = elx.getAsJsonObject();
               builds.add(new SkillTreeDef.Preset(bxx.get("name").getAsString(), stringList(bxx.getAsJsonArray("order"))));
            }

            List<SkillTreeDef.Retired> retired = new ArrayList<>();
            if (rawRetired != null) {
               for (JsonElement elx : rawRetired) {
                  JsonObject r = elx.getAsJsonObject();
                  String replacedBy = r.has("replacedBy") && !r.get("replacedBy").isJsonNull() ? r.get("replacedBy").getAsString() : null;
                  retired.add(new SkillTreeDef.Retired(r.get("id").getAsString(), r.get("name").getAsString(), replacedBy));
               }
            }

            return new SkillTreeDef.Tree(version, json.get("book").getAsString(), json.get("role").getAsString(), branches, nodes, builds, index, retired);
         }
      } else {
         bad.add("not an object");
         throw new SkillTreeRules.ValidationException("skill tree ?:\n  " + String.join("\n  ", bad), bad);
      }
   }

   public static List<SkillTreeRules.PageStep> pageSchedule(String book, @Nullable JsonObject story) {
      if (story == null) {
         return List.of();
      } else {
         Map<String, JsonObject> points = new HashMap<>();
         if (story.has("points") && story.get("points").isJsonArray()) {
            for (JsonElement pe : story.getAsJsonArray("points")) {
               JsonObject p = pe.getAsJsonObject();
               points.put(p.get("id").getAsString(), p);
            }
         }

         JsonObject moves = story.has("moves") && story.get("moves").isJsonObject() ? story.getAsJsonObject("moves") : new JsonObject();
         JsonObject foundBook = null;
         if (story.has("books") && story.get("books").isJsonArray()) {
            for (JsonElement be : story.getAsJsonArray("books")) {
               JsonObject b = be.getAsJsonObject();
               if (book.equals(b.get("id").getAsString())) {
                  foundBook = b;
                  break;
               }
            }
         }

         if (foundBook != null && foundBook.has("path")) {
            List<SkillTreeRules.PageStep> out = new ArrayList<>();

            for (JsonElement se : foundBook.getAsJsonArray("path")) {
               JsonObject step = se.getAsJsonObject();
               String move = step.get("move").getAsString();
               JsonObject point = step.has("point") ? points.get(step.get("point").getAsString()) : null;
               String milestone = step.has("milestone")
                  ? step.get("milestone").getAsString()
                  : (point != null && point.has("milestone") ? point.get("milestone").getAsString() : null);
               double level = step.has("level") && isNum(step.get("level"))
                  ? step.get("level").getAsDouble()
                  : (point != null && point.has("level") && isNum(point.get("level")) ? point.get("level").getAsDouble() : Double.NaN);
               boolean toBuild = moves.has(move) && moves.getAsJsonObject(move).has("toBuild") && moves.getAsJsonObject(move).get("toBuild").getAsBoolean();
               if (milestone != null && MILESTONES.contains(milestone) && !toBuild) {
                  out.add(new SkillTreeRules.PageStep(move, level, milestone));
               }
            }

            return List.copyOf(out);
         } else {
            return List.of();
         }
      }
   }

   public static List<String> ownedPages(String book, String milestone, @Nullable JsonObject story) {
      List<String> out = new ArrayList<>();

      for (SkillTreeRules.PageStep step : pageSchedule(book, story)) {
         if (reached(step.milestone(), milestone)) {
            out.add(step.move());
         }
      }

      return List.copyOf(out);
   }

   public static String fixtureMilestone(double level) {
      String best = MILESTONES.getFirst();

      for (String m : MILESTONES) {
         if (HAGE_FIXTURE.get(m).intValue() <= level) {
            best = m;
         }
      }

      return best;
   }

   public static SkillTreeRules.BuildContext fixtureContext(SkillTreeDef.Tree tree, JsonObject story, double level) {
      String milestone = fixtureMilestone(level);
      List<String> pages = new ArrayList<>();

      for (SkillTreeRules.PageStep step : pageSchedule(tree.book(), story)) {
         if (reached(step.milestone(), milestone) && level >= step.level()) {
            pages.add(step.move());
         }
      }

      return SkillTreeRules.BuildContext.ofMilestone(level, milestone, pages, 0);
   }

   public static SkillTreeRules.BuildState emptyBuild(SkillTreeRules.BuildContext ctx) {
      return new SkillTreeRules.BuildState(ctx.level(), ctx.milestones(), ctx.pages(), ctx.banked(), List.of());
   }

   public static int pointsAt(double level, int banked) {
      int base = Math.max(0, Math.min((int)Math.floor(level), 10));
      return base + Math.max(0, banked);
   }

   public static int pointsAt(SkillTreeRules.BuildState build) {
      return pointsAt(build.level(), build.banked());
   }

   public static int pointsLeft(SkillTreeRules.BuildState build) {
      return pointsAt(build) - build.selected().size();
   }

   private static List<String> inOrder(SkillTreeDef.Tree tree, Collection<String> ids) {
      Set<String> set = (Set<String>)(ids instanceof Set<String> s ? s : new HashSet<>(ids));
      List<String> out = new ArrayList<>(Math.min(set.size(), tree.nodes().size()));

      for (SkillTreeDef.Node n : tree.nodes()) {
         if (set.contains(n.id())) {
            out.add(n.id());
         }
      }

      return List.copyOf(out);
   }

   public static SkillTreeRules.CheckResult canAllocate(SkillTreeDef.Tree tree, SkillTreeRules.BuildState build, String id) {
      SkillTreeDef.Node n = tree.node(id);
      List<String> reasons = new ArrayList<>();
      if (n == null) {
         reasons.add("unknown: no node " + id);
      } else if (build.selected().contains(id)) {
         reasons.add("taken: " + n.name() + " is already selected");
      } else {
         if (build.level() < n.level()) {
            reasons.add("level: opens at level " + n.level());
         }

         if (!build.milestones().contains(n.milestone())) {
            reasons.add("milestone: needs " + n.milestone());
         }

         List<String> missingPages = new ArrayList<>();

         for (String p : n.pages()) {
            if (!build.pages().contains(p)) {
               missingPages.add(p);
            }
         }

         if (!missingPages.isEmpty()) {
            reasons.add("pages: needs " + String.join(", ", missingPages));
         }

         List<String> missingParents = new ArrayList<>();

         for (String r : n.requires()) {
            if (!build.selected().contains(r)) {
               SkillTreeDef.Node rn = tree.node(r);
               missingParents.add(rn != null ? rn.name() : r);
            }
         }

         if (!missingParents.isEmpty()) {
            reasons.add("prereq: needs " + String.join(", ", missingParents));
         }

         if (n.exclusive() != null) {
            for (String s : build.selected()) {
               SkillTreeDef.Node sn = tree.node(s);
               if (sn != null && n.exclusive().equals(sn.exclusive())) {
                  reasons.add("exclusive: " + sn.name() + " is taken");
                  break;
               }
            }
         }

         if (pointsLeft(build) < 1) {
            reasons.add("points: none left");
         }
      }

      return SkillTreeRules.CheckResult.fail(reasons);
   }

   public static String milestoneLabel(String milestone) {
      if (milestone != null && !milestone.isEmpty()) {
         return switch (milestone) {
            case "grimoire" -> "Grimoire Ceremony";
            case "church_hearth" -> "Church Hearth";
            case "first_lesson" -> "First Lesson";
            case "oath" -> "Oath";
            case "july" -> "July";
            default -> humanizeId(milestone, "");
         };
      } else {
         return "none";
      }
   }

   public static String plainAllocationFailure(SkillTreeDef.Tree tree, SkillTreeRules.BuildState build, String id) {
      SkillTreeDef.Node n = tree.node(id);
      if (n == null) {
         return "no skill named \"" + id + "\" exists in " + tree.book();
      } else if (build.selected().contains(id)) {
         return n.name() + " is already learned";
      } else {
         List<String> parts = new ArrayList<>();
         if (build.level() < n.level()) {
            parts.add("needs level " + n.level() + " (currently level " + (int)Math.floor(build.level()) + ")");
         }

         if (!build.milestones().contains(n.milestone())) {
            String reached = highestMilestone(build.milestones());
            parts.add("needs story milestone " + milestoneLabel(n.milestone()) + " (reached: " + (reached.isEmpty() ? "none" : milestoneLabel(reached)) + ")");
         }

         List<String> missingPages = new ArrayList<>();

         for (String p : n.pages()) {
            if (!build.pages().contains(p)) {
               missingPages.add(humanizeId(p, tree.book()));
            }
         }

         if (!missingPages.isEmpty()) {
            parts.add("needs unlocked page" + (missingPages.size() > 1 ? "s " : " ") + String.join(", ", missingPages));
         }

         List<String> missingParents = new ArrayList<>();

         for (String r : n.requires()) {
            if (!build.selected().contains(r)) {
               SkillTreeDef.Node rn = tree.node(r);
               missingParents.add(rn != null ? rn.name() : humanizeId(r, ""));
            }
         }

         if (!missingParents.isEmpty()) {
            parts.add("learn " + String.join(", ", missingParents) + " first");
         }

         if (n.exclusive() != null) {
            for (String s : build.selected()) {
               SkillTreeDef.Node sn = tree.node(s);
               if (sn != null && n.exclusive().equals(sn.exclusive())) {
                  parts.add("cannot be combined with " + sn.name() + " (already learned)");
                  break;
               }
            }
         }

         if (pointsLeft(build) < 1) {
            int total = pointsAt(build.level(), build.banked());
            parts.add("no skill points left (" + build.selected().size() + "/" + total + " spent, " + build.banked() + " banked)");
         }

         return String.join("; ", parts);
      }
   }

   private static String humanizeId(String id, String bookPrefix) {
      String trimmed = id;
      if (!bookPrefix.isEmpty() && id.startsWith(bookPrefix + "_")) {
         trimmed = id.substring(bookPrefix.length() + 1);
      }

      String[] words = trimmed.split("_");
      StringBuilder out = new StringBuilder();

      for (String w : words) {
         if (!w.isEmpty()) {
            if (!out.isEmpty()) {
               out.append(' ');
            }

            out.append(Character.toUpperCase(w.charAt(0)));
            if (w.length() > 1) {
               out.append(w.substring(1));
            }
         }
      }

      return out.isEmpty() ? id : out.toString();
   }

   public static SkillTreeRules.CheckResult canRefund(SkillTreeDef.Tree tree, SkillTreeRules.BuildState build, String id) {
      if (!build.selected().contains(id)) {
         return SkillTreeRules.CheckResult.fail("none: " + id + " is not selected");
      } else {
         List<String> stranded = new ArrayList<>();

         for (SkillTreeDef.Node n : tree.nodes()) {
            if (build.selected().contains(n.id()) && n.requires().contains(id)) {
               stranded.add(n.name());
            }
         }

         return !stranded.isEmpty() ? SkillTreeRules.CheckResult.fail("strands: " + String.join(", ", stranded) + " need it") : SkillTreeRules.CheckResult.OK;
      }
   }

   public static SkillTreeRules.BuildState allocate(SkillTreeDef.Tree tree, SkillTreeRules.BuildState build, String id) {
      SkillTreeRules.CheckResult check = canAllocate(tree, build, id);
      if (!check.ok()) {
         throw new IllegalArgumentException(check.reason());
      } else {
         List<String> next = new ArrayList<>(build.selected().size() + 1);
         next.addAll(build.selected());
         next.add(id);
         return new SkillTreeRules.BuildState(build.level(), build.milestones(), build.pages(), build.banked(), inOrder(tree, next));
      }
   }

   public static SkillTreeRules.BuildState refund(SkillTreeDef.Tree tree, SkillTreeRules.BuildState build, String id) {
      SkillTreeRules.CheckResult check = canRefund(tree, build, id);
      if (!check.ok()) {
         throw new IllegalArgumentException(check.reason());
      } else {
         List<String> next = build.selected().stream().filter(s -> !s.equals(id)).toList();
         return new SkillTreeRules.BuildState(build.level(), build.milestones(), build.pages(), build.banked(), next);
      }
   }

   public static SkillTreeRules.BuildState respec(SkillTreeRules.BuildState build) {
      return new SkillTreeRules.BuildState(build.level(), build.milestones(), build.pages(), build.banked(), List.of());
   }

   public static SkillTreeRules.BuildState rebuild(SkillTreeDef.Tree tree, SkillTreeRules.BuildState build, SkillTreeRules.BuildContext ctx) {
      return sanitize(tree, build.selected(), ctx);
   }

   public static SkillTreeRules.BuildState sanitize(SkillTreeDef.Tree tree, Collection<String> candidateNodes, SkillTreeRules.BuildContext ctx) {
      SkillTreeRules.BuildState out = emptyBuild(ctx);
      List<String> want = inOrder(tree, (Collection<String>)(candidateNodes == null ? List.of() : candidateNodes));
      boolean grew = true;

      while (grew) {
         grew = false;

         for (String id : want) {
            if (!out.selected().contains(id) && canAllocate(tree, out, id).ok()) {
               out = allocate(tree, out, id);
               grew = true;
            }
         }
      }

      return out;
   }

   public static boolean isValidSet(SkillTreeDef.Tree tree, Collection<String> requested, SkillTreeRules.BuildContext ctx) {
      if (requested == null) {
         return false;
      } else {
         Set<String> unique = new HashSet<>();

         for (String id : requested) {
            if (id == null || tree.node(id) == null || !unique.add(id)) {
               return false;
            }
         }

         if (unique.size() > pointsAt(ctx.level(), ctx.banked())) {
            return false;
         } else {
            SkillTreeRules.BuildState rebuilt = sanitize(tree, unique, ctx);
            return rebuilt.selected().size() == unique.size();
         }
      }
   }

   public static SkillTreeRules.BuildState loadBuild(SkillTreeDef.Tree tree, SkillTreeRules.BuildState ctxBuild, String presetName) {
      SkillTreeDef.Preset preset = tree.build(presetName);
      if (preset == null) {
         throw new IllegalArgumentException("skill tree " + tree.book() + ": no build " + presetName);
      } else {
         SkillTreeRules.BuildState out = respec(ctxBuild);

         for (String id : preset.order()) {
            if (!canAllocate(tree, out, id).ok()) {
               break;
            }

            out = allocate(tree, out, id);
         }

         return out;
      }
   }

   public static SkillBuild resolve(@Nullable SkillTreeDef.Tree tree, @Nullable SkillTreeRules.BuildState build) {
      if (tree != null && build != null && !build.selected().isEmpty()) {
         Set<String> active = new LinkedHashSet<>();

         for (SkillTreeDef.Node n : tree.nodes()) {
            if (build.selected().contains(n.id()) && build.pages().containsAll(n.pages())) {
               active.add(n.id());
            }
         }

         return active.isEmpty() ? new SkillBuild(tree.book(), Set.of()) : new SkillBuild(tree.book(), active);
      } else {
         return SkillBuild.EMPTY;
      }
   }

   public static List<SkillTreeRules.ActiveEffect> activeEffects(@Nullable SkillTreeDef.Tree tree, Set<String> activeNodes, String hook) {
      if (tree != null && !activeNodes.isEmpty() && hook != null && !hook.isEmpty()) {
         List<SkillTreeRules.ActiveEffect> out = new ArrayList<>();

         for (SkillTreeDef.Node n : tree.nodes()) {
            if (activeNodes.contains(n.id())) {
               for (SkillTreeDef.Effect e : n.effects()) {
                  if (hook.equals(e.hook())) {
                     out.add(new SkillTreeRules.ActiveEffect(n, e.hook(), e.params()));
                  }
               }
            }
         }

         return List.copyOf(out);
      } else {
         return List.of();
      }
   }

   public static double rollOf(long tick, String nodeId) {
      int h = -2128831035;
      String s = tick + "|" + nodeId;

      for (int i = 0; i < s.length(); i++) {
         h ^= s.charAt(i);
         h *= 16777619;
      }

      return Integer.toUnsignedLong(h) / 4.2949673E9F;
   }

   public static boolean chance(long tick, String nodeId, double p) {
      return p >= 1.0 || p > 0.0 && rollOf(tick, nodeId) < p;
   }

   public static SkillTreeRules.TreeValidation treeProblems(JsonElement raw, @Nullable JsonObject story) {
      SkillTreeDef.Tree tree;
      try {
         tree = normalizeTree(raw);
      } catch (SkillTreeRules.ValidationException var10) {
         return new SkillTreeRules.TreeValidation(var10.problems(), List.of());
      }

      List<String> problems = new ArrayList<>();
      Set<String> ids = new HashSet<>();
      List<String> branchIds = tree.branches().stream().map(SkillTreeDef.Branch::id).toList();
      if (new HashSet<>(branchIds).size() != branchIds.size()) {
         problems.add("branches: duplicate id");
      }

      for (SkillTreeDef.Node n : tree.nodes()) {
         if (!ids.add(n.id())) {
            problems.add(n.id() + ": duplicate id");
         }

         if (!branchIds.contains(n.branch())) {
            problems.add(n.id() + ": unknown branch " + n.branch());
         }

         for (String r : n.requires()) {
            if (!tree.index().containsKey(r)) {
               problems.add(n.id() + ": requires unknown node " + r);
            }
         }
      }

      for (String b : branchIds) {
         if (tree.nodes().stream().noneMatch(n -> n.branch().equals(b))) {
            problems.add("branch " + b + " has no nodes");
         }
      }

      Map<String, Integer> groups = new LinkedHashMap<>();

      for (SkillTreeDef.Node n : tree.nodes()) {
         if (n.exclusive() != null) {
            groups.merge(n.exclusive(), 1, Integer::sum);
         }
      }

      for (Entry<String, Integer> g : groups.entrySet()) {
         if (g.getValue() < 2) {
            problems.add("exclusive group " + g.getKey() + " has one member");
         }
      }

      List<String> cycle = findCycle(tree);
      if (cycle != null) {
         problems.add("prerequisite cycle: " + String.join(" -> ", cycle));
      }

      if (story != null && problems.isEmpty()) {
         problems.addAll(pacingProblems(tree, story));
      }

      return new SkillTreeRules.TreeValidation(problems, List.of());
   }

   @Nullable
   private static List<String> findCycle(SkillTreeDef.Tree tree) {
      Map<String, Integer> state = new HashMap<>();
      List<String> path = new ArrayList<>();

      for (SkillTreeDef.Node n : tree.nodes()) {
         List<String> cycle = visitCycle(tree, n.id(), state, path);
         if (cycle != null) {
            return cycle;
         }
      }

      return null;
   }

   @Nullable
   private static List<String> visitCycle(SkillTreeDef.Tree tree, String id, Map<String, Integer> state, List<String> path) {
      Integer st = state.get(id);
      if (st != null && st == 2) {
         return null;
      } else if (st != null && st == 1) {
         int from = path.indexOf(id);
         List<String> cycle = new ArrayList<>(path.subList(from, path.size()));
         cycle.add(id);
         return cycle;
      } else {
         state.put(id, 1);
         path.add(id);
         SkillTreeDef.Node node = tree.node(id);
         if (node != null) {
            for (String req : node.requires()) {
               List<String> cycle = visitCycle(tree, req, state, path);
               if (cycle != null) {
                  return cycle;
               }
            }
         }

         path.removeLast();
         state.put(id, 2);
         return null;
      }
   }

   public static Map<String, Double> firstLevels(SkillTreeDef.Tree tree, JsonObject story) {
      Map<String, Double> pageLevels = new HashMap<>();

      for (SkillTreeRules.PageStep step : pageSchedule(tree.book(), story)) {
         double lv = Double.isFinite(step.level()) ? Math.max(step.level(), (double)HAGE_FIXTURE.get(step.milestone()).intValue()) : Double.POSITIVE_INFINITY;
         pageLevels.put(step.move(), lv);
      }

      Map<String, Double> out = new LinkedHashMap<>();

      for (SkillTreeDef.Node n : tree.nodes()) {
         computeFirstLevel(tree, n, pageLevels, out);
      }

      return Collections.unmodifiableMap(out);
   }

   private static double computeFirstLevel(SkillTreeDef.Tree tree, SkillTreeDef.Node n, Map<String, Double> pageLevels, Map<String, Double> memo) {
      Double cached = memo.get(n.id());
      if (cached != null) {
         return cached;
      } else {
         double best = Math.max(n.level(), HAGE_FIXTURE.get(n.milestone()));

         for (String p : n.pages()) {
            best = Math.max(best, pageLevels.getOrDefault(p, Double.POSITIVE_INFINITY));
         }

         for (String r : n.requires()) {
            SkillTreeDef.Node parent = tree.node(r);
            if (parent != null) {
               best = Math.max(best, computeFirstLevel(tree, parent, pageLevels, memo));
            }
         }

         memo.put(n.id(), best);
         return best;
      }
   }

   private static List<String> pacingProblems(SkillTreeDef.Tree tree, JsonObject story) {
      List<String> p = new ArrayList<>();
      Map<String, Double> first = firstLevels(tree, story);

      for (SkillTreeDef.Node n : tree.nodes()) {
         if (Double.isInfinite(first.get(n.id()))) {
            p.add(n.id() + ": a page never opens in Hage (" + String.join(", ", n.pages()) + ")");
         }
      }

      long by10 = tree.nodes().stream().filter(nx -> first.get(nx.id()) <= 10.0).count();
      if (by10 < 15L) {
         p.add("pacing: " + by10 + " nodes purchasable by level 10, need 15");
      }

      for (int l = 1; l <= 10; l++) {
         double target = l;
         if (tree.nodes().stream().noneMatch(nx -> first.get(nx.id()) == target)) {
            p.add("pacing: no fresh option at level " + l);
         }
      }

      for (SkillTreeDef.Preset b : tree.builds()) {
         SkillTreeRules.BuildState build = emptyBuild(fixtureContext(tree, story, 1.0));

         for (int lx = 1; lx <= b.order().size(); lx++) {
            SkillTreeRules.BuildContext ctx = fixtureContext(tree, story, lx);
            build = new SkillTreeRules.BuildState(ctx.level(), ctx.milestones(), ctx.pages(), build.banked(), build.selected());
            String nextId = b.order().get(lx - 1);
            SkillTreeRules.CheckResult check = canAllocate(tree, build, nextId);
            if (!check.ok()) {
               p.add("build " + b.name() + ", level " + lx + ": " + nextId + " is not legal (" + check.reason() + ")");
               break;
            }

            build = allocate(tree, build, nextId);
         }
      }

      return p;
   }

   public record ActiveEffect(SkillTreeDef.Node node, String hook, Map<String, Double> params) {
   }

   public record BuildContext(double level, Set<String> milestones, Set<String> pages, int banked) {
      public BuildContext(double level, Set<String> milestones, Set<String> pages, int banked) {
         milestones = milestones != null && !milestones.isEmpty() ? Set.copyOf(milestones) : Set.of();
         pages = pages != null && !pages.isEmpty() ? Set.copyOf(pages) : Set.of();
         banked = Math.max(0, banked);
         this.level = level;
         this.milestones = milestones;
         this.pages = pages;
         this.banked = banked;
      }

      public static SkillTreeRules.BuildContext ofMilestone(double level, String milestone, Collection<String> pages, int banked) {
         return new SkillTreeRules.BuildContext(level, SkillTreeRules.cumulativeMilestones(milestone), pages == null ? Set.of() : Set.copyOf(pages), banked);
      }

      public boolean hasMilestone(String milestone) {
         return this.milestones.contains(milestone);
      }
   }

   public record BuildState(double level, Set<String> milestones, Set<String> pages, int banked, List<String> selected) {
      public BuildState(double level, Set<String> milestones, Set<String> pages, int banked, List<String> selected) {
         milestones = milestones != null && !milestones.isEmpty() ? Set.copyOf(milestones) : Set.of();
         pages = pages != null && !pages.isEmpty() ? Set.copyOf(pages) : Set.of();
         banked = Math.max(0, banked);
         selected = selected != null && !selected.isEmpty() ? List.copyOf(selected) : List.of();
         this.level = level;
         this.milestones = milestones;
         this.pages = pages;
         this.banked = banked;
         this.selected = selected;
      }

      public SkillTreeRules.BuildContext context() {
         return new SkillTreeRules.BuildContext(this.level, this.milestones, this.pages, this.banked);
      }
   }

   public record CheckResult(boolean ok, @Nullable String reason, List<String> reasons) {
      public static final SkillTreeRules.CheckResult OK = new SkillTreeRules.CheckResult(true, null, List.of());

      public CheckResult(boolean ok, @Nullable String reason, List<String> reasons) {
         reasons = List.copyOf(reasons);
         this.ok = ok;
         this.reason = reason;
         this.reasons = reasons;
      }

      public static SkillTreeRules.CheckResult fail(List<String> reasons) {
         return reasons.isEmpty() ? OK : new SkillTreeRules.CheckResult(false, String.join("; ", reasons), reasons);
      }

      public static SkillTreeRules.CheckResult fail(String reason) {
         return new SkillTreeRules.CheckResult(false, reason, List.of(reason));
      }
   }

   public record PageStep(String move, double level, String milestone) {
   }

   public record TreeValidation(List<String> problems, List<String> notes) {
      public TreeValidation(List<String> problems, List<String> notes) {
         problems = List.copyOf(problems);
         notes = List.copyOf(notes);
         this.problems = problems;
         this.notes = notes;
      }
   }

   public static final class ValidationException extends IllegalArgumentException {
      private final List<String> problems;

      public ValidationException(String message, List<String> problems) {
         super(message);
         this.problems = List.copyOf(problems);
      }

      public List<String> problems() {
         return this.problems;
      }
   }
}
