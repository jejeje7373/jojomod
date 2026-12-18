package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MimosaTruthDrillScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String QUEST = "prelude/m4";
   private static final String TRUTH = "mimosa_flower_of_truth";
   private final int[] boards = new int[5];
   private final int[] swings = new int[3];
   private final List<Long> restCredits = new ArrayList<>();
   private final List<Long> credits = new ArrayList<>();
   private Vec3 sill;
   private long start;
   private long previousStart;
   private int straw;
   private int enemy;
   private Difficulty previousDifficulty;
   private boolean recording;

   @Override
   public String description() {
      return "Flower of Truth from Hage's marked range through the M4 mounted-target drill";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      long[] nextRespawn = new long[]{0L};
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.0F, 120.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.gui.screen() instanceof DeathScreen) {
            long now = System.nanoTime();
            if (now >= nextRespawn[0]) {
               mc.player.respawn();
               nextRespawn[0] = now + 1000000000L;
            }

            return false;
         } else {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      s.action(
         "enter_mimosa_first_spell_lesson",
         GAME,
         0.0F,
         (mc, a) -> {
            QuestClientModel.listen(new QuestClientModel.Listener() {
               {
                  Objects.requireNonNull(MimosaTruthDrillScenario.this);
               }

               @Override
               public void notice(QuestState.Notice n) {
                  if (MimosaTruthDrillScenario.this.recording && n.kind().equals("drill_progress")) {
                     if (n.level() == MimosaTruthDrillScenario.this.boards.length) {
                        MimosaTruthDrillScenario.this.credits.add(n.amount());
                     }

                     if (n.level() == 3) {
                        MimosaTruthDrillScenario.this.restCredits.add(n.amount());
                     }
                  }
               }
            });
            HageQa.onServer(
               mc,
               p -> {
                  this.sill = SiteGround.anchor("yard", "cast_stand");
                  HageQa.pastChurch(p, 3);
                  CloverCeremony.qaRestore(p, new CeremonyProgress(2, true, 3, true, false, "mimosa"));
                  CloverStats.setLevel(p, 3);
                  CloverGrimoires.Book book = CloverGrimoires.book("mimosa");
                  CloverPlayerGrimoire.bind(p, book);
                  p.setGameMode(GameType.SURVIVAL);
                  p.getAbilities().flying = false;
                  p.onUpdateAbilities();
                  p.setHealth(p.getMaxHealth());
                  p.getFoodData().setFoodLevel(20);
                  CloverMana.fill(p);
                  QuestQa.start(p, "prelude/m4");

                  for (String prior : List.of("s1", "s2", "s2b")) {
                     if (!prior.equals(QuestService.currentStep(p, "prelude/m4").id)) {
                        throw new IllegalStateException("Expected " + prior);
                     }

                     QuestQa.step(p, "prelude/m4");
                  }

                  p.teleportTo(HageQa.hage(p), this.sill.x, this.sill.y, this.sill.z, Set.of(), -90.0F, 0.0F, true);
                  HageQa.result(
                     a,
                     "active_five_board_drill",
                     "cast_targets".equals(QuestService.currentStep(p, "prelude/m4").drill) && CloverPages.unlocked(p, "mimosa_flower_of_truth"),
                     QuestService.currentStep(p, "prelude/m4").id
                  );
                  return null;
               }
            );
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.recording = true;
         }
      );
      HageQa.putAwayReveal(s, "mimosa_lesson");
      s.command("daylight", GAME, 0.0F, "execute in blockclover:hage run time set noon");
      s.command("clear_skies", GAME, 0.0F, "execute in blockclover:hage run weather clear");
      s.waitFor("real_targets_arrive", GAME, 0.0F, 40.0F, mc -> {
         if (mc.player.position().distanceTo(this.sill) > 1.0) {
            return false;
         } else {
            for (DrillProp prop : mc.level.getEntitiesOfClass(DrillProp.class, new AABB(this.sill, this.sill).inflate(28.0))) {
               if (prop.kind() == DrillProp.Kind.TARGET && prop.spot() >= 0 && prop.spot() < this.boards.length) {
                  this.boards[prop.spot()] = prop.getId();
               }

               if (prop.kind() == DrillProp.Kind.DUMMY && prop.spot() == 0) {
                  this.straw = prop.getId();
               }

               if (prop.kind() == DrillProp.Kind.SWING && prop.spot() >= 0 && prop.spot() < this.swings.length) {
                  this.swings[prop.spot()] = prop.getId();
               }
            }

            for (int id : this.boards) {
               if (id == 0) {
                  return false;
               }
            }

            for (int idx : this.swings) {
               if (idx == 0) {
                  return false;
               }
            }

            return this.straw != 0;
         }
      });
      long[] nextDraw = new long[]{Long.MIN_VALUE};
      s.waitFor("draw_mimosa_with_battle_key", GAME, 0.0F, 20.0F, mc -> {
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
         if (book != null && book.id().equals("mimosa")) {
            long now = mc.level.getGameTime();
            if (!BattleMode.on() && now >= nextDraw[0]) {
               KeyMapping.click(BattleMode.KEY.getKey());
               nextDraw[0] = now + 20L;
            }

            return BattleMode.bookDrawn(mc.player) && CloverBookFloatRenderer.drawn(mc.player.getId());
         } else {
            return false;
         }
      });
      s.check("truth_on_earned_second_page", GAME, 0.0F, mc -> HageQa.page(mc, "mimosa_flower_of_truth") == 1 && BattleMode.on());
      this.cast(s, "between_boards", mc -> this.face(mc, 0).lerp(this.face(mc, 1), 0.48).add(0.0, 1.4, 0.0));
      this.at(s, "miss_resolved", 75);
      s.check("miss_awards_nothing", GAME, 0.0F, mc -> this.credits.isEmpty() && this.events(mc).last("miss") != null);

      for (int i = 0; i < this.boards.length; i++) {
         this.board(s, i);
      }

      s.action(
         "five_distinct_hits_finish_the_drill",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  a,
                  "quest_advanced_to_swinging_targets",
                  "moving_target".equals(QuestService.currentStep(p, "prelude/m4").drill) && this.credits.equals(List.of(1L, 2L, 3L, 4L, 5L)),
                  QuestService.currentStep(p, "prelude/m4").id + " credits=" + this.credits
               );
               return null;
            }
         )
      );
      s.action("stand_on_the_swinging_range", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Vec3 feet = SiteGround.anchor("yard", "swing_stand");
         p.teleportTo(p.level(), feet.x, feet.y, feet.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));

      for (int i = 0; i < this.swings.length; i++) {
         this.swing(s, i);
      }

      s.action("face_standing_dummy_from_its_training_lane", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Vec3 feet = SiteGround.anchor("yard", "dummy_1").add(0.0, 0.0, -3.5);
         p.teleportTo(p.level(), feet.x, feet.y, feet.z, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      this.cast(s, "standing_straw", mc -> mc.level.getEntity(this.straw).getBoundingBox().getCenter());
      this.at(s, "straw_in_bloom", 73);
      s.action("straw_attached", GAME, 0.0F, (mc, a) -> this.verifyProp(mc, a, "standing_straw", this.straw));
      s.capture("truth_on_standing_straw", GAME, 0.0F);
      s.action("stage_living_comparison", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.previousDifficulty = p.level().getDifficulty();
         if (this.previousDifficulty == Difficulty.PEACEFUL) {
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         }

         Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         if (mob == null) {
            throw new IllegalStateException("Could not spawn the living comparison target");
         } else {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            mob.setHealth(100.0F);
            Vec3 at = p.position().add(4.0, 0.0, -1.0);
            mob.snapTo(at.x, at.y, at.z, 90.0F, 0.0F);
            p.level().addFreshEntity(mob);
            this.enemy = mob.getId();
            return null;
         }
      }));
      this.cast(s, "living_target", mc -> mc.level.getEntity(this.enemy).position().add(0.0, 0.2, 0.0));
      s.waitFor(
         "living_target_bound",
         GAME,
         0.0F,
         7.0F,
         mc -> CloverMimosaStatus.of((LivingEntity)mc.level.getEntity(this.enemy)).boundUntil() > mc.level.getGameTime()
      );
      s.capture("truth_on_living_target", GAME, 0.0F);
      this.at(s, "living_bloom", 70);
      s.action(
         "living_spell_timing_and_effects",
         GAME,
         0.0F,
         (mc, a) -> {
            CloverMimosaEventPayload bound = this.events(mc).last("sprout_bind");
            CloverMimosaEventPayload bloom = this.events(mc).last("sprout_bloom");
            LivingEntity foe = (LivingEntity)mc.level.getEntity(this.enemy);
            HageQa.result(
               a,
               "living_bloom_keeps_authored_timing",
               bound != null
                  && bloom != null
                  && bound.targetId() == this.enemy
                  && bloom.tick() - bound.tick() == CloverMimosaKit.page("mimosa_flower_of_truth").bloomTicks()
                  && foe.getHealth() < 100.0F
                  && CloverMimosaStatus.of(foe).weakenUntil() > mc.level.getGameTime()
                  && "bloom".equals(this.frame(mc).flower),
               this.trace(mc) + " hp=" + foe.getHealth() + " flower=" + this.frame(mc).flower
            );
            HageQa.result(a, "native_vfx_active", !CloverMoveVfxRenderer.suppressed(), "through the last cast");
            this.recording = false;
            HageQa.onServer(mc, p -> {
               p.level().getEntity(this.enemy).discard();
               if (this.previousDifficulty == Difficulty.PEACEFUL) {
                  p.level().getServer().setDifficulty(this.previousDifficulty, true);
               }

               return null;
            });
         }
      );
      s.done(GAME, 0.2F);
   }

   private void board(ClientAudit.Script s, int i) {
      String label = "mounted_" + (i + 1);
      this.cast(s, label, mc -> this.face(mc, i));
      this.at(s, label + "_tell", 29);
      s.action(
         label + "_selection_without_credit",
         GAME,
         0.0F,
         (mc, a) -> {
            CloverMimosaEventPayload tell = this.events(mc).last("tell");
            long age = mc.level.getGameTime() - this.start;
            HageQa.result(
               a,
               label + "_aim_only",
               tell != null
                  && tell.targetId() == this.boards[i]
                  && this.events(mc).last("bind") == null
                  && this.credits.size() == i
                  && this.restCredits.isEmpty(),
               this.trace(mc) + " age=" + age + " boardCredits=" + this.credits + " restCredits=" + this.restCredits
            );
         }
      );
      this.at(s, label + "_impact", 49);
      s.action(
         label + "_actual_contact",
         GAME,
         0.0F,
         (mc, a) -> {
            DrillProp prop = (DrillProp)mc.level.getEntity(this.boards[i]);
            long hit = prop.sinceHit();
            HageQa.result(
               a,
               label + "_target_acknowledged",
               hit >= 0L && mc.level.getGameTime() - hit >= this.start && this.credits.size() == i + 1 && this.credits.get(i) == i + 1,
               this.trace(mc) + " hitAge=" + hit + " credits=" + this.credits
            );
            CastStartPayload locked = ClientCasts.current(mc.player.getId(), this.start, "mimosa_flower_of_truth");
            CloverMimosaEventPayload tell = this.events(mc).last("tell");
            HageQa.result(
               a,
               label + "_synced_lock_matches_face",
               locked != null && tell != null && tell.targetId() == prop.getId() && locked.aim().distanceTo(tell.pos()) < 0.05,
               "aim=" + (locked == null ? null : locked.aim()) + " " + this.trace(mc)
            );
         }
      );
      this.at(s, label + "_blooming", 64);
      s.capture("truth_" + label + "_bloom", GAME, 0.0F);
      s.action(label + "_look_beside_contact", GAME, 0.0F, (mc, a) -> {
         float yaw = mc.player.getYRot() + 4.0F;
         mc.player.setYRot(yaw);
         mc.player.yRotO = yaw;
         mc.player.setYHeadRot(yaw);
      });
      this.at(s, label + "_full_flower", 73);
      s.action(label + "_readable", GAME, 0.0F, (mc, a) -> this.verifyProp(mc, a, label, this.boards[i]));
      s.action(label + "_hide_hud_for_detail", GAME, 0.0F, (mc, a) -> {
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.capture("truth_" + label + "_detail", GAME, 0.0F);
      s.action(label + "_restore_hud", GAME, 0.0F, (mc, a) -> {
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      if (i == this.boards.length - 1) {
         this.at(s, label + "_closing", 90);
         s.action(
            label + "_release",
            GAME,
            0.0F,
            (mc, a) -> HageQa.result(
               a, "mounted_flower_closes_after_hold", "close".equals(this.frame(mc).flower), "flower=" + this.frame(mc).flower + " " + this.trace(mc)
            )
         );
         this.at(s, label + "_finished", 117);
         s.check("mounted_flower_finishes", GAME, 0.0F, mc -> this.frame(mc).flower == null);
      }
   }

   private void swing(ClientAudit.Script s, int i) {
      String label = "swinging_" + (i + 1);
      this.cast(s, label, mc -> mc.level.getEntity(this.swings[i]).getBoundingBox().getCenter(), i);
      this.at(s, label + "_full_flower", 73);
      s.action(
         label + "_attached_and_credited",
         GAME,
         0.0F,
         (mc, a) -> {
            DrillProp prop = (DrillProp)mc.level.getEntity(this.swings[i]);
            CloverMimosaEventPayload tell = this.events(mc).last("tell");
            CloverMimosaEventPayload marked = this.events(mc).last("prop");
            CloverMimosaEventPayload bind = this.events(mc).last("bind");
            CloverMimosaEventPayload bloom = this.events(mc).last("bloom");
            MimosaTruthDrillScenario.TruthFrame sample = this.frame(mc);
            Vec3 flowerRoot = sample.origin == null ? null : sample.origin.add(0.0, 0.76, 0.0);
            AABB box = prop.getBoundingBox();
            boolean attached = tell != null
               && tell.targetId() == prop.getId()
               && marked != null
               && bind != null
               && bloom != null
               && bind.targetId() == prop.getId()
               && bloom.targetId() == prop.getId()
               && marked.targetId() == prop.getId()
               && bloom.tick() - bind.tick() == CloverMimosaKit.page("mimosa_flower_of_truth").bloomTicks()
               && flowerRoot != null
               && box.inflate(0.1).contains(flowerRoot)
               && Math.abs(flowerRoot.x - box.minX) < 0.1
               && "bloom".equals(sample.flower)
               && sample.vines != null
               && Math.abs(sample.scale - 0.6) < 0.02;
            HageQa.result(a, label + "_follows_disc", attached, this.trace(mc) + " disc=" + box + " flowerContact=" + flowerRoot);
            HageQa.result(
               a,
               label + "_swinging_target_progress",
               this.restCredits.size() == i + 1 && this.restCredits.get(i) == i + 1,
               "server receipts=" + this.restCredits + " of 3; intended=" + prop.getId() + " bound=" + (bind == null ? null : bind.targetId())
            );
         }
      );
      s.capture("truth_" + label + "_bloom", GAME, 0.0F);
   }

   private Vec3 face(Minecraft mc, int i) {
      return mc.level.getEntity(this.boards[i]).getBoundingBox().getCenter();
   }

   private void cast(ClientAudit.Script s, String label, Function<Minecraft, Vec3> point) {
      this.cast(s, label, point, -1);
   }

   private void cast(ClientAudit.Script s, String label, Function<Minecraft, Vec3> point, int swingIndex) {
      boolean track = swingIndex >= 0;
      int[] steady = new int[]{0};
      int[] samples = new int[]{0};
      s.waitFor(label + "_ready", GAME, 0.0F, 32.0F, mc -> CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flower_of_truth", 0.0F) <= 0.0F);
      s.waitFor(label + "_crosshair", GAME, 0.0F, 10.0F, mc -> {
         boolean settled = ShoulderAimScenario.aimAt(mc, point.apply(mc), steady);
         return track ? ++samples[0] >= 12 : settled;
      });
      s.waitFor(
         label + "_press_truth_key",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            if (swingIndex > 0) {
               DrillProp disc = (DrillProp)mc.level.getEntity(this.swings[swingIndex]);
               int phase = swingIndex == 1 ? 18 : 60;
               double expectedZ = disc.getZ() - 1.125 * Math.sin(DrillRules.swing(phase, disc.spot()));
               ShoulderAimScenario.aimAt(mc, point.apply(mc), steady);
               if (Math.abs(disc.getBoundingBox().getCenter().z - expectedZ) > 0.001) {
                  return false;
               }
            }

            this.previousStart = this.start;
            Vec3 target = point.apply(mc);
            Vec3 cross = CloverShoulderAim.target(mc.player, 1.0F);
            s.log(
               label
                  + " feet="
                  + mc.player.position()
                  + " target="
                  + target
                  + " phase="
                  + mc.level.getGameTime() % 64L
                  + " range="
                  + String.format(Locale.ROOT, "%.2f", mc.player.position().distanceTo(target))
                  + " crosshair="
                  + cross
                  + " worldClip="
                  + SpellClip.clip(mc.level, mc.player.getEyePosition(), target, mc.player).getLocation()
            );
            HageQa.castPage(mc, "mimosa_flower_of_truth");
            return true;
         }
      );
      s.waitFor(label + "_cast_started", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flower_of_truth".equals(cast.moveId()) && cast.startTick() != this.previousStart) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      if (track) {
         s.waitFor(label + "_follow_face_through_lock", GAME, 0.0F, 6.0F, mc -> {
            ShoulderAimScenario.aimAt(mc, point.apply(mc), steady);
            return mc.level.getGameTime() - this.start >= 25L;
         });
      }
   }

   private void at(ClientAudit.Script s, String name, int age) {
      s.waitFor(name, GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() - this.start >= age);
   }

   private ClientMimosaEffects.Events events(Minecraft mc) {
      return ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flower_of_truth");
   }

   private String trace(Minecraft mc) {
      StringBuilder out = new StringBuilder();

      for (String name : List.of("tell", "bind", "bloom", "miss", "end")) {
         CloverMimosaEventPayload e = this.events(mc).last(name);
         if (e != null) {
            out.append(name).append('@').append(e.tick() - this.start).append('#').append(e.targetId()).append(e.pos()).append(' ');
         }
      }

      return out.toString();
   }

   private void verifyProp(Minecraft mc, ClientAudit.Script a, String label, int id) {
      Entity prop = mc.level.getEntity(id);
      CloverMimosaEventPayload bind = this.events(mc).last("bind");
      CloverMimosaEventPayload bloom = this.events(mc).last("bloom");
      boolean attached = bind != null
         && bloom != null
         && bind.targetId() == id
         && bloom.targetId() == id
         && prop.getBoundingBox().inflate(0.15).contains(bloom.pos())
         && bloom.tick() - bind.tick() == CloverMimosaKit.page("mimosa_flower_of_truth").bloomTicks();
      HageQa.result(
         a,
         label + "_attached_bloom",
         attached && this.events(mc).ended() == null,
         this.trace(mc) + " target=" + id + " box=" + prop.getBoundingBox() + " age=" + (mc.level.getGameTime() - this.start)
      );
      MimosaTruthDrillScenario.TruthFrame sample = this.frame(mc);
      boolean mounted = ((DrillProp)prop).kind() == DrillProp.Kind.TARGET;
      Vec3 expected = bloom == null ? null : (mounted ? bloom.pos().add(0.0, -0.76, 0.0) : prop.position());
      HageQa.result(
         a,
         label + "_native_mesh",
         expected != null
            && "bloom".equals(sample.flower)
            && sample.vines != null
            && sample.origin != null
            && sample.origin.distanceTo(expected) < 0.08
            && Math.abs(sample.scale - (mounted ? 0.6 : 1.0)) < 0.02,
         "flower=" + sample.flower + " vines=" + sample.vines + " root=" + sample.origin + " expected=" + expected + " scale=" + sample.scale
      );
   }

   private MimosaTruthDrillScenario.TruthFrame frame(Minecraft mc) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(mc.player.getId(), this.start, "mimosa_flower_of_truth");
      MimosaTruthDrillScenario.TruthFrame sample = new MimosaTruthDrillScenario.TruthFrame(cast);
      if (cast != null) {
         cast.source().evaluate(mc.level.getGameTime() - this.start, sample);
      }

      return sample;
   }

   private static final class TruthFrame implements CloverVfxSource.Sink {
      private final CloverActiveCasts.Cast cast;
      private String flower;
      private String vines;
      private double scale;
      private Vec3 origin;

      TruthFrame(CloverActiveCasts.Cast cast) {
         this.cast = cast;
      }

      @Override
      public void model(
         int layer,
         double x,
         double y,
         double z,
         double rx,
         double ry,
         double rz,
         boolean face,
         double yaw,
         double pitch,
         double roll,
         double scale,
         String clip,
         double time,
         int frame,
         String a,
         String b,
         double mix,
         int shift,
         double dissolve
      ) {
         String id = CloverMoveVfxRenderer.def("mimosa_flower_of_truth").layers().get(layer).id();
         if ("vines".equals(id)) {
            this.vines = clip;
         }

         if ("flower".equals(id)) {
            this.flower = clip;
            this.scale = scale;
            this.origin = new Vec3(x, y, z).yRot((float)Math.toRadians(180.0F - this.cast.yaw())).add(this.cast.x(), this.cast.groundY(), this.cast.z());
         }
      }

      @Override
      public void particle(
         int layer,
         double x,
         double y,
         double z,
         int size,
         int frame,
         String a,
         String b,
         double mix,
         int shift,
         double dissolve,
         int seed,
         int rot,
         double[] span
      ) {
      }

      @Override
      public void sprite(
         int layer,
         double x,
         double y,
         double z,
         int width,
         int height,
         int frame,
         String a,
         String b,
         double mix,
         int shift,
         double dissolve,
         boolean span,
         double sx,
         double sy,
         double sz,
         double reveal
      ) {
      }

      @Override
      public void screen(int layer, double x, double y, double z, String mode, double power, double near, double far, double rays) {
      }
   }
}
