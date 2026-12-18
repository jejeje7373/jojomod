package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

final class JuneFightPlayer {
   private static final Gson JSON = new Gson();
   private final ClientAudit.Script audit;
   private final Map<UUID, JuneFightPlayer.Foe> seen = new LinkedHashMap<>();
   private final List<JuneFightPlayer.Blow> blows = new ArrayList<>();
   private final List<String> kills = new ArrayList<>();
   private final Map<UUID, Vec3> breakPositions = new LinkedHashMap<>();
   private final Map<UUID, Float> breakHealth = new LinkedHashMap<>();
   private final Map<UUID, Double> retreatDistances = new LinkedHashMap<>();
   private final Map<String, Integer> castAttempts = new LinkedHashMap<>();
   private final Map<String, Integer> observedTrialCasts = new LinkedHashMap<>();
   private long lastTrialCastStart;
   private int lastTrialPageKey;
   private KeyMapping heldTrialTouch;
   private int touchKeyTick;
   private int touchActiveSamples;
   private float previousTrialHp;
   private float gainDuringTouch;
   private boolean observeMimosa;
   private ServerPlayer owner;
   private String quest;
   private long start;
   private long lastSample;
   private long firstFoeTick;
   private JuneFightPlayer.Input firstAttackInput;
   private int lastInput;
   private int consecutiveAim;
   private int ownerTargetTicks;
   private int foreignTargetTicks;
   private int swordTicks;
   private long guardUntil;
   private long lastDodgedTell = Long.MIN_VALUE;
   private float hpStart;
   private float minHp;
   private double manaStart;
   private boolean active;
   private boolean shot;
   private boolean swordContactShot;
   private long swordContactTick;
   private Vec3 fightCenter;

   JuneFightPlayer(ClientAudit.Script audit) {
      this.audit = audit;
      NeoForge.EVENT_BUS.addListener(this::damage);
      NeoForge.EVENT_BUS.addListener(this::death);
      NeoForge.EVENT_BUS.addListener(this::observeRetreats);
   }

   void start(ServerPlayer player, String questId) {
      this.owner = player;
      this.quest = questId;
      this.start = player.level().getGameTime();
      this.hpStart = this.minHp = player.getHealth();
      this.observeMimosa = questId.equals("prelude/sep_final_trial") && CloverPlayerGrimoire.is(player, "mimosa");
      this.previousTrialHp = this.hpStart;
      this.touchActiveSamples = 0;
      this.gainDuringTouch = 0.0F;
      this.manaStart = CloverMana.current(player);
      this.seen.clear();
      this.blows.clear();
      this.kills.clear();
      this.breakPositions.clear();
      this.breakHealth.clear();
      this.retreatDistances.clear();
      this.castAttempts.clear();
      this.observedTrialCasts.clear();
      this.lastTrialCastStart = Long.MIN_VALUE;
      this.lastTrialPageKey = -10;
      this.lastInput = -1;
      this.lastSample = -1L;
      this.firstFoeTick = -1L;
      this.firstAttackInput = null;
      this.consecutiveAim = this.ownerTargetTicks = this.foreignTargetTicks = this.swordTicks = 0;
      this.shot = false;
      this.swordContactShot = false;
      this.swordContactTick = -100000L;
      this.guardUntil = 0L;
      this.lastDodgedTell = Long.MIN_VALUE;
      this.fightCenter = null;
      this.active = true;
   }

