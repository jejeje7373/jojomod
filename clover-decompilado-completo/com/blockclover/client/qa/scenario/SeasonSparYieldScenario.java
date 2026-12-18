package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthCombatActivity;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class SeasonSparYieldScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final SeasonSparYieldScenario.Lesson MAY = new SeasonSparYieldScenario.Lesson(
      "may", "prelude/may_first_to_yield", "prelude/may_mark", "square", "hage_may_asta", "return", 7
   );
   private static final SeasonSparYieldScenario.Lesson TRIAL = new SeasonSparYieldScenario.Lesson(
      "september", "prelude/sep_final_trial", "prelude/sep_inspect", "skull", "hage_trial_knight", "verdict", 9
   );
   private final int[] dialogueAim = new int[]{0};
   private final boolean trialOnly;
   private final FinalKnightSpellsQa spellChecks = new FinalKnightSpellsQa();
   private UUID ownerId;
   private boolean observingHits;
   private boolean restoreServer;
   private Entity originalCamera;
   private StoryClock storyClock;
   private QuestSave save;
   private PlayerStats stats;
   private ServerLevel home;
   private Vec3 homeAt;
   private ItemStack hand;
   private GameType mode;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private CameraType cameraType;
   private ArmorStand camera;
   private int savedFov;
   private double cameraAngle;
   private boolean addedNightVision;
   private long hageClock;
   private final Map<Integer, String> renderedWeapons = new HashMap<>();
   private final Map<String, String> previousBodies = new HashMap<>();
   private float initialHealth;
   private float initialAbsorption;
   private float yaw;
   private float pitch;
   private float entryHealth;
   private int initialFood;
   private long questXp;
   private long playerXp;
   private long swordDraws;
   private int originalStep;
   private Mob rival;
   private UUID firstRival;
   private int ordinaryHits;
   private float firstDamage;
   private final ArrayList<String> ownerDamage = new ArrayList<>();
   private final Consumer<Post> hit = event -> {
      if (event.getEntity() instanceof ServerPlayer owner && owner.getUUID().equals(this.ownerId) && !(event.getHealthDamage() <= 0.0F)) {
         this.ownerDamage
            .add(
               owner.level().getGameTime()
                  + " "
                  + event.getSource().type().msgId()
                  + " "
                  + event.getSource().getEntity()
                  + " HP "
                  + owner.getHealth()
                  + " at "
                  + owner.blockPosition()
            );
         if (event.getSource().getEntity() == this.rival) {
            if (this.ordinaryHits == 0) {
               this.firstDamage = event.getHealthDamage();
            }

            this.ordinaryHits++;
         }
      }
   };

   @Override
   public void cleanup(Minecraft mc) {
      try {
         this.spellChecks.cleanup(mc);
      } finally {
         this.restore(mc);
      }
   }

   public SeasonSparYieldScenario() {
      this(false);
   }

   public SeasonSparYieldScenario(boolean trialOnly) {
      this.trialOnly = trialOnly;
   }

   @Override
   public String description() {
      return "Both directions of May practice and the September trial, with rest and retry";
   }

   @Override
   public long timeoutSeconds() {
      return 270L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("ready_in_world", ANY, 0.0F, 80.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
         }
      });
      s.action("preserve_original_save", ANY, 0.0F, (mc, log) -> {
         if (mc.getSingleplayerServer().isPublished()) {
            throw new IllegalStateException("The gallery needs a private world to stage the clock and difficulty");
         } else {
            this.ownerId = mc.player.getUUID();
            this.originalCamera = mc.getCameraEntity();
            this.cameraType = mc.options.getCameraType();
            this.savedFov = (Integer)mc.options.fov().get();
            CharacterRenderer.observeFighterWeapons(this.renderedWeapons::put);
            this.server(mc, p -> {
               this.save = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
               this.storyClock = (StoryClock)p.getExistingDataOrNull(CloverQuests.STORY_CLOCK);
               this.stats = CloverStats.stats(p);
               MinecraftServer server = p.level().getServer();
               this.savedDifficulty = server.getWorldData().getDifficulty();
               this.home = p.level();
               this.homeAt = p.position();
               this.mode = p.gameMode();
               this.initialHealth = p.getHealth();
               this.initialAbsorption = p.getAbsorptionAmount();
               this.initialFood = p.getFoodData().getFoodLevel();
               this.hand = p.getMainHandItem().copy();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               this.hageClock = HageQa.hage(p).getDefaultClockTime();
               this.restoreServer = true;
               server.setDifficulty(Difficulty.NORMAL, true);
               p.removeData(CloverQuests.STORY_CLOCK);
               p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
               QuestQa.load(p, null);
               p.setGameMode(GameType.SURVIVAL);
               clock(p, 5200L);
               return null;
            });
            NeoForge.EVENT_BUS.addListener(Post.class, this.hit);
            this.observingHits = true;
         }
      });
      if (!this.trialOnly) {
         this.bout(s, MAY);
      }

      this.bout(s, TRIAL);
      if (this.trialOnly) {
         this.spellChecks.append(s);
      }

      s.action("restore_player", ANY, 0.0F, (mc, log) -> this.cleanup(mc));
      s.done(ANY, 0.1F);
   }

   private void restore(Minecraft mc) {
      if (this.observingHits) {
         NeoForge.EVENT_BUS.unregister(this.hit);
         this.observingHits = false;
      }

      if (this.cameraType != null) {
         CharacterRenderer.observeFighterWeapons(null);
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.setCameraEntity(
            (Entity)(this.originalCamera != null && this.originalCamera.level() == mc.level && !this.originalCamera.isRemoved()
               ? this.originalCamera
               : mc.player)
         );
         mc.options.setCameraType(this.cameraType);
         mc.options.fov().set(this.savedFov);
         this.cameraType = null;
      }

      if (this.restoreServer && mc.getSingleplayerServer() == this.home.getServer()) {
         onOwner(mc, this.ownerId, p -> {
            clock(p, this.hageClock);
            p.teleportTo(this.home, this.homeAt.x, this.homeAt.y, this.homeAt.z, Set.of(), this.yaw, this.pitch, true);
            p.setData(CloverQuests.QUEST_SAVE, this.save);
            if (this.storyClock == null) {
               p.removeData(CloverQuests.STORY_CLOCK);
            } else {
               p.setData(CloverQuests.STORY_CLOCK, this.storyClock);
            }

            QuestQa.load(p, null);
            CloverStats.set(p, this.stats);
            p.setGameMode(this.mode);
            p.setHealth(this.initialHealth);
            p.setAbsorptionAmount(this.initialAbsorption);
            p.getFoodData().setFoodLevel(this.initialFood);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
            if (this.addedNightVision) {
               p.removeEffect(MobEffects.NIGHT_VISION);
            }

            p.level().getServer().setDifficulty(this.savedDifficulty, true);
            this.restoreServer = false;
            return null;
         });
      }
   }

   private void bout(ClientAudit.Script s, SeasonSparYieldScenario.Lesson l) {
      String tag = l.month();
      s.action(tag + "_enter_active_quest_ring", ANY, 0.0F, (mc, log) -> this.server(mc, p -> {
         CloverStats.setRace(p, "human", "commoner");
         CloverStats.setLevel(p, l.level());
         QuestQa.reset(p);
         QuestQa.month(p, tag);
         QuestQa.complete(p, l.prerequisite());
         QuestQa.start(p, l.quest());
         QuestQa.step(p, l.quest());
         if (l == TRIAL) {
            QuestQa.step(p, l.quest());
         }

         if (!QuestQa.goTo(p, l.place())) {
            throw new IllegalStateException(l.place());
         } else {
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("yuno")));
            p.getFoodData().setFoodLevel(14);
            p.setAbsorptionAmount(0.0F);
            this.entryHealth = p.getMaxHealth() * 0.83F;
            p.setHealth(this.entryHealth);
            HealthCombatActivity.pursued(p);
            QuestState state = QuestService.state(p);
            this.questXp = state.xpEarned;
            this.playerXp = CloverStats.stats(p).xp();
            this.originalStep = state.quests.get(l.quest()).step;
            this.rival = null;
            this.firstRival = null;
            this.ordinaryHits = 0;
            return null;
         }
      }));
      s.waitFor(
         tag + "_fresh_owned_rival_and_full_health",
         ANY,
         0.0F,
         40.0F,
         mc -> this.server(
            mc,
            p -> {
               this.rival = Spars.rival(p);
               if (this.rival == null) {
                  HealthCombatActivity.hurt(p);
                  return false;
               } else {
                  FighterClaim claim = Combat.claimOf(this.rival);
                  HageQa.result(
                     s,
                     tag + "_opening",
                     l.kit().equals(claim.kit())
                        && p.getUUID().equals(claim.owner())
                        && Spars.yieldFraction(this.rival) == 0.0
                        && close(p.getHealth(), p.getMaxHealth())
                        && close(this.rival.getHealth(), this.rival.getMaxHealth())
                        && (l != TRIAL || Math.abs(this.rival.getMaxHealth() - CombatTable.get().kit(l.kit()).at(claim.level()).health()) < 0.001),
                     claim.kit()
                        + " "
                        + this.rival.getUUID()
                        + " owner "
                        + claim.owner()
                        + ", player "
                        + p.getHealth()
                        + ", rival "
                        + this.rival.getHealth()
                        + ", threshold "
                        + Spars.yieldFraction(this.rival)
                  );
                  if (this.trialOnly) {
                     HageQa.result(
                        s,
                        "trial_excludes_optional_razorback",
                        HageFieldEncounters.activeFoe(p, "matriarch") == null,
                        "Personal wallow encounter defers to the September trial"
                     );
                  }

                  this.firstRival = this.rival.getUUID();
                  QuestState state = QuestService.state(p);
                  this.ownerDamage.clear();
                  s.log(tag + " setup/open quest XP " + this.questXp + "/" + state.xpEarned + " player XP " + this.playerXp + "/" + CloverStats.stats(p).xp());
                  this.questXp = state.xpEarned;
                  this.playerXp = CloverStats.stats(p).xp();
                  p.lookAt(Anchor.EYES, this.rival.getEyePosition());
                  return true;
               }
            }
         )
      );
      s.action(
         tag + "_watch_real_draw",
         ANY,
         0.0F,
         (mc, log) -> {
            this.swordDraws = CharacterRenderer.worldSwordSubmits();
            this.renderedWeapons.clear();
            CloverTaskCamera.setQaAllowFirstPerson(true);
            this.camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            this.cameraAngle = Math.toRadians(68.0);
            mc.options.fov().set(31);
            if (l == TRIAL) {
               this.addedNightVision = this.server(
                  mc, p -> !p.hasEffect(MobEffects.NIGHT_VISION) && p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, false, false, false))
               );
               this.camera.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, false, false, false));
            }
         }
      );
      s.waitFor(
         tag + "_rendered_quest_rival",
         ANY,
         0.0F,
         20.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.level != null && mc.player != null && mc.level.getEntity(this.rival.getId()) != null) {
               this.sideView(mc);
               FighterPoses.Shown shown = FighterPoses.shown(this.rival.getId());
               FighterStance stance = (FighterStance)mc.level.getEntity(this.rival.getId()).getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
               String weapon = l == MAY ? "demon_slayer_sword" : "short_sword";
               if (shown != null
                  && stance != null
                  && l.kit().equals(stance.kit())
                  && weapon.equals(this.renderedWeapons.get(this.rival.getId()))
                  && (l != MAY || shown.pose().swordShown() && CharacterRenderer.worldSwordSubmits() > this.swordDraws)) {
                  if (this.trialOnly) {
                     NpcBooks.Sample book = NpcBooks.sample(this.rival.getId());
                     if (book == null || !book.edition().equals("knight_light") || book.open() < 0.98 || book.aura() <= 0.0) {
                        return false;
                     }

                     s.log("Examiner grimoire " + book.edition() + ", " + book.state() + ", open " + book.open() + ", aura " + book.aura());
                  }

                  if (!this.soleActor(s, mc, l, false, tag + "_single_weapon_bearer")) {
                     return false;
                  } else {
                     s.log(
                        tag
                           + " rendered "
                           + this.rival.getUUID()
                           + ", synced kit "
                           + stance.kit()
                           + ", mesh "
                           + weapon
                           + ", clip "
                           + shown.clip()
                           + ", Demon-Slayer submits "
                           + (CharacterRenderer.worldSwordSubmits() - this.swordDraws)
                     );
                     return true;
                  }
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      );
      s.capture(tag + "_quest_rival_weapon", ANY, 0.0F);
      if (l == TRIAL) {
         s.action("skull_examiner_sword_profile", ANY, 0.0F, (mc, log) -> {
            this.cameraAngle = Math.toRadians(97.0);
            this.sideView(mc);
         });
         s.capture("september_blade_profile", ANY, 0.15F);
      }

      s.waitFor(tag + "_natural_melee_or_page_reaches_owner", ANY, 0.0F, 55.0F, mc -> {
         this.sideView(mc);
         return this.server(mc, p -> this.ordinaryHits > 0);
      });
      s.capture(tag + "_quest_opponent_at_contact", ANY, 0.0F);
      s.action(
         tag + "_return_owner_camera",
         ANY,
         0.0F,
         (mc, log) -> {
            HageQa.result(
               log,
               tag + "_single_at_contact",
               this.soleActor(log, mc, l, false, tag + "_contact_bodies"),
               "owner-visible identities sampled on both sides at real contact"
            );
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(this.cameraType);
            mc.options.fov().set(this.savedFov);
            if (l == TRIAL && this.addedNightVision) {
               this.server(mc, p -> p.removeEffect(MobEffects.NIGHT_VISION));
               this.addedNightVision = false;
            }
         }
      );
      s.action(
         tag + "_owner_beaten",
         ANY,
         0.0F,
         (mc, log) -> this.server(
            mc,
            p -> {
               float from = p.getHealth();
               boolean landed = Combat.strike(this.rival, p, new Strike(1000.0F, 1, 0.0, Strike.Kind.MOVE, 0.0, null, 0.0, true));
               HageQa.result(
                  log,
                  tag + "_owner_dies_rival_yields",
                  this.firstDamage > 0.0F
                     && landed
                     && p.isDeadOrDying()
                     && (this.rival.isAlive() || this.rival.isRemoved())
                     && Combat.claimOf(this.rival).over()
                     && Spars.rival(p) == null,
                  "normal opponent hit "
                     + this.firstDamage
                     + "; before boundary "
                     + from
                     + ", after 1000 damage "
                     + p.getHealth()
                     + "/"
                     + p.getMaxHealth()
                     + ", rival over "
                     + Combat.claimOf(this.rival).over()
               );
               QuestState state = QuestService.state(p);
               QuestState.Progress progress = state.quests.get(l.quest());
               float resting = this.rival.getHealth();
               DamageSource rend = new DamageSource(p.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(CloverRevchiCombat.REND), p, p);
               boolean damaged = this.rival.hurtServer(p.level(), rend, 20.0F);
               HageQa.result(
                  log,
                  tag + "_loss_resets_to_talk",
                  p.isDeadOrDying()
                     && (this.rival.isAlive() || this.rival.isRemoved())
                     && !damaged
                     && close(this.rival.getHealth(), resting)
                     && progress.step == this.originalStep - 1
                     && progress.count == 0
                     && state.xpEarned == this.questXp
                     && CloverStats.stats(p).xp() == this.playerXp,
                  "dead "
                     + p.isDeadOrDying()
                     + ", rival alive "
                     + this.rival.isAlive()
                     + ", lingering damage accepted "
                     + damaged
                     + ", rival HP "
                     + resting
                     + "/"
                     + this.rival.getHealth()
                     + ", quest step "
                     + this.originalStep
                     + "->"
                     + progress.step
                     + " count "
                     + progress.count
                     + ", quest XP "
                     + this.questXp
                     + "/"
                     + state.xpEarned
                     + ", player XP "
                     + this.playerXp
                     + "/"
                     + CloverStats.stats(p).xp()
               );
               return null;
            }
         )
      );
      s.waitFor(tag + "_respawned", ANY, 0.2F, 20.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else {
            return mc.player.isAlive() && mc.gui.screen() == null && this.server(mc, p -> p.isAlive());
         }
      });
      s.action(tag + "_talk_again_and_return", ANY, 0.3F, (mc, log) -> this.server(mc, p -> {
         QuestQa.step(p, l.quest());
         if (!QuestQa.goTo(p, l.place())) {
            throw new IllegalStateException(l.place());
         } else {
            p.setHealth(this.entryHealth);
            HealthCombatActivity.pursued(p);
            return null;
         }
      }));
      s.waitFor(
         tag + "_full_health_retry",
         ANY,
         0.0F,
         30.0F,
         mc -> this.server(
            mc,
            p -> {
               Mob second = Spars.rival(p);
               if (second == null) {
                  return false;
               } else {
                  this.rival = second;
                  HageQa.result(
                     s,
                     tag + "_fair_retry",
                     close(p.getHealth(), p.getMaxHealth())
                        && close(this.rival.getHealth(), this.rival.getMaxHealth())
                        && p.getUUID().equals(Combat.claimOf(this.rival).owner())
                        && QuestService.state(p).quests.get(l.quest()).step == this.originalStep,
                     "first rival "
                        + this.firstRival
                        + ", rematch "
                        + this.rival.getUUID()
                        + ", HP "
                        + p.getHealth()
                        + "/"
                        + p.getMaxHealth()
                        + " and "
                        + this.rival.getHealth()
                        + "/"
                        + this.rival.getMaxHealth()
                  );
                  return true;
               }
            }
         )
      );
      if (this.trialOnly) {
         this.trialPhases(s);
      }

      s.action(
         tag + "_opponent_yields",
         ANY,
         0.0F,
         (mc, log) -> this.server(
            mc,
            p -> {
               float from = this.rival.getHealth();
               float floor = 1.0F;
               boolean landed = Combat.strike(p, this.rival, new Strike(1000.0F, 1, 0.0, Strike.Kind.MOVE, 0.0, null, 0.0, true));
               boolean repeat = Combat.strike(p, this.rival, Strike.hand(12.0, 1, 0.0));
               HageQa.result(
                  log,
                  tag + "_rival_floor",
                  landed && close(this.rival.getHealth(), floor) && this.rival.isAlive() && p.isAlive() && Combat.claimOf(this.rival).over() && !repeat,
                  "before " + from + ", after owner's 1000 damage " + this.rival.getHealth() + ", expected " + floor + ", repeat hit " + repeat
               );
               return null;
            }
         )
      );
      s.waitFor(
         tag + "_advance_once_and_restore",
         ANY,
         0.0F,
         4.0F,
         mc -> this.server(
            mc,
            p -> {
               if (Spars.rival(p) != null) {
                  return false;
               } else {
                  QuestState state = QuestService.state(p);
                  QuestData.Step step = QuestService.currentStep(p, l.quest());
                  s.log("Damage during bout and rest " + this.ownerDamage);
                  HageQa.result(
                     s,
                     tag + "_victory",
                     step != null
                        && l.reportStep().equals(step.id)
                        && state.quests.get(l.quest()).step == this.originalStep + 1
                        && state.quests.get(l.quest()).completions == 0
                        && state.xpEarned == this.questXp
                        && CloverStats.stats(p).xp() == this.playerXp
                        && restored(p.getHealth(), this.entryHealth, p.getMaxHealth()),
                     "step "
                        + (step == null ? "none" : step.id)
                        + ", completions "
                        + state.quests.get(l.quest()).completions
                        + ", quest XP "
                        + this.questXp
                        + "/"
                        + state.xpEarned
                        + ", player XP "
                        + this.playerXp
                        + "/"
                        + CloverStats.stats(p).xp()
                        + ", health "
                        + p.getHealth()
                        + "/"
                        + this.entryHealth
                  );
                  return true;
               }
            }
         )
      );
      if (l == TRIAL) {
         s.waitFor("examiner_returns_as_only_verdict_speaker", ANY, 0.0F, 22.0F, mc -> this.soleActor(s, mc, l, true, "single_skull_speaker_after_victory"));
         s.capture("september_returned_verdict_speaker", ANY, 0.1F);
         if (this.trialOnly) {
            s.waitFor("talk_to_examiner_and_receive_quest_reward", ANY, 0.0F, 50.0F, mc -> {
               RoadQuestScenario.closeChapterCards(mc);
               if (this.server(mc, p -> {
                  QuestState state = QuestService.state(p);
                  QuestState.Progress progress = state.quests.get(l.quest());
                  return progress.completions == 1 && state.xpEarned > this.questXp;
               })) {
                  return true;
               } else {
                  QuestDialoguePayload dialogue = QuestClientModel.dialogue();
                  if (dialogue == null || dialogue.replies().isEmpty()) {
                     JuneEncountersScenario.talkAtGuide(mc, "knight", this.dialogueAim);
                  } else if (mc.player.tickCount % 5 == 0) {
                     QuestClientModel.reply(dialogue.replies().getFirst().index());
                  }

                  return false;
               }
            });
            s.action("verdict_xp_receipt", ANY, 0.0F, (mc, audit) -> this.server(mc, p -> {
               QuestState state = QuestService.state(p);
               audit.log("Verdict XP " + this.questXp + " -> " + state.xpEarned + ", completions " + state.quests.get(l.quest()).completions);
               return null;
            }));
         }
      }
   }

   private void trialPhases(ClientAudit.Script s) {
      s.action("retry_initial_target", ANY, 0.0F, (mc, log) -> this.server(mc, p -> {
         log.log("Rematch before owner acquisition " + this.trialState(p));
         return null;
      }));

      for (int phase = 1; phase <= 2; phase++) {
         int wanted = phase;
         String intro = phase == 1 ? "knight_heaven_splitting_flash" : "knight_awakening";
         long[] thresholdAt = new long[1];
         long[] nextStrike = new long[1];
         boolean[] reportedWait = new boolean[1];
         boolean[] staged = new boolean[1];
         s.waitFor(
            intro + "_threshold",
            ANY,
            0.0F,
            30.0F,
            mc -> {
               CloverTaskCamera.setQaAllowFirstPerson(true);
               mc.setCameraEntity(mc.player);
               mc.options.setCameraType(wanted == 1 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
               return this.server(
                  mc,
                  p -> {
                     if (this.rival instanceof CloverFighter cf
                        && cf.brain() instanceof McBrain brain
                        && p.getUUID().equals(brain.kit().targetId())
                        && brain.kit().view().state() == KitBrain.State.FIGHT
                        && p.hasLineOfSight(this.rival)
                        && !(p.distanceToSqr(this.rival) > 9.0)
                        && !brain.kit().invulnerable()) {
                        long now = p.level().getGameTime();
                        if (now < nextStrike[0]) {
                           return false;
                        } else {
                           p.lookAt(Anchor.EYES, this.rival.getEyePosition());
                           float boundary = this.rival.getMaxHealth() * (wanted == 1 ? 0.66F : 0.33F);
                           if (!staged[0]) {
                              s.log(intro + " acquired owner before boundary " + this.trialState(p));
                              this.rival.setHealth(boundary + 1.0F);
                              staged[0] = true;
                           }

                           float before = this.rival.getHealth();
                           boolean landed = Combat.strike(p, this.rival, Strike.hand(4.0, 1, 0.0));
                           nextStrike[0] = now + 10L;
                           if (landed && !(this.rival.getHealth() >= boundary)) {
                              thresholdAt[0] = now;
                              s.log(intro + " owner strike HP " + before + " -> " + this.rival.getHealth() + "; " + this.trialState(p));
                              return true;
                           } else {
                              return false;
                           }
                        }
                     } else {
                        return false;
                     }
                  }
               );
            }
         );
         s.waitFor(
            intro + "_owner_and_server",
            ANY,
            0.0F,
            40.0F,
            mc -> {
               if (mc.level.getEntity(this.rival.getId()) instanceof Mob mob) {
                  FighterPhase shown = FighterPhase.of(mob);
                  return this.server(
                     mc,
                     p -> {
                        CloverCastService.Running running = CloverCastService.casting(this.rival);
                        if (shown != null && shown.index() == wanted && running != null && intro.equals(running.moveId())) {
                           long age = p.level().getGameTime() - running.startTick();
                           if (age < (wanted == 1 ? 17 : 30)) {
                              return false;
                           } else {
                              s.log(intro + " at cast tick " + age + ", client phase " + shown.index() + ", " + shown.stance());
                              return true;
                           }
                        } else {
                           if (!reportedWait[0]
                              && p.level().getGameTime() - thresholdAt[0] >= 140L
                              && this.rival instanceof CloverFighter fighter
                              && fighter.brain() instanceof McBrain brain) {
                              reportedWait[0] = true;
                              s.log(
                                 intro
                                    + " waiting at "
                                    + p.level().getGameTime()
                                    + ", server phase "
                                    + FighterPhase.of(this.rival)
                                    + ", client phase "
                                    + shown
                                    + ", cast "
                                    + running
                                    + ", "
                                    + this.trialState(p)
                                    + ", motor "
                                    + brain.kit().view()
                              );
                           }

                           return false;
                        }
                     }
                  );
               } else {
                  return false;
               }
            }
         );
         s.capture(intro + "_native", ANY, 0.0F);
      }

      s.waitFor(
         "planted_swords_mantle_and_free_camera",
         ANY,
         0.0F,
         20.0F,
         mc -> {
            if (!(mc.level.getEntity(this.rival.getId()) instanceof Mob body)) {
               return false;
            } else {
               FighterPhase phasex = FighterPhase.of(body);
               return phasex != null
                  && phasex.arena() != null
                  && phasex.arena().swords() == 12
                  && mc.level.getGameTime() >= phasex.arena().from()
                  && mc.getCameraEntity() == mc.player
                  && this.server(mc, p -> CloverModeService.in(this.rival, "knight_light_mantle"));
            }
         }
      );
      s.capture("enraged_arena_native", ANY, 0.0F);
   }

   private String trialState(ServerPlayer owner) {
      UUID target = this.rival instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain ? brain.kit().targetId() : null;
      return "tick "
         + owner.level().getGameTime()
         + ", HP "
         + this.rival.getHealth()
         + "/"
         + this.rival.getMaxHealth()
         + ", target "
         + target
         + ", actor "
         + this.rival.position()
         + ", owner "
         + owner.position()
         + ", distance "
         + owner.distanceTo(this.rival)
         + ", sight "
         + owner.hasLineOfSight(this.rival)
         + ", cast "
         + CloverCastService.casting(this.rival)
         + ", phase "
         + FighterPhase.of(this.rival);
   }

   private boolean soleActor(ClientAudit.Script audit, Minecraft mc, SeasonSparYieldScenario.Lesson lesson, boolean speaker, String tag) {
      String npc = lesson == MAY ? "asta" : "knight";
      String fighter = "fighter_" + npc;
      Set<String> ids = Set.of(npc, fighter);
      List<SeasonSparYieldScenario.Body> client = mc.level
         .getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(20.0), person -> ids.contains(person.npcId()) && !person.isInvisible())
         .stream()
         .map(person -> new SeasonSparYieldScenario.Body(person.npcId(), person.getUUID()))
         .toList();
      List<SeasonSparYieldScenario.Body> server = this.server(
         mc,
         p -> p.level()
            .getEntitiesOfClass(
               CloverPerson.class,
               p.getBoundingBox().inflate(20.0),
               person -> ids.contains(person.npcId()) && person.broadcastToPlayer(p) && !person.isInvisible()
            )
            .stream()
            .map(person -> new SeasonSparYieldScenario.Body(person.npcId(), person.getUUID()))
            .toList()
      );
      boolean unique = client.size() == 1
         && server.equals(client)
         && (
            speaker
               ? client.getFirst().npc().equals(npc) && client.getFirst().id().equals(this.rival.getUUID())
               : client.getFirst().equals(new SeasonSparYieldScenario.Body(fighter, this.rival.getUUID()))
         );
      String identities = "server " + server + ", client " + client;
      if (!identities.equals(this.previousBodies.put(tag, identities))) {
         audit.log(tag + " " + identities);
      }

      return unique;
   }

   private static boolean close(float a, float b) {
      return Math.abs(a - b) < 0.001F;
   }

   private static boolean restored(float health, float entry, float max) {
      return health >= entry - 0.001F && health <= entry + 0.02F * max;
   }

   private static void clock(ServerPlayer player, long time) {
      MinecraftServer server = player.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "execute in blockclover:hage run time set " + time);
   }

   private void sideView(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         Entity rivalView = mc.level.getEntity(this.rival.getId());
         if (rivalView != null) {
            Vec3 focus = rivalView.position().add(0.0, 1.1, 0.0);
            Vec3 toward = mc.player.position().subtract(rivalView.position()).multiply(1.0, 0.0, 1.0).normalize();
            if (toward.lengthSqr() < 0.01) {
               toward = new Vec3(1.0, 0.0, 0.0);
            }

            double front = 3.05 * Math.cos(this.cameraAngle);
            double side = 3.05 * Math.sin(this.cameraAngle);
            Vec3 eye = focus.add(toward.scale(front)).add(-toward.z * side, 0.4, toward.x * side);
            Vec3 to = focus.subtract(eye);
            float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
            this.camera.snapTo(eye.x, eye.y - this.camera.getEyeHeight(), eye.z, yaw, pitch);
            this.camera.setYHeadRot(yaw);
            this.camera.xRotO = pitch;
            this.camera.yRotO = yaw;
            this.camera.yHeadRotO = yaw;
            mc.setCameraEntity(this.camera);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      }
   }

   private <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      return onOwner(mc, this.ownerId, work);
   }

   static <T> T onOwner(Minecraft mc, UUID owner, Function<ServerPlayer, T> work) {
      IntegratedServer server = mc.getSingleplayerServer();

      try {
         return (T)server.submit(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(owner);
            if (p == null) {
               throw new IllegalStateException("The gallery owner is no longer connected");
            } else {
               return work.apply(p);
            }
         }).get(20L, TimeUnit.SECONDS);
      } catch (Exception var5) {
         throw new IllegalStateException(var5);
      }
   }

   private record Body(String npc, UUID id) {
   }

   private record Lesson(String month, String quest, String prerequisite, String place, String kit, String reportStep, int level) {
   }
}
