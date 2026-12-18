package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.HealthCombatActivity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class MimosaSkillQaVariants {
   private final int index = Integer.getInteger("blockclover.qa.variant", -1);
   private final List<Husk> extras = new ArrayList<>();
   private final Map<BlockPos, BlockState> wall = new LinkedHashMap<>();
   private final Map<String, MimosaSkillQaVariants.Sample> controls = new LinkedHashMap<>();
   private final Map<String, MimosaSkillQaVariants.Sample> purchases = new LinkedHashMap<>();
   private Vec3 center = Vec3.ZERO;
   private double playerHp;
   private double patientHp;
   private double targetHp;
   private double lastWallHp;
   private double wallHpAt20;
   private double wallGain20To30;
   private int wallHealTicks;
   private long start;
   private boolean cueSeen;
   private boolean oppositeLearned;
   private int crossings;

   static boolean quiet(String node, int index) {
      return switch (node) {
         case "close_enough", "find_the_patient", "root_after_rain" -> index == 1;
         case "briar_mouth" -> index == 4;
         default -> false;
      };
   }

   boolean negative(String node) {
      return quiet(node, this.index);
   }

   boolean active(String node) {
      return this.branch(node) != null;
   }

   @Nullable
   static String branch(String node, int index) {
      return switch (node) {
         case "first_petal" -> index == 0 ? "self" : null;
         case "one_patient" -> index == 0 ? "self" : (index == 2 ? "compare" : null);
         case "close_enough", "find_the_patient" -> index == 1 ? "wall" : null;
         case "root_after_rain" -> index == 1 ? "unprimed" : null;
         case "briar_mouth" -> {
            switch (index) {
               case 1:
                  yield "three";
               case 2:
                  yield "four";
               case 3:
                  yield "crossing";
               case 4:
                  yield "miss";
               case 5:
                  yield "compare";
               default:
                  yield null;
            }
         }
         default -> null;
      };
   }

   @Nullable
   String branch(String node) {
      return branch(node, this.index);
   }

   String folder(String node) {
      String slug = this.branch(node);
      return slug == null ? node : node + "-" + slug;
   }

   int captureTick(String node) {
      if (!this.active(node)) {
         return -1;
      } else {
         List<Integer> moments = SkillTreeScenario.reviewMoments("mimosa", node);
         if (this.index >= moments.size()) {
            throw new IllegalStateException("No reviewed moment for " + node + " branch " + this.index);
         } else {
            return moments.get(this.index);
         }
      }
   }

   @Nullable
   String controlKeystone(String node) {
      if (this.index == 5 && node.equals("briar_mouth")) {
         return "one_patient";
      } else {
         return this.index == 2 && node.equals("one_patient") ? "briar_mouth" : null;
      }
   }

   void reset(ServerLevel level) {
      for (Husk husk : this.extras) {
         CloverMimosaCombat.clearForQa(husk);
         husk.discard();
      }

      this.extras.clear();
      this.wall.forEach(level::setBlockAndUpdate);
      this.wall.clear();
      this.cueSeen = false;
      this.crossings = 0;
   }

   static void clearSavedWall(ServerPlayer player) {
      ServerLevel level = player.level();
      BlockPos base = BlockPos.containing(player.position().add(0.0, 0.0, 2.0));
      if (level.getBlockState(base).is(Blocks.COBBLESTONE_WALL) && level.getBlockState(base.above()).is(Blocks.COBBLESTONE)) {
         level.removeBlock(base.above(), false);
         level.removeBlock(base, false);
      }
   }

   void prepare(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, String node, boolean taken) {
      if (this.active(node)) {
         Vec3 feet = player.position();
         this.center = feet.add(0.0, 0.0, 5.0);
         if (this.measuresSelfHeal(node)) {
            player.setHealth(player.getMaxHealth() * 0.35F);
            player.getFoodData().setFoodLevel(17);
            HealthCombatActivity.pursued(player);
         }

         switch (node) {
            case "first_petal":
            case "one_patient":
               if (this.index == 0) {
                  if (ally != null) {
                     position(ally, feet.add(5.0, 0.0, 3.0), player);
                  }

                  if (node.equals("first_petal")) {
                     player.teleportTo(player.level(), feet.x, feet.y, feet.z, Set.of(), 0.0F, 80.0F, true);
                  }
               }
               break;
            case "close_enough":
            case "find_the_patient":
               if (ally == null) {
                  throw new IllegalStateException("The wall branch needs a living patient");
               }

               position(ally, feet.add(0.0, 0.0, 4.0), player);
               BlockPos base = BlockPos.containing(feet.add(0.0, 0.0, 2.0));

               for (int y = 0; y < 2; y++) {
                  BlockPos pos = base.above(y);
                  this.wall.put(pos, player.level().getBlockState(pos));
                  player.level().setBlockAndUpdate(pos, (y == 0 ? Blocks.COBBLESTONE_WALL : Blocks.COBBLESTONE).defaultBlockState());
               }

               if (SpellClip.sees(player, ally)) {
                  throw new IllegalStateException("The wall did not cover the patient");
               }
               break;
            case "briar_mouth":
               this.stageTruth(player, target);
         }

         this.playerHp = player.getHealth();
         this.patientHp = ally == null ? 0.0 : ally.getHealth();
         this.targetHp = target.getHealth();
         String other = this.controlKeystone(node);
         this.oppositeLearned = other != null && CloverSkills.of(player).active(other);
         if (other != null && (this.oppositeLearned == taken || CloverSkills.of(player).active(node) != taken)) {
            throw new IllegalStateException("Opposing keystones were not equipped on the respective halves");
         }
      }
   }

   private boolean measuresSelfHeal(String node) {
      return node.equals("close_enough") || node.equals("find_the_patient") || this.index == 0 && (node.equals("first_petal") || node.equals("one_patient"));
   }

   void castStarted(ServerPlayer player) {
      if (!this.wall.isEmpty()) {
         this.playerHp = player.getHealth();
         this.lastWallHp = this.playerHp;
         this.wallHpAt20 = this.wallGain20To30 = Double.NaN;
         this.wallHealTicks = 0;
      }
   }

   private static void position(LivingEntity entity, Vec3 pos, ServerPlayer caster) {
      Vec3 toward = caster.position().subtract(pos);
      float yaw = (float)Math.toDegrees(Math.atan2(-toward.x, toward.z));
      entity.snapTo(pos.x, pos.y, pos.z, yaw, 0.0F);
      entity.setYHeadRot(yaw);
      entity.setYBodyRot(yaw);
      entity.setDeltaMovement(Vec3.ZERO);
   }

   // $VF: One or more variable merging failures!
   // $VF: Could not properly define all variable types!
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private void stageTruth(ServerPlayer player, LivingEntity target) {
      if (this.index == 4) {
         position(target, this.center.add(4.5, 0.0, 0.0), player);
      } else {
         position(target, this.center, player);
         if (this.index != 5) {
            <unknown> var10000;
            for (Vec3 offset : var10000_1) {
               Husk husk = (Husk)EntityTypes.HUSK.create(player.level(), EntitySpawnReason.COMMAND);
               if (husk == null) {
                  throw new IllegalStateException("Could not spawn crowd husk");
               }

               husk.setNoAi(true);
               husk.setPersistenceRequired();
               AttributeInstance maxHp = husk.getAttribute(Attributes.MAX_HEALTH);
               if (maxHp == null) {
                  throw new IllegalStateException("Crowd husk has no health attribute");
               }

               maxHp.setBaseValue(200.0);
               husk.setHealth(200.0F);
               position(husk, this.center.add(offset), player);
               player.level().addFreshEntity(husk);
               this.extras.add(husk);
            }
         }
      }
   }

   boolean tick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, String node, long elapsed) {
      if (!this.active(node)) {
         return false;
      } else {
         this.start = player.level().getGameTime() - elapsed;
         this.cueSeen = this.cueSeen | ClientSkills.cues(player.getId()).stream().anyMatch(cue -> cue.kind().equals(node));
         if (this.measuresSelfHeal(node)) {
            HealthCombatActivity.pursued(player);
         }

         if (!this.wall.isEmpty()) {
            double hp = player.getHealth();
            if (elapsed > 20L && elapsed <= 30L && hp > this.lastWallHp) {
               this.wallHealTicks++;
            }

            this.lastWallHp = hp;
            if (elapsed == 20L) {
               this.wallHpAt20 = hp;
            }

            if (elapsed == 30L) {
               this.wallGain20To30 = hp - this.wallHpAt20;
            }
         }

         if (node.equals("briar_mouth") && this.index == 3) {
            if (elapsed == 36L) {
               position((LivingEntity)this.extras.get(0), this.center.add(-4.5, 0.0, 0.0), player);
               this.crossings++;
            }

            if (elapsed == 37L) {
               position((LivingEntity)this.extras.get(1), this.center.add(1.7, 0.0, 0.9), player);
               this.crossings++;
            }

            if (elapsed == 39L) {
               position((LivingEntity)this.extras.get(2), this.center.add(0.3, 0.0, -2.75), player);
               this.crossings++;
            }
         }

         if (node.equals("first_petal") && elapsed == 11L) {
            player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), 0.0F, 12.0F, true);
            player.setYBodyRot(0.0F);
            player.setYHeadRot(0.0F);
         }

         return !node.equals("briar_mouth");
      }
   }

   void freeze(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, String node, boolean taken) {
      if (this.active(node)) {
         String move = switch (node) {
            case "first_petal" -> "mimosa_flowerbud_shot";
            case "briar_mouth", "root_after_rain" -> "mimosa_flower_of_truth";
            default -> "mimosa_healing_flower_touch";
         };
         ClientMimosaEffects.Events events = ClientMimosaEffects.events(player.getId(), this.start, move);
         CloverMimosaEventPayload heal = events.last(node.equals("first_petal") ? "field_heal" : "heal");

         boolean castSeen = switch (move) {
            case "mimosa_flowerbud_shot" -> events.last("field_open") != null;
            case "mimosa_flower_of_truth" -> events.last("miss") != null || !events.all("sprout_bloom").isEmpty();
            case "mimosa_magic_flower_guidepost" -> events.last("outline") != null && events.last("pulse") != null;
            default -> heal != null;
         };
         double[] damage = new double[1 + this.extras.size()];
         damage[0] = this.targetHp - target.getHealth();

         for (int i = 0; i < this.extras.size(); i++) {
            damage[i + 1] = 200.0F - this.extras.get(i).getHealth();
         }

         List<CloverMimosaEventPayload> blooms = events.all("sprout_bloom");
         int bonus = (int)blooms.stream().filter(b -> b.value() != 0).count();
         boolean blocked = !this.wall.isEmpty() && ally != null && !SpellClip.sees(player, ally);
         double sampledHp = blocked ? this.lastWallHp : player.getHealth();
         MimosaSkillQaVariants.Sample sample = new MimosaSkillQaVariants.Sample(
            sampledHp - this.playerHp,
            ally == null ? 0.0 : ally.getHealth() - this.patientHp,
            this.wallGain20To30,
            this.wallHealTicks,
            player.getHealth() - sampledHp,
            damage,
            events.all("sprout_bind").size(),
            blooms.size(),
            bonus,
            castSeen,
            blocked,
            heal != null && heal.targetId() == player.getId(),
            this.cueSeen,
            this.oppositeLearned,
            this.crossings
         );
         (taken ? this.purchases : this.controls).put(node, sample);
      }
   }

   @Nullable
   SkillTreeScenario.CheckOutcome check(String node, int untakenQuads, int takenQuads) {
      if (!this.active(node)) {
         return null;
      } else {
         MimosaSkillQaVariants.Sample u = this.controls.remove(node);
         MimosaSkillQaVariants.Sample t = this.purchases.remove(node);
         if (u != null && t != null) {
            boolean valid = u.spellSeen && t.spellSeen;
            String label = "";
            switch (node) {
               case "first_petal":
                  label = "self first Flowerfield pulse";
                  valid &= u.ownHeal && t.ownHeal && u.selfHeal > 0.0 && t.selfHeal > u.selfHeal + 0.2;
                  break;
               case "one_patient":
                  if (this.index == 0) {
                     label = "self Touch";
                     valid &= u.ownHeal && t.ownHeal && u.selfHeal > 0.0 && t.selfHeal > 0.0 && Math.abs(t.selfHeal / u.selfHeal - 0.75) < 0.01;
                  } else {
                     label = "opposing keystones, same directed Touch";
                     valid &= u.oppositeLearned && !t.oppositeLearned && !u.ownHeal && !t.ownHeal && t.allyHeal > u.allyHeal + 4.0;
                  }
                  break;
               case "close_enough":
               case "find_the_patient":
                  label = "wall blocks directed Touch, equal isolated self-heals";
                  valid &= u.wallBlocked
                     && t.wallBlocked
                     && u.ownHeal
                     && t.ownHeal
                     && u.selfHeal > 0.0
                     && t.selfHeal > 0.0
                     && u.wallGain20To30 > 0.0
                     && Math.abs(t.wallGain20To30 - u.wallGain20To30) < 1.0E-4
                     && u.wallHealTicks == 10
                     && t.wallHealTicks == 10
                     && Math.abs(u.selfHeal - t.selfHeal) <= u.wallGain20To30 / 10.0 + 1.0E-4
                     && Math.abs(u.allyHeal) < 0.01
                     && Math.abs(t.allyHeal) < 0.01
                     && !u.cueSeen
                     && !t.cueSeen;
                  break;
               case "root_after_rain":
                  label = "normal Truth bloom without field contact";
                  valid &= u.blooms == 1
                     && t.blooms == 1
                     && u.bonusBlooms == 0
                     && t.bonusBlooms == 0
                     && u.damage[0] > 0.0
                     && Math.abs(t.damage[0] - u.damage[0]) < 0.05
                     && !u.cueSeen
                     && !t.cueSeen;
                  break;
               case "briar_mouth":
                  label = switch (this.index) {
                     case 1 -> "three opponents";
                     case 2 -> "four opponents, three roots";
                     case 3 -> "one exits, another enters before the sample, fourth enters late";
                     case 4 -> "planted ring misses";
                     default -> "opposing keystones, same solo Truth";
                  };
                  valid &= this.truthMatches(u, t);
            }

            String detail = "variant="
               + this.index
               + " "
               + label
               + "; HP self "
               + u.selfHeal
               + "/"
               + t.selfHeal
               + (
                  u.wallBlocked
                     ? "; HP gained t20..30 "
                        + u.wallGain20To30
                        + "/"
                        + t.wallGain20To30
                        + " across "
                        + u.wallHealTicks
                        + "/"
                        + t.wallHealTicks
                        + " healing ticks; additional HP at camera callback "
                        + u.hpAfterWallFreeze
                        + "/"
                        + t.hpAfterWallFreeze
                     : ""
               )
               + ", ally "
               + u.allyHeal
               + "/"
               + t.allyHeal
               + ", hits "
               + Arrays.toString(u.damage)
               + "/"
               + Arrays.toString(t.damage)
               + ", roots "
               + u.binds
               + "/"
               + t.binds
               + ", blooms "
               + u.blooms
               + "/"
               + t.blooms
               + ", bonus "
               + u.bonusBlooms
               + "/"
               + t.bonusBlooms
               + ", cue "
               + u.cueSeen
               + "/"
               + t.cueSeen
               + ", cast events "
               + u.spellSeen
               + "/"
               + t.spellSeen;
            return valid ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
         } else {
            return SkillTreeScenario.CheckOutcome.fail("variant=" + this.index + " missing freeze");
         }
      }
   }

   private boolean truthMatches(MimosaSkillQaVariants.Sample u, MimosaSkillQaVariants.Sample t) {
      int count = switch (this.index) {
         case 1, 2 -> 3;
         case 3 -> 2;
         case 4 -> 0;
         default -> 1;
      };
      if (u.binds == count && t.binds == count && u.blooms == count && t.blooms == count && u.bonusBlooms == 0 && t.bonusBlooms == (count == 0 ? 0 : 1)) {
         if (this.index != 5 || u.oppositeLearned && !t.oppositeLearned) {
            if (this.index != 3 || u.crossings == 3 && t.crossings == 3) {
               for (int i = 0; i < u.damage.length; i++) {
                  boolean var8 = switch (this.index) {
                     case 3 -> {
                        if (i != 0 && i != 2) {
                           yield false;
                        }

                        yield true;
                     }
                     case 4 -> false;
                     default -> i < count;
                  };

                  boolean hit = var8;
                  if (u.damage[i] > 0.01 != hit || t.damage[i] > 0.01 != hit) {
                     return false;
                  }

                  double delta = t.damage[i] - u.damage[i];
                  if (Math.abs(delta - (i == 0 && hit ? 2.1 : 0.0)) > 0.12) {
                     return false;
                  }
               }

               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private record Sample(
      double selfHeal,
      double allyHeal,
      double wallGain20To30,
      int wallHealTicks,
      double hpAfterWallFreeze,
      double[] damage,
      int binds,
      int blooms,
      int bonusBlooms,
      boolean spellSeen,
      boolean wallBlocked,
      boolean ownHeal,
      boolean cueSeen,
      boolean oppositeLearned,
      int crossings
   ) {
   }
}
