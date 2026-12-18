package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverBeast;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

public final class JuneWaitHuntScenario implements ClientQaScenario {
   private final String quest;
   private final String item;
   private final String site;
   private final List<String> opponents;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Map<UUID, String> roster = new LinkedHashMap<>();
   private final int[] conversationAim = new int[]{0};
   private JuneFightPlayer fighter;
   private ClientAudit.Script audit;
   private int lastUse = -100;
   private int startingItems;
   private int beforeHandIn;
   private int finalReply = -1;
   private int replyIndex;
   private int lastTick = -1;
   private long fightXp;
   private long paidXp;
   private long handedAt;
   private UUID hunter;
   private int dropsRolled;
   private final Consumer<LivingDeathEvent> sampleDrops = event -> {
      if (event.getEntity() instanceof Mob mob
         && this.roster.containsKey(mob.getUUID())
         && this.hunter != null
         && this.hunter.equals(Combat.creditOf(event.getSource().getEntity()))) {
         mob.getRandom().setSeed(++this.dropsRolled == 2 ? 910000L : 4096L);
      }
   };

   private JuneWaitHuntScenario(String quest, String item, String site, List<String> opponents) {
      this.quest = quest;
      this.item = item;
      this.site = site;
      this.opponents = opponents;
   }

   public static JuneWaitHuntScenario tusks() {
      return new JuneWaitHuntScenario("prelude/er_tusks", "boar_tusk", "f_sv", List.of("road_boar@3", "escort_boar@4", "road_boar@3"));
   }

   public static JuneWaitHuntScenario pelts() {
      return new JuneWaitHuntScenario("prelude/er_pelts", "wolf_pelt", "rib_edge", List.of("wolf@6", "wolf@7"));
   }

   @Override
   public String description() {
      return "A level-seven Asta player accepts June's offered hunt while waiting for sleep";
   }

