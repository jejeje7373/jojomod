package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterPhase;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverModeService;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverStats;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class PersonalFightReturnCheckScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private static final double X = 1652.0;
   private static final PersonalFightReturnCheckScenario.Case[] CASES = new PersonalFightReturnCheckScenario.Case[]{
      new PersonalFightReturnCheckScenario.Case("hage_trial_knight", 0.25F, 2, "knight_light_mantle", true, 8, "prelude/sep_final_trial", 2, "skull", "", ""),
      new PersonalFightReturnCheckScenario.Case("chain_bandit", 0.5F, -1, "", true, 10, "", 0, "", "", ""),
      new PersonalFightReturnCheckScenario.Case("asta", 1.0F, -1, "asta_demon_slayer_sword", false, 8, "", 0, "", "", "")
   };
   private final Map<String, String> before = new HashMap<>();
   private Mob fighter;

   @Override
   public String description() {
      return "Fighters come back right after their chunk goes HIDDEN and TRACKED again";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.2F, 45.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action("lane", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> QuestQa.goTo(p, "lane")));
      s.command("hold_time", GAME, 0.5F, "gamerule advance_time false");
      s.command("sturdy", GAME, 0.0F, "effect give @s resistance 1000 4 true");
      s.action("stage", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = ground(p, 1652.0);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));

      for (PersonalFightReturnCheckScenario.Case c : CASES) {
         s.action(c.kit + "_stage", GAME, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
            this.fighter = null;
            if (c.quest.isEmpty()) {
               Vec3 at = ground(p, 1652.0);
               p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
               CloverPerson mob = CloverNpcs.spawnPerson(p.level(), "", ground(p, 1659.0), 90.0F, true);
               if (mob != null && FighterKits.attach(mob, c.kit, c.level, p.getUUID())) {
                  if (c.boss) {
                     FightGroups.claimBoss(mob, p);
                  } else {
                     FightGroups.claim(mob, p);
                  }

                  this.fighter = mob;
                  return null;
               } else {
                  throw new IllegalStateException("No " + c.kit);
               }
            } else {
               QuestQa.reset(p);
               CloverStats.setLevel(p, c.level);
               if (!c.month.isEmpty()) {
                  QuestQa.month(p, c.month);
                  QuestQa.complete(p, c.prerequisite);
               }

               QuestQa.start(p, c.quest);

               for (int i = 0; i < c.steps; i++) {
                  QuestQa.step(p, c.quest);
               }

               if (!QuestQa.goTo(p, c.place)) {
                  throw new IllegalStateException(c.place);
               } else {
                  return null;
               }
            }
         }));
         s.waitFor(c.kit + "_rival", GAME, 0.5F, 40.0F, mc -> {
            try {
               return HageQa.onServer(mc, p -> {
                  Mob rival = Spars.rival(p);
                  if (this.fighter == null && rival != null && !rival.isRemoved() && c.kit.equals(Combat.kitOf(rival))) {
                     this.fighter = rival;
                  }

                  if (this.fighter != null && this.fighter.getHealth() > this.fighter.getMaxHealth() * c.health + 1.0F) {
                     this.fighter.setHealth(this.fighter.getMaxHealth() * c.health);
                  }

                  return this.fighter != null;
               });
            } catch (Exception var4) {
               return false;
            }
         });
         s.action(c.kit + "_mode_on", GAME, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
            if (!c.mode.isEmpty()) {
               CloverModeService.setNpcMode(this.fighter, c.mode, true);
            }

            return null;
         }));
         s.waitFor(
            c.kit + "_ready",
            GAME,
            0.5F,
            20.0F,
            mc -> {
               try {
                  return HageQa.onServer(
                     mc,
                     p -> (c.mode.isEmpty() || CloverModeService.held(this.fighter, c.mode) && ClientModes.all().containsKey(this.fighter.getId()))
                        && (!c.boss || FightGroups.inPrivateArena(p))
                  );
               } catch (Exception var4) {
                  return false;
               }
            }
         );
         s.action(c.kit + "_before", GAME, 0.5F, (mc, audit) -> {
            String state = HageQa.onServer(mc, p -> this.snapshot(p, c));
            this.before.put(c.kit, state);
            audit.log(c.kit + " before: " + state);
         });
         s.action(c.kit + "_hidden_and_back", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            PersonalFightArenaReindexScenario.setVisibility(p.level(), this.fighter, Visibility.HIDDEN);
            if (p.level().getEntity(this.fighter.getUUID()) != null) {
               throw new IllegalStateException("Not hidden");
            } else {
               PersonalFightArenaReindexScenario.setVisibility(p.level(), this.fighter, Visibility.TICKING);
               if (p.level().getEntity(this.fighter.getUUID()) != this.fighter) {
                  throw new IllegalStateException("Not the same fighter");
               } else {
                  return null;
               }
            }
         }));
         s.action(c.kit + "_at_once", GAME, 0.15F, (mc, audit) -> audit.log(c.kit + " right after: " + HageQa.onServer(mc, p -> this.snapshot(p, c))));
         s.action(c.kit + "_after", GAME, 3.0F, (mc, audit) -> {
            String state = HageQa.onServer(mc, p -> this.snapshot(p, c));
            audit.log(c.kit + " 3 s after: " + state);
         });
         s.check(
            c.kit + "_came_back_right",
            GAME,
            0.0F,
            mc -> {
               try {
                  String now = HageQa.onServer(mc, p -> this.snapshot(p, c));
                  return kept(now).equals(kept(this.before.get(c.kit)))
                     && now.contains("serverMode=true clientMode=true") == now.contains("clientMode=true")
                     && now.contains("serverMode=true") == now.contains("clientMode=true");
               } catch (Exception var4) {
                  return false;
               }
            }
         );
         s.action(c.kit + "_cleanup", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            this.fighter.discard();
            QuestQa.reset(p);
            return null;
         }));
      }

      s.done(GAME, 0.2F);
   }

   private String snapshot(ServerPlayer p, PersonalFightReturnCheckScenario.Case c) {
      FighterPhase phase = FighterPhase.of(this.fighter);
      boolean serverMode = !c.mode.isEmpty() && CloverModeService.held(this.fighter, c.mode);
      boolean clientMode = ClientModes.all().containsKey(this.fighter.getId());
      return "phase="
         + (phase == null ? "-" : phase.index() + "/" + phase.stance())
         + " serverMode="
         + serverMode
         + " clientMode="
         + clientMode
         + " owned="
         + FightGroups.ownedBy(this.fighter, p)
         + " roster="
         + FightGroups.roster(this.fighter).size()
         + " admitted="
         + (!c.boss || FightGroups.inPrivateArena(p))
         + " targetsPlayer="
         + (this.fighter.getTarget() == p)
         + " | health="
         + Math.round(this.fighter.getHealth())
         + "/"
         + Math.round(this.fighter.getMaxHealth());
   }

   private static String kept(String snapshot) {
      if (snapshot == null) {
         return "";
      } else {
         String phase = snapshot.substring(0, snapshot.indexOf(32));
         String rest = snapshot.substring(snapshot.indexOf(" owned="), snapshot.indexOf(" targetsPlayer="));
         return phase + rest;
      }
   }

   private static Vec3 ground(ServerPlayer p, double x) {
      p.level().getChunk((int)Math.floor(x) >> 4, (int)Math.floor(-200.5) >> 4);
      return new Vec3(x, p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(-200.5)), -200.5);
   }

   private record Case(
      String kit, float health, int phase, String mode, boolean boss, int level, String quest, int steps, String place, String month, String prerequisite
   ) {
   }
}
