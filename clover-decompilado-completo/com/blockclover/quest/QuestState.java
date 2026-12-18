package com.blockclover.quest;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class QuestState {
   public int schema;
   public int seed;
   public int day;
   public int hour;
   public int month;
   public int monthStartDay;
   public String place = "";
   public int level = 1;
   public long xp;
   public boolean held;
   public long xpEarned;
   public long xpPaced;
   public int minutes;
   @Nullable
   public QuestState.Snapshot monthStart;
   public Map<String, QuestState.PartEnd> partEnd = new LinkedHashMap<>();
   public Map<String, QuestState.Progress> quests = new LinkedHashMap<>();
   @Nullable
   public Set<String> contentIntroduced;
   public Map<String, Boolean> flags = new LinkedHashMap<>();
   public Map<String, Integer> trust = new LinkedHashMap<>();
   public List<String> items = new ArrayList<>();
   public Map<String, Boolean> visited = new LinkedHashMap<>();
   public Map<String, Integer> basket = new LinkedHashMap<>();
   public int drillDay;
   public double drillUsed;
   public Map<String, Map<Integer, Integer>> drillHits = new LinkedHashMap<>();
   public int rollDay;
   public int eventDay;
   public int errandDay;
   public int errandPaidDay;
   public int errandPaid;
   public List<Integer> gatesCleared = new ArrayList<>();
   public boolean journalOpened;
   @Nullable
   public String tracked;
   public boolean waitDetour;
   @Nullable
   public String trainingSide;
   public boolean guidanceInitialized;
   public int tokenSeq;
   @Nullable
   public QuestState.Montage montage;
   public boolean chapterDone;
   public long roadPersonalTicks = -1L;
   public long roadClockStart = -1L;
   public long roadLastClock = -1L;
   public long roadLastGameTick = -1L;
   public long roadClock;
   public long roadDayTwoStart = -1L;
   public long roadArrival = -1L;
   public boolean started;
   public boolean untracked;
   public long worldDay = -1L;
   public boolean sleptAhead;
   public List<String> cutscenes = new ArrayList<>();
   public int roadCargoReserved;
   public int roadCargoCollected;
   public int roadMeatDropped;
   public int roadMeatCollected;
   transient QuestRelease release = QuestRelease.OPEN;
   @Nullable
   public transient QuestState.Session session;
   public transient List<QuestState.Notice> notices = new ArrayList<>();
   private static final Gson GSON = new Gson();

   public JsonObject toJson() {
      return GSON.toJsonTree(this).getAsJsonObject();
   }

   public static QuestState fromJson(JsonObject json) {
      QuestState state = (QuestState)GSON.fromJson(json, QuestState.class);

      for (Entry<String, JsonElement> e : new QuestState().toJson().entrySet()) {
         if (!e.getValue().isJsonNull() && json.has(e.getKey()) && json.get(e.getKey()).isJsonNull()) {
            JsonObject fixed = json.deepCopy();
            fixed.add(e.getKey(), e.getValue());
            return fromJson(fixed);
         }
      }

      return state;
   }

   public QuestState copy() {
      QuestState copy = fromJson(this.toJson());
      copy.session = this.session;
      copy.release = this.release;
      return copy;
   }

   public record Montage(String month, String card, long xp, int levels, int points, int days, int minutes) {
   }

   public record Notice(
      String kind, @Nullable String key, @Nullable String quest, @Nullable String step, @Nullable String month, @Nullable String source, long amount, int level
   ) {
      public String trace() {
         return String.join(
            "|", this.kind, s(this.key), s(this.quest), s(this.step), s(this.month), s(this.source), Long.toString(this.amount), Integer.toString(this.level)
         );
      }

      private static String s(@Nullable String value) {
         return value == null ? "" : value;
      }
   }

   public record PartEnd(int level, long xp, boolean held, long xpEarned, int day, int minutes) {
   }

   public static final class Progress {
      public String status = "active";
      @Nullable
      public String resumeAfter;
      public int step;
      public int count;
      @Nullable
      public Set<String> contentPassed;
      public int stepDay;
      public int startDay = -1;
      public int declinedMonth = -1;
      public boolean opened;
      public int completions;
      public int roadBits;
      public int entryLevel;
      public boolean paid;
      public long roadPaidXp;
      public float sellerHealth = 38.0F;
      public int routeIndex;
      public float checkpointHealth = 38.0F;
      public float checkpointTravelerHealth;
      public int checkpointStep = -1;
      public boolean retryEscort;

      public int startDay() {
         return this.startDay >= 0 ? this.startDay : this.stepDay;
      }

      public boolean active() {
         return this.status.equals("active");
      }
   }

   public static final class Session {
      public int token;
      public String npc;
      public String dialogue;
      public String node;
      @Nullable
      public String quest;
      public int stepIndex;
      public boolean trainingOffer;
      @Nullable
      public UUID entity;
   }

   public record Snapshot(long xpEarned, int level, int day, int minutes) {
   }
}
