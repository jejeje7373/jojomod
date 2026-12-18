package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientMimosaSound;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class MimosaTowerStarterScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String BOOK = "mimosa";
   private static final String TRUTH = "mimosa_flower_of_truth";
   private final TowerRollUnlocksScenario tower = new TowerRollUnlocksScenario();
   private static final String FIELD = "mimosa_flowerbud_shot";
   private int target;
   private int patient;
   private int outside;
   private float health;
   private int food;
   private long castStart;
   private Difficulty difficulty;
   private PlayerMana mana;
   private MovePicks picks;
   private CameraType camera;
   private double master;
   private double voices;
   private Predicate<Minecraft> rangeLoaded;

   @Override
   public String description() {
      return "Fresh Mimosa tower award, Flowerfield first key, real contacts, earned Truth and saved Mimosa pages";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.tower.stageFreshTower(s);
      s.action(
         "fresh_mimosa_player",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               this.picks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
               this.mana = (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA);
               p.removeData(CloverAttachments.MOVE_PICKS);
               HageQa.result(
                  log,
                  "no_previous_edition_or_hearth_receipt",
                  CloverPlayerGrimoire.owned(p) == null
                     && !((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).known().contains("mimosa_flower_of_truth")
                     && !QuestService.finished(p, "prelude/m3"),
                  "level-one tower arrival"
               );
               return null;
            }
         )
      );
      TowerRollUnlocksScenario.openReceipt(s, "first", "mimosa", false);
      s.check(
         "fresh_receipt_shows_only_flowerfield",
         GrimoireRevealScreen.class,
         0.0F,
         mc -> {
            GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
            return "mimosa".equals(book.id())
               && book.spells().stream().filter(move -> !move.locked()).map(GrimoireRevealPaint.Move::icon).toList().equals(List.of("mimosa_flowerbud_shot"));
         }
      );
      s.capture("mimosa_tower_first_page", GrimoireRevealScreen.class, 0.2F);
      TowerRollUnlocksScenario.closeReceipt(s, "first");
      s.action(
         "validate_granted_edition",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CeremonyProgress receipt = CloverCeremony.progress(p);
               CloverGrimoires.Book book = CloverPlayerGrimoire.owned(p);
               List<String> written = GrimoirePathRules.steps("mimosa")
                  .stream()
                  .filter(step -> CloverPages.unlocked(p, step.move()))
                  .map(GrimoirePathRules.Step::move)
                  .toList();
               HageQa.result(
                  log,
                  "granted_receipt_and_playable_starter",
                  receipt.received()
                     && "mimosa".equals(receipt.book())
                     && book != null
                     && "mimosa".equals(book.id())
                     && book.move() != null
                     && "mimosa_flowerbud_shot".equals(book.move().id())
                     && CloverPages.page(p, book) == 0
                     && written.equals(List.of("mimosa_flowerbud_shot"))
                     && !QuestService.finished(p, "prelude/m3"),
                  "receipt=" + receipt.book() + " written=" + written
               );
               return null;
            }
         )
      );
      s.waitFor(
         "owner_has_registered_key_one",
         GAME,
         0.0F,
         8.0F,
         mc -> "mimosa".equals(ClientUnlocks.locks(mc.player).book())
            && HageQa.page(mc, "mimosa_flowerbud_shot") == 0
            && CloverPages.unlocked(mc.player, "mimosa_flowerbud_shot")
            && !CloverPages.unlocked(mc.player, "mimosa_flower_of_truth")
      );
      s.action("stand_on_yard_sill", GAME, 0.0F, (mc, log) -> {
         Vec3 stand = Objects.requireNonNull(SiteGround.anchor("yard", "cast_stand"), "Hage yard casting sill");
         this.rangeLoaded = HageQa.settled(stand.x, stand.z, 2);
         this.camera = mc.options.getCameraType();
         this.master = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
         this.voices = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).get();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0E-6);
         mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(1.0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.teleport(mc, stand.x, stand.y, stand.z, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      s.waitFor("range_loaded", GAME, 0.0F, 60.0F, mc -> this.rangeLoaded.test(mc));
      s.action("place_living_target", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.difficulty = p.level().getDifficulty();
         if (this.difficulty == Difficulty.PEACEFUL) {
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         }

         this.health = p.getHealth();
         this.food = p.getFoodData().getFoodLevel();
         p.setHealth(Math.min(this.health, p.getMaxHealth() * 0.45F));
         p.getFoodData().setFoodLevel(8);
         this.target = place(p, 5.0, -0.75, 100.0F, false);
         this.patient = place(p, 3.0, 1.0, 50.0F, true);
         this.outside = place(p, 5.0, 6.0, 100.0F, false);
         CloverMana.fill(p);
         return null;
      }));
      s.command("make_patient_team", GAME, 0.0F, "team add cloverFieldQa");
      s.command("patient_joins_caster", GAME, 0.0F, "team join cloverFieldQa @a[limit=1]");
      s.command("allied_patient", GAME, 0.0F, "team join cloverFieldQa @e[tag=field_qa_patient]");
      HageQa.drawBook(s, "tower_mimosa", "mimosa");
      int[] steady = new int[]{0};
      s.waitFor("crosshair_on_living_target", GAME, 0.0F, 10.0F, mc -> {
         Entity foe = mc.level.getEntity(this.target);
         return foe != null && ShoulderAimScenario.aimAt(mc, foe.position().add(0.0, 0.2, 0.0), steady);
      });
      s.action("press_first_battle_key", GAME, 0.0F, (mc, log) -> HageQa.castPage(mc, 0));
      s.waitFor("key_one_started_flowerfield", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flowerbud_shot".equals(cast.moveId())) {
            this.castStart = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor("grounded_field_releases_from_cast", GAME, 0.0F, 8.0F, mc -> this.events(mc).last("field_open") != null);
      s.waitFor("flowers_and_spiral_develop", GAME, 0.0F, 10.0F, mc -> mc.level.getGameTime() - this.castStart >= 29L);
      s.action(
         "measure_live_flowerfield_models",
         GAME,
         0.0F,
         (mc, audit) -> {
            MimosaFlowerfieldFrame frame = MimosaFlowerfieldFrame.sample(mc.player.getId(), this.castStart, 35);
            HageQa.result(
               audit,
               "flower_families_ground_and_spiral_draw_in_game",
               frame.flowers.size() == 4 && frame.leaves > 7 && frame.petals >= 20 && frame.highest > 4.5,
               "flowers=" + frame.flowers + " leaf beds=" + frame.leaves + " rising petals=" + frame.petals + " height=" + frame.highest
            );
            HageQa.result(
               audit,
               "traveling_swirl_playing_on_silent_backend",
               ClientMimosaSound.playing(mc.player.getId(), "mimosa_flowerbud_shot", "flowerfield_swirl"),
               "active native sound instance"
            );
         }
      );
      s.capture("flowerfield_third_person", GAME, 0.0F);
      s.action("request_near_view", GAME, 0.0F, (mc, log) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.capture("flowerfield_player_view", GAME, 0.08F);
      s.action("record_combat_camera", GAME, 0.0F, (mc, log) -> log.log("Actual player camera " + mc.options.getCameraType()));
      s.waitFor("travel_finishes", GAME, 0.0F, 10.0F, mc -> mc.level.getGameTime() - this.castStart >= 78L);
      s.action(
         "check_real_contacts",
         GAME,
         0.0F,
         (mc, log) -> {
            ClientMimosaEffects.Events events = this.events(mc);
            List<CloverMimosaEventPayload> hits = events.all("field_hit").stream().filter(e -> e.targetId() == this.target).toList();
            List<CloverMimosaEventPayload> heals = events.all("field_heal");
            List<CloverMimosaEventPayload> patientHeals = heals.stream().filter(e -> e.targetId() == this.patient).toList();
            List<CloverMimosaEventPayload> ownHeals = heals.stream().filter(e -> e.targetId() == mc.player.getId()).toList();
            HageQa.result(log, "release_on_lab_tick", events.last("field_open").tick() - this.castStart == 10L, events.last("field_open").toString());
            HageQa.result(
               log,
               "enemy_and_teammate_receive_successive_contacts",
               hits.size() >= 2
                  && hits.get(1).tick() - hits.getFirst().tick() == 10L
                  && patientHeals.size() >= 2
                  && patientHeals.get(1).tick() - patientHeals.getFirst().tick() == 10L
                  && !ownHeals.isEmpty(),
               "damage=" + hits + " ally=" + patientHeals + " caster=" + ownHeals
            );
            HageQa.onServer(
               mc,
               p -> {
                  LivingEntity foe = (LivingEntity)p.level().getEntity(this.target);
                  LivingEntity ally = (LivingEntity)p.level().getEntity(this.patient);
                  LivingEntity beyond = (LivingEntity)p.level().getEntity(this.outside);
                  HageQa.result(
                     log,
                     "damage_healing_and_outside_safety",
                     foe.getHealth() < 100.0F && ally.getHealth() > 50.0F && beyond.getHealth() == 100.0F,
                     "foe=" + foe.getHealth() + " ally=" + ally.getHealth() + " outside=" + beyond.getHealth()
                  );
                  foe.discard();
                  ally.discard();
                  beyond.discard();
                  if (this.difficulty == Difficulty.PEACEFUL) {
                     p.level().getServer().setDifficulty(this.difficulty, true);
                  }

                  p.setHealth(this.health);
                  p.getFoodData().setFoodLevel(this.food);
                  return null;
               }
            );
            HageQa.result(log, "renderer_survived_cast", !CloverMoveVfxRenderer.suppressed(), "both camera views");
            mc.options.setCameraType(this.camera);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
            mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(this.voices);
         }
      );
      s.command("remove_patient_team", GAME, 0.0F, "team remove cloverFieldQa");
      s.action(
         "earn_second_page",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverStats.setLevel(p, 3);
               CloverPages.refresh(p);
               HageQa.result(log, "level_three_alone_keeps_truth_locked", !CloverPages.unlocked(p, "mimosa_flower_of_truth"), "before Hearth");
               QuestQa.complete(p, "prelude/m3");
               CloverPages.refresh(p);
               HageQa.result(
                  log,
                  "hearth_and_level_three_write_truth",
                  CloverPages.unlocked(p, "mimosa_flower_of_truth") && !CloverPages.unlocked(p, "mimosa_healing_flower_touch"),
                  "earned second page"
               );
               return null;
            }
         )
      );
      HageQa.putAwayReveal(s, "earned_truth");
      MimosaSavedBookQa.add(s);
      s.action("restore_page_pick_and_mana", ClientAudit.AnyScreen.class, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.MOVE_PICKS, this.picks);
         p.setData(CloverAttachments.PLAYER_MANA, this.mana);
         return null;
      }));
      this.tower.restore(s);
      s.done(GAME, 0.2F);
   }

   private ClientMimosaEffects.Events events(Minecraft mc) {
      return ClientMimosaEffects.events(mc.player.getId(), this.castStart, "mimosa_flowerbud_shot");
   }

   private static int place(ServerPlayer p, double dx, double dz, float hp, boolean ally) {
      Husk mob = Objects.requireNonNull((Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND));
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      if (ally) {
         mob.addTag("field_qa_patient");
      }

      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      mob.setHealth(hp);
      mob.snapTo(p.getX() + dx, p.getY(), p.getZ() + dz, 90.0F, 0.0F);
      p.level().addFreshEntity(mob);
      return mob.getId();
   }
}
