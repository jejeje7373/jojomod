package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.HudVitalsModel;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestQa;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthRecoveryRules;
import com.blockclover.stats.StatsTable;
import com.google.gson.Gson;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;

public final class HealthRecoverySurvivalScenario implements ClientQaScenario {
   private final boolean original;
   private static final Gson JSON = new Gson();
   private long wounded;
   private float initial;
   private boolean toggled;
   private boolean natural;
   private boolean spawning;

   public HealthRecoverySurvivalScenario(boolean original) {
      this.original = original;
   }

   @Override
   public String description() {
      return "Injured Survival traveler at 12/20 food with the battle stance on and off";
   }

   @Override
   public long timeoutSeconds() {
      return 190L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.waitFor("wake_survival_player", any, 0.0F, 45.0F, mc -> {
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
      s.action("ordinary_wounded_hage_loadout", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         HageQa.pastChurch(p, 5);
         if (!QuestQa.goTo(p, "orphanage")) {
            throw new IllegalStateException("Hage orphanage missing");
         } else {
            ServerLevel level = p.level();
            MinecraftServer server = level.getServer();
            this.natural = (Boolean)level.getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION);
            this.spawning = (Boolean)level.getGameRules().get(GameRules.SPAWN_MOBS);
            level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, server);
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
            p.removeAllEffects();
            p.setAbsorptionAmount(0.0F);
            p.removeData(CloverAttachments.ROAD_TRINKETS);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.resetPoints(p);
            CloverStats.setLevel(p, 4);
            CloverGrimoires.Book book = CloverGrimoires.book("hage_three_leaf");
            CloverPlayerGrimoire.bind(p, book);
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
            return null;
         }
      }));

      for (boolean stance : new boolean[]{false, true}) {
         String name = stance ? "battle_on" : "battle_off";
         s.action(name + "_input_start", any, 0.0F, (mc, a) -> this.toggled = false);
         s.waitFor(name + "_normal_game_input", any, 0.0F, 30.0F, mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.player != null && mc.gui.screen() == null && !CloverHudLayers.hidden()) {
               if (BattleMode.on() == stance) {
                  return true;
               } else {
                  if (!this.toggled && CloverPlayerGrimoire.equipped(mc.player) != null) {
                     KeyMapping.click(BattleMode.KEY.getKey());
                     this.toggled = true;
                  }

                  return false;
               }
            } else {
               return false;
            }
         });
         s.action(
            name + "_injury",
            any,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  Husk enemy = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                  if (enemy == null) {
                     throw new IllegalStateException("Missing husk");
                  } else {
                     enemy.setNoAi(true);
                     enemy.snapTo(p.getX() + 1.0, p.getY(), p.getZ(), 0.0F, 0.0F);
                     p.level().addFreshEntity(enemy);
                     p.getFoodData().setFoodLevel(12);
                     p.getFoodData().setSaturation(0.0F);
                     p.setHealth(p.getMaxHealth() / 2.0F + 1.0F);
                     p.invulnerableTime = 0;
                     boolean hurt = p.hurtServer(p.level(), p.damageSources().mobAttack(enemy), 1.0F);
                     enemy.discard();
                     this.initial = p.getHealth();
                     this.wounded = p.level().getGameTime();
                     HageQa.result(
                        a,
                        name + "_survival_injury",
                        hurt
                           && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                           && p.getFoodData().getFoodLevel() == 12
                           && Math.abs(this.initial - p.getMaxHealth() / 2.0F) < 0.01,
                        "difficulty="
                           + p.level().getDifficulty()
                           + " food="
                           + p.getFoodData().getFoodLevel()
                           + " saturation="
                           + p.getFoodData().getSaturationLevel()
                           + " HP="
                           + this.initial
                     );
                     return null;
                  }
               }
            )
         );

         for (int t : new int[]{10, 55, 80, 105, 180, 310}) {
            s.waitFor(
               name + "_visible_at_" + t,
               any,
               0.0F,
               35.0F,
               mc -> {
                  RoadQuestScenario.closeChapterCards(mc);
                  if (mc.player != null && mc.gui.screen() == null && !CloverHudLayers.hidden() && CloverHudLayers.inputs() != null) {
                     try {
                        float[] reading = HageQa.onServer(
                           mc,
                           p -> new float[]{
                              (float)(p.level().getGameTime() - this.wounded),
                              p.getHealth(),
                              p.getMaxHealth(),
                              p.getFoodData().getFoodLevel(),
                              p.getFoodData().getSaturationLevel()
                           }
                        );
                        int tick = (int)reading[0];
                        if (tick < t) {
                           return false;
                        } else {
                           float local = mc.player.getHealth();
                           double hud = CloverHudLayers.inputs().health();
                           if (!(Math.abs(local - reading[1]) > 0.003) && !(Math.abs(hud - local) > 0.003)) {
                              HudVitalsModel painted = CloverHudLayers.paintedVitals();
                              if (painted != null
                                 && painted.health().now().equals(Long.toString(Math.round(hud)))
                                 && painted.food().now().equals(Integer.toString((int)reading[3]))) {
                                 float predicted = this.original ? this.initial : simulate(this.initial, reading[2], 12, tick);
                                 boolean ok = Math.abs(predicted - hud) < 0.08 && BattleMode.on() == stance && reading[3] >= 11.0F && reading[3] <= 12.0F;
                                 Map sample = Map.of(
                                    "stance",
                                    name,
                                    "tick",
                                    tick,
                                    "serverHp",
                                    reading[1],
                                    "clientHp",
                                    local,
                                    "visibleHudHp",
                                    hud,
                                    "paintedHealth",
                                    painted.health().now() + painted.health().max(),
                                    "food",
                                    reading[3],
                                    "saturation",
                                    reading[4],
                                    "expected",
                                    predicted,
                                    "maxHp",
                                    reading[2]
                                 );
                                 s.log("SURVIVAL_HP " + JSON.toJson(sample));
                                 HageQa.result(s, name + "_reading_" + t, ok, sample.toString());
                                 return true;
                              } else {
                                 return false;
                              }
                           } else {
                              return false;
                           }
                        }
                     } catch (Exception var15) {
                        throw new IllegalStateException(var15);
                     }
                  } else {
                     return false;
                  }
               }
            );
            if (t == 55 || t == 180 || t == 310) {
               s.capture(name + "_" + (t == 55 ? "injured" : (t == 180 ? "mid" : "full")), any, 0.0F);
            }
         }
      }

      s.action("restore", any, 0.0F, (mc, a) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            MinecraftServer server = level.getServer();
            level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, this.natural, server);
            level.getGameRules().set(GameRules.SPAWN_MOBS, this.spawning, server);
            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      s.done(any, 0.3F);
   }

   private static float simulate(float startHp, float maxHp, int food, int elapsedTicks) {
      StatsTable.HealthRecovery rule = CloverStats.table().healthRecovery();
      float hp = startHp;

      for (int tick = 1; tick <= elapsedTicks; tick++) {
         hp += HealthRecoveryRules.pulse(rule, tick, 2305843009213693951L, tick, hp, maxHp, food);
      }

      return hp;
   }
}
