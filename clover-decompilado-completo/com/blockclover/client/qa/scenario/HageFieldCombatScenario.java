package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.HageFieldRules;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class HageFieldCombatScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private long xpBeforeBobcatKill;
   private UUID firstBobcatId;
   private UUID firstMatriarchId;
   private long lastTellSeen = -1L;
   private long lastDodgeTick = -100L;
   private boolean steppedClear;
   private int bobcatHitsBeforeRetreat;
   private int bobcatInterceptsObserved;
   private long lastBobcatHitTick = -100L;

   @Override
   public String description() {
      return "Verify all six Hage field opponent kits and all eight Hage field encounters (including #318 den_bobcat) in Survival";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_hage_daylight", ANY, 0.05F, "execute in blockclover:hage run time set 3000");
      s.action("setup_may_survival", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         MinecraftServer server = player.level().getServer();
         this.savedDifficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.NORMAL, true);
         player.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(player);
         QuestQa.month(player, "may");
         boolean hasEight = QuestLoader.data().quests.stream().flatMap(q -> q.steps.stream()).filter(st -> "field_deed".equals(st.type)).count() == 8L;
         HageQa.result(log, "prelude_has_8_field_deeds", hasEight, "loaded from shipped prelude.json");
         return null;
      }));
      this.travelToAnchor(s, "waybill", "bandit_camp", "entrance");
      this.waitForFoe(s, "waybill");
      s.action(
         "waybill_defeat_sentry_no_retreat",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob foe = HageFieldEncounters.activeFoe(player, "waybill");
               boolean ok = foe instanceof CloverPerson person
                  && "hage_camp_gale".equals(Combat.kitOf(foe))
                  && "road_mage_gale".equals(person.look())
                  && Math.abs(foe.getMaxHealth() - 135.0) < 0.1;
               HageQa.result(log, "waybill_camp_gale_spawned", ok, "kit=" + Combat.kitOf(foe) + " hp=" + (foe == null ? 0.0F : foe.getMaxHealth()));
               player.lookAt(Anchor.EYES, foe.getEyePosition());
               Combat.strike(player, foe, Strike.hand(80.0, 0, 0.0));
               HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "waybill");
               boolean stayed = tr != null && !tr.sentryRouted() && HageFieldEncounters.activeProp(player, "waybill") == null && foe.isAlive();
               HageQa.result(
                  log,
                  "waybill_sentry_no_midfight_withdrawal",
                  stayed,
                  "hp=" + foe.getHealth() + " routed=" + (tr != null && tr.sentryRouted()) + " alive=" + foe.isAlive()
               );
               Combat.strike(player, foe, Strike.hand(200.0, 0, 0.0));
               DrillProp pouch = HageFieldEncounters.activeProp(player, "waybill");
               boolean defeated = tr != null && tr.sentryRouted() && pouch != null && !foe.isAlive();
               HageQa.result(
                  log,
                  "waybill_sentry_defeated_and_cache_spawned",
                  defeated,
                  "routed=" + (tr != null && tr.sentryRouted()) + " alive=" + foe.isAlive() + " pouch=" + (pouch != null)
               );
               return null;
            }
         )
      );
      s.capture("field_waybill_camp", ANY, 0.3F);
      s.action("waybill_collect_at_loot_stand", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         Vec3 stand = SiteGround.near(HageQa.hage(player), SiteGround.anchor("bandit_camp", "loot_stand"), 4);
         travel(player, stand);
         DrillProp pouch = HageFieldEncounters.activeProp(player, "waybill");
         if (pouch != null) {
            pouch.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
         }

         HageQa.result(log, "waybill_banked_pre_offer", hasField(player, "waybill"), "flag=" + hasField(player, "waybill"));
         return null;
      }));
      this.travelToAnchor(s, "prowler", "f_sv", "prowler_tracks");
      this.waitForFoe(s, "prowler");
      s.action(
         "prowler_frame_and_half_hp_stays_fighting",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob foe = HageFieldEncounters.activeFoe(player, "prowler");
               boolean spawned = foe instanceof CloverBeast
                  && "hage_fence_prowler".equals(Combat.kitOf(foe))
                  && Math.abs(foe.getScale() - 1.14) < 0.02
                  && Math.abs(foe.getMaxHealth() - 98.0) < 0.1;
               HageQa.result(
                  log, "prowler_wolf_spawned", spawned, "scale=" + (foe == null ? 0.0F : foe.getScale()) + " hp=" + (foe == null ? 0.0F : foe.getMaxHealth())
               );
               if (foe != null) {
                  player.lookAt(Anchor.EYES, foe.getEyePosition());
                  Combat.strike(player, foe, Strike.hand(55.0, 0, 0.0));
                  boolean fightsOn = foe.isAlive()
                     && foe.getHealth() < foe.getMaxHealth() * 0.5F
                     && !hasField(player, "prowler")
                     && HageFieldEncounters.activeFoe(player, "prowler") == foe;
                  HageQa.result(
                     log, "prowler_no_low_hp_escape", fightsOn, "alive=" + foe.isAlive() + " hp=" + foe.getHealth() + " flag=" + hasField(player, "prowler")
                  );
               }

               return null;
            }
         )
      );
      s.capture("field_fence_prowler", ANY, 0.35F);
      s.action(
         "prowler_kill_to_win",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob foe = HageFieldEncounters.activeFoe(player, "prowler");
               if (foe != null) {
                  Combat.strike(player, foe, Strike.hand(100.0, 0, 0.0));
               }

               HageQa.result(
                  log,
                  "prowler_killed_and_banked",
                  (foe == null || !foe.isAlive()) && hasField(player, "prowler"),
                  "alive=" + (foe != null && foe.isAlive()) + " flag=" + hasField(player, "prowler")
               );
               return null;
            }
         )
      );
      this.travelToAnchor(s, "ridge", "rib_edge", "wolf_den");
      this.waitForFoe(s, "ridge");
      s.action(
         "ridge_verify_and_pickup_pack",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob foe = HageFieldEncounters.activeFoe(player, "ridge");
               DrillProp pack = HageFieldEncounters.activeProp(player, "ridge");
               boolean ok = foe instanceof CloverBeast && "hage_ridge_wolf".equals(Combat.kitOf(foe)) && Math.abs(foe.getScale() - 1.23) < 0.02 && pack != null;
               HageQa.result(log, "ridge_wolf_and_pack_spawned", ok, "scale=" + (foe == null ? 0.0F : foe.getScale()) + " pack=" + (pack != null));
               player.lookAt(Anchor.EYES, foe.getEyePosition());
               Vec3 packSpot = SiteGround.near(HageQa.hage(player), SiteGround.anchor("rib_edge", "dropped_pack"), 3);
               travel(player, packSpot);
               if (pack != null) {
                  pack.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
               }

               HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "ridge");
               HageQa.result(
                  log,
                  "ridge_pack_carried",
                  tr != null && tr.carryingPack() && pack != null && pack.carrier() == player,
                  "carrying=" + (tr != null && tr.carryingPack())
               );
               return null;
            }
         )
      );
      s.capture("field_ridge_pack", ANY, 0.3F);
      s.action("ridge_escape_to_trail", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         Vec3 escape = SiteGround.near(HageQa.hage(player), SiteGround.anchor("rib_edge", "escape_point"), 3);
         travel(player, escape);
         return null;
      }));
      s.waitFor("ridge_credited", ANY, 0.05F, 10.0F, mc -> serverBool(mc, player -> hasField(player, "ridge")));
      s.action("ridge_verify_credit", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageQa.result(log, "ridge_escape_banked", hasField(player, "ridge"), "flag=" + hasField(player, "ridge"));
         return null;
      }));
      this.travelToAnchor(s, "den_bobcat", "rib_forest", "boss_entry");
      this.waitForFoe(s, "den_bobcat");
      s.action(
         "bobcat_negative_kill_fails",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob cat = HageFieldEncounters.activeFoe(player, "den_bobcat");
               this.firstBobcatId = cat.getUUID();
               this.xpBeforeBobcatKill = QuestService.state(player).xpEarned;
               boolean ok = cat instanceof CloverBeast
                  && "hage_den_bobcat".equals(Combat.kitOf(cat))
                  && Math.abs(cat.getScale() - 1.04) < 0.02
                  && Math.abs(cat.getMaxHealth() - 108.0) < 0.1;
               HageQa.result(log, "bobcat_spawned", ok, "scale=" + cat.getScale() + " hp=" + cat.getMaxHealth());
               player.lookAt(Anchor.EYES, cat.getEyePosition());
               Combat.strike(player, cat, Strike.hand(150.0, 0, 0.0));
               boolean failed = !cat.isAlive() && !hasField(player, "den_bobcat") && QuestService.state(player).xpEarned == this.xpBeforeBobcatKill;
               HageQa.result(
                  log,
                  "bobcat_kill_negative_control",
                  failed,
                  "alive="
                     + cat.isAlive()
                     + " flag="
                     + hasField(player, "den_bobcat")
                     + " xpDelta="
                     + (QuestService.state(player).xpEarned - this.xpBeforeBobcatKill)
               );
               return null;
            }
         )
      );
      s.waitFor("bobcat_respawned", ANY, 0.1F, 25.0F, mc -> serverBool(mc, player -> {
         Mob cat = HageFieldEncounters.activeFoe(player, "den_bobcat");
         return cat != null && !cat.getUUID().equals(this.firstBobcatId);
      }));
      s.action("bobcat_approach_for_combat", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         Mob cat = HageFieldEncounters.activeFoe(player, "den_bobcat");
         Vec3 near = SiteGround.near(HageQa.hage(player), cat.position().add(3.5, 0.0, 0.0), 3);
         if (near != null) {
            travel(player, near);
         }

         player.lookAt(Anchor.EYES, cat.getEyePosition());
         player.setHealth(player.getMaxHealth());
         this.bobcatHitsBeforeRetreat = 0;
         this.bobcatInterceptsObserved = 0;
         this.lastBobcatHitTick = -100L;
         return null;
      }));
      s.capture("field_den_bobcat", ANY, 0.3F);
      s.waitFor("bobcat_two_retreats_intercepted", ANY, 0.05F, 55.0F, mc -> serverBool(mc, player -> {
         if (hasField(player, "den_bobcat")) {
            return true;
         } else {
            Mob cat = HageFieldEncounters.activeFoe(player, "den_bobcat");
            if (cat != null && cat.isAlive()) {
               player.setHealth(player.getMaxHealth());
               player.lookAt(Anchor.EYES, cat.getEyePosition());
               long now = player.level().getGameTime();
               double dist = player.distanceTo(cat);
               if (dist > 4.5) {
                  Vec3 step = SiteGround.near(HageQa.hage(player), cat.position().add(3.2, 0.0, 0.0), 3);
                  if (step != null) {
                     travel(player, step);
                  }
               }

               HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "den_bobcat");
               String opt = "";
               Action.Phase phase = null;
               if (cat instanceof CloverFighter f && f.brain() instanceof McBrain b) {
                  opt = b.kit().option();
                  phase = b.kit().actionPhase();
               }

               if (this.bobcatHitsBeforeRetreat == 0 && !"slink_off".equals(opt) && dist <= 4.5 && now - this.lastBobcatHitTick > 10L) {
                  this.bobcatHitsBeforeRetreat = 1;
                  this.lastBobcatHitTick = now;
                  Combat.strike(player, cat, Strike.hand(4.0, 0, 0.0));
               }

               if (tr != null && tr.bobcatRetreatOpen() && "slink_off".equals(opt) && phase == Action.Phase.ACTIVE && now - this.lastBobcatHitTick >= 8L) {
                  Vec3 close = SiteGround.near(HageQa.hage(player), cat.position().add(1.2, 0.0, 0.0), 2);
                  if (close != null) {
                     travel(player, close);
                  }

                  this.lastBobcatHitTick = now;
                  Combat.strike(player, cat, Strike.hand(5.0, 0, 0.0));
                  this.bobcatInterceptsObserved = Math.max(this.bobcatInterceptsObserved, tr.bobcatIntercepts());
                  if (tr.bobcatIntercepts() == 1 && !hasField(player, "den_bobcat")) {
                     Combat.strike(player, cat, Strike.hand(2.0, 0, 0.0));
                     this.bobcatInterceptsObserved = Math.max(this.bobcatInterceptsObserved, tr.bobcatIntercepts());
                  }
               }

               if (tr != null) {
                  this.bobcatInterceptsObserved = Math.max(this.bobcatInterceptsObserved, tr.bobcatIntercepts());
               }

               return hasField(player, "den_bobcat");
            } else {
               return false;
            }
         }
      }));
      s.action("bobcat_verify_alive_win", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "den_bobcat");
         int intercepts = tr != null ? Math.max(this.bobcatInterceptsObserved, tr.bobcatIntercepts()) : this.bobcatInterceptsObserved;
         boolean ok = hasField(player, "den_bobcat") && intercepts == 2;
         HageQa.result(log, "bobcat_two_retreats_alive_win", ok, "flag=" + hasField(player, "den_bobcat") + " intercepts=" + intercepts);
         return null;
      }));
      this.travelToAnchor(s, "matriarch", "skull", "boar_start");
      this.waitForFoe(s, "matriarch");
      s.action(
         "matriarch_frame_158x",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob boar = HageFieldEncounters.activeFoe(player, "matriarch");
               this.firstMatriarchId = boar.getUUID();
               String displayName = boar.getDisplayName().getString();
               boolean ok = boar instanceof CloverBeast
                  && "hage_rush_matriarch".equals(Combat.kitOf(boar))
                  && Math.abs(boar.getScale() - 1.58) < 0.02
                  && boar.getBbWidth() > 2.0
                  && boar.getBbHeight() > 2.2
                  && Math.abs(boar.getMaxHealth() - 185.0) < 0.1
                  && "Demon Skull Razorback".equals(displayName)
                  && !displayName.contains("-");
               HageQa.result(
                  log,
                  "matriarch_spawned_158x",
                  ok,
                  "name=" + displayName + " scale=" + boar.getScale() + " hp=" + boar.getMaxHealth() + " box=" + boar.getBbWidth() + "x" + boar.getBbHeight()
               );
               player.lookAt(Anchor.EYES, boar.getEyePosition());
               Combat.strike(player, boar, Strike.hand(5.0, 0, 0.0));
               return null;
            }
         )
      );
      s.capture("field_rush_matriarch", ANY, 0.3F);
      s.action(
         "matriarch_negative_kill_without_counter",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob boar = HageFieldEncounters.activeFoe(player, "matriarch");
               Combat.strike(player, boar, Strike.hand(200.0, 0, 0.0));
               HageQa.result(
                  log,
                  "matriarch_bypass_negative_control",
                  !boar.isAlive() && !hasField(player, "matriarch"),
                  "alive=" + boar.isAlive() + " flag=" + hasField(player, "matriarch")
               );
               return null;
            }
         )
      );
      s.waitFor("matriarch_respawned", ANY, 0.1F, 25.0F, mc -> serverBool(mc, player -> {
         Mob boar = HageFieldEncounters.activeFoe(player, "matriarch");
         return boar != null && !boar.getUUID().equals(this.firstMatriarchId);
      }));
      s.action("matriarch_engage_for_charge", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         Mob boar = HageFieldEncounters.activeFoe(player, "matriarch");
         Vec3 bait = SiteGround.near(HageQa.hage(player), boar.position().add(-7.5, 0.0, 0.0), 3);
         if (bait != null) {
            travel(player, bait);
         }

         player.setHealth(player.getMaxHealth());
         this.lastTellSeen = -1L;
         this.steppedClear = false;
         return null;
      }));
      s.waitFor("matriarch_charge_counter_and_defeat", ANY, 0.05F, 55.0F, mc -> serverBool(mc, player -> {
         if (hasField(player, "matriarch")) {
            return true;
         } else {
            Mob boar = HageFieldEncounters.activeFoe(player, "matriarch");
            if (boar != null && boar.isAlive()) {
               player.setHealth(player.getMaxHealth());
               player.lookAt(Anchor.EYES, boar.getEyePosition());
               HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "matriarch");
               if (tr != null && tr.punished()) {
                  Vec3 close = SiteGround.near(HageQa.hage(player), boar.position().add(2.0, 0.0, 0.0), 3);
                  if (close != null) {
                     travel(player, close);
                  }

                  Combat.strike(player, boar, Strike.hand(200.0, 0, 0.0));
                  return hasField(player, "matriarch");
               } else {
                  String opt = "";
                  Action.Phase phase = null;
                  if (boar instanceof CloverFighter f && f.brain() instanceof McBrain b) {
                     opt = b.kit().option();
                     phase = b.kit().actionPhase();
                  }

                  TellPayload tell = Tells.active(boar);
                  if (tell != null && opt.contains("charge") && tell.startTick() != this.lastTellSeen && tell.shape().hits(player.getBoundingBox())) {
                     this.lastTellSeen = tell.startTick();
                     this.steppedClear = true;
                     double yawRad = Math.toRadians(tell.shape().yaw());
                     Vec3 side = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad)).scale(4.0);
                     Vec3 dodge = SiteGround.near(HageQa.hage(player), player.position().add(side), 3);
                     if (dodge != null) {
                        travel(player, dodge);
                     }
                  } else if (this.steppedClear && (opt.contains("charge") && phase == Action.Phase.RECOVERY || opt.isEmpty() && phase == null)) {
                     Vec3 close = SiteGround.near(HageQa.hage(player), boar.position().add(1.8, 0.0, 0.0), 3);
                     if (close != null) {
                        travel(player, close);
                     }

                     Combat.strike(player, boar, Strike.hand(10.0, 0, 0.0));
                     if (tr == null || !tr.punished()) {
                        this.steppedClear = false;
                     }
                  } else if (!this.steppedClear && (player.distanceTo(boar) < 5.0 || player.distanceTo(boar) > 10.0)) {
                     Vec3 bait = SiteGround.near(HageQa.hage(player), boar.position().add(-7.5, 0.0, 0.0), 3);
                     if (bait != null) {
                        travel(player, bait);
                     }
                  }

                  return false;
               }
            } else {
               return false;
            }
         }
      }));
      s.action("matriarch_verify_win", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageQa.result(log, "matriarch_counter_then_defeat_win", hasField(player, "matriarch"), "flag=" + hasField(player, "matriarch"));
         return null;
      }));
      s.action("runner_accept_step", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         QuestQa.start(player, "prelude/may_mark");
         QuestQa.step(player, "prelude/may_mark");
         travelToGround(player, "tower_road", "lane_start");
         this.lastTellSeen = -1L;
         this.lastDodgeTick = -100L;
         return null;
      }));
      this.waitForFoe(s, "runner");
      s.action("runner_frame_caster", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         Mob mage = HageFieldEncounters.activeFoe(player, "runner");
         if (mage != null) {
            player.lookAt(Anchor.EYES, mage.getEyePosition());
         }

         return null;
      }));
      s.capture("field_tower_runner", ANY, 0.3F);
      s.waitFor("runner_evade_two_embers_stays_alive", ANY, 0.05F, 35.0F, mc -> serverBool(mc, player -> {
         Mob mage = HageFieldEncounters.activeFoe(player, "runner");
         HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "runner");
         if (mage != null && mage.isAlive()) {
            if (tr != null && tr.streak() >= 2) {
               return true;
            } else {
               long now = player.level().getGameTime();
               player.setHealth(player.getMaxHealth());
               player.lookAt(Anchor.EYES, mage.getEyePosition());
               TellPayload tell = Tells.active(mage);
               if (tell != null && tell.startTick() != this.lastTellSeen && tell.shape().hits(player.getBoundingBox())) {
                  this.lastTellSeen = tell.startTick();
                  this.lastDodgeTick = now;
                  double yawRad = Math.toRadians(tell.shape().yaw());
                  Vec3 side = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad)).scale(3.0);
                  Vec3 dodge = SiteGround.near(HageQa.hage(player), player.position().add(side), 3);
                  if (dodge != null) {
                     travel(player, dodge);
                  }
               } else if (tell == null && now - this.lastDodgeTick >= 30L) {
                  Vec3 bait = SiteGround.near(HageQa.hage(player), mage.position().add(5.5, 0.0, 0.0), 3);
                  if (bait != null && player.position().distanceTo(bait) > 2.0) {
                     travel(player, bait);
                  }
               }

               return false;
            }
         } else {
            return true;
         }
      }));
      s.action(
         "runner_verify_stays_then_defeat",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob mage = HageFieldEncounters.activeFoe(player, "runner");
               HageFieldRules.Tracker tr = HageFieldEncounters.tracker(player, "runner");
               boolean stayed = mage != null && mage.isAlive() && !hasField(player, "runner") && tr != null && tr.streak() >= 2;
               HageQa.result(
                  log,
                  "runner_stays_alive_after_two_dodges",
                  stayed,
                  "alive=" + (mage != null && mage.isAlive()) + " streak=" + (tr == null ? 0 : tr.streak()) + " flag=" + hasField(player, "runner")
               );
               if (mage != null && mage.isAlive()) {
                  Combat.strike(player, mage, Strike.hand(500.0, 0, 0.0));
               }

               HageQa.result(log, "runner_defeat_completes_quest", hasField(player, "runner"), "flag=" + hasField(player, "runner"));
               return null;
            }
         )
      );
      s.action("footwork_accept_step", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         QuestQa.start(player, "prelude/may_first_to_yield");
         QuestQa.step(player, "prelude/may_first_to_yield");
         travelToGround(player, "square", "player");
         return null;
      }));
      this.waitForFoe(s, "footwork");
      s.action(
         "footwork_runs_to_1_hp_knockdown",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob asta = HageFieldEncounters.activeFoe(player, "footwork");
               double yield = Spars.yieldFraction(asta);
               Combat.strike(player, asta, Strike.hand(asta.getMaxHealth() * 0.5F, 0, 0.0));
               boolean keepsFighting = asta.isAlive() && !hasField(player, "footwork") && !Combat.claimOf(asta).over();
               HageQa.result(
                  log,
                  "footwork_no_early_end_at_half_hp",
                  keepsFighting && yield == 0.0,
                  "yield=" + yield + " hp=" + asta.getHealth() + "/" + asta.getMaxHealth() + " flag=" + hasField(player, "footwork")
               );
               Combat.strike(player, asta, Strike.hand(500.0, 0, 0.0));
               HageQa.result(
                  log,
                  "footwork_asta_knocked_down_at_1_hp",
                  asta.isAlive() && Math.abs(asta.getHealth() - 1.0F) < 0.05F && Combat.claimOf(asta).over(),
                  "hp=" + asta.getHealth() + "/" + asta.getMaxHealth() + " over=" + Combat.claimOf(asta).over()
               );
               return null;
            }
         )
      );
      s.waitFor("footwork_credited", ANY, 0.05F, 10.0F, mc -> serverBool(mc, player -> hasField(player, "footwork")));
      s.action("footwork_verify_win", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageQa.result(log, "footwork_asta_1_hp_win", hasField(player, "footwork"), "flag=" + hasField(player, "footwork"));
         return null;
      }));
      s.action("wind_spar_accept_step", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         QuestQa.month(player, "july");
         QuestQa.start(player, "prelude/jul_yuno_practice");
         QuestQa.step(player, "prelude/jul_yuno_practice");
         travelToGround(player, "yard", "gate");
         return null;
      }));
      this.waitForFoe(s, "wind_spar");
      s.action(
         "wind_spar_runs_to_1_hp_knockdown",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               Mob yuno = HageFieldEncounters.activeFoe(player, "wind_spar");
               double yield = Spars.yieldFraction(yuno);
               Combat.strike(player, yuno, Strike.hand(yuno.getMaxHealth() * 0.5F, 0, 0.0));
               boolean keepsFighting = yuno.isAlive() && !hasField(player, "wind_spar") && !Combat.claimOf(yuno).over();
               HageQa.result(
                  log,
                  "wind_spar_no_early_end_at_half_hp",
                  keepsFighting && yield == 0.0,
                  "yield=" + yield + " hp=" + yuno.getHealth() + "/" + yuno.getMaxHealth() + " flag=" + hasField(player, "wind_spar")
               );
               Combat.strike(player, yuno, Strike.hand(500.0, 0, 0.0));
               HageQa.result(
                  log,
                  "wind_spar_yuno_clamped_at_1_hp",
                  yuno.isAlive() && Math.abs(yuno.getHealth() - 1.0F) < 0.05F && Combat.claimOf(yuno).over(),
                  "hp=" + yuno.getHealth() + "/" + yuno.getMaxHealth() + " over=" + Combat.claimOf(yuno).over()
               );
               return null;
            }
         )
      );
      s.waitFor("wind_spar_credited", ANY, 0.05F, 10.0F, mc -> serverBool(mc, player -> hasField(player, "wind_spar")));
      s.action("wind_spar_verify_win", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageQa.result(log, "wind_spar_yuno_1_hp_win", hasField(player, "wind_spar"), "flag=" + hasField(player, "wind_spar"));
         return null;
      }));
      s.action(
         "verify_all_eight_persist_after_reload",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               QuestQa.load(player, null);
               boolean allEight = true;

               for (String deed : HageFieldRules.SPECS.keySet()) {
                  allEight &= hasField(player, deed);
               }

               HageQa.result(
                  log, "all_8_field_deeds_persisted", allEight, "flags=" + HageFieldRules.SPECS.keySet().stream().filter(d -> hasField(player, d)).toList()
               );
               player.level().getServer().setDifficulty(this.savedDifficulty, true);
               return null;
            }
         )
      );
      s.done(ANY, 0.1F);
   }

   private void travelToAnchor(ClientAudit.Script s, String name, String place, String anchor) {
      s.action("travel_" + name, ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         travelToGround(player, place, anchor);
         return null;
      }));
   }

   private static void travelToGround(ServerPlayer player, String place, String anchor) {
      Vec3 raw = SiteGround.anchor(place, anchor);
      ServerLevel hage = HageQa.hage(player);
      hage.getChunkAt(BlockPos.containing(raw));
      Vec3 safe = SiteGround.near(hage, raw, 4);
      travel(player, safe != null ? safe : raw);
   }

   private void waitForFoe(ClientAudit.Script s, String deed) {
      s.waitFor("spawn_" + deed, ANY, 0.05F, 20.0F, mc -> serverBool(mc, player -> HageFieldEncounters.activeFoe(player, deed) != null));
   }

   private static boolean hasField(ServerPlayer player, String deed) {
      return QuestService.state(player).flags.getOrDefault("hage.field." + deed, false);
   }

   private static void travel(ServerPlayer player, Vec3 point) {
      ServerLevel hage = HageQa.hage(player);
      hage.getChunkAt(BlockPos.containing(point));
      player.teleportTo(hage, point.x, point.y, point.z, Set.of(), player.getYRot(), player.getXRot(), true);
      player.fallDistance = 0.0;
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
