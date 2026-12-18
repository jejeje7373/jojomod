package com.blockclover.quest;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class QuestData {
   public int schema;
   public String id;
   public String title;
   public QuestData.Start start;
   public QuestData.Rules rules;
   public Map<String, String> ui = Map.of();
   public List<QuestData.Part> parts = List.of();
   public List<QuestData.Month> months = List.of();
   public List<QuestData.Period> periods = List.of();
   public List<QuestData.Place> places = List.of();
   public List<QuestData.Npc> npcs = List.of();
   public List<QuestData.Enemy> enemies = List.of();
   public List<QuestData.LockedMove> lockedMoves = List.of();
   public List<QuestData.Drill> drills = List.of();
   public List<QuestData.Crop> crops = List.of();
   public List<QuestData.Dish> dishes = List.of();
   public List<QuestData.Named> items = List.of();
   public List<QuestData.Quest> quests = List.of();
   private final transient Map<String, List<QuestData.StepPosition>> stepsByType = new HashMap<>();
   public Map<String, QuestData.Dialogue> dialogues = new LinkedHashMap<>();
   public Map<String, String> lang = new LinkedHashMap<>();

   public static QuestData of(JsonObject json) {
      QuestData data = (QuestData)new Gson().fromJson(json, QuestData.class);

      for (QuestData.Quest quest : data.quests) {
         for (int i = 0; i < quest.steps.size(); i++) {
            QuestData.Step step = quest.steps.get(i);
            data.stepsByType.computeIfAbsent(step.type, ignored -> new ArrayList<>()).add(new QuestData.StepPosition(quest.id, i));
         }
      }

      return data;
   }

   public boolean hasActiveStep(QuestState state, String type) {
      for (QuestData.StepPosition position : this.stepsByType.getOrDefault(type, List.of())) {
         QuestState.Progress progress = state.quests.get(position.quest());
         if (progress != null && progress.step == position.index() && QuestRules.isActive(state, position.quest())) {
            return true;
         }
      }

      return false;
   }

   @Nullable
   private static <T> T find(List<T> list, Function<T, String> id, @Nullable String want) {
      for (T t : list) {
         if (id.apply(t).equals(want)) {
            return t;
         }
      }

      return null;
   }

   @Nullable
   public QuestData.Quest quest(@Nullable String id) {
      return find(this.quests, q -> q.id, id);
   }

   @Nullable
   public QuestData.Place place(@Nullable String id) {
      return find(this.places, p -> p.id, id);
   }

   @Nullable
   public QuestData.Npc npc(@Nullable String id) {
      return find(this.npcs, n -> n.id, id);
   }

   @Nullable
   public QuestData.Enemy enemy(@Nullable String id) {
      return find(this.enemies, e -> e.id, id);
   }

   @Nullable
   public QuestData.Drill drill(@Nullable String id) {
      return find(this.drills, d -> d.id, id);
   }

   @Nullable
   public QuestData.Dish dish(@Nullable String id) {
      return find(this.dishes, x -> x.id, id);
   }

   @Nullable
   public QuestData.Crop crop(@Nullable String id) {
      return find(this.crops, c -> c.id, id);
   }

   @Nullable
   public QuestData.Named item(@Nullable String id) {
      return find(this.items, i -> i.id, id);
   }

   @Nullable
   public QuestData.LockedMove lockedMove(@Nullable String id) {
      return find(this.lockedMoves, m -> m.id, id);
   }

   public List<String> pages(String quest) {
      return this.lockedMoves.stream().filter(m -> quest.equals(m.unlocks)).map(m -> m.id).toList();
   }

   public int month(@Nullable String id) {
      for (int i = 0; i < this.months.size(); i++) {
         if (this.months.get(i).id.equals(id)) {
            return i;
         }
      }

      return -1;
   }

   public int part(@Nullable String id) {
      for (int i = 0; i < this.parts.size(); i++) {
         if (this.parts.get(i).id.equals(id)) {
            return i;
         }
      }

      return -1;
   }

   public static final class Action {
      public String type;
      @Nullable
      public String flag;
      @Nullable
      public String quest;
      @Nullable
      public String npc;
      @Nullable
      public String item;
      public int add;
   }

   public static final class Alt {
      @SerializedName("if")
      public List<QuestData.Condition> conditions;
      public String text;
   }

   public static final class Condition {
      public String type;
      @Nullable
      public String flag;
      @Nullable
      public String quest;
      @Nullable
      public String npc;
      @Nullable
      public String month;
      public int value;
   }

   public static final class Crop {
      public String stockTitle;
      public String id;
      public String name;
      public String field;
      public String hint;
   }

   public static final class Cutscene {
      public String id;
      public String title;
      public String why;
      public int seconds;
      public boolean existing;
      @Nullable
      public String at;
   }

   public static final class Dialogue {
      public String start;
      public Map<String, QuestData.Node> nodes = new LinkedHashMap<>();
   }

   public static final class Dish {
      public String id;
      public String name;
      public Map<String, Integer> needs;
   }

   public static final class Drill {
      public String id;
      public String name;
      public String place;
      public double enemies;
      public boolean daily;
      public int minutes;
   }

   public static final class Enemy {
      public String id;
      public String name;
      public String kind;
      public List<Integer> levels;
   }

   public static final class ErrandRules {
      public int perDay;
      public int paidPerDay;
      public boolean keepHuntsWhenBoardFull;
   }

   public static final class EventRules {
      public double chancePerDay;
      public String fromPart;
   }

   public static final class LockedMove {
      public String id;
      public String unlocks;
   }

   public static final class Month {
      public String id;
      public String name;
      public String part;
      public String closesOn;
      public String montage;
      @Nullable
      public QuestData.Cutscene cutscene;
   }

   public static final class Named {
      public String id;
      public String name;
   }

   public static final class Node {
      public String speaker;
      public String text;
      @Nullable
      public List<QuestData.Alt> alt;
      @Nullable
      public String next;
      @Nullable
      public List<QuestData.Reply> replies;
   }

   public static final class Npc {
      public String id;
      public String name;
      public String preset;
      public String home;
      @Nullable
      public List<String> windows;
      public String hint;
      @Nullable
      public String idle;
   }

   public static final class Part {
      public String id;
      public String title;
      @Nullable
      public String closesOn;
   }

   public static final class Period {
      public String id;
      public int from;
      public int to;
      public String name;
      public String when;
   }

   public static final class Place {
      public String id;
      public String name;
      public double x;
      public double z;
      public boolean explore;
      public boolean dungeon;
      public boolean proposed;
   }

   public static final class Quest {
      public String id;
      public String kind;
      public String month;
      public String title;
      public String summary;
      @Nullable
      public String giver;
      @Nullable
      public List<String> prereq;
      @Nullable
      public String beforeCompletion;
      @Nullable
      public String offerThroughMonth;
      public QuestData.Reward reward;
      @Nullable
      public String roadFlag;
      @Nullable
      public String roadPay;
      public int roadDay;
      public int examLevel;
      @Nullable
      public String roadGateStep;
      public boolean roadKillXp;
      @Nullable
      public String hint;
      public int suggestedLevel;
      public int minLevel;
      @Nullable
      public QuestData.Trigger trigger;
      @Nullable
      public List<String> months;
      @Nullable
      public String window;
      public List<QuestData.Step> steps;

      public List<String> prereqs() {
         return this.prereq == null ? List.of() : this.prereq;
      }

      public boolean combatJob() {
         return this.steps.stream().anyMatch(step -> "kill".equals(step.type) || "road_fight".equals(step.type) || "field_deed".equals(step.type));
      }

      public boolean errand() {
         return this.kind.equals("errand");
      }

      public boolean repeats() {
         return this.errand();
      }
   }

   public static final class Reply {
      public boolean decline;
      public String text;
      @SerializedName("if")
      @Nullable
      public List<QuestData.Condition> conditions;
      @SerializedName("do")
      @Nullable
      public List<QuestData.Action> actions;
      @Nullable
      public String next;
   }

   public static final class Reward {
      public double enemies;
      @Nullable
      public Map<String, Integer> trust;
      @Nullable
      public List<String> items;
      @Nullable
      public String gift;
   }

   public record RoadFoe(String kit, String role, int offset, int min, int max, double x, double y, double z, @Nullable String flag) {
   }

   public record RoadPause(int node, double seconds, String line) {
   }

   public static final class Rules {
      public int monthMinDays;
      public boolean guidedTraining;
      public int gateLevel;
      public QuestData.EventRules events;
      public QuestData.SleepRules sleep;
      public QuestData.ErrandRules errands;
      public String endPlace;
   }

   public static final class SleepRules {
      public String place;
      public String from;
      public int wakeHour;
   }

   public static final class Start {
      public String place;
      public String month;
      public int day;
      public int hour;
      public int level;
   }

   public static final class Step {
      public String id;
      public String type;
      public String text;
      @Nullable
      public List<QuestData.Alt> alt;
      @Nullable
      public String place;
      @Nullable
      public String anchor;
      @Nullable
      public String skipFlag;
      @Nullable
      public String npc;
      @Nullable
      public String dialogue;
      public boolean leaveAfterTalk;
      @Nullable
      public String deed;
      public boolean bankable;
      @Nullable
      public String creditAnchor;
      public double creditRadius;
      public List<String> landmarks = List.of();
      @Nullable
      public String respawnPlace;
      @Nullable
      public String window;
      @Nullable
      public String dish;
      @Nullable
      public String crop;
      @Nullable
      public String field;
      @Nullable
      public String enemy;
      @Nullable
      public String heldHint;
      public boolean ownerFight;
      @Nullable
      public String ownerFightFromMonth;
      public List<String> fighterKits = List.of();
      public List<String> fighterRoles = List.of();
      @Nullable
      public String fighterKitsFromMonth;
      public double retreatHealth;
      public double yieldHealth;
      public boolean oneAtATime;
      @Nullable
      public String opponentName;
      public List<QuestData.RoadFoe> roster = List.of();
      public List<List<Double>> route = List.of();
      public List<List<Double>> guidePath = List.of();
      public List<QuestData.RoadPause> pauses = List.of();
      public boolean roadCargo;
      public int meatGoal;
      public boolean pay;
      @Nullable
      public String flag;
      @Nullable
      public String line;
      @Nullable
      public String lineSpeaker;
      public int ticks;
      public int thoughtAt;
      public int turnAt;
      @Nullable
      public List<Integer> levels;
      @Nullable
      public String item;
      public double dropChance = 1.0;
      @Nullable
      public Map<String, Integer> takes;
      @Nullable
      public Map<String, Integer> gives;
      public List<String> keepsakes = List.of();
      @Nullable
      public String drill;
      public boolean mana;
      public int count;
      public int level;
      public int minutes;
      @Nullable
      public QuestData.Waypoint waypoint;
      @Nullable
      public QuestData.Cutscene cutscene;

      public int of() {
         return this.count > 0 ? this.count : 1;
      }

      public List<String> fighterKits(QuestData data, int month) {
         return this.fighterKitsFromMonth != null && month < data.month(this.fighterKitsFromMonth) ? List.of() : this.fighterKits;
      }

      public boolean privateHunt(QuestData data, int month) {
         if (!this.ownerFight && this.ownerFightFromMonth != null) {
            int first = data.month(this.ownerFightFromMonth);
            return first >= 0 && month >= first;
         } else {
            return this.ownerFight;
         }
      }

      public boolean remembersHuntSlots(QuestData data, int month) {
         return "kill".equals(this.type)
            && this.item == null
            && this.of() <= 32
            && (this.privateHunt(data, month) || this.retreatHealth > 0.0 || !this.fighterKits(data, month).isEmpty());
      }

      public int displayGoal() {
         if (this.taken().size() == 1) {
            return this.taken().values().iterator().next();
         } else {
            return this.meatGoal > 0 && this.id.equals("resumeHunt") ? this.meatGoal : this.of();
         }
      }

      public Map<String, Integer> taken() {
         return this.takes == null ? Map.of() : this.takes;
      }

      public Map<String, Integer> given() {
         return this.gives == null ? Map.of() : this.gives;
      }

      @Nullable
      public String feeder() {
         return this.type.equals("eat") && this.waypoint != null ? this.waypoint.npc : null;
      }
   }

   private record StepPosition(String quest, int index) {
   }

   public static final class Trigger {
      public String type;
      @Nullable
      public String place;
      @Nullable
      public String anchor;
      @Nullable
      public String window;
      @Nullable
      public String npc;
      @Nullable
      public String dialogue;
      @Nullable
      public String hint;
   }

   public static final class Waypoint {
      @Nullable
      public String place;
      @Nullable
      public String anchor;
      @Nullable
      public String npc;
      @Nullable
      public String hint;
   }
}
