package com.blockclover.combat;

import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.stats.XpAwards;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class FighterKits {
   private FighterKits() {
   }

   public static void yieldFight(Mob fighter) {
      fighter.setData(CloverCombat.FIGHTER, Combat.claimOf(fighter).ended());
      FightGroups.endBoss(fighter);
      interruptAttack(fighter);
      CloverCastService.cancel(fighter);
      Tells.drop(fighter);
   }

   public static void interruptAttack(LivingEntity target) {
      if (target instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
         brain.kit().interruptAttack();
         FighterThrows.interrupt(target);
      }
   }

   public static double phaseDamage(@Nullable Entity attacker) {
      return attacker instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain ? brain.kit().phaseDamage() : 1.0;
   }

   public static boolean invulnerable(LivingEntity target) {
      return target instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain && brain.kit().invulnerable();
   }

   public static boolean attackArmoured(LivingEntity target) {
      if (target instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain && brain.kit().attacking()) {
         CombatState state = CombatState.peek(target);
         return state != null && state.clock.attackArmourOnly(target.level().getGameTime());
      } else {
         return false;
      }
   }

   public static boolean attach(Mob fighter, String kit, int level, @Nullable UUID owner) {
      return attach(fighter, kit, level, owner, "", null, true);
   }

   public static boolean attach(Mob fighter, String kit, int level, @Nullable UUID owner, String role, @Nullable UUID escort, boolean killXp) {
      return attach(fighter, kit, level, owner, role, escort, killXp, "");
   }

   public static boolean attach(
      Mob fighter, String kit, int level, @Nullable UUID owner, String role, @Nullable UUID escort, boolean killXp, @Nullable String groupId
   ) {
      CombatTable.Kit row = CombatTable.get().kit(kit);
      FighterDef def = FighterDefs.get().kit(kit);
      boolean relicOn = fighter.level().getServer() != null && RelicSwitch.on(fighter.level().getServer());
      boolean hideoutDev = row != null && "hideout".equals(row.side()) && relicOn;
      if (row == null || def == null || !((!row.flag("lab") || hideoutDev) && fighter instanceof CloverFighter body) || fighter.level().isClientSide()) {
         return false;
      } else if (("vault".equals(row.side()) || "hideout".equals(row.side())) && !relicOn) {
         return false;
      } else {
         String safeRole = role == null ? "" : role;
         String safeGroup = groupId == null ? "" : groupId.trim();
         def = BanditMagic.prepare(fighter, def, kit, safeRole, safeGroup, owner);
         McBrain brain = McBrain.of(fighter, def, row, level, owner);
         if (brain == null) {
            return false;
         } else {
            brain.kit().role(safeRole);
            if (!safeGroup.isEmpty()) {
               brain.setGroup(safeGroup);
            }

            if (Combat.claimOf(fighter).over()) {
               fighter.removeData(CloverAttachments.FIGHT_LEDGER);
               FightGroups.releaseClaim(fighter);
            }

            fighter.setData(
               CloverCombat.FIGHTER,
               new FighterClaim(kit, level, Optional.ofNullable(owner), row.spar(), false, safeRole, Optional.ofNullable(escort), killXp, safeGroup)
            );
            if (owner != null) {
               FightGroups.setClaim(fighter, owner, isBossKit(row));
            }

            CombatState.forget(fighter);
            boolean pays = killXp && !row.spar() && !row.side().equals("allies");
            XpAwards.setEnemy(fighter, pays ? level : 0, row.kind());
            CombatTable.Level numbers = row.at(level);
            base(fighter, Attributes.MAX_HEALTH, numbers.health());
            base(fighter, Attributes.ATTACK_DAMAGE, numbers.damage());
            if (def.clips() != null) {
               base(fighter, Attributes.SCALE, def.scale());
               base(fighter, Attributes.STEP_HEIGHT, 1.0);
            } else if (def.scale() > 0.0 && Math.abs(def.scale() - 1.0) > 1.0E-4) {
               base(fighter, Attributes.SCALE, def.scale());
            }

            fighter.setHealth(fighter.getMaxHealth());
            body.setBrain(brain);
            if (fighter.level() instanceof ServerLevel levelObj) {
               FighterEvents.spawned(levelObj, fighter, owner, kit, level);
            }

            return true;
         }
      }
   }

   public static boolean setGroup(Mob fighter, @Nullable String groupId) {
      if (fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain) {
         String clean = groupId == null ? "" : groupId.trim();
         brain.setGroup(clean);
         FighterClaim claim = Combat.claimOf(fighter);
         if (claim.present()) {
            fighter.setData(CloverCombat.FIGHTER, claim.withGroup(clean));
         }

         return true;
      } else {
         return false;
      }
   }

   public static List<Mob> spawnGroup(
      ServerLevel level,
      List<FighterKits.GroupMember> members,
      Vec3 center,
      float yaw,
      @Nullable UUID owner,
      String groupId,
      boolean killXp,
      @Nullable LivingEntity immediateTarget
   ) {
      boolean dynamic = members.stream().anyMatch(m -> m.role() != null && m.role().startsWith("dynamic_"));
      return spawnGroup(level, members, center, yaw, owner, groupId, killXp, immediateTarget, dynamic ? 64.0 : 0.0);
   }

   public static List<Mob> spawnGroup(
      ServerLevel level,
      List<FighterKits.GroupMember> members,
      Vec3 center,
      float yaw,
      @Nullable UUID owner,
      String groupId,
      boolean killXp,
      @Nullable LivingEntity immediateTarget,
      double chaseRadius
   ) {
      if (members != null && !members.isEmpty()) {
         String sharedGroup = groupId != null && !groupId.isBlank() ? groupId.trim() : "grp_" + UUID.randomUUID().toString().substring(0, 8);
         List<Vec3> offsets = GroupFormationRules.offsets(members.size(), yaw, 3.2);
         List<Mob> spawned = new ArrayList<>(members.size());

         for (int i = 0; i < members.size(); i++) {
            FighterKits.GroupMember m = members.get(i);
            Vec3 slotPos = safeGroupPos(level, center.add(offsets.get(i)), center);
            Mob mob = spawnEncounter(level, m.kit(), m.level(), slotPos, yaw, owner, m.role(), m.customName(), killXp, null, chaseRadius, sharedGroup);
            if (mob != null) {
               if (immediateTarget != null) {
                  if (chaseRadius > 0.0) {
                     pursue(mob, immediateTarget, chaseRadius);
                  } else {
                     engage(mob, immediateTarget);
                  }
               }

               spawned.add(mob);
            }
         }

         return List.copyOf(spawned);
      } else {
         return List.of();
      }
   }

   public static List<Mob> spawnGroup(
      ServerLevel level,
      String kit,
      int count,
      int levelNum,
      Vec3 center,
      float yaw,
      @Nullable UUID owner,
      String groupId,
      boolean killXp,
      @Nullable LivingEntity immediateTarget,
      double chaseRadius
   ) {
      if (count <= 0) {
         return List.of();
      } else {
         List<FighterKits.GroupMember> members = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            members.add(FighterKits.GroupMember.of(kit, levelNum));
         }

         return spawnGroup(level, members, center, yaw, owner, groupId, killXp, immediateTarget, chaseRadius);
      }
   }

   private static Vec3 safeGroupPos(ServerLevel level, Vec3 candidate, Vec3 fallback) {
      int bx = (int)Math.floor(candidate.x);
      int by = (int)Math.floor(candidate.y);
      int bz = (int)Math.floor(candidate.z);

      for (int dy = 0; dy <= 3; dy++) {
         for (int sign : dy == 0 ? new int[]{0} : new int[]{1, -1}) {
            BlockPos feet = new BlockPos(bx, by + dy * sign, bz);
            BlockPos below = feet.below();
            BlockPos head = feet.above();
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()
               && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
               && level.getBlockState(head).getCollisionShape(level, head).isEmpty()
               && level.getFluidState(feet).isEmpty()) {
               return new Vec3(candidate.x, feet.getY(), candidate.z);
            }
         }
      }

      return fallback;
   }

   @Nullable
   public static Mob spawnEncounter(
      ServerLevel level,
      String kit,
      int levelNum,
      Vec3 pos,
      float yaw,
      @Nullable UUID owner,
      String role,
      @Nullable Component customName,
      boolean killXp,
      @Nullable LivingEntity immediateTarget
   ) {
      double chaseRadius = role != null && role.startsWith("dynamic_") ? 64.0 : 0.0;
      return spawnEncounter(level, kit, levelNum, pos, yaw, owner, role, customName, killXp, immediateTarget, chaseRadius);
   }

   @Nullable
   public static Mob spawnEncounter(
      ServerLevel level,
      String kit,
      int levelNum,
      Vec3 pos,
      float yaw,
      @Nullable UUID owner,
      String role,
      @Nullable Component customName,
      boolean killXp,
      @Nullable LivingEntity immediateTarget,
      double chaseRadius
   ) {
      return spawnEncounter(level, kit, levelNum, pos, yaw, owner, role, customName, killXp, immediateTarget, chaseRadius, "");
   }

   @Nullable
   private static Mob spawnEncounter(
      ServerLevel level,
      String kit,
      int levelNum,
      Vec3 pos,
      float yaw,
      @Nullable UUID owner,
      String role,
      @Nullable Component customName,
      boolean killXp,
      @Nullable LivingEntity immediateTarget,
      double chaseRadius,
      String groupId
   ) {
      FighterDef def = FighterDefs.get().kit(kit);
      if (def == null) {
         return null;
      } else {
         Mob mob = spawn(level, kit, pos, yaw, owner);
         if (mob == null) {
            return null;
         } else {
            if (mob instanceof CloverBeast beast) {
               beast.setNpc(kit);
            }

            if (mob instanceof CloverPerson person) {
               person.setNpc(kit);
            }

            int leash = chaseRadius > 0.0 ? (int)Math.ceil(Math.max(chaseRadius, def.home().leash())) : (int)def.home().leash();
            mob.setHomeTo(BlockPos.containing(pos), leash);
            if (!attach(mob, kit, levelNum, owner, role == null ? "" : role, null, killXp, groupId)) {
               mob.discard();
               return null;
            } else {
               if (customName != null) {
                  mob.setCustomName(customName);
               }

               if (chaseRadius > 0.0) {
                  enablePursuit(mob, chaseRadius);
               }

               if (immediateTarget != null) {
                  if (chaseRadius > 0.0) {
                     pursue(mob, immediateTarget, chaseRadius);
                  } else {
                     engage(mob, immediateTarget);
                  }
               }

               return mob;
            }
         }
      }
   }

   public static boolean enablePursuit(Mob fighter, double chaseRadius) {
      if (fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain) {
         brain.enablePursuit(chaseRadius);
         return true;
      } else {
         return false;
      }
   }

   public static boolean pursue(Mob fighter, LivingEntity target, double chaseRadius) {
      return fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain && brain.pursue(target, chaseRadius);
   }

   public static boolean isPursuing(Mob fighter) {
      return fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain && brain.kit().pursuing();
   }

   public static boolean disablePursuit(Mob fighter) {
      if (fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain) {
         brain.disablePursuit();
         return true;
      } else {
         return false;
      }
   }

   public static boolean setHome(Mob fighter, Vec3 home) {
      if (fighter != null && home != null) {
         if (fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain) {
            brain.setHome(home);
            return true;
         } else {
            String kitId = Combat.kitOf(fighter);
            FighterDef def = kitId == null ? null : FighterDefs.get().kit(kitId);
            int leash = def != null ? (int)def.home().leash() : 32;
            fighter.setHomeTo(BlockPos.containing(home), leash);
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean engage(Mob fighter, LivingEntity target) {
      return fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain && brain.engage(target);
   }

   public static boolean isEngaged(Mob fighter) {
      return targetId(fighter) != null;
   }

   @Nullable
   public static UUID targetId(Mob fighter) {
      return fighter instanceof CloverFighter body && body.brain() instanceof McBrain brain ? brain.kit().targetId() : null;
   }

   @Nullable
   public static Mob spawn(ServerLevel level, String kit, Vec3 pos, float yaw) {
      return spawn(level, kit, pos, yaw, null);
   }

   @Nullable
   public static Mob spawn(ServerLevel level, String kit, Vec3 pos, float yaw, @Nullable UUID storyOwner) {
      return spawn(level, kit, pos, yaw, storyOwner, "");
   }

   @Nullable
   public static Mob spawn(ServerLevel level, String kit, Vec3 pos, float yaw, @Nullable UUID storyOwner, String npcId) {
      FighterDef def = FighterDefs.get().kit(kit);
      if (def == null) {
         return null;
      } else {
         boolean boss = storyOwner != null && isBossKit(kit);
         if (def.clips() != null) {
            EntityType<CloverBeast> type = beastType(def.clips());
            return type == null ? null : CloverNpcs.spawnBeast(level, type, pos, yaw, true, storyOwner, beast -> {
               beast.setNpc(npcId);
               if (storyOwner != null) {
                  FightGroups.setClaim(beast, storyOwner, boss);
               }
            });
         } else {
            String look = FighterLooks.look(kit);
            return CloverNpcs.spawnPerson(level, npcId, pos, yaw, true, storyOwner, person -> {
               if (look != null) {
                  person.setLook(look);
               }

               if (storyOwner != null) {
                  FightGroups.setClaim(person, storyOwner, boss);
               }
            });
         }
      }
   }

   public static boolean isBossKit(String id) {
      CombatTable.Kit kit = CombatTable.get().kit(id);
      return kit != null && isBossKit(kit);
   }

   public static boolean isBossKit(CombatTable.Kit kit) {
      return "boss".equals(kit.kind()) || "chain_bandit".equals(kit.id()) || "hage_trial_knight".equals(kit.id());
   }

   @Nullable
   public static EntityDimensions dimensions(String kit) {
      FighterDef def = FighterDefs.get().kit(kit);
      if (def == null) {
         return null;
      } else if (def.clips() == null) {
         return ((EntityType)CloverNpcs.PERSON.get()).getDimensions().scale((float)def.scale());
      } else {
         EntityType<CloverBeast> type = beastType(def.clips());
         return type == null ? null : type.getDimensions().scale((float)def.scale());
      }
   }

   @Nullable
   private static EntityType<CloverBeast> beastType(String clips) {
      return switch (clips) {
         case "boar" -> (EntityType)CloverNpcs.BOAR.get();
         case "wolf" -> (EntityType)CloverNpcs.WOLF.get();
         case "bobcat" -> (EntityType)CloverNpcs.BOBCAT.get();
         case "ridge_hound" -> (EntityType)CloverNpcs.RIDGE_HOUND.get();
         case "mana_moth" -> (EntityType)CloverNpcs.MANA_MOTH.get();
         case "inkbound_scribe" -> (EntityType)CloverNpcs.INKBOUND_SCRIBE.get();
         case "rune_husk" -> (EntityType)CloverNpcs.RUNE_HUSK.get();
         case "chain_warden" -> (EntityType)CloverNpcs.CHAIN_WARDEN.get();
         case "kiln_golem" -> (EntityType)CloverNpcs.KILN_GOLEM.get();
         case "cinder_moth" -> (EntityType)CloverNpcs.CINDER_MOTH.get();
         case "kiln_mother" -> (EntityType)CloverNpcs.KILN_MOTHER.get();
         case "toll_sentinel" -> (EntityType)CloverNpcs.TOLL_SENTINEL.get();
         case "echo_bat" -> (EntityType)CloverNpcs.ECHO_BAT.get();
         case "bell_colossus" -> (EntityType)CloverNpcs.BELL_COLOSSUS.get();
         default -> null;
      };
   }

   private static void base(Mob mob, Holder<Attribute> attribute, double value) {
      AttributeInstance instance = mob.getAttribute(attribute);
      if (instance != null) {
         instance.setBaseValue(value);
      }
   }

   public record GroupMember(String kit, int level, String role, @Nullable Component customName) {
      public static FighterKits.GroupMember of(String kit, int level) {
         return new FighterKits.GroupMember(kit, level, "", null);
      }

      public static FighterKits.GroupMember of(String kit, int level, String role) {
         return new FighterKits.GroupMember(kit, level, role == null ? "" : role, null);
      }

      public static FighterKits.GroupMember of(String kit, int level, String role, @Nullable Component customName) {
         return new FighterKits.GroupMember(kit, level, role == null ? "" : role, customName);
      }
   }
}
