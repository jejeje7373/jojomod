package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientMagnaEyeFire;
import com.blockclover.client.magic.vfx.CloverMagnaEffects;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MagnaSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static boolean registered;
   private final Map<String, MagnaSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, MagnaSkillQaDriver.Metrics> takenMetrics = new HashMap<>();
   @Nullable
   private MagnaSkillQaDriver.Metrics primaryMetrics;
   private double secondShotStartHp;
   private final Map<Boolean, Boolean> secondShotResults = new HashMap<>();
   private static final int SECOND_FIREBALL = 110;
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<LivingEntity> extraMobs = new ArrayList<>();
   private final List<String> movementIssues = new ArrayList<>();
   private double targetStartHp;
   private double fuelPreviousHp;
   private double fuelContactHpLost;
   private static final int FUEL_FIREBALL_TICK = 55;
   private Vec3 targetStartPos = Vec3.ZERO;
   private double playerStartHp;
   private Vec3 playerStartPos = Vec3.ZERO;
   private boolean lastDashAccepted;
   private boolean mittHitTwoSent;
   private double windFireballHpLost = -1.0;
   private int windFireballIcd = -1;
   private boolean windFireballCast;
   private final Map<Boolean, Double> stokedFireballHp = new HashMap<>();
   private final Map<Boolean, Integer> burnSample = new HashMap<>();
   private final MagnaDashQaCases dashCases = new MagnaDashQaCases();
   private final Map<Boolean, Double> turnAtLock = new HashMap<>();
   private final Map<Boolean, Boolean> slowedAfter = new HashMap<>();
   private final Map<Boolean, double[]> blastRingHp = new HashMap<>();
   private static final int STOKED_FIREBALL_TICK = 24;
   private static final int REKINDLE_SAMPLE_TICK = 130;
   private static final int SPREAD_SAMPLE_TICK = 100;

   private MagnaSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("magna", new MagnaSkillQaDriver());
      }
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      this.cleanupFixtures(level);
      this.dashCases.cleanup(level);
      if (!isTaken) {
         this.movementIssues.clear();
      }

      clearLane(level, player.blockPosition());
      this.primaryMetrics = null;
      this.secondShotResults.remove(isTaken);
      this.mittHitTwoSent = false;
      this.windFireballHpLost = -1.0;
      this.windFireballIcd = -1;
      this.windFireballCast = false;
      player.removeData(CloverAttachments.ROAD_TRINKETS);
      RewardChestEntity standingChest = RewardChests.standing(player);
      if (standingChest != null) {
         standingChest.discard();
      }

      level.getEntitiesOfClass(RewardChestEntity.class, player.getBoundingBox().inflate(32.0)).forEach(Entity::discard);
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      player.clearFire();
      player.setShiftKeyDown(false);
      player.setLastClientInput(Input.EMPTY);
      CloverCastService.cancel(player);
      CloverMagnaCombat.resetForQa(player);
      CloverMagnaCombat.resetForQa(target);
      clearCooldowns(player);
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         CloverMagnaEffects.clearForQa();
         if (mc.player != null) {
            BattleMode.resumeBook(mc.player);
         }
      });
      AttributeInstance maxHp = target.getAttribute(Attributes.MAX_HEALTH);
      if (maxHp != null) {
         maxHp.setBaseValue(200.0);
      }

      target.setHealth(200.0F);
      target.setDeltaMovement(Vec3.ZERO);
      target.clearFire();
      AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(1.0);
      }

      AttributeInstance spd = target.getAttribute(Attributes.MOVEMENT_SPEED);
      if (spd != null) {
         spd.setBaseValue(0.23);
      }

      if (target instanceof Mob mob) {
         mob.setNoAi(true);
         mob.getNavigation().stop();
      }

      this.stokedFireballHp.remove(isTaken);
      this.burnSample.remove(isTaken);
      Vec3 p = player.position();
      String id = node.id();
      switch (id) {
         case "outer_seam":
            this.spawnDummy(level, p.x, p.y, p.z + 7.5, 1.0);
            placeTarget(target, p.x + 3.85, p.y, p.z + 7.5);
            break;
         case "long_fly":
            this.spawnDummy(level, p.x, p.y, p.z + 7.5, 1.0);
            placeTarget(target, p.x + 4.75, p.y, p.z + 7.5);
            break;
         case "wick_line":
            this.spawnDummy(level, p.x, p.y, p.z + 7.0, 1.0);
            BlockState slab = (BlockState)Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
            BlockPos rimBase = BlockPos.containing(p.x + 2.0, p.y, p.z + 7.0);

            for (int dz = -1; dz <= 1; dz++) {
               this.saveAndSet(level, rimBase.offset(0, 0, dz), slab);
            }

            placeTarget(target, p.x + 2.22, p.y + 0.5, p.z + 7.0);
            break;
         case "extra_innings":
            placeTarget(target, p.x, p.y, p.z + 7.0);
            this.spawnDummy(level, p.x + 1.4, p.y, p.z + 7.0, 1.0);
            CloverMana.set(player, 20.0);
            break;
         case "crooked_stitch":
            placeTarget(target, p.x, p.y, p.z + 6.5);
            this.spawnDummy(level, p.x + 1.25, p.y, p.z + 6.5, 1.0);
            break;
         case "point_blank":
            placeTarget(target, p.x, p.y, p.z + 3.5);
            CloverMana.fill(player);
            break;
         case "stoked_embers":
            placeTarget(target, p.x, p.y, p.z + 11.0);
            CloverMana.fill(player);
            break;
         case "cold_cuff":
            placeTarget(target, p.x, p.y, p.z + 8.0);
            break;
         case "singe_the_hem":
            placeTarget(target, p.x + 6.0, p.y, p.z + 6.0);
            player.setRemainingFireTicks(160);
            break;
         case "cinder_return":
            placeTarget(target, p.x + 1.4, p.y, p.z - 0.8);
            CloverMana.set(player, 20.0);
            break;
         case "cinder_step":
            placeTarget(target, p.x, p.y, p.z + 3.5);
            if (kb != null) {
               kb.setBaseValue(0.0);
            }

            CloverMana.fill(player);
            break;
         case "dugout_slide":
            placeTarget(target, p.x + 5.0, p.y, p.z + 5.0);
            double end = isTaken ? 7.0 : 5.0;
            this.spawnDummy(level, p.x - 0.6, p.y, p.z + end + 1.7, 1.0);
            this.spawnDummy(level, p.x + 1.0, p.y, p.z + end + 2.5, 1.0);
            CloverMana.fill(player);
            break;
         case "infield_turn":
            placeTarget(target, p.x + 5.0, p.y, p.z + 5.0);
            CloverMana.fill(player);
            break;
         default:
            placeTarget(target, p.x, p.y, p.z + 7.0);
            CloverMana.fill(player);
      }

      player.setYRot(0.0F);
      player.setXRot(0.0F);
      player.setYHeadRot(0.0F);
      player.setYBodyRot(0.0F);
      faceCaster(target, player);
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      long now = level.getGameTime();
      level.getEntitiesOfClass(RewardChestEntity.class, player.getBoundingBox().inflate(32.0)).forEach(Entity::discard);
      this.targetStartHp = target.getHealth();
      this.targetStartPos = target.position();
      this.playerStartHp = player.getHealth();
      this.playerStartPos = player.position();
      this.lastDashAccepted = false;
      this.windFireballHpLost = -1.0;
      this.windFireballIcd = -1;
      this.windFireballCast = false;
      String id = node.id();
      int reviewed = SkillTreeScenario.primaryReviewMoment("magna", id);

      return switch (id) {
         case "hot_stitch" -> {
            castMagna(player, "magna_exploding_fireball");
            yield reviewed;
         }
         case "hot_count", "catching_blaze" -> {
            this.fuelPreviousHp = target.getHealth();
            this.fuelContactHpLost = 0.0;
            castMagna(player, "magna_exploding_buckshot");
            yield reviewed;
         }
         case "outer_seam", "long_fly" -> {
            castMagna(player, "magna_exploding_fireball");
            yield 42;
         }
         case "wick_line" -> {
            castMagna(player, "magna_exploding_fireball");
            yield reviewed;
         }
         case "point_blank" -> {
            castMagna(player, "magna_exploding_buckshot");
            yield reviewed;
         }
         case "stoked_embers" -> {
            this.lastDashAccepted = castStep(player);
            yield reviewed;
         }
         case "loose_laces" -> {
            castMagna(player, "magna_exploding_fireball");
            yield reviewed;
         }
         case "wind_in_the_furnace" -> {
            CloverMagnaCombat.strikeWindForQa(target, player, 3.0F, now);
            yield reviewed;
         }
         case "catchers_mitt" -> {
            player.invulnerableTime = 0;
            CloverMagnaCombat.strikeWindForQa(target, player, 3.0F, now);
            yield reviewed;
         }
         case "cold_cuff" -> {
            this.saveAndSet(level, player.blockPosition(), Blocks.FIRE.defaultBlockState());
            player.setRemainingFireTicks(160);
            yield reviewed;
         }
         case "sidearm" -> {
            restoreGroundContact(player);
            player.setLastClientInput(new Input(true, false, false, false, false, false, false));
            mc.execute(() -> mc.options.keyUp.setDown(true));
            castMagna(player, "magna_exploding_buckshot");
            yield 18;
         }
         case "crooked_stitch" -> {
            castMagna(player, "magna_exploding_buckshot");
            yield reviewed;
         }
         case "extra_innings" -> {
            castMagna(player, "magna_exploding_buckshot");
            yield reviewed;
         }
         case "cinder_step" -> {
            this.dashCases.begin(player, target);
            this.lastDashAccepted = castStep(player);
            yield 4;
         }
         case "dugout_slide" -> {
            this.lastDashAccepted = castStep(player);
            yield reviewed;
         }
         case "singe_the_hem" -> {
            CloverMagnaCombat.applySlowForQa(player, 200);
            this.lastDashAccepted = castStep(player);
            yield 14;
         }
         case "cinder_return" -> {
            this.lastDashAccepted = castStep(player);
            yield reviewed + 1;
         }
         case "infield_turn" -> {
            player.setLastClientInput(new Input(false, false, false, true, false, false, false));
            mc.execute(() -> mc.options.keyRight.setDown(true));
            this.lastDashAccepted = castStep(player);
            yield 10;
         }
         default -> {
            castMagna(player, "magna_exploding_fireball");
            yield 36;
         }
      };
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "hot_stitch" -> List.of(74);
         case "hot_count" -> List.of(144);
         case "wick_line" -> List.of(76);
         case "outer_seam" -> List.of(32);
         case "stoked_embers" -> List.of(66);
         case "packed_inferno" -> List.of(130);
         case "long_fly" -> List.of(8, 32, 139, 157);
         case "loose_laces" -> List.of(74);
         case "infield_turn" -> List.of(37, 41);
         case "singe_the_hem" -> List.of(42, 47, 72);
         case "crooked_stitch" -> List.of(64);
         case "extra_innings" -> List.of(55);
         case "wind_in_the_furnace" -> List.of(57);
         case "dugout_slide" -> List.of(14, 40, 45);
         case "cinder_step" -> MagnaDashQaCases.CAPTURES;
         default -> List.of();
      };
   }

   @Override
   public void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken, long elapsedTicks) {
      faceCaster(target, player);
      Minecraft mc = Minecraft.getInstance();
      String id = node.id();
      switch (id) {
         case "cold_cuff":
            if (elapsedTicks == 3L) {
               Vec3 off = this.playerStartPos.add(2.0, 0.0, 0.0);
               player.teleportTo(player.level(), off.x, off.y, off.z, Set.of(), 0.0F, 0.0F, true);
            }

            if (elapsedTicks == 8L) {
               this.savePrimary(player, target, id);
            }
            break;
         case "long_fly":
            if (elapsedTicks == 49L) {
               this.savePrimary(player, target, id);
            }

            if (elapsedTicks == 110L) {
               clearCooldowns(player);
               CloverMagnaCombat.resetForQa(target);
               target.setHealth(target.getMaxHealth());
               target.setDeltaMovement(Vec3.ZERO);
               Vec3 origin = this.playerStartPos;
               placeTarget(target, origin.x + 4.49, origin.y, origin.z + 7.5);
               this.secondShotStartHp = target.getHealth();
               CloverMana.fill(player);
               castMagna(player, "magna_exploding_fireball");
            }

            long age = elapsedTicks - 110L;
            if (age >= 27L && age < 47L) {
               target.move(MoverType.SELF, new Vec3(target.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.0, 0.0));
            }

            if (age == 47L) {
               this.secondShotResults.put(isTaken, target.getHealth() >= this.secondShotStartHp);
            }
            break;
         case "stoked_embers":
            if (elapsedTicks == 24L) {
               this.targetStartHp = target.getHealth();
               castMagna(player, "magna_exploding_fireball");
            }

            if (elapsedTicks == 64L) {
               this.stokedFireballHp.put(isTaken, this.targetStartHp - target.getHealth());
            }
            break;
         case "packed_inferno":
            if (elapsedTicks == 44L) {
               placeTarget(target, target.getX() + 6.0, target.getY(), target.getZ());
            }

            if (elapsedTicks == 130L) {
               this.burnSample.put(isTaken, CloverMagnaStatus.of(target).burnStacks());
            }
            break;
         case "catching_blaze":
            if (elapsedTicks == 55L) {
               this.spawnDummy(player.level(), target.getX() + 1.4, target.getY(), target.getZ(), 1.0);
               castMagna(player, "magna_exploding_fireball");
            }

            if (elapsedTicks == 100L && !this.extraMobs.isEmpty()) {
               this.burnSample.put(isTaken, CloverMagnaStatus.of(this.extraMobs.getLast()).burnStacks());
            }
            break;
         case "hot_count":
            if (elapsedTicks == 55L) {
               castMagna(player, "magna_exploding_fireball");
            }

            long fireballAge = elapsedTicks - 55L;
            CloverMagnaKit.Page page = CloverMagnaKit.page("magna_exploding_fireball");
            double hp = target.getHealth();
            if (fireballAge >= page.beat("release") && fireballAge <= page.beat("impact") + page.hit().ticks()) {
               this.fuelContactHpLost = Math.max(this.fuelContactHpLost, this.fuelPreviousHp - hp);
            }

            this.fuelPreviousHp = hp;
            break;
         case "loose_laces":
            if (elapsedTicks >= 15L && elapsedTicks <= 36L) {
               player.setLastClientInput(new Input(false, false, false, true, false, false, false));
               mc.execute(() -> mc.options.keyRight.setDown(true));
            }

            if (elapsedTicks == 36L) {
               this.savePrimary(player, target, id);
            }

            if (elapsedTicks == 43L) {
               this.resetMovementCase(player);
               castMagna(player, "magna_exploding_fireball");
            }

            if (elapsedTicks >= 57L && elapsedTicks <= 74L) {
               player.setLastClientInput(new Input(true, false, false, true, false, false, true));
               player.setSprinting(true);
               mc.execute(() -> {
                  mc.options.keyUp.setDown(true);
                  mc.options.keyRight.setDown(true);
                  mc.options.keySprint.setDown(true);
               });
            }
            break;
         case "sidearm":
            if (elapsedTicks >= 1L && elapsedTicks <= 18L) {
               player.setLastClientInput(new Input(true, false, false, false, false, false, false));
               mc.execute(() -> mc.options.keyUp.setDown(true));
            }
            break;
         case "infield_turn":
            if (elapsedTicks >= 1L && elapsedTicks <= 12L) {
               player.setLastClientInput(new Input(false, false, false, true, false, false, false));
               mc.execute(() -> mc.options.keyRight.setDown(true));
            }

            if (elapsedTicks == 8L) {
               this.turnAtLock.put(isTaken, CloverMagnaCombat.qaMetrics(player).dashTurnedDeg());
            }

            if (elapsedTicks == 12L) {
               this.savePrimary(player, target, id);
            }

            if (elapsedTicks == 28L) {
               this.resetMovementCase(player);
               this.lastDashAccepted = castStep(player);
            }

            if (elapsedTicks >= 28L && elapsedTicks <= 41L) {
               player.setLastClientInput(new Input(false, false, true, false, false, false, false));
               mc.execute(() -> mc.options.keyLeft.setDown(true));
            }

            if (elapsedTicks == 41L) {
               double turn = CloverMagnaCombat.qaMetrics(player).dashTurnedDeg();
               this.checkMovementCase(this.lastDashAccepted && (isTaken ? turn <= -30.0 : Math.abs(turn) < 1.0), id, isTaken, "left turn " + fmt(turn));
            }
            break;
         case "dugout_slide":
            if (elapsedTicks == 14L) {
               this.savePrimary(player, target, id);
            }

            if (elapsedTicks == 15L && this.extraMobs.size() >= 2) {
               this.blastRingHp.put(isTaken, new double[]{200.0 - this.extraMobs.get(0).getHealth(), 200.0 - this.extraMobs.get(1).getHealth()});
            }

            if (elapsedTicks == 31L) {
               this.startDashCase(player, true, 0);
            }

            if (elapsedTicks == 45L) {
               this.checkShortDash(player, id, isTaken);
            }
            break;
         case "singe_the_hem":
            if (elapsedTicks == 14L) {
               this.savePrimary(player, target, id);
               this.slowedAfter.put(isTaken, CloverMagnaCombat.slowedForQa(player));
            }

            if (elapsedTicks == 28L) {
               this.startDashCase(player, false, 45);
            }

            if (elapsedTicks == 42L) {
               int fire = player.getRemainingFireTicks();
               this.checkMovementCase(this.lastDashAccepted && (isTaken ? fire <= 0 : fire > 0), id, isTaken, "full extinguish fire=" + fire);
            }

            if (elapsedTicks == 58L) {
               this.startDashCase(player, true, 160);
            }

            if (elapsedTicks == 72L) {
               this.checkShortDash(player, id, isTaken);
               this.checkMovementCase(
                  player.getRemainingFireTicks() > 0 && CloverMagnaCombat.qaMetrics(player).fireCutRemoved() == 0,
                  id,
                  isTaken,
                  "short dash must preserve ordinary fire"
               );
            }
            break;
         case "wind_in_the_furnace":
            if (elapsedTicks >= 18L && !this.windFireballCast) {
               this.windFireballCast = true;
               castMagna(player, "magna_exploding_fireball");
            }

            if (elapsedTicks >= 57L && this.windFireballHpLost < 0.0) {
               this.windFireballHpLost = Math.max(0.0, this.targetStartHp - target.getHealth());
               this.windFireballIcd = CloverSkills.cooldownLeft(player, "magna_wind_in_the_furnace");
            }
            break;
         case "catchers_mitt":
            if (elapsedTicks >= 6L && !this.mittHitTwoSent) {
               this.mittHitTwoSent = true;
               player.invulnerableTime = 0;
               this.playerStartHp = player.getHealth();
               CloverMagnaCombat.strikeWindForQa(target, player, 3.0F, player.level().getGameTime());
            }
            break;
         case "cinder_step":
            if (isTaken) {
               this.dashCases.tick(player, target, elapsedTicks);
            }
      }
   }

   @Override
   public void onCaptureFrame(Minecraft mc, SkillTreeDef.Node node, boolean taken) {
      if (taken && "cinder_step".equals(node.id())) {
         this.dashCases.onCaptureFrame(mc);
      }
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      MagnaSkillQaDriver.Metrics snap = this.primaryMetrics != null ? this.primaryMetrics : this.sampleMetrics(player, target, node.id());
      if (isTaken) {
         this.takenMetrics.put(node.id(), snap);
      } else {
         this.untaken.put(node.id(), snap);
      }

      if (target instanceof Mob mob) {
         mob.setNoAi(true);
         mob.getNavigation().stop();
      }

      player.setShiftKeyDown(false);
      player.setLastClientInput(Input.EMPTY);
      mc.execute(() -> {
         mc.options.keyShift.setDown(false);
         clearMovementKeys(mc);
      });
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      MagnaSkillQaDriver.Metrics base = this.untaken.getOrDefault(node.id(), MagnaSkillQaDriver.Metrics.EMPTY);
      MagnaSkillQaDriver.Metrics cur = this.takenMetrics.getOrDefault(node.id(), this.sampleMetrics(player, target, node.id()));
      if (target instanceof Mob mob) {
         mob.setNoAi(true);
         mob.getNavigation().stop();
      }

      player.setShiftKeyDown(false);
      player.setLastClientInput(Input.EMPTY);
      mc.execute(() -> {
         mc.options.keyShift.setDown(false);
         clearMovementKeys(mc);
         ClientMagnaEyeFire.clear();
         CloverMagnaEffects.clearForQa();
      });
      this.cleanupFixtures(player.level());
      this.dashCases.cleanup(player.level());
      if (!this.movementIssues.isEmpty()) {
         return check(false, String.join(", ", this.movementIssues));
      } else {
         String var16 = node.id();

         return switch (var16) {
            case "hot_stitch" -> check(
               cur.targetHpLost() - base.targetHpLost() >= 1.0, "hot_stitch hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
            );
            case "cold_cuff" -> check(
               cur.combat().fireCutRemoved() > 0 && cur.cuffIcd() > 0 && base.playerFireTicks() > 20 && cur.playerFireTicks() <= 20,
               "cold_cuff cut="
                  + cur.combat().fireCutRemoved()
                  + " icd="
                  + cur.cuffIcd()
                  + " fire base="
                  + base.playerFireTicks()
                  + " taken="
                  + cur.playerFireTicks()
            );
            case "outer_seam" -> check(
               base.targetHpLost() < 0.01 && cur.targetHpLost() > 0.0,
               "outer_seam rim hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
            );
            case "loose_laces" -> check(
               base.combat().peakLace() <= 1.001 && cur.combat().peakLace() >= 1.29,
               "loose_laces mult base=" + fmt(base.combat().peakLace()) + " taken=" + fmt(cur.combat().peakLace())
            );
            case "hot_count" -> check(
               cur.targetHpLost() - base.targetHpLost() >= 1.45, "hot_count direct HP base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
            );
            case "wind_in_the_furnace" -> check(
               cur.targetHpLost() - base.targetHpLost() >= 1.5 && cur.windIcd() > 0,
               "wind_in_the_furnace hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost()) + " icd=" + cur.windIcd()
            );
            case "sidearm" -> check(
               Math.abs(base.combat().buckshotWalk() - 0.5) < 0.02 && Math.abs(cur.combat().buckshotWalk() - 0.8) < 0.02,
               "sidearm walk base=" + fmt(base.combat().buckshotWalk()) + " taken=" + fmt(cur.combat().buckshotWalk())
            );
            case "cinder_step" -> {
               List<String> issues = List.copyOf(this.dashCases.issues());
               yield check(
                  !base.dashAccepted() && cur.dashAccepted() && issues.isEmpty(),
                  "cinder_step accepted base="
                     + base.dashAccepted()
                     + " taken="
                     + cur.dashAccepted()
                     + (issues.isEmpty() ? "" : " FAIL: " + String.join(", ", issues))
                     + " | "
                     + this.dashCases.notes()
               );
            }
            case "extra_innings" -> check(
               cur.playerMana() - base.playerMana() >= 2.5, "extra_innings mana base=" + fmt(base.playerMana()) + " taken=" + fmt(cur.playerMana())
            );
            case "stoked_embers" -> {
               double baseHp = this.stokedFireballHp.getOrDefault(false, -1.0);
               double takenHp = this.stokedFireballHp.getOrDefault(true, -1.0);
               yield check(
                  cur.dashAccepted() && baseHp > 0.0 && takenHp - baseHp >= 2.4 && takenHp - baseHp <= 2.6,
                  "stoked_embers primed fireball hp base=" + fmt(baseHp) + " taken=" + fmt(takenHp)
               );
            }
            case "packed_inferno" -> check(
               this.burnSample.getOrDefault(false, -1) == 0 && this.burnSample.getOrDefault(true, 0) > 0,
               "packed_inferno burn at t130 base=" + this.burnSample.get(false) + " taken=" + this.burnSample.get(true)
            );
            case "point_blank" -> check(
               cur.targetHpLost() - base.targetHpLost() >= 0.34, "point_blank hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
            );
            case "catching_blaze" -> check(
               this.burnSample.getOrDefault(false, -1) >= 1 && this.burnSample.getOrDefault(true, 0) - this.burnSample.getOrDefault(false, 0) == 1,
               "catching_blaze neighbour burn base=" + this.burnSample.get(false) + " taken=" + this.burnSample.get(true)
            );
            case "wick_line" -> check(
               !base.targetScorched() && cur.targetScorched(), "wick_line scorched base=" + base.targetScorched() + " taken=" + cur.targetScorched()
            );
            case "singe_the_hem" -> check(
               cur.combat().fireCutRemoved() == 40
                  && Boolean.TRUE.equals(this.slowedAfter.get(false))
                  && Boolean.FALSE.equals(this.slowedAfter.get(true))
                  && base.playerFireTicks() > cur.playerFireTicks()
                  && cur.playerFireTicks() > 0
                  && cur.hemIcd() > 0,
               "singe_the_hem cut="
                  + cur.combat().fireCutRemoved()
                  + " slowed after base="
                  + this.slowedAfter.get(false)
                  + " taken="
                  + this.slowedAfter.get(true)
                  + " fire base="
                  + base.playerFireTicks()
                  + " taken="
                  + cur.playerFireTicks()
                  + " icd="
                  + cur.hemIcd()
            );
            case "crooked_stitch" -> check(
               cur.targetHpLost() - base.targetHpLost() >= 0.9, "crooked_stitch hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
            );
            case "infield_turn" -> {
               double turn = cur.combat().dashTurnedDeg();
               double atLock = this.turnAtLock.getOrDefault(true, Double.NaN);
               yield check(
                  Math.abs(base.combat().dashTurnedDeg()) < 1.0 && Math.abs(turn) >= 55.0 && Math.abs(turn) <= 60.5 && Math.abs(atLock - turn) < 0.5,
                  "infield_turn deg base=" + fmt(base.combat().dashTurnedDeg()) + " taken=" + fmt(turn) + " at t8=" + fmt(atLock)
               );
            }
            case "catchers_mitt" -> check(
               cur.combat().windMitigated() >= 1.2 && cur.playerHpLost() < base.playerHpLost() - 1.0,
               "catchers_mitt mitigated=" + fmt(cur.combat().windMitigated()) + " hp2 base=" + fmt(base.playerHpLost()) + " taken=" + fmt(cur.playerHpLost())
            );
            case "cinder_return" -> check(
               Math.abs(cur.playerMana() - base.playerMana() - 3.0) <= 0.1,
               "cinder_return mana base=" + fmt(base.playerMana()) + " taken=" + fmt(cur.playerMana())
            );
            case "long_fly" -> check(
               base.targetHpLost() < 0.01 && cur.targetHpLost() > 0.0 && this.bothSecondShotsPassed(),
               "long_fly rim hp base="
                  + fmt(base.targetHpLost())
                  + " taken="
                  + fmt(cur.targetHpLost())
                  + " escaped second blast="
                  + this.bothSecondShotsPassed()
            );
            case "dugout_slide" -> {
               String lifecycle = verifySwapAndSaveRoundTrip(player);
               double[] ringBase = this.blastRingHp.getOrDefault(false, new double[]{-1.0, -1.0});
               double[] ringTaken = this.blastRingHp.getOrDefault(true, new double[]{-1.0, -1.0});
               boolean ring = Math.abs(ringBase[0] - 2.5) <= 0.15
                  && ringBase[1] < 0.01
                  && Math.abs(ringTaken[0] - 4.0) <= 0.15
                  && Math.abs(ringTaken[1] - 4.0) <= 0.15;
               yield check(
                  Math.abs(base.combat().dashMoved() - 5.0) <= 0.15
                     && "done".equals(base.combat().dashEndReason())
                     && Math.abs(cur.combat().dashMoved() - 7.0) <= 0.15
                     && "done".equals(cur.combat().dashEndReason())
                     && base.dashCooldown() <= 240
                     && cur.dashCooldown() >= 280
                     && ring
                     && lifecycle == null,
                  "dugout_slide moved base="
                     + fmt(base.combat().dashMoved())
                     + "("
                     + base.combat().dashEndReason()
                     + ") taken="
                     + fmt(cur.combat().dashMoved())
                     + "("
                     + cur.combat().dashEndReason()
                     + ") cd base="
                     + base.dashCooldown()
                     + " taken="
                     + cur.dashCooldown()
                     + " blast r1.8/r2.7 base="
                     + fmt(ringBase[0])
                     + "/"
                     + fmt(ringBase[1])
                     + " taken="
                     + fmt(ringTaken[0])
                     + "/"
                     + fmt(ringTaken[1])
                     + (lifecycle == null ? " book swap + save codec=OK" : " lifecycleFail=" + lifecycle)
               );
            }
            default -> SkillTreeScenario.CheckOutcome.pass("ok");
         };
      }
   }

   private MagnaSkillQaDriver.Metrics sampleMetrics(ServerPlayer player, LivingEntity target, String nodeId) {
      double targetHpLost = "wind_in_the_furnace".equals(nodeId) && this.windFireballHpLost >= 0.0
         ? this.windFireballHpLost
         : Math.max(0.0, this.targetStartHp - target.getHealth());
      if ("hot_count".equals(nodeId)) {
         targetHpLost = this.fuelContactHpLost;
      }

      double targetPush = Math.hypot(target.getX() - this.targetStartPos.x, target.getZ() - this.targetStartPos.z);
      double playerHpLost = Math.max(0.0, this.playerStartHp - player.getHealth());
      double playerMoved = Math.hypot(player.getX() - this.playerStartPos.x, player.getZ() - this.playerStartPos.z);
      double mana = CloverMana.current(player);
      int fireTicks = player.getRemainingFireTicks();
      boolean scorched = CloverMagnaStatus.of(target).scorched();
      int dashCd = CloverSkills.cooldownLeft(player, "magna_cinder_step");
      int cuffIcd = CloverSkills.cooldownLeft(player, "magna_cold_cuff");
      int hemIcd = CloverSkills.cooldownLeft(player, "magna_singe_the_hem");
      int windIcd = "wind_in_the_furnace".equals(nodeId) && this.windFireballIcd >= 0
         ? this.windFireballIcd
         : CloverSkills.cooldownLeft(player, "magna_wind_in_the_furnace");
      return new MagnaSkillQaDriver.Metrics(
         targetHpLost,
         targetPush,
         playerHpLost,
         playerMoved,
         mana,
         fireTicks,
         scorched,
         dashCd,
         cuffIcd,
         hemIcd,
         windIcd,
         this.lastDashAccepted,
         CloverMagnaCombat.qaMetrics(player)
      );
   }

   private void resetMovementCase(ServerPlayer player) {
      ServerLevel level = player.level();
      CloverCastService.cancel(player);
      CloverMagnaCombat.resetForQa(player);
      clearCooldowns(player);
      CloverMana.fill(player);
      player.clearFire();
      player.setSprinting(false);
      player.setDeltaMovement(Vec3.ZERO);
      player.setLastClientInput(Input.EMPTY);
      player.teleportTo(level, this.playerStartPos.x, this.playerStartPos.y, this.playerStartPos.z, Set.of(), 0.0F, 0.0F, true);
      player.setOnGround(true);

      for (String kind : List.of("singe_the_hem_cut", "singe_the_hem_out")) {
         CloverSkills.endCue(player, kind, player);
      }

      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         clearMovementKeys(mc);
         ClientMagnaEyeFire.clear();
      });
   }

   private static void clearMovementKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
   }

   private void startDashCase(ServerPlayer player, boolean wall, int fireTicks) {
      this.resetMovementCase(player);
      if (wall) {
         this.placeStoneWall(player.level(), BlockPos.containing(this.playerStartPos.x, this.playerStartPos.y, this.playerStartPos.z + 2.0));
      }

      if (fireTicks > 0) {
         player.setRemainingFireTicks(fireTicks);
      }

      this.lastDashAccepted = castStep(player);
   }

   private void checkShortDash(ServerPlayer player, String id, boolean taken) {
      CloverMagnaCombat.QaMetrics dash = CloverMagnaCombat.qaMetrics(player);
      this.checkMovementCase(
         this.lastDashAccepted && "wall".equals(dash.dashEndReason()) && dash.dashMoved() < 5.0,
         id,
         taken,
         "cover stop " + dash.dashEndReason() + " distance=" + fmt(dash.dashMoved())
      );
   }

   private void checkMovementCase(boolean ok, String id, boolean taken, String detail) {
      if (!ok) {
         this.movementIssues.add(id + (taken ? " taken " : " untaken ") + detail);
      }
   }

   static boolean castStep(ServerPlayer player) {
      restoreGroundContact(player);
      return CloverSkills.tryCastSkillMove(player, "magna_cinder_step");
   }

   private static void restoreGroundContact(ServerPlayer player) {
      AABB box = player.getBoundingBox();
      AABB soles = new AABB(box.minX, box.minY - 0.001, box.minZ, box.maxX, box.minY, box.maxZ);
      if (!player.onGround() && player.level().getBlockCollisions(player, soles).iterator().hasNext()) {
         player.setOnGround(true);
      }
   }

   private static void castMagna(ServerPlayer player, String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book("magna");
      if (book != null) {
         CloverCastService.tryCastSkillMove(player, book, moveId);
      }
   }

   static void clearCooldowns(ServerPlayer player) {
      for (String family : new String[]{"magna_cinder_step", "magna_cold_cuff", "magna_singe_the_hem", "magna_wind_in_the_furnace"}) {
         CloverSkills.reduceCooldown(player, family, 10000);
      }

      player.getCooldowns().removeCooldown(BlockClover.id("magna_cinder_step"));
      player.getCooldowns().removeCooldown(BlockClover.id("magna_exploding_fireball"));
      player.getCooldowns().removeCooldown(BlockClover.id("magna_exploding_buckshot"));
   }

   private void spawnDummy(ServerLevel level, double x, double y, double z, double kbResist) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob != null) {
         mob.setNoAi(true);
         mob.setPersistenceRequired();
         AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
         if (maxHp != null) {
            maxHp.setBaseValue(200.0);
         }

         AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (kb != null) {
            kb.setBaseValue(kbResist);
         }

         mob.setHealth(200.0F);
         mob.snapTo(x, y, z, 180.0F, 0.0F);
         mob.setYHeadRot(180.0F);
         mob.setYBodyRot(180.0F);
         level.addFreshEntity(mob);
         this.extraMobs.add(mob);
      }
   }

   private static void placeTarget(LivingEntity target, double x, double y, double z) {
      target.snapTo(x, y, z, 180.0F, 0.0F);
      target.setYHeadRot(180.0F);
      target.setYBodyRot(180.0F);
   }

   private void savePrimary(ServerPlayer player, LivingEntity target, String id) {
      if (this.primaryMetrics == null) {
         this.primaryMetrics = this.sampleMetrics(player, target, id);
      }
   }

   private boolean bothSecondShotsPassed() {
      return Boolean.TRUE.equals(this.secondShotResults.get(false)) && Boolean.TRUE.equals(this.secondShotResults.get(true));
   }

   private static void faceCaster(LivingEntity target, ServerPlayer player) {
      Vec3 sight = player.getEyePosition().subtract(target.getEyePosition());
      if (!(sight.horizontalDistanceSqr() < 1.0E-6)) {
         float yaw = (float)Math.toDegrees(Math.atan2(-sight.x, sight.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(sight.y, sight.horizontalDistance())));
         target.setYRot(yaw);
         target.setYBodyRot(yaw);
         target.setYHeadRot(yaw);
         target.setXRot(pitch);
      }
   }

   private void placeStoneWall(ServerLevel level, BlockPos center) {
      for (int dx = -2; dx <= 2; dx++) {
         for (int dy = 0; dy <= 2; dy++) {
            this.saveAndSet(level, center.offset(dx, dy, 0), Blocks.STONE.defaultBlockState());
         }
      }
   }

   private void saveAndSet(ServerLevel level, BlockPos pos, BlockState state) {
      this.savedBlocks.putIfAbsent(pos, level.getBlockState(pos));
      level.setBlockAndUpdate(pos, state);
   }

   private static void clearLane(ServerLevel level, BlockPos origin) {
      for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-4, -3, -4), origin.offset(4, 4, 14))) {
         BlockState want = pos.getY() >= origin.getY()
            ? Blocks.AIR.defaultBlockState()
            : (pos.getY() == origin.getY() - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState());
         if (level.getBlockState(pos) != want && (want.isAir() || level.getBlockState(pos).isAir() || !level.getFluidState(pos).isEmpty())) {
            level.setBlockAndUpdate(pos, want);
         }
      }

      WorldBorder wb = level.getWorldBorder();
      if (wb.getSize() < 1000.0) {
         wb.setCenter(0.0, 0.0);
         wb.setSize(5.999997E7F);
      }
   }

   private void cleanupFixtures(ServerLevel level) {
      for (Entry<BlockPos, BlockState> entry : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(entry.getKey(), entry.getValue());
      }

      this.savedBlocks.clear();

      for (LivingEntity mob : this.extraMobs) {
         if (mob.isAlive()) {
            mob.discard();
         }
      }

      this.extraMobs.clear();
   }

   @Nullable
   private static String verifySwapAndSaveRoundTrip(ServerPlayer player) {
      int cdBefore = CloverSkills.cooldownLeft(player, "magna_cinder_step");
      if (cdBefore <= 200) {
         return "missing_cd=" + cdBefore;
      } else {
         CloverGrimoires.Book yuno = CloverGrimoires.book("yuno");
         CloverGrimoires.Book magna = CloverGrimoires.book("magna");
         CloverGrimoireItem yunoItem = CloverItems.GRIMOIRES
            .stream()
            .map(h -> (CloverGrimoireItem)h.get())
            .filter(g -> "yuno".equals(g.book().id()))
            .findFirst()
            .orElse(null);
         if (yuno != null && magna != null && yunoItem != null) {
            ItemStack prevMain = player.getMainHandItem().copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(yunoItem));
            CloverPlayerGrimoire.bind(player, yuno);
            CloverSkills.onContextChanged(player);
            boolean swappedOff = !"magna".equals(CloverSkills.of(player).book());
            player.setItemInHand(InteractionHand.MAIN_HAND, prevMain);
            CloverPlayerGrimoire.bind(player, magna);
            CloverSkills.onContextChanged(player);
            if (!swappedOff) {
               return "book_swap_did_not_switch";
            }

            if (CloverSkills.cooldownLeft(player, "magna_cinder_step") <= 200) {
               return "cd_lost_after_swap";
            }
         }

         SkillSave saved = CloverSkills.saveOf(player);
         Optional<JsonElement> encoded = SkillSave.CODEC.codec().encodeStart(JsonOps.INSTANCE, saved).result();
         if (encoded.isEmpty()) {
            return "save_encode_failed";
         } else {
            Optional<SkillSave> decoded = SkillSave.CODEC.codec().parse(JsonOps.INSTANCE, encoded.get()).result();
            if (decoded.isEmpty()) {
               return "save_decode_failed";
            } else {
               SkillSave roundTripped = decoded.get();
               return roundTripped.books().equals(saved.books()) && roundTripped.cooldownUntil().equals(saved.cooldownUntil())
                  ? null
                  : "save_roundtrip_mismatch";
            }
         }
      }
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private record Metrics(
      double targetHpLost,
      double targetPush,
      double playerHpLost,
      double playerMoved,
      double playerMana,
      int playerFireTicks,
      boolean targetScorched,
      int dashCooldown,
      int cuffIcd,
      int hemIcd,
      int windIcd,
      boolean dashAccepted,
      CloverMagnaCombat.QaMetrics combat
   ) {
      static final MagnaSkillQaDriver.Metrics EMPTY = new MagnaSkillQaDriver.Metrics(
         0.0, 0.0, 0.0, 0.0, 0.0, 0, false, 0, 0, 0, 0, false, CloverMagnaCombat.QaMetrics.EMPTY
      );
   }
}
