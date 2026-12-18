package com.blockclover.quest.site;

import com.blockclover.quest.QuestRules;
import com.blockclover.quest.people.NpcExitRules;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class DynamicEncounterRules {
   public static final String RESOURCE = "data/blockclover/quests/dynamic_encounters.json";
   public static final int SCHEMA = 2;
   public static final String ANCHOR = "$anchor";
   public static final String POINT = "@";
   public static final double POINT_RADIUS = 2.0;
   public static final String SITE_SOURCE = "hage_sites.json#";
   public static final String HAGE_SITES_RESOURCE = "data/blockclover/quests/hage_sites.json";
   public static final int OFFER_STEP = -1;
   public static final String COMMON = "blockclover.dynamic.common.";
   public static final String COMMON_DECLINE_KEY = "blockclover.dynamic.common.decline";
   public static final String COMMON_CONTINUE_KEY = "blockclover.dynamic.common.continue";
   public static final String COMMON_FAREWELL_KEY = "blockclover.dynamic.common.farewell";
   public static final String COMMON_OFFER_KEY = "blockclover.dynamic.common.offer";
   public static final String COMMON_LOST_TRAIL_KEY = "blockclover.dynamic.common.lost_trail";
   public static final String COMMON_STILL_OPEN_KEY = "blockclover.dynamic.common.still_open";
   public static final String COMMON_NOT_YET_KEY = "blockclover.dynamic.common.not_yet";
   public static final String COMMON_WAITING_KEY = "blockclover.dynamic.common.waiting";
   public static final List<String> WORK_TYPES = List.of("collect", "interact", "defeat");
   public static final int[][] ENEMY_RING = new int[][]{{0, 0}, {3, 1}, {-3, 1}, {1, -3}, {-1, 3}};
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   @Nullable
   private static volatile DynamicEncounterRules.Roster cached;

   private DynamicEncounterRules() {
   }

   public static DynamicEncounterRules.Roster roster() {
      DynamicEncounterRules.Roster r = cached;
      if (r != null) {
         return r;
      } else {
         r = loadFromClasspath();
         cached = r;
         return r;
      }
   }

   public static double rand01(int seed, int n) {
      return Integer.toUnsignedLong(QuestRules.hash32(seed, n)) / 4.2949673E9F;
   }

   public static String startedFlag(String encounterId) {
      return "hage.dynamic." + encounterId + ".started";
   }

   public static String doneFlag(String encounterId) {
      return "hage.dynamic." + encounterId + ".done";
   }

   public static boolean isDayHour(int hour) {
      int h = Math.floorMod(hour, 24);
      return h >= 6 && h < 20;
   }

   public static boolean matchesTime(@Nullable String window, int hour) {
      if (window != null && !window.isEmpty() && !"any".equals(window)) {
         return "day".equals(window) ? isDayHour(hour) : !isDayHour(hour);
      } else {
         return true;
      }
   }

   public static List<String> zonesAt(DynamicEncounterRules.Roster data, double x, double z) {
      List<String> out = new ArrayList<>();

      for (DynamicEncounterRules.Zone zone : data.zones()) {
         if (x >= zone.minX() && x <= zone.maxX() && z >= zone.minZ() && z <= zone.maxZ()) {
            out.add(zone.id());
         }
      }

      return out;
   }

   public static boolean inSafeZone(DynamicEncounterRules.Roster data, double x, double z, String kind) {
      for (DynamicEncounterRules.SafeZone sz : data.safeZones()) {
         double dx = x - sz.x();
         double dz = z - sz.z();
         if (dx * dx + dz * dz <= sz.radius() * sz.radius() && sz.blocks().contains(kind)) {
            return true;
         }
      }

      return false;
   }

   public static long effectiveGlobalCooldown(DynamicEncounterRules.Roster data, DynamicEncounterRules.Mode mode) {
      if (mode == DynamicEncounterRules.Mode.OFF) {
         return 0L;
      } else {
         double scale = mode == DynamicEncounterRules.Mode.QUIET ? (data.config().quietCooldownScale() != 0.0 ? data.config().quietCooldownScale() : 1.6) : 1.0;
         return Math.round(data.config().globalCooldownTicks() * scale);
      }
   }

   @Nullable
   public static DynamicEncounterRules.Encounter findEncounter(DynamicEncounterRules.Roster data, String id) {
      for (DynamicEncounterRules.Encounter e : data.encounters()) {
         if (e.id().equals(id)) {
            return e;
         }
      }

      return null;
   }

   @Nullable
   public static DynamicEncounterRules.Site findSite(DynamicEncounterRules.Roster data, String id) {
      for (DynamicEncounterRules.Site s : data.sites()) {
         if (s.id().equals(id)) {
            return s;
         }
      }

      return null;
   }

   @Nullable
   public static DynamicEncounterRules.Site resolveSite(DynamicEncounterRules.Roster data, @Nullable String ref, String anchorId) {
      if ("$anchor".equals(ref)) {
         return findSite(data, anchorId);
      } else {
         return ref != null && ref.startsWith("$anchor@")
            ? findSite(data, anchorId + ref.substring("$anchor".length()))
            : findSite(data, ref == null ? "" : ref);
      }
   }

   public static List<DynamicEncounterRules.Site> sitePoints(DynamicEncounterRules.Roster data, String siteId, String prefix) {
      String head = siteId + "@" + prefix;
      List<DynamicEncounterRules.Site> out = new ArrayList<>();

      for (DynamicEncounterRules.Site s : data.sites()) {
         if (s.id().startsWith(head)) {
            out.add(s);
         }
      }

      return out;
   }

   public static double[] enemyPos(DynamicEncounterRules.Roster data, DynamicEncounterRules.Encounter enc, String anchorId, int i) {
      DynamicEncounterRules.Site site = resolveSite(data, enc.enemy().site(), anchorId);
      List<DynamicEncounterRules.Site> pts = enc.enemy().points() != null ? sitePoints(data, site.id(), enc.enemy().points()) : List.of();
      DynamicEncounterRules.Site p = pts.isEmpty() ? site : pts.get(i % pts.size());
      int[] o = ENEMY_RING[(pts.isEmpty() ? i : i / pts.size()) % ENEMY_RING.length];
      return new double[]{p.x() + o[0], p.y(), p.z() + o[1]};
   }

   private static double dist2d(double ax, double az, double bx, double bz) {
      double dx = ax - bx;
      double dz = az - bz;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static boolean on(Map<String, Boolean> flags, String key) {
      return Boolean.TRUE.equals(flags.get(key));
   }

   public static DynamicEncounterRules.EvalResult evaluateEligibility(DynamicEncounterRules.Roster data, DynamicEncounterRules.EvalContext ctx) {
      DynamicEncounterRules.Mode mode = ctx.mode() == null ? DynamicEncounterRules.Mode.NORMAL : ctx.mode();
      if (mode == DynamicEncounterRules.Mode.OFF) {
         return new DynamicEncounterRules.EvalResult("mode_off", List.of());
      } else if (ctx.suppressed()) {
         return new DynamicEncounterRules.EvalResult("suppressed", List.of());
      } else if (ctx.hasOpenEncounter()) {
         return new DynamicEncounterRules.EvalResult("open_encounter", List.of());
      } else if (ctx.nowTick() < ctx.graceUntilTick()) {
         return new DynamicEncounterRules.EvalResult("grace_period", List.of());
      } else {
         long globalCd = effectiveGlobalCooldown(data, mode);
         if (ctx.lastEncounterTick() >= 0L && ctx.nowTick() - ctx.lastEncounterTick() < globalCd) {
            return new DynamicEncounterRules.EvalResult("global_cooldown", List.of());
         } else {
            List<String> activeZones = zonesAt(data, ctx.x(), ctx.z());
            if (activeZones.isEmpty()) {
               return new DynamicEncounterRules.EvalResult("outside_zones", List.of());
            } else {
               Map<String, Boolean> flags = ctx.flags() == null ? Map.of() : ctx.flags();
               List<DynamicEncounterRules.Encounter> candidates = new ArrayList<>();

               for (DynamicEncounterRules.Encounter enc : data.encounters()) {
                  if (!on(flags, startedFlag(enc.id()))
                     && !enc.zones().stream().noneMatch(activeZones::contains)
                     && !inSafeZone(data, ctx.x(), ctx.z(), enc.kind())) {
                     if (enc.afterQuest() != null && !enc.afterQuest().isEmpty()) {
                        String qFlag = enc.afterQuest().replace('/', '.') + ".done";
                        if (!on(flags, qFlag)) {
                           continue;
                        }
                     }

                     if (ctx.level() >= enc.minLevel() && ctx.level() <= enc.maxLevel() && matchesTime(enc.timeWindow(), ctx.hour())) {
                        candidates.add(enc);
                     }
                  }
               }

               return new DynamicEncounterRules.EvalResult(candidates.isEmpty() ? "no_eligible_encounter" : null, List.copyOf(candidates));
            }
         }
      }
   }

   @Nullable
   public static DynamicEncounterRules.Site pickAnchor(
      DynamicEncounterRules.Roster data, DynamicEncounterRules.Encounter enc, double x, double z, double yawDeg
   ) {
      DynamicEncounterRules.Config cfg = data.config();
      List<String> zones = zonesAt(data, x, z);
      double rad = yawDeg * Math.PI / 180.0;
      double hx = -Math.sin(rad);
      double hz = Math.cos(rad);
      DynamicEncounterRules.Site best = null;
      double bestDist = 0.0;

      for (String id : enc.anchors()) {
         DynamicEncounterRules.Site site = findSite(data, id);
         if (site != null && zones.contains(site.zone()) && !inSafeZone(data, site.x(), site.z(), enc.kind())) {
            double d = dist2d(site.x(), site.z(), x, z);
            if (!(d < cfg.anchorMinDist()) && !(d > cfg.anchorMaxDist())) {
               double cos = ((site.x() - x) * hx + (site.z() - z) * hz) / d;
               if (!(cos < cfg.aheadMinCos()) && (best == null || d < bestDist)) {
                  best = site;
                  bestDist = d;
               }
            }
         }
      }

      return best;
   }

   @Nullable
   public static DynamicEncounterRules.Candidate pickWeighted(List<DynamicEncounterRules.Candidate> pool, int seed, int rollIndex) {
      if (pool.isEmpty()) {
         return null;
      } else {
         int totalWeight = 0;

         for (DynamicEncounterRules.Candidate p : pool) {
            totalWeight += Math.max(1, p.encounter().weight());
         }

         double target = rand01(seed, rollIndex * 2 + 1) * totalWeight;
         double acc = 0.0;

         for (DynamicEncounterRules.Candidate p : pool) {
            acc += Math.max(1, p.encounter().weight());
            if (target < acc) {
               return p;
            }
         }

         return pool.get(pool.size() - 1);
      }
   }

   public static DynamicEncounterRules.RollResult tryRoll(DynamicEncounterRules.Roster data, DynamicEncounterRules.EvalContext ctx, int seed, int rollIndex) {
      DynamicEncounterRules.EvalResult eval = evaluateEligibility(data, ctx);
      if (eval.blockedBy() == null && !eval.candidates().isEmpty()) {
         if (rand01(seed, rollIndex * 2) >= data.config().rollChance()) {
            return new DynamicEncounterRules.RollResult(null, null, "chance_miss");
         } else {
            List<DynamicEncounterRules.Candidate> pool = new ArrayList<>();

            for (DynamicEncounterRules.Encounter enc : eval.candidates()) {
               DynamicEncounterRules.Site anchor = pickAnchor(data, enc, ctx.x(), ctx.z(), ctx.yaw());
               if (anchor != null) {
                  pool.add(new DynamicEncounterRules.Candidate(enc, anchor));
               }
            }

            if (pool.isEmpty()) {
               return new DynamicEncounterRules.RollResult(null, null, "no_anchor");
            } else {
               DynamicEncounterRules.Candidate pick = pickWeighted(pool, seed, rollIndex);
               return new DynamicEncounterRules.RollResult(pick.encounter(), pick.anchor(), null);
            }
         }
      } else {
         return new DynamicEncounterRules.RollResult(null, null, eval.blockedBy());
      }
   }

   public static DynamicEncounterRules.Save newSave() {
      return new DynamicEncounterRules.Save(Set.of(), null);
   }

   private static Set<String> with(Set<String> flags, String flag) {
      Set<String> out = new LinkedHashSet<>(flags);
      out.add(flag);
      return out;
   }

   public static DynamicEncounterRules.Save start(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save, String encounterId, String anchorId) {
      DynamicEncounterRules.Encounter enc = findEncounter(data, encounterId);
      return new DynamicEncounterRules.Save(
         with(save.flags(), startedFlag(encounterId)),
         new DynamicEncounterRules.Open(encounterId, anchorId, enc != null && "approach".equals(enc.kind()) ? -1 : 0, 0, 0, 0)
      );
   }

   public static DynamicEncounterRules.Save accept(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save) {
      DynamicEncounterRules.Open o = save.open();
      return o != null && o.step() == -1
         ? new DynamicEncounterRules.Save(save.flags(), new DynamicEncounterRules.Open(o.id(), o.site(), 0, o.progress(), o.mask(), o.defeated()))
         : save;
   }

   public static DynamicEncounterRules.Save decline(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save) {
      return save.open() != null && save.open().step() == -1 ? new DynamicEncounterRules.Save(save.flags(), null) : save;
   }

   public static DynamicEncounterRules.Save withdrawOffer(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save, double x, double z) {
      DynamicEncounterRules.Open o = save.open();
      if (o != null && o.step() == -1) {
         DynamicEncounterRules.Site site = findSite(data, o.site());
         if (site != null && dist2d(x, z, site.x(), site.z()) <= data.config().offerWithdrawDistance()) {
            return save;
         } else {
            Set<String> flags = new LinkedHashSet<>(save.flags());
            flags.remove(startedFlag(o.id()));
            return new DynamicEncounterRules.Save(flags, null);
         }
      } else {
         return save;
      }
   }

   public static DynamicEncounterRules.Save onDeath(DynamicEncounterRules.Save save) {
      return save;
   }

   public static DynamicEncounterRules.Save onLogout(DynamicEncounterRules.Save save) {
      return save;
   }

   private static boolean stepSatisfied(DynamicEncounterRules.Encounter enc, int stepIndex, int progress, int defeated) {
      DynamicEncounterRules.Step step = enc.steps().get(stepIndex);
      if ("defeat".equals(step.type())) {
         return defeated >= enc.enemy().count();
      } else {
         return "collect".equals(step.type()) ? progress >= step.count() : progress >= 1;
      }
   }

   public static DynamicEncounterRules.Advance advance(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save, DynamicEncounterRules.Event ev) {
      DynamicEncounterRules.Open o = save.open();
      if (o != null && o.step() >= 0) {
         DynamicEncounterRules.Encounter enc = findEncounter(data, o.id());
         if (enc == null) {
            return new DynamicEncounterRules.Advance(save, "none");
         } else {
            int stepIndex = o.step();
            int progress = o.progress();
            int mask = o.mask();
            int defeated = o.defeated();
            DynamicEncounterRules.Step step = enc.steps().get(stepIndex);
            boolean counted = false;
            String result = ev.type();
            switch (result) {
               case "defeat":
                  if (enc.enemy() != null && defeated < enc.enemy().count()) {
                     defeated++;
                     counted = true;
                  }
                  break;
               case "reach":
                  if ("reach".equals(step.type())) {
                     DynamicEncounterRules.Site site = resolveSite(data, step.site(), o.site());
                     if (site != null && dist2d(ev.x(), ev.z(), site.x(), site.z()) <= site.radius()) {
                        progress = 1;
                        counted = true;
                     }
                  }
                  break;
               case "collect":
                  if ("collect".equals(step.type()) && step.prop() != null && step.prop().equals(ev.prop()) && ev.index() >= 0 && ev.index() < step.count()) {
                     int bit = 1 << ev.index();
                     if ((mask & bit) == 0) {
                        mask |= bit;
                        progress++;
                        counted = true;
                     }
                  }
                  break;
               case "interact":
                  if ("interact".equals(step.type()) && step.prop() != null && step.prop().equals(ev.prop())) {
                     progress = 1;
                     counted = true;
                  }
                  break;
               case "report":
                  if ("report".equals(step.type())) {
                     progress = 1;
                     counted = true;
                  }
            }

            if (!counted) {
               return new DynamicEncounterRules.Advance(save, "none");
            } else {
               for (result = "progress"; stepIndex < enc.steps().size() && stepSatisfied(enc, stepIndex, progress, defeated); result = "step") {
                  stepIndex++;
                  progress = 0;
                  mask = 0;
               }

               return stepIndex >= enc.steps().size()
                  ? new DynamicEncounterRules.Advance(new DynamicEncounterRules.Save(with(save.flags(), doneFlag(enc.id())), null), "complete")
                  : new DynamicEncounterRules.Advance(
                     new DynamicEncounterRules.Save(save.flags(), new DynamicEncounterRules.Open(o.id(), o.site(), stepIndex, progress, mask, defeated)),
                     result
                  );
            }
         }
      } else {
         return new DynamicEncounterRules.Advance(save, "none");
      }
   }

   private static double[] propPos(DynamicEncounterRules.Roster data, DynamicEncounterRules.Prop prop, String anchorId, int index) {
      DynamicEncounterRules.Site site = resolveSite(data, prop.site(), anchorId);
      double[] o = prop.offsets().get(index);
      return new double[]{site.x() + o[0], site.y() + o[1], site.z() + o[2]};
   }

   private static double[] npcPos(DynamicEncounterRules.Roster data, DynamicEncounterRules.Encounter enc, String anchorId) {
      DynamicEncounterRules.Site site = resolveSite(data, enc.npc().site(), anchorId);
      double[] o = enc.npc().offset();
      return new double[]{site.x() + o[0], site.y() + o[1], site.z() + o[2]};
   }

   @Nullable
   public static DynamicEncounterRules.Guide guide(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save) {
      return guide(data, save, false);
   }

   @Nullable
   public static DynamicEncounterRules.Guide guide(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save, boolean waiting) {
      DynamicEncounterRules.Open open = save.open();
      if (open == null) {
         return null;
      } else {
         DynamicEncounterRules.Encounter enc = findEncounter(data, open.id());
         if (enc == null) {
            return null;
         } else {
            int steps = enc.steps().size();
            if (waiting) {
               DynamicEncounterRules.Site s = findSite(data, open.site());
               if (s != null) {
                  return new DynamicEncounterRules.Guide(
                     "site", s.id(), s.x(), s.y(), s.z(), "blockclover.dynamic.common.waiting", "", 0, 0, open.step(), steps
                  );
               }
            }

            if (open.step() == -1) {
               double[] p = npcPos(data, enc, open.site());
               return new DynamicEncounterRules.Guide(
                  "npc", enc.npc().id(), p[0], p[1], p[2], "blockclover.dynamic.common.offer", enc.npc().nameKey(), 0, 0, open.step(), steps
               );
            } else {
               DynamicEncounterRules.Step step = enc.steps().get(open.step());
               if ("reach".equals(step.type())) {
                  DynamicEncounterRules.Site s = resolveSite(data, step.site(), open.site());
                  return new DynamicEncounterRules.Guide("site", s.id(), s.x(), s.y(), s.z(), step.trackerKey(), "", 0, 0, open.step(), steps);
               } else if ("collect".equals(step.type()) || "interact".equals(step.type())) {
                  DynamicEncounterRules.Prop prop = enc.props().get(step.prop());
                  boolean collect = "collect".equals(step.type());
                  int total = collect ? step.count() : 1;
                  int index = 0;

                  while (index < total - 1 && (open.mask() & 1 << index) != 0) {
                     index++;
                  }

                  double[] p = propPos(data, prop, open.site(), index);
                  return new DynamicEncounterRules.Guide(
                     "prop",
                     step.prop() + ":" + index,
                     p[0],
                     p[1],
                     p[2],
                     step.trackerKey(),
                     "",
                     collect ? open.progress() : 0,
                     collect ? total : 0,
                     open.step(),
                     steps
                  );
               } else if ("defeat".equals(step.type())) {
                  DynamicEncounterRules.Site s = resolveSite(data, enc.enemy().site(), open.site());
                  return new DynamicEncounterRules.Guide(
                     "enemies", enc.enemy().kit(), s.x(), s.y(), s.z(), step.trackerKey(), "", open.defeated(), enc.enemy().count(), open.step(), steps
                  );
               } else {
                  double[] p = npcPos(data, enc, open.site());
                  return new DynamicEncounterRules.Guide("npc", enc.npc().id(), p[0], p[1], p[2], step.trackerKey(), "", 0, 0, open.step(), steps);
               }
            }
         }
      }
   }

   public static List<DynamicEncounterRules.Restore> restore(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save, double x, double z) {
      DynamicEncounterRules.Open open = save.open();
      if (open == null) {
         return List.of();
      } else {
         DynamicEncounterRules.Encounter enc = findEncounter(data, open.id());
         if (enc == null) {
            return List.of();
         } else {
            double radius = data.config().restoreRadius();
            List<DynamicEncounterRules.Restore> all = new ArrayList<>();
            if (enc.npc() != null) {
               double[] p = npcPos(data, enc, open.site());
               all.add(new DynamicEncounterRules.Restore("npc", "npc", enc.npc().id(), p[0], p[1], p[2]));
            }

            if (open.step() >= 0 && enc.enemy() != null) {
               int remaining = enc.enemy().count() - open.defeated();

               for (int i = 0; i < remaining; i++) {
                  double[] p = enemyPos(data, enc, open.site(), i);
                  all.add(new DynamicEncounterRules.Restore("enemy", "enemy:" + i, enc.enemy().kit(), p[0], p[1], p[2]));
               }
            }

            if (open.step() >= 0) {
               List<String> visibleNames = new ArrayList<>();
               List<Integer> visibleSteps = new ArrayList<>();

               for (String name : enc.scenery()) {
                  visibleNames.add(name);
                  visibleSteps.add(-1);
               }

               for (int s = open.step(); s < enc.steps().size() && s <= open.step() + 1; s++) {
                  DynamicEncounterRules.Step step = enc.steps().get(s);
                  if ("collect".equals(step.type()) && !visibleNames.contains(step.prop())) {
                     visibleNames.add(step.prop());
                     visibleSteps.add(s);
                  }

                  if (s == open.step() && !"reach".equals(step.type()) && !"defeat".equals(step.type())) {
                     break;
                  }
               }

               for (int v = 0; v < visibleNames.size(); v++) {
                  String name = visibleNames.get(v);
                  int s = visibleSteps.get(v);
                  DynamicEncounterRules.Prop prop = enc.props().get(name);
                  if (prop.block() == null) {
                     for (int i = 0; i < prop.offsets().size(); i++) {
                        if (s != open.step() || (open.mask() & 1 << i) == 0) {
                           double[] p = propPos(data, prop, open.site(), i);
                           all.add(new DynamicEncounterRules.Restore("prop", name + ":" + i, prop.model(), p[0], p[1], p[2]));
                        }
                     }
                  }
               }
            }

            List<DynamicEncounterRules.Restore> out = new ArrayList<>();

            for (DynamicEncounterRules.Restore e : all) {
               if (dist2d(e.x(), e.z(), x, z) <= radius) {
                  out.add(e);
               }
            }

            return out;
         }
      }
   }

   @Nullable
   public static DynamicEncounterRules.Event blockEvent(
      DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save, String blockId, int bx, int by, int bz, double reach
   ) {
      DynamicEncounterRules.Open open = save.open();
      DynamicEncounterRules.Encounter enc = open != null && open.step() >= 0 ? findEncounter(data, open.id()) : null;
      if (enc == null) {
         return null;
      } else {
         DynamicEncounterRules.Step step = enc.steps().get(open.step());
         boolean collect = "collect".equals(step.type());
         if ((collect || "interact".equals(step.type())) && step.prop() != null) {
            DynamicEncounterRules.Prop prop = enc.props().get(step.prop());
            if (prop != null && blockId.equals(prop.block())) {
               for (int i = 0; i < prop.offsets().size(); i++) {
                  if (!collect || i < step.count() && (open.mask() & 1 << i) == 0) {
                     double[] p = propPos(data, prop, open.site(), i);
                     double dx = bx + 0.5 - (Math.floor(p[0]) + 0.5);
                     double dy = by - Math.floor(p[1]);
                     double dz = bz + 0.5 - (Math.floor(p[2]) + 0.5);
                     if (Math.sqrt(dx * dx + dy * dy + dz * dz) <= reach) {
                        return collect ? DynamicEncounterRules.Event.collect(step.prop(), i) : DynamicEncounterRules.Event.interact(step.prop());
                     }
                  }
               }

               return null;
            } else {
               return null;
            }
         } else {
            return null;
         }
      }
   }

   public static String chaseState(
      DynamicEncounterRules.Roster data, double ex, double ez, double ox, double oz, double sx, double sz, boolean ownerAlive, boolean returning
   ) {
      DynamicEncounterRules.Config cfg = data.config();
      if (!ownerAlive) {
         return "return";
      } else {
         double ownerToSite = dist2d(ox, oz, sx, sz);
         if (ownerToSite > cfg.giveUpRadius()) {
            return "return";
         } else if (returning && ownerToSite > cfg.chaseRadius()) {
            return "return";
         } else {
            return dist2d(ex, ez, ox, oz) <= cfg.engageRange() ? "engage" : "follow";
         }
      }
   }

   public static List<double[]> exitRoute(DynamicEncounterRules.Roster data, String zoneId, double x, double z) {
      List<double[]> pts = new ArrayList<>();

      for (String id : data.config().exit().routes().getOrDefault(zoneId, List.of())) {
         DynamicEncounterRules.Site s = findSite(data, id);
         if (s != null) {
            pts.add(new double[]{s.x(), s.y(), s.z()});
         }
      }

      if (pts.isEmpty()) {
         return pts;
      } else {
         double[] home = pts.get(pts.size() - 1);
         double own = dist2d(x, z, home[0], home[2]);
         int i = 0;

         while (i < pts.size() - 1 && dist2d(pts.get(i)[0], pts.get(i)[2], home[0], home[2]) >= own) {
            i++;
         }

         return List.copyOf(pts.subList(i, pts.size()));
      }
   }

   public static int exitLeg(DynamicEncounterRules.Roster data, List<double[]> route, int leg, double x, double z) {
      int i = leg;

      while (i < route.size() && dist2d(x, z, route.get(i)[0], route.get(i)[2]) <= data.config().exit().arriveRadius()) {
         i++;
      }

      return i;
   }

   public static boolean unseenBy(DynamicEncounterRules.Roster data, double x, double z, List<DynamicEncounterRules.Viewer> players, double near) {
      DynamicEncounterRules.Exit cfg = data.config().exit();
      List<NpcExitRules.Viewer> viewers = new ArrayList<>(players.size());

      for (DynamicEncounterRules.Viewer p : players) {
         viewers.add(new NpcExitRules.Viewer(p.x(), p.z(), p.yaw()));
      }

      return NpcExitRules.unseenBy(cfg.viewFarRadius(), cfg.viewConeCos(), x, z, viewers, near);
   }

   public static NpcExitRules.Config npcExit(DynamicEncounterRules.Roster data) {
      DynamicEncounterRules.Exit e = data.config().exit();
      NpcExitRules.Config d = NpcExitRules.Config.DEFAULT;
      return new NpcExitRules.Config(
         e.viewFarRadius(),
         e.viewConeCos(),
         e.nearRadius(),
         e.vanishRadius(),
         e.timeoutTicks(),
         Math.max(d.fadeAfterTicks(), 2 * e.timeoutTicks()),
         d.fadeTicks(),
         e.lingerTicks(),
         d.awayDistance(),
         e.arriveRadius()
      );
   }

   public static String exitDecision(
      DynamicEncounterRules.Roster data,
      String kind,
      double x,
      double z,
      List<DynamicEncounterRules.Viewer> players,
      long ageTicks,
      boolean home,
      boolean overCap
   ) {
      DynamicEncounterRules.Exit cfg = data.config().exit();
      if ("npc".equals(kind)) {
         if (unseenBy(data, x, z, players, cfg.vanishRadius())) {
            return "remove";
         } else {
            return (home || ageTicks >= cfg.timeoutTicks()) && unseenBy(data, x, z, players, cfg.nearRadius()) ? "remove" : "walk";
         }
      } else if (unseenBy(data, x, z, players, cfg.propCleanupRadius())) {
         return "remove";
      } else {
         return (overCap || ageTicks >= cfg.propTimeoutTicks()) && unseenBy(data, x, z, players, cfg.nearRadius()) ? "remove" : "keep";
      }
   }

   public static List<int[]> spawnProbes(DynamicEncounterRules.Roster data) {
      DynamicEncounterRules.SpawnGuard cfg = data.config().spawn();
      List<int[]> out = new ArrayList<>();

      for (int r : cfg.probeRadii()) {
         if (r == 0) {
            out.add(new int[]{0, 0});
         } else {
            for (int k = 0; k < cfg.probeDirs(); k++) {
               double a = (Math.PI * 2) * k / cfg.probeDirs();
               out.add(new int[]{(int)Math.round(Math.cos(a) * r), (int)Math.round(Math.sin(a) * r)});
            }
         }
      }

      return out;
   }

   public static List<Integer> groundStarts(DynamicEncounterRules.Roster data, int y, int surface) {
      return Math.abs(surface - y) <= data.config().spawn().surfaceSnap() && surface != y ? List.of(y, surface) : List.of(y);
   }

   public static boolean optionalProp(DynamicEncounterRules.Encounter enc, String name) {
      if (!enc.scenery().contains(name)) {
         return false;
      } else {
         for (DynamicEncounterRules.Step s : enc.steps()) {
            if (name.equals(s.prop())) {
               return false;
            }
         }

         return true;
      }
   }

   public static String spawnFailure(DynamicEncounterRules.Roster data, DynamicEncounterRules.Encounter enc, DynamicEncounterRules.Restore entry, int fails) {
      if ("prop".equals(entry.type()) && optionalProp(enc, entry.key().substring(0, entry.key().indexOf(58)))) {
         return "skip";
      } else {
         return fails < data.config().spawn().retryLimit() ? "retry" : "close";
      }
   }

   public static DynamicEncounterRules.Save abandon(DynamicEncounterRules.Roster data, DynamicEncounterRules.Save save) {
      DynamicEncounterRules.Open o = save.open();
      if (o == null) {
         return save;
      } else {
         Set<String> flags = new LinkedHashSet<>(save.flags());
         flags.remove(startedFlag(o.id()));
         return new DynamicEncounterRules.Save(flags, null);
      }
   }

   public static boolean sharedCreditEligible(
      DynamicEncounterRules.Roster data,
      @Nullable DynamicEncounterRules.Encounter encounter,
      int playerLevel,
      double distToScene,
      @Nullable Map<String, Boolean> flags
   ) {
      if (encounter != null && encounter.shared()) {
         Map<String, Boolean> f = flags == null ? Map.of() : flags;
         if (on(f, startedFlag(encounter.id()))) {
            return false;
         } else if (distToScene > data.config().sharedCreditRadius()) {
            return false;
         } else {
            return playerLevel < encounter.minLevel()
               ? false
               : encounter.afterQuest() == null || encounter.afterQuest().isEmpty() || on(f, encounter.afterQuest().replace('/', '.') + ".done");
         }
      } else {
         return false;
      }
   }

   public static List<String> validateLang(DynamicEncounterRules.Roster data, Map<String, String> lang) {
      List<String> errors = new ArrayList<>();
      checkKey(errors, "config", data.config().noticeTitleKey(), lang);

      for (String k : List.of("decline", "continue", "farewell", "offer", "lost_trail", "still_open", "not_yet", "waiting")) {
         checkKey(errors, "common", "blockclover.dynamic.common." + k, lang);
      }

      for (DynamicEncounterRules.Encounter e : data.encounters()) {
         String w = "encounter " + e.id();
         checkKey(errors, w, e.titleKey(), lang);
         checkKey(errors, w, e.calloutKey(), lang);
         checkKey(errors, w, e.completeKey(), lang);
         if (e.npc() != null) {
            checkKey(errors, w, e.npc().nameKey(), lang);
         }

         if (e.enemy() != null) {
            checkKey(errors, w, e.enemy().nameKey(), lang);
         }

         for (DynamicEncounterRules.Prop p : e.props().values()) {
            checkKey(errors, w, p.nameKey(), lang);
         }

         for (DynamicEncounterRules.Step s : e.steps()) {
            checkKey(errors, w + " step " + s.id(), s.trackerKey(), lang);
         }

         if ("approach".equals(e.kind())) {
            for (String k : new String[]{e.promptKey(), e.acceptKey(), e.declineKey(), e.acceptedAckKey(), e.declinedKey()}) {
               checkKey(errors, w, k, lang);
            }
         }

         if (e.thanksKey() != null) {
            checkKey(errors, w, e.thanksKey(), lang);
         }
      }

      return errors;
   }

   private static void checkKey(List<String> errors, String where, @Nullable String key, Map<String, String> lang) {
      if (key != null && !key.isBlank()) {
         String value = lang.get(key);
         if (value == null || value.isBlank()) {
            errors.add(where + ": missing lang key " + key);
         } else if (HYPHEN.matcher(value).find()) {
            errors.add(where + ": hyphen found in " + key + " (" + value + ")");
         }
      } else {
         errors.add(where + ": missing key");
      }
   }

   public static DynamicEncounterRules.Roster parse(JsonObject root, @Nullable JsonObject hageSites) {
      int schema = intVal(root, "schema", 2);
      DynamicEncounterRules.Config d = DynamicEncounterRules.Config.DEFAULT;
      DynamicEncounterRules.Config cfg = d;
      if (root.has("config") && root.get("config").isJsonObject()) {
         JsonObject c = root.getAsJsonObject("config");
         cfg = new DynamicEncounterRules.Config(
            intVal(c, "pollTicks", d.pollTicks()),
            intVal(c, "rollIntervalTicks", d.rollIntervalTicks()),
            dbl(c, "rollChance", d.rollChance()),
            intVal(c, "globalCooldownTicks", d.globalCooldownTicks()),
            dbl(c, "quietCooldownScale", d.quietCooldownScale()),
            intVal(c, "graceAfterActivityTicks", d.graceAfterActivityTicks()),
            dbl(c, "anchorMinDist", d.anchorMinDist()),
            dbl(c, "anchorMaxDist", d.anchorMaxDist()),
            dbl(c, "aheadMinCos", d.aheadMinCos()),
            dbl(c, "chaseRadius", d.chaseRadius()),
            dbl(c, "giveUpRadius", d.giveUpRadius()),
            dbl(c, "engageRange", d.engageRange()),
            dbl(c, "restoreRadius", d.restoreRadius()),
            dbl(c, "interactRange", d.interactRange()),
            dbl(c, "sharedCreditRadius", d.sharedCreditRadius()),
            dbl(c, "offerWithdrawDistance", d.offerWithdrawDistance()),
            str(c, "noticeTitleKey", d.noticeTitleKey()),
            exit(c),
            spawnGuard(c)
         );
      }

      List<DynamicEncounterRules.SafeZone> safeZones = new ArrayList<>();

      for (JsonObject o : objects(root.get("safeZones"))) {
         safeZones.add(
            new DynamicEncounterRules.SafeZone(str(o, "id", ""), dbl(o, "x", 0.0), dbl(o, "z", 0.0), dbl(o, "radius", 0.0), strings(o.get("blocks")))
         );
      }

      List<DynamicEncounterRules.Zone> zones = new ArrayList<>();

      for (JsonObject o : objects(root.get("zones"))) {
         zones.add(
            new DynamicEncounterRules.Zone(
               str(o, "id", ""), str(o, "label", ""), dbl(o, "minX", 0.0), dbl(o, "maxX", 0.0), dbl(o, "minZ", 0.0), dbl(o, "maxZ", 0.0)
            )
         );
      }

      List<DynamicEncounterRules.Site> sites = new ArrayList<>();

      for (JsonObject o : objects(root.get("sites"))) {
         String id = str(o, "id", "");
         String zone = str(o, "zone", "");
         String source = str(o, "source", "");
         if (!source.startsWith("hage_sites.json#")) {
            sites.add(new DynamicEncounterRules.Site(id, zone, dbl(o, "x", 0.0), dbl(o, "y", 0.0), dbl(o, "z", 0.0), dbl(o, "radius", 1.0)));
         } else {
            String ref = source.substring("hage_sites.json#".length());
            JsonObject h = hageSites != null && hageSites.has(ref) && hageSites.get(ref).isJsonObject() ? hageSites.getAsJsonObject(ref) : null;
            if (h != null) {
               sites.add(new DynamicEncounterRules.Site(id, zone, dbl(h, "x", 0.0), dbl(h, "y", 0.0), dbl(h, "z", 0.0), dbl(h, "radius", 1.0)));
               if (h.has("anchors") && h.get("anchors").isJsonObject()) {
                  for (Entry<String, JsonElement> a : h.getAsJsonObject("anchors").entrySet()) {
                     double[] p = triple(a.getValue());
                     sites.add(new DynamicEncounterRules.Site(id + "@" + a.getKey(), zone, p[0], p[1], p[2], 2.0));
                  }
               }
            }
         }
      }

      List<DynamicEncounterRules.Encounter> encounters = new ArrayList<>();

      for (JsonObject ox : objects(root.get("encounters"))) {
         DynamicEncounterRules.NpcSpec npc = null;
         if (ox.has("npc") && ox.get("npc").isJsonObject()) {
            JsonObject n = ox.getAsJsonObject("npc");
            npc = new DynamicEncounterRules.NpcSpec(
               str(n, "id", ""), str(n, "look", "commoner"), str(n, "site", "$anchor"), triple(n.get("offset")), str(n, "nameKey", "")
            );
         }

         DynamicEncounterRules.EnemySpec enemy = null;
         if (ox.has("enemy") && ox.get("enemy").isJsonObject()) {
            JsonObject e = ox.getAsJsonObject("enemy");
            enemy = new DynamicEncounterRules.EnemySpec(
               str(e, "kit", ""), intVal(e, "count", 1), intVal(e, "levelOffset", 0), str(e, "site", "$anchor"), opt(e, "points"), str(e, "nameKey", "")
            );
         }

         Map<String, DynamicEncounterRules.Prop> props = new LinkedHashMap<>();
         if (ox.has("props") && ox.get("props").isJsonObject()) {
            for (Entry<String, JsonElement> entry : ox.getAsJsonObject("props").entrySet()) {
               if (entry.getValue().isJsonObject()) {
                  JsonObject p = entry.getValue().getAsJsonObject();
                  List<double[]> offsets = new ArrayList<>();
                  if (p.has("offsets") && p.get("offsets").isJsonArray()) {
                     for (JsonElement off : p.getAsJsonArray("offsets")) {
                        offsets.add(triple(off));
                     }
                  }

                  props.put(
                     entry.getKey(),
                     new DynamicEncounterRules.Prop(
                        str(p, "model", ""), opt(p, "block"), str(p, "site", "$anchor"), List.copyOf(offsets), str(p, "nameKey", "")
                     )
                  );
               }
            }
         }

         List<DynamicEncounterRules.Step> steps = new ArrayList<>();

         for (JsonObject s : objects(ox.get("steps"))) {
            steps.add(
               new DynamicEncounterRules.Step(
                  str(s, "id", ""),
                  str(s, "type", ""),
                  opt(s, "site"),
                  opt(s, "prop"),
                  intVal(s, "count", 1),
                  intVal(s, "holdTicks", 0),
                  str(s, "trackerKey", "")
               )
            );
         }

         encounters.add(
            new DynamicEncounterRules.Encounter(
               str(ox, "id", ""),
               str(ox, "kind", ""),
               str(ox, "titleKey", ""),
               strings(ox.get("zones")),
               opt(ox, "afterQuest"),
               intVal(ox, "minLevel", 1),
               intVal(ox, "maxLevel", 100),
               str(ox, "timeWindow", "any"),
               bool(ox, "shared"),
               intVal(ox, "weight", 1),
               dbl(ox, "rewardEnemies", 0.4),
               strings(ox.get("anchors")),
               npc,
               enemy,
               Map.copyOf(props),
               strings(ox.get("scenery")),
               List.copyOf(steps),
               str(ox, "calloutKey", ""),
               opt(ox, "promptKey"),
               opt(ox, "acceptKey"),
               opt(ox, "declineKey"),
               opt(ox, "acceptedAckKey"),
               opt(ox, "declinedKey"),
               opt(ox, "thanksKey"),
               str(ox, "completeKey", "")
            )
         );
      }

      return new DynamicEncounterRules.Roster(schema, cfg, List.copyOf(safeZones), List.copyOf(zones), List.copyOf(sites), List.copyOf(encounters));
   }

   private static DynamicEncounterRules.Exit exit(JsonObject c) {
      DynamicEncounterRules.Exit d = DynamicEncounterRules.Exit.DEFAULT;
      if (c.has("exit") && c.get("exit").isJsonObject()) {
         JsonObject e = c.getAsJsonObject("exit");
         Map<String, List<String>> routes = new LinkedHashMap<>();
         if (e.has("routes") && e.get("routes").isJsonObject()) {
            for (Entry<String, JsonElement> r : e.getAsJsonObject("routes").entrySet()) {
               routes.put(r.getKey(), strings(r.getValue()));
            }
         }

         return new DynamicEncounterRules.Exit(
            intVal(e, "lingerTicks", d.lingerTicks()),
            dbl(e, "arriveRadius", d.arriveRadius()),
            dbl(e, "nearRadius", d.nearRadius()),
            dbl(e, "vanishRadius", d.vanishRadius()),
            dbl(e, "viewFarRadius", d.viewFarRadius()),
            dbl(e, "viewConeCos", d.viewConeCos()),
            intVal(e, "timeoutTicks", d.timeoutTicks()),
            dbl(e, "propCleanupRadius", d.propCleanupRadius()),
            intVal(e, "propTimeoutTicks", d.propTimeoutTicks()),
            intVal(e, "propCap", d.propCap()),
            Map.copyOf(routes)
         );
      } else {
         return d;
      }
   }

   private static DynamicEncounterRules.SpawnGuard spawnGuard(JsonObject c) {
      DynamicEncounterRules.SpawnGuard d = DynamicEncounterRules.SpawnGuard.DEFAULT;
      if (c.has("spawn") && c.get("spawn").isJsonObject()) {
         JsonObject g = c.getAsJsonObject("spawn");
         List<Integer> radii = new ArrayList<>();
         if (g.has("probeRadii") && g.get("probeRadii").isJsonArray()) {
            for (JsonElement r : g.getAsJsonArray("probeRadii")) {
               radii.add(r.getAsInt());
            }
         }

         return new DynamicEncounterRules.SpawnGuard(
            radii.isEmpty() ? d.probeRadii() : List.copyOf(radii),
            intVal(g, "probeDirs", d.probeDirs()),
            intVal(g, "surfaceSnap", d.surfaceSnap()),
            intVal(g, "retryLimit", d.retryLimit())
         );
      } else {
         return d;
      }
   }

   private static DynamicEncounterRules.Roster loadFromClasspath() {
      JsonObject root = readClasspath("data/blockclover/quests/dynamic_encounters.json");
      return root == null ? DynamicEncounterRules.Roster.EMPTY : parse(root, readClasspath("data/blockclover/quests/hage_sites.json"));
   }

   @Nullable
   private static JsonObject readClasspath(String resource) {
      ClassLoader cl = DynamicEncounterRules.class.getClassLoader();

      try {
         JsonObject var5;
         try (InputStream in = cl.getResourceAsStream(resource)) {
            if (in == null) {
               return null;
            }

            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               JsonElement el = JsonParser.parseReader(reader);
               var5 = el.isJsonObject() ? el.getAsJsonObject() : null;
            }
         }

         return var5;
      } catch (RuntimeException | IOException var10) {
         return null;
      }
   }

   private static List<JsonObject> objects(@Nullable JsonElement el) {
      List<JsonObject> out = new ArrayList<>();
      if (el != null && el.isJsonArray()) {
         for (JsonElement item : el.getAsJsonArray()) {
            if (item.isJsonObject()) {
               out.add(item.getAsJsonObject());
            }
         }
      }

      return out;
   }

   private static double[] triple(@Nullable JsonElement el) {
      double[] out = new double[3];
      if (el != null && el.isJsonArray()) {
         JsonArray a = el.getAsJsonArray();

         for (int i = 0; i < 3 && i < a.size(); i++) {
            out[i] = a.get(i).getAsDouble();
         }
      }

      return out;
   }

   private static int intVal(JsonObject o, String field, int fallback) {
      return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsInt() : fallback;
   }

   private static double dbl(JsonObject o, String field, double fallback) {
      return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsDouble() : fallback;
   }

   private static boolean bool(JsonObject o, String field) {
      return o.has(field) && o.get(field).isJsonPrimitive() && o.get(field).getAsBoolean();
   }

   private static String str(JsonObject o, String field, String fallback) {
      return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : fallback;
   }

   @Nullable
   private static String opt(JsonObject o, String field) {
      return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : null;
   }

   private static List<String> strings(@Nullable JsonElement el) {
      List<String> out = new ArrayList<>();
      if (el != null && el.isJsonArray()) {
         for (JsonElement item : el.getAsJsonArray()) {
            if (item.isJsonPrimitive()) {
               out.add(item.getAsString());
            }
         }
      }

      return List.copyOf(out);
   }

   public record Advance(DynamicEncounterRules.Save save, String result) {
   }

   public record Candidate(DynamicEncounterRules.Encounter encounter, DynamicEncounterRules.Site anchor) {
   }

   public record Config(
      int pollTicks,
      int rollIntervalTicks,
      double rollChance,
      int globalCooldownTicks,
      double quietCooldownScale,
      int graceAfterActivityTicks,
      double anchorMinDist,
      double anchorMaxDist,
      double aheadMinCos,
      double chaseRadius,
      double giveUpRadius,
      double engageRange,
      double restoreRadius,
      double interactRange,
      double sharedCreditRadius,
      double offerWithdrawDistance,
      String noticeTitleKey,
      DynamicEncounterRules.Exit exit,
      DynamicEncounterRules.SpawnGuard spawn
   ) {
      public static final DynamicEncounterRules.Config DEFAULT = new DynamicEncounterRules.Config(
         20,
         200,
         0.28,
         6000,
         1.6,
         1200,
         20.0,
         40.0,
         0.3,
         48.0,
         64.0,
         20.0,
         48.0,
         3.0,
         24.0,
         96.0,
         "blockclover.dynamic.notice.title",
         DynamicEncounterRules.Exit.DEFAULT,
         DynamicEncounterRules.SpawnGuard.DEFAULT
      );
   }

   public record Encounter(
      String id,
      String kind,
      String titleKey,
      List<String> zones,
      @Nullable String afterQuest,
      int minLevel,
      int maxLevel,
      String timeWindow,
      boolean shared,
      int weight,
      double rewardEnemies,
      List<String> anchors,
      @Nullable DynamicEncounterRules.NpcSpec npc,
      @Nullable DynamicEncounterRules.EnemySpec enemy,
      Map<String, DynamicEncounterRules.Prop> props,
      List<String> scenery,
      List<DynamicEncounterRules.Step> steps,
      String calloutKey,
      @Nullable String promptKey,
      @Nullable String acceptKey,
      @Nullable String declineKey,
      @Nullable String acceptedAckKey,
      @Nullable String declinedKey,
      @Nullable String thanksKey,
      String completeKey
   ) {
   }

   public record EnemySpec(String kit, int count, int levelOffset, String site, @Nullable String points, String nameKey) {
   }

   public record EvalContext(
      double x,
      double z,
      double yaw,
      int level,
      int hour,
      DynamicEncounterRules.Mode mode,
      boolean suppressed,
      boolean hasOpenEncounter,
      long nowTick,
      long lastEncounterTick,
      long graceUntilTick,
      Map<String, Boolean> flags
   ) {
   }

   public record EvalResult(@Nullable String blockedBy, List<DynamicEncounterRules.Encounter> candidates) {
   }

   public record Event(String type, double x, double z, @Nullable String prop, int index) {
      public static DynamicEncounterRules.Event reach(double x, double z) {
         return new DynamicEncounterRules.Event("reach", x, z, null, 0);
      }

      public static DynamicEncounterRules.Event collect(String prop, int index) {
         return new DynamicEncounterRules.Event("collect", 0.0, 0.0, prop, index);
      }

      public static DynamicEncounterRules.Event interact(String prop) {
         return new DynamicEncounterRules.Event("interact", 0.0, 0.0, prop, 0);
      }

      public static DynamicEncounterRules.Event of(String type) {
         return new DynamicEncounterRules.Event(type, 0.0, 0.0, null, 0);
      }
   }

   public record Exit(
      int lingerTicks,
      double arriveRadius,
      double nearRadius,
      double vanishRadius,
      double viewFarRadius,
      double viewConeCos,
      int timeoutTicks,
      double propCleanupRadius,
      int propTimeoutTicks,
      int propCap,
      Map<String, List<String>> routes
   ) {
      public static final DynamicEncounterRules.Exit DEFAULT = new DynamicEncounterRules.Exit(60, 4.0, 16.0, 48.0, 96.0, -0.1, 1200, 40.0, 6000, 8, Map.of());
   }

   public record Guide(String kind, String id, double x, double y, double z, String trackerKey, String trackerArgKey, int count, int total, int step, int steps) {
   }

   public static enum Mode {
      NORMAL("normal"),
      QUIET("quiet"),
      OFF("off");

      public final String id;

      private Mode(String id) {
         this.id = id;
      }

      public static DynamicEncounterRules.Mode fromString(@Nullable String raw) {
         if (raw == null) {
            return NORMAL;
         } else {
            String var1 = raw.toLowerCase(Locale.ROOT);

            return switch (var1) {
               case "quiet" -> QUIET;
               case "off" -> OFF;
               default -> NORMAL;
            };
         }
      }
   }

   public record NpcSpec(String id, String look, String site, double[] offset, String nameKey) {
   }

   public record Open(String id, String site, int step, int progress, int mask, int defeated) {
   }

   public record Prop(String model, @Nullable String block, String site, List<double[]> offsets, String nameKey) {
   }

   public record Restore(String type, String key, String ref, double x, double y, double z) {
   }

   public record RollResult(@Nullable DynamicEncounterRules.Encounter encounter, @Nullable DynamicEncounterRules.Site anchor, @Nullable String blockedBy) {
   }

   public record Roster(
      int schema,
      DynamicEncounterRules.Config config,
      List<DynamicEncounterRules.SafeZone> safeZones,
      List<DynamicEncounterRules.Zone> zones,
      List<DynamicEncounterRules.Site> sites,
      List<DynamicEncounterRules.Encounter> encounters
   ) {
      public static final DynamicEncounterRules.Roster EMPTY = new DynamicEncounterRules.Roster(
         2, DynamicEncounterRules.Config.DEFAULT, List.of(), List.of(), List.of(), List.of()
      );

      @Nullable
      public DynamicEncounterRules.Encounter encounter(String id) {
         return DynamicEncounterRules.findEncounter(this, id);
      }
   }

   public record SafeZone(String id, double x, double z, double radius, List<String> blocks) {
   }

   public record Save(Set<String> flags, @Nullable DynamicEncounterRules.Open open) {
      public Save(Set<String> flags, @Nullable DynamicEncounterRules.Open open) {
         flags = Set.copyOf(flags);
         this.flags = flags;
         this.open = open;
      }

      public boolean flag(String key) {
         return this.flags.contains(key);
      }
   }

   public record Site(String id, String zone, double x, double y, double z, double radius) {
   }

   public record SpawnGuard(List<Integer> probeRadii, int probeDirs, int surfaceSnap, int retryLimit) {
      public static final DynamicEncounterRules.SpawnGuard DEFAULT = new DynamicEncounterRules.SpawnGuard(List.of(0, 6, 12), 8, 6, 6);
   }

   public record Step(String id, String type, @Nullable String site, @Nullable String prop, int count, int holdTicks, String trackerKey) {
   }

   public record Viewer(double x, double z, double yaw) {
   }

   public record Zone(String id, String label, double minX, double maxX, double minZ, double maxZ) {
   }
}
