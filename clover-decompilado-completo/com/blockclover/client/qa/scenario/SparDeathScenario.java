package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.npc.CloverFighter;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayer.RespawnConfig;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import org.jspecify.annotations.Nullable;

public final class SparDeathScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String AUG = "prelude/aug_spar";
   private static final String SEP = "prelude/sep_final_trial";
   private static final String MAY = "prelude/may_first_to_yield";
   private static final int MARKER_SLOT = 5;
   private static final int XP_LEVEL = 5;
   private final String variant;
   private final Set<String> toasts = new HashSet<>();
   @Nullable
   private Mob rival;
   private String rivalName = "";
   @Nullable
   private Vec3 ring;
   private boolean deathSeen;
   private String deathMessage = "";
   @Nullable
   private Vec3 deathPos;
   @Nullable
   private ServerLevel deathLevel;
   private float hpAfterBlow = -1.0F;
   private long blowTick = -1L;
   private String windMove = "";
   private String deathProbe = "";
   private List<ItemStack> before = List.of();
   @Nullable
   private BlockPos bunk;
   private final Consumer<LivingDeathEvent> deathHook = this::onDeath;
   private final Consumer<Post> contactHook = this::onContact;
   private final Consumer<LivingDeathEvent> probeHook = this::probeDeath;

   public SparDeathScenario() {
      String v = System.getProperty("blockclover.qa.variant", "");
      this.variant = v != null && !v.isBlank() ? v.trim().toLowerCase(Locale.ROOT) : "asta";
   }

   @Override
   public String description() {
      return "Spar deaths kill, keep items/XP, send the step back to its talk; won bouts rest at full health and mana (" + this.variant + ")";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   private void onDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer p && !event.isCanceled()) {
         this.deathSeen = true;
         this.deathMessage = p.getCombatTracker().getDeathMessage().getString();
         this.deathPos = p.position();
         this.deathLevel = p.level();
      }
   }

   private void probeDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer p) {
         DamageSource var7 = event.getSource();
         Mob r = this.rival;
         LivingEntity credit = p.getKillCredit();
         FighterClaim claim = r == null ? null : Combat.claimOf(r);
         this.deathProbe = "type="
            + var7.typeHolder().getRegisteredName()
            + " by="
            + (var7.getEntity() == null ? null : var7.getEntity().getName().getString())
            + " credit="
            + (credit == null ? null : credit.getName().getString())
            + (
               claim == null
                  ? " rival=null"
                  : " present="
                     + claim.present()
                     + " spar="
                     + claim.spar()
                     + " over="
                     + claim.over()
                     + " kit="
                     + claim.kit()
                     + " owner="
                     + claim.owner()
                     + " canInteract="
                     + FightGroups.canInteract(r, p)
                     + " wind="
                     + Spars.activeWindRival(r, p)
            );
      }
   }

   private void onContact(Post event) {
      if (event.getEntity() instanceof ServerPlayer player
         && event.getSource().getEntity() instanceof Mob m
         && Spars.rival(player) == m
         && !(event.getHealthDamage() <= 0.0F)
         && event.getSource().is(Combat.MOVE)) {
         String move = Combat.resolvingMove();
         if (move != null && move.startsWith("yuno_")) {
            this.windMove = move;
         }
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      NeoForge.EVENT_BUS.unregister(this.deathHook);
      NeoForge.EVENT_BUS.unregister(this.contactHook);
      NeoForge.EVENT_BUS.unregister(this.probeHook);
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, this.deathHook);
      NeoForge.EVENT_BUS.addListener(Post.class, this.contactHook);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDeathEvent.class, this.probeHook);
      script.waitFor("alive", ANY, 0.0F, 30.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            } else if (mc.gui.screen() instanceof QuestMonthScreen && mc.player.tickCount % 40 == 0) {
               ClientAudit.Script.press(mc, 257);
            }

            return mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      script.action(
         "stage_" + this.variant,
         ANY,
         1.0F,
         (mc, s) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);

            for (String c : List.of(
               "gamerule spawn_mobs false",
               "gamerule advance_time false",
               "weather clear",
               "difficulty normal",
               "clear @a",
               "clover stats race @a human commoner",
               "clover stats grimoire @a none",
               "clover stats resetpoints @a"
            )) {
               ClientAudit.Script.runCommand(mc, c);
            }

            HageQa.personalHour(mc, 10);
            HageQa.onServer(
               mc,
               p -> {
                  if (!QuestQa.reset(p)) {
                     throw new IllegalStateException("Cannot reset quest save");
                  } else {
                     for (ServerLevel level : p.level().getServer().getAllLevels()) {
                        level.getGameRules().set(GameRules.KEEP_INVENTORY, false, p.level().getServer());
                     }

                     CloverGrimoires.Book luck = CloverGrimoires.book("luck");
                     CloverPlayerGrimoire.bind(p, luck);
                     p.getInventory().setSelectedSlot(0);
                     p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(luck));
                     p.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 7));
                     p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                     p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                     p.setExperienceLevels(5);
                     p.setGameMode(GameType.SURVIVAL);
                     p.getFoodData().setFoodLevel(20);
                     if ("may".equals(this.variant)) {
                        CloverStats.setLevel(p, 7);
                        QuestQa.month(p, "may");
                        QuestQa.complete(p, "prelude/may_mark");
                        QuestQa.start(p, "prelude/may_first_to_yield");
                        QuestQa.step(p, "prelude/may_first_to_yield");
                     } else if ("trial".equals(this.variant)) {
                        CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
                        CloverStats.setLevel(p, 9);
                        QuestQa.month(p, "september");
                        QuestQa.start(p, "prelude/sep_final_trial");
                        QuestQa.step(p, "prelude/sep_final_trial");
                        QuestQa.step(p, "prelude/sep_final_trial");
                     } else {
                        CloverStats.setLevel(p, 8);
                        QuestQa.month(p, "august");
                        QuestQa.start(p, "prelude/aug_spar");
                        int steps = "yuno".equals(this.variant) ? 3 : 1;

                        for (int i = 0; i < steps; i++) {
                           QuestQa.step(p, "prelude/aug_spar");
                        }
                     }

                     CloverPages.refresh(p);
                     PagePresentation.clear(p);
                     p.setHealth(p.getMaxHealth());
                     CloverMana.set(p, CloverMana.max(p));
                     s.log(
                        "staged "
                           + this.variant
                           + " step="
                           + stepOf(p, this.quest())
                           + " keepInventory="
                           + p.level().getGameRules().get(GameRules.KEEP_INVENTORY)
                     );
                     return null;
                  }
               }
            );
         }
      );
      String var2 = this.variant;
      switch (var2) {
         case "yuno":
            this.enter(script, "y", "s3", "square");
            this.fallDeath(script);
            this.enter(script, "y_again", "s3", "square");
            this.win(script, "y_again_1", true);
            this.restDeath(script, "y_rest");
            this.rejoin(script, "y_rest", "square", 1);
            relog(script, "y_relog");
            this.rejoin(script, "y_relog", "square", 1);
            this.win(script, "y_again_2", false);
            this.stepCheck(script, "y_done", "prelude/aug_spar", null);
            break;
         case "may":
            this.enter(script, "m", "offer", "square");
            this.lose(script, "m", "offer");
            this.enter(script, "m_again", "offer", "square");
            this.win(script, "m_again", false);
            this.stepCheck(script, "m_done", "prelude/may_first_to_yield", "return");
            break;
         case "trial":
            this.enter(script, "t", "meet", "skull");
            this.lose(script, "t", "meet");
            this.enter(script, "t_again", "meet", "skull");
            break;
         default:
            this.enter(script, "a", "s1", "square");
            this.win(script, "a_1", true);
            this.nextBout(script, "a");
            this.lose(script, "a_2", "s1");
            this.enter(script, "b", "s1", "square");
            script.action("b_spawnpoint", ANY, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
               this.bunk = p.blockPosition();
               p.setRespawnPosition(new RespawnConfig(RespawnData.of(p.level().dimension(), this.bunk, p.getYRot(), 0.0F), true), false);
               return null;
            }));
            this.lose(script, "b_1", "s1");
            script.action("b_spawnpoint_clear", ANY, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
               this.bunk = null;
               p.setRespawnPosition(null, false);
               return null;
            }));
            this.enter(script, "c", "s1", "square");
            this.win(script, "c_1", true);
            this.nextBout(script, "c");
            this.lose(script, "c_2", "s1");
            this.enter(script, "d", "s1", "square");
            this.win(script, "d_1", true);
            this.nextBout(script, "d");
            this.win(script, "d_2", false);
            this.stepCheck(script, "d_done", "prelude/aug_spar", "s3");
      }

      script.action("cleanup", ANY, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.CREATIVE);

         for (ServerLevel level : p.level().getServer().getAllLevels()) {
            level.getGameRules().set(GameRules.KEEP_INVENTORY, true, p.level().getServer());
         }

         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      script.done(ANY, 1.0F);
   }

   private String quest() {
      String var1 = this.variant;

      return switch (var1) {
         case "trial" -> "prelude/sep_final_trial";
         case "may" -> "prelude/may_first_to_yield";
         default -> "prelude/aug_spar";
      };
   }

   @Nullable
   private Mob rivalOf(ServerPlayer p) {
      return "may".equals(this.variant) ? HageFieldEncounters.activeFoe(p, "footwork") : Spars.rival(p);
   }

   private String spar() {
      String var1 = this.variant;

      return switch (var1) {
         case "trial" -> "bout";
         case "yuno" -> "s4";
         case "may" -> "fight";
         default -> "s2";
      };
   }

   private void enter(ClientAudit.Script script, String tag, String talk, String place) {
      script.action(
         tag + "_enter",
         ANY,
         0.3F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               this.toasts.clear();
               String before = stepOf(p, this.quest());
               if (talk.equals(before)) {
                  QuestQa.step(p, this.quest());
               } else if (!this.spar().equals(before) || count(p, this.quest()) != 0) {
                  s.log(tag + " restage: step=" + before + " count=" + count(p, this.quest()) + " (no return to " + talk + ")");
                  this.restage(p);
               }

               QuestQa.goTo(p, place);
               s.log(
                  tag
                     + " enter: step "
                     + before
                     + " -> "
                     + stepOf(p, this.quest())
                     + " hp="
                     + p.getHealth()
                     + "/"
                     + p.getMaxHealth()
                     + " mana="
                     + fmt(CloverMana.current(p))
                     + "/"
                     + fmt(CloverMana.max(p))
                     + " slot0="
                     + p.getInventory().getItem(0)
                     + " chest="
                     + p.getItemBySlot(EquipmentSlot.CHEST)
                     + " head="
                     + p.getItemBySlot(EquipmentSlot.HEAD)
               );
               return null;
            }
         )
      );
      this.nextBout(script, tag);
   }

   private void restage(ServerPlayer p) {
      QuestQa.reset(p);
      if ("may".equals(this.variant)) {
         QuestQa.month(p, "may");
         QuestQa.complete(p, "prelude/may_mark");
         QuestQa.start(p, "prelude/may_first_to_yield");
         QuestQa.step(p, "prelude/may_first_to_yield");
      } else if ("trial".equals(this.variant)) {
         QuestQa.month(p, "september");
         QuestQa.start(p, "prelude/sep_final_trial");
         QuestQa.step(p, "prelude/sep_final_trial");
         QuestQa.step(p, "prelude/sep_final_trial");
      } else {
         QuestQa.month(p, "august");
         QuestQa.start(p, "prelude/aug_spar");

         for (int i = 0; i < ("yuno".equals(this.variant) ? 3 : 1); i++) {
            QuestQa.step(p, "prelude/aug_spar");
         }
      }

      p.setHealth(p.getMaxHealth());
   }

   private void nextBout(ClientAudit.Script script, String tag) {
      script.waitFor(tag + "_bout_starts", ANY, 0.2F, 25.0F, mc -> {
         this.pollToasts();
         return server(mc, p -> {
            Mob r = this.rivalOf(p);
            if (r == null) {
               return false;
            } else {
               this.rival = r;
               this.rivalName = r.getName().getString();
               this.ring = r.position();
               return true;
            }
         });
      });
      script.action(
         tag + "_fresh_bout",
         ANY,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               Mob r = this.rival;
               boolean ok = r != null
                  && r.getHealth() >= r.getMaxHealth() - 0.01F
                  && !Combat.claimOf(r).over()
                  && p.getHealth() >= p.getMaxHealth() - 0.1F
                  && CloverMana.current(p) >= CloverMana.max(p) - 0.5;
               HageQa.result(s, tag + "_bout_fresh", ok, this.sides(p) + " step=" + stepOf(p, this.quest()) + " count=" + count(p, this.quest()));
               return null;
            }
         )
      );
   }

   private void win(ClientAudit.Script script, String tag, boolean breather) {
      long[] last = new long[]{Long.MIN_VALUE};
      int[] diag = new int[]{0};
      script.waitFor(
         tag + "_win",
         ANY,
         0.2F,
         15.0F,
         mc -> {
            this.pollToasts();
            return server(
               mc,
               p -> {
                  Mob r = this.rival;
                  if (r != null && this.rivalOf(p) == r && !r.isRemoved()) {
                     long now = p.level().getGameTime();
                     if (last[0] == Long.MIN_VALUE || now - last[0] >= 5L) {
                        last[0] = now;
                        r.invulnerableTime = 0;
                        float before = r.getHealth();
                        boolean landed = Combat.strike(p, r, new Strike(1000.0F, 1, 0.0, Strike.Kind.MOVE, 0.0, null, 0.0, true));
                        if (diag[0]++ < 3) {
                           script.log(
                              tag
                                 + " strike landed="
                                 + landed
                                 + " canHarm="
                                 + Combat.canHarm(p, r)
                                 + " story="
                                 + Combat.storyAllows(p, r)
                                 + " interact="
                                 + FightGroups.canInteract(p, r)
                                 + " party="
                                 + Parties.canHarm(p, r)
                                 + " dist="
                                 + fmt(p.distanceTo(r))
                                 + " hp="
                                 + before
                                 + "->"
                                 + r.getHealth()
                                 + " invuln="
                                 + r.isInvulnerable()
                                 + " brainInvuln="
                                 + (r instanceof CloverFighter f && f.brain() instanceof McBrain mb && mb.kit().invulnerable())
                                 + " guarded="
                                 + Combat.guardedBlows(r)
                                 + " creative="
                                 + p.isCreative()
                           );
                        }
                     }

                     return false;
                  } else {
                     return true;
                  }
               }
            );
         }
      );
      script.action(
         tag + "_after_win",
         ANY,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               s.log(
                  tag
                     + " after win: "
                     + this.sides(p)
                     + " step="
                     + stepOf(p, this.quest())
                     + " count="
                     + count(p, this.quest())
                     + " rivalActive="
                     + (this.rivalOf(p) != null)
               );
               if (!breather) {
                  return null;
               } else {
                  Mob r = this.rival;
                  boolean ok = p.getHealth() >= p.getMaxHealth() - 0.1F
                     && CloverMana.current(p) >= CloverMana.max(p) - 0.5
                     && r != null
                     && r.getHealth() >= r.getMaxHealth() - 0.01F
                     && count(p, this.quest()) == 1
                     && this.spar().equals(stepOf(p, this.quest()));
                  HageQa.result(s, tag + "_breather_full", ok, this.sides(p) + " step=" + stepOf(p, this.quest()) + " count=" + count(p, this.quest()));
                  return null;
               }
            }
         )
      );
      if (breather) {
         this.toast(script, tag + "_breather_notice", "spar_breather");
      }
   }

   private void lose(ClientAudit.Script script, String tag, String talk) {
      script.action(
         tag + "_blow",
         ANY,
         0.2F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               this.deathSeen = false;
               this.deathMessage = "";
               this.toasts.clear();
               Mob r = this.rival;
               if (r == null) {
                  s.log(tag + " no rival to land the blow");
                  return null;
               } else {
                  p.invulnerableTime = 0;
                  this.deathPos = p.position();
                  this.deathLevel = p.level();
                  this.blowTick = p.level().getGameTime();
                  this.before = snapshot(p);
                  p.setHealth(1.0F);
                  boolean hurt = p.hurtServer(p.level(), p.damageSources().mobAttack(r), 40.0F);
                  this.hpAfterBlow = p.getHealth();
                  s.log(
                     tag
                        + " blow: hurt="
                        + hurt
                        + " hp after="
                        + this.hpAfterBlow
                        + " dead="
                        + p.isDeadOrDying()
                        + " canHarm="
                        + Combat.canHarm(r, p)
                        + " participant="
                        + FightGroups.participants(r).contains(p)
                        + " probe="
                        + this.deathProbe
                  );
                  return null;
               }
            }
         )
      );
      this.afterDeath(script, tag, talk);
   }

   private void fallDeath(ClientAudit.Script script) {
      script.waitFor(
         "y_wind_credit_then_fall",
         ANY,
         0.0F,
         60.0F,
         mc -> server(
            mc,
            p -> {
               Mob r = this.rivalOf(p);
               DamageSource hit = p.getLastDamageSource();
               if (r != null
                  && !this.windMove.isEmpty()
                  && hit != null
                  && hit.is(Combat.MOVE)
                  && hit.getEntity() == r
                  && p.getKillCredit() == r
                  && Spars.activeWindRival(r, p)) {
                  this.deathSeen = false;
                  this.deathMessage = "";
                  this.toasts.clear();
                  this.deathPos = p.position();
                  this.deathLevel = p.level();
                  this.blowTick = p.level().getGameTime();
                  this.before = snapshot(p);
                  p.causeFallDamage(100.0, 1.0F, p.damageSources().fall());
                  this.hpAfterBlow = p.getHealth();
                  return true;
               } else {
                  return false;
               }
            }
         )
      );
      this.afterDeath(script, "y_fall", "s3");
   }

   private void afterDeath(ClientAudit.Script script, String tag, String talk) {
      script.waitFor(tag + "_death_and_respawn", ANY, 0.0F, 10.0F, mc -> {
         this.pollToasts();
         if (mc.player == null) {
            return false;
         } else if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else {
            boolean clientBack = mc.player.isAlive() && mc.gui.screen() == null;
            return server(mc, p -> this.deathSeen ? p.isAlive() && clientBack : p.level().getGameTime() - this.blowTick > 40L);
         }
      });
      this.toast(script, tag + "_spar_down_notice", "spar_down");
      script.action(
         tag + "_death_checks",
         ANY,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               Mob r = this.rival;
               HageQa.result(
                  s,
                  tag + "_killing_blow_kills",
                  this.deathSeen,
                  "hpAfterBlow="
                     + this.hpAfterBlow
                     + " alive="
                     + p.isAlive()
                     + " hpNow="
                     + p.getHealth()
                     + "/"
                     + p.getMaxHealth()
                     + " manaNow="
                     + fmt(CloverMana.current(p))
                     + "/"
                     + fmt(CloverMana.max(p))
               );
               HageQa.result(
                  s,
                  tag + "_death_message",
                  this.deathMessage.contains("in a spar") && this.deathMessage.contains(this.rivalName),
                  "message='" + this.deathMessage + "' rival=" + this.rivalName
               );
               s.log(tag + " death probe: " + this.deathProbe);
               ItemStack marker = p.getInventory().getItem(5);
               List<ItemStack> after = snapshot(p);
               int changed = 0;

               for (int i = 0; i < Math.max(this.before.size(), after.size()); i++) {
                  if (i >= this.before.size()
                     || i >= after.size()
                     || !ItemStack.isSameItem(this.before.get(i), after.get(i))
                     || this.before.get(i).getCount() != after.get(i).getCount()) {
                     changed++;
                  }
               }

               boolean items = changed == 0
                  && marker.is(Items.DIAMOND)
                  && marker.getCount() == 7
                  && p.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE)
                  && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET);
               HageQa.result(
                  s,
                  tag + "_keeps_items_and_xp",
                  items && p.experienceLevel == 5,
                  "changedSlots="
                     + changed
                     + " slot5="
                     + marker
                     + " chest="
                     + p.getItemBySlot(EquipmentSlot.CHEST)
                     + " head="
                     + p.getItemBySlot(EquipmentSlot.HEAD)
                     + " xpLevel="
                     + p.experienceLevel
               );
               int drops = this.deathLevel != null && this.deathPos != null
                  ? this.deathLevel.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(this.deathPos, 24.0, 24.0, 24.0)).size()
                  : -1;
               HageQa.result(s, tag + "_no_item_drops", drops == 0, "itemEntitiesNearDeath=" + drops);
               String step = stepOf(p, this.quest());
               int count = count(p, this.quest());
               HageQa.result(s, tag + "_back_to_talk", talk.equals(step) && count == 0, "step=" + step + " count=" + count);
               boolean yielded = this.rivalOf(p) == null && (r == null || r.isRemoved() || Combat.claimOf(r).over());
               HageQa.result(
                  s,
                  tag + "_rival_yields",
                  yielded,
                  "rival="
                     + this.rivalOf(p)
                     + " rivalRemoved="
                     + (r == null ? null : r.isRemoved())
                     + " claimOver="
                     + (r == null ? null : Combat.claimOf(r).over())
                     + " rivalHp="
                     + (r == null ? null : r.getHealth() + "/" + r.getMaxHealth())
               );
               RespawnConfig spawn = p.getRespawnConfig();
               BlockPos worldSpawn = p.level().getServer().overworld().getRespawnData().pos();
               boolean normalPlace = this.bunk != null
                  ? p.level().dimension().identifier().getPath().equals("hage") && p.blockPosition().distManhattan(this.bunk) <= 2
                  : p.level() == p.level().getServer().overworld()
                     && Math.abs(p.getBlockX() - worldSpawn.getX()) <= 12
                     && Math.abs(p.getBlockZ() - worldSpawn.getZ()) <= 12;
               HageQa.result(
                  s,
                  tag + "_respawn_at_normal_place",
                  normalPlace,
                  "pos="
                     + p.blockPosition()
                     + " dim="
                     + p.level().dimension().identifier()
                     + " expected="
                     + (this.bunk != null ? "spawnpoint " + this.bunk : "world spawn " + worldSpawn)
               );
               s.log(
                  tag
                     + " respawn: pos="
                     + p.blockPosition()
                     + " dim="
                     + p.level().dimension().identifier()
                     + " deathPos="
                     + this.deathPos
                     + " deathDim="
                     + (this.deathLevel == null ? null : this.deathLevel.dimension().identifier())
                     + " ring="
                     + this.ring
                     + " distRing="
                     + (this.ring != null && p.level() == this.deathLevel ? fmt(p.position().distanceTo(this.ring)) : "n/a")
                     + " respawnConfig="
                     + (spawn == null ? "none" : spawn.respawnData().pos())
                     + " worldSpawn="
                     + p.level().getServer().overworld().getRespawnData().pos()
               );
               return null;
            }
         )
      );
   }

   private void restDeath(ClientAudit.Script script, String tag) {
      script.action(tag + "_ordinary_death", ANY, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.invulnerableTime = 0;
         p.setHealth(1.0F);
         p.hurtServer(p.level(), p.damageSources().generic(), 40.0F);
         s.log(tag + " ordinary death during the rest: dead=" + p.isDeadOrDying() + " probe=" + this.deathProbe);
         return null;
      }));
      script.waitFor(tag + "_respawned", ANY, 0.0F, 15.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else {
            return mc.player.isAlive() && mc.gui.screen() == null && server(mc, p -> p.isAlive());
         }
      });
   }

   private void rejoin(ClientAudit.Script script, String tag, String place, int won) {
      script.action(
         tag + "_return",
         ANY,
         0.3F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               String step = stepOf(p, this.quest());
               int count = count(p, this.quest());
               HageQa.result(
                  s, tag + "_step_kept", this.spar().equals(step) && count == won, "step=" + step + " count=" + count + " expected=" + this.spar() + "/" + won
               );
               QuestQa.goTo(p, place);
               return null;
            }
         )
      );
      this.nextBout(script, tag);
   }

   private static void relog(ClientAudit.Script script, String tag) {
      script.action(tag + "_out", ANY, 0.3F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor(tag + "_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         tag + "_in", ANY, 1.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor(tag + "_back_in", ANY, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      script.waitFor(tag + "_in_game", ANY, 1.0F, 30.0F, mc -> mc.gui.screen() == null && mc.player != null && mc.player.isAlive());
   }

   private void toast(ClientAudit.Script script, String name, String kind) {
      int[] ticks = new int[]{0};
      script.waitFor(name + "_wait", ANY, 0.0F, 5.0F, mc -> {
         this.pollToasts();
         return this.toasts.contains(kind) || ++ticks[0] > 60;
      });
      script.action(name, ANY, 0.0F, (mc, s) -> HageQa.result(s, name, this.toasts.contains(kind), "seen=" + this.toasts));
   }

   private void stepCheck(ClientAudit.Script script, String tag, String quest, @Nullable String expected) {
      script.action(tag, ANY, 0.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         String step = stepOf(p, quest);
         boolean ok = expected == null ? !this.spar().equals(step) : expected.equals(step);
         HageQa.result(s, tag + "_step", ok, "step=" + step + " count=" + count(p, quest) + " expected=" + expected);
         return null;
      }));
   }

   private void pollToasts() {
      for (String kind : List.of("spar_breather", "spar_down", "step_done", "level_up", "item", "loot", "gift", "field_bonus", "party")) {
         if (QuestHud.hasLiveToastKind(kind)) {
            this.toasts.add(kind);
         }
      }
   }

   private String sides(ServerPlayer p) {
      Mob r = this.rival;
      String rivalSide = r == null
         ? "rival=null"
         : "rival hp="
            + r.getHealth()
            + "/"
            + r.getMaxHealth()
            + " claimOver="
            + Combat.claimOf(r).over()
            + " brain="
            + (r instanceof CloverFighter f && f.brain() != null)
            + " removed="
            + r.isRemoved();
      return "player hp="
         + p.getHealth()
         + "/"
         + p.getMaxHealth()
         + " mana="
         + fmt(CloverMana.current(p))
         + "/"
         + fmt(CloverMana.max(p))
         + " exhausted="
         + CloverMana.of(p).exhausted()
         + "; "
         + rivalSide;
   }

   private static List<ItemStack> snapshot(ServerPlayer p) {
      Inventory inv = p.getInventory();
      ArrayList<ItemStack> out = new ArrayList<>();

      for (int i = 0; i < inv.getContainerSize(); i++) {
         out.add(inv.getItem(i).copy());
      }

      return out;
   }

   @Nullable
   private static String stepOf(ServerPlayer p, String quest) {
      QuestData.Step step = QuestService.currentStep(p, quest);
      return step == null ? null : step.id;
   }

   private static int count(ServerPlayer p, String quest) {
      QuestState state = QuestService.state(p);
      QuestState.Progress progress = state == null ? null : state.quests.get(quest);
      return progress == null ? -1 : progress.count;
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.1f", v);
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> check) {
      try {
         return HageQa.onServer(mc, check);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
