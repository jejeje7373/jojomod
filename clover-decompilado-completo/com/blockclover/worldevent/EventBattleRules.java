package com.blockclover.worldevent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

public final class EventBattleRules {
   public static final List<String> KINDS = List.of("hold_point", "witch_raid", "herd_break", "road_relief");
   public static final int SITE_RADIUS = 44;
   public static final int RAID_RADIUS = 64;
   public static final int RAID_CAP = 10;
   public static final int POINT_RADIUS = 7;
   public static final int CAPTURE_SECONDS = 15;
   public static final int DEATH_WINDOW = 90;
   public static final int MAX_CASUALTIES_PER_PLAYER = 2;
   public static final int BREACH_SECONDS = 18;
   private final String kind;
   private final Deque<EventBattleRules.Casualty> fallen = new ArrayDeque<>();
   private int age;
   private int wave;
   private int quota;
   private int completed;
   private int capture;
   private int breach;
   private int saved;
   private int deathLimit = 3;
   private boolean failed;
   private boolean won;

   public EventBattleRules(String kind) {
      if (!KINDS.contains(kind)) {
         throw new IllegalArgumentException("Unknown public event " + kind);
      } else {
         this.kind = kind;
      }
   }

   public int waves() {
      String var1 = this.kind;

      return switch (var1) {
         case "hold_point", "witch_raid" -> 3;
         case "herd_break" -> 2;
         default -> 1;
      };
   }

   public static int waveSize(int nearby, int wave) {
      return Math.min(23, 1 + (int)Math.ceil(1.8 * Math.sqrt(Math.max(1, nearby))) + wave);
   }

   public static int liveCap(int nearby) {
      return nearby >= 3 ? 10 : Math.max(0, nearby) * GroundFormation.size(1);
   }

   public static int liveCap(String kind, int nearby) {
      return kind.equals("witch_raid") ? 10 : liveCap(nearby);
   }

   static int raidQuota(int nearby, int wave) {
      int locals = nearby <= 1 ? 5 : (nearby == 2 ? 8 : 9);
      return Math.max(locals + wave - 1, waveSize(nearby, wave));
   }

   public String kit(int slot, int medianLevel) {
      if (!this.kind.equals("herd_break")) {
         if (this.kind.equals("witch_raid")) {
            return "bandit";
         } else if (this.wave >= 2 && slot == this.quota - 1) {
            return "bandit_leader";
         } else if (medianLevel >= 4 && (slot & 3) == 2) {
            return "road_mage_gale";
         } else {
            return slot % 3 == 1 ? "road_hunter" : "bandit";
         }
      } else {
         return this.wave == this.waves() && slot == this.quota - 1 ? "boar_matriarch" : "boar";
      }
   }

   int groundKitSlot(int localSlot, int live, boolean finalClaimed) {
      return !finalClaimed && this.remaining() == live + 1 ? this.quota - 1 : Math.min(localSlot, this.quota - 2);
   }

   public boolean fighting() {
      return this.wave > 0 && this.completed < this.quota && !this.won && !this.failed;
   }

   public boolean finished() {
      return this.won || this.failed;
   }

   public int remaining() {
      return Math.max(0, this.quota - this.completed);
   }

   public void defeat() {
      if (this.fighting()) {
         this.completed++;
      }
   }

   public void chartPoint() {
      if (!this.failed && !this.won && this.kind.equals("hold_point") && this.capture < 15) {
         this.capture++;
      }
   }

   public void rescueSack() {
      if (!this.won && !this.failed) {
         if (this.salvage() && this.saved < 3) {
            this.saved++;
         }

         if (this.saved == 3) {
            this.won = true;
         }
      }
   }

   public void casualty() {
      this.casualty(null);
   }

   public boolean casualty(UUID victim) {
      if (!this.won && !this.failed && this.kind.equals("witch_raid")) {
         if (victim != null) {
            int prior = 0;

            for (EventBattleRules.Casualty c : this.fallen) {
               if (victim.equals(c.victim())) {
                  prior++;
               }
            }

            if (prior >= 2) {
               return false;
            }
         }

         this.fallen.addLast(new EventBattleRules.Casualty(this.age, victim));
         if (this.fallen.size() >= this.deathLimit) {
            this.failed = true;
         }

         return true;
      } else {
         return false;
      }
   }

   private boolean salvage() {
      return this.kind.equals("road_relief") && this.wave == this.waves() && this.completed >= this.quota;
   }

   public void second(int nearby, int defendersAtPoint, int invadersAtPoint) {
      this.second(nearby, defendersAtPoint, invadersAtPoint, GroundFormation.size(nearby));
   }

   public void second(int nearby, int defendersAtPoint, int invadersAtPoint, int groundDemand) {
      if (!this.won && !this.failed) {
         this.age++;

         while (!this.fallen.isEmpty() && this.age - this.fallen.getFirst().at() >= 90) {
            this.fallen.removeFirst();
         }

         if (nearby > 0 && this.kind.equals("witch_raid")) {
            this.deathLimit = Math.max(this.deathLimit, 2 + (int)Math.ceil(nearby * 0.4));
         }

         if (this.age >= this.duration()) {
            this.failed = true;
         } else {
            if (this.kind.equals("hold_point") && this.capture < 15) {
               this.capture = Math.clamp((long)(this.capture + (invadersAtPoint > 0 ? -1 : (defendersAtPoint > 0 ? 1 : 0))), 0, 15);
               if (this.capture < 15) {
                  return;
               }
            }

            if (this.kind.equals("hold_point") || this.kind.equals("herd_break")) {
               this.breach = Math.clamp((long)(this.breach + (invadersAtPoint > 0 && defendersAtPoint == 0 ? 1 : -1)), 0, 18);
               if (this.breach >= 18) {
                  this.failed = true;
                  return;
               }
            }

            if (this.completed >= this.quota && !this.salvage()) {
               if (this.wave == this.waves()) {
                  this.won = true;
               } else if (nearby > 0) {
                  this.wave++;
                  this.quota = this.kind.equals("witch_raid")
                     ? raidQuota(nearby, this.wave)
                     : Math.max(waveSize(nearby, this.wave), Math.min(23, groundDemand + this.wave - 1));
                  this.completed = 0;
                  this.deathLimit = Math.max(this.deathLimit, 2 + (int)Math.ceil(nearby * 0.4));
               }
            }
         }
      }
   }

   private int duration() {
      return this.kind.equals("witch_raid") ? 420 : 300;
   }

   public EventBattleRules.View view() {
      boolean capturing = this.kind.equals("hold_point") && this.capture < 15;
      String var3 = this.kind;

      String phase = switch (var3) {
         case "hold_point" -> capturing ? "capture" : "defend";
         case "witch_raid" -> this.wave < 3 ? "repel" : "rout";
         case "herd_break" -> "intercept";
         default -> this.salvage() ? "salvage" : "thieves";
      };
      return new EventBattleRules.View(
         this.failed ? "failed" : (this.won ? "complete" : phase),
         capturing ? this.capture : (this.salvage() ? this.saved : this.completed),
         capturing ? 15 : (this.salvage() ? 3 : this.quota),
         this.fallen.size(),
         this.deathLimit,
         Math.max(0, this.duration() - this.age),
         this.won || this.failed,
         this.won,
         this.wave,
         this.waves(),
         this.breach
      );
   }

   private record Casualty(int at, UUID victim) {
   }

   public record View(
      String phase, int progress, int goal, int deaths, int limit, int secondsLeft, boolean finished, boolean won, int wave, int waves, int breach
   ) {
   }
}