   @Override
   public long timeoutSeconds() {
      return 470L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      this.audit = script;
      script.waitFor("load_survival_traveler", ANY, 0.0F, 40.0F, mc -> {
         if (mc.player == null || mc.getSingleplayerServer() == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return true;
         }
      });
      script.action(
         "load_june_save_after_main",
         ANY,
         0.0F,
         (mc, log) -> {
            this.fighter = new JuneFightPlayer(log);
            server(
               mc,
               p -> {
                  p.setGameMode(GameType.SURVIVAL);
                  HageQa.pastTower(p);
                  QuestQa.goTo(p, "orphanage");
                  MinecraftServer srv = p.level().getServer();
                  CommandSourceStack commands = srv.createCommandSourceStack().withSuppressedOutput();
                  srv.getCommands().performPrefixedCommand(commands, "difficulty normal");
                  srv.getCommands().performPrefixedCommand(commands, "execute in blockclover:hage run time set 3000");
                  p.level().getGameRules().set(GameRules.ADVANCE_TIME, false, srv);
                  p.level().getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
                  p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, srv);
                  QuestQa.reset(p);
                  QuestService.state(p).seed = 14;
                  CloverStats.setRace(p, "human", "commoner");
                  CloverStats.setLevel(p, 7);
                  QuestQa.setStoryTime(p, StoryClock.day(p), 3000);
                  QuestQa.month(p, "june");
                  QuestQa.complete(p, "prelude/jun_grow");
                  CloverStats.setLevel(p, 7);
                  CloverStats.resetPoints(p);
                  CloverStats.train(p, Stat.BODY, 2);
                  CloverStats.train(p, Stat.POWER, 2);
                  CloverStats.train(p, Stat.CONTROL, 1);
                  p.removeData(CloverAttachments.ROAD_TRINKETS);
                  p.removeAllEffects();
                  p.setAbsorptionAmount(0.0F);
                  CloverGrimoires.Book book = CloverGrimoires.book("asta");
                  CloverPlayerGrimoire.bind(p, book);
                  p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
                  CloverPages.refresh(p);
                  CloverMana.fill(p);
                  p.setHealth(p.getMaxHealth());
                  p.getFoodData().setFoodLevel(20);
                  p.getFoodData().setSaturation(5.0F);
                  this.startingItems = this.goods(p);
                  this.hunter = p.getUUID();
                  NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingDeathEvent.class, this.sampleDrops);
                  log.log(
                     "HUNT_ENTRY level="
                        + CloverStats.stats(p).level()
                        + " hp="
                        + p.getHealth()
                        + " seed="
                        + QuestService.state(p).seed
                        + " pages="
                        + book.moves().stream().map(CloverGrimoires.Move::id).filter(id -> CloverPages.unlocked(p, id)).toList()
                  );
                  return null;
               }
            );
         }
      );
      script.waitFor(
         "farmer_hunt_available_during_training",
         ANY,
         0.0F,
         35.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            QuestView view = QuestClientModel.view();
            if (view.monthIndex() == QuestLoader.data().month("june")
               && view.guidedTraining()
               && view.mainRest() == null
               && !view.journal().stream().noneMatch(row -> this.quest.equals(row.quest()) && "active".equals(row.status()))) {
               this.audit.log("HUNT_OFFER " + view.periodId() + " " + view.waiting());
               QuestClientModel.track(this.quest);
               return true;
            } else {
               if (mc.player != null && mc.player.tickCount % 100 == 0) {
                  this.audit.log("HUNT_WAIT hour=" + view.periodId() + " main=" + view.tracker() + " offers=" + view.waiting());
               }

               return false;
            }
         }
      );
      script.waitFor("farmer_appears_on_selected_tracker", ANY, 0.0F, 25.0F, mc -> {
         QuestView.TrackerView tracker = QuestClientModel.view().tracker();
         return tracker != null && this.quest.equals(tracker.quest()) && "farmer".equals(QuestClientModel.waypoint().npc());
      });
      script.capture("farmer_hunt_offer", ClientAudit.InGame.class, 0.3F);
      script.waitFor("ask_farmer_for_hunt", ANY, 0.0F, 45.0F, mc -> {
         if (server(mc, p -> this.on(p, "s2"))) {
            return true;
         } else {
            this.talk(mc);
            return false;
         }
      });
      script.action("visit_displayed_hunt_site", ANY, 0.0F, (mc, log) -> server(mc, p -> {
         QuestQa.goTo(p, this.site);
         this.fighter.start(p, this.quest);
         return null;
      }));
      script.waitFor("two_live_owned_targets", ANY, 0.0F, 45.0F, mc -> server(mc, p -> {
         List<Mob> foes = Encounters.foes(p);
         if (foes.size() != 2) {
            return false;
         } else {
            this.fightXp = xp(p);
            this.logRoster(p);
            return true;
         }
      }));
      script.waitFor(
         "earn_all_kills_and_collect_owned_drops",
         ANY,
         0.0F,
         265.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.player != null && mc.player.tickCount != this.lastTick) {
               this.lastTick = mc.player.tickCount;
               if (mc.player.isDeadOrDying()) {
                  throw new IllegalStateException("Survival hunter fell in the field");
               } else {
                  JuneFightPlayer.Frame frame = server(mc, p -> {
                     this.logRoster(p);
                     return this.fighter.observe(p, Encounters.foes(p));
                  });
                  if (this.lastTick % 120 == 0) {
                     this.audit
                        .log(
                           "HUNT_FIGHT position="
                              + mc.player.position()
                              + " hp="
                              + mc.player.getHealth()
                              + " frame="
                              + frame
                              + " goods="
                              + server(mc, this::goods)
                              + " targets="
                              + server(mc, p -> Encounters.foes(p).stream().map(m -> m.getId() + "@" + m.position()).toList())
                        );
                  }

                  boolean collecting = server(
                     mc,
                     p -> {
                        List<ItemEntity> drops = p.level()
                           .getEntitiesOfClass(
                              ItemEntity.class,
                              p.getBoundingBox().inflate(64.0),
                              e -> p.getUUID().equals(e.getTarget()) && e.getItem().is(Errands.item(this.item))
                           );
                        ItemEntity nearest = drops.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
                        if (nearest == null) {
                           return false;
                        } else {
                           if (p.distanceToSqr(nearest) > 0.5) {
                              p.teleportTo(p.level(), nearest.getX(), nearest.getY(), nearest.getZ(), Set.of(), p.getYRot(), 0.0F, true);
                           }

                           return true;
                        }
                     }
                  );
                  if (collecting) {
                     PreludeBot.release(mc);
                     return false;
                  } else if (!frame.ids().isEmpty()) {
                     this.fighter.controls(mc, frame, false);
                     return false;
                  } else {
                     PreludeBot.release(mc);
                     return server(mc, p -> this.on(p, "s3") && this.goods(p) >= this.startingItems + this.opponents.size());
                  }
               }
            } else {
               return false;
            }
         }
      );
      script.action(
         "measure_combat_credit_before_turn_in",
         ANY,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               this.fighter.finish(p);
               this.beforeHandIn = this.goods(p);
               int items = this.beforeHandIn - this.startingItems;
               HageQa.result(
                  log,
                  "owned_hunt_drops_no_kill_xp",
                  this.roster.values().containsAll(this.opponents)
                     && this.opponents.containsAll(this.roster.values())
                     && items >= this.opponents.size()
                     && this.dropsRolled > items
                     && xp(p) == this.fightXp,
                  "roster=" + this.roster + " loot rolls=" + this.dropsRolled + " earned items=" + items + " XP=" + this.fightXp + " to " + xp(p)
               );
               return null;
            }
         )
      );
      script.waitFor("hand_earned_goods_to_farmer", ANY, 0.0F, 45.0F, mc -> {
         if (server(mc, p -> QuestRules.isDone(QuestService.state(p), this.quest))) {
            return true;
         } else {
            this.talk(mc);
            return false;
         }
      });
      script.action(
         "observe_paid_receipt_and_retry_same_reply",
         ANY,
         0.0F,
         (mc, log) -> {
            server(
               mc,
               p -> {
                  this.paidXp = xp(p);
                  QuestState state = QuestService.state(p);
                  HageQa.result(
                     log,
                     "hunt_goods_paid_once",
                     this.paidXp > this.fightXp
                        && this.goods(p) == this.beforeHandIn - this.opponents.size()
                        && state.quests.get(this.quest).completions == 1
                        && state.errandPaid == 1,
                     "hand-in XP +" + (this.paidXp - this.fightXp) + " total " + this.paidXp + " items after " + this.goods(p) + " paid=" + state.errandPaid
                  );
                  this.handedAt = p.level().getGameTime();
                  return null;
               }
            );
            if (this.finalReply < 0) {
               throw new IllegalStateException("No farmer reply captured");
            } else {
               ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.finalReply, this.replyIndex), new CustomPacketPayload[0]);
            }
         }
      );
      script.waitFor(
         "duplicate_hand_in_gives_no_second_reward",
         ANY,
         0.0F,
         8.0F,
         mc -> server(
            mc,
            p -> {
               if (p.level().getGameTime() < this.handedAt + 20L) {
                  return false;
               } else {
                  QuestState s = QuestService.state(p);
                  return xp(p) == this.paidXp
                     && this.goods(p) == this.beforeHandIn - this.opponents.size()
                     && s.quests.get(this.quest).completions == 1
                     && s.errandPaid == 1;
               }
            }
         )
      );
      script.capture("daily_hunt_handed_in", ClientAudit.InGame.class, 0.4F);
      script.action("release_loot_sample", ANY, 0.0F, (mc, log) -> server(mc, p -> {
         NeoForge.EVENT_BUS.unregister(this.sampleDrops);
         return null;
      }));
      script.done(ANY, 0.2F);
   }

   private void talk(Minecraft mc) {
      RoadQuestScenario.closeChapterCards(mc);
      if (mc.player != null && mc.level != null && mc.player.tickCount - this.lastUse >= 8) {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && !box.replies().isEmpty()) {
            this.finalReply = box.token();
            this.replyIndex = box.replies().getFirst().index();
            QuestClientModel.reply(this.replyIndex);
            this.lastUse = mc.player.tickCount;
         } else if (JuneEncountersScenario.talkAtGuide(mc, "farmer", this.conversationAim)) {
            this.lastUse = mc.player.tickCount;
         }
      }
   }

   private void logRoster(ServerPlayer p) {
      for (Mob foe : Encounters.foes(p)) {
         FighterClaim claim = Combat.claimOf(foe);
         if (foe.isAlive()) {
            if (!(foe instanceof CloverBeast beast) || !p.getUUID().equals(beast.storyOwner()) || !p.getUUID().equals(claim.owner())) {
               throw new IllegalStateException("Hunt foe lacks the player's private spawn or AI claim: " + claim.kit());
            }

            this.roster.putIfAbsent(foe.getUUID(), claim.kit() + "@" + claim.level());
         }
      }
   }

   private boolean on(ServerPlayer p, String step) {
      QuestData.Step current = QuestService.currentStep(p, this.quest);
      return current != null && current.id.equals(step);
   }

   private int goods(ServerPlayer p) {
      return p.getInventory().countItem(Errands.item(this.item));
   }

   private static long xp(ServerPlayer p) {
      PlayerStats stats = CloverStats.stats(p);
      return LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp();
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
