package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverMarsWorldVisuals;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.stats.CloverRaceRoll;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

final class CastM1WeaponCases {
   private static final String DRAW = "asta_demon_slayer_sword";
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final Class<?> GAME = ClientAudit.InGame.class;

   private CastM1WeaponCases() {
   }

   static void add(List<CastM1Case> rows) {
      asta(rows);
      mars(rows);
      CastM1LuckCases.add(rows);
   }

   private static void asta(List<CastM1Case> rows) {
      for (boolean strained : List.of(false, true)) {
         String suffix = strained ? "_strained" : "";
         CastM1Case draw = CastM1Case.page("asta", "asta_demon_slayer_sword")
            .named("draw" + suffix)
            .prepare(s -> health(s, strained))
            .input(CastM1WeaponCases::toggleBlade)
            .castStart((mc, after) -> modeTick(mc, after, false));
         if (!strained) {
            CastM1WeaponCases.DrawFrames capture = new CastM1WeaponCases.DrawFrames();
            draw.distance(2.25).prepare(s -> {
               health(s, false);
               capture.audit = s;
               s.action("face_forward_for_sword_draw", GAME, 0.0F, (mc, a) -> {
                  mc.player.setYRot(0.0F);
                  mc.player.setYHeadRot(0.0F);
                  mc.player.setXRot(0.0F);
               });
            }).during(capture::record);
         }

         rows.add(blade(draw, strained));

         for (String ability : List.of("asta_demon_slayer_leap_slam", "asta_demon_slayer_flank_lunge")) {
            CastM1Case row = CastM1Case.page("asta", ability)
               .named((ability.equals("asta_demon_slayer_leap_slam") ? "slam" : "flank") + suffix)
               .prepare(s -> wield(s, strained));
            row.buffersEveryPress = ability.equals("asta_demon_slayer_flank_lunge");
            rows.add(blade(row, strained));
         }
      }

      rows.add(
         CastM1Case.page("asta", "asta_demon_slayer_sword")
            .named("sheathe_into_fists")
            .prepare(s -> wield(s, false))
            .input(CastM1WeaponCases::toggleBlade)
            .castStart((mc, after) -> modeTick(mc, after, true))
            .ongoing(p -> !CloverUnrealSword.held(p) && !CloverModeService.active(p.getUUID()))
      );
      rows.add(
         CastM1Case.page("asta", "asta_demon_slayer_sword")
            .named("sheathe_before_free")
            .prepare(s -> wield(s, false))
            .input(CastM1WeaponCases::toggleBlade)
            .castStart((mc, after) -> modeTick(mc, after, true))
            .noReplayControl("sheathe_into_fists", 3)
            .ongoing(p -> !CloverUnrealSword.held(p) && !CloverModeService.active(p.getUUID()))
      );
      rows.add(
         blade(
            CastM1Case.page("asta", "asta_demon_slayer_sword")
               .named("draw_before_held")
               .input(CastM1WeaponCases::toggleBlade)
               .castStart((mc, after) -> modeTick(mc, after, false))
               .noReplayControl("draw", 3),
            false
         )
      );
      rows.add(
         blade(CastM1Case.page("asta", "asta_demon_slayer_leap_slam").named("slam_buffered").prepare(s -> wield(s, false)).bufferControl("slam", 4), false)
      );
      rows.add(
         blade(CastM1Case.page("asta", "asta_demon_slayer_flank_lunge").named("flank_buffered").prepare(s -> wield(s, false)).bufferControl("flank", 8), false)
      );
      CastM1Case sprint = blade(
         CastM1Case.page("asta", "asta_demon_slayer_sword")
            .named("draw_into_sprint_thrust")
            .distance(4.0)
            .input(CastM1WeaponCases::toggleBlade)
            .castStart((mc, after) -> modeTick(mc, after, false)),
         false
      );
      boolean[] landed = new boolean[]{false};
      rows.add(
         sprint.expectedSteps(ComboOneChain.COUNT, 0)
            .during((mc, age) -> {
               ClientModes.Mode mode = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
               if (CloverUnrealSword.start(mc.player).runAttack()) {
                  landed[0] = true;
               }

               if (mode != null) {
                  boolean charge = !landed[0] && age >= mode.def().mode().hold() - 9;
                  run(mc, charge);
                  mc.options.keyAttack.setDown(charge);
               }
            })
            .acceptDelay(8)
            .followup((int)Math.ceil(GreatswordTravel.duration("ue_great_sword_s2_run_attack_02") * 20.0) + 1)
            .ongoing(p -> CloverUnrealSword.start(p).runAttack())
      );
   }

