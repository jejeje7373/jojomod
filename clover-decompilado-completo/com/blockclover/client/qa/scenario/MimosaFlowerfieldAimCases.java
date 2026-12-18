package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

final class MimosaFlowerfieldAimCases {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String FIELD = "mimosa_flowerbud_shot";
   private long start;
   private Vec3 aimAt;
   private Vec3 crosshair;

   void build(ClientAudit.Script s) {
      this.aimed(s, "near", 4.5, 0.0);
      this.aimed(s, "feet", 0.55, 0.0);
      this.aimed(s, "past_reach", 30.0, 12.0);
   }

   private boolean aim(Minecraft mc, String name, int[] streak) {
      if (name.equals("near")) {
         return ShoulderAimScenario.aimAt(mc, this.aimAt, streak);
      } else if (name.equals("past_reach")) {
         ShoulderAimScenario.aimAt(mc, this.aimAt, new int[1]);
         return ++streak[0] >= 20;
      } else {
         mc.player.setYRot(-90.0F);
         mc.player.yRotO = -90.0F;
         mc.player.setYHeadRot(-90.0F);
         mc.player.setXRot(90.0F);
         mc.player.xRotO = 90.0F;
         return ++streak[0] >= 10;
      }
   }

   private void aimed(ClientAudit.Script s, String name, double ahead, double up) {
      s.waitFor(
         name + "_ready",
         GAME,
         0.0F,
         14.0F,
         mc -> (this.start == 0L || mc.level.getGameTime() - this.start >= 78L)
            && CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flowerbud_shot", 0.0F) == 0.0F
      );
      s.action(name + "_stand", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Vec3 sill = SiteGround.anchor("yard", "cast_stand");
         p.teleportTo(p.level(), sill.x, sill.y, sill.z, Set.of(), -90.0F, 0.0F, true);
         CloverMana.fill(p);
         this.aimAt = new Vec3(sill.x + ahead, sill.y + up, sill.z);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(name + "_crosshair", GAME, 0.25F, 18.0F, mc -> this.aim(mc, name, steady));
      s.action(name + "_key", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, 0));
      s.waitFor(name + "_accepted", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flowerbud_shot".equals(cast.moveId()) && cast.startTick() > this.start) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      int[] hold = new int[]{0};
      s.waitFor(name + "_launch", GAME, 0.0F, 3.0F, mc -> {
         this.aim(mc, name, hold);
         return mc.level.getGameTime() - this.start >= CloverMimosaKit.page("mimosa_flowerbud_shot").castAt();
      });
      s.action(name + "_launch_crosshair", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.crosshair = CloverCastService.aim(p, p.level());
         return null;
      }));
      s.waitFor(name + "_late_in_field", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() - this.start >= 66L);
      s.action(
         name + "_field_stays_on_aimed_ground",
         GAME,
         0.0F,
         (mc, a) -> {
            ClientMimosaEffects.Events events = ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flowerbud_shot");
            CloverMimosaEventPayload open = events.last("field_open");
            List<CloverMimosaEventPayload> steers = events.all("field_steer");
            if (open != null && !steers.isEmpty()) {
               Vec3 origin = open.pos();
               Vec3 dir = MimosaFlowerfieldMotion.direction(open.value());
               ArrayList<MimosaFlowerfieldMotion.Steer> steerList = new ArrayList<>();

               for (CloverMimosaEventPayload ev : steers) {
                  MimosaFlowerfieldMotion.insertSteer(steerList, (int)Math.max(0L, ev.tick() - open.tick()), ev.pos());
               }

               double aimed = Math.hypot(this.crosshair.x - origin.x, this.crosshair.z - origin.z);
               double maxRange = CloverMimosaKit.page("mimosa_flowerbud_shot").range();
               double expected = Math.min(aimed, maxRange);
               boolean far = name.equals("past_reach");
               HageQa.onServer(
                  mc,
                  p -> {
                     Vec3 live = CloverMimosaCombat.fieldPoint(p);
                     int age = (int)Math.max(0L, p.level().getGameTime() - open.tick());
                     Vec3 path = MimosaFlowerfieldMotion.fieldPath(
                           origin, dir, steerList, age, (x, z, fromY) -> MimosaFlowerfieldMotion.groundHeight(p.level(), x, z, fromY)
                        )
                        .point();
                     double steerDist = Math.hypot(steerList.getFirst().point().x - origin.x, steerList.getFirst().point().z - origin.z);
                     boolean wanted = name.equals("feet")
                        ? steerDist <= 2.2
                        : (far ? Math.abs(steerDist - maxRange) < 0.05 : steerDist > 2.2 && steerDist < maxRange);
                     boolean onPath = live != null && Math.abs(live.x - path.x) < 1.0E-6 && Math.abs(live.z - path.z) < 1.0E-6;
                     HageQa.result(
                        a,
                        name + "_reach_follows_crosshair_and_field_stays",
                        wanted && onPath && (far || Math.abs(steerDist - expected) < 0.15),
                        "crosshair="
                           + this.crosshair
                           + " origin="
                           + origin
                           + " aimed="
                           + aimed
                           + " steerDist="
                           + steerDist
                           + " age="
                           + age
                           + " live="
                           + live
                           + " path="
                           + path
                           + " end="
                           + events.ended()
                     );
                     return null;
                  }
               );
            } else {
               a.fail(name + ": open=" + open + " steers=" + steers.size());
            }
         }
      );
   }
}
