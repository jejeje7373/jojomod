package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.RoadTrinketScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.RoadDays;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.RoadEncounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.google.gson.JsonArray;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

public final class RoadQuestScenario implements ClientQaScenario {
   private static final List<String> QUESTS = List.of(
      "forest_kin", "washout_cart", "copperwood_watermill", "west_portal", "muster_temple", "overlook_escort", "stone_tunnel", "kikka_gate"
   );
   private static final List<String> STEPS = List.of(
      "entry ambush deeper meeting escort boar search reunion return exit",
      "approach elder detour clearing return handover",
      "bridge village request hill gather return handover passage hunt hunter resumeHunt foodReturn foodHandover departure",
      "approach rubble detour threshold guards crossing",
      "approach book descent entrance hall keeper blessing ascent",
      "approach offer wolfTrail wolves boarTrail boars catTrail bobcats tunnel thanks farewell",
      "entrance mages exit",
      "approach"
   );
   private static final List<Integer> XP = List.of(364, 366, 332, 437, 546, 546, 718, 0);
   private long last = -1L;
   private long before;
   private String lastStep = "";
   private String gate = "";
   private int lastReplyTick = -20;
   private ClientAudit.Script script;

   @Override
   public String description() {
      return "Eight Road to Kikka missions through their native objectives, UI and rewards";
   }

