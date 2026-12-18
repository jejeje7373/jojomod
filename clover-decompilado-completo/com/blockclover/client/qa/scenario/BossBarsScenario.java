package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.BossBars;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleModeRules;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.combat.BossBarRules;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ControlLockPayload;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.FighterBrain;
import com.blockclover.party.PartyPayloads;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.StoryClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class BossBarsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private static final String REVCHI = "chain_bandit";
   private static final String TRIAL = "hage_trial_knight";
   private final List<Mob> actors = new ArrayList<>();
   private UUID owner;
   private Mob revchi;
   private Mob knight;
   private int bossId;
   private int normalId;
   private int eliteId;
   private int knightId;
   private double damaged;
   private long firstChip = -1L;
   private long nextStrike;
   private boolean held;
   private boolean eased;
   private CameraType view;
   private int fov;
   private boolean hidden;
   private boolean invulnerable;
   private boolean advanceTime;
   private boolean advanceWeather;
   private ServerLevel home;
   private Vec3 position;
   private float yaw;
   private float pitch;
   private GameType mode;
   private Difficulty difficulty;
   private StoryClock storyClock;
   private long dayTime;
   private BossBarsScenario.SavedHud savedHud;

   @Override
   public String description() {
      return "Revchi and two overhead tiers, arena exit and return, final trial phases and yield";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.InLevel.class, 0.0F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            return mc.player != null && mc.player.tickCount >= 40 && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.action("tower_lane", GAME, 0.0F, (mc, log) -> {
         if (mc.getSingleplayerServer().isPublished()) {
            throw new IllegalStateException("Requires a private QA world");
         } else {
            this.view = mc.options.getCameraType();
            this.fov = (Integer)mc.options.fov().get();
            this.hidden = mc.gui.hud.isHidden();
            if (this.hidden) {
               mc.gui.hud.toggle();
            }

            mc.options.fov().set(64);
            HageQa.onServer(mc, p -> {
               this.owner = p.getUUID();
               this.home = p.level();
               this.position = p.position();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               this.mode = p.gameMode();
               this.invulnerable = p.isInvulnerable();
               this.storyClock = (StoryClock)p.getExistingDataOrNull(CloverQuests.STORY_CLOCK);
               ServerLevel hage = HageQa.hage(p);
               MinecraftServer server = hage.getServer();
               this.difficulty = server.getWorldData().getDifficulty();
               this.dayTime = hage.getDefaultClockTime();
               this.advanceTime = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
               this.advanceWeather = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_WEATHER);
               hage.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
               hage.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
               server.setDifficulty(Difficulty.NORMAL, true);
               p.setGameMode(GameType.SURVIVAL);
               p.setInvulnerable(true);
               if (!QuestQa.goTo(p, "lane")) {
                  throw new IllegalStateException("Tower Lane missing");
               } else {
                  return null;
               }
            });
            HageQa.personalHour(mc, 12);
         }
      });
      s.command("noon", GAME, 0.0F, "time set 6000");
      s.command("clear_sky", GAME, 0.0F, "weather clear");
      s.waitFor("lane_loaded", GAME, 0.0F, 45.0F, HageQa.settled(147.0, -200.5, 3));
      s.action("private_revchi_and_both_tiers", GAME, 0.0F, (mc, log) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            stand(p, 147.0);
            this.revchi = this.spawn(log, p, "chain_bandit", 5, 155.5, -200.5, false);
            this.bossId = this.revchi.getId();
            this.normalId = this.spawn(log, p, "bandit", 7, 154.5, -202.9, false).getId();
            this.eliteId = this.spawn(log, p, "bandit_leader", 8, 154.5, -198.1, false).getId();
            return null;
         });
      });
      s.waitFor(
         "admitted_before_first_hit",
         GAME,
         0.0F,
         15.0F,
         mc -> bar(this.bossId) != null && mc.level.getEntity(this.normalId) != null && mc.level.getEntity(this.eliteId) != null
      );
      s.action("tag_both_minor_foes", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         for (Mob actor : this.actors) {
            if (actor != this.revchi) {
               hit(log, p, actor, 0.16F);
            }
         }

         return null;
      }));
      s.waitFor("mixed_hud", GAME, 0.0F, 10.0F, mc -> bar(this.bossId) != null && overhead(this.normalId, 0) && overhead(this.eliteId, 1));
      s.action(
         "one_hud_two_overhead",
         GAME,
         0.0F,
         (mc, log) -> {
            BossBars.Shown b = bar(this.bossId);
            CloverTexelFrame frame = CloverTexelFrame.of(mc.getWindow());
            HageQa.result(
               log,
               "revchi_bottom_center",
               single(this.bossId, "chain_bandit")
                  && b.health() == 1.0
                  && b.x() == (frame.cols() - b.width() / frame.t() >> 1) * frame.t()
                  && b.y() == (frame.rows() - 151) * frame.t()
                  && b.width() > 6 * b.height(),
               b + " frame=" + frame
            );
            HageQa.result(
               log,
               "standard_bandit_and_elite_leader",
               bar(this.normalId) == null && bar(this.eliteId) == null && overhead(this.normalId, 0) && overhead(this.eliteId, 1),
               "bandit=" + this.normalId + " leader=" + this.eliteId + " overhead=" + EnemyBars.shown()
            );
            log.captureFrame(mc, "revchi_and_bandits");
         }
      );
      s.action("strike_revchi", GAME, 0.25F, (mc, log) -> this.damaged = HageQa.onServer(mc, p -> hit(log, p, this.revchi, 0.27F)));
      s.waitFor("hold_then_ease", GAME, 0.0F, 6.0F, mc -> this.sampleChip(mc, s));
      this.crowdedHud(s);
      s.action("leave_arena", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> stand(p, 124.5)));
      s.waitFor("untracked_on_exit", GAME, 0.0F, 12.0F, mc -> mc.player.getX() < 126.0 && mc.level.getEntity(this.bossId) == null && bar(this.bossId) == null);
      s.capture("outside_arena", GAME, 0.2F);
      s.action("return_to_arena", GAME, 0.3F, (mc, log) -> HageQa.onServer(mc, p -> stand(p, 147.0)));
      s.waitFor("same_fight_retracked", GAME, 0.0F, 12.0F, mc -> mc.level.getEntity(this.bossId) != null && bar(this.bossId) != null);
      s.action(
         "same_id_health_no_stale_chip",
         GAME,
         0.15F,
         (mc, log) -> {
            BossBars.Shown b = bar(this.bossId);
            HageQa.result(
               log,
               "return",
               single(this.bossId, "chain_bandit") && near(b.health(), this.damaged) && near(b.chip(), this.damaged),
               "expected id=" + this.bossId + " health=" + this.damaged + " actual=" + b
            );
            log.captureFrame(mc, "revchi_returned");
            HageQa.onServer(mc, p -> {
               this.discard();
               return null;
            });
         }
      );
      s.waitFor("despawn_closes_hud", GAME, 0.0F, 10.0F, mc -> mc.level.getEntity(this.bossId) == null && bar(this.bossId) == null);
      s.action("live_final_trial", GAME, 0.15F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.knight = this.spawn(log, p, "hage_trial_knight", 9, 152.5, -200.5, true);
         this.knightId = this.knight.getId();
         return null;
      }));
      s.waitFor("knight_initial", GAME, 0.0F, 12.0F, mc -> single(this.knightId, "hage_trial_knight") && bar(this.knightId).phase() == 0);

      for (int i = 1; i <= 2; i++) {
         int phase = i;
         s.waitFor("cross_phase_" + phase, GAME, 0.0F, 30.0F, mc -> this.trialHit(mc, s, phase));
         s.waitFor("mark_" + phase, GAME, 0.0F, 25.0F, mc -> {
            if (!(mc.level.getEntity(this.knightId) instanceof Mob mob)) {
               return false;
            } else {
               PreludeBot.look(mc, mob.getBoundingBox().getCenter());
               FighterPhase var7 = FighterPhase.of(mob);
               BossBars.Shown b = bar(this.knightId);
               if (var7 != null && var7.index() == phase && b != null && b.phase() == phase && b.pulse() > 0) {
                  HageQa.result(s, "phase_" + phase, single(this.knightId, "hage_trial_knight") && b.pulse() <= 12, "client phase=" + var7.index() + " " + b);
                  s.captureFrame(mc, "knight_phase_" + phase);
                  return true;
               } else {
                  return false;
               }
            }
         });
      }

      s.waitFor("yielding_blow", GAME, 0.0F, 30.0F, mc -> this.trialHit(mc, s, 3));
      s.waitFor("yield_closes_hud", GAME, 0.0F, 12.0F, mc -> bar(this.knightId) == null && !above(this.knightId));
      s.capture("yielded", GAME, 0.25F);
      s.action("restore_player", GAME, 0.4F, (mc, log) -> this.cleanup(mc));
      s.done(ClientAudit.AnyScreen.class, 0.5F);
   }

   private void crowdedHud(ClientAudit.Script s) {
      s.waitFor("notices_idle", GAME, 0.0F, 10.0F, mc -> !ClientControlLock.bound() && !QuestHud.hasLiveToastKind("dodge_hint"));
      s.action(
         "stage_large_party",
         GAME,
         0.0F,
         (mc, log) -> {
            PartyPayloads.StatePayload party = new PartyPayloads.StatePayload(
               ClientParties.leader() == null ? new UUID(0L, 0L) : ClientParties.leader(),
               ClientParties.named(),
               ClientParties.invites(),
               ClientParties.blocked(),
               ClientParties.size()
            );
            this.savedHud = new BossBarsScenario.SavedHud(
               CloverTexelFrame.of(mc.getWindow()),
               (Integer)mc.options.guiScale().get(),
               CloverTexelFrame.qaMonitorHeight(),
               party,
               ClientParties.roster(),
               ClientParties.members().stream().map(ClientParties::frame).filter(Objects::nonNull).toList()
            );
            CloverTexelFrame.setQaMonitorHeight(1080);
            List<PartyPayloads.Member> members = new ArrayList<>();
            List<PartyPayloads.Frame> frames = new ArrayList<>();
            members.add(new PartyPayloads.Member(this.owner, mc.player.getPlainTextName(), true));

            for (String name : List.of("Aldric", "Bramble", "Cinderfox", "Dovewing", "Elric", "Fennick", "Garnet")) {
               int i = members.size();
               UUID id = new UUID(0L, i);
               members.add(new PartyPayloads.Member(id, name, true));
               frames.add(new PartyPayloads.Frame(id, 84 - 6 * i, 80.0F, 18 * i, 140.0F, 10 + 2 * i, 0));
            }

            ClientParties.stage(new PartyPayloads.StatePayload(this.owner, members, List.of(), List.of(), 8), List.of(), frames);
         }
      );
      this.crowdView(s, 640, 360, 0, false);
      this.crowdView(s, 854, 480, 0, true);

      for (int gui = 1; gui <= 4; gui++) {
         this.crowdView(s, 1920, 1080, gui, gui == 4);
      }

      s.action("restore_native_hud", GAME, 0.15F, (mc, log) -> this.restoreHud(mc));
      s.waitFor(
         "native_hud_drawn",
         GAME,
         0.2F,
         12.0F,
         mc -> {
            CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
            BossBars.Shown b = bar(this.bossId);
            boolean restored = this.savedHud.frame().equals(f)
               && (Integer)mc.options.guiScale().get() == this.savedHud.gui()
               && CloverTexelFrame.qaMonitorHeight() == this.savedHud.monitor()
               && !ClientControlLock.bound()
               && !QuestHud.hasLiveToastKind("dodge_hint")
               && ClientParties.named().equals(this.savedHud.party().members())
               && (ClientParties.inParty() || PartyFrames.rect() == null)
               && b != null
               && b.y() == (f.rows() - 151) * f.t()
               && b.height() == 49 * f.t()
               && BaseBar.shown()
               && BaseBar.drawn()[1] == BattleModeRules.barY(f.rows()) * f.t();
            if (restored) {
               s.log("Restored native viewport " + f + " " + b);
               this.savedHud = null;
            }

            return restored;
         }
      );
   }

   private void crowdView(ClientAudit.Script s, int width, int height, int gui, boolean capture) {
      String tag = "crowded_" + width + "x" + height + (gui == 0 ? "_auto" : "_gui" + gui);
      s.action(tag + "_resize", GAME, 0.1F, (mc, log) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), width, height));
      s.waitFor(tag + "_sized", GAME, 0.0F, 10.0F, mc -> mc.getWindow().getWidth() == width && mc.getWindow().getHeight() == height);
      s.action(tag + "_notices", GAME, 0.0F, (mc, log) -> {
         mc.options.guiScale().set(gui);
         this.bind(mc, 200);
      });
      BossBarsScenario.Layout[] previous = new BossBarsScenario.Layout[]{null};
      long[] since = new long[2];
      s.waitFor(
         tag + "_drawn",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            if (!QuestHud.hasLiveToastKind("dodge_hint")) {
               QuestHud.showDodgeHint(
                  Component.translatable("blockclover.hud.dodge_hint.title").getString(),
                  Component.translatable("blockclover.hud.dodge_hint.default", new Object[]{ClientMarsDefense.DODGE.getTranslatedKeyMessage()}).getString()
               );
               return false;
            } else {
               CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
               int[] belt = BaseBar.drawn();
               BossBarsScenario.Layout now = new BossBarsScenario.Layout(
                  f,
                  bar(this.bossId),
                  PartyFrames.rect(),
                  PartyFrames.visibleCount(),
                  PartyFrames.moreCount(),
                  QuestHud.topNoticeBottomTexels() * f.t(),
                  belt[1]
               );
               if (f.width() != width
                  || f.height() != height
                  || f.t() != (width == 1920 ? 2 : 1)
                  || (Integer)mc.options.guiScale().get() != gui
                  || gui != 0 && f.guiScale() != gui
                  || !ClientControlLock.bound()
                  || now.boss() == null
                  || now.party() == null
                  || now.visible() < 1
                  || now.visible() + now.more() != 7
                  || now.toastBottom() == 0
                  || !BaseBar.shown()
                  || belt[2] != f.t()
                  || belt[1] != BattleModeRules.barY(f.rows()) * f.t()) {
                  return false;
               } else if (!now.equals(previous[0])) {
                  previous[0] = now;
                  since[0] = CloverHudLayers.DRAWS[0];
                  since[1] = Util.getMillis();
                  return false;
               } else if (CloverHudLayers.DRAWS[0] - since[0] >= 3L && Util.getMillis() - since[1] >= 250L) {
                  this.checkGaps(s, tag, now);
                  if (capture) {
                     s.captureFrame(mc, tag);
                  }

                  return true;
               } else {
                  return false;
               }
            }
         }
      );
   }

   private void checkGaps(ClientAudit.Script s, String tag, BossBarsScenario.Layout layout) {
      CloverTexelFrame f = layout.frame();
      BossBars.Shown b = layout.boss();
      PartyFramesLayout.Rect p = layout.party();
      int t = f.t();
      int bottom = b.y() + b.height();
      int right = b.x() + b.width();
      int partyX = Math.max(p.x() * t - right, b.x() - (p.right() + 3) * t);
      int partyY = Math.max(p.y() * t - bottom, b.y() - (p.bottom() + 3) * t);
      int bindGap = (f.rows() - 118) * t - bottom;
      int toastGap = b.y() - layout.toastBottom();
      int beltGap = layout.beltTop() - bottom;
      HageQa.result(
         s,
         tag,
         single(this.bossId, "chain_bandit")
            && near(b.health(), this.damaged)
            && b.x() >= 0
            && right <= f.width()
            && Math.abs(2 * b.x() + b.width() - f.cols() * t) <= t
            && b.height() == 49 * t
            && Math.max(partyX, partyY) >= 0
            && bindGap >= 10 * t
            && toastGap >= 0
            && beltGap >= 10 * t,
         layout + " gaps(px) party=" + Math.max(partyX, partyY) + " bind=" + bindGap + " toast=" + toastGap + " hotbar=" + beltGap
      );
   }

   private void bind(Minecraft mc, int ticks) {
      SeasonSparYieldScenario.onOwner(mc, this.owner, p -> {
         PacketDistributor.sendToPlayer(p, new ControlLockPayload(1, ticks), new CustomPacketPayload[0]);
         return null;
      });
   }

   private void restoreHud(Minecraft mc) {
      if (this.savedHud != null) {
         QuestHud.dismissDodgeHint();
         ClientParties.clear();
         ClientParties.stage(this.savedHud.party(), this.savedHud.roster(), this.savedHud.members());
         if (this.savedHud.party().members().isEmpty()
            && this.savedHud.party().invites().isEmpty()
            && this.savedHud.party().blocked().isEmpty()
            && this.savedHud.roster().isEmpty()) {
            ClientParties.clear();
         }

         CloverTexelFrame.setQaMonitorHeight(this.savedHud.monitor());
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedHud.frame().width(), this.savedHud.frame().height());
         mc.options.guiScale().set(this.savedHud.gui());
         if (this.home != null && mc.getSingleplayerServer() == this.home.getServer()) {
            this.bind(mc, 0);
         }
      }
   }

   private boolean sampleChip(Minecraft mc, ClientAudit.Script s) {
      BossBars.Shown b = bar(this.bossId);
      if (b != null && near(b.health(), this.damaged)) {
         long tick = mc.level.getGameTime();
         if (this.firstChip < 0L) {
            this.firstChip = tick;
         }

         long age = tick - this.firstChip;
         if (!this.held && b.chip() == 1.0 && age >= 2L) {
            this.held = true;
            s.log("hold +" + age + " ticks " + b);
            s.captureFrame(mc, "revchi_chip_held");
         }

         if (!this.eased && b.chip() < 0.98 && b.chip() > this.damaged + 0.02) {
            this.eased = true;
            s.log("ease +" + age + " ticks " + b);
            s.captureFrame(mc, "revchi_chip_easing");
         }

         if (!near(b.chip(), this.damaged)) {
            return false;
         } else {
            HageQa.result(
               s,
               "chip_held_eased_settled",
               this.held && this.eased && age <= 24L && single(this.bossId, "chain_bandit"),
               "held=" + this.held + " eased=" + this.eased + " settled +" + age + " ticks " + b
            );
            s.captureFrame(mc, "revchi_chip_settled");
            return true;
         }
      } else {
         return false;
      }
   }

   private boolean trialHit(Minecraft mc, ClientAudit.Script s, int step) {
      if (mc.level.getEntity(this.knightId) instanceof Mob mob) {
         PreludeBot.look(mc, mob.getBoundingBox().getCenter());
      }

      return SeasonSparYieldScenario.onOwner(
         mc,
         this.owner,
         p -> {
            if (this.knight instanceof CloverFighter fighter
               && fighter.brain() instanceof McBrain brain
               && this.owner.equals(brain.kit().targetId())
               && brain.kit().view().state() == KitBrain.State.FIGHT
               && !brain.kit().invulnerable()
               && p.level().getGameTime() >= this.nextStrike) {
               this.nextStrike = p.level().getGameTime() + 10L;
               float before = this.knight.getHealth();
               if (!Combat.strike(p, this.knight, new Strike(1000.0F, 1, 0.0, Strike.Kind.MOVE, 0.0, null, 0.0, true))) {
                  return false;
               } else {
                  s.log("trial step " + step + " id=" + this.knightId + " HP " + before + " -> " + this.knight.getHealth());
                  if (step < 3) {
                     return this.knight.getHealth() <= this.knight.getMaxHealth() * (step == 1 ? 0.66 : 0.33) + 0.001;
                  } else if (!Combat.claimOf(this.knight).over()) {
                     return false;
                  } else {
                     HageQa.result(
                        s,
                        "real_trial_yield",
                        this.knight.isAlive() && near(this.knight.getHealth(), 1.0),
                        "id=" + this.knightId + " hp=" + this.knight.getHealth() + " claim=" + Combat.claimOf(this.knight)
                     );
                     return true;
                  }
               }
            } else {
               return false;
            }
         }
      );
   }

   private Mob spawn(ClientAudit.Script s, ServerPlayer p, String kit, int level, double x, double z, boolean live) {
      Mob mob = FighterKits.spawnEncounter(p.level(), kit, level, ground(p.level(), x, z), 90.0F, this.owner, "", null, !live, live ? p : null);
      if (mob == null) {
         throw new IllegalStateException("Missing kit " + kit);
      } else {
         this.actors.add(mob);
         if (!live) {
            ((CloverFighter)mob).setBrain(new FighterBrain() {
               {
                  Objects.requireNonNull(BossBarsScenario.this);
               }

               @Override
               public void tick() {
               }

               @Override
               public boolean onHurt(DamageSource source, float amount) {
                  return true;
               }

               @Override
               public void stop() {
               }
            });
         }

         FighterClaim claim = Combat.claimOf(mob);
         HageQa.result(
            s,
            "spawn_" + kit,
            kit.equals(claim.kit()) && this.owner.equals(claim.owner()) && FightGroups.canTrack(p, mob) && FightGroups.canInteract(p, mob),
            "kit=" + claim.kit() + " id=" + mob.getId() + " uuid=" + mob.getUUID() + " hp=" + mob.getHealth()
         );
         return mob;
      }
   }

   private static double hit(ClientAudit.Script s, ServerPlayer p, Mob mob, float share) {
      float before = mob.getHealth();
      boolean landed = Combat.strike(p, mob, new Strike(mob.getMaxHealth() * share, 1, 0.0, Strike.Kind.MOVE, 0.0, null, 0.0, true));
      HageQa.result(s, "hit_" + Combat.kitOf(mob), landed && mob.getHealth() < before, "id=" + mob.getId() + " hp " + before + " -> " + mob.getHealth());
      return (double)mob.getHealth() / mob.getMaxHealth();
   }

   private static boolean near(double a, double b) {
      return Math.abs(a - b) < 0.001;
   }

   private static BossBars.Shown bar(int id) {
      return BossBars.shown().stream().filter(b -> b.entity() == id).findFirst().orElse(null);
   }

   private static boolean above(int id) {
      return EnemyBars.shown().stream().anyMatch(b -> b.entity() == id);
   }

   private static boolean single(int id, String kit) {
      BossBars.Shown b = bar(id);
      String key = BossBarRules.nameKey(kit);
      return b != null
         && !b.name().equals(key)
         && b.name().equals(Component.translatable(key).getString())
         && !above(id)
         && BossBars.shown().stream().filter(v -> v.entity() == id).count() == 1L;
   }

   private static boolean overhead(int id, int tier) {
      return EnemyBars.shown().stream().anyMatch(b -> b.entity() == id && b.tier() == tier && b.cover() > 0.9);
   }

   private static Vec3 ground(ServerLevel level, double x, double z) {
      return new Vec3(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z)), z);
   }

   private static boolean stand(ServerPlayer p, double x) {
      return p.teleportTo(p.level(), x, ground(p.level(), x, -200.5).y, -200.5, Set.of(), -90.0F, 5.0F, true);
   }

   private void discard() {
      for (Mob mob : this.actors) {
         if (!mob.isRemoved()) {
            mob.discard();
         }
      }

      this.actors.clear();
   }

   @Override
   public void cleanup(Minecraft mc) {
      this.restoreHud(mc);
      this.savedHud = null;
      if (this.view != null) {
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.setCameraType(this.view);
         mc.options.fov().set(this.fov);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         this.view = null;
      }

      if (this.home != null && this.home.getServer() == mc.getSingleplayerServer()) {
         SeasonSparYieldScenario.onOwner(
            mc,
            this.owner,
            p -> {
               this.discard();
               MinecraftServer server = this.home.getServer();
               ServerLevel hage = HageQa.hage(p);
               server.getCommands()
                  .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "execute in blockclover:hage run time set " + this.dayTime);
               hage.getGameRules().set(GameRules.ADVANCE_TIME, this.advanceTime, server);
               hage.getGameRules().set(GameRules.ADVANCE_WEATHER, this.advanceWeather, server);
               server.setDifficulty(this.difficulty, true);
               if (this.storyClock == null) {
                  p.removeData(CloverQuests.STORY_CLOCK);
               } else {
                  p.setData(CloverQuests.STORY_CLOCK, this.storyClock);
               }

               p.setInvulnerable(this.invulnerable);
               p.setGameMode(this.mode);
               p.teleportTo(this.home, this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true);
               this.home = null;
               return null;
            }
         );
      }
   }

   private record Layout(CloverTexelFrame frame, BossBars.Shown boss, PartyFramesLayout.Rect party, int visible, int more, int toastBottom, int beltTop) {
   }

   private record SavedHud(
      CloverTexelFrame frame, int gui, int monitor, PartyPayloads.StatePayload party, List<PartyPayloads.RosterRow> roster, List<PartyPayloads.Frame> members
   ) {
   }
}
