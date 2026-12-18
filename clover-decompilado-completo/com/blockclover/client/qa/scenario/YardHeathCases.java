package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

final class YardHeathCases {
   private YardHeathCases() {
   }

   static void grounded(ClientAudit.Script s) {
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      long[] input = new long[1];
      long[] start = new long[]{-1L};
      int[] initial = new int[1];
      int[] streak = new int[1];
      s.action("ground_freeze_walk_to_dummies", game, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 at = SiteGround.anchor("yard", "dummy_1").add(0.0, 0.0, -4.0);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
         CloverMana.fill(p);
         p.getCooldowns().removeCooldown(BlockClover.id("heath_ground_freeze"));
         initial[0] = dummyCount(p);
         return null;
      }));
      s.waitFor(
         "ground_freeze_aim_at_grounded_straw",
         game,
         0.5F,
         12.0F,
         mc -> ShoulderAimScenario.aimAt(mc, SiteGround.anchor("yard", "dummy_1").add(0.0, 0.7, 0.0), streak)
      );
      s.action("ground_freeze_normal_page_key", game, 0.0F, (mc, log) -> {
         input[0] = HageQa.onServer(mc, p -> p.level().getGameTime());
         HageQa.castPage(mc, "heath_ground_freeze");
      });
      s.waitFor("ground_freeze_confirm_server_cast", game, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "heath_ground_freeze".equals(cast.moveId()) && cast.startTick() >= input[0]) {
            start[0] = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.action(
         "ground_freeze_dummy_impact",
         game,
         3.3F,
         (mc, log) -> {
            CloverHeathEventPayload launch = ClientHeathEffects.events(mc.player.getId(), start[0])
               .stream()
               .filter(event -> event.event().equals("cast"))
               .findFirst()
               .orElseThrow();
            HageQa.onServer(
               mc,
               p -> {
                  DrillProp dummy = Drills.props(p, DrillProp.Kind.DUMMY).stream().filter(prop -> prop.spot() == 0).findFirst().orElseThrow();
                  long hit = dummy.sinceHit() < 0L ? -1L : p.level().getGameTime() - dummy.sinceHit();
                  Vec3 feet = dummy.position();
                  double floor = CloverCastService.ground(p.level(), feet.add(0.0, -0.01, 0.0));
                  Vec3 local = CloverHeathGeometry.local(launch.origin(), launch.yaw(), feet);
                  double arrival = CloverHeathGeometry.freezeArrival(
                     local, dummy.getBbWidth() / 2.0F, floor - launch.origin().y, CloverHeathKit.page("heath_ground_freeze")
                  );
                  boolean passed = start[0] >= input[0]
                     && hit >= start[0] + CloverHeathKit.page("heath_ground_freeze").beat("travel")
                     && dummyCount(p) == initial[0] + 1;
                  HageQa.result(
                     log,
                     "grounded_wave_reached_dummy",
                     passed,
                     "input="
                        + input[0]
                        + " cast="
                        + start[0]
                        + " impact="
                        + hit
                        + " origin="
                        + launch.origin()
                        + " yaw="
                        + launch.yaw()
                        + " target="
                        + launch.pos()
                        + " feet="
                        + feet
                        + " floor="
                        + floor
                        + " arrival="
                        + arrival
                        + " sight="
                        + dummy.visibleFrom(p, launch.origin().add(0.0, 0.65, 0.0))
                        + " support="
                        + p.level().getBlockState(BlockPos.containing(feet.add(0.0, -0.01, 0.0)))
                        + " credit="
                        + initial[0]
                        + "->"
                        + dummyCount(p)
                  );
                  return null;
               }
            );
         }
      );
   }

   private static int dummyCount(ServerPlayer player) {
      return QuestService.state(player).drillHits.getOrDefault("dummies", Map.of()).getOrDefault(0, 0);
   }

   static void add(List<YardCastCase> cases) {
      cases.add(YardCastCase.page("hage_three_leaf", "hage_three_leaf_mana_bolt", 8.0, 24, 9).after(6));
      cases.add(new YardCastCase("hage_three_leaf", "mana_bolt_wide", 8.0, 50, 0, (mc, tick) -> {
         DrillProp disc = YardCastCase.target(mc);
         if (disc != null) {
            ShoulderAimScenario.aimAt(mc, disc.getBoundingBox().getCenter().add(0.0, 0.0, -4.0), new int[1]);
            if (tick == 18) {
               HageQa.castPage(mc, "hage_three_leaf_mana_bolt");
            }
         }
      }).withoutCredit());
      boolean[] selected = new boolean[]{false};
      long[] impact = new long[]{-1L};
      cases.add(new YardCastCase("heath", "heath_heavenly_ice_fang", 8.0, 110, 0, (mc, tick) -> {
         YardCastCase.aim(mc, 0);
         if (!selected[0] && Math.floorMod(mc.level.getGameTime(), 32) <= 4) {
            selected[0] = HageQa.onServer(mc, p -> {
               DrillProp prop = QuestTargets.practiceTarget(p, CloverCastService.aim(p, p.level()));
               return prop != null && prop.kind() == DrillProp.Kind.SWING && prop.spot() == 0;
            });
            if (selected[0]) {
               HageQa.castPage(mc, "heath_heavenly_ice_fang");
            }
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "heath_heavenly_ice_fang".equals(cast.moveId())) {
            impact[0] = cast.startTick() + CloverHeathKit.page("heath_heavenly_ice_fang").beat("impact");
         }
      }).confirmedBy(() -> selected[0]).impactAt(() -> impact[0]));
      cases.add(YardCastCase.page("heath", "heath_cage_of_infinite_hail", 8.0, 74, 0).after(50));
      cases.add(YardCastCase.page("heath", "heath_ice_block", 8.0, 86, 0).after(70));
      cases.add(YardCastCase.page("heath", "heath_ground_freeze", 6.0, 68, 35).withoutCredit());
      cases.add(YardCastCase.page("heath", "heath_ice_wall", 6.0, 70, 28).withoutCredit());
      cases.add(YardCastCase.page("heath", "heath_ice_funeral", 6.0, 98, 35).withoutCredit());
   }
}
