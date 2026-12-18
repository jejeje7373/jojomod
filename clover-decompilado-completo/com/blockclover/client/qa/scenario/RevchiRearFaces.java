package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.HitShapes;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class RevchiRearFaces {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String MOVE = "revchi_iron_chain_binding";
   private final Consumer<Post> watcher = this::serverTick;
   private RevchiRearFaces.Shot shot;
   private ServerPlayer caster;
   private long previousStart = -1L;

   void build(ClientAudit.Script s) {
      s.waitFor("open_received_chain_book", ClientAudit.AnyScreen.class, 0.8F, 25.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && QuestClientModel.view().montage() == null;
      });
      s.action(
         "enter_yard_with_tower_book",
         GAME,
         0.0F,
         (mc, log) -> {
            HageQa.teleport(mc, 125.5, 73.0, 50.5, -90.0F, 0.0F, GameType.SURVIVAL);
            HageQa.onServer(
               mc,
               p -> {
                  this.caster = p;
                  CloverGrimoires.Book book = CloverPlayerGrimoire.owned(p);
                  HageQa.result(
                     log,
                     "actual_revchi_first_lesson",
                     book != null && book.id().equals("revchi") && "cast_targets".equals(QuestService.currentStep(p, "prelude/m4").drill) && hits(p).isEmpty(),
                     "bound book " + book + ", personal marks " + hits(p)
                  );
                  NeoForge.EVENT_BUS.addListener(Post.class, this.watcher);
                  return null;
               }
            );
         }
      );
      HageQa.drawBook(s, "entered_battle", "revchi");
      this.bind(s, "original_stand_upper_left", 2, new Vec3(125.5, 73.0, 50.5), -1);
      this.bind(s, "close_upper_left", 2, new Vec3(135.0, 73.0, 48.5), 2);
      this.bind(s, "upper_right_behind_near_post", 4, new Vec3(135.0, 73.0, 52.5), 1);
      this.bind(s, "guide_clear_upper_right", 4, null, 4);
      s.action("stop_contact_recording", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         NeoForge.EVENT_BUS.unregister(this.watcher);
         return null;
      }));
   }

   private void bind(ClientAudit.Script s, String label, int spot, Vec3 approach, int expectedCredit) {
      int[] steady = new int[]{0};
      Vec3[] stand = new Vec3[]{approach};
      s.action(label + "_stand", GAME, 0.0F, (mc, log) -> {
         if (approach == null) {
            stand[0] = HageQa.onServer(mc, p -> Drills.guide(p, "cast_targets"));
         }

         HageQa.teleport(mc, stand[0].x, stand[0].y, stand[0].z, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      s.waitFor(
         label + "_ready",
         GAME,
         0.2F,
         45.0F,
         mc -> {
            DrillProp clientFace = (DrillProp)mc.level
               .getEntitiesOfClass(
                  DrillProp.class, mc.player.getBoundingBox().inflate(24.0), prop -> prop.kind() == DrillProp.Kind.TARGET && prop.spot() == spot
               )
               .stream()
               .findFirst()
               .orElse(null);
            return clientFace != null
               && mc.player.position().distanceTo(stand[0]) < 0.2
               && CloverRevchiKit.cooldownLeft(mc.player, "revchi_iron_chain_binding", 0.0F) <= 0.0F
               && BattleMode.bookDrawn(mc.player)
               && ShoulderAimScenario.aimAt(mc, clientFace.hittableFace(mc.level.getGameTime()), steady);
         }
      );
      s.action(
         label + "_slot_one_press",
         GAME,
         0.0F,
         (mc, log) -> {
            Vec3 reticle = CloverShoulderAim.castTarget(mc.player, 1.0F, 16.0);
            HageQa.onServer(
               mc,
               p -> {
                  this.shot = new RevchiRearFaces.Shot(spot, p);
                  DrillProp prop = face(p, spot);
                  log.log(
                     label
                        + " slot=1 key="
                        + BattleMode.slotKey(0).getKey().getName()
                        + " caster="
                        + p.position()
                        + " eye="
                        + p.getEyePosition()
                        + " yaw/pitch="
                        + p.getYRot()
                        + "/"
                        + p.getXRot()
                        + " client reticle="
                        + reticle
                        + " server aim="
                        + CloverCastService.aim(p, p.level())
                        + " spot="
                        + spot
                        + " id="
                        + prop.getId()
                        + " paint="
                        + prop.hittableFace(p.level().getGameTime())
                        + " bounds="
                        + prop.getBoundingBox()
                        + " before="
                        + this.shot.before
                  );
                  return null;
               }
            );
            HageQa.castPage(mc, 0);
         }
      );
      s.waitFor(label + "_accepted", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload run = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (run != null && "revchi_iron_chain_binding".equals(run.moveId()) && run.startTick() > this.previousStart) {
            this.previousStart = run.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(label + "_past_impact", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() >= this.previousStart + 31L);
      s.action(
         label + "_result",
         GAME,
         0.0F,
         (mc, log) -> {
            CastStartPayload committed = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            Vec3 locked = committed == null ? null : committed.aim();
            HageQa.onServer(
               mc,
               p -> {
                  RevchiRearFaces.Shot done = this.shot;
                  this.shot = null;

                  for (String sample : done.samples) {
                     log.log(label + " " + sample);
                  }

                  log.log(label + " synced locked aim=" + locked + " commit sample=" + done.commitAim);
                  Map<Integer, Long> expected = expectedCredit < 0
                     ? Map.of()
                     : Map.of(expectedCredit, done.start + CloverRevchiKit.page("revchi_iron_chain_binding").impact());
                  HageQa.result(
                     log,
                     label + "_physical_contact",
                     done.sampledImpact && done.start == this.previousStart && expected.equals(done.creditTicks),
                     "aimed spot=" + spot + " start=" + done.start + " credit ticks=" + done.creditTicks + " before=" + done.before + " after=" + hits(p)
                  );
                  return null;
               }
            );
         }
      );
      s.capture(label + "_at_board", GAME, 0.0F);
   }

   private void serverTick(Post event) {
      if (this.shot != null && this.caster != null && this.caster.level().getServer() == event.getServer()) {
         CloverCastService.Running cast = CloverCastService.casting(this.caster);
         if (cast != null && "revchi_iron_chain_binding".equals(cast.moveId()) && cast.startTick() >= this.shot.keyTick) {
            long now = this.caster.level().getGameTime();
            if (this.shot.lastTick != now) {
               this.shot.lastTick = now;
               this.shot.start = cast.startTick();
               long age = now - this.shot.start;
               CloverRevchiKit.MoveSpec spec = CloverRevchiKit.page("revchi_iron_chain_binding");
               if (age == spec.commit()) {
                  this.shot.commitAim = CloverCastService.aim(this.caster, this.caster.level());
               }

               hits(this.caster).forEach((spot, count) -> {
                  if (count > this.shot.before.getOrDefault(spot, 0)) {
                     this.shot.creditTicks.putIfAbsent(spot, now);
                  }
               });
               if (age == spec.impact() && this.shot.commitAim != null) {
                  this.shot.sampledImpact = true;
                  DrillProp prop = face(this.caster, this.shot.spot);
                  Vec3 raw = this.shot.commitAim;
                  double horizontal = raw.subtract(this.caster.position()).horizontalDistance();
                  double scale = Math.min(1.0, spec.reach(true) / Math.max(1.0E-5, horizontal));
                  Vec3 aim = new Vec3(
                     this.caster.getX() + (raw.x - this.caster.getX()) * scale, raw.y, this.caster.getZ() + (raw.z - this.caster.getZ()) * scale
                  );
                  Vec3 origin = aim.add(0.0, 1.0, 0.0);
                  AABB bounds = prop.getBoundingBox().inflate(0.1);
                  BlockHitResult center = SpellClip.clip(this.caster.level(), origin, bounds.getCenter(), this.caster);
                  BlockHitResult paint = SpellClip.clip(this.caster.level(), origin, prop.hittableFace(now), this.caster);
                  boolean volume = HitShapes.column(
                     aim.add(0.0, -spec.height(), 0.0), spec.radius(), 0.0, 0.0, spec.height() * 2.0, spec.height() * 2.0, prop.getBoundingBox()
                  );
                  List<String> lockedFaces = Drills.props(this.caster, DrillProp.Kind.TARGET)
                     .stream()
                     .filter(f -> f.getBoundingBox().inflate(1.0E-5).contains(raw))
                     .map(f -> f.spot() + "/id" + f.getId())
                     .toList();
                  this.shot
                     .samples
                     .add(
                        "impact tick="
                           + now
                           + " age="
                           + age
                           + " raw="
                           + raw
                           + " ray hit spots/ids="
                           + lockedFaces
                           + " chain aim="
                           + aim
                           + " inside contact volume="
                           + volume
                           + " sight origin="
                           + origin
                           + " old center ray="
                           + center.getType()
                           + "@"
                           + center.getLocation()
                           + " "
                           + this.caster.level().getBlockState(center.getBlockPos())
                           + " oldAllowed="
                           + (center.getType() == Type.MISS || bounds.contains(center.getLocation()))
                           + " paintRay="
                           + paint.getType()
                           + "@"
                           + paint.getLocation()
                           + " currentAllowed="
                           + prop.visibleFrom(this.caster, origin)
                           + " targetId="
                           + prop.getId()
                           + " strikeAge="
                           + prop.sinceHit()
                           + " personal marks="
                           + hits(this.caster)
                     );
               }
            }
         }
      }
   }

   private static Map<Integer, Integer> hits(ServerPlayer p) {
      return Map.copyOf(QuestService.state(p).drillHits.getOrDefault("cast_targets", Map.of()));
   }

   private static DrillProp face(ServerPlayer p, int spot) {
      return Drills.props(p, DrillProp.Kind.TARGET).stream().filter(prop -> prop.spot() == spot).findFirst().orElseThrow();
   }

   private static final class Shot {
      final int spot;
      final long keyTick;
      final Map<Integer, Integer> before;
      final List<String> samples = new ArrayList<>();
      final Map<Integer, Long> creditTicks = new HashMap<>();
      long start = -1L;
      long lastTick = -1L;
      boolean sampledImpact;
      Vec3 commitAim;

      Shot(int spot, ServerPlayer player) {
         this.spot = spot;
         this.keyTick = player.level().getGameTime();
         this.before = RevchiRearFaces.hits(player);
      }
   }
}
