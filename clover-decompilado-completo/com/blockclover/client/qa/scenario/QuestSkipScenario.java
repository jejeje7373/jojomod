package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.FarmBasket;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestSkipRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Errands;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class QuestSkipScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String LAST = "prelude/m3";
   private String oldSave;
   private PlayerStats oldStats;
   private FarmBasket oldBasket;
   private final List<ItemStack> oldItems = new ArrayList<>();
   private ResourceKey<Level> oldLevel;
   private GameType oldMode;
   private Vec3 oldPosition;

   @Override
   public String description() {
      return "/clover quest skip through the opening farming chain, one step at a time, as an op; non-ops refused";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("save_player_and_start_fresh_story", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.oldSave = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.oldStats = CloverStats.stats(p);
         this.oldBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);

         for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            this.oldItems.add(p.getInventory().getItem(i).copy());
         }

         this.oldPosition = p.position();
         this.oldLevel = p.level().dimension();
         this.oldMode = p.gameMode.getGameModeForPlayer();
         p.getInventory().clearContent();
         p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
         p.setGameMode(GameType.CREATIVE);
         QuestQa.reset(p);
         QuestQa.complete(p, "prelude/m6");
         QuestQa.goTo(p, "overlook");
         return null;
      }));
      s.action("non_ops_are_refused", ANY, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         for (LevelBasedPermissionSet level : List.of(LevelBasedPermissionSet.ALL, LevelBasedPermissionSet.MODERATOR)) {
            CommandSourceStack low = source(p, level);
            String before = where(p);
            boolean usable = p.level().getServer().getCommands().getDispatcher().getRoot().getChild("clover").canUse(low);
            p.level().getServer().getCommands().performPrefixedCommand(low, "clover quest skip");
            HageQa.result(log, "refused_" + level.level(), !usable && before.equals(where(p)), "usable " + usable + ", " + before + " -> " + where(p));
         }

         return null;
      }));
      s.action(
         "skip_the_farming_chain_one_step_at_a_time",
         ANY,
         0.5F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData data = QuestLoader.data();
               QuestState state = QuestService.state(p);
               int skips = 0;

               while (!QuestRules.isDone(state, "prelude/m3") && skips < 24) {
                  QuestData.Quest q = QuestSkipRules.target(state.tracked, QuestRules.activeQuests(data, state));
                  if (q == null) {
                     HageQa.result(log, "has_target", false, "no open quest after " + skips + " skips");
                     break;
                  }

                  int index = state.quests.get(q.id).step;
                  String type = q.steps.get(index).type;
                  p.level().getServer().getCommands().performPrefixedCommand(source(p, LevelBasedPermissionSet.GAMEMASTER), "clover quest skip");
                  skips++;
                  boolean last = index == q.steps.size() - 1;
                  int now = state.quests.get(q.id).step;
                  boolean one = last ? QuestRules.isDone(state, q.id) : QuestRules.isActive(state, q.id) && now == index + 1;
                  HageQa.result(
                     log,
                     "skip_" + skips + "_one_step",
                     one,
                     q.id + " " + q.steps.get(index).id + " (" + type + ") -> " + (QuestRules.isDone(state, q.id) ? "done" : "step " + now)
                  );
                  String lack = lacking(p, data, state);
                  HageQa.result(log, "skip_" + skips + "_no_missing_goods", lack.isEmpty(), lack.isEmpty() ? "held " + Errands.held(p, data, state) : lack);
               }

               HageQa.result(log, "farming_chain_done", QuestRules.isDone(state, "prelude/m2") && QuestRules.isDone(state, "prelude/m3"), skips + " skips");
               return null;
            }
         )
      );
      s.action("restore_player", ANY, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         MinecraftServer srv = p.level().getServer();
         p.teleportTo(srv.getLevel(this.oldLevel), this.oldPosition.x, this.oldPosition.y, this.oldPosition.z, Set.of(), p.getYRot(), p.getXRot(), true);
         QuestQa.load(p, this.oldSave);
         CloverStats.set(p, this.oldStats);
         p.getInventory().clearContent();

         for (int i = 0; i < this.oldItems.size(); i++) {
            p.getInventory().setItem(i, this.oldItems.get(i));
         }

         p.setData(CloverAttachments.FARM_BASKET, this.oldBasket);
         p.setGameMode(this.oldMode);
         return null;
      }));
      s.done(ANY, 0.3F);
   }

   private static CommandSourceStack source(ServerPlayer p, LevelBasedPermissionSet level) {
      return p.level().getServer().createCommandSourceStack().withEntity(p).withPermission(level).withSuppressedOutput();
   }

   private static String where(ServerPlayer p) {
      StringBuilder out = new StringBuilder();
      QuestService.state(p).quests.forEach((id, qs) -> out.append(id).append(':').append(qs.status).append('/').append(qs.step).append(' '));
      return out.toString();
   }

   private static String lacking(ServerPlayer p, QuestData data, QuestState state) {
      Map<String, Integer> held = Errands.held(p, data, state);
      StringBuilder out = new StringBuilder();

      for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
         QuestData.Step st = QuestRules.currentStep(data, state, q.id);
         if (st != null) {
            if (st.type.equals("cook")) {
               data.dish(st.dish).needs.forEach((c, n) -> {
                  if (held.getOrDefault(c, 0) < n) {
                     out.append(q.id).append(' ').append(st.id).append(" cook needs ").append(n).append(' ').append(c).append("; ");
                  }
               });
            }

            st.taken().forEach((id, n) -> {
               if (held.getOrDefault(id, 0) < n) {
                  out.append(q.id).append(' ').append(st.id).append(" takes ").append(n).append(' ').append(id).append("; ");
               }
            });
         }
      }

      return out.toString();
   }
}