   private static CastM1Case blade(CastM1Case row, boolean strained) {
      if ("asta_demon_slayer_flank_lunge".equals(row.move)) {
         row.distance(4.7).ready(aimAtLivingTarget());
      }

      return row.legal(CastM1WeaponCases::bladeFree)
         .strike(
            (p, now) -> {
               CloverUnrealSword.Start cut = CloverUnrealSword.start(p);
               return cut.strike() >= 0 && !cut.released()
                  ? new CastM1Case.Strike(cut.strike(), cut.strikeTick(), "greatsword_cut_" + cut.strike())
                  : CastM1Case.Strike.NONE;
            }
         )
         .body(
            (mc, step, clip, pose) -> {
               if (step == ComboOneChain.COUNT) {
                  return "ue_great_sword_s2_run_attack_02".equals(clip) && pose != null;
               } else {
                  ComboOneChain.Phase phase = ClientComboOne.phase(
                     mc.player, (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)
                  );
                  return (clip == null || clip.isEmpty()) && pose != null && phase != null && phase.strike() == step;
               }
            }
         )
         .followup(5)
         .ongoing(p -> CloverUnrealSword.held(p) && CloverDemonSlayerRpg.active(p) == strained)
         .cleanup(s -> {
            s.action("put_blade_away", GAME, 0.0F, (mc, a) -> {
               run(mc, false);
               if (CloverUnrealSword.held(mc.player)) {
                  toggleBlade(mc);
               }
            });
            s.waitFor("blade_mode_ended", GAME, 0.0F, 12.0F, mc -> ClientModes.get(mc.player.getId(), mc.level.getGameTime()) == null);
         });
   }

