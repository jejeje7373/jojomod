package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.RoadEncounters;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;

public final class RoadSellerHandoffScenario implements ClientQaScenario {
   private static final String QUEST = "journey/overlook_escort";
   private int talker = -1;
   private int frames;
   private int maxVisible;
   private int lastReply = -10;

   @Override
   public String description() {
      return "One visible seller from tunnel dialogue through departure";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static List<CloverPerson> sellers(Minecraft mc) {
      return mc.level
         .getEntitiesOfClass(
            CloverPerson.class, mc.player.getBoundingBox().inflate(36.0), body -> body.npcId().equals("road_seller") && body.isAlive() && !body.isInvisible()
         );
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.action("stage_final_tunnel_conversation", any, 0.0F, (mc, sc) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         QuestQa.start(p, "journey/overlook_escort");
         QuestState st = QuestService.state(p);
         st.quests.get("journey/overlook_escort").step = 9;
         QuestService.saveRoadState(p);
         QuestQa.goTo(p, "road_escort_tunnel");
         return true;
      }));
      s.waitFor("tunnel_seller_is_visible", any, 0.0F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.player != null && mc.level != null) {
            List<CloverPerson> people = sellers(mc);
            if (people.size() != 1) {
               return false;
            } else {
               this.talker = people.getFirst().getId();
               return true;
            }
         } else {
            return false;
         }
      });
      s.action("thank_the_seller", any, 0.5F, (mc, sc) -> HageQa.onServer(mc, p -> {
         CloverPerson who = (CloverPerson)p.level().getEntity(this.talker);
         p.teleportTo(p.level(), who.getX(), who.getY(), who.getZ() + 1.5, Set.of(), 180.0F, 0.0F, true);
         p.lookAt(Anchor.EYES, who.getEyePosition());
         NeoForge.EVENT_BUS.post(new EntityInteract(p, InteractionHand.MAIN_HAND, who, Vec3.ZERO));
         return true;
      }));
      s.waitFor("no_visible_duplicate_during_farewell", any, 0.0F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         List<CloverPerson> people = sellers(mc);
         this.maxVisible = Math.max(this.maxVisible, people.size());
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && !box.replies().isEmpty() && mc.player.tickCount - this.lastReply >= 8) {
            QuestClientModel.reply(box.replies().getFirst().index());
            this.lastReply = mc.player.tickCount;
         }

         if (people.size() == 1 && people.getFirst().getId() != this.talker) {
            try {
               int replacement = people.getFirst().getId();
               if (!HageQa.onServer(mc, p -> RoadEncounters.companion(p) != null && RoadEncounters.companion(p).getId() == replacement)) {
                  return false;
               }
            } catch (Exception var5) {
               throw new IllegalStateException(var5);
            }

            return ++this.frames >= 40;
         } else {
            return false;
         }
      });
      s.check("owner_saw_one_seller", any, 0.0F, mc -> {
         s.log("Peak client-visible sellers " + this.maxVisible + "; departing companion seen in " + this.frames + " client samples");
         return this.maxVisible == 1;
      });
      s.done(any, 0.4F);
   }
}