   JuneFightPlayer.Frame observe(ServerPlayer player, List<Mob> foes) {
      this.owner = player;
      long now = player.level().getGameTime();
      boolean sword = CloverModeService.demonSlayerDrawn(player);
      boolean pursued = false;
      boolean other = false;
      boolean warning = false;
      long warningStart = Long.MIN_VALUE;
      Vec3 warningOrigin = null;
      List<Integer> ids = new ArrayList<>();

      for (Mob mob : foes) {
         if (mob.isAlive()) {
            FighterClaim claim = Combat.claimOf(mob);
            if (player.getUUID().equals(claim.owner())) {
               this.seen
                  .putIfAbsent(
                     mob.getUUID(), new JuneFightPlayer.Foe(claim.kit(), claim.level(), mob.getMaxHealth(), String.valueOf(claim.owner()), mob.getId())
                  );
               ids.add(mob.getId());
               TellPayload threat = Tells.active(mob);
               if (threat != null && threat.shape().hits(player.getBoundingBox())) {
                  if (this.quest.endsWith("/jul_matriarch") && now >= threat.startTick() + 3L) {
                     this.guardUntil = threat.startTick() + threat.ticks() + 5L;
                  }

                  if (now >= threat.startTick() + 4L) {
                     warning = true;
                     warningStart = threat.startTick();
                     warningOrigin = threat.shape().origin();
                  }
               }

               if (mob instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
                  UUID target = brain.kit().view().target();
                  pursued |= player.getUUID().equals(target);
                  other |= target != null && mob.level().getEntity(target) instanceof ServerPlayer && !player.getUUID().equals(target);
               }
            }
         }
      }

      if (this.firstFoeTick < 0L && !ids.isEmpty()) {
         this.firstFoeTick = now - this.start;
      }

      if (this.fightCenter == null && !ids.isEmpty()) {
         QuestData.Step step = QuestService.currentStep(player, this.quest);
         QuestData.Place place = step == null ? null : QuestLoader.data().place(step.place);
         if (place != null) {
            this.fightCenter = QuestWaypoints.position(player.level(), place);
         }
      }

      if (this.lastSample != now && !ids.isEmpty()) {
         this.lastSample = now;
         if (pursued) {
            this.ownerTargetTicks++;
         }

         if (other) {
            this.foreignTargetTicks++;
         }

         if (sword) {
            this.swordTicks++;
         }

         if (this.observeMimosa) {
            if (CloverMimosaCombat.handsBusy(player) && !CloverMimosaCombat.occupied(player)) {
               this.touchActiveSamples++;
               this.gainDuringTouch = this.gainDuringTouch + Math.max(0.0F, player.getHealth() - this.previousTrialHp);
            }

            this.previousTrialHp = player.getHealth();
         }

         this.minHp = Math.min(this.minHp, player.getHealth());
      }

      return new JuneFightPlayer.Frame(ids, sword, now - this.start, sword && now - this.swordContactTick < 6L, warning, warningStart, warningOrigin);
   }

   void controls(Minecraft mc, JuneFightPlayer.Frame frame, boolean passive) {
      this.controls(mc, frame, passive, false);
   }

   void trialControls(Minecraft mc, JuneFightPlayer.Frame frame) {
      this.controls(mc, frame, false, true);
   }

