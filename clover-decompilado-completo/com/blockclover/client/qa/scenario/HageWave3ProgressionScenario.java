package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.SparStandIn;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class HageWave3ProgressionScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   private final List<QuestState.Notice> observedNotices = new ArrayList<>();
   private final QuestClientModel.Listener noticeListener = new QuestClientModel.Listener() {
      {
         Objects.requireNonNull(HageWave3ProgressionScenario.this);
      }

      @Override
      public void notice(QuestState.Notice notice) {
         HageWave3ProgressionScenario.this.observedNotices.add(notice);
      }
   };
   private CameraType savedCamera;
   private String savedQuests;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private UUID astaFightUuid;
   private int astaEntityId = -1;
   private long sparWonTick = -1L;

   @Override
   public String description() {
      return "Verify Wave 3 progression fixes: organic field notice, merchant well no 1-click completion, and in-place talkable spar Asta";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.command("daytime_wave3", ANY, 0.05F, "execute in blockclover:hage run time set 3500");
      s.action("setup_wave3_may", ANY, 0.05F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.observedNotices.clear();
         QuestClientModel.listen(this.noticeListener);
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedDifficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            PagePresentation.clear(p);
            ServerLevel hage = HageQa.hage(p);
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, hage.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            QuestQa.reset(p);
            CloverStats.setLevel(p, 7);
            QuestQa.month(p, "may");
            return null;
         });
      });
      s.action("travel_to_prowler_before_quest", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 anchor = SiteGround.anchor("f_sv", "prowler_tracks");
         Vec3 pos = SiteGround.near(HageQa.hage(p), anchor != null ? anchor : SiteGround.place(HageQa.hage(p), "f_sv"), 4);
         travel(p, pos);
         return null;
      }));
      s.waitFor("prowler_spawns_organically", ANY, 0.1F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return serverBool(mc, p -> HageFieldEncounters.activeFoe(p, "prowler") != null);
      });
      s.action("defeat_prowler_organically", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         Mob foe = HageFieldEncounters.activeFoe(p, "prowler");
         if (foe == null) {
            throw new IllegalStateException("Prowler missing");
         } else {
            foe.hurtServer(p.level(), p.damageSources().playerAttack(p), foe.getMaxHealth() + 50.0F);
            return null;
         }
      }));
      s.waitFor(
         "organic_notice_received",
         ANY,
         0.1F,
         15.0F,
         mc -> this.observedNotices.stream().anyMatch(n -> "blockclover.prelude.field.prowler_won_organic".equals(n.key()))
      );
      s.capture("wave3_organic_prowler_notice", ANY, 0.05F);
      s.action(
         "verify_organic_notice_text",
         ANY,
         0.05F,
         (mc, log) -> {
            QuestState.Notice notice = this.observedNotices
               .stream()
               .filter(n -> "blockclover.prelude.field.prowler_won_organic".equals(n.key()))
               .findFirst()
               .orElse(null);
            String text = notice == null ? "" : I18n.get(notice.key(), new Object[0]);
            boolean noReportBack = !text.isBlank()
               && !text.equals(notice.key())
               && !text.contains("Report back")
               && !text.contains("Return to")
               && !HYPHEN.matcher(text).find();
            boolean banked = serverBool(mc, p -> QuestService.hasFieldDeed(p, "prowler"));
            HageQa.result(log, "organic_prowler_notice_and_bank", notice != null && noReportBack && banked, "text=" + text + " banked=" + banked);
         }
      );
      s.action("stage_ev_merchant_at_well", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.goTo(p, "well");
         QuestState st = QuestService.state(p);
         if (st != null) {
            st.eventDay = -1;
            QuestQa.start(p, "prelude/ev_merchant");
            st.tracked = "prelude/ev_merchant";
         }

         return null;
      }));
      s.waitFor(
         "merchant_visible_at_well",
         ANY,
         0.1F,
         20.0F,
         mc -> serverBool(
            mc,
            p -> !p.level()
               .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(24.0), sp -> sp.broadcastToPlayer(p) && "merchant".equals(sp.npcId()))
               .isEmpty()
         )
      );
      s.action(
         "open_merchant_well_dialogue",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverPerson merchant = (CloverPerson)p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(24.0), sp -> sp.broadcastToPlayer(p) && "merchant".equals(sp.npcId()))
                  .getFirst();
               Vec3 stand = SiteGround.near(p.level(), merchant.position().add(0.0, 0.0, 2.0), 3);
               if (stand != null) {
                  travel(p, stand);
               }

               p.lookAt(Anchor.EYES, merchant.getEyePosition());
               QuestService.openDialogue(p, "merchant", merchant, "well");
               return null;
            }
         )
      );
      s.waitFor("merchant_box_open", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      s.capture("wave3_merchant_well_choice", ANY, 0.15F);
      s.action("decline_merchant_must_not_complete", ANY, 0.1F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && box.replies().size() == 2) {
            QuestClientModel.reply(box.replies().get(1).index());
         } else {
            throw new IllegalStateException("Expected 2 replies on ev_merchant, got " + (box == null ? "null" : box.replies().size()));
         }
      });
      s.waitFor("merchant_declined_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
      s.action(
         "verify_decline_did_not_complete_and_reopen",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               boolean stillActive = !QuestService.finished(p, "prelude/ev_merchant");
               HageQa.result(log, "merchant_well_decline_not_completed", stillActive, "stillActive=" + stillActive);
               QuestState st = QuestService.state(p);
               if (st != null) {
                  st.tracked = "prelude/ev_merchant";
               }

               CloverPerson merchant = (CloverPerson)p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(24.0), sp -> sp.broadcastToPlayer(p) && "merchant".equals(sp.npcId()))
                  .getFirst();
               QuestService.openDialogue(p, "merchant", merchant, "well");
               return null;
            }
         )
      );
      s.waitFor("merchant_box_reopened", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      s.action("accept_merchant_advances_to_n2", ANY, 0.1F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         QuestClientModel.reply(box.replies().get(0).index());
      });
      s.waitFor("merchant_n2_ack_shown", ANY, 0.05F, 10.0F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         return box != null && "blockclover.prelude.dlg.ev_merchant.n2".equals(box.text());
      });
      s.action("verify_n2_not_yet_done_then_finish", ANY, 0.35F, (mc, log) -> {
         boolean stillActiveOnN2 = serverBool(mc, p -> !QuestService.finished(p, "prelude/ev_merchant"));
         QuestDialoguePayload box = QuestClientModel.dialogue();
         String line = I18n.get(box.text(), new Object[0]);
         boolean hyphenFree = !HYPHEN.matcher(line).find();
         HageQa.result(log, "merchant_well_two_step_ack", stillActiveOnN2 && hyphenFree, "stillActiveOnN2=" + stillActiveOnN2 + " line=" + line);
         QuestClientModel.reply(box.replies().get(0).index());
      });
      s.waitFor(
         "merchant_completed_cleanly",
         ANY,
         0.05F,
         10.0F,
         mc -> QuestClientModel.dialogue() == null && serverBool(mc, p -> QuestService.finished(p, "prelude/ev_merchant"))
      );
      s.action("stage_asta_spar", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         QuestQa.start(p, "prelude/may_first_to_yield");
         QuestQa.step(p, "prelude/may_first_to_yield");
         Vec3 anchor = SiteGround.anchor("square", "player");
         Vec3 pos = SiteGround.near(HageQa.hage(p), anchor != null ? anchor : SiteGround.place(HageQa.hage(p), "square"), 4);
         travel(p, pos);
         return null;
      }));
      s.waitFor("asta_spar_spawns", ANY, 0.1F, 25.0F, mc -> serverBool(mc, p -> HageFieldEncounters.activeFoe(p, "footwork") != null));
      s.action("record_asta_uuid_and_win_spar", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Mob asta = HageFieldEncounters.activeFoe(p, "footwork");
         if (asta == null) {
            throw new IllegalStateException("Asta spar foe missing");
         } else {
            this.astaFightUuid = asta.getUUID();
            this.astaEntityId = asta.getId();
            asta.hurtServer(p.level(), p.damageSources().playerAttack(p), asta.getMaxHealth() + 100.0F);
            this.sparWonTick = p.level().getGameTime();
            log.log("Yielded Asta uuid=" + this.astaFightUuid + " entityId=" + this.astaEntityId + " tick=" + this.sparWonTick);
            return null;
         }
      }));
      s.waitFor("wait_past_old_handback_window", ANY, 0.1F, 15.0F, mc -> serverBool(mc, p -> p.level().getGameTime() - this.sparWonTick >= 55L));
      s.action(
         "verify_asta_same_uuid_in_place_no_duplicate",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverPerson standing = SparStandIn.standing(p, "asta");
               boolean sameEntity = standing != null
                  && standing.isAlive()
                  && !standing.isRemoved()
                  && standing.getUUID().equals(this.astaFightUuid)
                  && standing.getId() == this.astaEntityId;
               List<CloverPerson> dupes = p.level()
                  .getEntitiesOfClass(
                     CloverPerson.class,
                     p.getBoundingBox().inflate(32.0),
                     sp -> "asta".equals(sp.npcId()) && sp.broadcastToPlayer(p) && !sp.getUUID().equals(this.astaFightUuid)
                  );
               boolean standingTalkable = standing != null && standing.isSilent() && "asta".equals(standing.npcId()) && standing.brain() == null;
               HageQa.result(
                  log,
                  "asta_spar_same_entity_in_place",
                  sameEntity && dupes.isEmpty() && standingTalkable,
                  "sameUuid=" + sameEntity + " dupes=" + dupes.size() + " talkable=" + standingTalkable
               );
               if (standing != null) {
                  Vec3 approach = SiteGround.near(p.level(), standing.position().add(-2.0, 0.0, 0.0), 3);
                  if (approach != null) {
                     travel(p, approach);
                  }

                  p.lookAt(Anchor.EYES, standing.getEyePosition());
               }

               return null;
            }
         )
      );
      s.capture("wave3_asta_standing_in_place", ANY, 0.1F);
      int[] astaAim = new int[]{0};
      s.waitFor("aim_at_standing_asta", ANY, 0.05F, 15.0F, mc -> {
         Entity target = mc.level == null ? null : mc.level.getEntity(this.astaEntityId);
         if (target != null && mc.player != null) {
            ShoulderAimScenario.aimAt(mc, target.getEyePosition().add(0.0, -0.35, 0.0), astaAim);
            return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target;
         } else {
            return false;
         }
      });
      s.action("right_click_standing_asta", ANY, 0.1F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor("asta_dialogue_opened", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      s.capture("wave3_asta_inplace_dialogue", ANY, 0.2F);
      s.action(
         "verify_asta_post_spar_dialogue_and_finish",
         ANY,
         0.1F,
         (mc, log) -> {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            boolean validBox = box != null && box.entityId() == this.astaEntityId && "asta".equals(box.speaker());
            String line = box == null ? "" : I18n.get(box.text(), new Object[0]);
            boolean hyphenFree = !line.isBlank() && !HYPHEN.matcher(line).find();
            HageQa.result(
               log,
               "asta_inplace_talk_opens_same_entity",
               validBox && hyphenFree,
               "entityId=" + (box == null ? -1 : box.entityId()) + "/" + this.astaEntityId + " line=" + line
            );
            if (box != null && !box.replies().isEmpty()) {
               QuestClientModel.reply(box.replies().get(0).index());
            }
         }
      );
      s.waitFor(
         "asta_spar_quest_finished",
         ANY,
         0.05F,
         12.0F,
         mc -> QuestClientModel.dialogue() == null && serverBool(mc, p -> QuestService.finished(p, "prelude/may_first_to_yield"))
      );
      s.action(
         "verify_farmer_banked_prowler_dialogue",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.month(p, "june");
               QuestQa.goTo(p, "farmstead");
               QuestData data = QuestLoader.data();
               QuestState st = QuestService.state(p);
               if (st != null) {
                  st.tracked = "prelude/jun_fence_prowler";
               }

               boolean banked = QuestService.hasFieldDeed(p, "prowler");
               boolean onOffer = QuestRules.currentStep(data, st, "prelude/jun_fence_prowler") != null
                  && "s1".equals(QuestRules.currentStep(data, st, "prelude/jun_fence_prowler").id);
               HageQa.result(log, "farmer_june_offer_with_banked_prowler", banked && onOffer, "banked=" + banked + " onOffer=" + onOffer);
               return null;
            }
         )
      );
      s.waitFor(
         "farmer_visible_at_farmstead",
         ANY,
         0.1F,
         20.0F,
         mc -> serverBool(
            mc,
            p -> !p.level()
               .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(24.0), sp -> sp.broadcastToPlayer(p) && "farmer".equals(sp.npcId()))
               .isEmpty()
         )
      );
      s.action(
         "open_farmer_banked_dialogue",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverPerson farmer = (CloverPerson)p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(24.0), sp -> sp.broadcastToPlayer(p) && "farmer".equals(sp.npcId()))
                  .getFirst();
               Vec3 stand = SiteGround.near(p.level(), farmer.position().add(0.0, 0.0, 2.0), 3);
               if (stand != null) {
                  travel(p, stand);
               }

               p.lookAt(Anchor.EYES, farmer.getEyePosition());
               QuestService.openDialogue(p, "farmer", farmer, "farmstead");
               return null;
            }
         )
      );
      s.waitFor("farmer_banked_box_open", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      s.action("verify_farmer_banked_reply_and_restore", ANY, 0.1F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         boolean hasBankedReply = box != null && box.replies().stream().anyMatch(r -> r.text().contains("banked_reply"));
         HageQa.result(log, "farmer_offers_explicit_banked_reply", hasBankedReply, "replies=" + (box == null ? "null" : box.replies()));
         QuestClientModel.unlisten(this.noticeListener);
         mc.options.setCameraType(this.savedCamera);
         HageQa.onServer(mc, p -> {
            p.level().getServer().setDifficulty(this.savedDifficulty, true);
            if (this.savedQuests != null) {
               QuestQa.load(p, this.savedQuests);
            }

            return null;
         });
      });
      s.done(ANY, 0.1F);
   }

   private static void travel(ServerPlayer player, Vec3 pos) {
      ServerLevel hage = HageQa.hage(player);
      BlockPos bp = BlockPos.containing(pos);
      hage.getChunk(bp.getX() >> 4, bp.getZ() >> 4);
      player.teleportTo(hage, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), player.getXRot(), true);
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
