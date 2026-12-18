package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.FighterKits;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DynamicEncounterDialogue;
import com.blockclover.quest.site.DynamicEncounterDirector;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.quest.site.DynamicEncounterSave;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jspecify.annotations.Nullable;

public final class DynamicEncountersScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   private static final String D = "blockclover.dynamic.";
   private static final BlockPos CART = new BlockPos(-194, 72, -4);
   private static final BlockPos CRATE = new BlockPos(-156, 75, 141);
   private final List<QuestState.Notice> notices = new ArrayList<>();
   private final List<QuestState.Notice> allNotices = new ArrayList<>();
   private final QuestClientModel.Listener listener = new QuestClientModel.Listener() {
      {
         Objects.requireNonNull(DynamicEncountersScenario.this);
      }

      @Override
      public void notice(QuestState.Notice notice) {
         DynamicEncountersScenario.this.notices.add(notice);
         DynamicEncountersScenario.this.allNotices.add(notice);
      }
   };
   private static final Pattern OVER = Pattern.compile("lapsed|event_over|\\b(event|encounter|it) (is )?over\\b|\\b(ended|expired)\\b", 2);
   private final Map<Entity, Boolean> watched = new IdentityHashMap<>();
   private int removedInView;
   @Nullable
   private Vec3 driverStart;
   private final Map<String, Integer> ids = new HashMap<>();
   private final Map<String, Double> spawnDist = new HashMap<>();
   private CameraType savedCamera;
   private String savedQuests;
   @Nullable
   private Difficulty savedDifficulty;

   @Override
   public String description() {
      return "Dynamic encounters v2: real steps, once only, persistence through death and unload, chase, authored sites, guide";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.command("daytime", ANY, 0.05F, "execute in blockclover:hage run time set 3500");
      NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> this.restoreDifficulty(e.getServer()));
      s.action("setup", ANY, 0.05F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         QuestClientModel.listen(this.listener);
         HageQa.onServer(mc, p -> {
            this.savedDifficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            HageQa.result(log, "difficulty_normal", p.level().getDifficulty() == Difficulty.NORMAL, "was " + this.savedDifficulty);
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            HageQa.hage(p).getGameRules().set(GameRules.SPAWN_MOBS, false, HageQa.hage(p).getServer());
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            CloverStats.setLevel(p, 6);
            QuestQa.month(p, "may");
            QuestState st = QuestService.state(p);
            st.flags.put("prelude.m4.done", true);
            st.flags.put("prelude.m7.done", true);
            QuestService.saveSiteState(p);
            DynamicEncounterDirector.reset(p);
            DynamicEncounterDirector.setMode(p, DynamicEncounterRules.Mode.OFF);
            shield(p);
            return null;
         });
      });
      this.arrive(s, "w", -194.5, -27.5, 0.0F);
      server(s, "w_trigger", (p, log) -> this.trigger(p, log, "approach_grain_cart", "encounter_broken_cart"));
      s.waitFor("w_carter_waits", ANY, 0.1F, 10.0F, mc -> this.npcId(mc, "w_carter"));
      server(s, "w_near_keeps_offer", (p, log) -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterRules.Open open = DynamicEncounterSave.get(p).open();
         HageQa.result(log, "w_offer_stays_within_distance", open != null && open.step() == -1, "open=" + open);
      });
      this.arrive(s, "w_away", -130.5, 102.5, 90.0F);
      server(
         s,
         "w_withdrawn",
         (p, log) -> {
            DynamicEncounterDirector.pollForQa(p);
            DynamicEncounterRules.Save save = DynamicEncounterSave.get(p);
            DynamicEncounterRules.Site lane = DynamicEncounterRules.findSite(DynamicEncounterRules.roster(), "encounter_broken_cart");
            double d = Math.hypot(p.getX() - lane.x(), p.getZ() - lane.z());
            Entity carter = p.level().getEntity(this.ids.get("w_carter"));
            boolean ok = save.open() == null
               && !save.flag(DynamicEncounterRules.startedFlag("approach_grain_cart"))
               && snap(p) == null
               && (carter == null || carter.isRemoved())
               && d > DynamicEncounterRules.roster().config().offerWithdrawDistance();
            HageQa.result(
               log,
               "w_ignored_offer_withdrawn_past_distance",
               ok,
               "dist=" + Math.round(d) + " at=" + p.blockPosition() + " open=" + save.open() + " carterGone=" + (carter == null || carter.isRemoved())
            );
            Map<String, Boolean> flags = new HashMap<>(QuestService.flags(p));

            for (String f : save.flags()) {
               flags.put(f, true);
            }

            String fired = null;

            for (int ix = 1; ix <= 200 && fired == null; ix++) {
               DynamicEncounterRules.EvalContext ctx = new DynamicEncounterRules.EvalContext(
                  p.getX(), p.getZ(), p.getYRot(), 6, 10, DynamicEncounterRules.Mode.NORMAL, false, save.open() != null, 50000L, -1L, 0L, flags
               );
               DynamicEncounterRules.RollResult roll = DynamicEncounterRules.tryRoll(DynamicEncounterRules.roster(), ctx, 4242, ix);
               if (roll.encounter() != null) {
                  fired = roll.encounter().id();
               }
            }

            HageQa.result(log, "w_roll_fires_after_withdraw", fired != null, "fired=" + fired);
         }
      );
      s.waitFor(
         "w_guide_cleared",
         ANY,
         0.1F,
         10.0F,
         mc -> !QuestClientModel.waypoint().shown()
            || QuestClientModel.view().tracker() == null
            || !"blockclover.dynamic.common.offer".equals(QuestClientModel.view().tracker().text())
      );
      this.arrive(s, "a", -194.5, -27.5, 0.0F);
      server(s, "a_trigger", (p, log) -> this.trigger(p, log, "approach_grain_cart", "encounter_broken_cart"));
      server(s, "a_carter_at_merchant_spot", (p, log) -> {
         DynamicEncounterDirector.Snapshot sn = snap(p);
         double d = sn != null && sn.npc() != null ? Math.hypot(sn.npc().getX() - -191.5, sn.npc().getZ() - -2.5) : 99.0;
         HageQa.result(log, "a_carter_waits_at_merchant_spot", d <= 2.5, "dist=" + Math.round(d * 10.0) / 10.0);
      });
      s.waitFor("a_carter_waits", ANY, 0.1F, 10.0F, mc -> this.npcId(mc, "carter"));
      s.waitFor("a_client_sees_carter", ANY, 0.1F, 10.0F, mc -> mc.level != null && mc.level.getEntity(this.ids.get("carter")) != null);
      server(
         s,
         "a_talk_to_carter",
         (p, log) -> {
            CloverPerson npc = snap(p).npc();
            DynamicEncountersScenario.CloverPersonRef.talk(p, npc);
            log.log(
               "talk: npc="
                  + npc.getId()
                  + " silent="
                  + npc.isSilent()
                  + " id="
                  + npc.npcId()
                  + " dist="
                  + p.distanceTo(npc)
                  + " dialogueOpen="
                  + DynamicEncounterDialogue.open(p)
                  + " questDialogue="
                  + QuestService.dialogueOpen(p)
            );
         }
      );
      s.waitFor("a_offer_open", ANY, 0.05F, 10.0F, mc -> dialogueIs("blockclover.dynamic.approach_grain_cart.prompt"));
      s.capture("dyn_carter_offer", ANY, 0.3F);
      s.action("a_accept", ANY, 0.1F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box == null) {
            throw new IllegalStateException("offer box missing");
         } else {
            String prompt = I18n.get(box.text(), new Object[0]);
            HageQa.result(log, "a_offer_two_choices_no_hyphen", box.replies().size() == 2 && !HYPHEN.matcher(prompt).find(), prompt);
            QuestClientModel.reply(box.replies().get(0).index());
         }
      });
      s.waitFor("a_ack", ANY, 0.1F, 10.0F, mc -> dialogueIs("blockclover.dynamic.approach_grain_cart.accepted_ack"));
      server(s, "a_accept_does_not_complete", (p, log) -> {
         DynamicEncounterRules.Open open = DynamicEncounterSave.get(p).open();
         boolean done = DynamicEncounterSave.get(p).flag(DynamicEncounterRules.doneFlag("approach_grain_cart"));
         HageQa.result(log, "a_accept_does_not_complete", open != null && open.step() == 0 && !done, "open=" + open + " done=" + done);
      });
      closeDialogue(s, "a_ack");
      s.waitFor("a_sacks_spilled", ANY, 0.1F, 10.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = snap(p);
         return sn.open() != null && sn.open().step() == 0 && sn.props().keySet().containsAll(List.of("sack:0", "sack:1", "sack:2"));
      }));
      server(
         s,
         "a_no_cart_stand_in",
         (p, log) -> HageQa.result(
            log, "a_no_spawned_cart_stand_in", snap(p).props().keySet().stream().noneMatch(k -> k.startsWith("cart:")), "props=" + snap(p).props().keySet()
         )
      );
      server(s, "a_sack_kinds", (p, log) -> {
         for (int ix = 0; ix < 3; ix++) {
            kindIs(p, log, "a_sack_" + ix, "sack:" + ix, DrillProp.Kind.GRAIN_SACK);
         }

         standByBlock(p, CART, 6.5);
      });
      s.capture("dyn_carter_sacks_at_cart", ANY, 0.8F);
      guideCheck(s, "a_guide_sacks", "prop", "blockclover.dynamic.approach_grain_cart.step.sacks");

      for (int i = 0; i < 3; i++) {
         usePropStep(s, "a_sack_" + i, "sack:" + i);
      }

      s.waitFor("a_sacks_done", ANY, 0.1F, 8.0F, mc -> stepIs(mc, 1));
      s.waitFor("a_pin_shown", ANY, 0.1F, 8.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         return snap(p).props().containsKey("pin:0");
      }));
      server(s, "a_pin_kind", (p, log) -> {
         kindIs(p, log, "a_pin", "pin:0", DrillProp.Kind.WHEEL_PIN);
         standBy(p, snap(p).props().get("pin:0"), 3.0);
      });
      s.capture("dyn_carter_pin_by_cart", ANY, 0.8F);
      guideCheck(s, "a_guide_pin", "prop", "blockclover.dynamic.approach_grain_cart.step.pin");
      usePropStep(s, "a_pin", "pin:0");
      s.waitFor("a_pin_done", ANY, 0.1F, 8.0F, mc -> stepIs(mc, 2));
      guideCheck(s, "a_guide_wheel", "prop", "blockclover.dynamic.approach_grain_cart.step.wheel");
      server(
         s,
         "a_wheel_guide_on_cart",
         (p, log) -> {
            DynamicEncounterRules.Guide g = snap(p).guide();
            HageQa.result(
               log,
               "a_wheel_waypoint_on_real_cart",
               Math.floor(g.x()) == CART.getX() && Math.floor(g.z()) == CART.getZ(),
               "guide=" + g.x() + "," + g.y() + "," + g.z()
            );
         }
      );
      useBlockStep(s, "a_cart_hold", CART, "blockclover:broken_road_cart");
      s.capture("dyn_broken_cart_site", ANY, 0.4F);
      server(s, "a_hold_not_instant", (p, log) -> HageQa.result(log, "a_hold_not_instant", snap(p).open().step() == 2, "step=" + snap(p).open().step()));
      s.waitForTicks("a_hold_done", ANY, 0.1F, 120, 20.0F, mc -> stepIs(mc, 3));
      blockStays(s, "a_cart", CART, "blockclover:broken_road_cart");
      guideCheck(s, "a_guide_report", "npc", "blockclover.dynamic.approach_grain_cart.step.report");
      this.report(s, "a", "approach_grain_cart", "blockclover.dynamic.approach_grain_cart.thanks");
      this.arrive(s, "b", -158.5, 116.5, 0.0F);
      server(s, "b_trigger", (p, log) -> this.trigger(p, log, "approach_lost_parcel", "encounter_boar_road"));
      server(s, "b_peddler_at_farmer_spot", (p, log) -> {
         DynamicEncounterDirector.Snapshot sn = snap(p);
         double d = sn != null && sn.npc() != null ? Math.hypot(sn.npc().getX() - -157.5, sn.npc().getZ() - 139.5) : 99.0;
         HageQa.result(log, "b_peddler_waits_at_farmer_spot", d <= 2.5, "dist=" + Math.round(d * 10.0) / 10.0);
         String look = sn != null && sn.npc() != null ? sn.npc().look() : null;
         HageQa.result(log, "b_peddler_wears_elderly_peddler_look", "elderly_peddler".equals(look), "look=" + look);
      });
      s.waitFor("b_peddler_waits", ANY, 0.1F, 10.0F, mc -> this.npcId(mc, "peddler"));
      s.waitFor("b_client_sees_peddler", ANY, 0.1F, 10.0F, mc -> mc.level != null && mc.level.getEntity(this.ids.get("peddler")) != null);
      server(s, "b_talk", (p, log) -> DynamicEncountersScenario.CloverPersonRef.talk(p, snap(p).npc()));
      s.waitFor("b_offer_open", ANY, 0.05F, 10.0F, mc -> dialogueIs("blockclover.dynamic.approach_lost_parcel.prompt"));
      s.action("b_accept", ANY, 0.1F, (mc, log) -> QuestClientModel.reply(QuestClientModel.dialogue().replies().get(0).index()));
      s.waitFor("b_ack", ANY, 0.1F, 10.0F, mc -> dialogueIs("blockclover.dynamic.approach_lost_parcel.accepted_ack"));
      closeDialogue(s, "b_ack");
      s.waitFor("b_boar_at_site", ANY, 0.1F, 10.0F, mc -> this.spawnedAt(mc, "b_boar", "encounter_boar_road", 1) && server(mc, p -> snap(p).open().step() == 0));
      s.waitForTicks("b_boar_targets_player", ANY, 0.1F, 400, 30.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         return !snap(p).enemies().isEmpty() && p.getUUID().equals(FighterKits.targetId(snap(p).enemies().get(0)));
      }));
      this.spawnResult(s, "b_boar");
      guideCheck(s, "b_guide_boar", "enemies", "blockclover.dynamic.approach_lost_parcel.step.boar");
      server(s, "b_walk_away", (p, log) -> travel(p, -136.5, 139.5, -90.0F));
      s.waitForTicks("b_boar_chases", ANY, 0.1F, 200, 30.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.Snapshot sn = snap(p);
         if (sn.enemies().isEmpty()) {
            return false;
         } else {
            Mob boar = sn.enemies().get(0);
            return p.getUUID().equals(FighterKits.targetId(boar)) && distToSite(boar, "encounter_boar_road") > 8.0;
         }
      }));
      server(s, "b_kill_player", (p, log) -> p.hurtServer(p.level(), p.damageSources().genericKill(), Float.MAX_VALUE));
      s.waitFor("b_death_screen", ANY, 0.1F, 10.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      server(
         s,
         "b_death_keeps_encounter",
         (p, log) -> {
            DynamicEncounterDirector.Snapshot sn = snap(p);
            boolean ok = sn.open() != null
               && sn.open().id().equals("approach_lost_parcel")
               && sn.open().step() == 0
               && sn.enemies().size() == 1
               && !sn.enemies().get(0).isRemoved()
               && sn.returning() == 1;
            HageQa.result(log, "b_death_keeps_encounter_and_boar", ok, "open=" + sn.open() + " enemies=" + sn.enemies().size() + " returning=" + sn.returning());
         }
      );
      s.action("b_respawn", DeathScreen.class, 1.0F, (mc, log) -> mc.player.respawn());
      s.waitFor("b_respawned", ANY, 0.2F, 20.0F, mc -> mc.player != null && mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen));
      server(s, "b_walk_back", (p, log) -> {
         shield(p);
         travel(p, -150.5, 139.5, 90.0F);
      });
      s.waitFor("b_ticking_again", ANY, 0.2F, 20.0F, mc -> server(mc, p -> ticking(p, 28)));
      s.waitForTicks("b_boar_reengages", ANY, 0.1F, 200, 30.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = snap(p);
         return sn.open() != null && sn.enemies().size() == 1 && sn.returning() == 0 && p.getUUID().equals(FighterKits.targetId(sn.enemies().get(0)));
      }));
      server(s, "b_reengage_result", (p, log) -> HageQa.result(log, "b_boar_reengages_after_respawn", true, "step=" + snap(p).open().step()));
      server(s, "b_defeat_boar", (p, log) -> defeatAll(p));
      s.waitFor("b_parcel_step", ANY, 0.1F, 8.0F, mc -> stepIs(mc, 1));
      guideCheck(s, "b_guide_parcel", "prop", "blockclover.dynamic.approach_lost_parcel.step.parcel");
      server(
         s,
         "b_parcel_guide_by_crate",
         (p, log) -> {
            DynamicEncounterRules.Guide g = snap(p).guide();
            DrillProp parcel = snap(p).props().get("parcel:0");
            HageQa.result(
               log,
               "b_parcel_waypoint_on_parcel_by_crate",
               parcel != null && Math.floor(g.x()) == CRATE.getX() && Math.floor(g.z()) == CRATE.getZ() - 1,
               "guide=" + g.x() + "," + g.y() + "," + g.z() + " props=" + snap(p).props().keySet()
            );
            kindIs(p, log, "b_parcel", "parcel:0", DrillProp.Kind.WRAPPED_PARCEL);
            String found = BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(CRATE).getBlock()).toString();
            HageQa.result(log, "b_real_crate_present", "blockclover:spilled_parcel_crate".equals(found), "found " + found);
            standByBlock(p, CRATE, 4.5);
         }
      );
      s.capture("dyn_parcel_by_crate", ANY, 0.8F);
      server(s, "b_crate_counts_nothing", (p, log) -> {
         standByBlock(p, CRATE, 2.2);
         DynamicEncounterDirector.pollForQa(p);
      });
      s.action(
         "b_click_crate",
         ANY,
         0.2F,
         (mc, log) -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(CRATE), Direction.UP, CRATE, false))
      );
      server(
         s,
         "b_crate_not_the_pickup",
         (p, log) -> HageQa.result(log, "b_crate_block_is_not_the_pickup", snap(p).open().step() == 1, "step=" + snap(p).open().step())
      );
      usePropStep(s, "b_parcel", "parcel:0");
      s.waitFor("b_parcel_taken", ANY, 0.1F, 8.0F, mc -> stepIs(mc, 2));
      blockStays(s, "b_crate", CRATE, "blockclover:spilled_parcel_crate");
      guideCheck(s, "b_guide_report", "npc", "blockclover.dynamic.approach_lost_parcel.step.report");
      this.report(s, "b", "approach_lost_parcel", "blockclover.dynamic.approach_lost_parcel.thanks");
      server(
         s,
         "c_once_only",
         (p, log) -> {
            boolean carter = DynamicEncounterDirector.forceTrigger(p, "approach_grain_cart");
            boolean parcel = DynamicEncounterDirector.forceTrigger(p, "approach_lost_parcel");
            DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
            Map<String, Boolean> flags = new HashMap<>(QuestService.flags(p));

            for (String f : DynamicEncounterSave.get(p).flags()) {
               flags.put(f, true);
            }

            int refired = 0;

            for (int ix = 1; ix <= 200; ix++) {
               DynamicEncounterRules.EvalContext ctx = new DynamicEncounterRules.EvalContext(
                  -194.0, -33.0, 0.0, 6, 10, DynamicEncounterRules.Mode.NORMAL, false, false, 50000L, -1L, 0L, flags
               );
               DynamicEncounterRules.RollResult roll = DynamicEncounterRules.tryRoll(roster, ctx, 4242, ix);
               if (roll.encounter() != null && roll.encounter().id().startsWith("approach_")) {
                  refired++;
               }
            }

            HageQa.result(
               log,
               "c_done_encounters_never_refire",
               !carter && !parcel && refired == 0,
               "forceCarter=" + carter + " forceParcel=" + parcel + " refiredRolls=" + refired
            );
         }
      );
      this.arrive(s, "d", -303.5, 9.5, 90.0F);
      server(s, "d_trigger", (p, log) -> this.trigger(p, log, "event_cart_looters", "encounter_skull_mouth_approach"));
      s.waitFor(
         "d_looters_spawned",
         ANY,
         0.1F,
         10.0F,
         mc -> this.spawnedAt(mc, "d_looters", "encounter_skull_mouth_approach", 2)
            && server(mc, p -> snap(p).npc() != null && snap(p).props().containsKey("cart:0"))
      );
      this.spawnResult(s, "d_looters");
      server(s, "d_looters_target", (p, log) -> {
         DynamicEncounterDirector.Snapshot sn = snap(p);
         boolean targeted = sn.enemies().stream().allMatch(m -> p.getUUID().equals(FighterKits.targetId(m)));
         HageQa.result(log, "d_looters_spawn_with_target", targeted, "enemies=" + sn.enemies().size());
      });
      guideCheck(s, "d_guide_looters", "enemies", "blockclover.dynamic.event_cart_looters.step.looters");
      server(s, "d_cart_kind", (p, log) -> {
         kindIs(p, log, "d_cart", "cart:0", DrillProp.Kind.BROKEN_CART);
         standBy(p, snap(p).props().get("cart:0"), 5.0);
      });
      s.capture("dyn_looters_cart", ANY, 0.6F);
      server(s, "d_run", (p, log) -> travel(p, -298.5, 9.5, 90.0F));
      s.waitForTicks(
         "d_looters_chase",
         ANY,
         0.1F,
         200,
         30.0F,
         mc -> server(
            mc,
            p -> {
               DynamicEncounterDirector.Snapshot sn = snap(p);
               return sn.enemies().size() == 2
                  && sn.enemies().stream().allMatch(m -> distToSite(m, "encounter_skull_mouth_approach") > 8.0 && p.getUUID().equals(FighterKits.targetId(m)));
            }
         )
      );
      server(s, "d_defeat_one", (p, log) -> {
         Mob m = snap(p).enemies().get(0);
         m.hurtServer(p.level(), p.damageSources().playerAttack(p), m.getMaxHealth() + 100.0F);
      });
      s.waitFor("d_one_down", ANY, 0.1F, 8.0F, mc -> server(mc, p -> snap(p).open().defeated() == 1));
      server(
         s,
         "d_unload",
         (p, log) -> {
            List<Mob> before = snap(p).enemies();
            DynamicEncounterDirector.releaseForQa(p);
            HageQa.result(
               log,
               "d_unload_discards_scene_keeps_save",
               before.stream().allMatch(Entity::isRemoved) && snap(p).enemies().isEmpty() && DynamicEncounterSave.get(p).open().defeated() == 1,
               "before=" + before.size()
            );
         }
      );
      s.waitFor("d_restored", ANY, 0.2F, 8.0F, mc -> this.spawnedAt(mc, "d_restored", "encounter_skull_mouth_approach", 1));
      this.spawnResult(s, "d_restored");
      server(
         s,
         "d_restore_result",
         (p, log) -> {
            DynamicEncounterDirector.Snapshot sn = snap(p);
            HageQa.result(
               log,
               "d_restore_spawns_only_missing",
               sn.enemies().size() == 1 && sn.open().defeated() == 1 && sn.npc() != null,
               "enemies=" + sn.enemies().size() + " defeated=" + sn.open().defeated()
            );
         }
      );
      server(s, "d_defeat_last", (p, log) -> defeatAll(p));
      s.waitFor("d_report_step", ANY, 0.1F, 8.0F, mc -> stepIs(mc, 1));
      guideCheck(s, "d_guide_driver", "npc", "blockclover.dynamic.event_cart_looters.step.driver");
      this.report(s, "d", "event_cart_looters", "blockclover.dynamic.event_cart_looters.thanks");
      server(
         s,
         "x_exit_start",
         (p, log) -> {
            List<DynamicEncounterDirector.LeftoverView> left = DynamicEncounterDirector.leftoversForQa(p);
            Entity driver = left.stream()
               .filter(DynamicEncounterDirector.LeftoverView::npc)
               .map(DynamicEncounterDirector.LeftoverView::entity)
               .findFirst()
               .orElse(null);
            Entity cart = left.stream()
               .filter(l -> l.entity() instanceof DrillProp d && d.kind() == DrillProp.Kind.BROKEN_CART)
               .map(DynamicEncounterDirector.LeftoverView::entity)
               .findFirst()
               .orElse(null);
            HageQa.result(
               log,
               "x_driver_and_cart_stay_on_complete",
               driver != null && !driver.isRemoved() && cart != null && !cart.isRemoved(),
               "leftovers=" + left.size()
            );
            if (driver != null) {
               this.driverStart = driver.position();
               this.ids.put("driver", driver.getId());
               p.lookAt(Anchor.EYES, driver.getEyePosition());
            }

            if (cart != null) {
               this.ids.put("x_cart", cart.getId());
            }

            this.watch(p);
         }
      );
      s.waitForTicks("x_driver_walks_off", ANY, 0.1F, 400, 40.0F, mc -> server(mc, p -> {
         Entity driver = p.level().getEntity(this.ids.getOrDefault("driver", -1));
         if (driver != null) {
            p.lookAt(Anchor.EYES, driver.getEyePosition());
         }

         this.pollWatched(p);
         return driver == null || driver.isRemoved() || this.driverStart != null && driver.position().distanceTo(this.driverStart) >= 6.0;
      }));
      s.capture("dyn_driver_walks_home", ANY, 0.4F);
      server(
         s,
         "x_driver_heads_home",
         (p, log) -> {
            Entity driver = p.level().getEntity(this.ids.getOrDefault("driver", -1));
            Entity cart = p.level().getEntity(this.ids.getOrDefault("x_cart", -1));
            double moved = driver != null && this.driverStart != null ? driver.position().distanceTo(this.driverStart) : 0.0;
            HageQa.result(
               log,
               "x_driver_walks_toward_village_not_removed_in_view",
               driver != null && !driver.isRemoved() && moved >= 6.0 && driver.getX() > this.driverStart.x,
               "moved=" + Math.round(moved * 10.0) / 10.0 + " at=" + (driver == null ? null : driver.blockPosition())
            );
            HageQa.result(log, "x_cart_stays_while_player_near", cart != null && !cart.isRemoved(), "cart=" + (cart == null ? null : cart.blockPosition()));
         }
      );
      server(s, "x_leave", (p, log) -> {
         DynamicEncounterRules.Site site = DynamicEncounterRules.findSite(DynamicEncounterRules.roster(), "encounter_skull_mouth_approach");
         travel(p, site.x() + 0.5, site.z() - 75.5, 180.0F);
         this.watch(p);
      });
      s.waitForTicks("x_cleaned_unseen", ANY, 0.2F, 200, 30.0F, mc -> server(mc, p -> {
         this.pollWatched(p);
         return DynamicEncounterDirector.leftoversForQa(p).isEmpty();
      }));
      server(
         s,
         "x_cleanup_result",
         (p, log) -> {
            Entity cart = p.level().getEntity(this.ids.getOrDefault("x_cart", -1));
            HageQa.result(
               log,
               "x_cart_and_driver_cleaned_after_leaving",
               DynamicEncounterDirector.leftoversForQa(p).isEmpty() && (cart == null || cart.isRemoved()),
               "left=" + DynamicEncounterDirector.leftoversForQa(p).size()
            );
            HageQa.result(
               log,
               "x_nothing_removed_in_view",
               this.removedInView == 0 && !this.watched.isEmpty(),
               "removedInView=" + this.removedInView + " watched=" + this.watched.size()
            );
         }
      );
      this.arrive(s, "g", -160.5, 77.5, 0.0F);
      server(s, "g_block_anchor", (p, log) -> DynamicEncounterDirector.blockSpawnsForQa(DynamicEncounterDirector.QaBlock.ANCHOR));
      server(s, "g_trigger", (p, log) -> this.trigger(p, log, "ambush_stray_boar", "encounter_south_field_west"));
      s.waitFor("g_spawned_nearby", ANY, 0.1F, 10.0F, mc -> this.spawnedAt(mc, "g_nearby", "encounter_south_field_west", 1));
      server(
         s,
         "g_nearby_result",
         (p, log) -> {
            DynamicEncounterDirector.blockSpawnsForQa(DynamicEncounterDirector.QaBlock.NONE);
            double d = this.spawnDist.getOrDefault("g_nearby", 99.0);
            HageQa.result(
               log,
               "g_blocked_spot_retries_at_nearby_ground",
               d <= 22.0 && !DynamicEncounterDirector.waitingForQa(p),
               "farthest=" + Math.round(d * 10.0) / 10.0
            );
            kindIs(p, log, "g_hedge", "gap:0", DrillProp.Kind.TORN_HEDGE);
         }
      );
      server(s, "g_walk_away", (p, log) -> travel(p, -160.5, 190.5, 0.0F));
      s.waitForTicks("g_away_polls", ANY, 0.1F, 120, 20.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         return true;
      }));
      server(s, "g_still_open", (p, log) -> {
         for (int ix = 0; ix < 5; ix++) {
            DynamicEncounterDirector.pollForQa(p);
         }

         DynamicEncounterRules.Open open = DynamicEncounterSave.get(p).open();
         HageQa.result(log, "g_never_engaged_encounter_stays_open", open != null && open.id().equals("ambush_stray_boar") && open.step() == 0, "open=" + open);
         DynamicEncounterDirector.releaseForQa(p);
      });
      this.arrive(s, "g_back", -160.5, 77.5, 0.0F);
      s.waitFor("g_comes_back", ANY, 0.1F, 10.0F, mc -> this.spawnedAt(mc, "g_back", "encounter_south_field_west", 1));
      server(s, "g_back_result", (p, log) -> {
         HageQa.result(log, "g_never_engaged_encounter_comes_back", snap(p) != null && snap(p).enemies().size() == 1, "snap=" + snap(p));
         DynamicEncounterDirector.clearAllNear(p);
      });
      server(s, "f_block_all", (p, log) -> DynamicEncounterDirector.blockSpawnsForQa(DynamicEncounterDirector.QaBlock.ALL));
      server(s, "f_trigger", (p, log) -> this.trigger(p, log, "event_cornered_farmhand", "encounter_south_field_west"));
      guideCheck(s, "f_guide_waiting", "site", "blockclover.dynamic.common.waiting");
      server(
         s,
         "f_waiting",
         (p, log) -> {
            DynamicEncounterRules.Guide g = snap(p) == null ? null : snap(p).guide();
            HageQa.result(
               log,
               "f_waiting_has_a_tracker_line",
               DynamicEncounterDirector.waitingForQa(p) && g != null && "blockclover.dynamic.common.waiting".equals(g.trackerKey()),
               "guide=" + g
            );
         }
      );
      server(
         s,
         "f_retries_out",
         (p, log) -> {
            int limit = DynamicEncounterRules.roster().config().spawn().retryLimit();

            for (int ix = 0; ix < limit + 1 && DynamicEncounterSave.get(p).open() != null; ix++) {
               DynamicEncounterDirector.pollForQa(p);
            }

            DynamicEncounterRules.Save save = DynamicEncounterSave.get(p);
            HageQa.result(
               log,
               "f_unplaceable_closes_quietly_not_consumed",
               save.open() == null
                  && !save.flag(DynamicEncounterRules.startedFlag("event_cornered_farmhand"))
                  && !save.flag(DynamicEncounterRules.doneFlag("event_cornered_farmhand")),
               "open=" + save.open()
            );
            DynamicEncounterDirector.blockSpawnsForQa(DynamicEncounterDirector.QaBlock.NONE);
         }
      );
      this.siteCheck(s, "e_farmhand", "event_cornered_farmhand", "encounter_south_field_west", -160.5, 77.5, 0.0F, null, null);
      server(s, "s_travel", (p, log) -> {
         ServerLevel hage = HageQa.hage(p);
         hage.getChunk(-30, 0);
         Vec3 at = SiteGround.near(hage, new Vec3(-467.5, 55.0, 8.5), 6);
         travelExact(p, at != null ? at : new Vec3(-467.5, 55.0, 8.5), 90.0F);
      });
      s.waitFor("s_ticking", ANY, 0.2F, 20.0F, mc -> server(mc, p -> ticking(p, 28)));
      server(
         s,
         "s_roof",
         (p, log) -> {
            int surface = HageQa.hage(p).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, -490, 2);
            HageQa.result(
               log,
               "s_skull_roof_above_floor",
               surface > 55 + DynamicEncounterRules.roster().config().spawn().surfaceSnap(),
               "surface at ambush_north=" + surface + " floor=55 (the old spawn started the search at this surface)"
            );
         }
      );
      server(s, "s_trigger", (p, log) -> this.trigger(p, log, "ambush_rogue_scout", "encounter_skull_west_exit"));
      s.waitFor("s_spawned", ANY, 0.1F, 10.0F, mc -> this.spawnedAt(mc, "s_scout", "encounter_skull_west_exit", 1));
      this.spawnResult(s, "s_scout");
      server(s, "s_on_floor", (p, log) -> {
         Mob scout = snap(p).enemies().get(0);
         HageQa.result(log, "s_scout_spawns_on_the_skull_floor", Math.abs(scout.getY() - 55.0) <= 3.0, "y=" + scout.getY());
         standBy(p, scout, 5.0);
      });
      s.capture("dyn_scout_in_skull", ANY, 0.6F);
      server(s, "s_defeat", (p, log) -> defeatAll(p));
      s.waitFor("s_map_step", ANY, 0.1F, 8.0F, mc -> stepIs(mc, 1));
      usePropStep(s, "s_take_map", "map:0");
      s.waitFor("s_complete", ANY, 0.1F, 8.0F, mc -> server(mc, p -> DynamicEncounterSave.get(p).open() == null));
      server(
         s,
         "s_result",
         (p, log) -> HageQa.result(
            log,
            "s_scout_in_skull_completes",
            DynamicEncounterSave.get(p).flag(DynamicEncounterRules.doneFlag("ambush_rogue_scout")),
            "save=" + DynamicEncounterSave.get(p).open()
         )
      );
      s.action("n_no_event_over", ANY, 0.05F, (mc, log) -> {
         List<String> over = new ArrayList<>();

         for (QuestState.Notice n : this.allNotices) {
            String text = n.kind() + " " + n.key() + " " + (n.key() == null ? "" : I18n.get(n.key(), new Object[0]));
            if (OVER.matcher(text).find()) {
               over.add(text);
            }
         }

         HageQa.result(log, "n_no_event_over_notice", over.isEmpty() && !this.allNotices.isEmpty(), "notices=" + this.allNotices.size() + " over=" + over);
      });
      s.action(
         "restore",
         ANY,
         0.1F,
         (mc, log) -> {
            QuestClientModel.unlisten(this.listener);
            mc.options.setCameraType(this.savedCamera);
            HageQa.onServer(
               mc,
               p -> {
                  DynamicEncounterDirector.blockSpawnsForQa(DynamicEncounterDirector.QaBlock.NONE);
                  DynamicEncounterDirector.reset(p);
                  DynamicEncounterDirector.setMode(p, DynamicEncounterRules.Mode.NORMAL);
                  p.removeEffect(MobEffects.RESISTANCE);
                  if (this.savedQuests != null) {
                     QuestQa.load(p, this.savedQuests);
                  }

                  Difficulty want = this.savedDifficulty;
                  this.restoreDifficulty(p.level().getServer());
                  HageQa.result(
                     log,
                     "difficulty_restored",
                     want != null && p.level().getServer().getWorldData().getDifficulty() == want,
                     "now " + p.level().getServer().getWorldData().getDifficulty() + " saved " + want
                  );
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.1F);
   }

   private void arrive(ClientAudit.Script s, String name, double x, double z, float yaw) {
      server(s, name + "_travel", (p, log) -> travel(p, x, z, yaw));
      s.waitFor(name + "_ticking", ANY, 0.2F, 20.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return server(mc, p -> ticking(p, 28));
      });
   }

   private static void server(ClientAudit.Script s, String name, DynamicEncountersScenario.ServerStep step) {
      s.action(name, ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         try {
            step.run(p, log);
            return null;
         } catch (Exception var5) {
            throw new IllegalStateException(name, var5);
         }
      }));
   }

   private void trigger(ServerPlayer p, ClientAudit.Script log, String id, String site) {
      this.notices.clear();
      boolean ok = DynamicEncounterDirector.forceTrigger(p, id);
      DynamicEncounterRules.Open open = DynamicEncounterSave.get(p).open();
      HageQa.result(log, "e_" + id + "_starts_at_authored_site", ok && open != null && open.site().equals(site), "ok=" + ok + " open=" + open);
      DynamicEncounterDirector.pollForQa(p);
   }

   private boolean npcId(Minecraft mc, String key) {
      Integer id = server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = snap(p);
         return sn.npc() == null ? null : sn.npc().getId();
      });
      if (id != null) {
         this.ids.put(key, id);
      }

      return id != null;
   }

   private static void closeDialogue(ClientAudit.Script s, String name) {
      s.action(name + "_close", ANY, 0.3F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && !box.replies().isEmpty()) {
            QuestClientModel.reply(box.replies().get(0).index());
         }
      });
      s.waitFor(name + "_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
   }

   private static void guideCheck(ClientAudit.Script s, String name, String kind, String trackerKey) {
      s.waitFor(
         name + "_synced",
         ANY,
         0.1F,
         10.0F,
         mc -> {
            DynamicEncounterRules.Guide g = server(mc, p -> snap(p) == null ? null : snap(p).guide());
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            return g != null
               && wp.shown()
               && Math.abs(wp.x() - (Math.floor(g.x()) + 0.5)) < 0.01
               && Math.abs(wp.z() - (Math.floor(g.z()) + 0.5)) < 0.01
               && t != null
               && trackerKey.equals(t.text());
         }
      );
      s.action(
         name,
         ANY,
         0.05F,
         (mc, log) -> {
            DynamicEncounterRules.Guide g = server(mc, p -> snap(p).guide());
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            HageQa.result(
               log,
               name,
               g.kind().equals(kind) && g.trackerKey().equals(trackerKey),
               "guide="
                  + g.kind()
                  + ":"
                  + g.id()
                  + " wp="
                  + wp.x()
                  + ","
                  + wp.z()
                  + " tracker="
                  + (t == null ? null : t.text())
                  + " place="
                  + I18n.get(wp.placeName(), new Object[0])
            );
         }
      );
   }

   private static void usePropStep(ClientAudit.Script s, String name, String key) {
      s.waitFor(name + "_present", ANY, 0.1F, 8.0F, mc -> server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         return snap(p).props().containsKey(key);
      }));
      server(s, name, (p, log) -> {
         DrillProp prop = snap(p).props().get(key);
         standBy(p, prop, 1.8);
         p.interactOn(prop, InteractionHand.MAIN_HAND, prop.position());
      });
   }

   private static void useBlockStep(ClientAudit.Script s, String name, BlockPos pos, String blockId) {
      server(s, name + "_stand", (p, log) -> {
         String found = BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(pos).getBlock()).toString();
         HageQa.result(log, name + "_real_block_present", blockId.equals(found), "at " + pos + " found " + found);
         standByBlock(p, pos, 2.2);
      });
      s.action(
         name,
         ANY,
         0.2F,
         (mc, log) -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false))
      );
   }

   private static void blockStays(ClientAudit.Script s, String name, BlockPos pos, String blockId) {
      server(s, name + "_stays", (p, log) -> {
         String found = BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(pos).getBlock()).toString();
         HageQa.result(log, name + "_block_stays_after_use", blockId.equals(found), "found " + found);
      });
   }

   private void report(ClientAudit.Script s, String name, String id, String thanksKey) {
      s.waitFor(name + "_person_present", ANY, 0.1F, 10.0F, mc -> server(mc, p -> {
         DynamicEncountersScenario.CloverPersonRef.approach(p, snap(p));
         DynamicEncounterDirector.pollForQa(p);
         return snap(p) != null && snap(p).npc() != null;
      }));
      server(s, name + "_talk", (p, log) -> DynamicEncountersScenario.CloverPersonRef.talk(p, snap(p).npc()));
      s.waitFor(name + "_thanks", ANY, 0.1F, 10.0F, mc -> dialogueIs(thanksKey));
      server(s, name + "_complete", (p, log) -> {
         DynamicEncounterRules.Save save = DynamicEncounterSave.get(p);
         boolean ok = save.open() == null && save.flag(DynamicEncounterRules.doneFlag(id)) && save.flag(DynamicEncounterRules.startedFlag(id));
         HageQa.result(log, name + "_" + id + "_completes_through_real_steps", ok, "open=" + save.open());
      });
      s.waitFor(
         name + "_complete_notice", ANY, 0.1F, 8.0F, mc -> this.notices.stream().anyMatch(n -> ("blockclover.dynamic." + id + ".complete").equals(n.key()))
      );
      closeDialogue(s, name + "_thanks");
   }

   private void siteCheck(
      ClientAudit.Script s, String name, String id, String site, double x, double z, float yaw, @Nullable String propKey, @Nullable DrillProp.Kind kind
   ) {
      this.arrive(s, name, x, z, yaw);
      server(s, name + "_trigger", (p, log) -> this.trigger(p, log, id, site));
      s.waitFor(name + "_spawned", ANY, 0.1F, 10.0F, mc -> this.spawnedAt(mc, name, site, 1));
      this.spawnResult(s, name);
      server(s, name + "_person", (p, log) -> {
         DynamicEncounterDirector.Snapshot sn = snap(p);
         if (sn.npc() != null) {
            nearSite(log, name + "_person_at_authored_site", sn.npc(), site);
         }

         if (propKey != null) {
            kindIs(p, log, name, propKey, kind);
            DrillProp prop = sn.props().get(propKey);
            if (prop != null) {
               standBy(p, prop, 3.5);
            }
         }
      });
      s.capture("dyn_" + id + "_site", ANY, 0.8F);
      server(s, name + "_close", (p, log) -> DynamicEncounterDirector.clearAllNear(p));
   }

   private void watch(ServerPlayer p) {
      for (DynamicEncounterDirector.LeftoverView l : DynamicEncounterDirector.leftoversForQa(p)) {
         this.watched.putIfAbsent(l.entity(), false);
      }

      Vec3 look = p.getLookAngle();

      for (Entry<Entity, Boolean> e : this.watched.entrySet()) {
         Entity x = e.getKey();
         if (x.isRemoved()) {
            if (e.getValue()) {
               this.removedInView++;
            }

            e.setValue(false);
         } else {
            Vec3 to = x.position().subtract(p.position());
            double d = Math.hypot(to.x, to.z);
            e.setValue(d <= 48.0 && (d < 1.0 || (to.x * look.x + to.z * look.z) / (d * Math.hypot(look.x, look.z) + 1.0E-9) >= 0.0));
         }
      }
   }

   private void pollWatched(ServerPlayer p) {
      this.watch(p);
      DynamicEncounterDirector.pollForQa(p);
      this.watch(p);
   }

   private void restoreDifficulty(MinecraftServer server) {
      Difficulty d = this.savedDifficulty;
      this.savedDifficulty = null;
      if (d != null && server.getWorldData().getDifficulty() != d) {
         server.setDifficulty(d, true);
      }
   }

   private static void kindIs(ServerPlayer p, ClientAudit.Script log, String name, String key, DrillProp.Kind kind) {
      DrillProp prop = snap(p).props().get(key);
      HageQa.result(
         log, name + "_is_" + kind.name().toLowerCase(Locale.ROOT), prop != null && prop.kind() == kind, key + "=" + (prop == null ? null : prop.kind())
      );
   }

   private static DynamicEncounterDirector.Snapshot snap(ServerPlayer p) {
      return DynamicEncounterDirector.activeForQa(p);
   }

   private static boolean stepIs(Minecraft mc, int step) {
      return server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = snap(p);
         return sn != null && sn.open() != null && sn.open().step() == step;
      });
   }

   private static boolean dialogueIs(String key) {
      QuestDialoguePayload box = QuestClientModel.dialogue();
      return box != null && key.equals(box.text());
   }

   private static void defeatAll(ServerPlayer p) {
      for (Mob m : snap(p).enemies()) {
         m.hurtServer(p.level(), p.damageSources().playerAttack(p), m.getMaxHealth() + 100.0F);
      }
   }

   private static double distToSite(Entity e, String siteId) {
      DynamicEncounterRules.Site site = DynamicEncounterRules.findSite(DynamicEncounterRules.roster(), siteId);
      return Math.hypot(e.getX() - site.x(), e.getZ() - site.z());
   }

   private static void nearSite(ClientAudit.Script log, String name, Entity e, String siteId) {
      double d = distToSite(e, siteId);
      HageQa.result(log, name, d <= 9.0, siteId + " dist=" + Math.round(d * 10.0) / 10.0);
   }

   private boolean spawnedAt(Minecraft mc, String name, String siteId, int count) {
      Double d = server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = snap(p);
         return sn != null && sn.enemies().size() >= count ? sn.enemies().stream().mapToDouble(m -> distToSite(m, siteId)).max().orElse(99.0) : null;
      });
      if (d != null) {
         this.spawnDist.putIfAbsent(name, d);
      }

      return d != null;
   }

   private void spawnResult(ClientAudit.Script s, String name) {
      s.action(name + "_at_authored_site", ANY, 0.05F, (mc, log) -> {
         double d = this.spawnDist.getOrDefault(name, 99.0);
         HageQa.result(log, name + "_enemies_spawn_at_authored_site", d <= 9.0, "farthest=" + Math.round(d * 10.0) / 10.0);
      });
   }

   private static void shield(ServerPlayer p) {
      p.setHealth(p.getMaxHealth());
      p.getFoodData().setFoodLevel(20);
      p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 12000, 4, false, false));
   }

   private static void standBy(ServerPlayer p, Entity target, double dist) {
      Vec3 at = target.position();
      Vec3 from = p.position().subtract(at);
      Vec3 dir = from.horizontalDistanceSqr() < 0.01 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(from.x, 0.0, from.z).normalize();
      Vec3 stand = SiteGround.near(p.level(), at.add(dir.scale(dist)), 3);
      if (stand == null) {
         stand = at.add(dir.scale(dist));
      }

      travelExact(p, stand, (float)Math.toDegrees(Math.atan2(-(at.x - stand.x), at.z - stand.z)));
      p.lookAt(Anchor.EYES, target.getEyePosition());
   }

   private static void standByBlock(ServerPlayer p, BlockPos pos, double dist) {
      Vec3 at = Vec3.atBottomCenterOf(pos);
      Vec3 from = p.position().subtract(at);
      Vec3 dir = from.horizontalDistanceSqr() < 0.01 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(from.x, 0.0, from.z).normalize();
      Vec3 stand = SiteGround.near(p.level(), at.add(dir.scale(dist)), 3);
      if (stand == null) {
         stand = at.add(dir.scale(dist));
      }

      travelExact(p, stand, (float)Math.toDegrees(Math.atan2(-(at.x - stand.x), at.z - stand.z)));
      p.lookAt(Anchor.EYES, Vec3.atCenterOf(pos));
   }

   private static boolean ticking(ServerPlayer p, int radius) {
      ServerLevel level = p.level();

      for (int dx = -radius; dx <= radius; dx += 14) {
         for (int dz = -radius; dz <= radius; dz += 14) {
            if (!level.isPositionEntityTicking(new BlockPos(p.getBlockX() + dx, p.getBlockY(), p.getBlockZ() + dz))) {
               return false;
            }
         }
      }

      return true;
   }

   private static void travel(ServerPlayer player, double x, double z, float yaw) {
      ServerLevel hage = HageQa.hage(player);
      BlockPos bp = BlockPos.containing(x, 70.0, z);
      hage.getChunk(bp.getX() >> 4, bp.getZ() >> 4);
      int y = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ());
      Vec3 safe = SiteGround.near(hage, new Vec3(x, y, z), 6);
      travelExact(player, safe != null ? safe : new Vec3(x, y, z), yaw);
   }

   private static void travelExact(ServerPlayer player, Vec3 pos, float yaw) {
      ServerLevel hage = HageQa.hage(player);
      hage.getChunk(BlockPos.containing(pos).getX() >> 4, BlockPos.containing(pos).getZ() >> 4);
      player.teleportTo(hage, pos.x, pos.y, pos.z, Set.of(), yaw, 0.0F, true);
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> fn) {
      try {
         return HageQa.onServer(mc, fn);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static final class CloverPersonRef {
      static void approach(ServerPlayer p, DynamicEncounterDirector.Snapshot sn) {
         if (sn != null && (sn.open() != null || sn.npc() != null)) {
            DynamicEncounterRules.Guide g = sn.guide();
            if (sn.npc() == null || !(p.distanceTo(sn.npc()) <= 4.0F)) {
               if (sn.npc() != null) {
                  DynamicEncountersScenario.standBy(p, sn.npc(), 2.5);
               } else if (g != null) {
                  DynamicEncountersScenario.travel(p, g.x() + 0.5, g.z() + 3.5, 180.0F);
               }
            }
         }
      }

      static void talk(ServerPlayer p, Entity npc) {
         DynamicEncountersScenario.standBy(p, npc, 2.5);
         p.interactOn(npc, InteractionHand.MAIN_HAND, npc.position());
      }
   }

   @FunctionalInterface
   private interface ServerStep {
      void run(ServerPlayer var1, ClientAudit.Script var2) throws Exception;
   }
}
