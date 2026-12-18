package com.blockclover.client.skill;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.ClientHiltWindup;
import com.blockclover.client.ui.skilltree.SkillTreeNotices;
import com.blockclover.skill.CastSkillMovePayload;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCastSyncPayload;
import com.blockclover.skill.SkillConfirmPayload;
import com.blockclover.skill.SkillCuePayload;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillSlotRules;
import com.blockclover.skill.SkillSyncPayload;
import com.blockclover.skill.SkillTrackerSyncPayload;
import com.blockclover.skill.SkillTreeRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientSkills {
   private static final int MAX_CASTS_PER_CASTER = 16;
   private static final int MAX_CUES_PER_CASTER = 32;
   private static final boolean TRACE_MULTIPLAYER_QA = "skill_two_player".equals(System.getProperty("blockclover.clientAuditScenario"));
   private static boolean enabled;
   private static int revision;
   private static String equippedBook = "";
   private static int level;
   private static int bankedPoints;
   private static boolean inCombat;
   private static Set<String> milestones = Set.of();
   private static Map<String, SkillBuild> ownBooks = Map.of();
   private static Map<String, Set<String>> openPages = Map.of();
   private static List<String> newlyAdded = List.of();
   @Nullable
   private static String lastRefusal;
   private static final Map<Integer, SkillBuild> TRACKED_BUILDS = new HashMap<>();
   private static final Map<Integer, LinkedHashMap<Integer, SkillBuild>> CAST_BUILDS = new HashMap<>();
   private static final Map<Integer, List<SkillCueState>> CUES = new HashMap<>();
   private static final Map<Integer, List<SkillCueState>> CUE_SNAPSHOTS = new HashMap<>();
   private static final Map<Integer, Long> CUE_MIN_UNTIL = new HashMap<>();

   private ClientSkills() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(ClientSkills::registerHandlers);
      NeoForge.EVENT_BUS.addListener(e -> clearAll());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            clearAll();
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            int id = e.getEntity().getId();
            TRACKED_BUILDS.remove(id);
            CAST_BUILDS.remove(id);
            CUES.remove(id);
            CUE_SNAPSHOTS.remove(id);
            CUE_MIN_UNTIL.remove(id);
         }
      });
   }

   private static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
      event.register(SkillSyncPayload.TYPE, (payload, context) -> onOwnerSync(payload));
      event.register(SkillTrackerSyncPayload.TYPE, (payload, context) -> onTrackerSync(payload));
      event.register(SkillCastSyncPayload.TYPE, (payload, context) -> onCastSync(payload));
      event.register(SkillCuePayload.TYPE, (payload, context) -> onCue(payload));
   }

   public static boolean enabled() {
      return enabled;
   }

   public static SkillBuild own() {
      return enabled && !equippedBook.isEmpty() ? ownBooks.getOrDefault(equippedBook, SkillBuild.EMPTY) : SkillBuild.EMPTY;
   }

   public static SkillBuild ofCast(int casterId, int castId) {
      if (!enabled) {
         return SkillBuild.EMPTY;
      } else {
         Map<Integer, SkillBuild> map = CAST_BUILDS.get(casterId);
         return map == null ? SkillBuild.EMPTY : map.getOrDefault(castId, SkillBuild.EMPTY);
      }
   }

   public static SkillBuild ofPlayer(int entityId) {
      if (!enabled) {
         return SkillBuild.EMPTY;
      } else {
         LocalPlayer local = Minecraft.getInstance().player;
         return local != null && local.getId() == entityId ? own() : TRACKED_BUILDS.getOrDefault(entityId, SkillBuild.EMPTY);
      }
   }

   public static SkillBuild ofBook(String book) {
      return enabled && book != null && !book.isEmpty() ? ownBooks.getOrDefault(book, SkillBuild.EMPTY) : SkillBuild.EMPTY;
   }

   public static List<SkillCueState> cues(int casterId) {
      if (!enabled) {
         return List.of();
      } else {
         List<SkillCueState> list = CUES.get(casterId);
         if (list != null && !list.isEmpty()) {
            ClientLevel lvl = Minecraft.getInstance().level;
            if (lvl == null) {
               return List.of();
            } else {
               long now = lvl.getGameTime();
               Long minUntil = CUE_MIN_UNTIL.get(casterId);
               List<SkillCueState> snap = CUE_SNAPSHOTS.get(casterId);
               if (snap != null && minUntil != null && now < minUntil) {
                  return snap;
               } else {
                  list.removeIf(rowx -> now >= rowx.until());
                  if (list.isEmpty()) {
                     CUES.remove(casterId);
                     CUE_SNAPSHOTS.remove(casterId);
                     CUE_MIN_UNTIL.remove(casterId);
                     return List.of();
                  } else {
                     long nextMin = Long.MAX_VALUE;

                     for (SkillCueState row : list) {
                        if (row.until() < nextMin) {
                           nextMin = row.until();
                        }
                     }

                     List<SkillCueState> nextSnap = List.copyOf(list);
                     CUE_SNAPSHOTS.put(casterId, nextSnap);
                     CUE_MIN_UNTIL.put(casterId, nextMin);
                     return nextSnap;
                  }
               }
            }
         } else {
            return List.of();
         }
      }
   }

   public static void request(Set<String> nodes, int revision) {
      if (enabled && !equippedBook.isEmpty()) {
         List<String> list = nodes == null ? List.of() : List.copyOf(nodes);
         ClientPacketDistributor.sendToServer(new SkillConfirmPayload(equippedBook, list, revision), new CustomPacketPayload[0]);
      }
   }

   public static void castMove(String moveId, int request) {
      if (enabled && moveId != null && !moveId.isEmpty()) {
         ClientPacketDistributor.sendToServer(new CastSkillMovePayload(moveId, request), new CustomPacketPayload[0]);
      }
   }

   public static int revision() {
      return revision;
   }

   public static String equippedBook() {
      return equippedBook;
   }

   public static int pointsTotal() {
      return enabled ? SkillTreeRules.pointsAt(level, bankedPoints) : 0;
   }

   public static int pointsUnspent() {
      return enabled && !equippedBook.isEmpty() ? Math.max(0, pointsTotal() - own().nodes().size()) : 0;
   }

   public static int bankedPoints() {
      return bankedPoints;
   }

   public static boolean inCombat() {
      return inCombat;
   }

   public static Set<String> milestones() {
      return milestones;
   }

   public static Set<String> openPages(String book) {
      return book != null && !book.isEmpty() ? openPages.getOrDefault(book, Set.of()) : Set.of();
   }

   public static List<SkillSlotRules.Slot> slotMap(String book, Predicate<String> pageOpen) {
      SkillBuild build = enabled && book != null ? ofBook(book) : SkillBuild.EMPTY;
      return SkillSlotRules.slots(book == null ? "" : book, build, pageOpen);
   }

   public static List<String> newlyAdded() {
      return newlyAdded;
   }

   public static List<String> consumeNewlyAdded() {
      List<String> out = newlyAdded;
      newlyAdded = List.of();
      return out;
   }

   @Nullable
   public static String lastRefusal() {
      return lastRefusal;
   }

   public static void clearRefusal() {
      lastRefusal = null;
   }

   static void onOwnerSync(SkillSyncPayload payload) {
      enabled = payload.enabled();
      revision = payload.revision();
      equippedBook = payload.equippedBook();
      level = payload.level();
      bankedPoints = payload.bankedPoints();
      inCombat = payload.inCombat();
      milestones = Set.copyOf(payload.milestones());
      Map<String, SkillBuild> books = new LinkedHashMap<>();

      for (Entry<String, List<String>> e : payload.books().entrySet()) {
         books.put(e.getKey(), new SkillBuild(e.getKey(), Set.copyOf(e.getValue())));
      }

      ownBooks = Collections.unmodifiableMap(books);
      Map<String, Set<String>> pages = new LinkedHashMap<>();

      for (Entry<String, List<String>> e : payload.openPages().entrySet()) {
         pages.put(e.getKey(), Set.copyOf(e.getValue()));
      }

      openPages = Collections.unmodifiableMap(pages);
      if (!payload.enabled()) {
         inCombat = false;
         newlyAdded = List.of();
         TRACKED_BUILDS.clear();
         CAST_BUILDS.clear();
         CUES.clear();
         CUE_SNAPSHOTS.clear();
         CUE_MIN_UNTIL.clear();
      } else if (!payload.newlyAdded().isEmpty()) {
         newlyAdded = List.copyOf(payload.newlyAdded());
      }

      if (payload.enabled() && !payload.retiredRefunds().isEmpty()) {
         SkillTreeNotices.notifyRetiredRefunds(payload.equippedBook(), payload.retiredRefunds());
      }

      lastRefusal = payload.refusal().isEmpty() ? null : payload.refusal();
   }

   static void onTrackerSync(SkillTrackerSyncPayload payload) {
      enabled = payload.enabled();
      int id = payload.entityId();
      if (!payload.enabled()) {
         TRACKED_BUILDS.remove(id);
         CAST_BUILDS.remove(id);
         CUES.remove(id);
         CUE_SNAPSHOTS.remove(id);
         CUE_MIN_UNTIL.remove(id);
      } else if (!payload.book().isEmpty() && !payload.nodes().isEmpty()) {
         TRACKED_BUILDS.put(id, new SkillBuild(payload.book(), Set.copyOf(payload.nodes())));
      } else {
         TRACKED_BUILDS.remove(id);
      }
   }

   static void onCastSync(SkillCastSyncPayload payload) {
      if (enabled) {
         LinkedHashMap<Integer, SkillBuild> map = CAST_BUILDS.computeIfAbsent(payload.casterId(), ignored -> new LinkedHashMap<>());
         map.remove(payload.castId());
         map.put(payload.castId(), payload.book().isEmpty() ? SkillBuild.EMPTY : new SkillBuild(payload.book(), Set.copyOf(payload.nodes())));

         while (map.size() > 16) {
            Iterator<Integer> it = map.keySet().iterator();
            if (!it.hasNext()) {
               break;
            }

            it.next();
            it.remove();
         }
      }
   }

   static void onCue(SkillCuePayload payload) {
      if (TRACE_MULTIPLAYER_QA && payload.cue().kind().equals("dial_ground")) {
         ClientLevel level = Minecraft.getInstance().level;
         BlockClover.LOGGER
            .info(
               "TwoPlayerQA ward packet: caster={} remove={} enabled={} lifetime={}..{} clientTick={}",
               new Object[]{
                  payload.casterId(), payload.remove(), enabled, payload.cue().from(), payload.cue().until(), level == null ? -1L : level.getGameTime()
               }
            );
      }

      if (enabled || payload.remove()) {
         int casterId = payload.casterId();
         CUE_SNAPSHOTS.remove(casterId);
         CUE_MIN_UNTIL.remove(casterId);
         if (payload.remove()) {
            List<SkillCueState> list = CUES.get(casterId);
            if (list != null) {
               list.remove(payload.cue());
               if (list.isEmpty()) {
                  CUES.remove(casterId);
               }
            }
         } else {
            List<SkillCueState> list = CUES.computeIfAbsent(casterId, ignored -> new ArrayList<>());
            if (!list.contains(payload.cue())) {
               while (list.size() >= 32) {
                  list.removeFirst();
               }

               list.add(payload.cue());
            }
         }
      }
   }

   static void clearAll() {
      ClientHiltWindup.clear();
      enabled = false;
      revision = 0;
      equippedBook = "";
      level = 0;
      bankedPoints = 0;
      inCombat = false;
      milestones = Set.of();
      ownBooks = Map.of();
      openPages = Map.of();
      newlyAdded = List.of();
      lastRefusal = null;
      TRACKED_BUILDS.clear();
      CAST_BUILDS.clear();
      CUES.clear();
      CUE_SNAPSHOTS.clear();
      CUE_MIN_UNTIL.clear();
   }

   public static Map<String, Integer> diagnosticSizes() {
      int castEntries = 0;

      for (Map<Integer, SkillBuild> m : CAST_BUILDS.values()) {
         castEntries += m.size();
      }

      int cueEntries = 0;

      for (List<SkillCueState> l : CUES.values()) {
         cueEntries += l.size();
      }

      Map<String, Integer> out = new LinkedHashMap<>();
      out.put("trackedBuilds", TRACKED_BUILDS.size());
      out.put("castBuildCasters", CAST_BUILDS.size());
      out.put("castBuildEntries", castEntries);
      out.put("cueCasters", CUES.size());
      out.put("cueEntries", cueEntries);
      return out;
   }
}
