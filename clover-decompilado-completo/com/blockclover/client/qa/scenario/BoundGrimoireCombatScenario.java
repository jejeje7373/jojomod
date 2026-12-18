package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverFacing;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientCastMovement;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientPageCast;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class BoundGrimoireCombatScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private CloverPlayerGrimoire originalBooks;
   private CameraType originalCamera;
   private int selected;
   private ItemStack savedSlot;
   private GameType gameMode;
   private Vec3 plant;
   private double rootDrift;
   private double legDelta;
   private double headDelta;
   private long lastPoseTick = Long.MIN_VALUE;
   private int alignedPoseTicks;
   private long rootSamples;
   private boolean predictedSlow;

   @Override
   public String description() {
      return "Bound grimoire, combat stance, moving cast, first-tick slowdown and planted recovery";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action(
         "bind_tower_edition_with_pickaxe_selected",
         GAME,
         0.5F,
         (mc, audit) -> {
            this.originalCamera = mc.options.getCameraType();
            this.selected = mc.player.getInventory().getSelectedSlot();
            HageQa.onServer(
               mc,
               p -> {
                  CeremonyLifecycleQa.verifyBoundMigration(p, audit);
                  this.originalBooks = CloverPlayerGrimoire.of(p);
                  this.gameMode = p.gameMode();
                  this.savedSlot = p.getInventory().getItem(this.selected).copy();
                  ServerLevel flat = p.level().getServer().overworld();
                  int y = flat.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
                  p.teleportTo(flat, 964.5, y, 964.5, Set.of(), 0.0F, 0.0F, true);
                  p.setGameMode(GameType.SURVIVAL);
                  p.getInventory().setSelectedSlot(this.selected);
                  p.getInventory().setItem(this.selected, new ItemStack(Items.IRON_PICKAXE));
                  int before = p.getInventory().countItem((Item)BuiltInRegistries.ITEM.getValue(BlockClover.id(CloverGrimoires.book("magna").item())));
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
                  int after = p.getInventory().countItem(CloverPlayerGrimoire.stack(p).getItem());
                  HageQa.result(
                     audit,
                     "reward_did_not_insert_item",
                     before == after && p.getMainHandItem().is(Items.IRON_PICKAXE),
                     "edition items before " + before + ", after " + after
                  );
                  CloverMana.fill(p);
                  return null;
               }
            );
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CharacterRenderer.observeSwordDraws(this::draw);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::movement);
         }
      );
      s.waitFor(
         "bound_edition_received",
         GAME,
         0.0F,
         12.0F,
         mc -> CloverPlayerGrimoire.is(mc.player, "magna") && mc.player.getMainHandItem().is(Items.IRON_PICKAXE) && mc.player.onGround()
      );
      s.action("open_e", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor(
         "earned_edition_icon_drawn_on_e", CloverStatSheetScreen.class, 0.0F, 5.0F, mc -> "magna".equals(((CloverStatSheetScreen)mc.gui.screen()).drawnBook())
      );
      s.capture("bound_grimoire_on_stat_sheet", CloverStatSheetScreen.class, 0.4F);
      s.key("close_e", CloverStatSheetScreen.class, 0.6F, 69);
      s.action("enter_combat", GAME, 0.2F, (mc, audit) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor(
         "bound_book_uses_unreal_combat_idle",
         GAME,
         0.0F,
         10.0F,
         mc -> BattleMode.bookBar()
            && CloverMeleeCombo.bookBattle(mc.player)
            && clip().equals("ue_melee_s2_idle_combat")
            && this.selected == mc.player.getInventory().getSelectedSlot()
      );
      s.action("first_person_attack", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.player.setXRot(0.0F);
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(
         "native_strike_submitted_for_sleeves",
         GAME,
         0.0F,
         5.0F,
         mc -> MeleeComboChain.clip(0).equals(CharacterRenderer.locomotionDraws().handClip())
            && CloverMeleeCombo.state(mc.player).localFrames(mc.level.getGameTime()) >= MeleeComboChain.contactFrame(0) - 3
      );
      s.capture("grimoire_unreal_melee_first_person", GAME, 0.0F);
      s.action("strafe_into_recovery", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.keyRight.setDown(true);
      });
      s.waitFor("combat_strafe_after_strike", GAME, 0.0F, 7.0F, mc -> stride() && mc.player.getDeltaMovement().horizontalDistance() > 0.05);
      this.cast(s, "walking_fireball", "magna_exploding_fireball");
      s.action("turn_during_mobile_cast", GAME, 0.0F, (mc, audit) -> {
         mc.player.setYRot(mc.player.getYRot() + 30.0F);
         mc.player.setXRot(-23.0F);
      });
      s.waitFor("actual_legs_and_head_follow_input", GAME, 0.0F, 5.0F, mc -> this.alignedPoseTicks >= 2);
      s.capture("grimoire_mobile_cast_f5", GAME, 0.0F);
      s.waitFor("fireball_returns_to_stride_during_effect_tail", GAME, 0.0F, 5.0F, mc -> {
         long age = age(mc, "magna_exploding_fireball");
         return age >= 30L && age <= 40L && stride();
      });
      this.cast(s, "walking_buckshot", "magna_exploding_buckshot");
      s.check("half_speed_already_applied_on_request_tick", GAME, 0.0F, mc -> this.predictedSlow);
      s.waitFor("buckshot_release", GAME, 0.0F, 6.0F, mc -> age(mc, "magna_exploding_buckshot") >= 31L && stride());
      this.cast(s, "planting_grand_slam", "magna_grand_slam");
      s.waitFor("feet_hold_while_strafe_remains_pressed", GAME, 0.0F, 6.0F, mc -> this.rootSamples >= 6L);
      s.action("view_the_planted_stance_from_the_side", GAME, 0.0F, (mc, audit) -> {
         Vec3 focus = mc.player.position().add(0.0, 1.1, 0.0);
         ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         camera.snapTo(focus.x, focus.y - camera.getEyeHeight(), focus.z, 112.0F, 5.0F);
         camera.setYHeadRot(112.0F);
         mc.setCameraEntity(camera);
      });
      s.capture("grimoire_grand_slam_planted_side", GAME, 0.12F);
      s.action("resume_own_camera", GAME, 0.0F, (mc, audit) -> mc.setCameraEntity(mc.player));
      s.check("root_drift_under_one_twentieth_block", GAME, 0.0F, mc -> this.rootDrift < 0.05);
      s.waitFor(
         "stride_after_plant",
         GAME,
         0.0F,
         5.0F,
         mc -> age(mc, "magna_grand_slam") >= 34L && stride() && mc.player.position().subtract(this.plant).horizontalDistance() > 0.12
      );
      s.action(
         "request_a_page_the_book_does_not_have",
         GAME,
         0.0F,
         (mc, audit) -> {
            ClientPageCast.ask(mc, mc.player, 8, "magna_exploding_buckshot");
            HageQa.result(
               audit, "client_started_predicted_slow", "magna_exploding_buckshot".equals(ClientPageCast.pendingMove(mc.player)), "Requested ninth page"
            );
         }
      );
      s.waitFor(
         "server_refusal_releases_movement_without_a_cast",
         GAME,
         0.0F,
         4.0F,
         mc -> ClientPageCast.pendingMove(mc.player) == null
            && age(mc, "magna_exploding_buckshot") < 0L
            && stride()
            && ClientCastMovement.travelInput(mc.player, new Vec2(1.0F, 0.0F)).x == 1.0F
      );
      s.action(
         "restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            audit.log(
               "root samples "
                  + this.rootSamples
                  + ", maximum horizontal drift "
                  + this.rootDrift
                  + ", gait and look rotation deltas "
                  + this.legDelta
                  + ", "
                  + this.headDelta
                  + ", aligned pose ticks "
                  + this.alignedPoseTicks
            );
            mc.options.keyRight.setDown(false);
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            CharacterRenderer.observeSwordDraws(null);
            mc.options.setCameraType(this.originalCamera);
            HageQa.onServer(mc, p -> {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.originalBooks);
               p.getInventory().setItem(this.selected, this.savedSlot);
               p.setGameMode(this.gameMode);
               CloverMana.fill(p);
               return null;
            });
         }
      );
      s.done(GAME, 0.2F);
   }

   private void cast(ClientAudit.Script s, String step, String move) {
      s.action(step + "_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, move));
      s.waitFor(step + "_submitted", GAME, 0.0F, 6.0F, mc -> clip().equals("move:" + move));
   }

   private static String clip() {
      return CharacterRenderer.locomotionDraws().bodyClip();
   }

   private static boolean stride() {
      return clip() != null && clip().startsWith("ue_melee_s2_walk_combat");
   }

   private static long age(Minecraft mc, String move) {
      long tick = mc.level.getGameTime();
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), tick);
      return cast != null && move.equals(cast.moveId()) ? tick - cast.startTick() : -1L;
   }

   private void movement(MovementInputUpdateEvent event) {
      Minecraft mc = Minecraft.getInstance();
      if (event.getEntity() == mc.player && mc.player != null) {
         if ("magna_exploding_buckshot".equals(ClientPageCast.pendingMove(mc.player))) {
            this.predictedSlow = this.predictedSlow | Math.abs(ClientCastMovement.travelInput(mc.player, new Vec2(1.0F, 0.0F)).x - 0.5) < 0.001;
         }

         long age = age(mc, "magna_grand_slam");
         if (age >= 12L && age < 34L && mc.options.keyRight.isDown()) {
            if (this.plant == null) {
               this.plant = mc.player.position();
            }

            this.rootSamples++;
            this.rootDrift = Math.max(this.rootDrift, mc.player.position().subtract(this.plant).horizontalDistance());
         }
      }
   }

   private void draw(double now, float yaw, String clip, ComboOneMotion.Pose pose, float partial) {
      if (pose != null && "move:magna_exploding_fireball".equals(clip)) {
         LocalPlayer player = Minecraft.getInstance().player;
         ClientTakes.Play play = ClientTakes.of(player, now);
         ClientSwordLocomotion.Frame gait = ClientMeleeLocomotion.observedGait(player, now);
         if (play != null
            && !(play.tick() < 7.0)
            && gait != null
            && gait.clipId().startsWith("ue_melee_s2_walk_combat")
            && !(player.walkAnimation.speed(partial) < 0.2F)
            && !(Math.abs(player.getXRot() + 23.0F) > 0.01)) {
            ComboOneMotion.Pose raw = play.body(player, now);
            this.legDelta = Math.max(this.legDelta, (double)(1.0F - Math.abs(pose.boneRotation(8).dot(raw.boneRotation(8)))));
            this.headDelta = Math.max(this.headDelta, (double)(1.0F - Math.abs(pose.boneRotation(2).dot(raw.boneRotation(2)))));

            for (boolean right : new boolean[]{false, true}) {
               float x = right ? 2.0F : -2.0F;
               String name = right ? "bipedRightShin" : "bipedLeftShin";
               Vector3f foot = point(pose, name, x, 0.0F);
               Vector3f strideFoot = point(gait.pose(), name, x, 0.0F).rotateY((float)Math.toRadians(yaw - gait.bodyYaw()));
               if (foot.distance(strideFoot) > 0.12) {
                  return;
               }

               name = right ? "bipedRightForearm" : "bipedLeftForearm";
               if (point(pose, name, x * 3.0F, 12.0F).distance(point(raw, name, x * 3.0F, 12.0F)) > 0.12) {
                  return;
               }
            }

            Vector3f facing = new Vector3f(0.0F, 0.0F, -1.0F);
            pose.transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), facing);
            CloverFacing.Aim aim = CloverFacing.swordAim(player, partial);
            float head = aim == null ? Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot) : aim.headYaw();
            float pitch = aim == null ? Mth.lerp(partial, player.xRotO, player.getXRot()) : aim.pitch();
            double actualYaw = Math.toDegrees(Math.atan2(facing.x, -facing.z));
            double actualPitch = Math.toDegrees(Math.atan2(-facing.y, Math.hypot(facing.x, facing.z)));
            if (!(Math.abs(Mth.wrapDegrees(head - yaw - actualYaw)) > 3.0) && !(Math.abs(pitch - actualPitch) > 3.0)) {
               long tick = (long)Math.floor(now);
               if (this.lastPoseTick != tick && this.legDelta > 0.002 && this.headDelta > 0.002) {
                  this.lastPoseTick = tick;
                  this.alignedPoseTicks++;
               }
            }
         }
      }
   }

   private static Vector3f point(ComboOneMotion.Pose pose, String bone, float x, float y) {
      Vector3f point = new Vector3f(x, y, 0.0F);
      pose.transform(bone, point, new Vector3f());
      return point;
   }
}
