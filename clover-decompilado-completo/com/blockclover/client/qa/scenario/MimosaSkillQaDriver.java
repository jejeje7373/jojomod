package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverMimosaScore;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MimosaSkillRules;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.HealthCombatActivity;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;

public final class MimosaSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String ALLY_TEAM = "mimosa_qa_ally";
   private static boolean registered;
   private final Map<String, MimosaSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, MimosaSkillQaDriver.Metrics> taken = new HashMap<>();
   private final MimosaSkillQaVariants variants = new MimosaSkillQaVariants();
   private final Map<String, MimosaSkillQaDriver.Staging> untakenStaging = new HashMap<>();
   private final Map<String, MimosaSkillQaDriver.Staging> takenStaging = new HashMap<>();
   private final Map<String, Long> untakenAges = new HashMap<>();
   private final Map<String, Long> takenAges = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private Vec3 castOrigin = Vec3.ZERO;
   private int extraAllyId = -1;
   private int extraTargetId = -1;
   private double allyStartHp;
   private double ally2StartHp;
   private double playerStartHp;
   private double targetStartHp;
   private double target2StartHp;
   private double playerStartMana;
   private double allyHealedAtTick40 = Double.NaN;
   private boolean dustBeforeHit;
   private long prevCastStartTick = -1L;
   private double savedFovEffect = -1.0;

   private MimosaSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("mimosa", new MimosaSkillQaDriver());
      }
   }

   private static void ensureAllyTeam(ServerLevel level, ServerPlayer player, LivingEntity... allies) {
      Scoreboard sb = level.getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("mimosa_qa_ally");
      if (team == null) {
         team = sb.addPlayerTeam("mimosa_qa_ally");
      }

      sb.addPlayerToTeam(player.getScoreboardName(), team);

      for (LivingEntity a : allies) {
         if (a != null) {
            sb.addPlayerToTeam(a.getScoreboardName(), team);
         }
      }
   }

   private void restoreTempBlocks(ServerLevel level) {
      if (!this.savedBlocks.isEmpty()) {
         for (Entry<BlockPos, BlockState> e : this.savedBlocks.entrySet()) {
            level.setBlockAndUpdate(e.getKey(), e.getValue());
         }

         this.savedBlocks.clear();
      }
   }

   private void setTempBlock(ServerLevel level, BlockPos pos, BlockState state) {
      this.savedBlocks.putIfAbsent(pos, level.getBlockState(pos));
      level.setBlockAndUpdate(pos, state);
   }

   private void clearExtraActors(ServerLevel level) {
      if (this.extraAllyId >= 0) {
         Entity e = level.getEntity(this.extraAllyId);
         if (e != null) {
            if (e instanceof LivingEntity l) {
               CloverMimosaCombat.clearForQa(l);
            }

            e.discard();
         }

         this.extraAllyId = -1;
      }

      if (this.extraTargetId >= 0) {
         Entity e = level.getEntity(this.extraTargetId);
         if (e != null) {
            if (e instanceof LivingEntity l) {
               CloverMimosaCombat.clearForQa(l);
            }

            e.discard();
         }

         this.extraTargetId = -1;
      }
   }

   @Nullable
   private LivingEntity spawnExtraAlly(ServerLevel level, ServerPlayer player, double x, double y, double z, float hp) {
      Villager v = (Villager)EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
      if (v == null) {
         return null;
      } else {
         v.setNoAi(true);
         v.setPersistenceRequired();
         AttributeInstance max = v.getAttribute(Attributes.MAX_HEALTH);
         if (max != null) {
            max.setBaseValue(100.0);
         }

         v.setHealth(hp);
         v.snapTo(x, y, z, 180.0F, 0.0F);
         v.setYHeadRot(180.0F);
         v.setYBodyRot(180.0F);
         level.addFreshEntity(v);
         this.extraAllyId = v.getId();
         ensureAllyTeam(level, player, v);
         return v;
      }
   }

   @Nullable
   private LivingEntity spawnExtraTarget(ServerLevel level, double x, double y, double z) {
      Husk h = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (h == null) {
         return null;
      } else {
         h.setNoAi(true);
         h.setInvulnerable(false);
         h.setPersistenceRequired();
         AttributeInstance max = h.getAttribute(Attributes.MAX_HEALTH);
         if (max != null) {
            max.setBaseValue(200.0);
         }

         h.setHealth(200.0F);
         h.snapTo(x, y, z, 180.0F, 0.0F);
         h.setYHeadRot(180.0F);
         h.setYBodyRot(180.0F);
         level.addFreshEntity(h);
         this.extraTargetId = h.getId();
         return h;
      }
   }

   @Nullable
   private static LivingEntity living(ServerLevel level, int id) {
      if (id < 0) {
         return null;
      } else {
         return level.getEntity(id) instanceof LivingEntity l ? l : null;
      }
   }

   private static double speedOf(@Nullable LivingEntity e) {
      if (e == null) {
         return 0.0;
      } else {
         AttributeInstance attr = e.getAttribute(Attributes.MOVEMENT_SPEED);
         return attr == null ? 0.0 : attr.getValue();
      }
   }

   private static boolean hasClientCue(int casterId, String kind) {
      for (SkillCueState c : ClientSkills.cues(casterId)) {
         if (kind.equals(c.kind())) {
            return true;
         }
      }

      return false;
   }

   private static void clearUnlockMoment(ServerPlayer player) {
      UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
      if (!marks.pending().isEmpty() || !marks.fresh().isEmpty()) {
         player.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), List.of(), List.of()));
      }

      PagePresentation.clear(player);
      CloverPages.refresh(player);
      player.removeData(CloverAttachments.ROAD_TRINKETS);
      RewardChestEntity chest = RewardChests.standing(player);
      if (chest != null) {
         chest.discard();
      }
   }

   private MimosaSkillQaDriver.Metrics sampleMetrics(ServerPlayer player, @Nullable LivingEntity target, @Nullable LivingEntity ally, String nodeId) {
      ServerLevel level = player.level();
      LivingEntity ally2 = living(level, this.extraAllyId);
      LivingEntity target2 = living(level, this.extraTargetId);
      double allyHealed = ally == null ? 0.0 : ally.getHealth() - this.allyStartHp;
      double ally2Healed = ally2 == null ? 0.0 : ally2.getHealth() - this.ally2StartHp;
      double playerHealed = player.getHealth() - this.playerStartHp;
      double targetDamaged = target == null ? 0.0 : this.targetStartHp - target.getHealth();
      double target2Damaged = target2 == null ? 0.0 : this.target2StartHp - target2.getHealth();
      return new MimosaSkillQaDriver.Metrics(
         allyHealed,
         ally2Healed,
         playerHealed,
         targetDamaged,
         target2Damaged,
         speedOf(ally),
         speedOf(player),
         CloverMana.current(player) - this.playerStartMana,
         target == null ? 0.0 : CloverMimosaCombat.markForQa(target),
         CloverMimosaCombat.sustaining(player),
         hasClientCue(player.getId(), nodeId),
         target != null && Binds.isBound(target),
         target2 != null && CloverMimosaCombat.dustedForQa(player, target2),
         this.allyHealedAtTick40,
         this.dustBeforeHit
      );
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      this.restoreTempBlocks(level);
      this.clearExtraActors(level);
      this.variants.reset(level);
      MimosaSkillQaVariants.clearSavedWall(player);
      this.allyHealedAtTick40 = Double.NaN;
      this.dustBeforeHit = false;
      clearUnlockMoment(player);
      CloverCastService.cancel(player);
      CloverMimosaCombat.clearForQa(player);
      CloverMimosaCombat.clearForQa(target);
      if (ally != null) {
         CloverMimosaCombat.clearForQa(ally);
      }

      clearUnlockMoment(player);
      clearMoveCooldowns(player);
      CloverAimServer.update(player, null, Vec3.ZERO);
      ensureAllyTeam(level, player, ally);
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setDeltaMovement(Vec3.ZERO);
      AttributeInstance maxTargetHp = target.getAttribute(Attributes.MAX_HEALTH);
      if (maxTargetHp != null) {
         maxTargetHp.setBaseValue(200.0);
      }

      target.setHealth(200.0F);
      target.setDeltaMovement(Vec3.ZERO);
      if (ally != null) {
         AttributeInstance maxAllyHp = ally.getAttribute(Attributes.MAX_HEALTH);
         if (maxAllyHp != null) {
            maxAllyHp.setBaseValue(100.0);
         }

         ally.setHealth(100.0F);
         ally.setDeltaMovement(Vec3.ZERO);
      }

      Vec3 p = player.position();
      this.castOrigin = p;
      float pitch = 0.0F;
      String book = node.id();
      switch (book) {
         case "first_petal":
            player.setHealth(player.getMaxHealth());
            if (ally != null) {
               ally.snapTo(p.x, p.y, p.z + 2.4, 180.0F, 0.0F);
               ally.setYHeadRot(180.0F);
               ally.setYBodyRot(180.0F);
               ally.setHealth(50.0F);
            }

            if (!this.variants.active(node.id())) {
               this.spawnExtraAlly(level, player, p.x + 1.0, p.y, p.z + 2.3, 50.0F);
            }

            target.snapTo(p.x - 5.0, p.y, p.z + 4.0, 180.0F, 0.0F);
            break;
         case "walk_beside_me":
            player.setHealth(player.getMaxHealth());

            for (int dz = 1; dz <= 4; dz++) {
               for (int dx = -1; dx <= 1; dx++) {
                  this.setTempBlock(level, BlockPos.containing(p.x + dx, p.y, p.z + dz), Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
               }
            }

            if (ally != null) {
               ally.snapTo(p.x, p.y + 0.5, p.z + 2.5, 180.0F, 0.0F);
               ally.setOnGround(true);
               ally.setYHeadRot(180.0F);
               ally.setYBodyRot(180.0F);
               ally.setHealth(50.0F);
            }

            target.snapTo(p.x - 5.0, p.y, p.z + 4.0, 180.0F, 0.0F);
            break;
         case "six_petals":
            player.setHealth(player.getMaxHealth() * 0.4F);
            HealthCombatActivity.pursued(player);
            pitch = 75.0F;
            if (ally != null) {
               ally.snapTo(p.x - 2.5, p.y, p.z + 6.5, 135.0F, 0.0F);
               ally.setYHeadRot(135.0F);
               ally.setYBodyRot(135.0F);
            }

            target.snapTo(p.x - 5.5, p.y, p.z + 3.5, -135.0F, 0.0F);
            target.setYHeadRot(-135.0F);
            target.setYBodyRot(-135.0F);
            break;
         case "bitter_pollen":
            player.setHealth(player.getMaxHealth());
            pitch = 75.0F;
            target.snapTo(p.x - 0.95, p.y, p.z + 1.85, 180.0F, 0.0F);
            if (ally != null) {
               ally.snapTo(p.x - 3.5, p.y, p.z + 3.5, 135.0F, 0.0F);
            }
            break;
         case "seed_scratch":
         case "burr_at_the_hem":
            boolean lateEntry = "burr_at_the_hem".equals(node.id());
            player.setHealth(player.getMaxHealth());
            pitch = 75.0F;
            target.snapTo(p.x - (lateEntry ? 3.8 : 0.95), p.y, p.z + 1.85, 180.0F, 0.0F);
            target.setYHeadRot(180.0F);
            target.setYBodyRot(180.0F);
            this.spawnExtraTarget(level, p.x + (lateEntry ? 3.8 : 1.15), p.y, p.z + 2.15);
            if (ally != null) {
               ally.snapTo(p.x - 5.5, p.y, p.z + 4.5, 135.0F, 0.0F);
               ally.setYHeadRot(135.0F);
               ally.setYBodyRot(135.0F);
            }
            break;
         case "tender_hands":
         case "stay_with_me":
         case "one_patient":
         case "shared_sap":
            player.setHealth(player.getMaxHealth());
            if ("shared_sap".equals(node.id())) {
               CloverMana.set(player, CloverMana.max(player) * 0.5);
            }

            if (ally != null) {
               ally.snapTo(p.x, p.y, p.z + 4.0, 180.0F, 0.0F);
               ally.setYHeadRot(180.0F);
               ally.setYBodyRot(180.0F);
               ally.setHealth(20.0F);
            }

            target.snapTo(p.x + 5.5, p.y, p.z + 4.5, -120.0F, 0.0F);
            target.setYHeadRot(-120.0F);
            target.setYBodyRot(-120.0F);
            break;
         case "close_enough":
            player.setHealth(player.getMaxHealth());
            if (ally != null) {
               ally.snapTo(p.x, p.y, p.z + 4.5, 180.0F, 0.0F);
               ally.setYHeadRot(180.0F);
               ally.setYBodyRot(180.0F);
               ally.setHealth(30.0F);
            }

            target.snapTo(p.x + 6.5, p.y, p.z + 5.5, -120.0F, 0.0F);
            target.setYHeadRot(-120.0F);
            target.setYBodyRot(-120.0F);
            break;
         case "find_the_patient":
            player.setHealth(player.getMaxHealth());
            if (ally != null) {
               this.stageCatchAngle(ally, player, 22.5);
               ally.setHealth(30.0F);
            }

            target.snapTo(p.x + 5.5, p.y, p.z + 4.5, -120.0F, 0.0F);
            target.setYHeadRot(-120.0F);
            target.setYBodyRot(-120.0F);
            break;
         case "gardeners_pace":
            player.setHealth(player.getMaxHealth());
            pitch = 6.0F;
            target.snapTo(p.x, p.y, p.z + 5.0, 180.0F, 0.0F);
            target.setYHeadRot(180.0F);
            target.setYBodyRot(180.0F);
            if (ally != null) {
               ally.snapTo(p.x + 6.5, p.y, p.z + 4.0, -120.0F, 0.0F);
               ally.setYHeadRot(-120.0F);
               ally.setYBodyRot(-120.0F);
            }
            break;
         case "root_after_rain":
         case "strangling_roots":
            player.setHealth(player.getMaxHealth());
            pitch = 18.0F;
            target.snapTo(p.x, p.y, p.z + 5.0, 180.0F, 0.0F);
            target.setYHeadRot(180.0F);
            target.setYBodyRot(180.0F);
            if (ally != null) {
               ally.snapTo(p.x + 8.0, p.y, p.z + 4.0, 90.0F, 0.0F);
            }
            break;
         case "briar_mouth":
         case "wilting_bloom":
            player.setHealth(player.getMaxHealth());
            pitch = 18.0F;
            target.snapTo(p.x, p.y, p.z + 5.0, 180.0F, 0.0F);
            target.setYHeadRot(180.0F);
            target.setYBodyRot(180.0F);
            if (ally != null) {
               ally.snapTo(p.x + 8.0, p.y, p.z + 4.0, 90.0F, 0.0F);
            }
            break;
         case "little_wayside_bloom":
            player.setHealth(player.getMaxHealth() * 0.5F);
            if (ally != null) {
               ally.snapTo(p.x, p.y, p.z + 3.0, 180.0F, 0.0F);
               ally.setYHeadRot(180.0F);
               ally.setYBodyRot(180.0F);
               ally.setHealth(40.0F);
            }

            this.spawnExtraAlly(level, player, p.x + 1.8, p.y, p.z + 3.0, 70.0F);
            target.snapTo(p.x - 5.0, p.y, p.z + 4.0, 180.0F, 0.0F);
            break;
         case "heavy_pollen":
         case "pollen_burst":
            player.setHealth(player.getMaxHealth());
            target.snapTo(p.x + 1.5, p.y, p.z + 5.0, 180.0F, 0.0F);
            target.setYHeadRot(180.0F);
            target.setYBodyRot(180.0F);
            if (ally != null) {
               ally.snapTo(p.x + 4.0, p.y, p.z + 8.0, 0.0F, 0.0F);
            }

            if ("pollen_burst".equals(node.id())) {
               this.spawnExtraTarget(level, p.x - 3.0, p.y, p.z + 5.0);
            }
            break;
         default:
            player.setHealth(player.getMaxHealth());
      }

      player.teleportTo(level, p.x, p.y, p.z, Set.of(), 0.0F, pitch, true);
      player.setYBodyRot(0.0F);
      player.setYHeadRot(0.0F);
      faceCaster(target, player);
      if (ally != null) {
         faceCaster(ally, player);
      }

      if (ally != null && ("heavy_pollen".equals(node.id()) || "pollen_burst".equals(node.id()))) {
         facePoint(ally, target.position().add(0.0, 0.75, 0.0));
      }

      this.variants.prepare(player, target, ally, node.id(), isTaken);
      if (this.prepareTicks(node, isTaken) > 0) {
         target.snapTo(p.x, p.y, p.z + 1.4, 180.0F, 0.0F);
         player.teleportTo(level, p.x, p.y, p.z, Set.of(), 0.0F, 79.0F, true);
         CloverGrimoires.Book book = CloverGrimoires.book("mimosa");
         if (book == null || !CloverCastService.tryCastSkillMove(player, book, "mimosa_flowerbud_shot")) {
            throw new IllegalStateException("Could not cast the preceding Flowerfield for " + node.id());
         }
      }
   }

   @Override
   public int prepareTicks(SkillTreeDef.Node node, boolean taken) {
      if (this.variants.negative(node.id())) {
         return 0;
      } else {
         String var3 = node.id();

         return switch (var3) {
            case "root_after_rain", "strangling_roots", "pollen_burst" -> 20;
            default -> 0;
         };
      }
   }

   private static void faceCaster(LivingEntity actor, ServerPlayer player) {
      facePoint(actor, player.getEyePosition().add(0.0, -0.2, 0.0));
   }

   private static void facePoint(LivingEntity actor, Vec3 focus) {
      Vec3 sight = focus.subtract(actor.getEyePosition());
      float yaw = (float)Math.toDegrees(Math.atan2(-sight.x, sight.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(sight.y, sight.horizontalDistance())));
      actor.setYRot(yaw);
      actor.setXRot(pitch);
      actor.setYHeadRot(yaw);
      actor.setYBodyRot(yaw);
   }

   private void stageCatchAngle(LivingEntity patient, ServerPlayer player, double degrees) {
      double angle = Math.toRadians(degrees);
      patient.snapTo(
         this.castOrigin.x - 4.0 * Math.sin(angle), this.castOrigin.y, this.castOrigin.z + 4.0 * Math.cos(angle), patient.getYRot(), patient.getXRot()
      );
      faceCaster(patient, player);
   }

   private static void clearMoveCooldowns(ServerPlayer player) {
      ItemCooldowns cds = player.getCooldowns();
      cds.removeCooldown(BlockClover.id("mimosa_flowerbud_shot"));
      cds.removeCooldown(BlockClover.id("mimosa_healing_flower_touch"));
      cds.removeCooldown(BlockClover.id("mimosa_flower_of_truth"));
      cds.removeCooldown(BlockClover.id("mimosa_magic_flower_guidepost"));
      cds.removeCooldown(BlockClover.id("mimosa_dream_healing_flower_basket"));
      cds.removeCooldown(BlockClover.id("mimosa_princess_healing_flower_robe"));
      CloverItems.GRIMOIRE_COOLDOWN.ifPresent(cds::removeCooldown);
   }

   private static String moveFor(String nodeId) {
      return switch (nodeId) {
         case "first_petal", "walk_beside_me", "six_petals", "seed_scratch", "bitter_pollen", "burr_at_the_hem" -> "mimosa_flowerbud_shot";
         case "tender_hands", "stay_with_me", "close_enough", "find_the_patient", "shared_sap", "one_patient" -> "mimosa_healing_flower_touch";
         case "gardeners_pace", "strangling_roots", "root_after_rain", "wilting_bloom", "briar_mouth" -> "mimosa_flower_of_truth";
         case "little_wayside_bloom", "heavy_pollen", "pollen_burst" -> "mimosa_magic_flower_guidepost";
         default -> "mimosa_flowerbud_shot";
      };
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      if (this.prepareTicks(node, isTaken) > 0) {
         boolean rain = "root_after_rain".equals(node.id());
         boolean strangle = "strangling_roots".equals(node.id());
         if (CloverMimosaCombat.fieldPoint(player) == null || !strangle && target.getHealth() >= target.getMaxHealth()) {
            throw new IllegalStateException("Expected an open Flowerfield" + (strangle ? "" : " and a damaged foe"));
         }

         if (rain) {
            target.snapTo(this.castOrigin.x, this.castOrigin.y, this.castOrigin.z + 5.0, 180.0F, 0.0F);
            faceCaster(target, player);
         }

         player.teleportTo(level, this.castOrigin.x, this.castOrigin.y, this.castOrigin.z, Set.of(), 0.0F, rain ? 18.0F : (strangle ? 40.0F : 0.0F), true);
      }

      LivingEntity ally2 = living(level, this.extraAllyId);
      LivingEntity target2 = living(level, this.extraTargetId);
      this.allyStartHp = ally == null ? 0.0 : ally.getHealth();
      this.ally2StartHp = ally2 == null ? 0.0 : ally2.getHealth();
      this.playerStartHp = player.getHealth();
      this.playerStartMana = CloverMana.current(player);
      this.variants.castStarted(player);
      this.targetStartHp = target.getHealth();
      this.target2StartHp = target2 == null ? 0.0 : target2.getHealth();
      clearUnlockMoment(player);
      clearMoveCooldowns(player);
      CloverAimServer.update(player, null, Vec3.ZERO);
      long staleStart = this.prevCastStartTick;
      int casterId = player.getId();
      mc.execute(() -> {
         if (this.savedFovEffect < 0.0) {
            this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
         }

         mc.options.fovEffectScale().set(0.0);
         ClientMimosaEffects.clear();
         if (staleStart >= 0L) {
            CloverActiveCasts.remove(casterId, staleStart);
         }
      });
      String moveId = moveFor(node.id());
      CloverGrimoires.Book book = CloverGrimoires.book("mimosa");
      if (book != null && CloverCastService.tryCastSkillMove(player, book, moveId)) {
         this.prevCastStartTick = level.getGameTime();
         int variantTick = this.variants.captureTick(node.id());
         if (variantTick >= 0) {
            return variantTick;
         } else {
            List<Integer> moments = SkillTreeScenario.reviewMoments("mimosa", node.id());
            int branch = !"first_petal".equals(node.id()) && !"one_patient".equals(node.id()) && !"bitter_pollen".equals(node.id()) ? 0 : 1;
            int opening = "root_after_rain".equals(node.id()) ? 2 : 0;
            CloverMimosaKit.Page truth = CloverMimosaKit.page("mimosa_flower_of_truth");
            CloverMimosaKit.Page guide = CloverMimosaKit.page("mimosa_magic_flower_guidepost");
            if ("strangling_roots".equals(node.id())) {
               return truth.castAt() + truth.tellTicks() + truth.bindTicks() + 5;
            } else {
               return "heavy_pollen".equals(node.id()) ? guide.castAt() + guide.growTicks() + guide.markTicks() + 20 : moments.get(branch) + opening;
            }
         }
      } else {
         throw new IllegalStateException("Mimosa could not start the reviewed cast " + moveId + " for " + node.id());
      }
   }

   @Override
   public void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken, long elapsedTicks) {
      ServerLevel level = player.level();
      CloverAimServer.update(player, null, Vec3.ZERO);
      if (!this.variants.tick(player, target, ally, node.id(), elapsedTicks)) {
         String var9 = node.id();
         switch (var9) {
            case "walk_beside_me":
               if (ally != null && ally.isAlive()) {
                  ally.setOnGround(true);
               }
               break;
            case "six_petals":
            case "seed_scratch":
            case "burr_at_the_hem":
               if ("six_petals".equals(node.id())) {
                  HealthCombatActivity.pursued(player);
               }

               if (elapsedTicks == 11L) {
                  player.teleportTo(level, this.castOrigin.x, this.castOrigin.y, this.castOrigin.z, Set.of(), 0.0F, 12.0F, true);
                  player.setYBodyRot(0.0F);
                  player.setYHeadRot(0.0F);
               }

               if (elapsedTicks == 17L && "burr_at_the_hem".equals(node.id())) {
                  target.snapTo(this.castOrigin.x - 0.95, this.castOrigin.y, this.castOrigin.z + 1.85, 180.0F, 0.0F);
                  faceCaster(target, player);
                  LivingEntity second = living(level, this.extraTargetId);
                  if (second != null) {
                     second.snapTo(this.castOrigin.x + 1.15, this.castOrigin.y, this.castOrigin.z + 2.15, 180.0F, 0.0F);
                     faceCaster(second, player);
                  }
               }
               break;
            case "tender_hands":
               if (elapsedTicks == 40L && ally != null && ally.isAlive()) {
                  this.allyHealedAtTick40 = ally.getHealth() - this.allyStartHp;
               }
               break;
            case "bitter_pollen":
               if (elapsedTicks == 11L) {
                  player.teleportTo(level, this.castOrigin.x, this.castOrigin.y, this.castOrigin.z, Set.of(), 0.0F, 12.0F, true);
               }

               if (elapsedTicks == 21L) {
                  this.dustBeforeHit = CloverMimosaCombat.dustedForQa(player, target);
               }

               if (elapsedTicks == 22L) {
                  teammateHit(level, player, target, ally, 2.0F);
               }
               break;
            case "wilting_bloom":
               int bloom = CloverMimosaKit.page("mimosa_flower_of_truth").castAt()
                  + CloverMimosaKit.page("mimosa_flower_of_truth").tellTicks()
                  + CloverMimosaKit.page("mimosa_flower_of_truth").bloomTicks();
               if (elapsedTicks == bloom + 3) {
                  teammateHit(level, player, target, ally, 10.0F);
               }
               break;
            case "pollen_burst":
               if (elapsedTicks == 1L) {
                  this.dustBeforeHit = CloverMimosaCombat.dustedForQa(player, target);
               }
               break;
            case "briar_mouth":
               if (elapsedTicks == 25L) {
                  player.teleportTo(level, this.castOrigin.x, this.castOrigin.y, this.castOrigin.z, Set.of(), 0.0F, 4.0F, true);
                  player.setYBodyRot(0.0F);
                  player.setYHeadRot(0.0F);
               }
               break;
            case "close_enough":
               if (ally != null && ally.isAlive() && elapsedTicks >= 22L && elapsedTicks <= 36L) {
                  double frac = (elapsedTicks - 22L) / 14.0;
                  ally.snapTo(this.castOrigin.x, this.castOrigin.y, this.castOrigin.z + 4.5 + 3.4 * frac, 180.0F, 0.0F);
                  ally.setYHeadRot(180.0F);
                  ally.setYBodyRot(180.0F);
                  faceCaster(ally, player);
               }
         }
      }
   }

   private static void teammateHit(ServerLevel level, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, float amount) {
      if (target.isAlive()) {
         target.invulnerableTime = 0;
         DamageSource source = ally != null && ally.isAlive() ? level.damageSources().mobAttack(ally) : level.damageSources().playerAttack(player);
         target.hurtServer(level, source, amount);
      }
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      MimosaSkillQaDriver.Metrics m = this.sampleMetrics(player, target, ally, node.id());
      this.variants.freeze(player, target, ally, node.id(), isTaken);
      long age = player.level().getGameTime() - this.prevCastStartTick;
      (isTaken ? this.takenAges : this.untakenAges).put(node.id(), age);
      if (isTaken) {
         this.taken.put(node.id(), m);
      } else {
         this.untaken.put(node.id(), m);
      }

      if (ally != null) {
         (isTaken ? this.takenStaging : this.untakenStaging)
            .put(
               node.id(),
               new MimosaSkillQaDriver.Staging(
                  age, MimosaSkillQaDriver.ViewPose.of(player), MimosaSkillQaDriver.ViewPose.of(target), MimosaSkillQaDriver.ViewPose.of(ally)
               )
            );
      }
   }

   @Override
   public String captureFolder(SkillTreeDef.Node node) {
      return this.variants.folder(node.id());
   }

   @Override
   public boolean expectVisualLayers(SkillTreeDef.Node node, boolean defaultHasLayers) {
      return defaultHasLayers && !this.variants.negative(node.id());
   }

   @Nullable
   @Override
   public String controlKeystone(SkillTreeDef.Node node) {
      int branch = Integer.getInteger("blockclover.qa.variant", -1);
      if ("one_patient".equals(node.id()) && branch == 2) {
         return "briar_mouth";
      } else {
         return "briar_mouth".equals(node.id()) && branch == 5 ? "one_patient" : null;
      }
   }

   private static boolean hasScoreLeafEvent(String moveId, String nodeId) {
      CloverMimosaScore score = CloverMimosaScore.BANK.scores().get(moveId);
      if (score == null) {
         return false;
      } else {
         String want = "leaf_" + nodeId;

         for (CloverMimosaScore.Cue cue : score.cues()) {
            if (want.equals(cue.event()) && CloverMimosaScore.BANK.clips().containsKey(cue.sound())) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean verifyBookSwapAndRelogPersistence(ServerPlayer player, String nodeId) {
      CloverGrimoires.Book mimosa = CloverGrimoires.book("mimosa");
      CloverGrimoires.Book other = CloverGrimoires.book("noelle");
      if (mimosa != null && other != null) {
         ItemStack held = player.getMainHandItem().copy();
         player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         CloverPlayerGrimoire.bind(player, other);
         CloverSkills.onContextChanged(player);
         boolean clearedOnOther = !CloverSkills.of(player).active(nodeId);
         CloverPlayerGrimoire.bind(player, mimosa);
         player.setItemInHand(InteractionHand.MAIN_HAND, held);
         CloverSkills.onContextChanged(player);
         boolean restoredOnMimosa = CloverSkills.of(player).active(nodeId);
         if (clearedOnOther && restoredOnMimosa) {
            SkillSave saved = CloverSkills.saveOf(player);
            Optional<JsonElement> encoded = SkillSave.CODEC.codec().encodeStart(JsonOps.INSTANCE, saved).result();
            if (encoded.isEmpty()) {
               return false;
            } else {
               Optional<SkillSave> decoded = SkillSave.CODEC.codec().parse(JsonOps.INSTANCE, encoded.get()).result();
               if (decoded.isEmpty()) {
                  return false;
               } else {
                  SkillSave rt = decoded.get();
                  return rt.books().equals(saved.books()) && rt.cooldownUntil().equals(saved.cooldownUntil());
               }
            }
         } else {
            return false;
         }
      } else {
         return true;
      }
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      MimosaSkillQaDriver.Metrics u = this.untaken.getOrDefault(node.id(), MimosaSkillQaDriver.Metrics.EMPTY);
      MimosaSkillQaDriver.Metrics t = this.taken.getOrDefault(node.id(), this.sampleMetrics(player, target, ally, node.id()));
      this.restoreTempBlocks(player.level());
      this.variants.reset(player.level());
      this.clearExtraActors(player.level());
      Long beforeAge = this.untakenAges.remove(node.id());
      Long afterAge = this.takenAges.remove(node.id());
      if (beforeAge != null && beforeAge.equals(afterAge)) {
         String matched = "";
         if (ally != null) {
            MimosaSkillQaDriver.Staging before = this.untakenStaging.remove(node.id());
            MimosaSkillQaDriver.Staging after = this.takenStaging.remove(node.id());
            if (before == null || after == null || !before.matches(after)) {
               return SkillTreeScenario.CheckOutcome.fail("unmatched frozen actors or cast age: " + before + " / " + after);
            }

            matched = "; same actor positions and eye angles at t"
               + after.age()
               + " (caster to target "
               + fmt(after.caster().feet().distanceTo(after.target().feet()))
               + "b, caster to patient "
               + fmt(after.caster().feet().distanceTo(after.patient().feet()))
               + "b)";
         }

         if ("briar_mouth".equals(node.id()) && this.savedFovEffect >= 0.0) {
            double restore = this.savedFovEffect;
            this.savedFovEffect = -1.0;
            mc.execute(() -> mc.options.fovEffectScale().set(restore));
         }

         SkillTreeScenario.CheckOutcome branchResult = this.variants.check(node.id(), untakenQuads, takenQuads);
         if (branchResult != null) {
            return branchResult;
         } else {
            String var22 = node.id();

            return switch (var22) {
               case "first_petal" -> t.allyHealed() > u.allyHealed() + 0.5
                     && Math.abs(t.ally2Healed() - u.ally2Healed()) < 0.05
                     && hasScoreLeafEvent("mimosa_flowerbud_shot", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "nearest ally +" + fmt(t.allyHealed() - u.allyHealed()) + " HP (ally2 base " + fmt(t.ally2Healed()) + "), leaf audio ready"
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected +0.75 on nearest ally only: ally1 "
                        + fmt(u.allyHealed())
                        + "->"
                        + fmt(t.allyHealed())
                        + ", ally2 "
                        + fmt(u.ally2Healed())
                        + "->"
                        + fmt(t.ally2Healed())
                  );
               case "walk_beside_me" -> t.allySpeed() > u.allySpeed() * 1.2
                  ? SkillTreeScenario.CheckOutcome.pass("slope allySpeed " + fmt(u.allySpeed()) + " -> " + fmt(t.allySpeed()))
                  : SkillTreeScenario.CheckOutcome.fail("expected +25% grounded walk speed on slope: " + fmt(u.allySpeed()) + " -> " + fmt(t.allySpeed()));
               case "six_petals" -> t.playerHealed() > u.playerHealed() + 0.2 && hasScoreLeafEvent("mimosa_flowerbud_shot", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass("playerHealed " + fmt(u.playerHealed()) + " -> " + fmt(t.playerHealed()))
                  : SkillTreeScenario.CheckOutcome.fail("expected +0.50 6th-pulse heal bonus: " + fmt(u.playerHealed()) + " -> " + fmt(t.playerHealed()));
               case "seed_scratch" -> t.targetDamaged() > u.targetDamaged() + 0.3
                     && Math.abs(t.target2Damaged() - u.target2Damaged()) < 0.05
                     && hasScoreLeafEvent("mimosa_flowerbud_shot", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "foe1 dmg " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()) + " (foe2 base " + fmt(t.target2Damaged()) + ")"
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected +0.60 on foe1 only: foe1 " + fmt(u.targetDamaged()) + "->" + fmt(t.targetDamaged()) + ", foe2 " + fmt(t.target2Damaged())
                  );
               case "bitter_pollen" -> t.dustBeforeHit() && !u.dustBeforeHit() && t.targetDamaged() > u.targetDamaged() + 1.0 && t.cueSeen()
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "dusted after the field's pulses; teammate hit " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()) + " HP, pop cue"
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected dust + 1.5 on the teammate's hit: dust "
                        + u.dustBeforeHit()
                        + "/"
                        + t.dustBeforeHit()
                        + ", damage "
                        + fmt(u.targetDamaged())
                        + " -> "
                        + fmt(t.targetDamaged())
                        + ", cue "
                        + t.cueSeen()
                  );
               case "burr_at_the_hem" -> t.targetDamaged() > u.targetDamaged() + 0.5 && hasScoreLeafEvent("mimosa_flowerbud_shot", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass("foe1 dmg " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()))
                  : SkillTreeScenario.CheckOutcome.fail("expected +0.90 6th-pulse thorn damage: " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()));
               case "tender_hands" -> {
                  double uExact = Double.isFinite(u.allyHealedAtTick40()) ? u.allyHealedAtTick40() : u.allyHealed();
                  double tExact = Double.isFinite(t.allyHealedAtTick40()) ? t.allyHealedAtTick40() : t.allyHealed();
                  yield tExact > uExact + 0.3 && hasScoreLeafEvent("mimosa_healing_flower_touch", node.id())
                     ? SkillTreeScenario.CheckOutcome.pass("t40 allyHealed " + fmt(uExact) + " -> " + fmt(tExact))
                     : SkillTreeScenario.CheckOutcome.fail("expected +0.55 20-tick Touch bonus at t40: " + fmt(uExact) + " -> " + fmt(tExact));
               }
               case "stay_with_me" -> t.allyHealed() > u.allyHealed() + 1.5 && hasScoreLeafEvent("mimosa_healing_flower_touch", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass("allyHealed " + fmt(u.allyHealed()) + " -> " + fmt(t.allyHealed()))
                  : SkillTreeScenario.CheckOutcome.fail("expected +2.20 80-tick Touch bonus: " + fmt(u.allyHealed()) + " -> " + fmt(t.allyHealed()));
               case "close_enough" -> !u.touchSustaining() && t.touchSustaining()
                  ? SkillTreeScenario.CheckOutcome.pass("moving patient 4.5->7.9b: untaken broke, taken sustained" + matched)
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected untaken break / taken hold at 7.9b: untaken=" + u.touchSustaining() + " taken=" + t.touchSustaining()
                  );
               case "find_the_patient" -> Math.abs(u.allyHealed()) < 0.001 && t.allyHealed() > 0.1
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "22.5 deg patient: self-heal only -> caught, " + fmt(u.allyHealed()) + " -> " + fmt(t.allyHealed()) + " HP" + matched
                  )
                  : SkillTreeScenario.CheckOutcome.fail("22.5 deg patient: " + fmt(u.allyHealed()) + " -> " + fmt(t.allyHealed()) + " HP");
               case "shared_sap" -> t.manaGained() > u.manaGained() + 1.5 && t.cueSeen()
                  ? SkillTreeScenario.CheckOutcome.pass("mana over the channel " + fmt(u.manaGained()) + " -> " + fmt(t.manaGained()) + ", sap cue")
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected +1 mana per healing second: " + fmt(u.manaGained()) + " -> " + fmt(t.manaGained()) + ", cue " + t.cueSeen()
                  );
               case "one_patient" -> t.allyHealed() > u.allyHealed() + 3.0
                     && Math.abs(MimosaSkillRules.touchSelfShare(CloverSkills.of(player)) - 0.75) < 1.0E-6
                     && hasScoreLeafEvent("mimosa_healing_flower_touch", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass("allyHealed " + fmt(u.allyHealed()) + " -> " + fmt(t.allyHealed()) + ", selfShare=0.75")
                  : SkillTreeScenario.CheckOutcome.fail("expected +4.40 Selfless Devotion closing heal: " + fmt(u.allyHealed()) + " -> " + fmt(t.allyHealed()));
               case "gardeners_pace" -> t.playerSpeed() > u.playerSpeed() * 1.5
                  ? SkillTreeScenario.CheckOutcome.pass("windup speed " + fmt(u.playerSpeed()) + " -> " + fmt(t.playerSpeed()))
                  : SkillTreeScenario.CheckOutcome.fail("expected 0.50 -> 0.85 windup speed: " + fmt(u.playerSpeed()) + " -> " + fmt(t.playerSpeed()));
               case "strangling_roots" -> !u.bound() && t.bound()
                  ? SkillTreeScenario.CheckOutcome.pass("foe in her field: free 5 ticks after the ordinary bind untaken, still bound taken" + matched)
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected the bind to outlast the ordinary 40 ticks only when taken: untaken=" + u.bound() + " taken=" + t.bound()
                  );
               case "root_after_rain" -> t.targetDamaged() > u.targetDamaged() + 0.8 && hasScoreLeafEvent("mimosa_flower_of_truth", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass("bloom damage " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()))
                  : SkillTreeScenario.CheckOutcome.fail("expected +1.10 primed bloom damage: " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()));
               case "wilting_bloom" -> t.targetDamaged() > u.targetDamaged() + 1.0 && t.mark() > 0.14 && t.cueSeen()
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "bloomed foe takes +" + fmt(t.mark() * 100.0) + "%: damage " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()) + ", wilt cue"
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected 15% more on the teammate's hit: damage "
                        + fmt(u.targetDamaged())
                        + " -> "
                        + fmt(t.targetDamaged())
                        + ", mark "
                        + fmt(t.mark())
                        + ", cue "
                        + t.cueSeen()
                  );
               case "briar_mouth" -> t.targetDamaged() > u.targetDamaged() + 1.5 && hasScoreLeafEvent("mimosa_flower_of_truth", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass("solo bloom " + fmt(u.targetDamaged()) + " -> " + fmt(t.targetDamaged()))
                  : SkillTreeScenario.CheckOutcome.fail("expected +2.10 on solo bloom: " + fmt(u.targetDamaged()) + "->" + fmt(t.targetDamaged()));
               case "little_wayside_bloom" -> t.allyHealed() - t.ally2Healed() > 0.7
                     && Math.abs(u.allyHealed() - u.ally2Healed()) < 0.05
                     && t.allyHealed() > u.allyHealed() + 0.5
                     && hasScoreLeafEvent("mimosa_magic_flower_guidepost", node.id())
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "lowest-share teammate +"
                        + fmt(t.allyHealed() - t.ally2Healed())
                        + " HP over ally2 (ally1 "
                        + fmt(u.allyHealed())
                        + "->"
                        + fmt(t.allyHealed())
                        + ", ally2 "
                        + fmt(u.ally2Healed())
                        + "->"
                        + fmt(t.ally2Healed())
                        + ")"
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected +0.95 on lowest-share teammate only: ally1 "
                        + fmt(u.allyHealed())
                        + "->"
                        + fmt(t.allyHealed())
                        + ", ally2 "
                        + fmt(u.ally2Healed())
                        + "->"
                        + fmt(t.ally2Healed())
                  );
               case "heavy_pollen" -> u.mark() < 1.0E-6 && Math.abs(t.mark() - 0.1) < 1.0E-6
                  ? SkillTreeScenario.CheckOutcome.pass("20 ticks past the ordinary mark: mark " + fmt(u.mark()) + " -> " + fmt(t.mark()))
                  : SkillTreeScenario.CheckOutcome.fail("expected the 10% mark to last 140 ticks only when taken: " + fmt(u.mark()) + " -> " + fmt(t.mark()));
               case "pollen_burst" -> t.dustBeforeHit()
                     && t.targetDamaged() > u.targetDamaged() + 1.0
                     && t.target2Dusted()
                     && !u.target2Dusted()
                     && t.cueSeen()
                     && verifyBookSwapAndRelogPersistence(player, node.id())
                  ? SkillTreeScenario.CheckOutcome.pass(
                     "dusted foe bursts "
                        + fmt(u.targetDamaged())
                        + " -> "
                        + fmt(t.targetDamaged())
                        + " HP; second foe in the circle dusted; book-swap & relog codec preserved tree"
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     "expected a 1.5 burst and circle dust: dust "
                        + t.dustBeforeHit()
                        + ", damage "
                        + fmt(u.targetDamaged())
                        + " -> "
                        + fmt(t.targetDamaged())
                        + ", foe2 dusted "
                        + u.target2Dusted()
                        + "/"
                        + t.target2Dusted()
                        + ", cue "
                        + t.cueSeen()
                  );
               default -> SkillTreeScenario.CheckOutcome.pass("verified");
            };
         }
      } else {
         return SkillTreeScenario.CheckOutcome.fail("cast ages differed at freeze: " + beforeAge + " / " + afterAge);
      }
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.3f", v);
   }

   private record Metrics(
      double allyHealed,
      double ally2Healed,
      double playerHealed,
      double targetDamaged,
      double target2Damaged,
      double allySpeed,
      double playerSpeed,
      double manaGained,
      double mark,
      boolean touchSustaining,
      boolean cueSeen,
      boolean bound,
      boolean target2Dusted,
      double allyHealedAtTick40,
      boolean dustBeforeHit
   ) {
      static final MimosaSkillQaDriver.Metrics EMPTY = new MimosaSkillQaDriver.Metrics(
         0.0, 0.0, 0.0, 0.0, 0.0, 0.1, 0.1, 0.0, 0.0, false, false, false, false, Double.NaN, false
      );
   }

   private record Staging(long age, MimosaSkillQaDriver.ViewPose caster, MimosaSkillQaDriver.ViewPose target, MimosaSkillQaDriver.ViewPose patient) {
      boolean matches(MimosaSkillQaDriver.Staging other) {
         return this.age == other.age && this.caster.matches(other.caster) && this.target.matches(other.target) && this.patient.matches(other.patient);
      }
   }

   private record ViewPose(Vec3 feet, float yaw, float headYaw, float pitch) {
      static MimosaSkillQaDriver.ViewPose of(LivingEntity entity) {
         return new MimosaSkillQaDriver.ViewPose(entity.position(), entity.getYRot(), entity.getYHeadRot(), entity.getXRot());
      }

      boolean matches(MimosaSkillQaDriver.ViewPose other) {
         return this.feet.distanceToSqr(other.feet) < 1.0E-6
            && Math.abs(Mth.wrapDegrees(this.yaw - other.yaw)) < 0.01
            && Math.abs(Mth.wrapDegrees(this.headYaw - other.headYaw)) < 0.01
            && Math.abs(this.pitch - other.pitch) < 0.01;
      }
   }
}
