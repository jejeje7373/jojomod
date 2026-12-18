package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverSekkeCombat;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class SekkeSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final Identifier BRASS_SOLES_MOD = BlockClover.id("sekke_brass_soles");
   private static boolean registered;
   private final Map<String, SekkeSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, SekkeSkillQaDriver.Metrics> taken = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<Integer> extraEntityIds = new ArrayList<>();
   @Nullable
   private volatile SekkeSkillQaDriver.ActiveRun activeRun;
   private double targetStartHp;
   private double target2StartHp;
   private double target3StartHp;
   private double playerStartHp;
   private double manaStart;
   private Vec3 playerStartPos = Vec3.ZERO;
   private double peakPlayerVel;
   private double observedWindupSpeed = 1.0;
   private double crawlLastX;
   private double crawlTravel;
   private boolean observedBrassSolesMod;
   private boolean observedCuffArmed;
   private boolean observedGloveArmed;
   private boolean observedNickPrimed;
   private boolean followUpDone;
   private boolean slowApplied;

   private SekkeSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SekkeSkillQaDriver driver = new SekkeSkillQaDriver();
         SkillTreeScenario.registerDriver("sekke", driver);
         NeoForge.EVENT_BUS.addListener(driver::onServerTick);
      }
   }

   private void onServerTick(Post event) {
      SekkeSkillQaDriver.ActiveRun run = this.activeRun;
      if (run != null) {
         ServerPlayer player = event.getServer().getPlayerList().getPlayer(run.playerId());
         if (player == null) {
            this.activeRun = null;
         } else {
            ServerLevel level = player.level();
            long now = level.getGameTime();
            long elapsed = now - run.startTick();
            LivingEntity target = living(level, run.targetId());
            this.peakPlayerVel = Math.max(this.peakPlayerVel, player.getDeltaMovement().horizontalDistance());
            CloverSekkeStatus ps = CloverSekkeStatus.of(player);
            if (ps.cuffUntil() > now) {
               this.observedCuffArmed = true;
            }

            if (ps.gloveUntil() > now) {
               this.observedGloveArmed = true;
            }

            AttributeInstance speedAttr = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speedAttr != null && speedAttr.hasModifier(BRASS_SOLES_MOD)) {
               this.observedBrassSolesMod = true;
            }

            if (target != null && !CloverSekkeStatus.of(target).nickMarks().isEmpty()) {
               this.observedNickPrimed = true;
            }

            String m = run.nodeId();
            switch (m) {
               case "thread_the_gap":
                  if (!this.followUpDone && target != null && target.getHealth() + target.getAbsorptionAmount() < this.targetStartHp) {
                     this.followUpDone = true;
                     this.manaStart = CloverMana.current(player);
                  }
                  break;
               case "low_crawl":
                  if (elapsed >= 10L && this.observedWindupSpeed >= 0.99) {
                     this.observedWindupSpeed = ps.castSpeed();
                  }

                  this.crawlTravel = this.crawlTravel + Math.abs(player.getX() - this.crawlLastX);
                  this.crawlLastX = player.getX();
                  if (elapsed >= 4L && elapsed <= 34L) {
                     boolean left = (elapsed - 4L) / 5L % 2L == 0L;
                     Minecraft mc = Minecraft.getInstance();
                     mc.execute(() -> {
                        mc.options.keyLeft.setDown(left);
                        mc.options.keyRight.setDown(!left);
                     });
                  }
                  break;
               case "brass_soles":
                  if (elapsed >= 10L && elapsed <= 28L) {
                     player.setLastClientInput(new Input(false, false, false, true, false, false, false));
                     Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.keyRight.setDown(true));
                  }
                  break;
               case "brass_recoil":
                  if (elapsed >= 8L && elapsed <= 10L) {
                     player.setLastClientInput(new Input(false, true, false, false, false, false, false));
                  } else if (elapsed >= 11L) {
                     player.setLastClientInput(Input.EMPTY);
                  }
                  break;
               case "turned_cuff":
                  if (!this.followUpDone && elapsed >= 26L && target != null) {
                     this.followUpDone = true;
                     this.playerStartHp = player.getHealth() + player.getAbsorptionAmount();
                     Combat.strike(target, player, new Strike(4.0F, 0, 0.0, Strike.Kind.HAND, 0.0, target.position()));
                  }
                  break;
               case "bronze_retort":
                  if (!this.followUpDone && elapsed >= 22L && target != null) {
                     this.followUpDone = true;
                     Combat.strike(target, player, new Strike(4.0F, 0, 0.0, Strike.Kind.HAND, 0.0, target.position()));
                  }

                  if (!this.slowApplied && elapsed >= 30L && target != null) {
                     this.slowApplied = true;
                     this.targetStartHp = target.getHealth() + target.getAbsorptionAmount();
                     player.getCooldowns().removeCooldown(BlockClover.id("sekke_mana_blast"));
                     CloverItems.GRIMOIRE_COOLDOWN.ifPresent(g -> player.getCooldowns().removeCooldown(g));
                     CloverMana.fill(player);
                     castSekkeMove(player, "sekke_mana_blast");
                  }
                  break;
               case "heel_of_the_glove":
                  if (!this.followUpDone && elapsed >= 58L && target != null) {
                     this.followUpDone = true;
                     this.playerStartHp = player.getHealth() + player.getAbsorptionAmount();
                     Combat.strike(target, player, new Strike(4.0F, 0, 0.4, Strike.Kind.HAND, 0.0, target.position()));
                  }
                  break;
               case "nick_the_scales":
                  if (!this.followUpDone && elapsed >= 36L) {
                     this.followUpDone = true;
                     player.getCooldowns().removeCooldown(BlockClover.id("sekke_mana_blast"));
                     CloverItems.GRIMOIRE_COOLDOWN.ifPresent(g -> player.getCooldowns().removeCooldown(g));
                     CloverMana.fill(player);
                     castSekkeMove(player, "sekke_mana_blast");
                  }

                  if (!this.slowApplied && elapsed >= 45L && target != null) {
                     this.slowApplied = true;
                     this.targetStartHp = target.getHealth() + target.getAbsorptionAmount();
                  }
            }

            if (now >= run.sampleTick()) {
               this.activeRun = null;
               SekkeSkillQaDriver.Metrics m = this.captureMetrics(player, level, run, now);
               (run.isTaken() ? this.taken : this.untaken).put(run.nodeId(), m);
            }
         }
      }
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      this.activeRun = null;
      this.followUpDone = false;
      this.slowApplied = false;
      this.peakPlayerVel = 0.0;
      this.observedWindupSpeed = 1.0;
      this.observedBrassSolesMod = false;
      this.observedCuffArmed = false;
      this.observedGloveArmed = false;
      this.observedNickPrimed = false;
      releaseMoveKeys(Minecraft.getInstance(), player);
      this.restoreBlocks(level);
      this.discardExtras(level);

      for (LivingEntity stray : level.getEntitiesOfClass(
         LivingEntity.class, player.getBoundingBox().inflate(32.0), e -> e != player && e != target && e != ally
      )) {
         stray.discard();
      }

      CloverCastService.cancel(player);
      CloverSekkeCombat.clearActorForQa(player);
      CloverSekkeCombat.clearActorForQa(target);
      CloverSkills.reduceCooldown(player, "sekke_endless_needles", 1000);
      player.removeEffect(MobEffects.SLOWNESS);
      String var17 = node.id();

      boolean needsSurvival = switch (var17) {
         case "turned_cuff", "bronze_retort", "heel_of_the_glove" -> true;
         default -> false;
      };
      player.setGameMode(needsSurvival ? GameType.SURVIVAL : GameType.CREATIVE);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      player.setSprinting(false);
      player.setOnGround(true);
      AttributeInstance pKb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (pKb != null) {
         pKb.setBaseValue(0.0);
      }

      prepDummy(target);
      Vec3 p = player.position();
      String var12 = node.id();

      double targetZ = switch (var12) {
         case "needle_eye" -> 7.5;
         case "split_hem" -> 4.5;
         case "thread_the_gap", "brass_recoil" -> 7.0;
         case "low_crawl" -> 6.5;
         case "heel_of_the_glove" -> 8.0;
         case "three_rivets", "hairline_point" -> 4.0;
         case "true_bore" -> 11.6;
         case "split_tongue" -> 10.9;
         default -> 5.0;
      };
      placeDummy(target, p.x + ("endless_needles".equals(node.id()) ? 3.0 : 0.0), p.y, p.z + targetZ);
      var12 = node.id();
      switch (var12) {
         case "split_hem":
            this.spawnExtraHusk(level, p.x, p.y, p.z + 6.8);
            break;
         case "thread_the_gap":
            this.spawnExtraHusk(level, p.x - 0.55, p.y, p.z + 8.3);
            break;
         case "three_rivets":
         case "hairline_point":
            this.spawnExtraHusk(level, p.x, p.y, p.z + 6.0);
            this.spawnExtraHusk(level, p.x, p.y, p.z + 8.0);
            break;
         case "endless_needles":
            this.spawnExtraHusk(level, p.x, p.y, p.z + 4.0);
            LivingEntity var15 = living(level, this.extraEntityIds.getLast());
            if (var15 instanceof LivingEntity) {
               var15.setHealth(2.0F);
            }
            break;
         case "spreading_needles":
            this.spawnExtraHusk(level, p.x + 0.86, p.y, p.z + 8.0);
            break;
         case "quick_scales":
         case "venom_surge":
            CloverSekkeCombat.seedVenomForQa(player, target, 2);
      }

      if (!"thread_the_gap".equals(node.id()) && !"quick_scales".equals(node.id())) {
         CloverMana.fill(player);
      } else {
         CloverMana.set(player, 20.0);
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      long now = level.getGameTime();
      String id = node.id();
      this.targetStartHp = target.getHealth() + target.getAbsorptionAmount();
      LivingEntity t2 = this.extraEntityIds.size() > 0 ? living(level, this.extraEntityIds.get(0)) : null;
      LivingEntity t3 = this.extraEntityIds.size() > 1 ? living(level, this.extraEntityIds.get(1)) : null;
      this.target2StartHp = t2 != null ? t2.getHealth() + t2.getAbsorptionAmount() : 0.0;
      this.target3StartHp = t3 != null ? t3.getHealth() + t3.getAbsorptionAmount() : 0.0;
      this.playerStartHp = player.getHealth() + player.getAbsorptionAmount();
      this.playerStartPos = player.position();
      this.manaStart = CloverMana.current(player);
      this.crawlLastX = this.playerStartPos.x;
      this.crawlTravel = 0.0;
      if ("shedding_brass".equals(id)) {
         this.slowApplied = true;
         player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 0, false, false, false));
      }

      boolean lizardCast = isLizardPrimary(id);
      castSekkeMove(player, lizardCast ? "sekke_poison_lizard" : "sekke_mana_blast");
      int captureOffset = captureOffsetFor(id);
      this.activeRun = new SekkeSkillQaDriver.ActiveRun(
         id, isTaken, player.getUUID(), target.getId(), t2 != null ? t2.getId() : -1, t3 != null ? t3.getId() : -1, now, now + captureOffset
      );
      return captureOffset;
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      releaseMoveKeys(mc, player);
      player.setDeltaMovement(Vec3.ZERO);
      player.hurtMarked = true;
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      String id = node.id();
      releaseMoveKeys(mc, player);
      this.restoreBlocks(player.level());
      this.discardExtras(player.level());
      SekkeSkillQaDriver.Metrics u = this.untaken.getOrDefault(id, SekkeSkillQaDriver.Metrics.EMPTY);
      SekkeSkillQaDriver.Metrics t = this.taken.getOrDefault(id, SekkeSkillQaDriver.Metrics.EMPTY);

      return switch (id) {
         case "needle_eye" -> check(t.targetLost() >= u.targetLost() + 0.75, "needle_eye dmg untaken=" + fmt(u.targetLost()) + " taken=" + fmt(t.targetLost()));
         case "turned_cuff" -> check(
            t.cuffArmed() && t.playerLost() <= u.playerLost() - 0.75,
            "turned_cuff armed=" + t.cuffArmed() + " playerLost untaken=" + fmt(u.playerLost()) + " taken=" + fmt(t.playerLost())
         );
         case "split_hem" -> check(
            t.target2Lost() >= u.target2Lost() + 0.85, "split_hem target2 dmg untaken=" + fmt(u.target2Lost()) + " taken=" + fmt(t.target2Lost())
         );
         case "brass_soles" -> check(
            !u.brassSolesModApplied() && t.brassSolesModApplied(),
            "brass_soles modifier untaken=" + u.brassSolesModApplied() + " taken=" + t.brassSolesModApplied()
         );
         case "true_bore" -> check(
            u.targetLost() <= 0.01 && t.targetLost() > 0.5, "true_bore 11.6b hit untaken=" + fmt(u.targetLost()) + " taken=" + fmt(t.targetLost())
         );
         case "bronze_retort" -> check(
            t.cuffArmed() && t.targetLost() >= u.targetLost() + 1.5,
            "bronze_retort second Blast dmg untaken=" + fmt(u.targetLost()) + " taken=" + fmt(t.targetLost())
         );
         case "nick_the_scales" -> check(
            t.nickPrimed() && t.targetLost() >= u.targetLost() + 0.95,
            "nick_the_scales primed=" + t.nickPrimed() + " blastDmg untaken=" + fmt(u.targetLost()) + " taken=" + fmt(t.targetLost())
         );
         case "thread_the_gap" -> check(
            u.target2Lost() > 0.0 && t.target2Lost() > 0.0 && Math.abs(t.manaDelta() - u.manaDelta() - 1.0) < 0.05,
            "thread_the_gap manaDelta untaken="
               + fmt(u.manaDelta())
               + " taken="
               + fmt(t.manaDelta())
               + " secondHit="
               + fmt(u.target2Lost())
               + "/"
               + fmt(t.target2Lost())
         );
         case "endless_needles" -> check(
            u.target2Lost() > 1.5 && t.target2Lost() > 1.5 && !u.blastReady() && t.blastReady() && t.endlessOnLockout(),
            "endless_needles kill="
               + fmt(u.target2Lost())
               + "/"
               + fmt(t.target2Lost())
               + " blastReady untaken="
               + u.blastReady()
               + " taken="
               + t.blastReady()
               + " lockout="
               + t.endlessOnLockout()
         );
         case "spreading_needles" -> check(
            u.target2Lost() <= 0.01 && t.target2Lost() > 0.5,
            "spreading_needles side foe dmg untaken=" + fmt(u.target2Lost()) + " taken=" + fmt(t.target2Lost())
         );
         case "three_rivets" -> check(
            t.target3Lost() >= u.target3Lost() + 1.5, "three_rivets target3 dmg untaken=" + fmt(u.target3Lost()) + " taken=" + fmt(t.target3Lost())
         );
         case "brass_recoil" -> check(
            t.playerRetreatZ() >= u.playerRetreatZ() + 0.08, "brass_recoil retreatZ untaken=" + fmt(u.playerRetreatZ()) + " taken=" + fmt(t.playerRetreatZ())
         );
         case "hairline_point" -> check(
            t.targetLost() >= u.targetLost() + 2.25 && u.target3Lost() > 0.5 && t.target3Lost() <= 0.01,
            "hairline_point t1 untaken="
               + fmt(u.targetLost())
               + " taken="
               + fmt(t.targetLost())
               + " t3 untaken="
               + fmt(u.target3Lost())
               + " taken="
               + fmt(t.target3Lost())
         );
         case "low_crawl" -> check(
            u.windupSpeed() < 0.75 && t.windupSpeed() > 0.97 && u.crawlTravel() > 0.5 && t.crawlTravel() > 0.5,
            "low_crawl windupSpeed untaken="
               + fmt(u.windupSpeed())
               + " taken="
               + fmt(t.windupSpeed())
               + " strafeTravel="
               + fmt(u.crawlTravel())
               + "/"
               + fmt(t.crawlTravel())
         );
         case "heel_of_the_glove" -> check(
            t.gloveArmed() && t.playerLost() <= u.playerLost() - 1.1,
            "heel_of_the_glove armed=" + t.gloveArmed() + " playerLost untaken=" + fmt(u.playerLost()) + " taken=" + fmt(t.playerLost())
         );
         case "split_tongue" -> check(
            u.targetLost() <= 0.01 && t.targetLost() > 0.5 && t.venomStacks() >= 1,
            "split_tongue 10.9b hit untaken=" + fmt(u.targetLost()) + " taken=" + fmt(t.targetLost()) + " venom=" + t.venomStacks()
         );
         case "venom_surge" -> check(
            t.targetLost() >= u.targetLost() + 2.5 && t.venomStacks() == 2,
            "venom_surge biteDmg untaken=" + fmt(u.targetLost()) + " taken=" + fmt(t.targetLost()) + " venom=" + t.venomStacks()
         );
         case "quick_scales" -> check(
            t.manaDelta() >= u.manaDelta() + 1.5, "quick_scales manaDelta untaken=" + fmt(u.manaDelta()) + " taken=" + fmt(t.manaDelta())
         );
         case "patient_fang" -> check(
            u.venomSpan() == 240 && t.venomSpan() == 300, "patient_fang venomSpan untaken=" + u.venomSpan() + " taken=" + t.venomSpan()
         );
         case "shedding_brass" -> check(
            t.targetLost() <= u.targetLost() - 0.75 && t.slowRemainingAfter() < u.slowRemainingAfter() - 5,
            "shedding_brass biteDmg untaken="
               + fmt(u.targetLost())
               + " taken="
               + fmt(t.targetLost())
               + " slowRem untaken="
               + u.slowRemainingAfter()
               + " taken="
               + t.slowRemainingAfter()
         );
         default -> SkillTreeScenario.CheckOutcome.pass("default Sekke node check");
      };
   }

   private static void releaseMoveKeys(Minecraft mc, @Nullable ServerPlayer player) {
      if (player != null) {
         player.setLastClientInput(Input.EMPTY);
      }

      mc.execute(() -> {
         mc.options.keyUp.setDown(false);
         mc.options.keyDown.setDown(false);
         mc.options.keyLeft.setDown(false);
         mc.options.keyRight.setDown(false);
      });
   }

   private SekkeSkillQaDriver.Metrics captureMetrics(ServerPlayer player, ServerLevel level, SekkeSkillQaDriver.ActiveRun run, long now) {
      LivingEntity t1 = living(level, run.targetId());
      LivingEntity t2 = living(level, run.target2Id());
      LivingEntity t3 = living(level, run.target3Id());
      double t1Lost = t1 != null ? Math.max(0.0, this.targetStartHp - (t1.getHealth() + t1.getAbsorptionAmount())) : 0.0;
      double t2Lost = t2 != null ? Math.max(0.0, this.target2StartHp - (t2.getHealth() + t2.getAbsorptionAmount())) : 0.0;
      double t3Lost = t3 != null ? Math.max(0.0, this.target3StartHp - (t3.getHealth() + t3.getAbsorptionAmount())) : 0.0;
      double pLost = Math.max(0.0, this.playerStartHp - (player.getHealth() + player.getAbsorptionAmount()));
      double retreatZ = this.playerStartPos.z - player.getZ();
      double manaDelta = CloverMana.current(player) - this.manaStart;
      MobEffectInstance slow = player.getEffect(MobEffects.SLOWNESS);
      int slowRem = slow != null ? slow.getDuration() : 0;
      int venomSpan = 0;
      int venomStacks = 0;
      if (t1 != null) {
         CloverSekkeStatus ts = CloverSekkeStatus.of(t1);

         for (CloverSekkeStatus.Venom v : ts.venom()) {
            if (v.source() == player.getId() && v.until() > now) {
               venomStacks += v.stacks();
               venomSpan = Math.max(venomSpan, v.span());
            }
         }
      }

      boolean blastReady = CloverSekkeKit.cooldownLeft(player, "sekke_mana_blast", 0.0F) <= 0.0F;
      boolean endlessLockout = CloverSkills.onCooldown(player, "sekke_endless_needles");
      return new SekkeSkillQaDriver.Metrics(
         t1Lost,
         t2Lost,
         t3Lost,
         pLost,
         retreatZ,
         this.peakPlayerVel,
         manaDelta,
         this.observedWindupSpeed,
         this.crawlTravel,
         this.observedBrassSolesMod,
         slowRem,
         venomSpan,
         venomStacks,
         this.observedCuffArmed,
         this.observedGloveArmed,
         this.observedNickPrimed,
         blastReady,
         endlessLockout
      );
   }

   private static boolean isLizardPrimary(String id) {
      return switch (id) {
         case "low_crawl", "heel_of_the_glove", "split_tongue", "venom_surge", "quick_scales", "patient_fang", "shedding_brass", "nick_the_scales" -> true;
         default -> false;
      };
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "thread_the_gap" -> List.of(22);
         case "brass_recoil" -> List.of(16);
         case "split_tongue" -> List.of(41, 48);
         default -> List.of();
      };
   }

   private static int captureOffsetFor(String id) {
      return switch (id) {
         case "needle_eye", "three_rivets", "hairline_point" -> 18;
         case "split_hem", "spreading_needles" -> 17;
         case "true_bore" -> 19;
         case "thread_the_gap" -> 19;
         case "turned_cuff" -> 30;
         case "bronze_retort" -> 46;
         case "brass_soles" -> 28;
         case "brass_recoil" -> 24;
         case "low_crawl" -> 34;
         case "heel_of_the_glove" -> 60;
         case "nick_the_scales" -> 51;
         case "split_tongue" -> 44;
         case "patient_fang" -> 46;
         case "quick_scales", "shedding_brass", "venom_surge" -> 47;
         default -> 18;
      };
   }

   private static void castSekkeMove(ServerPlayer player, String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book("sekke");
      if (book != null) {
         CloverGrimoires.Move move = book.page(moveId);
         if (move != null) {
            int page = book.moves().indexOf(move);
            if (page >= 0) {
               CloverPages.cast(player, page);
            }
         }
      }
   }

   private static void prepDummy(LivingEntity target) {
      AttributeInstance maxHp = target.getAttribute(Attributes.MAX_HEALTH);
      if (maxHp != null) {
         maxHp.setBaseValue(200.0);
      }

      target.setHealth(200.0F);
      target.setDeltaMovement(Vec3.ZERO);
      AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(1.0);
      }
   }

   private static void placeDummy(LivingEntity target, double x, double y, double z) {
      target.snapTo(x, y, z, 180.0F, 0.0F);
      target.setYHeadRot(180.0F);
      target.setYBodyRot(180.0F);
   }

   private void spawnExtraHusk(ServerLevel level, double x, double y, double z) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob != null) {
         mob.setNoAi(true);
         mob.setInvulnerable(false);
         mob.setPersistenceRequired();
         prepDummy(mob);
         placeDummy(mob, x, y, z);
         level.addFreshEntity(mob);
         this.extraEntityIds.add(mob.getId());
      }
   }

   private void buildWall(ServerLevel level, double cx, double cy, double cz) {
      BlockPos center = BlockPos.containing(cx, cy, cz);

      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = 0; dy <= 2; dy++) {
            BlockPos bp = center.offset(dx, dy, 0);
            this.savedBlocks.putIfAbsent(bp, level.getBlockState(bp));
            level.setBlockAndUpdate(bp, Blocks.COBBLESTONE.defaultBlockState());
         }
      }
   }

   private void restoreBlocks(ServerLevel level) {
      for (Entry<BlockPos, BlockState> e : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(e.getKey(), e.getValue());
      }

      this.savedBlocks.clear();
   }

   private void discardExtras(ServerLevel level) {
      for (int id : this.extraEntityIds) {
         Entity e = level.getEntity(id);
         if (e != null) {
            e.discard();
         }
      }

      this.extraEntityIds.clear();
   }

   @Nullable
   private static LivingEntity living(ServerLevel level, int id) {
      if (id < 0) {
         return null;
      } else {
         return level.getEntity(id) instanceof LivingEntity l ? l : null;
      }
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private record ActiveRun(String nodeId, boolean isTaken, UUID playerId, int targetId, int target2Id, int target3Id, long startTick, long sampleTick) {
   }

   private record Metrics(
      double targetLost,
      double target2Lost,
      double target3Lost,
      double playerLost,
      double playerRetreatZ,
      double peakPlayerVel,
      double manaDelta,
      double windupSpeed,
      double crawlTravel,
      boolean brassSolesModApplied,
      int slowRemainingAfter,
      int venomSpan,
      int venomStacks,
      boolean cuffArmed,
      boolean gloveArmed,
      boolean nickPrimed,
      boolean blastReady,
      boolean endlessOnLockout
   ) {
      static final SekkeSkillQaDriver.Metrics EMPTY = new SekkeSkillQaDriver.Metrics(
         0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, false, 0, 0, 0, false, false, false, false, false
      );
   }
}
