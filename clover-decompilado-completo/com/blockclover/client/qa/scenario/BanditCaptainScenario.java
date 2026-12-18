package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;

public final class BanditCaptainScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/jul_wolves";
   private List<UUID> escortIds = List.of();

   @Override
   public String description() {
      return "July bandit captain, two rolled escorts and Yuno in the live quest encounter";
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> world = ClientAudit.AnyScreen.class;
      s.waitFor("world", world, 0.0F, 60.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.action("reach_captain_step", world, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         HageQa.pastTower(p);
         QuestQa.month(p, "july");
         QuestQa.start(p, "prelude/jul_wolves");

         for (int i = 0; i < 4; i++) {
            QuestQa.step(p, "prelude/jul_wolves");
         }

         QuestData.Step step = QuestService.currentStep(p, "prelude/jul_wolves");
         if (step != null && step.id.equals("s5") && QuestQa.goTo(p, step.place)) {
            return null;
         } else {
            throw new IllegalStateException("July captain quest step or arena unavailable");
         }
      }));
      s.waitFor(
         "captain_escorts_and_companion",
         world,
         0.0F,
         60.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return check(
               mc,
               p -> Encounters.foes(p)
                     .stream()
                     .anyMatch(
                        m -> Combat.claimOf(m).kit().equals("bandit_leader")
                           && Combat.claimOf(m).level() == 8
                           && Encounters.companions(p.getUUID(), m)
                              .stream()
                              .anyMatch(ally -> Combat.claimOf(ally).kit().equals("yuno_ally") && Combat.claimOf(ally).level() == 8)
                     )
                  && Encounters.helpers(p).size() == 2
            );
         }
      );
      s.action(
         "inspect_live_kits",
         world,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Mob captain = Encounters.foes(p).stream().filter(m -> Combat.claimOf(m).kit().equals("bandit_leader")).findFirst().orElseThrow();
               List<Mob> escorts = Encounters.helpers(p);
               this.escortIds = escorts.stream().<UUID>map(Entity::getUUID).toList();
               HageQa.result(
                  a,
                  "authored_captain_and_escort_roles",
                  Combat.claimOf(captain).role().equals("captain") && escorts.stream().allMatch(m -> Combat.claimOf(m).role().equals("captain_escort")),
                  Combat.claimOf(captain).role() + " / " + escorts.stream().map(m -> Combat.claimOf(m).role()).toList()
               );
               HageQa.result(a, "captain_roll", BanditMagic.roll(captain).spells().size() == 3, BanditMagic.roll(captain).toString());
               HageQa.result(
                  a,
                  "two_rolled_level_seven_escorts",
                  escorts.size() == 2
                     && escorts.stream()
                        .allMatch(
                           m -> m.isAlive() && Combat.claimOf(m).kit().equals("bandit") && Combat.claimOf(m).level() == 7 && BanditMagic.roll(m).present()
                        ),
                  escorts.stream().map(m -> Combat.claimOf(m).role() + " " + BanditMagic.roll(m)).toList().toString()
               );
               Combat.strike(p, captain, new Strike(10000.0F, 0, 0.0, Strike.Kind.HAND, 0.0, p.position()));
               return null;
            }
         )
      );
      s.waitFor(
         "captain_defeat_advances_and_dismisses_escorts",
         world,
         0.0F,
         30.0F,
         mc -> check(
            mc,
            p -> {
               QuestData.Step step = QuestService.currentStep(p, "prelude/jul_wolves");
               return step != null
                  && step.id.equals("s6")
                  && Encounters.helpers(p).isEmpty()
                  && this.escortIds.stream().noneMatch(id -> p.level().getEntity(id) != null);
            }
         )
      );
      s.done(world, 0.0F);
   }

   private static boolean check(Minecraft mc, Predicate<ServerPlayer> condition) {
      try {
         return HageQa.onServer(mc, condition::test);
      } catch (Exception var3) {
         throw new IllegalStateException("Could not read the July encounter", var3);
      }
   }
}
