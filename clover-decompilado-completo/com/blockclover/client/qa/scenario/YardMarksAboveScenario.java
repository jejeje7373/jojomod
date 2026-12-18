package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.site.YardTargetGuide;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

public final class YardMarksAboveScenario implements ClientQaScenario {
   private static final String M4 = "prelude/m4";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private ServerLevel homeLevel;
   private GameType mode;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private String story;
   private Vec3 centre = Vec3.ZERO;
   private ItemStack[] hands;
   private int dummyId = -1;
   private Vec3 dummyAt = Vec3.ZERO;

   @Override
   public String description() {
      return "Yard dummy and target marks sit above each prop's bounding-box top, front and side views";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("alive", GAME, 0.0F, 20.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            return mc.player != null;
         }
      });
      s.waitFor("no_unlock_moment", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action("save_and_start_first_yard_lesson", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.homeLevel = p.level();
         this.home = p.position();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.mode = p.gameMode();
         this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         p.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(p);
         QuestQa.start(p, "prelude/m4");
         return null;
      }));
      s.command("yard_in_daylight", GAME, 0.0F, "execute in blockclover:hage run time set noon");
      s.command("clear_skies_at_yard", GAME, 0.0F, "execute in blockclover:hage run weather clear");
      s.action("track_lesson", GAME, 0.2F, (mc, log) -> QuestClientModel.track("prelude/m4"));
      this.bank(s, "dummies", DrillProp.Kind.DUMMY, 4);
      this.meleeTarget(s);
      this.bank(s, "cast_targets", DrillProp.Kind.TARGET, 5);
      this.bank(s, "moving_target", DrillProp.Kind.SWING, 3);
      s.action("restore_player", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.load(p, this.story);
         if (this.hands != null) {
            p.setItemInHand(InteractionHand.MAIN_HAND, this.hands[0]);
            p.setItemInHand(InteractionHand.OFF_HAND, this.hands[1]);
         }

         p.setGameMode(this.mode);
         return p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      }));
      s.done(GAME, 0.2F);
   }

   private void bank(ClientAudit.Script s, String drill, DrillProp.Kind kind, int count) {
      s.action(drill + "_stage", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         stage(p, drill);
         return null;
      }));
      String near = kind == DrillProp.Kind.DUMMY ? "dummy_1" : (kind == DrillProp.Kind.TARGET ? "cast_stand" : "swing_stand");
      s.action(drill + "_go_to_bank", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 at = SiteGround.anchor("yard", near).add(0.0, 0.0, kind == DrillProp.Kind.DUMMY ? -1.8 : 0.0);
         return p.teleportTo(HageQa.hage(p), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
      }));
      s.waitFor(drill + "_props_loaded", GAME, 0.2F, 15.0F, mc -> {
         int n = 0;
         Vec3 sum = Vec3.ZERO;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof DrillProp prop && prop.kind() == kind) {
               n++;
               sum = sum.add(prop.position());
            }
         }

         if (n < count) {
            return false;
         } else {
            this.centre = sum.scale(1.0 / n);
            return true;
         }
      });
      this.view(s, drill, kind, "front", new Vec3(-7.0, 0.0, 0.0), -90.0F);
      this.view(
         s,
         drill,
         kind,
         "side",
         kind == DrillProp.Kind.SWING ? new Vec3(-5.0, 0.0, -6.0) : new Vec3(0.0, 0.0, -7.0),
         kind == DrillProp.Kind.SWING ? -40.0F : 0.0F
      );
   }

   private void view(ClientAudit.Script s, String drill, DrillProp.Kind kind, String side, Vec3 offset, float heading) {
      String label = drill + "_" + side;
      s.action(label + "_stand_on_ground", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 at = this.centre.add(offset);
         ServerLevel level = HageQa.hage(p);
         int ground = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(at.x), (int)Math.floor(at.z));
         log.log(label + " station " + at.x + "," + ground + "," + at.z);
         p.teleportTo(level, at.x, ground, at.z, Set.of(), heading, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      int[] steady = new int[]{0};
      double lift = kind == DrillProp.Kind.SWING ? -1.0 : (kind == DrillProp.Kind.DUMMY ? 1.4 : 0.6);
      s.waitFor(label + "_compose", GAME, 0.3F, 12.0F, mc -> ShoulderAimScenario.aimAt(mc, this.centre.add(0.0, lift, 0.0), steady));
      s.waitFor(label + "_marks_shown", GAME, 0.1F, 8.0F, mc -> YardTargetGuide.state(kind.id, 0) == YardTargetGuide.State.REMAINING);
      s.waitFor(label + "_measure", GAME, 0.2F, 8.0F, mc -> {
         measure(s, mc, label, kind);
         Screenshot.grab(s.output().toFile(), label + ".png", mc.gameRenderer.mainRenderTarget(), 1, ignored -> {});
         return true;
      });
   }

   private void meleeTarget(ClientAudit.Script s) {
      s.action("melee_free_hands", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (this.hands == null) {
            this.hands = new ItemStack[]{p.getMainHandItem().copy(), p.getOffhandItem().copy()};
         }

         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
         return null;
      }));
      s.waitFor("melee_pick_dummy", GAME, 0.1F, 8.0F, mc -> {
         DrillProp best = null;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof DrillProp prop && prop.kind() == DrillProp.Kind.DUMMY && (best == null || prop.getZ() < best.getZ())) {
               best = prop;
            }
         }

         if (best == null) {
            return false;
         } else {
            this.dummyId = best.getId();
            this.dummyAt = best.position();
            return true;
         }
      });
      this.meleeView(s, "front_near", new Vec3(-1.6, 0.0, 0.0), -90.0F);
      this.meleeView(s, "front_far", new Vec3(-3.0, 0.0, 0.0), -90.0F);
      this.meleeView(s, "side", new Vec3(0.0, 0.0, -2.6), 0.0F);
   }

   private void meleeView(ClientAudit.Script s, String view, Vec3 offset, float heading) {
      String label = "dummies_melee_" + view;
      s.action(label + "_stand", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 at = this.dummyAt.add(offset);
         ServerLevel level = HageQa.hage(p);
         int ground = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(at.x), (int)Math.floor(at.z));
         p.teleportTo(level, at.x, ground, at.z, Set.of(), heading, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(label + "_aim", GAME, 0.3F, 12.0F, mc -> ShoulderAimScenario.aimAt(mc, this.dummyAt.add(0.0, 1.2, 0.0), steady));
      s.waitFor(label + "_targeted", GAME, 0.1F, 8.0F, mc -> {
         Entity aimed = CloverShoulderAim.meleeIndicatorTarget(mc.player);
         return aimed != null && aimed.getId() == this.dummyId && EnemyBars.shownAimRect() != null && YardTargetGuide.drawnRects().containsKey(this.dummyId);
      });
      s.waitFor(
         label + "_measure",
         GAME,
         0.2F,
         8.0F,
         mc -> {
            Entity aimed = CloverShoulderAim.meleeIndicatorTarget(mc.player);
            int[] chev = EnemyBars.shownAimRect();
            int[] pin = YardTargetGuide.drawnRects().get(this.dummyId);
            boolean targeted = aimed != null && aimed.getId() == this.dummyId && chev != null && pin != null;
            String detail = "targeted=" + targeted;
            boolean clear = false;
            if (targeted) {
               double k = (double)mc.gameRenderer.mainRenderTarget().width / mc.getWindow().getWidth();
               double px = pin[0] * k;
               double py = pin[1] * k;
               double pw = pin[2] * k;
               double ph = pin[3] * k;
               boolean overlapX = px < chev[0] + chev[2] && chev[0] < px + pw;
               double gapY = chev[1] - (py + ph);
               clear = !overlapX || !(gapY < 0.0) || !(py < chev[1] + chev[3]);
               detail = detail
                  + String.format(
                     " cameraDist=%.2f pointer=(%.0f,%.0f %.0fx%.0f) chevron=(%d,%d %dx%d) overlapX=%s gapPx=%.0f",
                     mc.gameRenderer.mainCamera().position().distanceTo(this.dummyAt.add(0.0, 1.2, 0.0)),
                     px,
                     py,
                     pw,
                     ph,
                     chev[0],
                     chev[1],
                     chev[2],
                     chev[3],
                     overlapX,
                     gapY
                  );
            }

            HageQa.result(s, label + "_pointer_clear_of_chevron", targeted && clear, detail);
            Screenshot.grab(s.output().toFile(), label + ".png", mc.gameRenderer.mainRenderTarget(), 1, ignored -> {});
            return true;
         }
      );
   }

   private static void measure(ClientAudit.Script s, Minecraft mc, String label, DrillProp.Kind kind) {
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      double t = (float)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vector4f clip = new Vector4f();
      int measured = 0;
      int above = 0;
      StringBuilder detail = new StringBuilder("camera=").append(mc.options.getCameraType());

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == kind) {
            Vec3 tip = prop.markAnchor(t);
            if (QuestHud.worldToClip(tip.x, tip.y, tip.z, clip) && !(clip.w <= 0.05F) && !(Math.abs(clip.x) > clip.w) && !(Math.abs(clip.y) > clip.w)) {
               double tipX = (1.0F + clip.x / clip.w) * 0.5 * target.width;
               double tipY = (1.0F - clip.y / clip.w) * 0.5 * target.height;
               AABB box = prop.boxAt(t);
               double topY = Double.MAX_VALUE;

               for (int c = 0; c < 8; c++) {
                  double x = (c & 1) == 0 ? box.minX : box.maxX;
                  double y = (c & 2) == 0 ? box.minY : box.maxY;
                  double z = (c & 4) == 0 ? box.minZ : box.maxZ;
                  if (QuestHud.worldToClip(x, y, z, clip) && !(clip.w <= 0.05F)) {
                     topY = Math.min(topY, (1.0F - clip.y / clip.w) * 0.5 * target.height);
                  }
               }

               measured++;
               if (tip.y - box.maxY > 0.299999 && tipY < topY) {
                  above++;
               }

               detail.append(
                  String.format(
                     " spot=%d tipPx=(%.0f,%.0f) boxTopPx=%.0f clearPx=%.1f tipY=%.3f boxMaxY=%.3f",
                     prop.spot(),
                     tipX,
                     tipY,
                     topY,
                     topY - tipY,
                     tip.y,
                     box.maxY
                  )
               );
            }
         }
      }

      HageQa.result(s, label + "_marks_above_box", measured > 0 && above == measured, above + "/" + measured + " on-screen marks above their box " + detail);
      HageQa.result(s, label + "_third_person", !mc.options.getCameraType().isFirstPerson(), mc.options.getCameraType().toString());
   }

   private static void stage(ServerPlayer p, String drill) {
      for (int i = 0; i < 12; i++) {
         QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m4");
         if (step != null && drill.equals(step.drill)) {
            return;
         }

         QuestQa.step(p, "prelude/m4");
      }

      throw new IllegalStateException("Missing first-lesson drill " + drill);
   }
}
