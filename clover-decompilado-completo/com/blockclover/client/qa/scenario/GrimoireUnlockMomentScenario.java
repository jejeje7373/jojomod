package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.unlock.UnlockCaption;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.UnlockCaptionPaint;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.FighterKits;
import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.UnlockDisplayPayload;
import com.blockclover.network.UnlockShownPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Encounters;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class GrimoireUnlockMomentScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String M3 = "prelude/m3";
   private static final String M4 = "prelude/m4";
   private static final String JUL = "prelude/jul_wolves";
   private String savedStory;
   private PlayerStats savedStats;
   private CloverPlayerGrimoire savedBooks;
   private UnlockMarks savedMarks;
   private ItemStack savedHand;
   private int relogAt;
   private long earnedBeforeSheet;
   private CloverPerson yardSpeaker;
   private Vec3 feet;
   private float hostileHealthAfterReading;
   private Mob hostile;
   private Mob boar;
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPosition;
   private float originalYaw;
   private float originalPitch;
   private GameType originalMode;
   private Difficulty originalDifficulty = Difficulty.NORMAL;
   private float originalAbsorption;
   private RoadTrinkets.Collection originalTrinkets;
   private CameraType originalView;
   private boolean glideIn;
   private boolean glideOut;

   @Override
   public String description() {
      return "Earned grimoire unlock in battle, two protected first-person leaves, authored close, resumable reading";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static QuestState story(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      if (state == null) {
         throw new IllegalStateException("the story is off in this world");
      } else {
         return state;
      }
   }

   private static List<String> pending(Minecraft mc) {
      return server(mc, p -> List.copyOf(((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending()));
   }

   private static boolean inFrame(Minecraft mc, CloverBookFloatRenderer.UnlockSample u) {
      Vec3 to = u.book().subtract(mc.player.getEyePosition(1.0F));
      return to.length() < 1.0 && to.normalize().dot(mc.player.getViewVector(1.0F)) > Math.cos(Math.toRadians(25.0));
   }

   private void readAndWrite(ClientAudit.Script s, String book, String element) {
      s.waitFor(book + "_first_person", GAME, 0.0F, 4.0F, mc -> {
         double z = CloverTaskCamera.state()[1];
         this.glideIn = this.glideIn | (z > 0.03 && z < 0.97 && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK);
         return mc.options.getCameraType() == CameraType.FIRST_PERSON && CloverTaskCamera.state()[0] >= 0.999 && CloverTaskCamera.hidesLocalPlayer(mc.player);
      });
      s.waitFor(book + "_book_in_frame_open_aura", GAME, 0.0F, 3.0F, mc -> {
         CloverBookFloatRenderer.UnlockSample u = CloverBookFloatRenderer.unlockSample();
         return u != null && u.firstPerson() && inFrame(mc, u) && u.openDegrees() > 150.0 && u.aura() > 0.3 && element.equals(u.element());
      });
      s.waitFor(book + "_pen_on_page", GAME, 0.0F, 5.0F, mc -> {
         CloverBookFloatRenderer.UnlockSample u = CloverBookFloatRenderer.unlockSample();
         return u != null && u.pen() && u.head() > 90 && u.head() < 200 && u.inked() > 500 && u.quads() > 0;
      });
      s.capture(book + "_writing", GAME, 0.0F);
   }

   private void lit(ClientAudit.Script s, String name, boolean lines) {
      s.waitFor(name + "_waits_for_key", GAME, 0.0F, 6.0F, mc -> {
         CloverBookFloatRenderer.UnlockSample u = CloverBookFloatRenderer.unlockSample();
         return UnlockMoment.state()[4] == 1.0 && u != null && u.head() == 255 && !u.pen() && (lines ? u.inkLight() > 0.7 : u.foil() > 0.9);
      });
      s.capture(name + "_lit", GAME, 0.4F);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage_three_of_four_lesson_boars", GAME, 1.0F, (mc, log) -> server(mc, p -> {
         this.originalDimension = p.level().dimension();
         this.originalPosition = p.position();
         this.originalYaw = p.getYRot();
         this.originalPitch = p.getXRot();
         this.originalMode = p.gameMode.getGameModeForPlayer();
         this.originalDifficulty = p.level().getServer().getWorldData().getDifficulty();
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         this.originalAbsorption = p.getAbsorptionAmount();
         this.originalTrinkets = (RoadTrinkets.Collection)p.getData(CloverAttachments.ROAD_TRINKETS);
         this.originalView = mc.options.getCameraType();
         this.savedStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.savedStats = CloverStats.stats(p);
         this.savedBooks = CloverPlayerGrimoire.of(p);
         this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
         this.savedHand = p.getMainHandItem().copy();
         PagePresentation.clear(p);
         RevchiAmbushCutscene.stopCommand(p);
         HageOverlookCutscene.stopCommand(p);
         p.removeAllEffects();
         p.setAbsorptionAmount(0.0F);
         p.removeData(CloverAttachments.ROAD_TRINKETS);
         p.setInvulnerable(false);
         p.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(p);
         QuestQa.goTo(p, "f_sv");
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
         p.removeData(CloverAttachments.PAGE_BOOKMARKS);
         CloverStats.setLevel(p, 7);
         story(p).flags.put(QuestRules.doneFlag("prelude/m3"), true);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
         QuestQa.start(p, "prelude/m4");
         QuestState.Progress progress = story(p).quests.get("prelude/m4");
         progress.step = QuestLoader.data().quest("prelude/m4").steps.size() - 1;
         progress.count = 3;
         story(p).flags.put(QuestRules.doneFlag("prelude/jul_wolves"), true);
         QuestService.saveSiteState(p);
         CloverMana.fill(p);
         p.setHealth(p.getMaxHealth());
         return null;
      }));
      s.command("daylight", GAME, 0.0F, "execute in blockclover:hage run time set noon");
      s.command("clear_sky", GAME, 0.0F, "execute in blockclover:hage run weather clear");
      s.waitFor(
         "last_boar_spawned_and_both_leaves_locked",
         GAME,
         0.0F,
         30.0F,
         mc -> server(
            mc,
            p -> Encounters.foes(p).size() == 1
               && !CloverPages.unlocked(p, "mimosa_healing_flower_touch")
               && !CloverPages.unlocked(p, "mimosa_magic_flower_guidepost")
         )
      );
      s.action("battle_mode", GAME, 0.0F, (mc, log) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("in_battle", GAME, 0.0F, 4.0F, mc -> BattleMode.on());
      s.action("position_final_boar_for_real_attack", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         this.boar = Encounters.foes(p).getFirst();
         this.boar.setNoAi(true);
         this.boar.snapTo(p.getX(), p.getY(), p.getZ() + 1.65, 180.0F, 0.0F);
         this.boar.setHealth(0.1F);
         this.boar.invulnerableTime = 0;
         p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0.0F, 12.0F);
         this.hostile = FighterKits.spawn(p.level(), "boar", p.position().add(-12.0, 0.0, -2.0), 0.0F, p.getUUID());
         if (this.hostile != null && FighterKits.attach(this.hostile, "boar", 2, p.getUUID())) {
            this.hostile.setTarget(p);
            p.invulnerableTime = 0;
            HageQa.result(log, "enemy_hit_before_unlock", p.hurtServer(p.level(), p.damageSources().mobAttack(this.hostile), 2.0F), p.getHealth() + "");
            return null;
         } else {
            throw new IllegalStateException("Hage boar could not be spawned for the live-hostile fixture");
         }
      }));
      s.action("attack_key_against_last_boar", GAME, 1.2F, (mc, log) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      long[] nextAttack = new long[]{0L};
      s.waitFor("boar_defeated_normally", GAME, 0.0F, 8.0F, mc -> {
         if (server(mc, p -> !this.boar.isAlive())) {
            return true;
         } else {
            long now = mc.level.getGameTime();
            if (now >= nextAttack[0]) {
               KeyMapping.click(mc.options.keyAttack.getKey());
               nextAttack[0] = now + 16L;
            }

            return false;
         }
      });
      s.action(
         "record_authored_quest_credit",
         GAME,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               HageQa.result(
                  log,
                  "owned_lesson_kill_finished_m4",
                  QuestRules.isDone(story(p), "prelude/m4"),
                  "boar hp="
                     + this.boar.getHealth()
                     + " step="
                     + story(p).quests.get("prelude/m4").step
                     + " count="
                     + story(p).quests.get("prelude/m4").count
                     + " pages="
                     + p.getData(CloverAttachments.PAGE_LOCKS)
               );
               return null;
            }
         )
      );
      s.waitFor(
         "earned_unlock_opens_automatically_in_battle",
         GAME,
         0.0F,
         10.0F,
         mc -> BattleMode.on()
            && UnlockMoment.active()
            && server(mc, p -> QuestRules.isDone(story(p), "prelude/m4") && PagePresentation.active(p))
            && UnlockMoment.moves().equals(List.of("mimosa_healing_flower_touch", "mimosa_magic_flower_guidepost"))
      );
      s.action(
         "attempt_early_skip_spoof_and_damage",
         GAME,
         0.0F,
         (mc, log) -> {
            ClientAudit.Script.tapKey(mc, 256);
            ClientAudit.Script.tapKey(mc, 257);
            ClientPacketDistributor.sendToServer(
               new UnlockDisplayPayload(((PagePresentation.Clock)mc.player.getData(CloverAttachments.PAGE_CLOCK)).token(), false), new CustomPacketPayload[0]
            );
            server(
               mc,
               p -> {
                  PagePresentation.Clock clock = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
                  PagePresentation.advance(p, clock.moves().getFirst());
                  PagePresentation.advance(p, clock.moves().getLast());
                  PagePresentation.ready(p);
                  HageQa.result(
                     log,
                     "repeated_requests_cannot_skip_or_extend",
                     clock.equals(p.getData(CloverAttachments.PAGE_CLOCK)) && ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending().size() == 2,
                     clock.toString()
                  );
                  float hp = p.getHealth();
                  float opponentHp = this.hostile.getHealth();
                  HageQa.result(
                     log,
                     "living_hostile_still_targeting_reader",
                     this.hostile.isAlive() && this.hostile.getTarget() == p,
                     "distance=" + this.hostile.distanceTo(p)
                  );
                  HageQa.result(
                     log,
                     "protected_player_attack_rejected",
                     !this.hostile.hurtServer(p.level(), p.damageSources().playerAttack(p), 4.0F) && this.hostile.getHealth() == opponentHp,
                     opponentHp + " -> " + this.hostile.getHealth()
                  );
                  p.invulnerableTime = 0;
                  HageQa.result(
                     log,
                     "incoming_attack_and_periodic_fire_wither_blocked",
                     !p.hurtServer(p.level(), p.damageSources().mobAttack(this.hostile), 4.0F)
                        && !p.hurtServer(p.level(), p.damageSources().onFire(), 3.0F)
                        && !p.hurtServer(p.level(), p.damageSources().wither(), 3.0F)
                        && p.getHealth() == hp,
                     hp + " -> " + p.getHealth()
                  );
                  float lethalWither = p.getMaxHealth() * 4.0F;
                  HageQa.result(
                     log,
                     "lethal_wither_tick_keeps_reader_alive",
                     !p.hurtServer(p.level(), p.damageSources().wither(), lethalWither) && p.isAlive() && p.getHealth() == hp,
                     lethalWither + " incoming at " + hp + " health"
                  );
                  CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(p);
                  int selected = CloverPages.page(p, equipped);
                  HageQa.result(
                     log,
                     "server_refuses_cast_during_reading",
                     !CloverPages.cast(p, selected == 0 ? 1 : 0) && CloverPages.page(p, equipped) == selected,
                     "unchanged selection " + selected
                  );
                  this.feet = p.position();
                  p.setPos(this.feet.add(0.7, 0.0, 0.0));
                  return null;
               }
            );
         }
      );
      s.check(
         "late_pause_packet_cannot_drop_protection_in_combat",
         GAME,
         0.2F,
         mc -> server(mc, p -> PagePresentation.active(p) && !p.hurtServer(p.level(), p.damageSources().wither(), 3.0F))
      );
      s.waitFor(
         "anchored_and_no_escape_menu",
         GAME,
         0.0F,
         3.0F,
         mc -> mc.gui.screen() == null && server(mc, p -> PagePresentation.active(p) && p.position().distanceToSqr(this.feet) < 0.01)
      );
      this.readAndWrite(s, "mimosa", "plant");
      this.lit(s, "mimosa", false);
      s.check("first_earned_caption", GAME, 0.0F, mc -> {
         UnlockCaptionPaint.Model m = UnlockCaption.shown();
         return m != null && m.id().equals("mimosa_healing_flower_touch") && "1 OF 2".equals(m.count());
      });
      s.check("hostile_bars_and_target_marker_clear_of_the_page", GAME, 0.0F, mc -> EnemyBars.shown().isEmpty() && EnemyBars.shownTarget() < 0);
      s.action("continue_only_first_leaf", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 257));
      s.waitFor(
         "second_leaf_after_real_continue",
         GAME,
         0.0F,
         4.0F,
         mc -> UnlockMoment.active() && UnlockMoment.state()[1] == 1.0 && pending(mc).equals(List.of("mimosa_magic_flower_guidepost"))
      );
      s.capture("mimosa_second_leaf", GAME, 0.25F);
      s.action("free_look", GAME, 0.0F, (mc, log) -> mc.player.turn(160.0, 15.0));
      s.waitFor("book_follows_the_look", GAME, 0.3F, 2.0F, mc -> {
         CloverBookFloatRenderer.UnlockSample u = CloverBookFloatRenderer.unlockSample();
         return u != null && inFrame(mc, u);
      });
      this.lit(s, "mimosa_page_2", false);
      s.action("attempt_dismiss_on_final_leaf", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 256));
      s.check("closing_cannot_skip_final_read", GAME, 0.0F, mc -> UnlockMoment.active() && mc.gui.screen() == null && server(mc, PagePresentation::active));
      s.waitFor("automatic_close_keeps_battle", GAME, 0.0F, 8.0F, mc -> {
         double z = CloverTaskCamera.state()[1];
         this.glideOut |= z > 0.03 && z < 0.97;
         return !UnlockMoment.active() && BattleMode.on() && pending(mc).isEmpty() && !server(mc, PagePresentation::active);
      });
      s.check("camera_glided_both_ways", GAME, 0.0F, mc -> this.glideIn && this.glideOut);
      s.action(
         "damage_resumes_at_authored_close",
         GAME,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               float hp = p.getHealth();
               p.invulnerableTime = 0;
               boolean damage = p.hurtServer(p.level(), p.damageSources().mobAttack(this.hostile), 2.0F);
               String diag = " sceneActive="
                  + CloverTaskLock.sceneActive(p)
                  + " page="
                  + PagePresentation.active(p)
                  + " revchi="
                  + RevchiAmbushCutscene.active(p)
                  + " overlook="
                  + HageOverlookCutscene.active(p)
                  + " abs="
                  + p.getAbsorptionAmount()
                  + " invuln="
                  + p.isInvulnerable();
               HageQa.result(log, "hostile_damage_after_final_close", damage && p.getHealth() < hp, hp + " -> " + p.getHealth() + diag);
               hp = p.getHealth();
               p.invulnerableTime = 0;
               boolean periodic = p.hurtServer(p.level(), p.damageSources().wither(), 2.0F);
               HageQa.result(log, "periodic_damage_after_final_close", periodic && p.getHealth() < hp, hp + " -> " + p.getHealth() + diag);
               this.hostile.setNoAi(true);
               this.hostile.snapTo(p.getX(), p.getY(), p.getZ() + 1.45, 180.0F, 0.0F);
               p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0.0F, 12.0F);
               this.hostileHealthAfterReading = this.hostile.getHealth();
               return null;
            }
         )
      );
      long[] afterCloseAttack = new long[]{0L};
      s.waitFor("ordinary_attack_can_hit_the_surviving_boar_again", GAME, 0.7F, 8.0F, mc -> {
         if (server(mc, p -> this.hostile.getHealth() < this.hostileHealthAfterReading)) {
            return true;
         } else {
            long now = mc.level.getGameTime();
            if (now >= afterCloseAttack[0]) {
               KeyMapping.click(mc.options.keyAttack.getKey());
               afterCloseAttack[0] = now + 16L;
            }

            return false;
         }
      });
      s.action("clear_encounter_after_ordinary_hit", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         this.hostile.discard();
         return null;
      }));
      s.waitFor("spell_can_cast_after_ordinary_hit_stun", GAME, 0.0F, 6.0F, mc -> server(mc, p -> CloverPages.cast(p, 0)));
      s.action("stage_heath_before_level_gate", GAME, 1.0F, (mc, log) -> server(mc, p -> {
         QuestQa.goTo(p, "yard");
         story(p).flags.remove(QuestRules.doneFlag("prelude/jul_wolves"));
         QuestService.saveSiteState(p);
         CloverStats.setLevel(p, 3);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
         return null;
      }));
      s.waitFor(
         "actual_yard_speaker_present",
         GAME,
         0.0F,
         20.0F,
         mc -> server(
            mc,
            p -> {
               this.yardSpeaker = (CloverPerson)p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(80.0), person -> person.npcId().equals("asta") && person.isAlive())
                  .stream()
                  .findFirst()
                  .orElse(null);
               if (this.yardSpeaker == null) {
                  return false;
               } else {
                  p.connection.teleport(this.yardSpeaker.getX() + 1.5, this.yardSpeaker.getY(), this.yardSpeaker.getZ(), 0.0F, 4.0F);
                  return true;
               }
            }
         )
      );
      s.action("front_camera_before_reading", GAME, 0.1F, (mc, log) -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
      s.action("earn_heath_page_from_xp", GAME, 0.1F, (mc, log) -> server(mc, p -> {
         CloverStats.addXp(p, 1500L);
         return null;
      }));
      s.waitFor(
         "heath_first_person_before_disconnect",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.options.getCameraType() == CameraType.FIRST_PERSON
            && UnlockMoment.active()
            && "heath".equals(ClientUnlocks.locks(mc.player).book())
            && UnlockMoment.state()[0] > 2.0
      );
      s.action("story_speaker_takes_over", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         HageQa.result(log, "genuine_yard_dialogue_opens", QuestService.openDialogue(p, "asta", this.yardSpeaker, "yard"), "");
         return null;
      }));
      s.waitFor(
         "dialogue_pauses_server_clock_and_restores_front_view",
         GAME,
         0.0F,
         8.0F,
         mc -> QuestHud.talking()
            && !UnlockMoment.active()
            && !server(mc, PagePresentation::active)
            && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT
      );
      s.action("finish_conversation", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         QuestService.endDialogue(p, QuestDialogueEndPayload.Reason.CLOSED);
         return null;
      }));
      s.waitFor(
         "same_heath_leaf_resumes",
         GAME,
         0.0F,
         8.0F,
         mc -> UnlockMoment.active()
            && mc.options.getCameraType() == CameraType.FIRST_PERSON
            && server(mc, p -> ((PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK)).elapsed() > 20)
      );
      s.action("disconnect_during_ink", GAME, 0.0F, (mc, log) -> {
         this.relogAt = server(mc, p -> ((PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK)).age(p.level().getGameTime()));
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("world_closed", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "rejoin_same_save",
         ClientAudit.AnyScreen.class,
         0.2F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor(
         "unseen_leaf_resumes_without_a_new_protection_budget",
         GAME,
         0.0F,
         100.0F,
         mc -> UnlockMoment.active()
            && server(
               mc,
               p -> ((PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK)).elapsed() >= this.relogAt
                  && ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending().size() == 1
            )
      );
      this.lit(s, "heath", false);
      s.waitFor("heath_finite_close_after_rejoin", GAME, 0.0F, 9.0F, mc -> !UnlockMoment.active() && pending(mc).isEmpty());
      s.check(
         "server_and_camera_released",
         GAME,
         0.3F,
         mc -> !server(mc, PagePresentation::active)
            && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT
            && !CloverTaskCamera.hidesLocalPlayer(mc.player)
      );
      s.waitFor("rejoin_restores_previous_drawn_book_on_both_sides", GAME, 0.0F, 4.0F, mc -> BattleMode.on() && server(mc, CloverMeleeCombo::bookBattle));
      s.action("stow_before_another_earned_page", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor("book_stowed_on_both_sides", GAME, 0.0F, 4.0F, mc -> !BattleMode.on() && !server(mc, CloverMeleeCombo::bookBattle));
      s.action(
         "earn_stowed_asta_page_then_open_e_after_ready",
         GAME,
         0.0F,
         (mc, log) -> {
            this.earnedBeforeSheet = server(mc, p -> {
               CloverStats.setLevel(p, 3);
               CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
               CloverStats.addXp(p, 1500L);
               return p.level().getGameTime();
            });
            ClientPacketDistributor.sendToServer(
               new UnlockShownPayload("", mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT), new CustomPacketPayload[0]
            );
            ClientAudit.Script.tapKey(mc, 69);
         }
      );
      s.waitFor(
         "e_sheet_outlasts_full_page_without_consuming_it",
         CloverStatSheetScreen.class,
         0.0F,
         35.0F,
         mc -> server(
               mc,
               p -> p.level().getGameTime() - this.earnedBeforeSheet > 220L
                  && !PagePresentation.active(p)
                  && ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending().contains("asta_demon_slayer_flank_lunge")
            )
            && !UnlockMoment.active()
            && !BattleMode.on()
      );
      s.check("unseen_offer_keeps_survival_damage_live", CloverStatSheetScreen.class, 0.0F, mc -> server(mc, p -> {
         PagePresentation.Clock offer = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
         p.invulnerableTime = 0;
         return offer.since() == -1L && offer.book().equals("asta") && p.hurtServer(p.level(), p.damageSources().wither(), 2.0F);
      }));
      s.key("close_e_to_display_earned_leaf", CloverStatSheetScreen.class, 0.0F, 69);
      s.waitFor(
         "stowed_book_gets_its_earned_reveal",
         GAME,
         0.0F,
         8.0F,
         mc -> UnlockMoment.active() && !BattleMode.on() && UnlockMoment.moves().contains("asta_demon_slayer_flank_lunge")
      );
      this.lit(s, "asta", true);
      s.waitFor(
         "stowed_preference_remains_after_end",
         GAME,
         0.0F,
         8.0F,
         mc -> !UnlockMoment.active() && !BattleMode.on() && !server(mc, CloverMeleeCombo::bookBattle) && !server(mc, PagePresentation::active)
      );
      s.action("restore", GAME, 0.5F, (mc, log) -> server(mc, p -> {
         PagePresentation.clear(p);
         ServerLevel level = p.level().getServer().getLevel(this.originalDimension);
         p.teleportTo(level, this.originalPosition.x, this.originalPosition.y, this.originalPosition.z, Set.of(), this.originalYaw, this.originalPitch, true);
         p.setGameMode(this.originalMode);
         p.level().getServer().setDifficulty(this.originalDifficulty, true);
         p.setAbsorptionAmount(this.originalAbsorption);
         if (this.originalTrinkets != null) {
            p.setData(CloverAttachments.ROAD_TRINKETS, this.originalTrinkets);
         }

         QuestQa.load(p, this.savedStory);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
         p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
         CloverStats.set(p, this.savedStats);
         CloverPages.refresh(p);
         return null;
      }));
      s.action("restore_camera", GAME, 0.1F, (mc, log) -> mc.options.setCameraType(this.originalView));
      s.done(GAME, 1.0F);
   }
}
