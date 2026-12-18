package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.people.ResidentDialogue;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class ResidentDialogueScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   private UUID residentUuid;
   private int residentEntityId = -1;
   private UUID drouotUuid;
   private String firstGreetingKey = "";
   private String savedQuests;
   private CloverPlayerGrimoire savedGrimoires;
   private CeremonyProgress savedCeremony;
   private CeremonyProgress savedCeremonyAward;
   private CameraType savedCamera;

   @Override
   public String description() {
      return "Verify roaming town residents, story-NPC idle greetings, and Drouot 3/4/5-leaf special lines";
   }

   @Override
   public long timeoutSeconds() {
      return 210L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.command("hage_morning", ANY, 0.05F, "execute in blockclover:hage run time set 2500");
      s.action("stage_hage_square_daytime", ANY, 0.05F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedGrimoires = CloverPlayerGrimoire.of(p);
            this.savedCeremony = (CeremonyProgress)p.getData(CloverAttachments.HAGE_CEREMONY);
            this.savedCeremonyAward = (CeremonyProgress)p.getExistingDataOrNull(CloverAttachments.HAGE_CEREMONY_AWARD);
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            QuestQa.month(p, "may");
            travel(p, new Vec3(-24.5, 72.0, 4.5));
            return null;
         });
      });
      s.waitFor("hage_residents_spawned", ANY, 0.1F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return serverBool(mc, p -> !TownResidentDirector.activeResidents("hage").isEmpty());
      });
      s.action("approach_live_resident", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         List<TownResidentPerson> list = TownResidentDirector.activeResidents("hage");
         TownResidentPerson target = list.getFirst();
         this.residentUuid = target.getUUID();
         this.residentEntityId = target.getId();
         Vec3 stand = SiteGround.near(HageQa.hage(p), target.position().add(0.0, 0.0, 2.2), 3);
         travel(p, stand != null ? stand : target.position().add(0.0, 0.0, 2.2));
         p.lookAt(Anchor.EYES, target.getEyePosition());
         return null;
      }));
      s.waitFor("interact_with_resident", ANY, 0.1F, 15.0F, mc -> {
         if (QuestClientModel.dialogue() != null) {
            return true;
         } else {
            Entity target = mc.level == null ? null : mc.level.getEntity(this.residentEntityId);
            if (target != null && mc.player != null) {
               mc.player.lookAt(Anchor.EYES, target.getEyePosition());
               if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
                  KeyMapping.click(mc.options.keyUse.getKey());
               } else if (mc.player.tickCount % 10 == 0) {
                  serverBool(mc, p -> HageQa.hage(p).getEntity(this.residentUuid) instanceof TownResidentPerson r && ResidentDialogue.openResident(p, r));
               }

               return false;
            } else {
               return false;
            }
         }
      });
      s.capture("resident_greeting", ANY, 0.3F);
      s.action(
         "verify_resident_greeting_and_close",
         ANY,
         0.1F,
         (mc, log) -> {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (box == null) {
               throw new IllegalStateException("Resident dialogue box missing");
            } else {
               this.firstGreetingKey = box.text();
               String speaker = I18n.get(box.speakerName(), new Object[0]);
               String line = I18n.get(box.text(), new Object[0]);
               String reply = box.replies().isEmpty() ? "" : I18n.get(box.replies().getFirst().text(), new Object[0]);
               boolean localized = !speaker.equals(box.speakerName()) && !line.equals(box.text()) && !line.isBlank();
               boolean hyphenFree = !HYPHEN.matcher(speaker).find() && !HYPHEN.matcher(line).find() && !HYPHEN.matcher(reply).find();
               boolean validPortrait = box.entityId() == this.residentEntityId;
               HageQa.result(
                  log,
                  "resident_greeting_box_and_portrait",
                  localized && hyphenFree && validPortrait,
                  "speaker=" + speaker + " line=" + line + " entityId=" + box.entityId() + "/" + this.residentEntityId
               );
               QuestClientModel.reply(box.replies().getFirst().index());
            }
         }
      );
      s.waitFor("resident_dialogue_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
      s.action("reopen_resident_for_rotation", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (HageQa.hage(p).getEntity(this.residentUuid) instanceof TownResidentPerson r) {
            ResidentDialogue.openResident(p, r);
            return null;
         } else {
            throw new IllegalStateException("Resident disappeared");
         }
      }));
      s.waitFor("second_resident_greeting_open", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      s.action("verify_rotation_and_close", ANY, 0.05F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         boolean rotated = box != null && !this.firstGreetingKey.equals(box.text());
         HageQa.result(log, "resident_greeting_rotates", rotated, "first=" + this.firstGreetingKey + " second=" + (box == null ? "null" : box.text()));
         if (box != null && !box.replies().isEmpty()) {
            QuestClientModel.reply(box.replies().getFirst().index());
         }
      });
      s.waitFor("second_dialogue_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
      s.action("move_to_idle_story_npc", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.goTo(p, "orphanage");
         return null;
      }));
      s.waitFor(
         "find_story_person",
         ANY,
         0.1F,
         20.0F,
         mc -> serverBool(
            mc,
            p -> !p.level()
               .getEntitiesOfClass(
                  CloverPerson.class, p.getBoundingBox().inflate(24.0), sp -> sp.broadcastToPlayer(p) && sp.isSilent() && !sp.npcId().isEmpty()
               )
               .isEmpty()
         )
      );
      s.action(
         "open_story_idle_fallback",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverPerson sp = (CloverPerson)p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(24.0), e -> e.broadcastToPlayer(p) && e.isSilent() && !e.npcId().isEmpty())
                  .getFirst();
               Vec3 stand = SiteGround.near(p.level(), sp.position().add(0.0, 0.0, 2.0), 3);
               if (stand != null) {
                  travel(p, stand);
               }

               p.lookAt(Anchor.EYES, sp.getEyePosition());
               boolean opened = ResidentDialogue.openStoryFallback(p, sp);
               HageQa.result(log, "story_idle_fallback_opened", opened, "npc=" + sp.npcId());
               return null;
            }
         )
      );
      s.waitFor("story_idle_box_visible", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      s.capture("story_idle_greeting", ANY, 0.3F);
      s.action("verify_story_idle_and_close", ANY, 0.1F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box == null) {
            throw new IllegalStateException("Story idle fallback missing");
         } else {
            String speaker = I18n.get(box.speakerName(), new Object[0]);
            String line = I18n.get(box.text(), new Object[0]);
            boolean ok = !line.equals(box.text()) && !line.isBlank() && !HYPHEN.matcher(speaker).find() && !HYPHEN.matcher(line).find();
            HageQa.result(log, "story_idle_greeting_hyphen_free", ok, "speaker=" + speaker + " line=" + line);
            if (!box.replies().isEmpty()) {
               QuestClientModel.reply(box.replies().getFirst().index());
            }
         }
      });
      s.waitFor("story_idle_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
      s.action("go_to_grimoire_tower_for_drouot", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.removeData(CloverAttachments.HAGE_CEREMONY_AWARD);
         p.setData(CloverAttachments.HAGE_CEREMONY, new CeremonyProgress(2, true, 3, true, false, "magna", true));
         QuestQa.goTo(p, "tower");
         return null;
      }));
      this.addDrouotLeafChecks(
         s, "3leaf", "magna", "blockclover.prelude.dlg.m6_drouot.n1", "blockclover.prelude.dlg.m6_drouot.n2", "blockclover.resident.npc.drouot.", false
      );
      this.addDrouotLeafChecks(
         s,
         "4leaf",
         "yuno",
         "blockclover.prelude.dlg.m6_drouot.n1.four_leaf",
         "blockclover.prelude.dlg.m6_drouot.n2.four_leaf",
         "blockclover.resident.npc.drouot.four_leaf.",
         true
      );
      this.addDrouotLeafChecks(
         s,
         "5leaf",
         "asta",
         "blockclover.prelude.dlg.m6_drouot.n1.five_leaf",
         "blockclover.prelude.dlg.m6_drouot.n2.five_leaf",
         "blockclover.resident.npc.drouot.five_leaf.",
         true
      );
      s.action("restore_after_resident_and_drouot_qa", ANY, 0.1F, (mc, log) -> {
         mc.options.setCameraType(this.savedCamera);
         HageQa.onServer(mc, p -> {
            if (this.savedGrimoires != null) {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedGrimoires);
            } else {
               p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            }

            if (this.savedCeremony != null) {
               p.setData(CloverAttachments.HAGE_CEREMONY, this.savedCeremony);
            }

            if (this.savedCeremonyAward != null) {
               p.setData(CloverAttachments.HAGE_CEREMONY_AWARD, this.savedCeremonyAward);
            } else {
               p.removeData(CloverAttachments.HAGE_CEREMONY_AWARD);
            }

            if (this.savedQuests != null) {
               QuestQa.load(p, this.savedQuests);
            }

            return null;
         });
      });
      s.done(ANY, 0.1F);
   }

   private void addDrouotLeafChecks(
      ClientAudit.Script s, String tag, String bookId, String expectedN1, String expectedN2, String expectedIdlePrefix, boolean captureScreenshots
   ) {
      s.action("stage_drouot_" + tag + "_m6", ANY, 0.08F, (mc, log) -> HageQa.onServer(mc, p -> {
         bindBook(p, bookId);
         QuestQa.reset(p);
         QuestQa.start(p, "prelude/m6");
         QuestQa.step(p, "prelude/m6");
         StoryHooks.received(p);
         return null;
      }));
      s.waitFor(
         "find_drouot_" + tag + "_in_tower",
         ANY,
         0.1F,
         20.0F,
         mc -> serverBool(
            mc,
            p -> {
               List<CloverPerson> found = p.level()
                  .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(48.0), sp -> "drouot".equals(sp.npcId()) && sp.broadcastToPlayer(p));
               if (found.isEmpty()) {
                  return false;
               } else {
                  this.drouotUuid = found.getFirst().getUUID();
                  return true;
               }
            }
         )
      );
      s.action("open_drouot_" + tag + "_m6", ANY, 0.08F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPerson drouot = this.findDrouot(p);
         faceDrouot(p, drouot);
         boolean opened = QuestService.openDialogue(p, "drouot", drouot, "tower");
         HageQa.result(log, "drouot_" + tag + "_m6_opened", opened, "book=" + bookId + " leaf=" + StoryHooks.grimoireLeaf(p));
         return null;
      }));
      s.waitFor(
         "wait_drouot_" + tag + "_m6_n1", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null && expectedN1.equals(QuestClientModel.dialogue().text())
      );
      if (captureScreenshots) {
         s.capture("drouot_" + tag + "_m6", ANY, 3.6F);
      }

      s.action("verify_drouot_" + tag + "_m6_n1", ANY, 0.5F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box == null) {
            throw new IllegalStateException("Missing m6_drouot n1 for " + tag);
         } else {
            String line = I18n.get(box.text(), new Object[0]);
            boolean ok = expectedN1.equals(box.text()) && !line.equals(box.text()) && !line.isBlank() && !HYPHEN.matcher(line).find();
            HageQa.result(log, "drouot_" + tag + "_m6_n1_special", ok, "key=" + box.text() + " line=" + line);
            QuestClientModel.reply(box.replies().getFirst().index());
         }
      });
      s.waitFor(
         "wait_drouot_" + tag + "_m6_n2", ANY, 0.55F, 10.0F, mc -> QuestClientModel.dialogue() != null && expectedN2.equals(QuestClientModel.dialogue().text())
      );
      s.action("verify_drouot_" + tag + "_m6_n2", ANY, 0.55F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box == null) {
            throw new IllegalStateException("Missing m6_drouot n2 for " + tag);
         } else {
            String line = I18n.get(box.text(), new Object[0]);
            boolean ok = expectedN2.equals(box.text()) && !line.equals(box.text()) && !line.isBlank() && !HYPHEN.matcher(line).find();
            HageQa.result(log, "drouot_" + tag + "_m6_n2_special", ok, "key=" + box.text() + " line=" + line);
            QuestClientModel.reply(box.replies().getFirst().index());
         }
      });
      s.waitFor("wait_drouot_" + tag + "_m6_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
      s.action("open_drouot_" + tag + "_idle", ANY, 0.08F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPerson drouot = this.findDrouot(p);
         faceDrouot(p, drouot);
         boolean opened = ResidentDialogue.openStoryFallback(p, drouot);
         HageQa.result(log, "drouot_" + tag + "_idle_opened", opened, "leaf=" + StoryHooks.grimoireLeaf(p));
         return null;
      }));
      s.waitFor("wait_drouot_" + tag + "_idle_open", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() != null);
      if (captureScreenshots) {
         s.capture("drouot_" + tag + "_idle", ANY, 3.6F);
      }

      s.action("verify_drouot_" + tag + "_idle", ANY, 0.05F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box == null) {
            throw new IllegalStateException("Missing Drouot idle dialogue for " + tag);
         } else {
            String line = I18n.get(box.text(), new Object[0]);
            boolean prefixOk = box.text().startsWith(expectedIdlePrefix);
            if ("3leaf".equals(tag)) {
               prefixOk = prefixOk && !box.text().contains("four_leaf") && !box.text().contains("five_leaf");
            }

            boolean ok = prefixOk && !line.equals(box.text()) && !line.isBlank() && !HYPHEN.matcher(line).find();
            HageQa.result(log, "drouot_" + tag + "_idle_special", ok, "key=" + box.text() + " line=" + line);
            if (!box.replies().isEmpty()) {
               QuestClientModel.reply(box.replies().getFirst().index());
            }
         }
      });
      s.waitFor("wait_drouot_" + tag + "_idle_closed", ANY, 0.05F, 10.0F, mc -> QuestClientModel.dialogue() == null);
   }

   private static void bindBook(ServerPlayer player, String bookId) {
      CloverGrimoires.Book book = CloverGrimoires.books()
         .stream()
         .filter(b -> b.id().equals(bookId))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("Unknown grimoire book " + bookId));
      player.removeData(CloverAttachments.BOUND_GRIMOIRES);
      CloverPlayerGrimoire.bind(player, book);
   }

   private CloverPerson findDrouot(ServerPlayer player) {
      if (this.drouotUuid != null && HageQa.hage(player).getEntity(this.drouotUuid) instanceof CloverPerson cp && cp.isAlive()) {
         return cp;
      } else {
         List<CloverPerson> found = player.level()
            .getEntitiesOfClass(CloverPerson.class, player.getBoundingBox().inflate(32.0), sp -> "drouot".equals(sp.npcId()));
         if (found.isEmpty()) {
            throw new IllegalStateException("Drouot entity missing in Grimoire Tower");
         } else {
            this.drouotUuid = found.getFirst().getUUID();
            return found.getFirst();
         }
      }
   }

   private static void faceDrouot(ServerPlayer player, CloverPerson drouot) {
      Vec3 stand = SiteGround.near(HageQa.hage(player), drouot.position().add(0.0, 0.0, 2.2), 3);
      travel(player, stand != null ? stand : drouot.position().add(0.0, 0.0, 2.2));
      player.lookAt(Anchor.EYES, drouot.getEyePosition());
   }

   private static void travel(ServerPlayer player, Vec3 point) {
      ServerLevel hage = HageQa.hage(player);
      hage.getChunkAt(BlockPos.containing(point));
      player.teleportTo(hage, point.x, point.y, point.z, Set.of(), player.getYRot(), player.getXRot(), true);
      player.fallDistance = 0.0;
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
