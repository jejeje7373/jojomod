package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class HageFieldSurveyScenario implements ClientQaScenario {
   private static final Class<?> SCREEN = ClientAudit.AnyScreen.class;
   private static final String CAMP = "bandit_camp";
   private QuestSave originalSave;
   private PlayerStats originalStats;
   private ServerLevel originalLevel;
   private Vec3 originalPosition;
   private GameType originalMode;
   private float health;
   private float yaw;
   private float pitch;
   private long arrivalTick;
   private boolean recordedWait;

   @Override
   public String description() {
      return "Survey Hage field approaches and revisit an independently discovered camp";
   }

   @Override
   public long timeoutSeconds() {
      return 220L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("load_traveler", SCREEN, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      script.action(
         "prepare_preoffer_survival_traveler",
         SCREEN,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.originalSave = (QuestSave)player.getData(CloverQuests.QUEST_SAVE);
               this.originalStats = CloverStats.stats(player);
               this.originalLevel = player.level();
               this.originalPosition = player.position();
               this.originalMode = player.gameMode();
               this.health = player.getHealth();
               this.yaw = player.getYRot();
               this.pitch = player.getXRot();
               player.setGameMode(GameType.SURVIVAL);
               QuestQa.reset(player);
               QuestQa.month(player, "may");
               QuestState state = QuestService.state(player);
               HageQa.result(
                  log,
                  "camp_initially_unknown",
                  !state.visited.containsKey("bandit_camp") && !state.quests.containsKey("prelude/jul_pouch"),
                  "before July and before any camp offer"
               );
               return null;
            }
         )
      );

      for (String site : new String[]{"well", "square", "yard", "tower_road", "bandit_camp", "f_sv", "rib_edge", "skull"}) {
         this.visit(script, site, site);
      }

      script.action(
         "reopen_existing_traveler_save",
         SCREEN,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               QuestQa.load(player, null);
               QuestState state = QuestService.state(player);
               HageQa.result(
                  log,
                  "camp_remembered_away_from_site",
                  Boolean.TRUE.equals(state.visited.get("bandit_camp")) && !state.quests.containsKey("prelude/jul_pouch"),
                  "remembered at " + state.place + ", before offer"
               );
               return null;
            }
         )
      );
      this.visit(script, "bandit_camp", "return_to_known_camp");
      script.action("look_across_camp_on_return", SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         Vec3 fire = SiteGround.anchor("bandit_camp", "fire");
         if (fire != null) {
            player.lookAt(Anchor.EYES, fire.add(0.0, 1.0, 0.0));
         }

         return null;
      }));
      script.capture("explorers_camp_return", SCREEN, 0.6F);
      script.action("restore_traveler", SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         player.teleportTo(this.originalLevel, this.originalPosition.x, this.originalPosition.y, this.originalPosition.z, Set.of(), this.yaw, this.pitch, true);
         player.setData(CloverQuests.QUEST_SAVE, this.originalSave);
         QuestQa.load(player, null);
         CloverStats.set(player, this.originalStats);
         player.setGameMode(this.originalMode);
         player.setHealth(this.health);
         return null;
      }));
      script.done(SCREEN, 0.1F);
   }

   private void visit(ClientAudit.Script script, String site, String label) {
      script.action("travel_" + label, SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         if (!QuestQa.goTo(player, site)) {
            throw new IllegalStateException("Unreachable published site " + site);
         } else {
            Vec3 waypoint = player.position();
            Vec3 approach = SiteGround.near(player.level(), waypoint, 6);
            if (approach == null) {
               throw new IllegalStateException("No supported approach near " + site + " at " + waypoint);
            } else {
               if (approach.distanceToSqr(waypoint) > 0.01) {
                  if (!player.teleportTo(player.level(), approach.x, approach.y, approach.z, Set.of(), player.getYRot(), player.getXRot(), true)) {
                     throw new IllegalStateException("Could not stand on the selected approach for " + site);
                  }

                  log.log("Using the walkable approach " + approach + " by the " + site + " waypoint " + waypoint);
               }

               this.arrivalTick = player.level().getGameTime();
               this.recordedWait = false;
               return null;
            }
         }
      }));
      script.waitFor("survey_" + label, SCREEN, 0.1F, 14.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return this.surveyed(mc, script, site);
      });
   }

   private boolean surveyed(Minecraft mc, ClientAudit.Script script, String site) {
      try {
         return HageQa.onServer(
            mc,
            player -> {
               QuestState state = QuestService.state(player);
               if (!this.recordedWait && player.level().getGameTime() - this.arrivalTick >= 30L) {
                  script.log(
                     "Survey waiting at "
                        + site
                        + ": feet="
                        + player.position()
                        + ", actual place="
                        + state.place
                        + ", visited="
                        + state.visited.get(site)
                        + ", grounded="
                        + player.onGround()
                        + ", support="
                        + player.level().getBlockState(player.blockPosition().below()).getBlock()
                  );
                  this.recordedWait = true;
               }

               if (site.equals(state.place) && Boolean.TRUE.equals(state.visited.get(site)) && player.onGround()) {
                  Vec3 footing = SiteGround.near(player.level(), player.position(), 6);
                  if (footing == null) {
                     return false;
                  } else {
                     HageQa.result(
                        script,
                        "visit_" + site,
                        player.isAlive() && player.level().noCollision(player, player.getBoundingBox()),
                        "actual feet "
                           + player.position()
                           + ", nearest supported actor position "
                           + footing
                           + ", support "
                           + player.level().getBlockState(player.blockPosition().below()).getBlock()
                     );
                     return true;
                  }
               } else {
                  return false;
               }
            }
         );
      } catch (Exception var5) {
         throw new IllegalStateException("Survey at " + site, var5);
      }
   }
}
