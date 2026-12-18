package com.blockclover.scaling;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class GroupScalingRules {
   static final GroupScalingRules.Table TABLE = read();

   private GroupScalingRules() {
   }

   private static GroupScalingRules.Table read() {
      try {
         GroupScalingRules.Table var2;
         try (
            InputStream in = Objects.requireNonNull(GroupScalingRules.class.getResourceAsStream("/blockclover/group_scaling.json"));
            InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
         ) {
            var2 = (GroupScalingRules.Table)new Gson().fromJson(reader, GroupScalingRules.Table.class);
         }

         return var2;
      } catch (IOException var8) {
         throw new IllegalStateException("Cannot read NPC group scaling table", var8);
      }
   }

   static GroupScalingRules.Profile profile(String kit, String kind) {
      String name = TABLE.kitProfiles.getOrDefault(kit, kind);
      return TABLE.profiles.getOrDefault(name, TABLE.profiles.get("standard"));
   }

   static GroupScaling.Scale curve(GroupScalingRules.Profile profile, double players) {
      if (profile.hpPerPlayer == 0.0) {
         return GroupScaling.SOLO;
      } else {
         double extra = Math.clamp(players - 1.0, 0.0, (double)(TABLE.switchTicks.length - 1));
         int index = (int)Math.floor(extra + 1.0E-9);
         int switchTicks = TABLE.switchTicks[index];
         return new GroupScaling.Scale(
            1.0 + extra * profile.hpPerPlayer,
            1.0 + extra * profile.damagePerPlayer,
            1.0 + extra * profile.pacePerPlayer,
            switchTicks == 0 ? 1.0 : (double)TABLE.switchTicks[1] / switchTicks,
            switchTicks,
            TABLE.extraAttackers[index]
         );
      }
   }

   static double healthDamageFactor(double expected, double displayed) {
      return expected > displayed && displayed > 0.0 ? displayed / expected : 1.0;
   }

   @Nullable
   static Vec3 escape(Vec3 origin, double[] bearings, int count) {
      if (count < 2) {
         return null;
      } else {
         Arrays.sort(bearings, 0, count);
         double gap = 0.0;
         double heading = 0.0;

         for (int i = 0; i < count; i++) {
            double end = i + 1 == count ? bearings[0] + (Math.PI * 2) : bearings[i + 1];
            if (end - bearings[i] > gap) {
               gap = end - bearings[i];
               heading = bearings[i] + gap / 2.0;
            }
         }

         return (Math.PI * 2) - gap < Math.toRadians(TABLE.surroundAngle) ? null : origin.add(3.0 * Math.cos(heading), 0.0, 3.0 * Math.sin(heading));
      }
   }

   static final class Headcount {
      private double players;
      private int observed;
      private long last;
      private long fallingSince;

      double update(int present, long tick) {
         int next = Math.clamp((long)present, 1, GroupScalingRules.TABLE.switchTicks.length);
         if (this.players == 0.0) {
            this.players = next;
         }

         if (next != this.observed) {
            this.fallingSince = tick;
         }

         if (next > this.players) {
            this.players = Math.min((double)next, this.players + GroupScalingRules.TABLE.risePerTick * (tick - this.last));
         } else if (next < this.players) {
            long elapsed = Math.max(0L, tick - Math.max(this.last, this.fallingSince + GroupScalingRules.TABLE.leaveGraceTicks - 1L));
            this.players = Math.max((double)next, this.players - GroupScalingRules.TABLE.fallPerTick * elapsed);
         }

         this.last = tick;
         this.observed = next;
         return this.players;
      }

      double restore(GroupScalingRules.Profile profile, double savedHealthModifier, long tick) {
         this.players = Math.clamp(1.0 + savedHealthModifier / profile.hpPerPlayer, 1.0, (double)GroupScalingRules.TABLE.switchTicks.length);
         this.observed = (int)Math.ceil(this.players);
         this.fallingSince = this.last = tick;
         return this.players;
      }
   }

   public record Profile(double hpPerPlayer, double damagePerPlayer, double pacePerPlayer) {
   }

   record Table(
      Map<String, GroupScalingRules.Profile> profiles,
      Map<String, String> kitProfiles,
      int[] switchTicks,
      int[] extraAttackers,
      int radiusBlocks,
      int surroundRadius,
      int surroundAngle,
      int leaveGraceTicks,
      int publicContactTicks,
      double risePerTick,
      double fallPerTick,
      PartyLevelRules.Terms party
   ) {
   }
}