   private void controls(Minecraft mc, JuneFightPlayer.Frame frame, boolean passive, boolean trial) {
      if (mc.player != null && mc.level != null && !mc.player.isDeadOrDying() && mc.gui.screen() == null) {
         Entity target = frame.ids
            .stream()
            .<Entity>map(mc.level::getEntity)
            .filter(e -> e != null && e.isAlive())
            .min(Comparator.comparingDouble(e -> e.distanceToSqr(mc.player)))
            .orElse(null);
         if (target == null) {
            this.releaseTrialKeys();
            PreludeBot.release(mc);
         } else {
            int tick = mc.player.tickCount;
            if (this.lastInput != tick) {
               this.lastInput = tick;
               Vec3 center = target.getBoundingBox().getCenter();
               PreludeBot.look(mc, center);
               double range = target.distanceTo(mc.player);
               if (!this.shot && range < 12.0 && mc.player.hasLineOfSight(target) && ++this.consecutiveAim >= 12) {
                  new PreludeBot(this.audit).shoot(mc, this.quest.substring(this.quest.indexOf(47) + 1) + "_fight");
                  this.shot = true;
               }

               if (!this.swordContactShot && frame.swordJustHit && range < 4.8 && mc.player.hasLineOfSight(target)) {
                  new PreludeBot(this.audit).shoot(mc, this.quest.substring(this.quest.indexOf(47) + 1) + "_sword_contact_fight");
                  this.swordContactShot = true;
               }

               if (passive) {
                  PreludeBot.release(mc);
                  mc.options.keyUp.setDown(range > 2.2);
                  mc.options.keyJump.setDown(mc.player.horizontalCollision);
               } else {
                  CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
                  if (this.heldTrialTouch != null && (book == null || !"mimosa".equals(book.id()) || !BattleMode.on())) {
                     this.releaseTrialKeys();
                  }

                  boolean asta = book != null && book.id().equals("asta");
                  if (!BattleMode.on() && tick % 10 == 0) {
                     KeyMapping.click(BattleMode.KEY.getKey());
                  }

                  if (asta && BattleMode.on() && !frame.sword && tick % 40 == 0) {
                     KeyMapping.click(BattleMode.slotKey(0).getKey());
                  }

                  boolean ranged = book != null && (book.id().equals("yuno") || book.id().equals("noelle"));
                  Vec3 centerOfSite = this.fightCenter == null ? target.position() : this.fightCenter;
                  boolean left = tick / (ranged ? 48 : 16) % 2 == 0;
                  Vec3 inward = centerOfSite.subtract(mc.player.position()).multiply(1.0, 0.0, 1.0);
                  boolean outside = ranged && inward.lengthSqr() > 144.0;
                  Vec3 facing = target.position().subtract(mc.player.position()).multiply(1.0, 0.0, 1.0).normalize();
                  if (outside) {
                     left = new Vec3(facing.z, 0.0, -facing.x).dot(inward) > 0.0;
                  }

                  double towardCenter = facing.dot(inward.normalize());
                  mc.options.keyUp.setDown(outside ? towardCenter > 0.4 : range > (ranged ? 8.0 : 2.15));
                  mc.options.keyDown.setDown(outside ? towardCenter < -0.4 : ranged && range < 5.0);
                  mc.options.keyLeft.setDown(range < (ranged ? 11.0 : 4.5) && left);
                  mc.options.keyRight.setDown(range < (ranged ? 11.0 : 4.5) && !left);
                  mc.options.keyJump.setDown(mc.player.horizontalCollision);
                  mc.options.keySprint.setDown(range > (ranged ? 10 : 6));
                  if (asta && frame.sword && this.quest.endsWith("/jul_matriarch")) {
                     boolean guard = mc.level.getGameTime() < this.guardUntil;
                     if (guard && !mc.options.keyUse.isDown()) {
                        KeyMapping.click(mc.options.keyUse.getKey());
                     }

                     mc.options.keyUse.setDown(guard);
                     if (guard) {
                        return;
                     }
                  }

                  if (frame.warning && frame.warningOrigin != null) {
                     Vec3 away = mc.player.position().subtract(frame.warningOrigin).multiply(1.0, 0.0, 1.0);
                     Vec3 leftAxis = new Vec3(facing.z, 0.0, -facing.x);
                     double side = away.lengthSqr() > 1.0E-4 ? leftAxis.dot(away) : 0.0;
                     boolean dodgeLeft = Math.abs(side) > 0.15 ? side > 0.0 : (frame.warningStart & 1L) == 0L;
                     boolean stepBack = away.lengthSqr() > 1.0E-4 && facing.dot(away) < 0.25;
                     mc.options.keyUp.setDown(false);
                     mc.options.keyDown.setDown(stepBack);
                     mc.options.keyLeft.setDown(dodgeLeft);
                     mc.options.keyRight.setDown(!dodgeLeft);
                     mc.options.keySprint.setDown(true);
                     if (BattleMode.on()
                        && ClientMarsDefense.hasDodge(book)
                        && frame.warningStart != this.lastDodgedTell
                        && mc.player.onGround()
                        && ClientMoveLocks.dodge() == null
                        && !ClientMoveLocks.dodgeHeld()
                        && CloverMana.canDodge(mc.player)) {
                        this.lastDodgedTell = frame.warningStart;
                        tapDodge(mc);
                     }
                  }

                  int castEvery = book != null && "noelle".equals(book.id()) ? 20 : 37;
                  if (trial && book != null && "heath".equals(book.id()) && BattleMode.on()) {
                     if (!frame.warning && mc.player.hasLineOfSight(target) && tick - this.lastTrialPageKey >= 6) {
                        String move = null;
                        if (range <= CloverHeathKit.page("heath_heavenly_ice_fang").range() && readyTrialPage(mc, "heath_heavenly_ice_fang")) {
                           move = "heath_heavenly_ice_fang";
                        } else if (target.onGround()
                           && range <= CloverHeathKit.page("heath_ground_freeze").range()
                           && readyTrialPage(mc, "heath_ground_freeze")
                           && CloverMana.current(mc.player)
                              >= CloverMana.cost(mc.player, "heath_ground_freeze") + CloverMana.cost(mc.player, "heath_heavenly_ice_fang")) {
                           move = "heath_ground_freeze";
                        }

                        if (move != null) {
                           HageQa.castPage(mc, move);
                           this.lastTrialPageKey = tick;
                           this.castAttempts.merge(move, 1, Integer::sum);
                           if (this.firstAttackInput == null) {
                              this.firstAttackInput = new JuneFightPlayer.Input(frame.tick, move);
                           }

                           return;
                        }
                     }
                  } else if (trial && book != null && "mimosa".equals(book.id()) && BattleMode.on()) {
                     if (this.mimosaTrialPage(mc, target, frame, range)) {
                        return;
                     }
                  } else if (trial && book != null && "yuno".equals(book.id()) && BattleMode.on()) {
                     if (this.yunoTrialPage(mc, target, frame, range, outside)) {
                        return;
                     }
                  } else if (trial && book != null && "lotus".equals(book.id()) && BattleMode.on()) {
                     if (this.lotusTrialPage(mc, target, frame, range)) {
                        return;
                     }
                  } else if (!frame.warning && book != null && BattleMode.on() && (!asta || frame.sword) && tick % castEvery == 0 && range < 16.0) {
                     boolean luck = "luck".equals(book.id());
                     boolean noelle = "noelle".equals(book.id());
                     CloverLuckStatus luckStatus = luck ? CloverLuckStatus.of(mc.player) : null;
                     List<String> pages = book.moves()
                        .stream()
                        .map(CloverGrimoires.Move::id)
                        .filter(id -> CloverPages.unlocked(mc.player, id))
                        .filter(id -> !noelle || CloverNoelleKit.cooldownLeft(mc.player, id, 0.0F) <= 0.0F)
                        .filter(
                           id -> !luck
                              || (!"luck_thunder_god_boots".equals(id) || !luckStatus.boots())
                                 && (!"luck_thunder_god_gloves".equals(id) || !luckStatus.gloves())
                        )
                        .toList();
                     if (!pages.isEmpty()) {
                        String movex = pages.get(tick / castEvery % pages.size());
                        HageQa.castPage(mc, movex);
                        if (this.firstAttackInput == null) {
                           this.firstAttackInput = new JuneFightPlayer.Input(frame.tick, movex);
                        }

                        this.castAttempts.merge(movex, 1, Integer::sum);
                     }
                  }

                  if (range < 3.25 && tick % 5 == 0 && mc.player.hasLineOfSight(target)) {
                     KeyMapping.click(mc.options.keyAttack.getKey());
                     if (this.firstAttackInput == null) {
                        this.firstAttackInput = new JuneFightPlayer.Input(frame.tick, "M1");
                     }
                  }
               }
            }
         }
      } else {
         this.releaseTrialKeys();
      }
   }

