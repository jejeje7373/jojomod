package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class YardMeleeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   @Nullable
   private final IntSupplier shown;
   private final int[] dummies = new int[4];
   private final Map<BlockPos, BlockState> obscurer = new LinkedHashMap<>();
   private List<Vec3> anchors;
   private Vec3 home;
   private ResourceKey<Level> homeLevel;
   private float yaw;
   private float pitch;
   private String story;
   private GameType mode;
   private boolean flying;
   private boolean hudHidden;
   private boolean battle;
   private CameraType camera;
   private CloverPlayerGrimoire books;
   private PlayerStats stats;
   private ItemStack hand;
   private ItemStack offhand;
   private Mob opponent;
   private int opponentId;

   public YardMeleeScenario(@Nullable IntSupplier shown) {
      this.shown = shown;
   }

   @Override
   public String description() {
      return "Sight and strike the original straw dummies in the Hage training yard";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("enter_training_yard_before_taking_the_story", GAME, 0.2F, (mc, audit) -> {
         this.camera = mc.options.getCameraType();
         this.hudHidden = mc.gui.hud.isHidden();
         if (this.hudHidden) {
            mc.gui.hud.toggle();
         }

         this.battle = BattleMode.on();
         if (!this.battle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeLevel = p.level().dimension();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            this.flying = p.getAbilities().flying;
            this.hand = p.getMainHandItem().copy();
            this.offhand = p.getOffhandItem().copy();
            this.books = CloverPlayerGrimoire.of(p);
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.stats = (PlayerStats)p.getData(CloverAttachments.PLAYER_STATS);
            p.setData(CloverAttachments.PLAYER_STATS, this.stats.withProgress(Math.max(2, this.stats.level()), this.stats.xp()));
            QuestQa.reset(p);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            this.anchors = SiteGround.anchors("yard", "dummy");
            this.approach(p, 0, 1.8);
            return null;
         });
      });
      s.waitFor(
         "four_original_straw_dummies_arrive",
         GAME,
         0.2F,
         25.0F,
         mc -> {
            if (this.anchors.size() == 4 && !(mc.player.position().distanceTo(this.anchors.getFirst()) > 4.0)) {
               for (int i = 0; i < this.anchors.size(); i++) {
                  Vec3 anchor = this.anchors.get(i);
                  List<DrillProp> atPost = mc.level
                     .getEntitiesOfClass(
                        DrillProp.class,
                        new AABB(anchor, anchor).inflate(0.5),
                        prop -> prop.kind() == DrillProp.Kind.DUMMY && prop.position().distanceToSqr(anchor) < 0.01
                     );
                  if (atPost.size() != 1) {
                     return false;
                  }

                  this.dummies[i] = atPost.getFirst().getId();
               }

               return true;
            } else {
               return false;
            }
         }
      );
      s.action(
         "confirm_real_yard_posts_and_story_state",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(audit, "practice_before_story", !QuestService.state(p).started, "before taking the Hage story");

               for (Vec3 anchor : this.anchors) {
                  BlockPos pos = BlockPos.containing(anchor);
                  BlockState post = p.level().getBlockState(pos);
                  boolean preservedEdit = pos.equals(new BlockPos(120, 73, 59)) && post.is(Blocks.EMERALD_BLOCK);
                  HageQa.result(
                     audit,
                     "original_yard_post",
                     post.is(Blocks.SPRUCE_FENCE) || preservedEdit,
                     anchor + " " + post + (preservedEdit ? " (preserved upgrade fixture)" : "")
                  );
               }

               return null;
            }
         )
      );
      if (this.shown != null) {
         this.indicator(s);
      }

      this.aim(s, "first_person_sights_straw_before_attack", () -> this.dummies[0]);
      s.capture("first_person_straw_before_attack", GAME, 0.1F);
      this.strike(s, "unarmed", 0, false);
      if (this.shown != null) {
         this.retained(s);
      }

      s.action("equip_sword_for_yard_practice", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            QuestQa.start(p, "prelude/m4");
            QuestQa.step(p, "prelude/m4");
            HageQa.result(audit, "active_dummy_drill", Drills.wanted(p).contains("dummies"), QuestQa.show(p));
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            CloverModeService.keyToggle(p);
            this.approach(p, 1, 2.0);
            return null;
         });
      });
      s.waitFor(
         "drawn_sword_arrives",
         GAME,
         0.2F,
         9.0F,
         mc -> CloverUnrealSword.held(mc.player) && mc.player.position().distanceTo(this.anchors.get(1).add(0.0, 0.0, -2.0)) < 0.3
      );
      this.aim(s, "shoulder_view_sights_a_different_dummy", () -> this.dummies[1]);
      s.capture("shoulder_straw_before_attack", GAME, 0.1F);
      this.strike(s, "sword", 1, true);
      if (this.shown != null) {
         this.fighterBar(s);
      } else {
         this.spellLesson(s);
      }

      s.action("restore_player_and_yard", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyUp.setDown(false);
         mc.options.setCameraType(this.camera);
         if (this.hudHidden != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         if (this.battle != BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            if (this.opponent != null) {
               this.opponent.discard();
            }

            this.obscurer.forEach(p.level()::setBlockAndUpdate);
            if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
            p.setData(CloverAttachments.PLAYER_STATS, this.stats);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
            p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
            p.setGameMode(this.mode);
            p.getAbilities().flying = this.flying;
            p.onUpdateAbilities();
            p.teleportTo(p.level().getServer().getLevel(this.homeLevel), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
            QuestQa.load(p, this.story);
            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private void spellLesson(ClientAudit.Script s) {
      String quest = "prelude/m4";
      s.action("stage_first_page_lesson", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverModeService.keyToggle(p);

         for (int i = 0; i < 3 && !Drills.wanted(p).contains("cast_targets"); i++) {
            QuestQa.step(p, quest);
         }

         HageQa.result(log, "actual_spell_target_step", Drills.wanted(p).contains("cast_targets"), QuestQa.show(p));
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
         return null;
      }));
      s.action("track_first_spell_lesson", GAME, 0.0F, (mc, log) -> QuestClientModel.track(quest));
      HageQa.drawBook(s, "spellcaster_before_hand_check", "mimosa");
      this.lessonTarget(s, "spellcaster_fist", 0, false, 0);
      s.action("bind_five_leaf_starter", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         return null;
      }));
      HageQa.drawBook(s, "five_leaf_book", "asta");
      this.lessonTarget(s, "anti_magic_fist_fallback", 1, false, 1);
      s.action("draw_demon_slayer_with_page_one", GAME, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
      s.waitFor("blade_drawn", GAME, 0.0F, 9.0F, mc -> CloverUnrealSword.held(mc.player));
      s.action("authoritative_sword_stance", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         HageQa.result(log, "server_blade_drawn", CloverUnrealSword.held(p), "starter drawn through page 1");
         return null;
      }));
      this.lessonTarget(s, "drawn_sword_m1", 0, true, 2);
      s.capture("drawn_sword_credited_on_cast_target", GAME, 0.1F);
   }

   private void lessonTarget(ClientAudit.Script s, String label, int spot, boolean sword, int expected) {
      int[] targetId = new int[]{-1};
      int[] steady = new int[]{0};
      s.action(label + "_stand_in_reach", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         DrillProp target = Drills.props(p, DrillProp.Kind.TARGET).stream().filter(t -> t.spot() == spot).findFirst().orElseThrow();
         Vec3 anchor = SiteGround.anchor("yard", "cast_" + (spot + 1));
         targetId[0] = target.getId();
         p.teleportTo(p.level(), anchor.x - 2.2, anchor.y - 1.0, anchor.z, Set.of(), -90.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      s.waitFor(
         label + "_aim_at_face",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            if (mc.level.getEntity(targetId[0]) instanceof DrillProp target
               && mc.player.onGround()
               && CloverUnrealSword.held(mc.player) == sword
               && (target.sinceHit() < 0L || target.sinceHit() >= 12L)) {
               AABB box = target.getBoundingBox();
               Vec3 face = new Vec3(box.minX + 0.04, box.getCenter().y, box.getCenter().z);
               ShoulderAimScenario.aimAt(mc, face, steady);
               return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target && steady[0] >= 3;
            } else {
               return false;
            }
         }
      );
      s.action(label + "_normal_attack_key", GAME, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(
         label + "_physical_contact",
         GAME,
         0.0F,
         4.0F,
         mc -> mc.level.getEntity(targetId[0]) instanceof DrillProp t && t.sinceHit() >= 0L && t.sinceHit() < 10L
      );
      s.waitFor(label + "_owner_count", GAME, 0.3F, 4.0F, mc -> QuestUiQa.trackerCounterLines().contains("Distinct targets hit " + expected + "/5"));
      s.action(
         label + "_saved_count",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               Map<Integer, Integer> spots = QuestService.state(p).drillHits.getOrDefault("cast_targets", Map.of());
               HageQa.result(
                  log,
                  label + "_credit",
                  spots.size() == expected && (expected == 0 || spots.containsKey(spot)),
                  "credited spots " + spots + ", contacted " + spot
               );
               return null;
            }
         )
      );
      s.waitFor(
         label + "_swing_recovered",
         GAME,
         0.0F,
         5.0F,
         mc -> sword ? CloverUnrealSword.start(mc.player).strike() < 0 : !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
      );
   }

   private void indicator(ClientAudit.Script s) {
      s.action("place_enemy_beside_straw", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 middle = this.anchors.getFirst().add(2.0, 0.0, -2.1);
         p.teleportTo(p.level(), middle.x, middle.y, middle.z, Set.of(), 0.0F, 0.0F, true);
         this.opponent = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         this.opponent.setNoAi(true);
         Vec3 at = this.anchors.getFirst().add(2.0, 0.0, 0.15);
         this.opponent.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
         p.level().addFreshEntity(this.opponent);
         this.opponentId = this.opponent.getId();
         return null;
      }));

      for (CameraType view : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK)) {
         String label = view.isFirstPerson() ? "default_view" : "shoulder";
         s.action(label + "_view_the_yard", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(view));
         this.aim(s, label + "_marker_on_left_dummy", () -> this.dummies[0]);
         s.capture(label + "_marked_straw", GAME, 0.2F);
         this.aim(s, label + "_switch_to_unstruck_enemy", () -> this.opponentId);
         s.capture(label + "_marked_enemy", GAME, 0.2F);
         this.aim(s, label + "_switch_to_right_dummy", () -> this.dummies[1]);
      }

      s.action("approach_straw_for_cover_test", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.approach(p, 0, 2.8);
            return null;
         });
      });
      this.aim(s, "switch_marker_back_to_straw", () -> this.dummies[0]);
      s.action("hide_hud", GAME, 0.0F, (mc, audit) -> mc.gui.hud.toggle());
      s.waitFor("hidden_hud_clears_aim_indicator", GAME, 0.1F, 3.0F, mc -> mc.gui.hud.isHidden() && this.shown.getAsInt() == -1);
      s.capture("hidden_hud_no_chevron", GAME, 0.1F);
      s.action("show_hud", GAME, 0.0F, (mc, audit) -> mc.gui.hud.toggle());
      this.aim(s, "shown_hud_displays_straw_marker", () -> this.dummies[0]);
      s.action("put_solid_cover_before_straw", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         BlockPos column = BlockPos.containing((Position)this.anchors.getFirst()).north();

         for (int up = 0; up < 3; up++) {
            BlockPos pos = column.above(up);
            this.obscurer.put(pos, p.level().getBlockState(pos));
            p.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
         }

         return null;
      }));
      s.waitFor(
         "cover_clears_aim_indicator",
         GAME,
         0.1F,
         5.0F,
         mc -> mc.level.getBlockState(BlockPos.containing((Position)this.anchors.getFirst()).north().above()).is(Blocks.STONE) && this.shown.getAsInt() == -1
      );
      s.capture("solid_wall_no_chevron", GAME, 0.1F);
      s.action("remove_qa_cover", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.obscurer.forEach(p.level()::setBlockAndUpdate);
         this.obscurer.clear();
         return null;
      }));
      this.aim(s, "straw_reappears_after_cover_removed", () -> this.dummies[0]);
      s.action("look_at_the_ground", GAME, 0.0F, (mc, audit) -> {
         mc.player.setYRot(165.0F);
         mc.player.setXRot(70.0F);
      });
      s.waitFor("bare_ground_clears_aim_indicator", GAME, 0.1F, 5.0F, mc -> this.shown.getAsInt() == -1);
      s.action("return_to_fist_range", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.approach(p, 0, 1.8);
         return null;
      }));
   }

   private void retained(ClientAudit.Script s) {
      int[] side = new int[]{1};
      int[] settling = new int[]{0};
      List<String> trace = new ArrayList<>();
      s.action("face_opponent_on_clear_yard_lane", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 lane = this.anchors.getFirst().add(0.0, 0.0, -4.0);
         this.opponent.snapTo(lane.x, lane.y, lane.z, 180.0F, 0.0F);
         Vec3 at = lane.add(0.0, 0.0, -2.7);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      this.aim(s, "select_living_opponent_for_combo", () -> this.opponentId);
      s.action(
         "choose_near_side_of_enemy_silhouette", GAME, 0.0F, (mc, audit) -> side[0] = mc.gameRenderer.mainCamera().position().x < mc.player.getX() ? -1 : 1
      );
      s.waitFor(
         "settle_on_inside_edge_of_enemy",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            Entity foe = mc.level.getEntity(this.opponentId);
            if (foe == null) {
               return false;
            } else {
               Vec3 edge = foe.position().add(side[0] * (foe.getBbWidth() / 2.0F - 0.07), 1.52, 0.0);
               return ShoulderAimScenario.aimAt(mc, edge, settling)
                  && this.shown.getAsInt() == this.opponentId
                  && CloverShoulderAim.strikeAim(mc.player).targetId() == this.opponentId;
            }
         }
      );
      s.action("press_on_marked_enemy", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("server_commits_enemy", GAME, 0.0F, 3.0F, mc -> CloverMeleeCombo.state(mc.player).targetId() == this.opponentId);
      s.waitFor(
         "marker_retains_enemy_beside_crosshair",
         GAME,
         0.0F,
         1.0F,
         mc -> {
            Entity foe = mc.level.getEntity(this.opponentId);
            if (foe == null) {
               return false;
            } else {
               Vec3 beside = foe.position().add(side[0] * (foe.getBbWidth() / 2.0F + 0.22), 1.52, 0.0);
               ShoulderAimScenario.aimAt(mc, beside, settling);
               CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
               MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
               trace.add(
                  "tick "
                     + mc.level.getGameTime()
                     + " direct "
                     + pick.targetId()
                     + " drawn "
                     + this.shown.getAsInt()
                     + " strike "
                     + state.targetId()
                     + " yaw "
                     + pick.yaw()
                     + " view "
                     + mc.player.getYRot()
                     + "/"
                     + mc.player.getXRot()
                     + " gap "
                     + foe.distanceTo(mc.player)
               );
               return state.active(mc.level.getGameTime()) && pick.targetId() == -1 && this.shown.getAsInt() == this.opponentId;
            }
         }
      );
      s.action("buffer_attack_while_retained", GAME, 0.0F, (mc, audit) -> {
         audit.log("Near-edge retention of " + this.opponentId + ": " + trace);
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("next_strike_confirms_retained_marker", GAME, 0.0F, 3.0F, mc -> {
         MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
         return state.active(mc.level.getGameTime()) && state.step() == 1 && state.targetId() == this.opponentId;
      });
      s.waitFor("retained_enemy_recovery", GAME, 0.0F, 6.0F, mc -> !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime()));
      s.action("restore_original_off_target_sightline", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = this.opponent.position().add(0.0, 0.0, -2.3);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 90.0F, -45.0F, true);
         return null;
      }));
      s.waitFor("marker_releases_after_chain", GAME, 0.1F, 3.0F, mc -> {
         CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
         return pick.targetId() != this.opponentId && this.shown.getAsInt() != this.opponentId;
      });
   }

   private void fighterBar(ClientAudit.Script s) {
      s.action("place_regular_yard_opponent", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.opponent.discard();
         Vec3 at = this.anchors.getFirst().add(0.0, 0.0, -4.0);
         CloverBeast boar = CloverNpcs.spawnBeast(p.level(), (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), at, 180.0F, true);
         HageQa.result(audit, "regular_boar_kit", FighterKits.attach(boar, "boar", 8, p.getUUID()), "standard enemy health bar");
         boar.setNoAi(true);
         boar.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
         this.opponent = boar;
         this.opponentId = boar.getId();
         p.teleportTo(p.level(), at.x, at.y, at.z - 2.2, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      this.aim(s, "mark_fighter_before_it_has_a_health_bar", () -> this.opponentId);
      s.action("strike_marked_fighter_to_open_bar", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(
         "fighter_health_decreased", GAME, 0.0F, 5.0F, mc -> mc.level.getEntity(this.opponentId) instanceof Mob foe && foe.getHealth() < foe.getMaxHealth()
      );
      s.waitFor("boar_strike_recovered", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.action("step_back_into_clear_view_of_wounded_boar", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = this.opponent.position();
         p.teleportTo(p.level(), at.x, at.y, at.z - 2.7, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         audit.log("Wounded boar at " + at + ", observer " + p.position() + ", health " + this.opponent.getHealth());
         return null;
      }));
      this.aim(s, "mark_wounded_fighter", () -> this.opponentId);
      s.waitFor(
         "marked_fighter_and_ordinary_health_bar_draw_together",
         GAME,
         0.0F,
         4.0F,
         mc -> this.shown.getAsInt() == this.opponentId
            && EnemyBars.shown().stream().anyMatch(bar -> bar.entity() == this.opponentId && bar.cover() > 0.95 && bar.health() < 1.0)
      );
      s.action(
         "read_bar_position",
         GAME,
         0.0F,
         (mc, audit) -> EnemyBars.shown()
            .stream()
            .filter(bar -> bar.entity() == this.opponentId)
            .findFirst()
            .ifPresent(
               bar -> audit.log(
                  "Marked fighter " + bar.entity() + " has bar foot " + bar.x() + ", " + bar.y() + ", texel scale " + bar.texel() + ", health " + bar.health()
               )
            )
      );
      s.capture("shoulder_wounded_fighter_with_bar", GAME, 0.1F);
   }

   private void approach(ServerPlayer p, int dummy, double distance) {
      Vec3 at = this.anchors.get(dummy).add(0.0, 0.0, -distance);
      p.teleportTo(HageQa.hage(p), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private void aim(ClientAudit.Script s, String label, IntSupplier id) {
      int[] steady = new int[]{0};
      s.waitFor(
         label,
         GAME,
         0.1F,
         8.0F,
         mc -> {
            Entity target = mc.level.getEntity(id.getAsInt());
            if (target != null && mc.player.onGround()) {
               Vec3 point = target.getBoundingBox().getCenter().add(0.0, 0.22, 0.0);
               if (mc.options.getCameraType().isFirstPerson()) {
                  float[] angles = CloverAimMath.rotation(point.subtract(mc.player.getEyePosition()));
                  mc.player.setYRot(angles[0]);
                  mc.player.yRotO = angles[0];
                  mc.player.setXRot(angles[1]);
                  mc.player.xRotO = angles[1];
               } else if (!ShoulderAimScenario.aimAt(mc, point, steady) && this.shown != null) {
                  return false;
               }

               return mc.hitResult instanceof EntityHitResult hit
                  && hit.getEntity() == target
                  && CloverShoulderAim.strikeAim(mc.player).targetId() == target.getId()
                  && (this.shown == null || this.shown.getAsInt() == target.getId());
            } else {
               return false;
            }
         }
      );
      s.action(
         label + "_ids",
         GAME,
         0.0F,
         (mc, audit) -> audit.log(
            label
               + " "
               + mc.options.getCameraType()
               + " expected "
               + id.getAsInt()
               + ", strike ray "
               + CloverShoulderAim.strikeAim(mc.player).targetId()
               + (this.shown == null ? "" : ", drawn indicator " + this.shown.getAsInt())
         )
      );
   }

   private void strike(ClientAudit.Script s, String name, int dummy, boolean sword) {
      s.action(name + "_press_attack_and_hold_forward", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyUp.setDown(true);
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(
         name + "_accepted_on_selected_dummy",
         GAME,
         0.0F,
         3.0F,
         mc -> (sword ? CloverUnrealSword.start(mc.player).targetId() : CloverMeleeCombo.state(mc.player).targetId()) == this.dummies[dummy]
      );
      s.waitFor(
         name + "_straw_hit_animation_synced",
         GAME,
         0.0F,
         4.0F,
         mc -> mc.level.getEntity(this.dummies[dummy]) instanceof DrillProp prop && prop.sinceHit() >= 0L && prop.sinceHit() < 14L
      );
      s.action(
         name + "_real_contact_and_barrier",
         GAME,
         0.0F,
         (mc, audit) -> {
            mc.options.keyUp.setDown(false);
            HageQa.onServer(
               mc,
               p -> {
                  DrillProp prop = (DrillProp)p.level().getEntity(this.dummies[dummy]);
                  double front = prop.getZ() - p.getZ();
                  HageQa.result(
                     audit,
                     name + "_held_on_straw",
                     front >= (p.getBbWidth() + prop.getBbWidth()) / 2.0F - 0.08 && prop.sinceHit() >= 0L,
                     "target ID " + prop.getId() + ", center spacing " + front + ", ticks since straw contact " + prop.sinceHit()
                  );
                  return null;
               }
            );
         }
      );
      s.capture(name + "_yard_contact", GAME, 0.0F);
      s.waitFor(
         name + "_swing_recovered",
         GAME,
         0.0F,
         5.0F,
         mc -> sword ? CloverUnrealSword.start(mc.player).strike() < 0 : !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
      );
   }
}
