package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class CastM1OtherCases {
   private CastM1OtherCases() {
   }

   static void add(List<CastM1Case> rows) {
      rows.add(CastM1Case.page("hage_three_leaf", "hage_three_leaf_mana_bolt"));

      for (String move : CloverMagnaKit.PAGES) {
         rows.add(CastM1Case.page("magna", move));
      }

      rows.add(
         CastM1Case.page("revchi", "revchi_iron_chain_binding").ongoing(p -> CloverRevchiStatus.of(CastM1Scenario.target(p)).bound(p.level().getGameTime()))
      );
      rows.add(CastM1Case.page("revchi", "revchi_pitless_viper").ongoing(p -> CloverRevchiStatus.of(CastM1Scenario.target(p)).rendStacks() > 0));
      rows.add(sealedViper());

      for (String move : CloverLotusKit.PAGES) {
         CastM1Case row = CastM1Case.page("lotus", move);
         if (CloverLotusKit.page(move).range() > 0) {
            boolean[] marked = new boolean[]{false};
            row.prepare(s -> aimAtSmokeFloor(s, move)).during((mc, age) -> {
               CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
               if (cast != null && cast.moveId().equals(move)) {
                  marked[0] |= ClientLotusEffects.events(mc.player.getId(), cast.startTick()).stream().anyMatch(event -> event.event().equals("tell"));
               }
            }).cleanup(s -> s.check(move + "_marked_real_ground", ClientAudit.InGame.class, 0.0F, mc -> marked[0]));
         }

         rows.add(row);
      }

      rows.add(dismissDome());
      long[] nextFuneral = new long[]{-1L};
      rows.add(funeral(false, nextFuneral));

      for (String move : CloverHeathKit.PAGES) {
         if (!move.equals("heath_ice_funeral")) {
            rows.add(CastM1Case.page("heath", move));
         }
      }

      rows.add(funeral(true, nextFuneral));
   }

   private static void aimAtSmokeFloor(ClientAudit.Script s, String move) {
      int[] streak = new int[]{0};
      s.waitFor("aim_at_floor_for_" + move, ClientAudit.InGame.class, 0.0F, 10.0F, mc -> {
         Vec3 point = mc.player.position().add(1.6, 0.08, 3.8);
         ShoulderAimScenario.aimAt(mc, point, streak);

         try {
            return HageQa.onServer(mc, p -> {
               Vec3 aim = CloverCastService.aim(p, p.level());
               Vec3 direction = aim.subtract(p.position());
               double range = CloverLotusKit.page(move).range();
               if (!(direction.horizontalDistance() < 0.5) && !(direction.z <= 0.0)) {
                  Vec3 mark = p.position().add(direction.scale(Math.min(1.0, range / direction.horizontalDistance())));
                  BlockHitResult ground = SpellClip.ground(p.level(), mark.add(0.0, 0.38, 0.0), mark.subtract(0.0, 24.0, 0.0));
                  return ground.getType() == Type.BLOCK && SpellClip.clear(p.level(), p.getEyePosition(), ground.getLocation().add(0.0, 0.08, 0.0), p);
               } else {
                  return false;
               }
            });
         } catch (Exception var5) {
            throw new IllegalStateException(var5);
         }
      });
   }

   private static CastM1Case sealedViper() {
      int[] executions = new int[]{-1};
      return CastM1Case.page("revchi", "revchi_pitless_viper")
         .named("revchi_viper_after_binding")
         .prepare(s -> s.action("cast_binding_before_viper", ClientAudit.InGame.class, 0.0F, (mc, log) -> {
            executions[0] = HageQa.onServer(mc, player -> CloverRevchiCombat.qaSealedExecutions());
            CastM1Scenario.physicalPage(mc, "revchi_iron_chain_binding");
         }))
         .ready(
            mc -> {
               CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
               LivingEntity target = CastM1Scenario.target(mc);
               return target != null
                  && cast != null
                  && cast.moveId().equals("revchi_iron_chain_binding")
                  && CloverRevchiStatus.of(target).manaSealed(mc.level.getGameTime())
                  && mc.level.getGameTime() >= cast.startTick() + CloverRevchiKit.binding().busyTo() - 1L;
            }
         )
         .ongoing(p -> CloverRevchiStatus.of(CastM1Scenario.target(p)).rendStacks() > 0 && CloverRevchiCombat.qaSealedExecutions() > executions[0]);
   }

   private static CastM1Case funeral(boolean charged, long[] nextAvailable) {
      long[] start = new long[]{-1L};
      boolean[] receivedHit = new boolean[]{false};
      boolean[] branchObserved = new boolean[]{false};
      String label = charged ? "heath_ice_funeral_counter" : "heath_ice_funeral_backlash";
      return CastM1Case.page("heath", "heath_ice_funeral")
         .named(label)
         .ready(mc -> mc.level.getGameTime() >= nextAvailable[0])
         .during(
            (mc, age) -> {
               long now = mc.level.getGameTime();
               CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
               if (cast != null && cast.moveId().equals("heath_ice_funeral")) {
                  start[0] = cast.startTick();
                  nextAvailable[0] = start[0] + CloverHeathKit.cooldown(mc.player, "heath_ice_funeral") + 1L;
               }

               if (charged && !receivedHit[0] && age >= 16 && age < 35) {
                  receivedHit[0] = HageQa.onServer(
                     mc,
                     player -> {
                        LivingEntity enemy = CastM1Scenario.target(player);
                        if (enemy == null) {
                           return false;
                        } else {
                           MobEffectInstance original = player.getEffect(MobEffects.RESISTANCE);
                           MobEffectInstance saved = original == null ? null : new MobEffectInstance(original);
                           if (saved != null) {
                              player.removeEffect(MobEffects.RESISTANCE);
                           }

                           Boolean var4x;
                           try {
                              player.invulnerableTime = 0;
                              var4x = player.hurtServer(player.level(), player.damageSources().mobAttack(enemy), 8.0F)
                                 && CloverHeathStatus.of(player).charge() >= 4.0F;
                           } finally {
                              if (saved != null) {
                                 player.addEffect(saved);
                              }
                           }

                           return var4x;
                        }
                     }
                  );
               }

               branchObserved[0] |= ClientHeathEffects.events(mc.player.getId(), start[0])
                  .stream()
                  .anyMatch(e -> charged ? e.event().equals("release") && e.value() > 0.0 : e.event().equals("backlash"));
            }
         )
         .cleanup(s -> s.check(label + "_actual_counter_outcome", ClientAudit.InGame.class, 0.0F, mc -> branchObserved[0] && (!charged || receivedHit[0])));
   }

   private static CastM1Case dismissDome() {
      long[] dome = new long[]{-1L};
      long[] opened = new long[]{-1L};
      long[] release = new long[]{-1L};
      CloverLotusKit.Page prison = CloverLotusKit.page("lotus_degenerate_kings_smoke_prison");
      return CastM1Case.page("lotus", "lotus_degenerate_kings_smoke_prison")
         .named("lotus_dome_manual_dismissal")
         .prepare(
            s -> {
               aimAtSmokeFloor(s, "lotus_degenerate_kings_smoke_prison");
               s.action("raise_smoke_prison", ClientAudit.InGame.class, 0.0F, (mc, log) -> {
                  opened[0] = HageQa.onServer(mc, p -> p.level().getGameTime());
                  CastM1Scenario.physicalPage(mc, "lotus_degenerate_kings_smoke_prison");
               });
               s.waitFor(
                  "smoke_prison_committed",
                  ClientAudit.InGame.class,
                  0.0F,
                  12.0F,
                  mc -> {
                     long now = mc.level.getGameTime();
                     CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
                     if (cast != null && cast.moveId().equals("lotus_degenerate_kings_smoke_prison") && cast.startTick() >= opened[0]) {
                        dome[0] = cast.startTick();
                     }

                     return dome[0] >= 0L
                        && ClientLotusEffects.events(mc.player.getId(), dome[0]).stream().anyMatch(event -> event.event().equals("tell"))
                        && now >= dome[0] + prison.commit() + 8L
                        && !ClientControlLock.locked();
                  }
               );
            }
         )
         .input(mc -> {
            release[0] = HageQa.onServer(mc, p -> p.level().getGameTime());
            CastM1Scenario.physicalPage(mc, "lotus_degenerate_kings_smoke_prison");
         })
         .castStart(
            (mc, after) -> ClientLotusEffects.events(mc.player.getId(), dome[0])
               .stream()
               .filter(event -> event.event().equals("endField") && event.tick() >= release[0] && event.tick() < dome[0] + prison.end())
               .mapToLong(event -> event.tick())
               .findFirst()
               .orElse(-1L)
         )
         .cleanup(
            s -> s.action(
               "manual_smoke_release_receipt",
               ClientAudit.InGame.class,
               0.0F,
               (mc, log) -> log.log(
                  "Prison cast=" + dome[0] + " release key=" + release[0] + " server outcomes=" + ClientLotusEffects.events(mc.player.getId(), dome[0])
               )
            )
         );
   }
}
