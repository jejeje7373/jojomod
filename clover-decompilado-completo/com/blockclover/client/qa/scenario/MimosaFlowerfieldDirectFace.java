package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.quest.site.SiteGround;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class MimosaFlowerfieldDirectFace {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String FIELD = "mimosa_flowerbud_shot";
   private int target;
   private int foreground;
   private long start;
   private Vec3 crosshair;

   void build(ClientAudit.Script s) {
      s.action(
         "stand_directly_west_of_high_right_face",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               DrillProp prop = board(p, 4);
               this.target = prop.getId();
               this.foreground = board(p, 1).getId();
               Vec3 face = prop.hittableFace(p.level().getGameTime());
               p.teleportTo(p.level(), face.x - 5.5, SiteGround.anchor("yard", "cast_stand").y, face.z, Set.of(), -90.0F, 0.0F, true);
               a.log(
                  "direct player="
                     + p.position()
                     + " high-right #"
                     + this.target
                     + " paint="
                     + face
                     + " prop="
                     + prop.position()
                     + " facing="
                     + prop.getDirection()
               );
               return null;
            }
         )
      );
      int[] steady = new int[]{0};
      s.waitFor(
         "aim_at_high_right_face",
         GAME,
         0.25F,
         18.0F,
         mc -> mc.level.getEntity(this.target) instanceof DrillProp prop
            && CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flowerbud_shot", 0.0F) == 0.0F
            && ShoulderAimScenario.aimAt(mc, prop.hittableFace(mc.level.getGameTime()), steady)
      );
      s.action(
         "direct_press_first_spell_key",
         GAME,
         0.0F,
         (mc, a) -> {
            a.log("direct local shoulder aim=" + CloverShoulderAim.target(mc.player, 1.0F));
            HageQa.onServer(
               mc,
               p -> {
                  Vec3 face = board(p, 4).hittableFace(p.level().getGameTime());
                  this.crosshair = CloverCastService.aim(p, p.level());
                  DrillProp visible = QuestTargets.practiceTarget(p, this.crosshair);
                  a.log(
                     "direct pre-key feet="
                        + p.position()
                        + " eye="
                        + p.getEyePosition()
                        + " shoulder="
                        + Arrays.toString((Object[])CloverAimServer.ray(p))
                        + " castAim="
                        + this.crosshair
                        + " eyeToPaint="
                        + SpellClip.clip(p.level(), p.getEyePosition(), face, p).getLocation()
                  );
                  HageQa.result(
                     a,
                     "visible_shoulder_ray_picks_foreground_board",
                     visible != null && visible.getId() == this.foreground && this.foreground != this.target,
                     "crosshair="
                        + this.crosshair
                        + " selected="
                        + (visible == null ? null : visible.getId())
                        + " foreground="
                        + this.foreground
                        + " rear="
                        + this.target
                  );
                  return null;
               }
            );
            HageQa.castPage(mc, 0);
         }
      );
      s.waitFor("confirmed_normal_field", GAME, 0.0F, 7.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flowerbud_shot".equals(cast.moveId())) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor("field_ended", GAME, 0.0F, 15.0F, mc -> mc.level.getGameTime() - this.start >= 78L);
      s.action(
         "verify_foreground_contact_and_obstructed_rear",
         GAME,
         0.0F,
         (mc, a) -> {
            ClientMimosaEffects.Events events = ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flowerbud_shot");
            CloverMimosaEventPayload opening = events.last("field_open");
            List<CloverMimosaEventPayload> contacts = events.all("field_hit");
            a.log("direct opening=" + opening + " contacts=" + contacts + " ended=" + events.ended());
            HageQa.onServer(
               mc,
               p -> {
                  DrillProp prop = board(p, 4);
                  DrillProp near = board(p, 1);
                  a.log(
                     "high-right initial ID="
                        + this.target
                        + " current ID="
                        + prop.getId()
                        + " pickable="
                        + prop.isPickable()
                        + " visibleToPlayer="
                        + prop.broadcastToPlayer(p)
                        + " bounds="
                        + prop.getBoundingBox()
                  );
                  if (opening == null) {
                     a.fail("Field release did not arrive");
                     return null;
                  } else {
                     Optional<CloverMimosaEventPayload> hit = contacts.stream().filter(e -> e.targetId() == this.foreground).findFirst();
                     HageQa.result(
                        a,
                        "contact_is_on_the_same_visible_painted_face",
                        hit.isPresent()
                           && near.getBoundingBox().inflate(0.001).contains(this.crosshair)
                           && near.getBoundingBox().inflate(0.001).contains(hit.get().pos())
                           && Math.abs(hit.get().pos().x - this.crosshair.x) < 0.001,
                        "player crosshair=" + this.crosshair + " real hit=" + hit + " foreground bounds=" + near.getBoundingBox()
                     );
                     ArrayList<MimosaFlowerfieldMotion.Steer> steers = new ArrayList<>();

                     for (CloverMimosaEventPayload ev : events.all("field_steer")) {
                        MimosaFlowerfieldMotion.insertSteer(steers, (int)Math.max(0L, ev.tick() - opening.tick()), ev.pos());
                     }

                     MimosaFlowerfieldDirectFace.PathTrace trace = replay(p, prop, opening, steers, a);
                     double maxSteerDist = steers.isEmpty() ? 0.0 : opening.pos().subtract(steers.getFirst().point()).horizontalDistance();
                     HageQa.result(
                        a,
                        "aimed_stop_or_post_keeps_field_off_hidden_rear_face",
                        !trace.rearTouched()
                           && maxSteerDist <= opening.pos().subtract(this.crosshair).horizontalDistance() + 0.15
                           && contacts.stream().noneMatch(e -> e.targetId() == this.target),
                        "release=" + opening.tick() + " steers=" + steers.size() + " end=" + events.ended() + " path=" + trace + " rear=" + this.target
                     );
                     return null;
                  }
               }
            );
         }
      );
   }

   private static DrillProp board(ServerPlayer p, int spot) {
      return Drills.props(p, DrillProp.Kind.TARGET).stream().filter(prop -> prop.spot() == spot).findFirst().orElseThrow();
   }

   private static MimosaFlowerfieldDirectFace.PathTrace replay(
      ServerPlayer p, DrillProp prop, CloverMimosaEventPayload open, List<MimosaFlowerfieldMotion.Steer> steers, ClientAudit.Script log
   ) {
      CloverMimosaKit.Page rules = CloverMimosaKit.page("mimosa_flowerbud_shot");
      Vec3 origin = open.pos();
      Vec3 dir = MimosaFlowerfieldMotion.direction(open.value());
      Vec3 bottom = prop.hittableFace(open.tick()).add(0.0, -0.5, 0.0);
      String previous = "";
      boolean rearTouched = false;
      List<Vec3> steps = MimosaFlowerfieldMotion.fieldPathSteps(
         origin, dir, steers, rules.duration() - 1, (x, z, fromY) -> MimosaFlowerfieldMotion.groundHeight(p.level(), x, z, fromY)
      );

      for (int age = 0; age < steps.size(); age++) {
         Vec3 floor = steps.get(age);
         AABB region = new AABB(floor, floor).inflate(rules.radius() + 1.0E-6, rules.heightTolerance() + 1.0E-6, rules.radius() + 1.0E-6);
         boolean candidate = p.level().getEntitiesOfClass(DrillProp.class, region).contains(prop);
         Vec3 touched = CloverMimosaCombat.fieldBoardContact(p, prop, floor);
         rearTouched |= candidate && touched != null;
         boolean foot = MimosaFlowerfieldMotion.inside(floor, bottom);
         boolean within = floor.subtract(bottom).horizontalDistanceSqr() <= rules.radius() * rules.radius();
         String state = "candidate=" + candidate + " horizontal=" + within + " bottomInside=" + foot + " paint=" + (touched != null);
         if (!state.equals(previous)) {
            BlockHitResult sight = SpellClip.clip(p.level(), floor.add(0.0, 0.18, 0.0), bottom, p);
            log.log(
               "direct replay age="
                  + age
                  + " floor="
                  + floor
                  + " dyToBottom="
                  + (bottom.y - floor.y)
                  + " "
                  + state
                  + " paintedPoint="
                  + touched
                  + " sight="
                  + sight.getType()
                  + "@"
                  + sight.getLocation()
                  + " block="
                  + p.level().getBlockState(sight.getBlockPos())
            );
            previous = state;
         }
      }

      return new MimosaFlowerfieldDirectFace.PathTrace(rearTouched);
   }

   private record PathTrace(boolean rearTouched) {
   }
}
