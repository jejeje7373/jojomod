package com.blockclover.client.qa.scenario;

import com.blockclover.client.npc.PersonFade;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.NpcExit;
import com.blockclover.quest.people.ResidentDialogue;
import com.blockclover.quest.people.SparStandIn;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.quest.site.DynamicEncounterDirector;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.quest.site.DynamicEncounterSave;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class NpcExitsScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String OATH = "prelude/m5";
   private static final String SPAR = "prelude/may_first_to_yield";
   private static final String MERCHANT = "prelude/ev_merchant";
   private static final String FARMHAND = "event_cornered_farmhand";
   private final Map<String, NpcExitsScenario.Track> tracks = new LinkedHashMap<>();
   private final Map<String, String> talkPath = new HashMap<>();
   private final Map<String, UUID> serverIds = new HashMap<>();
   private final Consumer<Post> tick = e -> this.watch(Minecraft.getInstance());
   private ResourceKey<Level> oldLevel;
   private Vec3 oldFeet;
   private float oldYaw;
   private float oldPitch;
   private GameType oldMode;
   private CameraType oldCamera;
   private PlayerStats oldStats;
   private String oldStory;
   @Nullable
   private Difficulty oldDifficulty;

   @Override
   public String description() {
      return "Talked-to NPCs walk off and fade, never vanish in view; residents stay";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.command("morning", ANY, 0.05F, "execute in blockclover:hage run time set 2500");
      s.action("setup", ANY, 0.05F, (mc, log) -> {
         this.oldCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(this.tick);
         HageQa.onServer(mc, p -> {
            this.oldLevel = p.level().dimension();
            this.oldFeet = p.position();
            this.oldYaw = p.getYRot();
            this.oldPitch = p.getXRot();
            this.oldMode = p.gameMode.getGameModeForPlayer();
            this.oldStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.oldStats = CloverStats.stats(p);
            this.oldDifficulty = p.level().getServer().getWorldData().getDifficulty();
            p.setGameMode(GameType.SURVIVAL);
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 12000, 4, false, false));
            if (!QuestQa.reset(p)) {
               QuestQa.load(p, "{}");
               QuestQa.reset(p);
            }

            DynamicEncounterDirector.reset(p);
            DynamicEncounterDirector.setMode(p, DynamicEncounterRules.Mode.OFF);
            return null;
         });
      });
      server(s, "d_stage", p -> {
         QuestQa.reset(p);
         QuestQa.month(p, "may");
         travel(p, new Vec3(-24.5, 72.0, 4.5), 0.0F);
      });
      s.waitFor("d_residents_out", ANY, 0.2F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return Boolean.TRUE.equals(server(mc, p -> !TownResidentDirector.activeResidents("hage").isEmpty()));
      });
      server(
         s,
         "d_approach",
         p -> {
            TownResidentPerson r = TownResidentDirector.activeResidents("hage")
               .stream()
               .min((x, y) -> Double.compare(x.distanceToSqr(p), y.distanceToSqr(p)))
               .orElseThrow();
            this.serverIds.put("d", r.getUUID());
            standBy(p, r, 2.4);
         }
      );
      this.talk(s, "d", mc -> this.byUuid(mc, "d"), (p, e) -> e instanceof TownResidentPerson r && ResidentDialogue.openResident(p, r));
      this.finishTalk(s, "d");
      int[] dWait = new int[]{0};
      s.waitForTicks("d_eight_seconds_after_talk", ANY, 0.1F, 200, 30.0F, mc -> ++dWait[0] >= 160);
      s.action(
         "d_check",
         ANY,
         0.0F,
         (mc, log) -> {
            NpcExitsScenario.Track t = this.tracks.get("d");
            Boolean kept = server(mc, p -> {
               Entity e = HageQa.hage(p).getEntity(this.serverIds.get("d"));
               return e != null && !e.isRemoved() && !NpcExit.exiting(e) && TownResidentDirector.activeResidents("hage").contains(e);
            });
            HageQa.result(
               log,
               "d_resident_stays",
               t != null && !t.gone && Boolean.TRUE.equals(kept),
               "client "
                  + (t == null ? "untracked" : (t.gone ? "gone" : "present at " + fmt(t.last)))
                  + ", server kept="
                  + kept
                  + ", talk "
                  + this.talkPath.get("d")
            );
         }
      );
      server(s, "c_stage", p -> {
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         p.setHealth(p.getMaxHealth());
         QuestQa.reset(p);
         CloverStats.setLevel(p, 7);
         QuestQa.month(p, "may");
         QuestQa.start(p, "prelude/may_first_to_yield");
         QuestQa.step(p, "prelude/may_first_to_yield");
         Vec3 anchor = SiteGround.anchor("square", "player");
         Vec3 at = SiteGround.near(HageQa.hage(p), anchor != null ? anchor : SiteGround.place(HageQa.hage(p), "square"), 4);
         travel(p, at, p.getYRot());
      });
      s.waitFor("c_spar_foe", ANY, 0.2F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return Boolean.TRUE.equals(server(mc, p -> HageFieldEncounters.activeFoe(p, "footwork") != null));
      });
      server(s, "c_win_spar", p -> {
         Mob asta = HageFieldEncounters.activeFoe(p, "footwork");
         asta.hurtServer(p.level(), p.damageSources().playerAttack(p), asta.getMaxHealth() + 100.0F);
      });
      s.waitFor("c_stand_in", ANY, 0.5F, 15.0F, mc -> Boolean.TRUE.equals(server(mc, p -> {
         CloverPerson standing = SparStandIn.standing(p, "asta");
         if (standing == null) {
            return false;
         } else {
            this.serverIds.put("c", standing.getUUID());
            standBy(p, standing, 2.6);
            return true;
         }
      })));
      this.talk(s, "c", mc -> this.byUuid(mc, "c"), null);
      this.finishTalk(s, "c");
      s.waitFor("c_spar_quest_done", ANY, 0.1F, 10.0F, mc -> Boolean.TRUE.equals(server(mc, p -> QuestService.finished(p, "prelude/may_first_to_yield"))));
      this.holdLook(s, "c", 40, 99.0);
      this.walkAway(s, "c", 600);
      this.verdict(s, "c");
      server(s, "b_stage", p -> {
         QuestQa.reset(p);
         QuestQa.month(p, "may");
         QuestQa.complete(p, "prelude/may_waybill");
         QuestQa.goTo(p, "well");
         QuestState st = QuestService.state(p);
         st.eventDay = -1;
         QuestQa.start(p, "prelude/ev_merchant");
         st.tracked = "prelude/ev_merchant";
      });
      s.waitFor("b_merchant_there", ANY, 0.2F, 20.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return Boolean.TRUE.equals(server(mc, p -> {
            CloverPerson m = near(p, "merchant");
            if (m == null) {
               return false;
            } else {
               this.serverIds.put("b", m.getUUID());
               standBy(p, m, 2.6);
               return true;
            }
         }));
      });
      this.talk(s, "b", mc -> this.byUuid(mc, "b"), (p, e) -> e instanceof CloverPerson m && QuestService.openDialogue(p, "merchant", m, "well"));
      this.finishTalk(s, "b");
      s.waitFor("b_event_done", ANY, 0.1F, 10.0F, mc -> Boolean.TRUE.equals(server(mc, p -> QuestService.finished(p, "prelude/ev_merchant"))));
      this.holdLook(s, "b", 300, 2.5);
      s.optionalCapture("npc_exit_merchant_walks_off", ANY, 0.0F);
      this.holdLook(s, "b_rest", 300, 99.0);
      this.walkAway(s, "b", 600);
      s.action(
         "b_server_state",
         ANY,
         0.0F,
         (mc, log) -> log.log(
            "merchant on the server: "
               + server(
                  mc,
                  p -> {
                     Entity m = HageQa.hage(p).getEntity(this.serverIds.get("b"));
                     return m == null
                        ? "gone"
                        : "alive="
                           + !m.isRemoved()
                           + " sent="
                           + m.broadcastToPlayer(p)
                           + " invisible="
                           + m.isInvisible()
                           + " faded="
                           + ((CloverPerson)m).faded()
                           + " at "
                           + fmt(m.position())
                           + " player "
                           + fmt(p.position());
                  }
               )
         )
      );
      this.verdict(s, "b");
      server(s, "e_stage", p -> {
         QuestQa.reset(p);
         CloverStats.setLevel(p, 6);
         QuestQa.month(p, "may");
         QuestState st = QuestService.state(p);
         st.flags.put("prelude.m4.done", true);
         st.flags.put("prelude.m7.done", true);
         QuestService.saveSiteState(p);
         DynamicEncounterDirector.reset(p);
         ServerLevel hage = HageQa.hage(p);
         hage.getChunk(-11, 4);
         int y = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, -161, 77);
         Vec3 at = SiteGround.near(hage, new Vec3(-160.5, y, 77.5), 6);
         travel(p, at != null ? at : new Vec3(-160.5, y, 77.5), 0.0F);
      });
      s.waitFor("e_ticking", ANY, 0.3F, 20.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return Boolean.TRUE.equals(server(mc, NpcExitsScenario::ticking));
      });
      server(s, "e_trigger", p -> {
         if (!DynamicEncounterDirector.forceTrigger(p, "event_cornered_farmhand")) {
            throw new IllegalStateException("farmhand did not trigger");
         } else {
            DynamicEncounterDirector.pollForQa(p);
         }
      });
      s.waitFor("e_spawned", ANY, 0.1F, 10.0F, mc -> Boolean.TRUE.equals(server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = DynamicEncounterDirector.activeForQa(p);
         return sn != null && sn.npc() != null && !sn.enemies().isEmpty();
      })));
      server(s, "e_defeat", p -> {
         for (Mob m : DynamicEncounterDirector.activeForQa(p).enemies()) {
            m.hurtServer(p.level(), p.damageSources().playerAttack(p), m.getMaxHealth() + 100.0F);
         }
      });
      s.waitFor("e_report_step", ANY, 0.2F, 10.0F, mc -> Boolean.TRUE.equals(server(mc, p -> {
         DynamicEncounterDirector.pollForQa(p);
         DynamicEncounterDirector.Snapshot sn = DynamicEncounterDirector.activeForQa(p);
         if (sn != null && sn.open() != null && sn.open().step() == 1 && sn.npc() != null) {
            this.serverIds.put("e", sn.npc().getUUID());
            standBy(p, sn.npc(), 2.6);
            return true;
         } else {
            return false;
         }
      })));
      this.talk(s, "e", mc -> this.byUuid(mc, "e"), (p, e) -> {
         p.interactOn(e, InteractionHand.MAIN_HAND, e.position());
         return true;
      });
      this.finishTalk(s, "e");
      s.action("e_completed_and_listed", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         boolean done = DynamicEncounterSave.get(p).flag(DynamicEncounterRules.doneFlag("event_cornered_farmhand"));
         boolean listed = DynamicEncounterDirector.leftoversForQa(p).stream().anyMatch(l -> l.npc() && l.entity().getUUID().equals(this.serverIds.get("e")));
         HageQa.result(log, "e_encounter_completed_person_left_over", done && listed, "done=" + done + " listed=" + listed);
         return null;
      }));
      this.holdLook(s, "e", 300, 3.0);
      s.capture("npc_exit_farmhand_walks_home", ANY, 0.0F);
      this.walkAway(s, "e", 600);
      this.verdict(s, "e");
      server(s, "e_difficulty_back", p -> {
         if (this.oldDifficulty != null) {
            p.level().getServer().setDifficulty(this.oldDifficulty, true);
         }
      });
      s.command("a_evening", ANY, 0.1F, "execute in blockclover:hage run time set 12300");
      server(s, "a_stage", p -> {
         p.teleportTo(HageQa.hage(p), 63.1, 73.0, 35.5, Set.of(), 90.0F, 0.0F, true);
         QuestQa.reset(p);
         QuestQa.start(p, "prelude/m5");
         QuestQa.step(p, "prelude/m5");
      });
      s.waitFor("a_fence_loaded", ANY, 0.0F, 35.0F, HageQa.settled(63.1, 35.5, 1));
      s.action("a_track", ANY, 0.1F, (mc, log) -> QuestClientModel.track("prelude/m5"));
      this.talk(s, "a", NpcExitsScenario::fenceAsta, null);
      this.finishTalk(s, "a");
      this.holdLook(s, "a", 400, 99.0);
      this.walkAway(s, "a", 600);
      this.verdict(s, "a");
      s.action("exit_log_removes_only_unseen", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         List<String> rows = new ArrayList<>();
         boolean ok = true;
         int ours = 0;

         for (NpcExit.Removal r : NpcExit.removalsForQa()) {
            rows.add(r.npc() + " " + r.how() + " seen=" + r.seen() + " " + fmt(r.start()) + "->" + fmt(r.at()));
            if (this.serverIds.containsValue(r.id())) {
               ours++;
            }

            if ("remove".equals(r.how()) && r.seen()) {
               ok = false;
            }
         }

         HageQa.result(log, "npc_exit_remove_never_seen", ok && ours >= 2, "ours=" + ours + " " + rows);
         return null;
      }));
      s.action(
         "restore",
         ANY,
         0.2F,
         (mc, log) -> {
            NeoForge.EVENT_BUS.unregister(this.tick);
            mc.options.keyUp.setDown(false);
            mc.options.setCameraType(this.oldCamera);
            HageQa.onServer(
               mc,
               p -> {
                  DynamicEncounterDirector.reset(p);
                  DynamicEncounterDirector.setMode(p, DynamicEncounterRules.Mode.NORMAL);
                  p.removeEffect(MobEffects.RESISTANCE);
                  if (this.oldDifficulty != null) {
                     p.level().getServer().setDifficulty(this.oldDifficulty, true);
                  }

                  p.teleportTo(
                     Objects.requireNonNull(p.level().getServer().getLevel(this.oldLevel)),
                     this.oldFeet.x,
                     this.oldFeet.y,
                     this.oldFeet.z,
                     Set.of(),
                     this.oldYaw,
                     this.oldPitch,
                     true
                  );
                  QuestQa.load(p, this.oldStory);
                  CloverStats.set(p, this.oldStats);
                  p.setGameMode(this.oldMode);
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.3F);
   }

   private void talk(ClientAudit.Script s, String k, Function<Minecraft, Entity> find, @Nullable NpcExitsScenario.ServerOpen fallback) {
      int[] aim = new int[]{0};
      int[] ticks = new int[]{0};
      s.waitFor(k + "_talk_by_right_click", ANY, 0.3F, 20.0F, mc -> {
         if (QuestClientModel.dialogue() != null) {
            return true;
         } else {
            Entity e = find.apply(mc);
            if (e == null) {
               return false;
            } else {
               this.tracks.putIfAbsent(k, new NpcExitsScenario.Track(e.getId()));
               ticks[0]++;
               ShoulderAimScenario.aimAt(mc, e.getEyePosition().add(0.0, -0.3, 0.0), aim);
               if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == e && ticks[0] % 10 == 0) {
                  this.talkPath.put(k, "right-click");
                  KeyMapping.click(mc.options.keyUse.getKey());
               } else if (fallback != null && ticks[0] > 80 && ticks[0] % 20 == 0) {
                  this.talkPath.put(k, "server open (target moved off the crosshair)");
                  UUID id = this.serverIds.get(k);
                  server(mc, p -> {
                     Entity se = id == null ? null : HageQa.hage(p).getEntity(id);
                     return se != null && fallback.open(p, se);
                  });
               }

               return false;
            }
         }
      });
   }

   private void finishTalk(ClientAudit.Script s, String k) {
      long[] last = new long[]{-100L};
      s.waitFor(k + "_talk_to_the_end", ANY, 0.35F, 25.0F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         NpcExitsScenario.Track t = this.tracks.get(k);
         if (box == null) {
            if (t != null) {
               t.talkEnd = t.last;
            }

            return true;
         } else {
            long now = mc.level.getGameTime();
            if (now - last[0] >= 14L && !box.replies().isEmpty()) {
               last[0] = now;
               QuestClientModel.reply(box.replies().getFirst().index());
            }

            return false;
         }
      });
   }

   private void holdLook(ClientAudit.Script s, String name, int maxTicks, double walk) {
      String k = name.length() > 1 && name.charAt(1) == '_' ? name.substring(0, 1) : name;
      int[] aim = new int[]{0};
      int[] n = new int[]{0};
      s.waitForTicks(name + "_camera_on_person", ANY, 0.05F, maxTicks + 40, maxTicks / 20.0F + 20.0F, mc -> {
         NpcExitsScenario.Track t = this.tracks.get(k);
         if (t != null && !t.gone && ++n[0] <= maxTicks && !(t.walked() >= walk)) {
            Entity e = mc.level.getEntity(t.id);
            if (e != null) {
               ShoulderAimScenario.aimAt(mc, e.position().add(0.0, 1.2, 0.0), aim);
            }

            return false;
         } else {
            return true;
         }
      });
   }

   private void walkAway(ClientAudit.Script s, String k, int maxTicks) {
      int[] n = new int[]{0};
      s.waitForTicks(k + "_turn_and_walk_away", ANY, 0.05F, maxTicks + 40, maxTicks / 20.0F + 20.0F, mc -> {
         NpcExitsScenario.Track t = this.tracks.get(k);
         Entity e = t == null ? null : mc.level.getEntity(t.id);
         if (t != null && !t.gone && e != null && ++n[0] <= maxTicks) {
            Vec3 d = mc.player.position().subtract(e.position());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot(0.0F);
            mc.options.keyUp.setDown(n[0] < maxTicks / 2);
            return false;
         } else {
            mc.options.keyUp.setDown(false);
            return true;
         }
      });
      s.action(k + "_stop", ANY, 0.0F, (mc, log) -> mc.options.keyUp.setDown(false));
   }

   private void verdict(ClientAudit.Script s, String k) {
      s.action(
         k + "_rows",
         ANY,
         0.1F,
         (mc, log) -> {
            NpcExitsScenario.Track t = this.tracks.get(k);
            if (t == null) {
               HageQa.result(log, k + "_never_popped_in_view", false, "never tracked");
               HageQa.result(log, k + "_walked_before_removal", false, "never tracked");
            } else {
               String detail = String.format(
                  Locale.ROOT,
                  "gone=%s at %s (tick %d), on screen=%s alpha=%.2f camDist=%.1f, talk end %s, walked %.1f, talk %s",
                  t.gone,
                  fmt(t.goneAt),
                  t.goneTick,
                  t.goneOnScreen,
                  t.goneAlpha,
                  t.cameraDist,
                  fmt(t.talkEnd),
                  t.walked(),
                  this.talkPath.get(k)
               );
               log.log(k + " after the talk (tick:alpha@walked) " + t.trace);
               HageQa.result(log, k + "_never_popped_in_view", t.gone && (!t.goneOnScreen || !(t.goneAlpha > 0.1F)), detail);
               HageQa.result(log, k + "_walked_before_removal", t.gone && t.walked() >= 3.0, detail);
            }
         }
      );
   }

   private void watch(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         for (NpcExitsScenario.Track t : this.tracks.values()) {
            if (!t.gone) {
               Entity e = mc.level.getEntity(t.id);
               if (e != null && !e.isRemoved()) {
                  t.last = e.position();
                  t.onScreen = onScreen(mc, e);
                  float alpha = e instanceof CloverPerson person ? PersonFade.of(person) : 1.0F;
                  if (Math.abs(alpha - t.alpha) > 0.3F && t.trace.size() < 40) {
                     t.trace.add(String.format(Locale.ROOT, "jump@%d:%.2f->%.2f dist %.1f", mc.level.getGameTime(), t.alpha, alpha, mc.player.distanceTo(e)));
                  }

                  t.alpha = alpha;
                  t.cameraDist = mc.gameRenderer.mainCamera().position().distanceTo(e.position());
                  if (t.talkEnd != null && t.sinceTalk++ % 5 == 0 && t.trace.size() < 24) {
                     t.trace.add(String.format(Locale.ROOT, "%d:%.2f@%.1f", t.sinceTalk - 1, t.alpha, t.walked()));
                  }
               } else {
                  t.gone = true;
                  t.goneAt = t.last;
                  t.goneOnScreen = t.onScreen;
                  t.goneAlpha = t.alpha;
                  t.goneTick = mc.level.getGameTime();
               }
            }
         }
      }
   }

   private static boolean onScreen(Minecraft mc, Entity e) {
      Camera cam = mc.gameRenderer.mainCamera();
      if (!cam.isInitialized()) {
         return true;
      } else {
         Vec3 c = cam.position();
         if (!e.shouldRender(c.x, c.y, c.z)) {
            return false;
         } else {
            AABB box = e.getBoundingBox();
            if (box.inflate(1.0).contains(c)) {
               return true;
            } else {
               Vector3fc f0 = cam.forwardVector();
               Vec3 f = new Vec3(f0.x(), f0.y(), f0.z()).normalize();
               Vec3 r = f.cross(new Vec3(0.0, 1.0, 0.0));
               r = r.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : r.normalize();
               Vec3 u = r.cross(f);
               double tanV = Math.tan(Math.toRadians(((Integer)mc.options.fov().get()).intValue() * 1.15) / 2.0);
               double tanH = tanV * mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());

               for (int i = 0; i < 8; i++) {
                  Vec3 v = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ).subtract(c);
                  double z = v.dot(f);
                  if (z > 0.05 && Math.abs(v.dot(r)) <= z * tanH && Math.abs(v.dot(u)) <= z * tanV) {
                     return true;
                  }
               }

               return false;
            }
         }
      }
   }

   @Nullable
   private Entity byUuid(Minecraft mc, String k) {
      UUID id = this.serverIds.get(k);
      if (id != null && mc.level != null) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e.getUUID().equals(id)) {
               return e;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   @Nullable
   private static Entity fenceAsta(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CloverPerson person && "asta".equals(person.npcId()) && !person.faded() && person.distanceToSqr(mc.player) < 64.0) {
            return e;
         }
      }

      return null;
   }

   @Nullable
   private static CloverPerson near(ServerPlayer p, String npc) {
      return (CloverPerson)p.level()
         .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(32.0), e -> e.broadcastToPlayer(p) && npc.equals(e.npcId()))
         .stream()
         .findFirst()
         .orElse(null);
   }

   private static void server(ClientAudit.Script s, String name, Consumer<ServerPlayer> step) {
      s.action(name, ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         step.accept(p);
         return null;
      }));
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> fn) {
      try {
         return HageQa.onServer(mc, fn);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void standBy(ServerPlayer p, Entity target, double dist) {
      Vec3 at = target.position();
      Vec3 from = p.position().subtract(at);
      Vec3 dir = from.horizontalDistanceSqr() < 0.01 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(from.x, 0.0, from.z).normalize();
      Vec3 stand = SiteGround.near(p.level(), at.add(dir.scale(dist)), 3);
      if (stand == null) {
         stand = at.add(dir.scale(dist));
      }

      travel(p, stand, (float)Math.toDegrees(Math.atan2(-(at.x - stand.x), at.z - stand.z)));
   }

   private static void travel(ServerPlayer p, Vec3 at, float yaw) {
      ServerLevel hage = HageQa.hage(p);
      hage.getChunk(BlockPos.containing(at).getX() >> 4, BlockPos.containing(at).getZ() >> 4);
      p.teleportTo(hage, at.x, at.y, at.z, Set.of(), yaw, 0.0F, true);
   }

   private static boolean ticking(ServerPlayer p) {
      for (int dx = -28; dx <= 28; dx += 14) {
         for (int dz = -28; dz <= 28; dz += 14) {
            if (!p.level().isPositionEntityTicking(new BlockPos(p.getBlockX() + dx, p.getBlockY(), p.getBlockZ() + dz))) {
               return false;
            }
         }
      }

      return true;
   }

   private static String fmt(@Nullable Vec3 v) {
      return v == null ? "-" : String.format(Locale.ROOT, "(%.1f %.1f %.1f)", v.x, v.y, v.z);
   }

   @FunctionalInterface
   private interface ServerOpen {
      boolean open(ServerPlayer var1, Entity var2);
   }

   private static final class Track {
      final int id;
      @Nullable
      Vec3 last;
      @Nullable
      Vec3 talkEnd;
      boolean onScreen;
      boolean gone;
      float alpha = 1.0F;
      @Nullable
      Vec3 goneAt;
      boolean goneOnScreen;
      float goneAlpha;
      long goneTick = -1L;
      double cameraDist;
      int sinceTalk;
      final List<String> trace = new ArrayList<>();

      Track(int id) {
         this.id = id;
      }

      double walked() {
         return this.talkEnd != null && this.last != null ? Math.hypot(this.last.x - this.talkEnd.x, this.last.z - this.talkEnd.z) : 0.0;
      }
   }
}
