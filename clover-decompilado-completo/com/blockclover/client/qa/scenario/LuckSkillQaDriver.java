package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckMeleeRules;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.LuckSkillRules;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class LuckSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static boolean registered;
   private final Map<String, LuckSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, LuckSkillQaDriver.Metrics> taken = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<LuckSkillQaDriver.Action> scheduled = new ArrayList<>();
   @Nullable
   private LivingEntity primaryDummy;
   private boolean tickHooked;
   @Nullable
   private volatile LuckSkillQaDriver.WalkInput walkInput;
   @Nullable
   private KeyMapping heldWalkKey;
   private double targetStartHp;
   private double primaryStartHp;
   private double playerStartHp;
   private Vec3 playerStartPos = Vec3.ZERO;
   private double manaBeforeEvent;
   private double manaJumpMeasured;
   private double manaLostMeasured;
   private boolean sawActiveSpark;
   private boolean sawCuffArmed;
   private boolean sawQuickChangeArmed;
   private int dryRefundAge = -1;
   private double dryFirstRange;
   private double dryReceiptRange;
   private final Map<Boolean, Boolean> dryHandoffs = new HashMap<>();
   private static final List<String> VARIANTS = List.of(System.getProperty("blockclover.qa.variant", "").split(","));
   private final Map<Boolean, LuckSkillQaDriver.SparkProof> sparkProof = new HashMap<>();
   private final Map<Boolean, Integer> loneGlovesHits = new HashMap<>();
   private final Map<Boolean, Double> refundPrimaryGap = new HashMap<>();
   private final Map<Boolean, Integer> refundPrimaryHits = new HashMap<>();
   @Nullable
   private BlockPos sparkPillar;

   private static boolean pillar(String node) {
      return "skipping_spark".equals(node) && VARIANTS.contains("pillar");
   }

   private static boolean lone(String node) {
      return "forked_anklet".equals(node) && (VARIANTS.contains("lone_boots") || VARIANTS.contains("lone_gloves"));
   }

   private LuckSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("luck", new LuckSkillQaDriver());
      }
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      if (pillar(node.id())) {
         return List.of(60);
      } else if (lone(node.id())) {
         return List.of();
      } else {
         int lead = labLead(node.id(), captureAge(node.id()));
         String var4 = node.id();

         List<Integer> ages = switch (var4) {
            case "bright_sole" -> List.of(41);
            case "far_conductor" -> List.of(33, 40, 42);
            case "skipping_spark" -> List.of(33);
            case "copper_toe" -> List.of(52);
            case "copper_knuckles" -> List.of(54);
            case "blue_afterglow" -> List.of(55);
            case "dry_ground" -> List.of(37, 39, 43);
            default -> List.of();
         };
         return ages.stream().map(t -> t + lead).toList();
      }
   }

   private void ensureTickListener() {
      if (!this.tickHooked) {
         this.tickHooked = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            Minecraft mc = Minecraft.getInstance();
            LuckSkillQaDriver.WalkInput input = this.walkInput;
            KeyMapping desired = null;
            if (input != null && mc.level != null && mc.player != null && !mc.level.tickRateManager().isFrozen()) {
               long tick = mc.level.getGameTime();
               if (tick >= input.from() && tick < input.until()) {
                  desired = input.sideways() ? mc.options.keyRight : mc.options.keyDown;
               }
            }

            if (this.heldWalkKey != null && this.heldWalkKey != desired) {
               this.heldWalkKey.setDown(false);
            }

            if (desired != null) {
               desired.setDown(true);
            }

            this.heldWalkKey = desired;
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!this.scheduled.isEmpty()) {
               long now = e.getServer().overworld().getGameTime();
               List<LuckSkillQaDriver.Action> due = new ArrayList<>();
               this.scheduled.removeIf(a -> now >= a.atTick() && due.add(a));
               due.forEach(a -> a.run().run());
            }
         });
      }
   }

   private void schedule(long atTick, Runnable run) {
      this.scheduled.add(new LuckSkillQaDriver.Action(atTick, run));
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      this.ensureTickListener();
      ServerLevel level = player.level();
      this.scheduled.clear();
      this.walkInput = null;
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.hurtTime = 0;
      player.invulnerableTime = 0;
      player.setDeltaMovement(Vec3.ZERO);
      player.setShiftKeyDown(false);
      player.setSprinting(false);
      player.fallDistance = 0.0;
      CloverCastService.cancel(player);
      CloverLuckCombat.resetForQa(player, target, this.primaryDummy);
      this.cleanupFixtures(level);
      CloverMana.fill(player);
      prepMob(target);
      if (target instanceof Husk husk) {
         husk.setNoAi(true);
      }

      Vec3 p = player.position();
      String id = node.id();
      boolean far = "far_conductor".equals(id);
      boolean counter = "counterbeat".equals(id) || "closed_circuit".equals(id);
      boolean refund = "blue_afterglow".equals(id);
      this.sparkPillar = null;
      if ("dry_ground".equals(id)) {
         this.primaryDummy = spawnDummy(level, p.x, p.y, p.z + 3.0);
         placeMobFacing(target, p.x - 2.9, p.y, p.z + 5.5, p);
         AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (kb != null) {
            kb.setBaseValue(0.0);
         }
      } else if (refund) {
         this.primaryDummy = spawnDummy(level, p.x, p.y, p.z - 3.0);
         placeMobFacing(this.primaryDummy, p.x, p.y, p.z - 3.0, p.add(0.0, 0.0, -11.0));
         allowContactRecoil(this.primaryDummy);
         placeMobFacing(target, p.x + 1.45, p.y, p.z - 4.55, p.add(1.45, 0.0, -12.55));
      } else if (lone(id)) {
         if (ally != null) {
            placeMobFacing(ally, p.x + 25.0, p.y, p.z + 25.0, p);
         }

         placeMobFacing(target, p.x, p.y, p.z + (VARIANTS.contains("lone_gloves") ? 2.6 : 3.0), p);
         if (VARIANTS.contains("lone_gloves")) {
            allowContactRecoil(target);
         }
      } else if (isSecondarySparkNode(id)) {
         this.primaryDummy = spawnDummy(level, p.x, p.y, p.z + (far ? -3.0 : 2.0));
         if (far) {
            placeMobFacing(this.primaryDummy, p.x, p.y, p.z - 3.0, p);
            placeMobFacing(target, p.x + 2.35, p.y, p.z - 3.55, p);
         } else if (pillar(id)) {
            placeMobFacing(this.primaryDummy, p.x - 0.11, p.y, p.z + 2.13, p);
            placeMobFacing(target, p.x - 1.84, p.y, p.z + 3.07, p);
         } else {
            placeMobFacing(target, p.x - 1.35, p.y, p.z + 2.95, p);
         }
      } else if ("dancing_heel".equals(id)) {
         placeMobFacing(target, p.x, p.y, p.z + 3.0, p);
      } else if (isDodgeEvadeNode(id)) {
         placeMobFacing(target, p.x, p.y, p.z + (counter ? -2.5 : 2.5), p);
      } else if ("quick_change".equals(id) || "spare_current".equals(id) || "still_smiling".equals(id)) {
         placeMobFacing(target, p.x, p.y, p.z + 2.2, p);
      } else if ("copper_knuckles".equals(id)) {
         placeMobFacing(target, p.x, p.y, p.z + 2.2, p);
      } else {
         placeMobFacing(target, p.x, p.y, p.z + 2.0, p);
      }

      faceLane(player, !far && !counter && !refund ? 0.0F : 180.0F);
      player.setOnGround(true);
      double headroomMana = Math.max(25.0, CloverMana.max(player) - 10.0);
      switch (id) {
         case "forked_anklet":
            if (VARIANTS.contains("lone_gloves")) {
               if (!CloverSkills.of(player).active("street_current")) {
                  MinecraftServer server = level.getServer();
                  server.getCommands()
                     .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "clover skill learn street_current " + player.getScoreboardName()
                     );
                  if (!CloverSkills.of(player).active("street_current")) {
                     throw new IllegalStateException("Gloves fixture could not learn Sparking Fists");
                  }
               }

               CloverLuckCombat.qaPreEquip(player, "luck_thunder_god_gloves");
            } else {
               CloverLuckCombat.qaPreEquip(player, "luck_thunder_god_boots");
            }
            break;
         case "street_current":
            CloverLuckCombat.qaPreEquip(player, "luck_thunder_god_gloves");
            break;
         case "copper_toe":
         case "copper_knuckles":
            CloverMana.set(player, headroomMana);
            break;
         case "still_smiling":
            CloverLuckCombat.qaPreEquip(player, "luck_thunder_god_boots");
            CloverMana.set(player, CloverMana.max(player) * 0.2);
            break;
         case "blue_afterglow":
         case "dry_ground":
         case "closed_circuit":
            CloverLuckCombat.qaPreEquip(player, "luck_thunder_god_boots");
            CloverMana.set(player, headroomMana);
            CloverLuckCombat.qaAccrueUpkeep(player, 3.0);
            break;
         default:
            CloverLuckCombat.qaPreEquip(player, "luck_thunder_god_boots");
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      int age = captureAge(node.id());
      int lead = labLead(node.id(), age);
      if (lead == 0) {
         this.stage(player, target, node, isTaken, age);
      } else {
         this.schedule(player.level().getGameTime() + lead, () -> this.stage(player, target, node, isTaken, age));
      }

      return lead + age;
   }

   private static int labLead(String id, int age) {
      if (pillar(id)) {
         return 62 - age;
      } else if (lone(id)) {
         return (VARIANTS.contains("lone_gloves") ? 53 : 50) - age;
      } else {
         List<Integer> moments = SkillTreeScenario.reviewMoments("luck", id);
         return moments.isEmpty() ? 0 : Math.max(0, moments.getFirst() - age);
      }
   }

   private static int captureAge(String id) {
      if (pillar(id)) {
         return 44;
      } else if (lone(id)) {
         return VARIANTS.contains("lone_gloves") ? 35 : 32;
      } else {
         return switch (id) {
            case "bright_sole" -> 46;
            case "skipping_spark", "far_conductor" -> 43;
            case "street_current" -> 44;
            case "forked_anklet" -> 42;
            case "clear_air" -> 52;
            case "current_break" -> 48;
            case "blue_afterglow" -> 53;
            case "dancing_heel" -> 18;
            case "rain_runner" -> 16;
            case "too_slow" -> 6;
            case "counterbeat" -> 16;
            case "lightning_riposte" -> 8;
            case "dry_ground" -> 42;
            case "copper_toe" -> 50;
            case "live_ground" -> 31;
            case "laughing_retreat" -> 38;
            case "closed_circuit" -> 20;
            case "quick_change" -> 18;
            case "copper_knuckles" -> 51;
            case "spare_current" -> 4;
            case "still_smiling" -> 20;
            default -> 34;
         };
      }
   }

   private void stage(ServerPlayer player, LivingEntity target, SkillTreeDef.Node node, boolean isTaken, int waitTicks) {
      ServerLevel level = player.level();
      long now = level.getGameTime();
      this.targetStartHp = target.getHealth();
      this.primaryStartHp = this.primaryDummy != null ? this.primaryDummy.getHealth() : target.getHealth();
      this.playerStartHp = player.getHealth();
      this.playerStartPos = player.position();
      this.manaBeforeEvent = CloverMana.current(player);
      this.manaJumpMeasured = 0.0;
      this.manaLostMeasured = 0.0;
      this.sawActiveSpark = false;
      this.sawCuffArmed = false;
      this.sawQuickChangeArmed = false;
      String id = node.id();
      switch (id) {
         case "bright_sole":
            this.scheduleBootsChain(player, target, now, 0);
            break;
         case "skipping_spark":
         case "far_conductor":
         case "forked_anklet": {
            LivingEntity primary = this.primaryDummy != null ? this.primaryDummy : target;
            boolean gloves = lone(id) && VARIANTS.contains("lone_gloves");
            if (gloves) {
               this.scheduleGlovesChain(player, primary, now, 0);
               this.trackContactRecoil(primary, now, waitTicks, isTaken, this.loneGlovesHits);
            } else {
               this.scheduleBootsChain(player, primary, now, 0);
            }

            this.schedule(now + (lone(id) ? waitTicks : 36), () -> {
               if (CloverLuckCombat.qaSnapshot(player).activeSparks() > 0) {
                  this.sawActiveSpark = true;
               }
            });
            if (pillar(id)) {
               this.schedule(now + 35L, () -> {
                  BlockPos at = BlockPos.containing(primary.position().lerp(target.position(), 0.5));
                  this.sparkPillar = at;
                  this.saveAndSet(level, at, Blocks.STONE.defaultBlockState());
                  this.saveAndSet(level, at.above(), Blocks.STONE.defaultBlockState());
               });
            }
            break;
         }
         case "street_current": {
            LivingEntity primary = this.primaryDummy != null ? this.primaryDummy : target;
            this.scheduleGlovesChain(player, primary, now, 0);
            this.schedule(now + 38L, () -> {
               if (CloverLuckCombat.qaSnapshot(player).activeSparks() > 0) {
                  this.sawActiveSpark = true;
               }
            });
            break;
         }
         case "clear_air": {
            LivingEntity primary = this.primaryDummy != null ? this.primaryDummy : target;
            this.scheduleBootsChain(player, primary, now, 0);
            this.schedule(now + 35L, () -> {
               if (CloverLuckCombat.qaSnapshot(player).activeSparks() > 0) {
                  this.sawActiveSpark = true;
               }

               Vec3 moved = target.position().add(-2.0, 0.0, 0.0);
               placeMobFacing(target, moved.x, moved.y, moved.z, player.position());
            });
            break;
         }
         case "current_break": {
            LivingEntity primary = this.primaryDummy != null ? this.primaryDummy : target;
            player.setShiftKeyDown(true);
            this.scheduleBootsChain(player, primary, now, 0);
            this.schedule(now + 38L, () -> {
               if (CloverLuckCombat.qaSnapshot(player).activeSparks() > 0) {
                  this.sawActiveSpark = true;
               }
            });
            break;
         }
         case "blue_afterglow": {
            LivingEntity primary = this.primaryDummy != null ? this.primaryDummy : target;
            this.scheduleBootsChain(player, primary, now, 0);
            this.trackContactRecoil(primary, now, waitTicks, isTaken, this.refundPrimaryHits);
            this.schedule(now + 40L, () -> this.manaBeforeEvent = CloverMana.current(player));
            this.schedule(now + 42L, () -> this.manaJumpMeasured = CloverMana.current(player) - this.manaBeforeEvent);
            this.schedule(
               now + captureAge(node.id()),
               () -> this.refundPrimaryGap.put(isTaken, Math.hypot(primary.getX() - player.getX(), primary.getZ() - player.getZ()))
            );
            break;
         }
         case "dancing_heel":
            CloverLuckCombat.defend(player, 2, 1, 0);
            this.schedule(now + 3L, () -> target.swing(InteractionHand.MAIN_HAND));
            break;
         case "rain_runner":
            this.triggerDodgeEvade(player, target, now);
            this.schedule(now + 9L, () -> {
               placeMobFacing(target, player.getX(), player.getY(), player.getZ() + 2.0, player.position());
               CloverLuckCombat.melee(player, 0.0F, target.getId());
            });
            break;
         case "too_slow":
            this.triggerDodgeEvade(player, target, now);
            break;
         case "counterbeat":
            this.triggerDodgeEvade(player, target, now);
            this.schedule(now + 9L, () -> strikeFromLabApproach(player, target));
            break;
         case "lightning_riposte":
            placeMobFacing(target, player.getX(), player.getY(), player.getZ() + 2.0, player.position());
            CloverLuckCombat.defend(player, 2, 1, 0);
            this.schedule(now + 2L, () -> target.swing(InteractionHand.MAIN_HAND));
            break;
         case "dry_ground":
            CloverLuckCombat.cast(player, "luck_lightning_blitz");
            LivingEntity attacker = this.primaryDummy;
            this.schedule(now + 9L, () -> {
               player.setOnGround(true);
               placeMobFacing(attacker, player.getX(), player.getY(), player.getZ() + 3.1, player.position());
               CloverLuckCombat.defend(player, 2, 1, 0);
            });
            this.schedule(now + 12L, () -> attacker.swing(InteractionHand.MAIN_HAND));
            this.schedule(now + 15L, () -> {
               placeMobFacing(target, player.getX(), player.getY(), player.getZ() + 3.55, player.position());
               this.dryFirstRange = player.position().subtract(target.position()).horizontalDistance();
               CloverLuckCombat.melee(player, 0.0F, target.getId());
            });
            this.schedule(now + 24L, () -> CloverLuckCombat.melee(player, 0.0F, target.getId()));
            this.schedule(
               now + 32L,
               () -> {
                  boolean switched = CloverLuckCombat.cast(player, "luck_thunder_god_boots")
                     && CloverLuckCombat.cast(player, "luck_thunder_god_gloves")
                     && CloverLuckCombat.melee(player, 0.0F, target.getId());
                  this.dryHandoffs.put(isTaken, switched);
               }
            );
            this.schedule(now + 34L, () -> this.manaBeforeEvent = CloverMana.current(player));
            this.schedule(now + 36L, () -> {
               this.manaJumpMeasured = CloverMana.current(player) - this.manaBeforeEvent;
               this.dryReceiptRange = player.position().subtract(target.position()).horizontalDistance();
            });
            this.dryRefundAge = -1;
            this.schedule(
               now + 37L,
               () -> this.dryRefundAge = CloverSkills.cuesVisibleTo(player, player)
                  .stream()
                  .filter(cue -> "dry_ground".equals(cue.kind()) && "luck_thunder_god_gloves".equals(cue.data().get("move")))
                  .mapToInt(cue -> (int)(cue.from() - now))
                  .findFirst()
                  .orElse(-1)
            );
            break;
         case "live_ground":
            this.triggerDodgeEvade(player, target, now);
            this.schedule(now + 6L, () -> {
               CloverLuckCombat.cast(player, "luck_thunder_god_boots");
               CloverLuckCombat.cast(player, "luck_thunder_god_gloves");
               placeMobFacing(target, player.getX(), player.getY(), player.getZ() + 2.0, player.position());
            });
            this.schedule(now + 13L, () -> CloverLuckCombat.melee(player, 0.0F, target.getId()));
            this.schedule(now + 22L, () -> {
               if (CloverLuckCombat.qaSnapshot(player).cuffArmed()) {
                  this.sawCuffArmed = true;
               }
            });
            this.schedule(now + 25L, () -> {
               placeMobFacing(target, player.getX(), player.getY(), player.getZ() + 0.92, player.position());
               target.swing(InteractionHand.MAIN_HAND);
            });
            this.schedule(now + 28L, () -> {
               this.playerStartHp = player.getHealth();
               player.hurtServer(level, level.damageSources().mobAttack(target), 3.0F);
            });
            break;
         case "laughing_retreat":
            HitStun.guard(target, now + 45L);
            this.scheduleBootsChain(player, target, now, 0);
            break;
         case "closed_circuit":
            this.triggerDodgeEvade(player, target, now);
            this.schedule(now + 9L, () -> strikeFromLabApproach(player, target));
            this.schedule(now + 13L, () -> this.manaBeforeEvent = CloverMana.current(player));
            this.schedule(now + 15L, () -> this.manaJumpMeasured = CloverMana.current(player) - this.manaBeforeEvent);
            break;
         case "copper_toe":
            CloverLuckCombat.cast(player, "luck_thunder_god_boots");
            this.scheduleBootsChain(player, target, now, 7);
            this.schedule(now + 37L, () -> this.manaBeforeEvent = CloverMana.current(player));
            this.schedule(now + 39L, () -> this.manaJumpMeasured = CloverMana.current(player) - this.manaBeforeEvent);
            break;
         case "quick_change":
            CloverLuckCombat.cast(player, "luck_thunder_god_boots");
            this.schedule(now + 2L, () -> {
               CloverLuckCombat.cast(player, "luck_thunder_god_gloves");
               if (CloverLuckCombat.qaSnapshot(player).quickChangeArmed()) {
                  this.sawQuickChangeArmed = true;
               }
            });
            this.schedule(now + 10L, () -> CloverLuckCombat.melee(player, 0.0F, target.getId()));
            break;
         case "copper_knuckles":
            CloverLuckCombat.cast(player, "luck_thunder_god_gloves");
            this.scheduleGlovesChain(player, target, now, 7);
            this.schedule(now + 39L, () -> this.manaBeforeEvent = CloverMana.current(player));
            this.schedule(now + 41L, () -> this.manaJumpMeasured = CloverMana.current(player) - this.manaBeforeEvent);
            break;
         case "spare_current":
            CloverLuckCombat.cast(player, "luck_thunder_god_boots");
            this.schedule(now + 2L, () -> {
               double before = CloverMana.current(player);
               CloverLuckCombat.cast(player, "luck_thunder_god_gloves");
               this.manaLostMeasured = before - CloverMana.current(player);
            });
            break;
         case "still_smiling":
            this.manaBeforeEvent = CloverMana.current(player);
            this.schedule(now + 19L, () -> this.manaLostMeasured = this.manaBeforeEvent - CloverMana.current(player));
            break;
         default:
            this.scheduleBootsChain(player, target, now, 0);
      }

      Map<String, LuckSkillQaDriver.Metrics> dest = isTaken ? this.taken : this.untaken;
      switch (id) {
         case "bright_sole":
            this.walkInput = new LuckSkillQaDriver.WalkInput(now + 37L, now + waitTicks + 1L, true);
            break;
         case "clear_air":
            this.walkInput = new LuckSkillQaDriver.WalkInput(now + 48L, now + waitTicks, true);
            break;
         case "dancing_heel":
            this.walkInput = new LuckSkillQaDriver.WalkInput(now + 5L, now + waitTicks + 1L, false);
            break;
         case "laughing_retreat":
            this.walkInput = new LuckSkillQaDriver.WalkInput(now + 32L, now + waitTicks, false);
            break;
         default:
            this.walkInput = null;
      }

      dest.remove(id);
      this.schedule(now + waitTicks, () -> dest.put(id, this.sampleMetrics(player, target)));
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      if (lone(node.id()) || pillar(node.id())) {
         List<SkillCueState> cues = CloverSkills.cuesVisibleTo(player, target);
         boolean contact = cues.stream().anyMatch(cue -> cue.kind().equals("overcharged_contact") && cue.id() == target.getId());
         BlockPos wall = this.sparkPillar;
         boolean snuff = wall != null
            && player.level().getBlockState(wall).is(Blocks.STONE)
            && cues.stream().anyMatch(cue -> cue.kind().equals("cover") && new AABB(wall).expandTowards(0.0, 1.0, 0.0).inflate(0.001).contains(cue.pos()));
         this.sparkProof
            .put(isTaken, new LuckSkillQaDriver.SparkProof(this.sawActiveSpark || CloverLuckCombat.qaSnapshot(player).activeSparks() > 0, contact, snuff));
      }

      Map<String, LuckSkillQaDriver.Metrics> dest = isTaken ? this.taken : this.untaken;
      dest.put(node.id(), this.sampleMetrics(player, target));
      this.walkInput = null;
      this.scheduled.clear();
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      LuckSkillQaDriver.Metrics u = this.untaken.getOrDefault(node.id(), LuckSkillQaDriver.Metrics.EMPTY);
      LuckSkillQaDriver.Metrics t = this.taken.getOrDefault(node.id(), this.sampleMetrics(player, target));
      String id = node.id();

      return switch (id) {
         case "bright_sole" -> {
            boolean strafeOk = t.snap().strafePct() >= 9.9 && u.snap().strafePct() < 0.1 && t.strafeMul() > u.strafeMul() + 0.09;
            String chainCheck = this.verifyBootsFourKickChainMatrix(player, target);
            boolean ok = strafeOk && chainCheck == null;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format(
                     "strafe %.2fx -> %.2fx (+%.0f%%) + Boots 4-kick chain matrix (1.5/2/3/4b, wall, moving, miss) OK",
                     u.strafeMul(),
                     t.strafeMul(),
                     t.snap().strafePct()
                  )
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("strafeOk=%s (u=%.2fx t=%.2fx pct=%.1f) chain=%s", strafeOk, u.strafeMul(), t.strafeMul(), t.snap().strafePct(), chainCheck)
               );
         }
         case "skipping_spark" -> {
            if (pillar(id)) {
               LuckSkillQaDriver.SparkProof before = this.sparkProof.get(false);
               LuckSkillQaDriver.SparkProof after = this.sparkProof.get(true);
               boolean ok = before != null
                  && after != null
                  && !before.launched()
                  && !before.snuffAtPillar()
                  && after.launched()
                  && after.snuffAtPillar()
                  && u.primaryHpLost() > 0.0
                  && t.primaryHpLost() > 0.0
                  && u.targetHpLost() == 0.0
                  && t.targetHpLost() == 0.0;
               String detail = String.format(
                  "stone pillar %s, spark %s -> %s, secondary damage %.2f -> %.2f", this.sparkPillar, before, after, u.targetHpLost(), t.targetHpLost()
               );
               this.restoreTempBlocks(player.level());
               yield ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
            } else {
               boolean dmgOk = u.targetHpLost() < 0.05 && t.targetHpLost() >= 2.4 && t.sawActiveSpark();
               String coverErr = this.verifyCoverWallSnuff(player, target);
               boolean ok = dmgOk && coverErr == null;
               yield ok
                  ? SkillTreeScenario.CheckOutcome.pass(String.format("foe2 dmg %.2f -> %.2f HP + wall cover snuff OK", u.targetHpLost(), t.targetHpLost()))
                  : SkillTreeScenario.CheckOutcome.fail(
                     String.format("uDmg=%.2f tDmg=%.2f sawSpark=%s coverErr=%s", u.targetHpLost(), t.targetHpLost(), t.sawActiveSpark(), coverErr)
                  );
            }
         }
         case "street_current" -> {
            boolean dmgOk = u.targetHpLost() < 0.05 && t.targetHpLost() >= 2.4 && t.sawActiveSpark();
            boolean fullChargeClean = LuckSkillRules.tryStartSkippingSpark(
                  new LuckSkillRules.FighterSkills(),
                  99,
                  "qa",
                  true,
                  true,
                  3,
                  false,
                  "p",
                  1,
                  0.0,
                  0.0,
                  0.0,
                  List.of(new LuckSkillRules.SparkCandidate("s", 2, 1.5, 0.0, 0.0, 0.0)),
                  (c, o) -> true,
                  100L,
                  CloverSkills.of(player)
               )
               == null;
            boolean ok = dmgOk && fullChargeClean;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("Gloves foe2 dmg %.2f -> %.2f HP; Full Charge excluded", u.targetHpLost(), t.targetHpLost()))
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("uDmg=%.2f tDmg=%.2f sawSpark=%s fullChargeClean=%s", u.targetHpLost(), t.targetHpLost(), t.sawActiveSpark(), fullChargeClean)
               );
         }
         case "clear_air" -> {
            boolean ok = t.targetHpLost() < 0.05 && t.snap().strafePct() >= 17.9 && t.strafeMul() > u.strafeMul() + 0.07;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("missed spark -> strafe %.2fx -> %.2fx (+%.0f%%)", u.strafeMul(), t.strafeMul(), t.snap().strafePct())
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("tDmg=%.2f uStrafe=%.2fx tStrafe=%.2fx pct=%.1f", t.targetHpLost(), u.strafeMul(), t.strafeMul(), t.snap().strafePct())
               );
         }
         case "far_conductor" -> {
            boolean ok = u.targetHpLost() < 0.05 && t.targetHpLost() >= 2.4;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("extended hop: untaken %.2f HP -> taken %.2f HP", u.targetHpLost(), t.targetHpLost()))
               : SkillTreeScenario.CheckOutcome.fail(String.format("extended hop mismatch: uDmg=%.2f tDmg=%.2f", u.targetHpLost(), t.targetHpLost()));
         }
         case "current_break" -> {
            boolean ok = u.targetHpLost() >= 2.4 && u.targetSlow() < 0.01 && t.targetHpLost() < 0.05 && t.targetSlow() >= 0.19 && t.targetSlowTicks() >= 15L;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("sneak spark: dmg %.2f -> 0, slow %.0f%% (%dt left)", u.targetHpLost(), t.targetSlow() * 100.0, t.targetSlowTicks())
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format(
                     "uDmg=%.2f uSlow=%.2f tDmg=%.2f tSlow=%.2f tTicks=%d",
                     u.targetHpLost(),
                     u.targetSlow(),
                     t.targetHpLost(),
                     t.targetSlow(),
                     t.targetSlowTicks()
                  )
               );
         }
         case "blue_afterglow" -> {
            int baseHits = this.refundPrimaryHits.getOrDefault(false, 0);
            int trainedHits = this.refundPrimaryHits.getOrDefault(true, 0);
            boolean ok = u.manaJump() <= 0.15 && t.manaJump() >= 1.75 && baseHits == 4 && trainedHits == 4;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format(
                     "spark mana reclaim: untaken %.2f -> taken +%.2f; four hits each, primary gap at t92 %.2f/%.2f blocks",
                     u.manaJump(),
                     t.manaJump(),
                     this.refundPrimaryGap.getOrDefault(false, Double.NaN),
                     this.refundPrimaryGap.getOrDefault(true, Double.NaN)
                  )
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("mana reclaim u=%.2f t=%.2f; primary contacts %d/%d", u.manaJump(), t.manaJump(), baseHits, trainedHits)
               );
         }
         case "forked_anklet" -> {
            if (lone(id)) {
               LuckSkillQaDriver.SparkProof before = this.sparkProof.get(false);
               LuckSkillQaDriver.SparkProof after = this.sparkProof.get(true);
               double bonus = CloverSkills.of(player).maxParam("luck_forked_anklet", "finisher_bonus_hp", 0.0);
               double delta = t.primaryHpLost() - u.primaryHpLost();
               boolean ok = before != null
                  && after != null
                  && !before.launched()
                  && !after.launched()
                  && !before.contact()
                  && after.contact()
                  && u.primaryHpLost() > 0.0
                  && bonus > 0.0
                  && Math.abs(delta - bonus) < 0.05
                  && (!VARIANTS.contains("lone_gloves") || this.loneGlovesHits.getOrDefault(false, 0) == 4 && this.loneGlovesHits.getOrDefault(true, 0) == 4);
               String detail = String.format(
                  "%s, primary %.2f -> %.2f (tree bonus %.2f), contact gap %.3fb, Gloves hits %s, spark %s -> %s",
                  String.join(",", VARIANTS),
                  u.primaryHpLost(),
                  t.primaryHpLost(),
                  bonus,
                  player.position().subtract(target.position()).horizontalDistance(),
                  this.loneGlovesHits,
                  before,
                  after
               );
               yield ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
            } else {
               boolean primaryOk = t.primaryHpLost() >= u.primaryHpLost() + 0.9;
               boolean secondaryOk = t.targetHpLost() >= u.targetHpLost() + 0.65;
               boolean ok = primaryOk && secondaryOk;
               yield ok
                  ? SkillTreeScenario.CheckOutcome.pass(
                     String.format(
                        "primary %.2f -> %.2f (+%.2f), forked foe2 %.2f -> %.2f HP",
                        u.primaryHpLost(),
                        t.primaryHpLost(),
                        t.primaryHpLost() - u.primaryHpLost(),
                        u.targetHpLost(),
                        t.targetHpLost()
                     )
                  )
                  : SkillTreeScenario.CheckOutcome.fail(
                     String.format("uPrim=%.2f tPrim=%.2f uSec=%.2f tSec=%.2f", u.primaryHpLost(), t.primaryHpLost(), u.targetHpLost(), t.targetHpLost())
                  );
            }
         }
         case "dancing_heel" -> {
            boolean ok = u.snap().retreatPct() < 0.1 && t.snap().retreatPct() >= 9.9 && t.retreatMul() > u.retreatMul() + 0.09;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("dodge evade -> retreat %.2fx -> %.2fx (+%.0f%%)", u.retreatMul(), t.retreatMul(), t.snap().retreatPct())
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("dodgeSeq=%d uRet=%.2fx tRet=%.2fx pct=%.1f", t.snap().dodgeSuccessSeq(), u.retreatMul(), t.retreatMul(), t.snap().retreatPct())
               );
         }
         case "rain_runner" -> {
            boolean ok = !u.snap().upkeepPaused() && t.snap().upkeepPaused() && t.snap().upkeepFreeTicks() >= 10L;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("Boots upkeep paused (%dt remaining) after dodge-kick", t.snap().upkeepFreeTicks()))
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format(
                     "uPaused=%s tPaused=%s free=%dt dodgeSeq=%d",
                     u.snap().upkeepPaused(),
                     t.snap().upkeepPaused(),
                     t.snap().upkeepFreeTicks(),
                     t.snap().dodgeSuccessSeq()
                  )
               );
         }
         case "too_slow" -> {
            boolean ok = u.dodgeReadyLeft() >= 15L && t.dodgeReadyLeft() <= 8L;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("dodge cooldown cut: untaken %dt -> taken %dt left", u.dodgeReadyLeft(), t.dodgeReadyLeft()))
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("uReadyLeft=%dt tReadyLeft=%dt dodgeSeq=%d", u.dodgeReadyLeft(), t.dodgeReadyLeft(), t.snap().dodgeSuccessSeq())
               );
         }
         case "counterbeat" -> {
            boolean ok = t.targetHpLost() >= u.targetHpLost() + 0.85;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("post-dodge M1 dmg %.2f -> %.2f (+%.2f HP)", u.targetHpLost(), t.targetHpLost(), t.targetHpLost() - u.targetHpLost())
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("uDmg=%.2f tDmg=%.2f dodgeSeq=%d", u.targetHpLost(), t.targetHpLost(), t.snap().dodgeSuccessSeq())
               );
         }
         case "lightning_riposte" -> {
            boolean ok = u.targetHpLost() < 0.05 && t.targetHpLost() >= 1.4;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("dodge riposte zap: untaken %.2f -> taken %.2f HP", u.targetHpLost(), t.targetHpLost()))
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("uDmg=%.2f tDmg=%.2f dodgeSeq=%d", u.targetHpLost(), t.targetHpLost(), t.snap().dodgeSuccessSeq())
               );
         }
         case "dry_ground" -> {
            boolean ok = u.manaJump() <= 0.15
               && t.manaJump() >= 1.75
               && !t.snap().boots()
               && t.snap().gloves()
               && this.dryRefundAge == 35
               && Boolean.TRUE.equals(this.dryHandoffs.get(false))
               && Boolean.TRUE.equals(this.dryHandoffs.get(true));
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format(
                     "Gloves #4 after dry dodge: %.2f -> +%.2f mana, Gloves receipt at t%d, range %.3fb to %.3fb after contact",
                     u.manaJump(),
                     t.manaJump(),
                     35 + this.dryRefundAge,
                     this.dryFirstRange,
                     this.dryReceiptRange
                  )
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format(
                     "uMana=%.2f tMana=%.2f drySeq=%d Gloves receipt age=%d, page handoffs=%s",
                     u.manaJump(),
                     t.manaJump(),
                     t.snap().dryDodgeSuccessSeq(),
                     this.dryRefundAge,
                     this.dryHandoffs
                  )
               );
         }
         case "live_ground" -> {
            double absorbed = u.playerHpLost() - t.playerHpLost();
            boolean ok = t.sawCuffArmed() && absorbed >= 1.4;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("cuff armed & absorbed %.2f HP (player lost %.2f -> %.2f)", absorbed, u.playerHpLost(), t.playerHpLost())
               )
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("cuffArmed=%s uLost=%.2f tLost=%.2f absorbed=%.2f", t.sawCuffArmed(), u.playerHpLost(), t.playerHpLost(), absorbed)
               );
         }
         case "laughing_retreat" -> {
            boolean ok = u.snap().retreatPct() < 0.1 && t.snap().retreatPct() >= 21.9 && t.retreatMul() > u.retreatMul() + 0.2;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("guarded finisher -> retreat %.2fx -> %.2fx (+%.0f%%)", u.retreatMul(), t.retreatMul(), t.snap().retreatPct())
               )
               : SkillTreeScenario.CheckOutcome.fail(String.format("uRet=%.2fx tRet=%.2fx pct=%.1f", u.retreatMul(), t.retreatMul(), t.snap().retreatPct()));
         }
         case "closed_circuit" -> {
            double bonusRemoved = u.targetHpLost() - t.targetHpLost();
            boolean ok = bonusRemoved >= 0.85 && u.manaJump() <= 0.15 && t.manaJump() >= 1.75;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("replaced +%.2f HP counter with +%.2f mana reclaim", bonusRemoved, t.manaJump()))
               : SkillTreeScenario.CheckOutcome.fail(
                  String.format("uDmg=%.2f tDmg=%.2f uMana=%.2f tMana=%.2f", u.targetHpLost(), t.targetHpLost(), u.manaJump(), t.manaJump())
               );
         }
         case "copper_toe" -> {
            boolean ok = u.manaJump() <= 0.15 && t.manaJump() >= 2.75;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("first Boots finisher mana refund: %.2f -> +%.2f", u.manaJump(), t.manaJump()))
               : SkillTreeScenario.CheckOutcome.fail(String.format("uMana=%.2f tMana=%.2f", u.manaJump(), t.manaJump()));
         }
         case "quick_change" -> {
            boolean ok = t.sawQuickChangeArmed() && t.targetHpLost() >= u.targetHpLost() + 1.4;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(
                  String.format("swap-strike dmg %.2f -> %.2f (+%.2f HP)", u.targetHpLost(), t.targetHpLost(), t.targetHpLost() - u.targetHpLost())
               )
               : SkillTreeScenario.CheckOutcome.fail(String.format("armed=%s uDmg=%.2f tDmg=%.2f", t.sawQuickChangeArmed(), u.targetHpLost(), t.targetHpLost()));
         }
         case "copper_knuckles" -> {
            boolean ok = u.manaJump() <= 0.15 && t.manaJump() >= 2.75;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("first clean Gloves finisher mana refund: %.2f -> +%.2f", u.manaJump(), t.manaJump()))
               : SkillTreeScenario.CheckOutcome.fail(String.format("uMana=%.2f tMana=%.2f", u.manaJump(), t.manaJump()));
         }
         case "spare_current" -> {
            boolean ok = u.manaLost() >= 5.5 && t.manaLost() <= 3.5 && u.manaLost() - t.manaLost() >= 2.5;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("direct swap equip cost %.2f -> %.2f mana", u.manaLost(), t.manaLost()))
               : SkillTreeScenario.CheckOutcome.fail(String.format("uCost=%.2f tCost=%.2f", u.manaLost(), t.manaLost()));
         }
         case "still_smiling" -> {
            boolean ok = u.manaLost() > 0.2 && t.manaLost() < u.manaLost() * 0.8;
            yield ok
               ? SkillTreeScenario.CheckOutcome.pass(String.format("low-mana upkeep drain %.2f -> %.2f mana", u.manaLost(), t.manaLost()))
               : SkillTreeScenario.CheckOutcome.fail(String.format("uDrain=%.2f tDrain=%.2f", u.manaLost(), t.manaLost()));
         }
         default -> SkillTreeScenario.CheckOutcome.pass("default Luck node check passed");
      };
   }

   @Nullable
   private String verifyBootsFourKickChainMatrix(ServerPlayer player, LivingEntity target) {
      ServerLevel level = player.level();
      Vec3 savedPlayer = player.position();
      Vec3 savedTarget = target.position();
      List<CloverLuckKit.ComboStep> steps = CloverLuckKit.DATA.combos().boots();
      Vec3 fwd = new Vec3(0.0, 0.0, 1.0);
      double clearance = 1.25 * Math.max(0.1, (double)player.getScale());

      try {
         for (double startDist : new double[]{1.5, 2.0, 3.0, 4.0}) {
            player.teleportTo(level, savedPlayer.x, savedPlayer.y, savedPlayer.z, Set.of(), 0.0F, 0.0F, true);
            placeMobFacing(target, savedPlayer.x, savedPlayer.y, savedPlayer.z + startDist, savedPlayer);
            double curZ = savedPlayer.z;
            double minDist = Double.POSITIVE_INFINITY;

            for (CloverLuckKit.ComboStep step : steps) {
               int total = Math.max(1, step.hit());
               double held = 0.0;

               for (int k = 0; k < total; k++) {
                  double req = CloverLuckMeleeRules.rootTravelDelta(k, total, step.rootTravel()) + held;
                  player.setPos(savedPlayer.x, savedPlayer.y, curZ);
                  CloverLuckMeleeRules.BootsKickResult res = CloverLuckMeleeRules.limitBootsKickStep(player, fwd, req, e -> e == target);
                  curZ += res.travel();
                  held = res.heldTravel();
                  minDist = Math.min(minDist, target.getZ() - curZ);
               }

               if (curZ > target.getZ() - clearance + 0.001) {
                  return String.format("start=%.1fb passed through: dist=%.3f < %.3f", startDist, target.getZ() - curZ, clearance);
               }
            }

            if (minDist < clearance - 0.001) {
               return String.format("start=%.1fb minDist=%.3f < %.3f", startDist, minDist, clearance);
            }

            if (startDist >= 3.9 && Math.abs(curZ - savedPlayer.z - 2.6) > 0.05) {
               return String.format("start=4.0b expected 2.60b travel, got %.3f", curZ - savedPlayer.z);
            }
         }

         BlockPos wallBase = BlockPos.containing(savedPlayer.x, savedPlayer.y, savedPlayer.z + 2.0);
         this.saveAndSet(level, wallBase, Blocks.STONE.defaultBlockState());
         this.saveAndSet(level, wallBase.above(), Blocks.STONE.defaultBlockState());
         player.setPos(savedPlayer.x, savedPlayer.y, savedPlayer.z);
         placeMobFacing(target, savedPlayer.x + 8.0, savedPlayer.y, savedPlayer.z + 8.0, savedPlayer);
         BlockHitResult wallClip = SpellClip.clip(level, savedPlayer.add(0.0, 0.9, 0.0), savedPlayer.add(0.0, 0.9, 2.6), player);
         if (wallClip.getType() == Type.MISS) {
            return "stone wall at +2.0b failed to clip forward ray";
         } else {
            CloverLuckMeleeRules.BootsKickResult wallRes = CloverLuckMeleeRules.limitBootsKickStep(player, fwd, 1.05, e -> e == target);
            if (wallRes.heldTravel() > 1.0E-6) {
               return "open-lane wall step must not bank fighter heldTravel (" + wallRes.heldTravel() + ")";
            } else {
               this.restoreTempBlocks(level);
               player.setPos(savedPlayer.x, savedPlayer.y, savedPlayer.z);
               double curZ = savedPlayer.z;
               double enemyZ = savedPlayer.z + 1.4;
               CloverLuckKit.ComboStep finisher = steps.get(3);
               double held = 0.0;
               int finTicks = finisher.hit();

               for (int k = 0; k < finTicks; k++) {
                  if (k >= 4) {
                     enemyZ += 0.16;
                  }

                  placeMobFacing(target, savedPlayer.x, savedPlayer.y, enemyZ, savedPlayer);
                  player.setPos(savedPlayer.x, savedPlayer.y, curZ);
                  double req = CloverLuckMeleeRules.rootTravelDelta(k, finTicks, finisher.rootTravel()) + held;
                  CloverLuckMeleeRules.BootsKickResult res = CloverLuckMeleeRules.limitBootsKickStep(player, fwd, req, e -> e == target);
                  curZ += res.travel();
                  held = res.heldTravel();
                  if (enemyZ - curZ < clearance - 0.001) {
                     return String.format("moving enemy clearance violated: %.3f < %.3f", enemyZ - curZ, clearance);
                  }
               }

               if (curZ - savedPlayer.z < 0.6) {
                  return String.format("moving enemy heldTravel failed to release (moved=%.3f)", curZ - savedPlayer.z);
               } else {
                  curZ = savedPlayer.z;
                  held = 0.0;

                  for (int k = 0; k < finTicks; k++) {
                     double enemyX = k < 4 ? savedPlayer.x : savedPlayer.x + 2.5;
                     placeMobFacing(target, enemyX, savedPlayer.y, savedPlayer.z + 1.35, savedPlayer);
                     player.setPos(savedPlayer.x, savedPlayer.y, curZ);
                     double req = CloverLuckMeleeRules.rootTravelDelta(k, finTicks, finisher.rootTravel()) + held;
                     CloverLuckMeleeRules.BootsKickResult res = CloverLuckMeleeRules.limitBootsKickStep(player, fwd, req, e -> e == target);
                     curZ += res.travel();
                     held = res.heldTravel();
                  }

                  return !(Math.abs(curZ - savedPlayer.z - finisher.rootTravel()) > 0.02) && !(held > 1.0E-4)
                     ? null
                     : String.format("miss release expected %.3f got %.3f (held=%.3f)", finisher.rootTravel(), curZ - savedPlayer.z, held);
               }
            }
         }
      } finally {
         this.restoreTempBlocks(level);
         player.teleportTo(level, savedPlayer.x, savedPlayer.y, savedPlayer.z, Set.of(), 0.0F, 0.0F, true);
         placeMobFacing(target, savedTarget.x, savedTarget.y, savedTarget.z, savedPlayer);
      }
   }

   @Nullable
   private String verifyCoverWallSnuff(ServerPlayer player, LivingEntity target) {
      ServerLevel level = player.level();
      LivingEntity primary = this.primaryDummy != null ? this.primaryDummy : target;
      Vec3 a = primary.position();
      Vec3 b = target.position();
      Vec3 mid = a.lerp(b, 0.5);
      BlockPos p0 = BlockPos.containing(mid.x, mid.y, mid.z);

      String var13;
      try {
         this.saveAndSet(level, p0, Blocks.STONE.defaultBlockState());
         this.saveAndSet(level, p0.above(), Blocks.STONE.defaultBlockState());
         boolean clear = SpellClip.clear(level, a.add(0.0, 0.9, 0.0), b.add(0.0, 0.9, 0.0), player);
         if (clear) {
            return "2-block stone wall between foe1 and foe2 did not block SpellClip";
         }

         LuckSkillRules.PendingSpark sp = LuckSkillRules.tryStartSkippingSpark(
            new LuckSkillRules.FighterSkills(),
            777,
            "qa",
            true,
            false,
            2,
            false,
            "p",
            primary.getId(),
            a.x,
            a.y,
            a.z,
            List.of(new LuckSkillRules.SparkCandidate("t", target.getId(), b.x, b.y, b.z, b.y)),
            (cand, origin) -> true,
            100L,
            CloverSkills.of(player)
         );
         if (sp == null) {
            return "failed to build PendingSpark for cover snuff test";
         }

         LuckSkillRules.CoverTrace trace = (x0, y0, z0, x1, y1, z1) -> {
            Vec3 from = new Vec3(x0, y0, z0);
            Vec3 to = new Vec3(x1, y1, z1);
            BlockHitResult hit = SpellClip.clip(level, from, to, player);
            if (hit.getType() == Type.MISS) {
               return 1.0;
            } else {
               double len = from.distanceTo(to);
               return len > 1.0E-6 ? Math.clamp(from.distanceTo(hit.getLocation()) / len, 0.0, 0.999) : 0.0;
            }
         };
         LuckSkillRules.SparkResolution res = LuckSkillRules.resolveSpark(
            sp, new LuckSkillRules.FighterSkills(), true, true, b.x, b.y, b.z, false, false, null, trace, (dmg, guarded) -> dmg, 80.0, 100.0, 110L
         );
         if (res.snuffed() && !(res.damageDealt() > 0.0)) {
            return null;
         }

         var13 = "expected cover snuff with 0 dmg, got snuffed=" + res.snuffed() + " dmg=" + res.damageDealt();
      } finally {
         this.restoreTempBlocks(level);
      }

      return var13;
   }

   private static void faceLane(ServerPlayer player, float yaw) {
      player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), yaw, 0.0F, true);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
   }

   private static void strikeFromLabApproach(ServerPlayer player, LivingEntity target) {
      double dx = -0.786;
      double dz = -0.618;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      placeMobFacing(target, player.getX() + 2.0 * dx, player.getY(), player.getZ() + 2.0 * dz, player.position());
      faceLane(player, yaw);
      CloverLuckCombat.melee(player, yaw, target.getId());
   }

   private void scheduleBootsChain(ServerPlayer player, LivingEntity victim, long base, int offset) {
      int[] offsets = new int[]{0, 7, 15, 22};

      for (int dt : offsets) {
         long at = base + offset + dt;
         if (at == base) {
            CloverLuckCombat.melee(player, player.getYRot(), victim.getId());
         } else {
            this.schedule(at, () -> CloverLuckCombat.melee(player, player.getYRot(), victim.getId()));
         }
      }
   }

   private void scheduleGlovesChain(ServerPlayer player, LivingEntity victim, long base, int offset) {
      int[] offsets = new int[]{0, 9, 20, 30};

      for (int dt : offsets) {
         long at = base + offset + dt;
         if (at == base) {
            CloverLuckCombat.melee(player, 0.0F, victim.getId());
         } else {
            this.schedule(at, () -> CloverLuckCombat.melee(player, 0.0F, victim.getId()));
         }
      }
   }

   private void trackContactRecoil(LivingEntity target, long start, int through, boolean trained, Map<Boolean, Integer> hits) {
      double[] health = new double[]{target.getHealth()};
      long[] settle = new long[]{-1L};
      hits.put(trained, 0);

      for (int age = 1; age <= through; age++) {
         long tick = start + age;
         this.schedule(tick, () -> {
            if (target.getHealth() < health[0]) {
               health[0] = target.getHealth();
               hits.merge(trained, 1, Integer::sum);
               settle[0] = tick + 1L;
            } else if (tick == settle[0]) {
               target.setDeltaMovement(0.0, target.getDeltaMovement().y, 0.0);
            }
         });
      }
   }

   private void triggerDodgeEvade(ServerPlayer player, LivingEntity attacker, long now) {
      CloverLuckCombat.defend(player, 2, 0, -1);
      this.schedule(now + 2L, () -> attacker.swing(InteractionHand.MAIN_HAND));
   }

   private LuckSkillQaDriver.Metrics sampleMetrics(ServerPlayer player, LivingEntity target) {
      double targetLost = Math.max(0.0, this.targetStartHp - target.getHealth());
      double primaryLost = this.primaryDummy != null ? Math.max(0.0, this.primaryStartHp - this.primaryDummy.getHealth()) : targetLost;
      double playerLost = Math.max(0.0, this.playerStartHp - player.getHealth());
      double dodgeDist = Math.hypot(player.getX() - this.playerStartPos.x, player.getZ() - this.playerStartPos.z);
      double strafeMul = CloverLuckCombat.bootsDirectionalMultiplier(player, 1.0, 0.0);
      double retreatMul = CloverLuckCombat.bootsDirectionalMultiplier(player, 0.0, -1.0);
      CloverLuckCombat.QaSnapshot snap = CloverLuckCombat.qaSnapshot(player);
      long readyLeft = Math.max(0L, snap.dodgeReady() - player.level().getGameTime());
      return new LuckSkillQaDriver.Metrics(
         targetLost,
         primaryLost,
         playerLost,
         dodgeDist,
         this.manaJumpMeasured,
         this.manaLostMeasured,
         strafeMul,
         retreatMul,
         CloverLuckCombat.qaTargetSlowAmount(target),
         CloverLuckCombat.qaTargetSlowTicks(target),
         this.sawActiveSpark,
         this.sawCuffArmed,
         this.sawQuickChangeArmed,
         readyLeft,
         snap
      );
   }

   private static boolean isSecondarySparkNode(String id) {
      return "skipping_spark".equals(id)
         || "street_current".equals(id)
         || "clear_air".equals(id)
         || "far_conductor".equals(id)
         || "current_break".equals(id)
         || "blue_afterglow".equals(id)
         || "forked_anklet".equals(id);
   }

   private static boolean isDodgeEvadeNode(String id) {
      return "dancing_heel".equals(id)
         || "rain_runner".equals(id)
         || "too_slow".equals(id)
         || "counterbeat".equals(id)
         || "lightning_riposte".equals(id)
         || "dry_ground".equals(id)
         || "live_ground".equals(id)
         || "closed_circuit".equals(id);
   }

   private static void allowContactRecoil(LivingEntity victim) {
      AttributeInstance resistance = victim.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (resistance != null) {
         resistance.setBaseValue(0.0);
      }

      if (victim instanceof Husk husk) {
         husk.removeAllGoals(goal -> true);
         husk.setNoAi(false);
      }
   }

   private static void prepMob(LivingEntity mob) {
      AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
      if (maxHp != null) {
         maxHp.setBaseValue(200.0);
      }

      mob.setHealth(200.0F);
      mob.hurtTime = 0;
      mob.invulnerableTime = 0;
      mob.setDeltaMovement(Vec3.ZERO);
      AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(1.0);
      }
   }

   private static LivingEntity spawnDummy(ServerLevel level, double x, double y, double z) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob == null) {
         throw new IllegalStateException("Failed to create Husk dummy for Luck QA");
      } else {
         mob.setNoAi(true);
         mob.setSilent(true);
         mob.setPersistenceRequired();
         prepMob(mob);
         mob.snapTo(x, y, z, 180.0F, 0.0F);
         mob.setYHeadRot(180.0F);
         mob.setYBodyRot(180.0F);
         level.addFreshEntity(mob);
         return mob;
      }
   }

   private static void placeMobFacing(LivingEntity mob, double x, double y, double z, Vec3 lookAt) {
      double dx = lookAt.x - x;
      double dz = lookAt.z - z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      mob.snapTo(x, y, z, yaw, 0.0F);
      mob.setYHeadRot(yaw);
      mob.setYBodyRot(yaw);
      mob.setDeltaMovement(Vec3.ZERO);
   }

   private void saveAndSet(ServerLevel level, BlockPos pos, BlockState state) {
      this.savedBlocks.putIfAbsent(pos.immutable(), level.getBlockState(pos));
      level.setBlockAndUpdate(pos, state);
   }

   private void restoreTempBlocks(ServerLevel level) {
      if (!this.savedBlocks.isEmpty()) {
         for (Entry<BlockPos, BlockState> entry : this.savedBlocks.entrySet()) {
            level.setBlockAndUpdate(entry.getKey(), entry.getValue());
         }

         this.savedBlocks.clear();
      }
   }

   private void cleanupFixtures(ServerLevel level) {
      this.restoreTempBlocks(level);
      if (this.primaryDummy != null) {
         this.primaryDummy.discard();
         this.primaryDummy = null;
      }
   }

   private record Action(long atTick, Runnable run) {
   }

   private record Metrics(
      double targetHpLost,
      double primaryHpLost,
      double playerHpLost,
      double dodgeDist,
      double manaJump,
      double manaLost,
      double strafeMul,
      double retreatMul,
      double targetSlow,
      long targetSlowTicks,
      boolean sawActiveSpark,
      boolean sawCuffArmed,
      boolean sawQuickChangeArmed,
      long dodgeReadyLeft,
      CloverLuckCombat.QaSnapshot snap
   ) {
      static final LuckSkillQaDriver.Metrics EMPTY = new LuckSkillQaDriver.Metrics(
         0.0,
         0.0,
         0.0,
         0.0,
         0.0,
         0.0,
         1.0,
         1.0,
         0.0,
         0L,
         false,
         false,
         false,
         0L,
         new CloverLuckCombat.QaSnapshot(false, false, 0.0, 0.0, false, 0L, 0.0, 0.0, 0.0, 0.0, false, 0.0, false, 0.0, 0L, false, 0, 0, 0)
      );
   }

   private record SparkProof(boolean launched, boolean contact, boolean snuffAtPillar) {
   }

   private record WalkInput(long from, long until, boolean sideways) {
   }
}
