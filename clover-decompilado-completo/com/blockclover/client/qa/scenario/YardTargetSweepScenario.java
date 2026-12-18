package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.site.YardTargetGuide;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import java.nio.file.Files;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class YardTargetSweepScenario implements ClientQaScenario {
   private static final String M4 = "prelude/m4";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final boolean baseline;
   private final Consumer<Post> sweep = this::sample;
   private final BitSet phases = new BitSet(64);
   private final BitSet overlaps = new BitSet(64);
   private final StringBuilder metrics = new StringBuilder("phase,pair,gap_x,gap_y,gap_z\n");
   private List<DrillProp> plates = List.of();
   private volatile boolean sampled;
   private ServerLevel homeLevel;
   private GameType mode;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private String story;
   private ItemStack hand;
   private CloverPlayerGrimoire books;
   private boolean battle;
   private Vec3 station;

   public YardTargetSweepScenario(boolean baseline) {
      this.baseline = baseline;
   }

   @Override
   public String description() {
      return "Native full pendulum period, oblique and straight-on yard views, and first-lesson mouse strikes";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("newcomer_at_the_first_yard_lesson", GAME, 0.1F, (mc, log) -> {
         this.battle = BattleMode.on();
         HageQa.onServer(mc, p -> {
            this.homeLevel = p.level();
            this.home = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            this.books = CloverPlayerGrimoire.of(p);
            this.hand = p.getMainHandItem().copy();
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            QuestQa.reset(p);
            QuestQa.start(p, "prelude/m4");
            stage(p, "dummies");
            this.stand(p, SiteGround.anchor("yard", "dummy_1").add(0.0, 0.0, -1.8), 0.0F);
            return null;
         });
      });
      s.command("yard_in_daylight", GAME, 0.0F, "execute in blockclover:hage run time set noon");
      s.command("clear_skies_at_yard", GAME, 0.0F, "execute in blockclover:hage run weather clear");
      s.action("track_actual_dummy_lesson", GAME, 0.2F, (mc, log) -> {
         QuestClientModel.track("prelude/m4");
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      if (!this.baseline) {
         guides(s, "dummy_bank_for_first_lesson", 0, -1, -1);
      }

      this.strike(s, "first_punch", DrillProp.Kind.DUMMY, 0, "dummies", true);
      if (!this.baseline) {
         guides(s, "one_punch_of_six_leaves_dummy_eligible", 0, -1, -1);
      }

      if (!this.baseline) {
         for (int n = 2; n <= 6; n++) {
            this.strike(s, "punch_" + n, DrillProp.Kind.DUMMY, 0, "dummies", n == 6);
         }

         guides(s, "only_sixth_punch_completes_the_straw_face", 1, -1, -1);
      }

      String swingDrill = this.baseline ? "mana_rest" : "moving_target";
      s.action("start_first_hanging_target_lesson", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         stage(p, swingDrill);
         this.stand(p, SiteGround.anchor("yard", "swing_stand").add(4.0, 0.0, 0.0), -90.0F);
         return null;
      }));
      s.waitFor("three_real_hanging_plates", GAME, 0.3F, 15.0F, mc -> prop(mc, DrillProp.Kind.SWING, 2) != null);
      if (!this.baseline) {
         guides(s, "only_swinging_faces_serve_this_lesson", -1, -1, 0);
      }

      HageQa.firstPersonRefused(s);
      s.action(
         "measure_actual_props_each_server_tick",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               this.plates = Drills.props(p, DrillProp.Kind.SWING).stream().sorted(Comparator.comparingInt(DrillProp::spot)).toList();
               HageQa.result(
                  log, "three_installed_swing_props", this.plates.size() == 3, this.plates.stream().map(a -> a.spot() + "@" + a.position()).toList().toString()
               );
               if (this.plates.size() != 3) {
                  throw new IllegalStateException("Actual yard is missing a plate");
               } else {
                  for (DrillProp plate : this.plates) {
                     BlockPos hook = BlockPos.containing(plate.position());
                     HageQa.result(
                        log, "physical_hook_" + plate.spot(), p.level().getBlockState(hook).is(Blocks.IRON_CHAIN), hook + " " + p.level().getBlockState(hook)
                     );
                  }

                  if (!this.baseline) {
                     DrillProp outer = this.plates.getLast();
                     BlockPos boardHeight = BlockPos.containing(outer.position().add(0.0, -1.0, 0.0));
                     BlockState clear = p.level().getBlockState(boardHeight.south());
                     BlockState post = p.level().getBlockState(boardHeight.south(2));
                     HageQa.result(
                        log,
                        "old_outer_post_cleared_and_new_post_in_place",
                        clear.isAir() && post.is(Blocks.SPRUCE_LOG),
                        boardHeight + " gap=" + clear + ", post=" + post
                     );
                  }

                  NeoForge.EVENT_BUS.addListener(Post.class, this.sweep);
                  return null;
               }
            }
         )
      );
      this.frames(s, "front");
      s.action("view_from_oblique_standing_position", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.stand(p, SiteGround.anchor("yard", "swing_stand").add(5.0, 0.0, -5.0), -55.0F);
         return null;
      }));
      this.frames(s, "oblique");
      s.waitFor("all_64_native_server_phases", GAME, 0.0F, 15.0F, mc -> this.sampled);
      s.action("check_all_pairs_through_full_period", GAME, 0.0F, (mc, log) -> {
         NeoForge.EVENT_BUS.unregister(this.sweep);
         HageQa.result(log, "phase_count", this.phases.cardinality() == 64, this.phases.cardinality() + " server ticks");
         HageQa.result(log, "hanging_face_clearance", this.baseline == !this.overlaps.isEmpty(), "phases with intersecting contact volumes: " + this.overlaps);
         Files.writeString(log.output().resolve("swing-server-phases.csv"), this.metrics.toString());
      });
      s.action("approach_middle_swing_on_foot", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         DrillProp mid = this.plates.get(1);
         this.stand(p, new Vec3(mid.getX() - 2.0, SiteGround.anchor("yard", "swing_stand").y, mid.getZ()), -90.0F);
         return null;
      }));
      this.strike(s, "middle_swing", DrillProp.Kind.SWING, 1, swingDrill, true);
      if (!this.baseline) {
         guides(s, "struck_middle_face_is_complete", -1, -1, 2);
         s.action("step_back_to_see_all_three_faces", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
            this.stand(p, SiteGround.anchor("yard", "swing_stand").add(4.0, 0.0, -1.0), -85.0F);
            return null;
         }));
         int[] settled = new int[]{0};
         s.waitFor(
            "face_rack_with_middle_credited",
            GAME,
            0.2F,
            10.0F,
            mc -> {
               DrillProp middle = prop(mc, DrillProp.Kind.SWING, 1);
               return middle != null
                  && mc.player.position().distanceTo(this.station) < 1.0
                  && ShoulderAimScenario.aimAt(mc, middle.position().add(0.0, -1.0, 0.0), settled);
            }
         );
         s.capture("middle_face_complete_outer_faces_remaining", GAME, 0.15F);
      }

      s.action("restore_player", GAME, 0.1F, (mc, log) -> {
         if (BattleMode.on() != this.battle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            QuestQa.load(p, this.story);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
            p.setGameMode(this.mode);
            return p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.2F);
   }

   static void guides(ClientAudit.Script s, String label, int dummies, int fixed, int swinging) {
      s.waitFor(label, GAME, 0.0F, 8.0F, mc -> bank("training_dummy", 4, dummies) && bank("cast_target", 5, fixed) && bank("swing_target", 3, swinging));
      s.action(label + "_owner_snapshot", GAME, 0.0F, (mc, log) -> log.log(label + " " + QuestClientModel.view().yardFaces()));
   }

   private static boolean bank(String model, int count, int completeMask) {
      for (int spot = 0; spot < count; spot++) {
         YardTargetGuide.State expected = completeMask < 0
            ? YardTargetGuide.State.HIDDEN
            : ((completeMask & 1 << spot) == 0 ? YardTargetGuide.State.REMAINING : YardTargetGuide.State.COMPLETE);
         if (YardTargetGuide.state(model, spot) != expected) {
            return false;
         }
      }

      return true;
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

   private void stand(ServerPlayer p, Vec3 at, float heading) {
      this.station = at;
      p.teleportTo(HageQa.hage(p), at.x, at.y, at.z, Set.of(), heading, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private static DrillProp prop(Minecraft mc, DrillProp.Kind kind, int spot) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof DrillProp target && target.kind() == kind && target.spot() == spot) {
            return target;
         }
      }

      return null;
   }

   private void frames(ClientAudit.Script s, String view) {
      DrillProp.Kind kind = DrillProp.Kind.SWING;
      int[] stable = new int[]{0};
      s.waitFor(view + "_look_at_rack", GAME, 0.2F, 10.0F, mc -> {
         DrillProp mid = prop(mc, kind, 1);
         return mid != null && mc.player.position().distanceTo(this.station) < 1.0 && ShoulderAimScenario.aimAt(mc, mid.position().add(0.0, -1.0, 0.0), stable);
      });

      for (int phase : new int[]{0, 16, 32, 38, 48, 59}) {
         String name = view + "_phase_" + phase;
         s.waitFor(
            name,
            GAME,
            0.0F,
            10.0F,
            mc -> {
               int now = (int)(mc.level.getGameTime() % 64L);
               if (now != phase) {
                  return false;
               } else {
                  s.log(
                     name
                        + " camera "
                        + mc.options.getCameraType()
                        + " at "
                        + mc.gameRenderer.mainCamera().position()
                        + " lens "
                        + mc.gameRenderer.mainCamera().yRot()
                        + " tick "
                        + mc.level.getGameTime()
                  );
                  Screenshot.grab(s.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, ignored -> {});
                  return true;
               }
            }
         );
      }
   }

   private void strike(ClientAudit.Script s, String label, DrillProp.Kind kind, int index, String drill, boolean capture) {
      int[] total = new int[]{0};
      int[] stable = new int[]{0};
      s.waitFor(
         label + "_in_melee_reach",
         GAME,
         0.3F,
         15.0F,
         mc -> {
            DrillProp face = prop(mc, kind, index);
            if (face != null
               && BattleMode.on()
               && !(mc.player.position().distanceTo(this.station) > 1.0)
               && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
               && (face.sinceHit() < 0L || face.sinceHit() >= 15L)) {
               Vec3 aim = face.getBoundingBox().getCenter();
               ShoulderAimScenario.aimAt(mc, aim, stable);
               return CloverShoulderAim.strikeAim(mc.player).targetId() == face.getId();
            } else {
               return false;
            }
         }
      );
      if (capture) {
         s.capture(label + "_before_physical_click", GAME, 0.0F);
      }

      s.action(label + "_mouse_press_and_release", GAME, 0.0F, (mc, log) -> {
         total[0] = HageQa.onServer(mc, p -> DrillRules.total(QuestService.state(p).drillHits.getOrDefault(drill, Map.of())));
         DrillProp target = prop(mc, kind, index);
         ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), stable);
         log.log("physical M1 " + kind + " target " + target.getId() + " tick " + mc.level.getGameTime() + " credit before " + total[0]);
         YardCombatCases.clickAttack(mc);
      });
      s.waitFor(label + "_physical_contact", GAME, 0.0F, 5.0F, mc -> {
         DrillProp target = prop(mc, kind, index);
         if (target == null) {
            return false;
         } else {
            ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), stable);
            return target.sinceHit() >= 0L && target.sinceHit() < 14L;
         }
      });
      s.action(label + "_one_quest_credit", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         int after = DrillRules.total(QuestService.state(p).drillHits.getOrDefault(drill, Map.of()));
         HageQa.result(log, label + "_first_time_drill_contact", after == total[0] + 1, drill + " before " + total[0] + " after " + after);
         return null;
      }));
      if (capture) {
         s.capture(label + "_after_contact", GAME, 0.05F);
      }
   }

   private void sample(Post event) {
      if (!this.sampled) {
         int phase = (int)(this.plates.getFirst().level().getGameTime() % 64L);
         if (!this.phases.get(phase)) {
            for (int i = 0; i < this.plates.size() - 1; i++) {
               for (int j = i + 1; j < this.plates.size(); j++) {
                  AABB a = this.plates.get(i).getBoundingBox();
                  AABB b = this.plates.get(j).getBoundingBox();
                  double x = Math.max(a.minX - b.maxX, b.minX - a.maxX);
                  double y = Math.max(a.minY - b.maxY, b.minY - a.maxY);
                  double z = Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ);
                  this.metrics
                     .append(phase)
                     .append(',')
                     .append(i + 1)
                     .append('-')
                     .append(j + 1)
                     .append(',')
                     .append(x)
                     .append(',')
                     .append(y)
                     .append(',')
                     .append(z)
                     .append('\n');
                  if (a.intersects(b)) {
                     this.overlaps.set(phase);
                  }
               }
            }

            this.phases.set(phase);
            this.sampled = this.phases.cardinality() == 64;
         }
      }
   }
}