   void releaseTrialKeys() {
      if (this.heldTrialTouch != null) {
         this.heldTrialTouch.setDown(false);
         this.heldTrialTouch = null;
      }
   }

   private boolean lotusTrialPage(Minecraft mc, Entity target, JuneFightPlayer.Frame frame, double range) {
      long now = mc.level.getGameTime();
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
      if (cast != null && CloverLotusKit.isPage(cast.moveId())) {
         if (cast.startTick() != this.lastTrialCastStart) {
            this.observedTrialCasts.merge(cast.moveId(), 1, Integer::sum);
            this.lastTrialCastStart = cast.startTick();
         }

         if (now - cast.startTick() <= CloverLotusKit.page(cast.moveId()).lock()) {
            PreludeBot.look(mc, target.position().add(0.0, 0.05, 0.0));
         }

         return false;
      } else if (cast == null && !frame.warning && mc.player.hasLineOfSight(target) && mc.player.tickCount - this.lastTrialPageKey >= 6) {
         for (String move : List.of("lotus_smoke_garden", "lotus_smoke_binding_cross_prison")) {
            if (!(range > CloverLotusKit.page(move).range()) && !(CloverLotusKit.cooldownLeft(mc.player, move, 0.0F) > 0.0F) && readyTrialPage(mc, move)) {
               PreludeBot.look(mc, target.position().add(0.0, 0.05, 0.0));
               HageQa.castPage(mc, move);
               this.castAttempts.merge(move, 1, Integer::sum);
               this.lastTrialPageKey = mc.player.tickCount;
               if (this.firstAttackInput == null) {
                  this.firstAttackInput = new JuneFightPlayer.Input(frame.tick, move);
               }

               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private boolean mimosaTrialPage(Minecraft mc, Entity target, JuneFightPlayer.Frame frame, double range) {
      LocalPlayer player = mc.player;
      long now = mc.level.getGameTime();
      CastStartPayload cast = ClientCasts.active(player.getId(), now);
      if (cast != null && cast.startTick() != this.lastTrialCastStart) {
         this.lastTrialCastStart = cast.startTick();
         this.observedTrialCasts.merge(cast.moveId(), 1, Integer::sum);
      }

      if (!frame.warning && player.hasLineOfSight(target)) {
         if (this.heldTrialTouch != null) {
            CloverMimosaKit.Page touch = CloverMimosaKit.page("mimosa_healing_flower_touch");
            int age = player.tickCount - this.touchKeyTick;
            if (!(range < 2.8)
               && !(player.getHealth() >= player.getMaxHealth())
               && age < touch.castAt() + touch.ticks()
               && (age <= 5 || cast != null && "mimosa_healing_flower_touch".equals(cast.moveId()))) {
               mc.options.keyUp.setDown(false);
               mc.options.keyDown.setDown(range < 6.0);
               return true;
            }

            this.releaseTrialKeys();
         }

         if (cast != null && "mimosa_flowerbud_shot".equals(cast.moveId()) && now - cast.startTick() <= CloverMimosaKit.page(cast.moveId()).castAt()) {
            aimField(mc, target);
            return true;
         } else if (player.tickCount - this.lastTrialPageKey >= 6 && !(range > 14.0)) {
            boolean hurt = player.getHealth() < 0.8 * player.getMaxHealth();
            String move = null;
            if (hurt && range >= 4.0 && readyTrialPage(mc, "mimosa_healing_flower_touch")) {
               move = "mimosa_healing_flower_touch";
               int slot = GrimoireUnlockRules.slotOfPage("mimosa", HageQa.page(mc, move));
               this.heldTrialTouch = BattleMode.slotKey(slot);
               this.heldTrialTouch.setDown(true);
               this.touchKeyTick = player.tickCount;
            } else if (readyTrialPage(mc, "mimosa_flowerbud_shot") && aimField(mc, target)) {
               move = "mimosa_flowerbud_shot";
            } else if (readyTrialPage(mc, "mimosa_flower_of_truth")) {
               move = "mimosa_flower_of_truth";
               PreludeBot.look(mc, target.position().add(0.0, 0.12, 0.0));
            } else if (hurt && readyTrialPage(mc, "mimosa_magic_flower_guidepost")) {
               move = "mimosa_magic_flower_guidepost";
            }

            if (move == null) {
               return false;
            } else {
               HageQa.castPage(mc, move);
               this.lastTrialPageKey = player.tickCount;
               this.castAttempts.merge(move, 1, Integer::sum);
               if (this.firstAttackInput == null) {
                  this.firstAttackInput = new JuneFightPlayer.Input(frame.tick, move);
               }

               return true;
            }
         } else {
            return false;
         }
      } else {
         this.releaseTrialKeys();
         return false;
      }
   }

   private static boolean aimField(Minecraft mc, Entity target) {
      Vec3 ground = MimosaFlowerfieldMotion.ground(mc.level, target.position());
      if (ground == null) {
         return false;
      } else {
         PreludeBot.look(mc, ground.add(0.0, 0.03, 0.0));
         return true;
      }
   }

   private boolean yunoTrialPage(Minecraft mc, Entity target, JuneFightPlayer.Frame frame, double range, boolean outside) {
      LocalPlayer player = mc.player;
      CastStartPayload ownCast = ClientCasts.active(player.getId(), mc.level.getGameTime());
      if (ownCast != null && ownCast.startTick() != this.lastTrialCastStart) {
         this.lastTrialCastStart = ownCast.startTick();
         this.observedTrialCasts.merge(ownCast.moveId(), 1, Integer::sum);
      }

      if (!frame.warning && player.hasLineOfSight(target)) {
         if (!outside && range < 4.8 && target instanceof LivingEntity living && living.hurtTime > 0) {
            mc.options.keyDown.setDown(false);
            mc.options.keyUp.setDown(range > 2.1);
         }

         if (ownCast == null && !(range > 14.0) && player.tickCount - this.lastTrialPageKey >= 6) {
            String first = range < 4.5 ? "yuno_towering_tornado" : (range < 10.0 ? "yuno_crescent_kamaitachi" : "yuno_swift_white_hawk");
            String fallback = first.equals("yuno_towering_tornado") ? "yuno_crescent_kamaitachi" : "yuno_towering_tornado";
            String move = readyTrialPage(mc, first) ? first : (readyTrialPage(mc, fallback) ? fallback : null);
            if (move == null) {
               return false;
            } else {
               HageQa.castPage(mc, move);
               this.lastTrialPageKey = player.tickCount;
               this.castAttempts.merge(move, 1, Integer::sum);
               if (this.firstAttackInput == null) {
                  this.firstAttackInput = new JuneFightPlayer.Input(frame.tick, move);
               }

               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static boolean readyTrialPage(Minecraft mc, String move) {
      LocalPlayer player = mc.player;
      return CloverPages.unlocked(player, move)
         && BattleMode.qaSweep(player, move) == null
         && CloverMana.current(player) >= CloverMana.cost(player, move)
         && CloverMana.refusal(player, move) == CloverCastRules.Refusal.NONE;
   }

   private static void tapDodge(Minecraft mc) {
      try {
         int key = ClientMarsDefense.DODGE.getKey().getValue();
         Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
         keyPress.setAccessible(true);
         int scancode = GLFW.glfwGetKeyScancode(key);
         int modifiers = key == 342 ? 4 : 0;
         long window = mc.getWindow().handle();
         keyPress.invoke(mc.keyboardHandler, window, 1, new KeyEvent(key, scancode, modifiers));
         keyPress.invoke(mc.keyboardHandler, window, 0, new KeyEvent(key, scancode, 0));
      } catch (ReflectiveOperationException var7) {
         throw new IllegalStateException("dodge key press", var7);
      }
   }

   private void damage(Post event) {
      if (this.active && !event.getEntity().level().isClientSide() && !(event.getHealthDamage() <= 0.0F)) {
         Entity from = event.getSource().getEntity();
         Entity to = event.getEntity();
         if (from != null) {
            boolean incoming = to == this.owner && this.seen.containsKey(from.getUUID());
            boolean outgoing = from == this.owner && this.seen.containsKey(to.getUUID());
            if (incoming || outgoing) {
               if (outgoing && CloverModeService.demonSlayerDrawn(this.owner) && event.getSource().type().msgId().equals("blockclover.strike")) {
                  this.swordContactTick = this.owner.level().getGameTime();
               }

               String kind = Combat.resolvingMove();
               this.blows
                  .add(
                     new JuneFightPlayer.Blow(
                        this.owner.level().getGameTime() - this.start,
                        incoming ? this.seen.get(from.getUUID()).kit : "owner",
                        incoming ? "owner" : this.seen.get(to.getUUID()).kit,
                        kind != null && !kind.isEmpty() ? kind : event.getSource().type().msgId(),
                        event.getHealthDamage()
                     )
                  );
            }
         }
      }
   }

   private void death(LivingDeathEvent event) {
      if (this.active && !event.getEntity().level().isClientSide() && this.seen.containsKey(event.getEntity().getUUID())) {
         this.kills.add(this.seen.get(event.getEntity().getUUID()).kit);
      }
   }

   private void observeRetreats(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      if (this.active && this.quest.endsWith("/sep_gate_patrol") && this.owner != null) {
         for (UUID id : this.seen.keySet()) {
            if (this.owner.level().getEntity(id) instanceof Mob mob && mob.isAlive() && Combat.claimOf(mob).over()) {
               Vec3 from = this.breakPositions.computeIfAbsent(id, k -> mob.position());
               this.breakHealth.putIfAbsent(id, mob.getHealth());
               this.retreatDistances.merge(id, from.distanceTo(mob.position()), Math::max);
            }
         }
      }
   }

   boolean livingWolvesRetreated() {
      return this.breakHealth.size() == 2 && this.kills.isEmpty() && this.retreatDistances.values().stream().allMatch(d -> d > 2.0);
   }

   void finish(ServerPlayer player) {
      LinkedHashMap<String, Object> report = new LinkedHashMap<>();
      report.put("quest", this.quest);
      report.put("book", CloverPlayerGrimoire.equipped(player).id());
      report.put(
         "pages", CloverPlayerGrimoire.equipped(player).moves().stream().map(CloverGrimoires.Move::id).filter(id -> CloverPages.unlocked(player, id)).toList()
      );
      report.put("levelAfter", CloverStats.stats(player).level());
      report.put("ticks", player.level().getGameTime() - this.start);
      report.put("firstFoeTick", this.firstFoeTick);
      report.put("firstAttackInput", this.firstAttackInput);
      report.put("initialHp", this.hpStart);
      report.put("minHp", this.minHp);
      report.put("finalHp", player.getHealth());
      report.put("maxHp", player.getMaxHealth());
      report.put("initialMana", this.manaStart);
      report.put("finalMana", CloverMana.current(player));
      report.put("attack", player.getAttributeValue(Attributes.ATTACK_DAMAGE));
      report.put("foes", this.seen);
      report.put("ownerTargetTicks", this.ownerTargetTicks);
      report.put("otherPlayerTargetTicks", this.foreignTargetTicks);
      report.put("swordTicks", this.swordTicks);
      report.put("castAttempts", this.castAttempts);
      if (!this.observedTrialCasts.isEmpty()) {
         report.put("observedTrialCasts", this.observedTrialCasts);
      }

      if (this.observeMimosa) {
         report.put("activeManualTouchServerSamples", this.touchActiveSamples);
         report.put("positiveServerHpDeltaDuringManualTouch", this.gainDuringTouch);
      }

      report.put("deaths", this.kills);
      report.put("healthWhenRetreatBegan", this.breakHealth);
      report.put("retreatDisplacementBlocks", this.retreatDistances);
      report.put("hits", this.blows);
      this.audit.log("JUNE_NATIVE_FIGHT " + JSON.toJson(report));
      boolean threatened = this.blows.stream().anyMatch(b -> b.to.equals("owner"));
      boolean struck = this.blows.stream().anyMatch(b -> b.from.equals("owner"));
      HageQa.result(
         this.audit,
         this.quest + "_engaged",
         this.ownerTargetTicks > 0 && this.foreignTargetTicks == 0 && threatened && struck,
         "owner target ticks " + this.ownerTargetTicks + ", incoming damage " + threatened + ", outgoing damage " + struck
      );
      if (CloverPlayerGrimoire.is(player, "asta")) {
         HageQa.result(this.audit, this.quest + "_earned_sword", this.swordTicks > 0, "observed drawn sword " + this.swordTicks + " ticks");
      }

      this.active = false;
   }

   private record Blow(long tick, String from, String to, String move, float damage) {
   }

   private record Foe(String kit, int level, float maxHp, String owner, int id) {
   }

   record Frame(List<Integer> ids, boolean sword, long tick, boolean swordJustHit, boolean warning, long warningStart, @Nullable Vec3 warningOrigin) {
   }

   private record Input(long tick, String control) {
   }
}