   static Predicate<Minecraft> aimAtLivingTarget() {
      int[] streak = new int[]{0};
      int[] aim = new int[]{0};
      return mc -> {
         LivingEntity target = CastM1Scenario.target(mc);
         if (target == null) {
            return false;
         } else {
            ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), aim);
            streak[0] = CloverShoulderAim.pick(mc.player, 6.0, 6.0, 1.0F) instanceof EntityHitResult e && e.getEntity() == target ? streak[0] + 1 : 0;
            return streak[0] >= 3;
         }
      };
   }

   private static boolean bladeFree(ServerPlayer p) {
      return p.isAlive()
         && !p.isSpectator()
         && !p.isPassenger()
         && CloverUnrealSword.held(p)
         && !CloverSwordGuard.blocksAttack(p)
         && HitStun.canAct(p)
         && !CloverCeremony.planted(p)
         && !CloverRaceRoll.held(p)
         && !CloverTaskLock.active(p)
         && !CloverComboService.committed(p)
         && (CloverCastService.casting(p) == null || CloverCastService.flankPlanted(p));
   }

   private static long modeTick(Minecraft mc, long after, boolean returning) {
      ClientModes.Mode mode = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
      if (mode != null && mode.state().moveId().equals("asta_demon_slayer_sword") && (!returning || !mode.state().held())) {
         long tick = returning ? mode.state().endTick() : mode.state().startTick();
         return tick >= after - 1L ? tick : -1L;
      } else {
         return -1L;
      }
   }

   private static void health(ClientAudit.Script s, boolean strained) {
      s.action("set_sword_health", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth() * (strained ? 0.07F : 1.0F));
         return null;
      }));
   }

   private static void toggleBlade(Minecraft mc) throws ReflectiveOperationException {
      ClientAudit.Script.tapKey(mc, BattleMode.slotKey(0));
   }

   static void run(Minecraft mc, boolean down) {
      mc.options.keyUp.setDown(down);
      mc.options.keySprint.setDown(down);
   }

   private static void wield(ClientAudit.Script s, boolean strained) {
      health(s, strained);
      s.action("draw_bound_sword", GAME, 0.0F, (mc, a) -> toggleBlade(mc));
      s.waitFor("sword_ready_for_page", GAME, 0.0F, 12.0F, mc -> CloverUnrealSword.held(mc.player) && CloverDemonSlayerRpg.active(mc.player) == strained);
   }

   private static void mars(List<CastM1Case> rows) {
      for (String id : CloverMarsKit.PAGES) {
         CastM1Case row = CastM1Case.page("mars", id).castStart((mc, after) -> marsTick(mc, id, after, "cast"));
         row.ready(mc -> {
            MoveBarPaint.Bar bar = BattleMode.bar();
            int slot = GrimoireUnlockRules.slotOfPage("mars", HageQa.page(mc, id));
            return bar != null && bar.open() >= 6 && id.equals(bar.slots().get(slot).icon());
         });
         if (id.equals("mars_nemean_armor")) {
            row.ongoing(p -> CloverMarsStatus.of(p).armorHp() > 0.0F);
         }

         if (id.equals("mars_laevateinn")) {
            row.ongoing(p -> CloverMarsStatus.of(p).swordEnd() > p.level().getGameTime());
         }

         rows.add(row);
      }

      for (int i = 0; i < 3; i++) {
         int step = i;
         rows.add(
            CastM1Case.page("mars", "mars_laevateinn")
               .named("laevateinn_command_" + (i + 1))
               .prepare(s -> forge(s, step))
               .castStart((mc, after) -> marsTick(mc, "mars_laevateinn", after, "swing"))
               .ongoing(p -> CloverMarsStatus.of(p).swordEnd() > p.level().getGameTime() == step < 2)
         );
      }

      rows.add(
         CastM1Case.page("mars", "mars_laevateinn")
            .named("laevateinn_facet_finisher")
            .distance(7.0)
            .prepare(s -> {
               facets(s, 1);
               forge(s, 2);
               s.action("offer_facets", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(true));
               s.waitFor("one_earned_facet_offered", GAME, 0.0F, 5.0F, mc -> mc.player.isShiftKeyDown() && CloverMarsStatus.of(mc.player).facets() == 1);
            })
            .castStart((mc, after) -> marsTick(mc, "mars_laevateinn", after, "swing"))
            .during((mc, age) -> mc.options.keyShift.setDown(false))
            .ongoing(p -> CloverMarsStatus.of(p).swordEnd() == 0L && CloverMarsStatus.of(p).facets() == 0)
            .cleanup(s -> s.action("release_offer", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(false)))
      );
      titan(rows);
   }

   private static void page(Minecraft mc, String id) throws ReflectiveOperationException {
      int slot = GrimoireUnlockRules.slotOfPage("mars", HageQa.page(mc, id));
      ClientAudit.Script.tapKey(mc, BattleMode.slotKey(slot));
   }

   private static void forge(ClientAudit.Script s, int prior) {
      s.action("forge_sword", GAME, 0.0F, (mc, a) -> page(mc, "mars_laevateinn"));

      for (int i = 0; i <= prior; i++) {
         int step = i;
         s.waitFor("forged_sword_ready_" + i, GAME, 0.0F, 9.0F, mc -> {
            try {
               return HageQa.onServer(mc, p -> CloverMarsStatus.of(p).swordNext() == step && !CloverMarsCombat.busy(p));
            } catch (Exception var3x) {
               throw new IllegalStateException(var3x);
            }
         });
         if (i < prior) {
            s.action("prior_sword_command_" + i, GAME, 0.0F, (mc, a) -> page(mc, "mars_laevateinn"));
         }
      }
   }

   private static void facets(ClientAudit.Script s, int amount) {
      s.action("raise_armor_for_facets", GAME, 0.0F, (mc, a) -> page(mc, "mars_nemean_armor"));
      s.waitFor("armor_ready_to_absorb", GAME, 0.0F, 8.0F, mc -> CloverMarsStatus.of(mc.player).armorHp() > 0.0F);
      s.action("earn_facets_with_frontal_armor_absorbs", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         LivingEntity foe = CastM1Scenario.target(p);

         for (int i = 0; i < amount; i++) {
            p.invulnerableTime = 0;
            p.hurtServer(p.level(), p.damageSources().mobAttack(foe), 3.0F);
         }

         return null;
      }));
      s.waitFor("earned_required_facets", GAME, 0.0F, 7.0F, mc -> CloverMarsStatus.of(mc.player).facets() >= amount);
   }

   private static void titan(List<CastM1Case> rows) {
      String titan = "mars_heavy_armored_titan";
      long[][] arms = new long[][]{{-1L, -1L}, {-1L, -1L}, {-1L, -1L}};
      rows.add(
         CastM1Case.page("mars", titan)
            .named("titan_mount_punch")
            .prepare(s -> {
               facets(s, 2);
               s.action("observe_commanded_titan_arms", GAME, 0.0F, (mc, a) -> CloverMarsWorldVisuals.observeTitanArms((owner, step, accepted, arm, clock) -> {
                  if (owner == mc.player.getId()) {
                     arms[step][arm.equals("arm_l") ? 0 : 1] = accepted;
                  }
               }));
            })
            .input(mc -> ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE))
            .castStart((mc, after) -> marsTick(mc, titan, after, "cast"))
            .legal(p -> {
               CloverMarsCombat.TitanCommand command = CloverMarsCombat.titanCommand(p);
               return command != null && command.ready();
            })
            .strike(
               (p, now) -> {
                  CloverMarsCombat.TitanCommand command = CloverMarsCombat.titanCommand(p);
                  return command != null && command.step() >= 0
                     ? new CastM1Case.Strike(command.step(), command.start(), "mars_titan_punch_" + command.step())
                     : CastM1Case.Strike.NONE;
               }
            )
            .externalBody((mc, step, started) -> arms[step][0] == started && arms[step][1] == started)
            .followup(CloverMarsKit.page(titan).windup()[0] + CloverMarsKit.page(titan).recovery()[0] + 1)
            .ongoing(CloverMarsCombat::mounted)
            .cleanup(s -> s.action("stop_titan_arm_observer", GAME, 0.0F, (mc, a) -> CloverMarsWorldVisuals.observeTitanArms(null)))
      );
      rows.add(
         CastM1Case.page("mars", titan)
            .named("dismount_to_fists")
            .prepare(s -> {
               s.action("reset_prior_mount_fixture_cooldown", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
                  p.getCooldowns().removeCooldown(BlockClover.id(titan));
                  return null;
               }));
               facets(s, 2);
               s.action("raise_titan", GAME, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE));
               s.waitFor("mounted_before_dismount", GAME, 0.0F, 9.0F, mc -> CloverMarsStatus.of(mc.player).titanHp() > 0.0F);
            })
            .input(mc -> ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE))
            .castStart((mc, after) -> marsTick(mc, titan, after, "off"))
            .ongoing(p -> !CloverMarsCombat.mounted(p))
      );
   }

   static long marsTick(Minecraft mc, String id, long after, String event) {
      CloverMarsEventPayload latest = ClientMarsEffects.latest(mc.player.getId(), id);
      if (latest == null) {
         return -1L;
      } else {
         ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), latest.start(), id);
         if (run == null) {
            return -1L;
         } else {
            for (CloverMarsEventPayload e : run.events().reversed()) {
               if (event.equals(e.event()) && e.tick() >= after - 1L) {
                  return e.tick();
               }
            }

            return -1L;
         }
      }
   }

   private static final class DrawFrames {
      ClientAudit.Script audit;
      int saved;

      void record(Minecraft mc, int age) {
         ClientModes.Mode mode = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
         if (mode != null) {
            CloverUnrealSword.Start strike = ClientComboOne.displayed(mc.player, mc.level.getGameTime());
            int beat = 0;
            String phase = "draw";
            if (strike.strike() >= 0 && strike.strike() <= 1) {
               long elapsed = mc.level.getGameTime() - strike.strikeTick();
               if (elapsed < 3L) {
                  return;
               }

               beat = 1 + strike.strike() * 2 + (elapsed >= 7L ? 1 : 0);
               phase = "cut_" + (strike.strike() + 1) + "_age_" + elapsed;
            } else if (age < mode.def().mode().hold() - 3 || age >= mode.def().mode().hold()) {
               return;
            }

            int bit = 1 << beat;
            if ((this.saved & bit) == 0) {
               this.saved |= bit;
               String name = "asta_draw_" + phase + "_tick_" + mc.level.getGameTime() + ".png";
               this.audit
                  .log(
                     "Native participant capture "
                        + name
                        + " camera="
                        + mc.gameRenderer.mainCamera().position()
                        + " feet="
                        + mc.player.position()
                        + " yaw="
                        + mc.player.getYRot()
                        + " pitch="
                        + mc.player.getXRot()
                  );
               Screenshot.grab(this.audit.output().toFile(), name, mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
            }
         }
      }
   }
}