   @Override
   public long timeoutSeconds() {
      return 2600L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.action("stage_the_completed_hage_save", any, 0.0F, (mc, sc) -> {
         closeChapterCards(mc);
         HageQa.teleport(mc, 766.0, 85.0, 86.0, -90.0F, 0.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 9);
            p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
            QuestQa.month(p, "september");
            QuestQa.complete(p, "prelude/sep_inspect");
            QuestQa.complete(p, "prelude/sep_final_trial");
            QuestQa.complete(p, "prelude/sep_sendoff");
            CloverStats.set(p, CloverStats.stats(p).withProgress(9, 64L));
            this.before = LevelRules.xpTotal(CloverStats.table(), 9) + 64L;
            QuestQa.load(p, null);
            return true;
         });
      });
      s.waitFor(
         "road_quest_journal_and_guide_synced",
         any,
         0.0F,
         45.0F,
         mc -> QuestClientModel.view().tracker() != null
            && "journey/forest_kin".equals(QuestClientModel.view().tracker().quest())
            && QuestClientModel.waypoint().shown()
      );
      s.action("open_road_journal", any, 0.0F, (mc, sc) -> mc.gui.setScreen(new QuestJournalScreen()));
      s.capture("road_journal", QuestJournalScreen.class, 0.4F);
      s.action("close_road_journal", QuestJournalScreen.class, 0.6F, (mc, sc) -> mc.gui.setScreen(null));

      for (int i = 0; i < QUESTS.size(); i++) {
         String q = "journey/" + QUESTS.get(i);

         for (String id : STEPS.get(i).split(" ")) {
            if (i == 4 && id.equals("blessing")) {
               s.action("face_the_temple_painting", any, 0.0F, (mc, sc) -> HageQa.onServer(mc, p -> {
                  QuestQa.goTo(p, "road_temple_painting_approach");
                  JsonArray anchor = QuestLoader.sites().get("road_temple_painting_approach").anchors().getAsJsonObject().getAsJsonArray("mural");
                  p.lookAt(Anchor.EYES, new Vec3(anchor.get(0).getAsDouble(), anchor.get(1).getAsDouble() + 1.0, anchor.get(2).getAsDouble()));
                  return true;
               }));
               s.waitFor(
                  "painted_blessing_and_gilding",
                  any,
                  0.0F,
                  10.0F,
                  mc -> mc.level != null
                     && mc.level.getEntitiesOfClass(DrillProp.class, mc.player.getBoundingBox().inflate(16.0), e -> e.kind() == DrillProp.Kind.GILDING).size()
                        == 1
               );
               s.action("frame_the_painted_chamber", any, 0.0F, (mc, sc) -> HageQa.onServer(mc, p -> {
                  QuestLoader.Site painting = QuestLoader.sites().get("road_temple_painting_approach");
                  Vec3 stand = SiteGround.near(p.level(), new Vec3(painting.x(), painting.y(), painting.z() - 7.0), 3);
                  if (stand != null) {
                     p.teleportTo(p.level(), stand.x, stand.y, stand.z, Set.of(), 0.0F, -12.0F, true);
                  }

                  return true;
               }));
               s.capture("temple_blessing", any, 0.6F);
            }

            s.waitFor(QUESTS.get(i) + "_" + id, any, 0.0F, 240.0F, mc -> this.drive(mc, q, id));
            if (i == 0 && id.equals("search")) {
               RoadPupScenario.photograph(s);
            }
         }

         int index = i;
         s.action(
            "verify_" + QUESTS.get(i),
            any,
            0.0F,
            (mc, sc) -> HageQa.onServer(
               mc,
               p -> {
                  QuestState state = QuestService.state(p);
                  PlayerStats stats = CloverStats.stats(p);
                  long total = LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp();
                  HageQa.result(
                     sc,
                     q,
                     QuestRules.isDone(state, q) && total - this.before == XP.get(index).intValue(),
                     "level " + stats.level() + " xp " + stats.xp() + " total " + total + " earned since last mission " + (total - this.before)
                  );
                  this.before = total;
                  if (index == 1 || index == 3 || index == 4) {
                     String source = index == 1 ? "washout" : (index == 3 ? "west_portal" : "temple");
                     String item = RoadTrinkets.of(p).receipts().get(source);
                     HageQa.result(
                        sc,
                        source + "_receipt",
                        item != null && RoadTrinkets.PIECES.containsKey(item) && RoadTrinkets.grant(p, source).isEmpty(),
                        String.valueOf(item)
                     );
                  }

                  return null;
               }
            )
         );
         if (i == 1 || i == 3 || i == 4) {
            String source = i == 1 ? "washout" : (i == 3 ? "west_portal" : "temple");
            s.waitFor(source + "_reward_popup", any, 0.0F, 20.0F, mc -> {
               closeChapterCards(mc);
               return mc.gui.screen() instanceof RoadTrinketScreen receipt && receipt.pieceId().equals(RoadTrinkets.of(mc.player).receipts().get(source));
            });
            s.capture(source + "_reward", RoadTrinketScreen.class, 0.3F);
            if (i == 1) {
               s.action("view_received_equipment", RoadTrinketScreen.class, 0.5F, (mc, sc) -> ((RoadTrinketScreen)mc.gui.screen()).viewEquipment());
               s.capture("road_equipment", CloverStatSheetScreen.class, 0.4F);
               s.action("close_equipment", CloverStatSheetScreen.class, 0.6F, (mc, sc) -> mc.gui.setScreen(null));
            } else {
               s.action(source + "_dismiss", RoadTrinketScreen.class, 0.5F, (mc, sc) -> mc.gui.screen().onClose());
            }
         }
      }

      s.check(
         "all_road_journal_entries",
         any,
         0.0F,
         mc -> QuestClientModel.view().journal().stream().filter(e -> e.quest().startsWith("journey/") && e.status().equals("done")).count() == 8L
      );
      s.action("face_the_western_gate", any, 0.0F, (mc, sc) -> HageQa.onServer(mc, p -> {
         List<List<Double>> path = QuestLoader.data().quest("journey/kikka_gate").steps.getFirst().guidePath;
         List<Double> from = path.get(path.size() - 4);
         List<Double> gate = path.getLast();
         Vec3 stand = SiteGround.near(p.level(), new Vec3(from.get(0), from.get(1), from.get(2)), 3);
         if (stand != null) {
            float yaw = (float)Math.toDegrees(Math.atan2(stand.x - gate.get(0), gate.get(2) - stand.z));
            p.teleportTo(p.level(), stand.x, stand.y, stand.z, Set.of(), yaw, -9.0F, true);
         }

         return true;
      }));
      s.capture("kikka_gate_arrival", game, 2.5F);
      s.done(any, 1.0F);
   }

   private boolean drive(Minecraft mc, String quest, String step) {
      try {
         closeChapterCards(mc);
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && !box.replies().isEmpty() && mc.player != null && mc.player.tickCount - this.lastReplyTick >= 10) {
            QuestClientModel.reply(box.replies().getFirst().index());
            this.lastReplyTick = mc.player.tickCount;
         }

         String result = HageQa.onServer(mc, p -> this.act(p, quest, step));
         if (result.equals("day")) {
            HageQa.later(mc, 24000);
         }

         return result.equals("done");
      } catch (Exception var6) {
         throw new IllegalStateException(quest + " " + step, var6);
      }
   }

   static void closeChapterCards(Minecraft mc) {
      if (mc.gui.screen() instanceof QuestMonthScreen month) {
         month.onClose();
      } else if (mc.gui.screen() instanceof GrimoireRevealScreen reveal) {
         reveal.onClose();
      }
   }

   private String act(ServerPlayer p, String q, String id) {
      QuestState state = QuestService.state(p);
      if (QuestRules.isDone(state, q)) {
         return "done";
      } else {
         QuestData data = QuestLoader.data();
         QuestData.Quest def = data.quest(q);
         QuestState.Progress progress = state.quests.get(q);
         if (progress == null) {
            return "";
         } else {
            QuestData.Step step = QuestService.currentStep(p, q);
            if (step == null) {
               return "";
            } else {
               int wanted = def.steps.stream().map(st -> st.id).toList().indexOf(id);
               if (progress.step > wanted) {
                  return "done";
               } else if (!step.id.equals(id)) {
                  return "";
               } else if (RoadDays.waiting(state, def, step) && !this.gate.equals(q)) {
                  this.gate = q;
                  return "day";
               } else {
                  long now = p.level().getGameTime();
                  if (now == this.last) {
                     return "";
                  } else {
                     this.last = now;
                     String label = q + "/" + id;
                     if (!label.equals(this.lastStep)) {
                        this.script.log("enter " + label + " level " + CloverStats.stats(p).level() + " at " + step.place);
                        if (step.type.equals("road_escort") && !step.route.isEmpty()) {
                           List<Double> start = step.route.getFirst();
                           tp(p, new Vec3(start.get(0), start.get(1), start.get(2)));
                        } else {
                           QuestQa.goTo(p, step.place);
                        }

                        this.lastStep = label;
                     }

                     if (now % 5L != 0L) {
                        return "";
                     } else {
                        p.setHealth(p.getMaxHealth());
                        AABB area = p.getBoundingBox().inflate(64.0);
                        if (now % 200L == 0L) {
                           BlockClover.LOGGER
                              .info(
                                 "Road QA at {} {} {} progress={} session={} nearby speakers={}",
                                 new Object[]{
                                    label,
                                    p.position(),
                                    step.type,
                                    progress.step,
                                    state.session != null,
                                    p.level().getEntitiesOfClass(CloverPerson.class, area).stream().map(CloverPerson::npcId).toList()
                                 }
                              );
                        }

                        String var14 = step.type;
                        switch (var14) {
                           case "talk":
                              if (state.session == null) {
                                 Iterator var25 = p.level()
                                    .getEntitiesOfClass(CloverPerson.class, area, n -> n.isSilent() && n.npcId().equals(step.npc))
                                    .iterator();
                                 if (var25.hasNext()) {
                                    CloverPerson person = (CloverPerson)var25.next();
                                    use(p, person);
                                 }
                              }
                              break;
                           case "road_escort":
                              Mob body = RoadEncounters.companion(p);
                              if (body != null && !step.route.isEmpty()) {
                                 List<Double> point = step.route.get(Math.min(progress.routeIndex, step.route.size() - 1));
                                 Vec3 next = new Vec3(point.get(0), point.get(1), point.get(2));
                                 Vec3 advance = next.subtract(body.position());
                                 Vec3 stand = SiteGround.near(p.level(), body.position().add(advance.normalize().scale(Math.min(3.0, advance.length()))), 3);
                                 if (stand != null) {
                                    tp(p, stand);
                                 }
                              }
                              break;
                           case "road_fight":
                              for (Mob mob : RoadEncounters.foes(p)) {
                                 if (mob.isAlive()) {
                                    hit(p, mob);
                                    break;
                                 }
                              }

                              if (step.roadCargo) {
                                 List<DrillProp> drops = p.level()
                                    .getEntitiesOfClass(DrillProp.class, area, d -> d.kind() == DrillProp.Kind.WHEEL || d.kind() == DrillProp.Kind.GOODS);
                                 if (!drops.isEmpty()) {
                                    use(p, drops.getFirst());
                                 }
                              }
                              break;
                           case "road_action":
                              List<DrillProp> props = p.level()
                                 .getEntitiesOfClass(DrillProp.class, area, prop -> prop.kind() == DrillProp.Kind.MEAT || prop.kind() == DrillProp.Kind.ORE);
                              if (!props.isEmpty()) {
                                 use(p, props.getFirst());
                              }

                              if (!id.equals("search") && !id.equals("reunion")) {
                                 if ((id.equals("hunt") || id.equals("resumeHunt")) && props.isEmpty()) {
                                    Iterator var27 = p.level()
                                       .getEntitiesOfClass(CloverBeast.class, area, b -> b.isAlive() && b.npcId().equals("road_deer"))
                                       .iterator();
                                    if (var27.hasNext()) {
                                       CloverBeast deer = (CloverBeast)var27.next();
                                       hit(p, deer);
                                    }
                                 } else if (id.equals("rubble")) {
                                    BlockPos pos = p.blockPosition().below();
                                    NeoForge.EVENT_BUS
                                       .post(
                                          new RightClickBlock(
                                             p, InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)
                                          )
                                       );
                                 }
                              } else {
                                 String npc = id.equals("search") ? "road_lost_pup" : "road_wolf_parent";
                                 Iterator deer = p.level().getEntitiesOfClass(CloverBeast.class, area, b -> npc.equals(b.npcId())).iterator();
                                 if (deer.hasNext()) {
                                    CloverBeast beast = (CloverBeast)deer.next();
                                    use(p, beast);
                                 }
                              }
                        }

                        return "";
                     }
                  }
               }
            }
         }
      }
   }

   private static void hit(ServerPlayer p, LivingEntity entity) {
      tp(p, entity.position().add(0.0, 0.0, 1.4));
      p.lookAt(Anchor.EYES, entity.getEyePosition());
      entity.hurtServer(p.level(), p.damageSources().playerAttack(p), entity.getMaxHealth() * 4.0F);
   }

   private static void use(ServerPlayer p, Entity e) {
      tp(p, e.position().add(0.9, 0.0, 0.0));
      if (e instanceof DrillProp prop) {
         prop.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
      } else {
         NeoForge.EVENT_BUS.post(new EntityInteract(p, InteractionHand.MAIN_HAND, e, Vec3.ZERO));
      }
   }

   private static void tp(ServerPlayer p, Vec3 at) {
      Vec3 travel = at.subtract(p.position());
      if (travel.lengthSqr() > 0.25) {
         float facing = (float)Math.toDegrees(Math.atan2(-travel.x, travel.z));
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), facing, p.getXRot(), true);
      }
   }
}
