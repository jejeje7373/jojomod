package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FoodWheelService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.EatFoodPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthCombatActivity;
import com.blockclover.stats.StatsTable;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class HealthRecoveryScenario implements ClientQaScenario {
   private static final int NPC_DELAY = 100;
   private static final int PVP_DELAY = 200;
   private static final int TRICKLE_DELAY = 60;
   private static final int INTERVAL = 5;
   private static final double OUT_STEP = 0.02;
   private static final double IN_STEP = 6.25E-4;
   private static final Gson JSON = new Gson();
   private final Map<BlockPos, BlockState> terrain = new LinkedHashMap<>();
   private ClientAudit.Script audit;
   private ServerPlayer traveler;
   private Mob boar;
   private int boarAgeAtExit;
   private float preGroundHealth;
   private boolean groundHit;
   private HealthRecoveryScenario.Window window;
   private volatile boolean done;
   private boolean stanceDropped;
   private boolean toggleOff;
   private boolean toggleOn;
   private boolean sawOff;
   private boolean pvpNpcTriggered;
   private volatile int phaseAge;
   private boolean savedNatural;
   private boolean savedMobs;
   private float beforeTouch;
   private double beforeTouchMana;

   @Override
   public String description() {
      return "Wave-2 health recovery: 5 s NPC / 10 s PvP delay, 8%/s refill, 3 s in-combat trickle, food tiers and exhaustion";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.waitFor("wake_qa_traveler", any, 0.0F, 40.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.getSingleplayerServer() != null;
         }
      });
      s.action("prepare_hage_lane_boar", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::sample);
         NeoForge.EVENT_BUS.addListener(this::damage);
         HageQa.onServer(mc, p -> {
            this.traveler = p;
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 5);
            if (!QuestQa.goTo(p, "lane")) {
               throw new IllegalStateException("Hage lane missing");
            } else {
               MinecraftServer server = p.level().getServer();
               this.savedNatural = (Boolean)p.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION);
               this.savedMobs = (Boolean)p.level().getGameRules().get(GameRules.SPAWN_MOBS);
               server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
               p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, server);
               p.level().getGameRules().set(GameRules.SPAWN_MOBS, false, server);
               p.removeAllEffects();
               p.setAbsorptionAmount(0.0F);
               p.removeData(CloverAttachments.ROAD_TRINKETS);
               CloverStats.setRace(p, "human", "commoner");
               CloverStats.resetPoints(p);
               CloverStats.setLevel(p, 4);
               CloverPlayerGrimoire.bind(p, CloverGrimoires.book("hage_three_leaf"));
               p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("hage_three_leaf")));
               fullFood(p);
               Vec3 ground = SiteGround.near(p.level(), p.position().add(7.0, 0.0, 0.0));
               if (ground == null) {
                  throw new IllegalStateException("No safe ground in Hage lane");
               } else {
                  p.teleportTo(p.level(), ground.x, ground.y, ground.z, Set.of(), 90.0F, 0.0F, true);
                  Vec3 site = SiteGround.near(p.level(), ground.add(-2.0, 0.0, 0.0));
                  if (site == null) {
                     throw new IllegalStateException("No boar footing");
                  } else {
                     this.boar = FighterKits.spawn(p.level(), "boar", site, -90.0F);
                     if (this.boar != null && FighterKits.attach(this.boar, "boar", 5, p.getUUID())) {
                        p.attack(this.boar);
                        p.setHealth(32.0F);
                        return null;
                     } else {
                        throw new IllegalStateException("No Hage boar combat body");
                     }
                  }
               }
            }
         });
      });
      s.waitFor("enter_battle_mode", any, 0.0F, 30.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.gui.screen() != null || mc.player == null) {
            return false;
         } else if (BattleMode.on()) {
            return true;
         } else {
            KeyMapping.click(BattleMode.KEY.getKey());
            return false;
         }
      });
      s.waitFor("genuine_encounter_acquires_participant", any, 0.0F, 50.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> this.targeted());
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      this.window(
         s,
         "native_aggro_in_combat_trickle",
         130,
         p -> {
            Vec3 perch = SiteGround.near(p.level(), this.boar.position().add(3.0, 0.0, 0.0));
            if (perch == null) {
               throw new IllegalStateException("No safe perch");
            } else {
               BlockPos top = BlockPos.containing(perch).above(3);
               this.terrain.put(top, p.level().getBlockState(top));
               p.level().setBlockAndUpdate(top, Blocks.STONE.defaultBlockState());
               p.teleportTo(p.level(), top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5, Set.of(), 90.0F, 0.0F, true);
               p.setHealth(32.0F);
               HealthCombatActivity.hurt(p);
               fullFood(p);
               StatsTable.HealthRecovery r = CloverStats.table().healthRecovery();
               this.check(
                  "wave2_table_loaded",
                  r.npcDelayTicks() == 100
                     && r.playerDelayTicks() == 200
                     && r.intervalTicks() == 5
                     && r.combatQuietTicks() == 60
                     && p.getMaxHealth() > 52.0F
                     && p.getMaxHealth() < 54.0F
                     && CloverStats.stats(p).level() == 4
                     && Combat.claimOf(this.boar).level() == 5
                     && p.getUUID().equals(Combat.claimOf(this.boar).owner()),
                  "rule=" + r + " max=" + p.getMaxHealth() + " kit=" + Combat.claimOf(this.boar)
               );
            }
         },
         w -> {
            List<HealthRecoveryScenario.Change> trickle = w.matching(6.25E-4);
            List<HealthRecoveryScenario.Change> fast = w.atLeast(w.maximum * 0.02 * 0.5);
            return w.longestTarget >= 100
               && w.losses.isEmpty()
               && fast.isEmpty()
               && !trickle.isEmpty()
               && trickle.getFirst().tick() >= 59
               && trickle.size() >= 12;
         }
      );
      s.action(
         "drink_moguro_juice_under_aggro",
         any,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               float before = p.getHealth();
               p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("moguro_juice")));
               FoodWheelService.request(p, new EatFoodPayload(true, 0, "moguro_juice"));
               boolean targeted = this.targeted();
               this.check(
                  "accepted_food_heal_during_fight",
                  targeted
                     && Math.abs(p.getHealth() - before - 2.0F) < 0.001
                     && ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).countOf("moguro_juice") == 0,
                  "targeted=" + targeted + " player " + before + " -> " + p.getHealth()
               );
               return null;
            }
         )
      );
      s.action("rejoin_grounded_fight", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.restoreTerrain();
         this.preGroundHealth = p.getHealth();
         this.groundHit = false;
         Vec3 at = SiteGround.near(p.level(), this.boar.position().add(0.85, 0.0, 0.0));
         if (at == null) {
            throw new IllegalStateException("No standable ground beside Hage boar");
         } else {
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         }
      }));
      s.waitFor("receive_hage_boar_attack", any, 0.0F, 35.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> this.groundHit && p.getHealth() < this.preGroundHealth);
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      this.window(
         s,
         "leave_fight_with_B_on",
         160,
         p -> {
            Vec3 retreat = this.boar.position().add(56.0, 0.0, 0.0);
            int height = p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(retreat.x), (int)Math.floor(retreat.z));
            Vec3 safe = SiteGround.near(p.level(), new Vec3(retreat.x, height, retreat.z), 6);
            if (safe == null) {
               throw new IllegalStateException("No safe ground beyond the Hage boar's leash");
            } else {
               p.teleportTo(p.level(), safe.x, safe.y, safe.z, Set.of(), 90.0F, 0.0F, true);
               this.boarAgeAtExit = this.boar.tickCount;
               p.getFoodData().setFoodLevel(20);
               p.getFoodData().setSaturation(0.0F);
               p.causeFoodExhaustion(7.2F);
            }
         },
         w -> this.boar.tickCount - this.boarAgeAtExit > 100
            && w.lastTargetTick < 12
            && w.lastThreat - w.start >= -12L
            && w.lastThreat - w.start <= 12L
            && w.hasFastSequence((int)(100L + w.lastThreat - w.start), 8, 1.0)
            && w.endFood < 20
      );
      this.window(s, "pvp_delay_and_npc_anti_bypass", 230, p -> {
         this.pvpNpcTriggered = false;
         p.setHealth(p.getMaxHealth() * 0.4F);
         fullFood(p);
         HealthCombatActivity.hurt(p);
         HealthCombatActivity.pursuedByPlayer(p);
      }, w -> {
         List<HealthRecoveryScenario.Change> earlyFast = w.gains.stream().filter(g -> g.tick() < 199 && g.delta() >= w.maximum * 0.02 * 0.5).toList();
         return this.pvpNpcTriggered && earlyFast.isEmpty() && w.hasFastSequence(200, 5, 1.0);
      });
      this.window(s, "food_half_tier", 125, p -> {
         p.setHealth(p.getMaxHealth() * 0.4F);
         p.getFoodData().setFoodLevel(10);
         p.getFoodData().setSaturation(0.0F);
         Mob target = this.stationaryHusk(p);
         p.attack(target);
         target.discard();
         HealthCombatActivity.hurt(p);
      }, w -> w.hasFastSequence(100, 4, 0.8));
      this.window(s, "food_low_tier", 125, p -> {
         p.setHealth(p.getMaxHealth() * 0.4F);
         p.getFoodData().setFoodLevel(3);
         p.getFoodData().setSaturation(0.0F);
         Mob target = this.stationaryHusk(p);
         p.attack(target);
         target.discard();
         HealthCombatActivity.hurt(p);
      }, w -> w.hasFastSequence(100, 4, 0.3));
      this.window(
         s,
         "outgoing_hostile_attack",
         120,
         p -> {
            p.setHealth(p.getMaxHealth() * 0.4F);
            fullFood(p);
            Mob target = this.stationaryHusk(p);
            float before = target.getHealth();
            float playerBefore = p.getHealth();
            p.attack(target);
            this.check(
               "real_outgoing_contact",
               target.getHealth() < before && p.getHealth() == playerBefore,
               "target " + before + " -> " + target.getHealth() + ", player " + playerBefore
            );
            target.discard();
            HealthCombatActivity.hurt(p);
         },
         w -> w.hasFastSequence(100, 3, 1.0)
      );
      this.window(s, "incoming_hostile_hit", 120, p -> {
         p.setHealth(p.getMaxHealth() * 0.5F);
         fullFood(p);
         Mob attacker = this.stationaryHusk(p);
         float before = p.getHealth();
         attacker.doHurtTarget(p.level(), p);
         this.check("accepted_incoming_hit", p.getHealth() < before, "player " + before + " -> " + p.getHealth());
         attacker.discard();
      }, w -> w.hasFastSequence(100, 3, 1.0));
      this.window(s, "native_poison", 320, p -> {
         p.setHealth(p.getMaxHealth() * 0.6F);
         fullFood(p);
         HealthCombatActivity.hurt(p);
         p.addEffect(new MobEffectInstance(MobEffects.POISON, 180, 0));
      }, w -> {
         if (w.losses.size() < 5) {
            return false;
         } else {
            int lastHit = w.losses.getLast().tick();
            List<HealthRecoveryScenario.Change> duringPoison = w.gains.stream().filter(g -> g.tick() <= lastHit + 60 - 2).toList();
            return Math.abs(w.lastThreat - w.start - lastHit) <= 1L && duringPoison.isEmpty() && w.hasFastSequence(lastHit + 100, 3, 1.0);
         }
      });
      this.window(s, "gamerule_off", 120, p -> {
         p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, p.level().getServer());
         fullFood(p);
         p.setHealth(p.getMaxHealth() / 2.0F);
         HealthCombatActivity.hurt(p);
      }, w -> w.gains.isEmpty() && w.losses.isEmpty());
      s.action("explicit_healing_potion_works", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         float before = p.getHealth();
         PotionContents.createItemStack(Items.POTION, Potions.HEALING).finishUsingItem(p.level(), p);
         this.check("healing_potion_with_natural_regen_off", Math.abs(p.getHealth() - before - 4.0F) < 0.001, "player " + before + " -> " + p.getHealth());
         return null;
      }));
      this.window(s, "empty_food", 120, p -> {
         p.setHealth(0.5F);
         p.getFoodData().setFoodLevel(0);
         p.getFoodData().setSaturation(0.0F);
         p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, p.level().getServer());
         HealthCombatActivity.hurt(p);
      }, w -> w.gains.isEmpty() && w.losses.isEmpty());
      this.window(s, "peaceful_single_channel", 120, p -> {
         fullFood(p);
         p.setHealth(p.getMaxHealth() / 2.0F);
         Mob target = this.stationaryHusk(p);
         p.attack(target);
         target.discard();
         HealthCombatActivity.hurt(p);
         MinecraftServer server = p.level().getServer();
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty peaceful");
      }, w -> w.hasFastSequence(100, 3, 1.0));
      this.window(s, "devil_single_capped_channel", 130, p -> {
         MinecraftServer server = p.level().getServer();
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
         CloverStats.setRace(p, "devil", "highest");
         p.setHealth((float)(p.getMaxHealth() * 0.954));
         fullFood(p);
         Mob attacker = this.stationaryHusk(p);
         p.attack(attacker);
         attacker.discard();
         HealthCombatActivity.hurt(p);
      }, w -> w.hasFastSequence(100, 2, 1.0) && Math.abs(w.previous - w.maximum) < 0.001F);
      this.window(s, "stance_toggles_do_not_restart_recovery", 120, p -> {
         CloverStats.setRace(p, "human", "commoner");
         p.setHealth(p.getMaxHealth() / 2.0F);
         fullFood(p);
         Mob target = this.stationaryHusk(p);
         p.attack(target);
         target.discard();
         HealthCombatActivity.hurt(p);
      }, w -> this.sawOff && this.toggleOn && w.hasFastSequence(100, 3, 1.0));
      HageQa.allPages(s);
      s.action("equip_healing_touch", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverGrimoires.Book book = CloverGrimoires.book("mimosa");
         CloverPlayerGrimoire.bind(p, book);
         p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
         CloverMana.fill(p);
         this.beforeTouchMana = CloverMana.current(p);
         p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, p.level().getServer());
         p.setHealth(p.getMaxHealth() / 2.0F);
         this.beforeTouch = p.getHealth();
         return null;
      }));
      s.waitFor("mimosa_page_ready", any, 0.0F, 20.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.player != null && mc.gui.screen() == null && CloverPlayerGrimoire.is(mc.player, "mimosa") && BattleMode.on()) {
            MoveBarPaint.Bar bar = BattleMode.bar();
            String touch = "mimosa_healing_flower_touch";
            return bar != null && bar.open() >= 6 && touch.equals(bar.slots().get(HageQa.page(mc, touch)).icon()) && CloverPages.unlocked(mc.player, touch);
         } else {
            return false;
         }
      });
      s.action("use_held_healing_flower_touch", any, 0.0F, (mc, a) -> {
         String move = "mimosa_healing_flower_touch";
         mc.player.setXRot(-80.0F);
         BattleMode.slotKey(HageQa.page(mc, move)).setDown(true);
         HageQa.castPage(mc, move);
      });
      s.waitFor(
         "healing_spell_reaches_client_and_server",
         any,
         0.0F,
         18.0F,
         mc -> {
            if (mc.player.getHealth() <= this.beforeTouch) {
               return false;
            } else {
               try {
                  return HageQa.onServer(
                     mc,
                     p -> {
                        float hp = p.getHealth();
                        boolean healed = hp > this.beforeTouch
                           && CloverMana.current(p) < this.beforeTouchMana
                           && !(Boolean)p.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION);
                        if (healed) {
                           this.audit
                              .log("HEALING_TOUCH health " + this.beforeTouch + " -> " + hp + ", mana " + this.beforeTouchMana + " -> " + CloverMana.current(p));
                        }

                        return healed;
                     }
                  );
               } catch (Exception var3) {
                  throw new IllegalStateException(var3);
               }
            }
         }
      );
      s.action("release_healing_flower_touch", any, 0.0F, (mc, a) -> BattleMode.slotKey(HageQa.page(mc, "mimosa_healing_flower_touch")).setDown(false));
      s.action(
         "finish_and_restore_controls",
         any,
         0.0F,
         (mc, a) -> {
            this.check(
               "battle_stance_held_through_fight_and_rest",
               BattleMode.on() && !this.stanceDropped,
               "B=" + BattleMode.on() + " interrupted=" + this.stanceDropped
            );
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            HageQa.onServer(mc, p -> {
               MinecraftServer server = p.level().getServer();
               p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, this.savedNatural, server);
               p.level().getGameRules().set(GameRules.SPAWN_MOBS, this.savedMobs, server);
               CloverStats.setRace(p, "human", "commoner");
               fullFood(p);
               p.setHealth(p.getMaxHealth());
               p.removeAllEffects();
               this.restoreTerrain();
               if (this.boar != null) {
                  this.boar.discard();
               }

               return null;
            });
         }
      );
      s.done(any, 0.3F);
   }

   private static void fullFood(ServerPlayer p) {
      p.getFoodData().setFoodLevel(20);
      p.getFoodData().setSaturation(5.0F);
   }

   private void restoreTerrain() {
      this.terrain.forEach((at, state) -> this.traveler.level().setBlockAndUpdate(at, state));
      this.terrain.clear();
   }

   private Mob stationaryHusk(ServerPlayer p) {
      Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      if (mob == null) {
         throw new IllegalStateException("Husk did not spawn");
      } else {
         mob.setNoAi(true);
         mob.snapTo(p.getX() + 0.9, p.getY(), p.getZ(), 180.0F, 0.0F);
         p.level().addFreshEntity(mob);
         return mob;
      }
   }

   private void check(String id, boolean ok, String detail) {
      HageQa.result(this.audit, id, ok, detail);
   }

   private void window(ClientAudit.Script script, String name, int ticks, Consumer<ServerPlayer> setup, Predicate<HealthRecoveryScenario.Window> proof) {
      script.action(name + "_start", ClientAudit.AnyScreen.class, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         setup.accept(p);
         this.window = new HealthRecoveryScenario.Window(name, ticks, p);
         this.phaseAge = 0;
         this.done = false;
         return null;
      }));
      script.waitFor(name + "_hp_trace", ClientAudit.AnyScreen.class, 0.0F, ticks / 20 + 25, mc -> {
         if (name.equals("stance_toggles_do_not_restart_recovery")) {
            if (this.phaseAge >= 40 && !this.toggleOff && BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
               this.toggleOff = true;
            }

            if (this.toggleOff && !BattleMode.on()) {
               this.sawOff = true;
            }

            if (this.phaseAge >= 70 && this.sawOff && !BattleMode.on() && !this.toggleOn) {
               KeyMapping.click(BattleMode.KEY.getKey());
               this.toggleOn = true;
            }
         } else if (!BattleMode.on()) {
            this.stanceDropped = true;
         }

         return this.done;
      });
      script.action(name + "_check", ClientAudit.AnyScreen.class, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.window.endFood = p.getFoodData().getFoodLevel();
         String trace = this.window.trace();
         this.audit.log("RECOVERY_TRACE " + trace);
         this.check(name, proof.test(this.window), trace);
         return null;
      }));
   }

   private boolean targeted() {
      return this.boar != null
         && this.boar.isAlive()
         && this.boar instanceof CloverFighter cf
         && cf.brain() instanceof McBrain b
         && this.traveler.getUUID().equals(b.kit().targetId());
   }

   private void damage(Post event) {
      if (this.boar != null && event.getEntity() == this.traveler && event.getSource().getEntity() == this.boar && event.getHealthDamage() > 0.0F) {
         this.groundHit = true;
         this.audit
            .log(
               "RECOVERY_HAGE_HIT "
                  + event.getSource().type().msgId()
                  + " HP damage "
                  + event.getHealthDamage()
                  + " world tick "
                  + this.traveler.level().getGameTime()
            );
      }
   }

   private void sample(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      if (this.window != null && !this.done) {
         int tick = (int)(this.traveler.level().getGameTime() - this.window.start);
         this.phaseAge = tick;
         if (this.window.label.equals("pvp_delay_and_npc_anti_bypass") && tick == 20 && !this.pvpNpcTriggered) {
            this.pvpNpcTriggered = true;
            HealthCombatActivity.pursued(this.traveler);
         }

         this.window.lastThreat = HealthCombatActivity.lastThreatTick(this.traveler);
         this.window.sample(tick, this.traveler.getHealth(), this.targeted());
         if (tick >= this.window.duration) {
            this.done = true;
         }
      }
   }

   private record Change(int tick, float hp, float delta) {
   }

   private static final class Window {
      final String label;
      final int duration;
      final long start;
      final float initial;
      final float maximum;
      final List<HealthRecoveryScenario.Change> gains = new ArrayList<>();
      final List<HealthRecoveryScenario.Change> losses = new ArrayList<>();
      float previous;
      int targets;
      int longestTarget;
      int consecutiveTargets;
      int lastTargetTick;
      long lastThreat;
      int endFood;

      Window(String label, int duration, ServerPlayer p) {
         this.label = label;
         this.duration = duration;
         this.start = p.level().getGameTime();
         this.initial = this.previous = p.getHealth();
         this.maximum = p.getMaxHealth();
         this.lastThreat = HealthCombatActivity.lastThreatTick(p);
      }

      void sample(int tick, float hp, boolean targeted) {
         if (hp > this.previous + 1.0E-4F) {
            this.gains.add(new HealthRecoveryScenario.Change(tick, hp, hp - this.previous));
         }

         if (hp < this.previous - 1.0E-4F) {
            this.losses.add(new HealthRecoveryScenario.Change(tick, hp, hp - this.previous));
         }

         if (targeted) {
            this.targets++;
            this.consecutiveTargets++;
            this.lastTargetTick = tick;
            this.longestTarget = Math.max(this.longestTarget, this.consecutiveTargets);
         } else {
            this.consecutiveTargets = 0;
         }

         this.previous = hp;
      }

      List<HealthRecoveryScenario.Change> matching(double fraction) {
         double want = this.maximum * fraction;
         double tol = Math.max(0.005, want * 0.08);
         return this.gains.stream().filter(g -> Math.abs(g.delta() - want) <= tol).toList();
      }

      List<HealthRecoveryScenario.Change> atLeast(double minDelta) {
         return this.gains.stream().filter(g -> g.delta() >= minDelta).toList();
      }

      boolean hasFastSequence(int expectedFirstTick, int minCount, double foodMult) {
         double fastStep = 0.02 * foodMult;
         List<HealthRecoveryScenario.Change> fast = this.atLeast(this.maximum * fastStep * 0.5);
         if (fast.size() < minCount) {
            return false;
         } else if (Math.abs(fast.getFirst().tick() - expectedFirstTick) > 2) {
            return false;
         } else {
            for (int i = 0; i < minCount; i++) {
               HealthRecoveryScenario.Change g = fast.get(i);
               if (Math.abs(g.tick() - (fast.getFirst().tick() + i * 5)) > 1) {
                  return false;
               }

               boolean capped = Math.abs(g.hp() - this.maximum) < 0.005;
               if (!capped && Math.abs(g.delta() - this.maximum * fastStep) > 0.01) {
                  return false;
               }
            }

            return true;
         }
      }

      String trace() {
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("phase", this.label);
         m.put("worldTick", this.start);
         m.put("durationTicks", this.duration);
         m.put("startHp", this.initial);
         m.put("lastThreatTickRelativeToPhase", this.lastThreat - this.start);
         m.put("maxHp", this.maximum);
         m.put("endHp", this.previous);
         m.put("gainCount", this.gains.size());
         m.put("firstGain", this.gains.isEmpty() ? null : this.gains.getFirst());
         m.put("lastGain", this.gains.isEmpty() ? null : this.gains.getLast());
         m.put("damageCount", this.losses.size());
         m.put("lastDamage", this.losses.isEmpty() ? null : this.losses.getLast());
         m.put("aggroTicks", this.targets);
         m.put("longestAggroTicks", this.longestTarget);
         m.put("lastAggroTick", this.lastTargetTick);
         m.put("endFood", this.endFood);
         return HealthRecoveryScenario.JSON.toJson(m);
      }
   }
}
