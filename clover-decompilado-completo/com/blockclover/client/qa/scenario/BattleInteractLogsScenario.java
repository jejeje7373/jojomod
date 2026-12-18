package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.site.ClientLogCarry;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.door.CloverAutoDoors;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class BattleInteractLogsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private boolean savedToggleSprint;
   private boolean savedBattle;
   @Nullable
   private BlockPos doorPos;
   private boolean doorOriginalOpen;
   @Nullable
   private BlockPos gatePos;
   private boolean gateOriginalOpen;
   private int npcId = -1;
   private int logId = -1;
   private Vec3 logPickup = Vec3.ZERO;
   private Vec3 logDrop = Vec3.ZERO;
   private Vec3 walkStart = Vec3.ZERO;
   private static final Set<String> SPEAKING_NPCS = Set.of("orsi", "asta", "yuno", "nash", "hollo");

   @Override
   public String description() {
      return "Battle-mode world interactions (doors, NPCs, gates, retired training log refusal) and legacy carried-log sprint/drop guard";
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      int[] clear = new int[]{0};
      script.waitFor("screens_clear", ANY, 0.2F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 20;
      });
      script.command("easy", GAME, 0.0F, "difficulty easy");
      script.command("noon", GAME, 0.0F, "time set 4000");
      Vec3[] churchSpot = new Vec3[]{new Vec3(18.5, 73.0, 26.5)};
      script.action("stage_hage_and_mars", GAME, 0.2F, (mc, s) -> {
         CloverAutoDoors.qaSuspended = true;
         this.savedToggleSprint = (Boolean)mc.options.toggleSprint().get();
         this.savedBattle = BattleMode.on();
         mc.options.toggleSprint().set(false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 3);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mars"));
            QuestQa.start(p, "prelude/m4");
            Drills.dropByPlayer(p);
            HageQa.result(s, "log_carry_retired_from_m4", !Drills.wanted(p).contains("log_carry"), "wanted=" + Drills.wanted(p));
            ServerLevel hage = HageQa.hage(p);
            Vec3 at = SiteGround.place(hage, "church");
            if (at == null) {
               at = new Vec3(18.5, 73.0, 26.5);
            }

            churchSpot[0] = at;
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(20.0F);
            p.teleportTo(hage, at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
      });
      HageQa.putAwayReveal(script, "mars_stage");
      Predicate<Minecraft> churchSettled = HageQa.settled(18.5, 26.5, 2);
      script.waitFor(
         "church_chunks_ready",
         ANY,
         0.2F,
         25.0F,
         mc -> mc.gui.screen() == null
            && mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0
            && mc.levelRenderer.hasRenderedAllSections()
            && (churchSpot[0] != null || churchSettled.test(mc))
      );
      script.action("enter_battle_mars", GAME, 0.2F, (mc, s) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "mars_battle_open",
         GAME,
         0.0F,
         6.0F,
         mc -> BattleMode.on()
            && BattleMode.bookDrawn(mc.player)
            && CloverPlayerGrimoire.is(mc.player, "mars")
            && BattleMode.bar() != null
            && BattleMode.bar().open() >= 6
      );
      script.action("position_by_door", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         ServerLevel level = HageQa.hage(p);
         this.doorPos = findNearestDoor(level, p.blockPosition(), 64);
         if (this.doorPos == null) {
            HageQa.result(s, "door_found", false, "no wooden DoorBlock within 64 blocks of church");
            return null;
         } else {
            BlockState st = level.getBlockState(this.doorPos);
            this.doorOriginalOpen = (Boolean)st.getValue(DoorBlock.OPEN);
            if (this.doorOriginalOpen) {
               level.setBlock(this.doorPos, (BlockState)st.setValue(DoorBlock.OPEN, false), 3);
               BlockPos upper = this.doorPos.above();
               BlockState up = level.getBlockState(upper);
               if (up.getBlock() instanceof DoorBlock) {
                  level.setBlock(upper, (BlockState)up.setValue(DoorBlock.OPEN, false), 3);
               }
            }

            Vec3 stand = standInFrontOfDoor(level, this.doorPos, 1.75);
            float yaw = yawToward(stand, Vec3.atCenterOf(this.doorPos));
            p.teleportTo(level, stand.x, stand.y, stand.z, Set.of(), yaw, 0.0F, true);
            s.log("staged close to door " + this.doorPos.toShortString() + " at " + fmt(stand));
            return null;
         }
      }));
      int[] doorOpenStreak = new int[]{0};
      script.waitFor("aim_closed_door_close_range", GAME, 0.3F, 8.0F, mc -> {
         if (this.doorPos == null) {
            return true;
         } else {
            Vec3 target = blockAimPoint(mc.level, this.doorPos);
            steerCrosshair(mc, target);
            boolean picked = mc.hitResult instanceof BlockHitResult hit && matchesDoor(this.doorPos, hit.getBlockPos());
            doorOpenStreak[0] = picked ? doorOpenStreak[0] + 1 : 0;
            return doorOpenStreak[0] >= 3;
         }
      });
      script.action("press_use_open_door", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.action("release_use_open_door", GAME, 0.1F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.waitFor(
         "door_opened_no_cast_attack_guard",
         GAME,
         0.05F,
         4.0F,
         mc -> {
            if (this.doorPos == null) {
               return false;
            } else {
               BlockState st = mc.level.getBlockState(this.doorPos);
               long now = mc.level.getGameTime();
               return st.getBlock() instanceof DoorBlock
                  && (Boolean)st.getValue(DoorBlock.OPEN)
                  && BattleMode.on()
                  && BattleMode.bookDrawn(mc.player)
                  && ClientCasts.active(mc.player.getId(), now) == null
                  && !CloverMeleeCombo.state(mc.player).active(now)
                  && !CloverMarsStatus.of(mc.player).guarding();
            }
         }
      );
      script.capture("door_opened_battle_mode", GAME, 0.1F);
      int[] doorCloseStreak = new int[]{0};
      script.waitFor("aim_open_door_leaf", GAME, 0.1F, 8.0F, mc -> {
         if (this.doorPos == null) {
            return true;
         } else {
            Vec3 target = blockAimPoint(mc.level, this.doorPos);
            steerCrosshair(mc, target);
            boolean picked = mc.hitResult instanceof BlockHitResult hit && matchesDoor(this.doorPos, hit.getBlockPos());
            doorCloseStreak[0] = picked ? doorCloseStreak[0] + 1 : 0;
            return doorCloseStreak[0] >= 3;
         }
      });
      script.action("press_use_close_door", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.action("release_use_close_door", GAME, 0.1F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.waitFor(
         "door_closed_both_directions_verified",
         GAME,
         0.05F,
         4.0F,
         mc -> {
            if (this.doorPos == null) {
               return false;
            } else {
               BlockState st = mc.level.getBlockState(this.doorPos);
               long now = mc.level.getGameTime();
               return st.getBlock() instanceof DoorBlock
                  && !(Boolean)st.getValue(DoorBlock.OPEN)
                  && BattleMode.on()
                  && BattleMode.bookDrawn(mc.player)
                  && ClientCasts.active(mc.player.getId(), now) == null
                  && !CloverMeleeCombo.state(mc.player).active(now)
                  && !CloverMarsStatus.of(mc.player).guarding();
            }
         }
      );
      script.action("resume_auto_doors", GAME, 0.0F, (mc, s) -> CloverAutoDoors.qaSuspended = false);
      script.waitFor("find_story_npc", GAME, 0.2F, 12.0F, mc -> {
         CloverPerson found = findTalkingNpc(mc);
         if (found == null) {
            return false;
         } else {
            this.npcId = found.getId();
            return true;
         }
      });
      script.action("stand_close_to_npc", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         if (p.level().getEntity(this.npcId) instanceof CloverPerson person) {
            Vec3 stand = standNearEntity(p.level(), person.position(), 1.45);
            float yaw = yawToward(stand, person.position());
            p.teleportTo(p.level(), stand.x, stand.y, stand.z, Set.of(), yaw, 0.0F, true);
            s.log("staged close to NPC " + person.npcId() + " at " + fmt(stand));
            return null;
         } else {
            HageQa.result(s, "npc_still_present", false, "npc entity " + this.npcId + " missing");
            return null;
         }
      }));
      int[] npcStreak = new int[]{0};
      script.waitFor("aim_close_npc", GAME, 0.2F, 8.0F, mc -> {
         if (!(mc.level.getEntity(this.npcId) instanceof CloverPerson person)) {
            return false;
         } else {
            Vec3 center = person.getBoundingBox().getCenter().add(0.0, 0.15, 0.0);
            steerCrosshair(mc, center);
            boolean picked = mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.npcId;
            npcStreak[0] = picked ? npcStreak[0] + 1 : 0;
            return npcStreak[0] >= 3;
         }
      });
      script.action("press_use_talk_npc", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.action("release_use_talk_npc", GAME, 0.1F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.waitFor(
         "npc_dialogue_opened_no_cast_or_guard",
         GAME,
         0.05F,
         5.0F,
         mc -> {
            long now = mc.level.getGameTime();
            return QuestHud.talking()
               && BattleMode.on()
               && ClientCasts.active(mc.player.getId(), now) == null
               && !CloverMeleeCombo.state(mc.player).active(now)
               && !CloverMarsStatus.of(mc.player).guarding();
         }
      );
      script.capture("npc_dialogue_battle_mode", GAME, 0.15F);
      script.action("dialogue_key_1_no_cast", GAME, 0.1F, (mc, s) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
      script.check(
         "dialogue_no_accidental_cast",
         GAME,
         0.25F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && !CloverMarsStatus.of(mc.player).guarding()
      );
      script.action("close_npc_dialogue", GAME, 0.05F, (mc, s) -> QuestClientModel.closeDialogue());
      script.waitFor(
         "dialogue_closed_battle_mode_preserved", GAME, 0.05F, 5.0F, mc -> !QuestHud.talking() && BattleMode.on() && BattleMode.bookDrawn(mc.player)
      );
      script.action("move_to_training_yard", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         Vec3 yard = SiteGround.place(hage, "yard");
         if (yard == null) {
            yard = new Vec3(121.5, 73.0, 56.5);
         }

         Vec3 lp = SiteGround.anchor("yard", "log_pickup");
         Vec3 ld = SiteGround.anchor("yard", "log_drop");
         this.logPickup = lp != null ? lp : yard.add(0.0, 0.0, 8.0);
         this.logDrop = ld != null ? ld : yard.add(16.0, 0.0, 0.0);
         Vec3 gate = SiteGround.anchor("yard", "gate");
         Vec3 at = gate != null ? gate : yard;
         p.teleportTo(hage, at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      script.waitFor(
         "yard_chunks_ready",
         ANY,
         0.3F,
         25.0F,
         mc -> mc.gui.screen() == null
            && mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && mc.player.position().distanceToSqr(this.logPickup) < 1225.0
            && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0
            && mc.levelRenderer.hasRenderedAllSections()
      );
      CloverUnrealSword.Stance[] astaStanceBefore = new CloverUnrealSword.Stance[]{CloverUnrealSword.Stance.NORMAL};
      script.action("stage_asta_sword_at_gate", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         ServerLevel hage = HageQa.hage(p);
         this.gatePos = findNearestFenceGate(hage, BlockPos.containing(p.position()), 24);
         if (this.gatePos != null) {
            this.gateOriginalOpen = (Boolean)hage.getBlockState(this.gatePos).getValue(FenceGateBlock.OPEN);
            Vec3 stand = standNearEntity(hage, Vec3.atBottomCenterOf(this.gatePos), 1.45);
            float yaw = yawToward(stand, Vec3.atCenterOf(this.gatePos));
            p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), yaw, 10.0F, true);
         }

         return null;
      }));
      HageQa.putAwayReveal(script, "asta_stage");
      script.action("ensure_asta_battle", GAME, 0.1F, (mc, s) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "asta_battle_ready",
         GAME,
         0.0F,
         8.0F,
         mc -> BattleMode.on() && CloverPlayerGrimoire.is(mc.player, "asta") && BattleMode.bar() != null && BattleMode.bar().open() >= 6
      );
      script.action("draw_asta_sword", GAME, 0.1F, (mc, s) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
      script.waitFor("asta_sword_held", GAME, 0.1F, 8.0F, mc -> CloverUnrealSword.held(mc.player));
      script.action("record_asta_stance", GAME, 0.1F, (mc, s) -> astaStanceBefore[0] = CloverUnrealSword.stance(mc.player));
      int[] gateStreak = new int[]{0};
      script.waitFor("aim_yard_gate_with_sword", GAME, 0.1F, 8.0F, mc -> {
         if (this.gatePos == null) {
            return true;
         } else {
            Vec3 target = blockAimPoint(mc.level, this.gatePos);
            steerCrosshair(mc, target);
            boolean picked = mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(this.gatePos);
            gateStreak[0] = picked ? gateStreak[0] + 1 : 0;
            return gateStreak[0] >= 3;
         }
      });
      script.action("use_gate_with_asta_sword", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.action("release_use_gate_asta", GAME, 0.1F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.waitFor(
         "gate_toggled_no_sword_guard_or_stance_flip",
         GAME,
         0.05F,
         4.0F,
         mc -> {
            if (this.gatePos == null) {
               return false;
            } else {
               boolean toggled = (Boolean)mc.level.getBlockState(this.gatePos).getValue(FenceGateBlock.OPEN) != this.gateOriginalOpen;
               return toggled
                  && BattleMode.on()
                  && CloverUnrealSword.held(mc.player)
                  && CloverSwordGuard.state(mc.player).mode() == CloverSwordGuard.Mode.NONE
                  && CloverUnrealSword.stance(mc.player).combat() == astaStanceBefore[0].combat()
                  && ClientComboOne.start(mc.player).strike() < 0;
            }
         }
      );
      int[] gateStreak2 = new int[]{0};
      script.waitFor("aim_yard_gate_back", GAME, 0.1F, 8.0F, mc -> {
         if (this.gatePos == null) {
            return true;
         } else {
            Vec3 target = blockAimPoint(mc.level, this.gatePos);
            steerCrosshair(mc, target);
            boolean picked = mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(this.gatePos);
            gateStreak2[0] = picked ? gateStreak2[0] + 1 : 0;
            return gateStreak2[0] >= 3;
         }
      });
      script.action("use_gate_back_asta", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.action("release_use_gate_back_asta", GAME, 0.1F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.waitFor(
         "gate_restored_with_asta_sword",
         GAME,
         0.05F,
         4.0F,
         mc -> this.gatePos != null
            && (Boolean)mc.level.getBlockState(this.gatePos).getValue(FenceGateBlock.OPEN) == this.gateOriginalOpen
            && CloverSwordGuard.state(mc.player).mode() == CloverSwordGuard.Mode.NONE
            && CloverUnrealSword.stance(mc.player).combat() == astaStanceBefore[0].combat()
      );
      script.action("stage_mars_for_log_carry", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mars"));
         ServerLevel hage = HageQa.hage(p);
         Vec3 start = this.logPickup.add(3.5, 0.0, -1.0);
         p.getFoodData().setFoodLevel(20);
         p.getFoodData().setSaturation(20.0F);
         p.teleportTo(hage, start.x, this.logPickup.y, start.z, Set.of(), yawToward(start, this.logPickup), 15.0F, true);
         return null;
      }));
      HageQa.putAwayReveal(script, "mars_log_stage");
      script.action("ensure_mars_log_battle", GAME, 0.2F, (mc, s) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "mars_and_training_log_ready",
         GAME,
         0.0F,
         12.0F,
         mc -> {
            DrillProp log = findStandingLog(mc);
            if (log != null) {
               this.logId = log.getId();
            }

            return BattleMode.on()
               && BattleMode.bookDrawn(mc.player)
               && CloverPlayerGrimoire.is(mc.player, "mars")
               && BattleMode.bar() != null
               && BattleMode.bar().open() >= 6
               && log != null;
         }
      );
      script.action("start_sprint_before_log_use", GAME, 0.1F, (mc, s) -> {
         mc.options.toggleSprint().set(false);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      script.waitFor("sprinting_into_log_reach", GAME, 0.0F, 6.0F, mc -> {
         if (!(mc.level.getEntity(this.logId) instanceof DrillProp log)) {
            return false;
         } else {
            Vec3 center = log.getBoundingBox().getCenter();
            steerCrosshair(mc, center);
            boolean picked = mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.logId;
            return mc.player.isSprinting() && picked && mc.player.position().distanceTo(log.position()) <= 2.45;
         }
      });
      script.action("use_retired_log_in_battle_mode", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.action("release_use_retired_log", GAME, 0.1F, (mc, s) -> {
         mc.options.keyUse.setDown(false);
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
      });
      script.action(
         "verify_retired_log_pickup_refused",
         GAME,
         0.35F,
         (mc, s) -> {
            boolean serverClean = HageQa.onServer(
               mc, p -> !Drills.wanted(p).contains("log_carry") && !Drills.carrying(p) && !Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 0
            );
            long now = mc.level.getGameTime();
            boolean clientClean = !Drills.carrying(mc.player)
               && !ClientLogCarry.promptShown()
               && BattleMode.on()
               && BattleMode.bookDrawn(mc.player)
               && ClientCasts.active(mc.player.getId(), now) == null
               && !CloverMeleeCombo.state(mc.player).active(now)
               && !CloverMarsStatus.of(mc.player).guarding();
            HageQa.result(
               s, "retired_log_pickup_refused_in_battle_mode", serverClean && clientClean, "serverClean=" + serverClean + " clientClean=" + clientClean
            );
         }
      );
      script.action("start_sprint_before_legacy_carry", GAME, 0.1F, (mc, s) -> {
         mc.options.toggleSprint().set(false);
         float yawToDrop = yawToward(mc.player.position(), this.logDrop);
         mc.player.setYRot(yawToDrop);
         mc.player.yRotO = yawToDrop;
         mc.player.setXRot(5.0F);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      script.waitFor("sprinting_before_legacy_carry", GAME, 0.0F, 5.0F, mc -> mc.player.isSprinting());
      script.action("stage_legacy_carried_log_while_sprinting", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         Drills.qaStageStrayCarriedLog(p, true);
         return null;
      }));
      script.waitFor(
         "legacy_log_carried_and_sprint_stopped",
         GAME,
         0.05F,
         5.0F,
         mc -> {
            boolean serverCarry;
            boolean serverSprint;
            try {
               serverCarry = HageQa.onServer(mc, Drills::carrying);
               serverSprint = HageQa.onServer(mc, p -> p.isSprinting());
            } catch (Exception var5x) {
               return false;
            }

            long now = mc.level.getGameTime();
            return serverCarry
               && Drills.carrying(mc.player)
               && ClientLogCarry.promptShown()
               && !mc.player.isSprinting()
               && !serverSprint
               && BattleMode.on()
               && BattleMode.bookDrawn(mc.player)
               && ClientCasts.active(mc.player.getId(), now) == null
               && !CloverMeleeCombo.state(mc.player).active(now)
               && !CloverMarsStatus.of(mc.player).guarding();
         }
      );
      script.action("stop_keys_after_legacy_carry_latch", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
      });
      script.capture("log_carry_battle_mode", GAME, 0.15F);
      int[] heldTicks = new int[]{0};
      boolean[] heldEverSprinted = new boolean[]{false};
      script.action("begin_carry_held_sprint_test", GAME, 0.1F, (mc, s) -> {
         mc.options.toggleSprint().set(false);
         this.walkStart = mc.player.position();
         float yawToDrop = yawToward(mc.player.position(), this.logDrop);
         mc.player.setYRot(yawToDrop);
         mc.player.yRotO = yawToDrop;
         mc.player.setXRot(5.0F);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      script.waitFor("carry_held_sprint_blocked_while_walking", GAME, 0.0F, 5.0F, mc -> {
         if (mc.player.isSprinting()) {
            heldEverSprinted[0] = true;
         }

         return ++heldTicks[0] >= 12;
      });
      script.action(
         "verify_carry_held_sprint",
         GAME,
         0.0F,
         (mc, s) -> {
            mc.options.keySprint.setDown(false);
            mc.options.keyUp.setDown(false);
            double walked = mc.player.position().subtract(this.walkStart).horizontalDistance();
            boolean serverSprint = HageQa.onServer(mc, p -> p.isSprinting());
            HageQa.result(
               s,
               "carry_held_sprint_blocked",
               !heldEverSprinted[0] && !mc.player.isSprinting() && !serverSprint && walked > 0.45,
               String.format(Locale.ROOT, "clientSprint=%s serverSprint=%s walked=%.2f", heldEverSprinted[0], serverSprint, walked)
            );
         }
      );
      int[] toggleTicks = new int[]{0};
      boolean[] toggleEverSprinted = new boolean[]{false};
      script.action("begin_carry_toggle_sprint_test", GAME, 0.1F, (mc, s) -> {
         this.walkStart = mc.player.position();
         mc.options.toggleSprint().set(true);
         if (!mc.options.keySprint.isDown()) {
            mc.options.keySprint.setDown(true);
            mc.options.keySprint.setDown(false);
         }

         mc.options.keyUp.setDown(true);
      });
      script.waitFor("carry_toggle_sprint_blocked", GAME, 0.0F, 5.0F, mc -> {
         if (mc.player.isSprinting()) {
            toggleEverSprinted[0] = true;
         }

         return ++toggleTicks[0] >= 12;
      });
      script.action(
         "verify_carry_toggle_sprint",
         GAME,
         0.0F,
         (mc, s) -> {
            boolean toggleWasLatched = mc.options.keySprint.isDown();
            mc.options.keyUp.setDown(false);
            if (mc.options.keySprint.isDown()) {
               mc.options.keySprint.setDown(true);
               mc.options.keySprint.setDown(false);
            }

            mc.options.toggleSprint().set(false);
            double walked = mc.player.position().subtract(this.walkStart).horizontalDistance();
            boolean serverSprint = HageQa.onServer(mc, p -> p.isSprinting());
            HageQa.result(
               s,
               "carry_toggle_sprint_blocked",
               toggleWasLatched && !toggleEverSprinted[0] && !mc.player.isSprinting() && !serverSprint && walked > 0.45,
               String.format(
                  Locale.ROOT, "latched=%s clientSprint=%s serverSprint=%s walked=%.2f", toggleWasLatched, toggleEverSprinted[0], serverSprint, walked
               )
            );
         }
      );
      int[] dtapTicks = new int[]{0};
      boolean[] dtapEverSprinted = new boolean[]{false};
      script.action("begin_carry_double_tap_test", GAME, 0.15F, (mc, s) -> {
         this.walkStart = mc.player.position();
         mc.options.toggleSprint().set(false);
         mc.options.keySprint.setDown(false);
         mc.options.keyUp.setDown(true);
      });
      script.waitFor("carry_double_tap_sequence", GAME, 0.0F, 6.0F, mc -> {
         int t = ++dtapTicks[0];
         if (t == 2) {
            mc.options.keyUp.setDown(false);
         } else if (t == 4) {
            mc.options.keyUp.setDown(true);
         }

         if (mc.player.isSprinting()) {
            dtapEverSprinted[0] = true;
         }

         return t >= 16;
      });
      script.action(
         "verify_carry_double_tap_and_server_authority",
         GAME,
         0.0F,
         (mc, s) -> {
            mc.options.keyUp.setDown(false);
            double walked = mc.player.position().subtract(this.walkStart).horizontalDistance();
            boolean serverRefused = HageQa.onServer(mc, p -> {
               p.setSprinting(true);
               return !p.isSprinting() && Drills.carrying(p);
            });
            HageQa.result(
               s,
               "carry_double_tap_and_server_sprint_blocked",
               !dtapEverSprinted[0] && !mc.player.isSprinting() && serverRefused && walked > 0.35,
               String.format(Locale.ROOT, "clientSprint=%s serverRefused=%s walked=%.2f", dtapEverSprinted[0], serverRefused, walked)
            );
         }
      );
      script.action("drop_legacy_log_in_battle_mode", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyDrop));
      script.waitFor(
         "legacy_log_dropped_in_battle_mode",
         GAME,
         0.05F,
         6.0F,
         mc -> {
            try {
               return !Drills.carrying(mc.player)
                  && !ClientLogCarry.promptShown()
                  && HageQa.onServer(mc, p -> !Drills.carrying(p) && !Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 0);
            } catch (Exception var2x) {
               return false;
            }
         }
      );
      script.action(
         "verify_legacy_log_drop_keeps_battle_mode",
         GAME,
         0.0F,
         (mc, s) -> {
            int delivered = HageQa.onServer(mc, p -> {
               QuestState st = QuestService.state(p);
               return st == null ? 0 : st.drillHits.getOrDefault("log_carry", Map.of()).values().stream().mapToInt(Integer::intValue).sum();
            });
            HageQa.result(
               s,
               "legacy_log_dropped_battle_mode_kept",
               delivered == 0 && BattleMode.on() && BattleMode.bookDrawn(mc.player),
               "delivered=" + delivered + ", battle=" + BattleMode.on()
            );
         }
      );
      script.action("test_held_sprint_restored", GAME, 0.15F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            Vec3 open = this.logDrop.add(-2.0, 0.0, 0.0);
            p.teleportTo(p.level(), open.x, this.logDrop.y, open.z, Set.of(), 90.0F, 0.0F, true);
            return null;
         });
         mc.options.toggleSprint().set(false);
         mc.player.setYRot(90.0F);
         mc.player.yRotO = 90.0F;
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      script.waitFor("held_sprint_restored", GAME, 0.05F, 5.0F, mc -> {
         try {
            return mc.player.isSprinting() && HageQa.onServer(mc, p -> p.isSprinting());
         } catch (Exception var2x) {
            return false;
         }
      });
      script.action("stop_after_held_sprint", GAME, 0.0F, (mc, s) -> {
         mc.options.keySprint.setDown(false);
         mc.options.keyUp.setDown(false);
      });
      script.waitFor("stopped_before_toggle_restore", GAME, 0.05F, 3.0F, mc -> !mc.player.isSprinting());
      script.action("test_toggle_sprint_restored", GAME, 0.05F, (mc, s) -> {
         mc.options.toggleSprint().set(true);
         if (!mc.options.keySprint.isDown()) {
            mc.options.keySprint.setDown(true);
            mc.options.keySprint.setDown(false);
         }

         mc.options.keyUp.setDown(true);
      });
      script.waitFor("toggle_sprint_restored", GAME, 0.05F, 5.0F, mc -> mc.player.isSprinting());
      script.action("stop_after_toggle_sprint", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUp.setDown(false);
         if (mc.options.keySprint.isDown()) {
            mc.options.keySprint.setDown(true);
            mc.options.keySprint.setDown(false);
         }

         mc.options.toggleSprint().set(false);
      });
      script.waitFor("stopped_before_double_tap_restore", GAME, 0.05F, 3.0F, mc -> !mc.player.isSprinting());
      int[] restoreTap = new int[]{0};
      script.action("start_double_tap_restored", GAME, 0.1F, (mc, s) -> mc.options.keyUp.setDown(true));
      script.waitFor("double_tap_sprint_restored", GAME, 0.0F, 5.0F, mc -> {
         int t = ++restoreTap[0];
         if (t == 2) {
            mc.options.keyUp.setDown(false);
         } else if (t == 4) {
            mc.options.keyUp.setDown(true);
         }

         return mc.player.isSprinting();
      });
      script.action("stop_after_double_tap", GAME, 0.0F, (mc, s) -> mc.options.keyUp.setDown(false));
      script.action("cast_page_1_in_battle_mode", GAME, 0.25F, (mc, s) -> {
         mc.player.setXRot(0.0F);
         KeyMapping.click(mc.options.keyHotbarSlots[0].getKey());
      });
      script.waitFor("page_1_casts_normally", GAME, 0.0F, 5.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) != null);
      script.waitFor("page_1_cast_finished", GAME, 0.2F, 8.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      script.action("lmb_melee_in_battle_mode", GAME, 0.2F, (mc, s) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      script.waitFor("melee_still_available_in_battle_mode", GAME, 0.0F, 4.0F, mc -> {
         long now = mc.level.getGameTime();
         return CloverMeleeCombo.state(mc.player).active(now) || ClientCombos.current(mc.player.getId(), now) != null;
      });
      script.action("restore", GAME, 0.2F, (mc, s) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.keyUse.setDown(false);
         mc.options.toggleSprint().set(this.savedToggleSprint);
         if (BattleMode.on() != this.savedBattle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            Drills.dropByPlayer(p);
            ServerLevel hage = HageQa.hage(p);
            if (this.doorPos != null && hage.getBlockState(this.doorPos).getBlock() instanceof DoorBlock) {
               BlockState st = hage.getBlockState(this.doorPos);
               hage.setBlock(this.doorPos, (BlockState)st.setValue(DoorBlock.OPEN, this.doorOriginalOpen), 3);
            }

            return null;
         });
      });
      script.done(GAME, 0.3F);
   }

   static void steerCrosshair(Minecraft mc, Vec3 target) {
      if (mc.player != null) {
         Camera camera = mc.gameRenderer.mainCamera();
         if (camera.isInitialized()) {
            Vector3fc f = camera.forwardVector();
            float[] cur = CloverAimMath.rotation(new Vec3(f.x(), f.y(), f.z()));
            float[] want = CloverAimMath.rotation(target.subtract(camera.position()));
            float dyaw = Mth.wrapDegrees(want[0] - cur[0]);
            float dpitch = want[1] - cur[1];
            float nextYaw = mc.player.getYRot() + Math.clamp(dyaw * 0.45F, -18.0F, 18.0F);
            float nextPitch = Math.clamp(mc.player.getXRot() + Math.clamp(dpitch * 0.45F, -15.0F, 15.0F), -80.0F, 80.0F);
            mc.player.setYRot(nextYaw);
            mc.player.setXRot(nextPitch);
            mc.player.yRotO = nextYaw;
            mc.player.xRotO = nextPitch;
         }
      }
   }

   @Nullable
   private static BlockPos findNearestDoor(ServerLevel level, BlockPos origin, int radius) {
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;

      for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -8, -radius), origin.offset(radius, 12, radius))) {
         BlockState st = level.getBlockState(pos);
         if (st.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() && st.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
            Vec3 stand = standInFrontOfDoor(level, pos, 1.75);
            if (stand != null) {
               boolean openSky = level.canSeeSky(BlockPos.containing(stand).above(2));
               double score = pos.distSqr(origin) + (openSky ? 0.0 : 4000.0);
               if (score < bestScore) {
                  bestScore = score;
                  best = pos.immutable();
               }
            }
         }
      }

      return best;
   }

   @Nullable
   private static BlockPos findNearestFenceGate(ServerLevel level, BlockPos origin, int radius) {
      BlockPos best = null;
      double bestDist = Double.MAX_VALUE;

      for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -4, -radius), origin.offset(radius, 6, radius))) {
         if (level.getBlockState(pos).getBlock() instanceof FenceGateBlock) {
            double d = pos.distSqr(origin);
            if (d < bestDist) {
               bestDist = d;
               best = pos.immutable();
            }
         }
      }

      return best;
   }

   @Nullable
   private static Vec3 standInFrontOfDoor(ServerLevel level, BlockPos door, double distance) {
      Direction facing = (Direction)level.getBlockState(door).getValue(DoorBlock.FACING);
      BlockState closed = (BlockState)level.getBlockState(door).setValue(DoorBlock.OPEN, false);
      Vec3 closedAim = shapeCenter(closed, level, door);
      Vec3 fallback = null;

      for (Direction dir : List.of(facing.getOpposite(), facing)) {
         Direction left = dir.getClockWise();
         Direction right = left.getOpposite();
         BlockPos front = door.relative(dir);
         BlockPos frontRight = front.relative(right);
         BlockPos doorRight = door.relative(right);
         boolean frontClear = isOpenAir(level, front)
            && isOpenAir(level, front.above())
            && isOpenAir(level, frontRight)
            && isOpenAir(level, frontRight.above())
            && (isOpenAir(level, doorRight) || level.getBlockState(doorRight).getBlock() instanceof DoorBlock);
         if (frontClear) {
            Vec3 candidate = Vec3.atBottomCenterOf(door).add(dir.getStepX() * distance, 0.0, dir.getStepZ() * distance);
            BlockPos feet = BlockPos.containing(candidate);
            if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
               && level.noCollision(
                  new AABB(candidate.x - 0.3, candidate.y + 0.05, candidate.z - 0.3, candidate.x + 0.3, candidate.y + 1.85, candidate.z + 0.3)
               )) {
               Vec3 shoulderBack = candidate.add(dir.getStepX() * 2.6 + right.getStepX() * 0.65, 2.0, dir.getStepZ() * 2.6 + right.getStepZ() * 0.65);
               BlockPos camPos = BlockPos.containing(shoulderBack);
               if (isOpenAir(level, camPos) && isOpenAir(level, camPos.below())) {
                  BlockHitResult sight = level.clip(new ClipContext(shoulderBack, closedAim, Block.OUTLINE, Fluid.NONE, CollisionContext.empty()));
                  if (matchesDoor(door, sight.getBlockPos())) {
                     if (level.canSeeSky(feet.above(2))) {
                        return candidate;
                     }

                     if (fallback == null) {
                        fallback = candidate;
                     }
                  }
               }
            }
         }
      }

      return fallback;
   }

   private static boolean isOpenAir(ServerLevel level, BlockPos pos) {
      return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
   }

   private static Vec3 shapeCenter(BlockState st, Level level, BlockPos pos) {
      VoxelShape shape = st.getShape(level, pos);
      if (shape.isEmpty()) {
         return Vec3.atCenterOf(pos);
      } else {
         AABB box = shape.bounds();
         return new Vec3(pos.getX() + (box.minX + box.maxX) * 0.5, pos.getY() + (box.minY + box.maxY) * 0.5, pos.getZ() + (box.minZ + box.maxZ) * 0.5);
      }
   }

   private static Vec3 standNearEntity(ServerLevel level, Vec3 at, double distance) {
      Vec3 fallback = null;

      for (Direction dir : List.of(Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST)) {
         Vec3 c = at.add(dir.getStepX() * distance, 0.0, dir.getStepZ() * distance);
         BlockPos feet = BlockPos.containing(c);
         if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
            && level.noCollision(new AABB(c.x - 0.3, c.y + 0.05, c.z - 0.3, c.x + 0.3, c.y + 1.85, c.z + 0.3))) {
            Vec3 camBack = c.add(dir.getStepX() * 2.0, 1.5, dir.getStepZ() * 2.0);
            if (level.getBlockState(BlockPos.containing(camBack)).isAir()) {
               return c;
            }

            if (fallback == null) {
               fallback = c;
            }
         }
      }

      return fallback != null ? fallback : at.add(distance, 0.0, 0.0);
   }

   private static Vec3 blockAimPoint(Level level, BlockPos pos) {
      BlockState st = level.getBlockState(pos);
      VoxelShape shape = st.getShape(level, pos);
      if (shape.isEmpty()) {
         return Vec3.atCenterOf(pos);
      } else {
         AABB box = shape.bounds();
         return new Vec3(pos.getX() + (box.minX + box.maxX) * 0.5, pos.getY() + (box.minY + box.maxY) * 0.5, pos.getZ() + (box.minZ + box.maxZ) * 0.5);
      }
   }

   private static boolean matchesDoor(BlockPos lower, BlockPos hit) {
      return hit.equals(lower) || hit.equals(lower.above());
   }

   @Nullable
   private static CloverPerson findTalkingNpc(Minecraft mc) {
      return mc.level != null && mc.player != null
         ? mc.level
            .getEntitiesOfClass(
               CloverPerson.class,
               mc.player.getBoundingBox().inflate(64.0),
               p -> p.isAlive() && p.isPickable() && p.isSilent() && SPEAKING_NPCS.contains(p.npcId())
            )
            .stream()
            .min(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)))
            .orElse(null)
         : null;
   }

   @Nullable
   private static DrillProp findStandingLog(Minecraft mc) {
      return mc.level != null && mc.player != null
         ? mc.level
            .getEntitiesOfClass(
               DrillProp.class, mc.player.getBoundingBox().inflate(24.0), p -> p.kind() == DrillProp.Kind.LOG && p.isPickable() && p.carrier() == null
            )
            .stream()
            .min(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)))
            .orElse(null)
         : null;
   }

   private static float yawToward(Vec3 from, Vec3 to) {
      double dx = to.x - from.x;
      double dz = to.z - from.z;
      return (float)Math.toDegrees(Math.atan2(-dx, dz));
   }

   private static String fmt(Vec3 v) {
      return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
   }
}
