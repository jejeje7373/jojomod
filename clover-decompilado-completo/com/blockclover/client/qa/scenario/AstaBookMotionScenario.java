package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverItems;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class AstaBookMotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SWORD = "asta_demon_slayer_sword";
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final int SPOT = 840;
   private final List<AstaBookMotionScenario.Sample> samples = new CopyOnWriteArrayList<>();
   private final List<String> flankSides = new CopyOnWriteArrayList<>();
   private ClientAudit.Script script;
   private Vec3 arena;
   private Mob dummy;
   private CameraType oldCamera;
   private volatile String phase = "";
   private volatile long start;
   private long firstStrikeEnd;

   @Override
   public String description() {
      return "Asta's floating grimoire on book.motion: draw grab exact, held drift, Leap Slam, flank both sides, third and first person";
   }

   @Override
   public void build(ClientAudit.Script steps) {
      HageQa.allPages(steps);
      this.script = steps;
      steps.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      steps.action(
         "observe_book",
         GAME,
         0.0F,
         (mc, s) -> {
            this.oldCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CloverBookFloatRenderer.observeMotion(
               sample -> {
                  Minecraft m = Minecraft.getInstance();
                  if (m.player != null && sample.entityId() == m.player.getId() && !this.phase.isEmpty()) {
                     CloverBookFloatRenderer.BookShift shift = CloverBookFloatRenderer.shift(sample.entityId());
                     double tick = (double)m.level.getGameTime() + m.getDeltaTracker().getGameTimeDeltaPartialTick(false) - this.start;
                     double[] o = shift == null ? new double[3] : shift.pose().offset();
                     this.samples
                        .add(
                           new AstaBookMotionScenario.Sample(
                              this.phase,
                              tick,
                              Math.sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2]),
                              shift == null ? 0.0 : shift.pose().lag(),
                              sample.firstPerson()
                           )
                        );
                  }
               }
            );
         }
      );
      this.server("stage", p -> {
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(52, 52).getHeight(Types.MOTION_BLOCKING, 840, 840) + 1;
         this.arena = new Vec3(840.5, y, 840.5);
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
      });
      steps.waitFor("arena_loaded", GAME, 0.0F, 15.0F, mc -> this.arena != null && mc.player.position().distanceToSqr(this.arena) < 2.0 && mc.player.onGround());
      this.server("equip_five_leaf", p -> hold(p, "asta_demon_slayer_sword"));
      HageQa.drawBook(steps, "five_leaf", "asta");
      this.server("draw_sword", p -> {
         CloverModeService.keyToggle(p);
         this.start = p.level().getGameTime();
         this.phase = "draw";
      });
      steps.waitFor("draw_held", GAME, 0.0F, 10.0F, mc -> mc.level.getGameTime() >= this.start + 60L);
      steps.action("held_phase", GAME, 0.0F, (mc, s) -> this.phase = "held");
      this.at("held_drift_a", 66.0);
      this.at("held_drift_b", 78.0);
      steps.action("swing_before_slam", GAME, 0.0F, (mc, s) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      steps.waitFor("swing_synced", GAME, 0.0F, 4.0F, mc -> ClientComboOne.start(mc.player).strike() == 0);
      this.server(
         "page_during_committed_M1",
         p -> {
            CloverUnrealSword.Start attack = CloverUnrealSword.start(p);
            CloverGrimoires.Book book = hold(p, "asta_demon_slayer_leap_slam");
            CloverMovePickRules.Refusal pick = CloverPages.pick(p, book.moves().indexOf(book.page("asta_demon_slayer_leap_slam")));
            boolean cast = CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, book);
            HageQa.result(
               this.script,
               "sword page cannot interrupt the committed strike",
               pick == CloverMovePickRules.Refusal.NONE
                  && attack.strike() == 0
                  && p.level().getGameTime() < attack.handoffTick()
                  && !cast
                  && CloverUnrealSword.start(p).strikeTick() == attack.strikeTick(),
               "age " + (p.level().getGameTime() - attack.strikeTick()) + ", cast accepted " + cast
            );
            if (attack.strike() == 0) {
               this.firstStrikeEnd = attack.strikeTick() + attack.durationTicks();
            }
         }
      );
      steps.waitFor("swing_recovery", GAME, 0.0F, 4.0F, mc -> {
         CloverUnrealSword.Start attack = ClientComboOne.start(mc.player);
         return attack.strike() == 0 && mc.level.getGameTime() >= attack.handoffTick();
      });
      this.cast("asta_demon_slayer_leap_slam", "", false);
      this.server(
         "page_replaces_M1_recovery",
         p -> HageQa.result(
            this.script,
            "slam takes over before the strike recovery ends",
            CloverUnrealSword.start(p).strike() < 0 && CloverCastService.casting(p) != null && this.start < this.firstStrikeEnd,
            "cast tick " + this.start + ", strike recovery originally ended at " + this.firstStrikeEnd
         )
      );
      this.at("slam_crouch", 3.5);
      this.at("slam_airborne", 13.0);
      this.at("slam_impact", 23.0);
      this.settle("slam_over", 40.0);
      this.cast("asta_demon_slayer_flank_lunge", "_right", false);
      steps.action(
         "press_attack_before_plant",
         GAME,
         0.0F,
         (mc, s) -> {
            long at = mc.level.getGameTime() - this.start;
            HageQa.result(
               s, "early attack precedes flank arrival", at + 1L < CloverSwordAbility.of("asta_demon_slayer_flank_lunge").arrival(), "click tick " + at
            );
            KeyMapping.click(mc.options.keyAttack.getKey());
         }
      );
      this.at("flank_right", 7.0);
      this.settle("flank_right_over", 32.0);
      this.server(
         "early_attack_does_not_queue",
         p -> HageQa.result(
            this.script,
            "an airborne flank click cannot attack",
            CloverUnrealSword.start(p).strike() < 0 && this.dummy.getHealth() == this.dummy.getMaxHealth(),
            "target health " + this.dummy.getHealth()
         )
      );
      this.cast("asta_demon_slayer_flank_lunge", "_left", true);
      this.at("flank_left", 7.0);
      this.settle("flank_left_over", 32.0);
      steps.action("first_person", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.phase = "held";
         this.start = mc.level.getGameTime();
      });
      this.at("held_drift_first_person", 12.0);
      this.cast("asta_demon_slayer_leap_slam", "_fp", false);
      this.at("slam_crouch_first_person", 3.5);
      this.at("slam_airborne_first_person", 13.0);
      this.at("slam_impact_first_person", 23.0);
      this.settle("slam_fp_over", 40.0);
      this.cast("asta_demon_slayer_flank_lunge", "_fp", false);
      this.at("flank_first_person", 7.0);
      steps.waitFor("press_attack_at_plant", GAME, 0.0F, 4.0F, mc -> {
         long at = mc.level.getGameTime() - this.start;
         if (at < Math.ceil(CloverSwordAbility.of("asta_demon_slayer_flank_lunge").arrival())) {
            return false;
         } else {
            HageQa.result(this.script, "attack pressed during the planted flank", at < 20L, "click tick " + at);
            KeyMapping.click(mc.options.keyAttack.getKey());
            return true;
         }
      });
      steps.waitFor("flank_starts_greatsword_M1", GAME, 0.0F, 4.0F, mc -> ClientComboOne.start(mc.player).strike() == 0);
      this.server(
         "flank_handoff_timing_and_heading",
         p -> {
            CloverUnrealSword.Start attack = CloverUnrealSword.start(p);
            long tick = attack.strikeTick() - this.start;
            float targetYaw = (float)Math.toDegrees(Math.atan2(attack.x() - this.dummy.getX(), this.dummy.getZ() - attack.z()));
            float error = Math.abs(Mth.wrapDegrees(attack.yaw() - targetYaw));
            HageQa.result(
               this.script,
               "planted flank click starts M1 facing the target as recovery ends",
               attack.strike() == 0 && tick == CloverGrimoires.move("asta_demon_slayer_flank_lunge").endTick() && error < 2.0F,
               "strike " + attack.strike() + ", tick " + tick + ", heading error " + error
            );
         }
      );
      this.settle("flank_fp_over", 32.0);
      steps.action(
         "results",
         GAME,
         0.0F,
         (mc, s) -> {
            this.phase = "";
            HageQa.result(
               s,
               "draw grab is the authored place",
               this.has("draw", 0.0, 36.0) && this.max("draw", 0.0, 36.0, false) < 1.0E-6 && this.max("draw", 0.0, 36.0, true) < 1.0E-6,
               "max offset ticks 0-36 " + this.max("draw", 0.0, 36.0, false)
            );
            HageQa.result(s, "held loop drifts", this.max("held", 0.0, 1.0E9, false) > 0.03, "max offset " + this.max("held", 0.0, 1.0E9, false));
            HageQa.result(
               s,
               "leap slam moves the book",
               this.max("asta_demon_slayer_leap_slam", 0.0, 31.0, false) > 0.4,
               "max offset " + this.max("asta_demon_slayer_leap_slam", 0.0, 31.0, false)
            );
            HageQa.result(
               s,
               "flank moves the book",
               this.max("asta_demon_slayer_flank_lunge_right", 0.0, 25.0, false) > 0.4
                  && this.max("asta_demon_slayer_flank_lunge_left", 0.0, 25.0, false) > 0.4,
               "right "
                  + this.max("asta_demon_slayer_flank_lunge_right", 0.0, 25.0, false)
                  + ", left "
                  + this.max("asta_demon_slayer_flank_lunge_left", 0.0, 25.0, false)
                  + ", sides "
                  + this.flankSides
            );
            HageQa.result(s, "flank both sides", this.flankSides.contains("_right:1") && this.flankSides.contains("_left:-1"), "sides " + this.flankSides);
            HageQa.result(
               s,
               "first person moves too",
               this.max("asta_demon_slayer_leap_slam", 0.0, 31.0, true) > 0.4,
               "max offset " + this.max("asta_demon_slayer_leap_slam", 0.0, 31.0, true)
            );
            AstaBookMotionScenario.Sample worst = this.samples.stream().max(Comparator.comparingDouble(AstaBookMotionScenario.Sample::lag)).orElse(null);
            HageQa.result(
               s,
               "lag within the cap",
               worst != null && worst.lag() <= 1.0,
               worst == null
                  ? "no frames"
                  : "max lag " + worst.lag() + " in " + worst.phase() + " at " + worst.tick() + " over " + this.samples.size() + " frames"
            );
         }
      );
      steps.action("restore", GAME, 0.0F, (mc, s) -> {
         CloverBookFloatRenderer.observeMotion(null);
         mc.options.keyLeft.setDown(false);
         if (this.oldCamera != null) {
            mc.options.setCameraType(this.oldCamera);
         }
      });
      this.server("restore_server", p -> {
         if (this.dummy != null) {
            this.dummy.discard();
         }

         if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
            CloverModeService.keyToggle(p);
         }
      });
      steps.done(GAME, 1.0F);
   }

   private boolean has(String phase, double from, double to) {
      return this.samples.stream().anyMatch(x -> x.phase.equals(phase) && x.tick >= from && x.tick <= to);
   }

   private double max(String phase, double from, double to, boolean firstPerson) {
      return this.samples
         .stream()
         .filter(x -> x.phase.startsWith(phase) && x.firstPerson == firstPerson && x.tick >= from && x.tick <= to)
         .mapToDouble(AstaBookMotionScenario.Sample::offset)
         .max()
         .orElse(-1.0);
   }

   private void cast(String move, String suffix, boolean left) {
      if (left) {
         this.script.action("strafe_left" + suffix, GAME, 0.0F, (mc, s) -> mc.options.keyLeft.setDown(true));
         this.script.waitFor("left_sent" + suffix, GAME, 0.0F, 2.0F, mc -> mc.player.input.keyPresses.left());
      }

      this.server("cast" + move + suffix, p -> {
         if (this.dummy != null) {
            this.dummy.discard();
         }

         p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         this.dummy = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         this.dummy.setNoAi(true);
         this.dummy.setPersistenceRequired();
         this.dummy.snapTo(this.arena.x, this.arena.y, this.arena.z + 4.4, 180.0F, 0.0F);
         p.level().addFreshEntity(this.dummy);
      });
      this.script
         .waitFor(
            "page" + move + suffix,
            GAME,
            0.0F,
            8.0F,
            mc -> {
               try {
                  return HageQa.onServer(
                     mc,
                     p -> {
                        p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
                        CloverGrimoires.Book book = hold(p, move);
                        return CloverPages.pick(p, book.moves().indexOf(book.page(move))) == CloverMovePickRules.Refusal.NONE
                           && CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, book);
                     }
                  );
               } catch (Exception var4) {
                  return false;
               }
            }
         );
      this.script.waitFor("seen" + move + suffix, GAME, 0.0F, 5.0F, mc -> {
         CloverActiveCasts.Cast cast = CloverActiveCasts.get(mc.player.getId());
         if (cast != null && cast.move().id().equals(move) && cast.startTick() > this.start) {
            this.start = cast.startTick();
            this.phase = move + suffix;
            CastStartPayload payload = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (move.equals("asta_demon_slayer_flank_lunge") && payload != null) {
               this.flankSides.add(suffix + ":" + CloverSwordAbility.side(payload.seed()));
            }

            mc.options.keyLeft.setDown(false);
            return true;
         } else {
            return false;
         }
      });
   }

   private void settle(String name, double tick) {
      this.script.waitFor(name, GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() >= this.start + tick);
      this.script.action(name + "_held", GAME, 0.0F, (mc, s) -> this.phase = "held");
   }

   private void at(String name, double tick) {
      this.script
         .waitFor(
            name + "_tick",
            GAME,
            0.0F,
            8.0F,
            mc -> (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false) >= this.start + tick
         );
      this.script.capture(name, GAME, 0.0F);
      this.script
         .action(
            name + "_offset",
            GAME,
            0.0F,
            (mc, s) -> {
               CloverBookFloatRenderer.BookShift shift = CloverBookFloatRenderer.shift(mc.player.getId());
               s.log(
                  name
                     + " @"
                     + (mc.level.getGameTime() - this.start)
                     + ": book "
                     + (shift == null ? "rigid" : "offset " + Arrays.toString(shift.pose().offset()) + " tilt " + Arrays.toString(shift.pose().tilt()))
               );
            }
         );
   }

   private static CloverGrimoires.Book hold(ServerPlayer player, String move) {
      CloverGrimoireItem item = CloverItems.GRIMOIRES
         .stream()
         .map(entry -> (CloverGrimoireItem)entry.get())
         .filter(i -> move.equals(i.book().mode()) || i.book().page(move) != null)
         .findFirst()
         .orElseThrow();
      if (!(player.getMainHandItem().getItem() instanceof CloverGrimoireItem held && held == item)) {
         player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
      }

      return item.book();
   }

   private void server(String name, Consumer<ServerPlayer> run) {
      this.script.action(name, GAME, 0.0F, (mc, s) -> {
         try {
            HageQa.onServer(mc, p -> {
               run.accept(p);
               return true;
            });
         } catch (Exception var5) {
            s.fail(name + ": " + var5);
         }
      });
   }

   private record Sample(String phase, double tick, double offset, double lag, boolean firstPerson) {
   }
}
