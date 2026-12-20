package com.blockclover.quest.site;

import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class HolloPouch {
   private static final String QUEST = "prelude/jul_pouch";
   private static final String CAMP = "bandit_camp";
   static final String ITEM = "hollo_pouch";
   private static final Map<UUID, DrillProp> POUCHES = new HashMap<>();

   private HolloPouch() {
   }

   @Nullable
   public static Vec3 guide(ServerPlayer player) {
      DrillProp prop = POUCHES.get(player.getUUID());
      return prop != null && !prop.isRemoved() ? prop.position() : SiteGround.anchor("bandit_camp", "loot_stand");
   }

   static void tick(ServerPlayer player) {
      QuestData.Step step = QuestService.currentStep(player, "prelude/jul_pouch");
      Vec3 at = SiteGround.anchor("bandit_camp", "loot_stand");
      if (step != null && "recover".equals(step.type) && at != null && !(player.distanceToSqr(at) > 2304.0)) {
         DrillProp existing = POUCHES.get(player.getUUID());
         if (existing == null || existing.isRemoved()) {
            Vec3 floor = SiteGround.near(player.level(), at);
            if (floor != null) {
               DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(DrillProp.Kind.POUCH).get(), player.level());
               prop.setOwner(player.getUUID());
               prop.snapTo(floor.x, floor.y, floor.z, 0.0F, 0.0F);
               if (player.level().addFreshEntity(prop)) {
                  POUCHES.put(player.getUUID(), prop);
               }
            }
         }
      } else {
         clear(player);
      }
   }

   static boolean held(ServerPlayer player) {
      Item item = Errands.item("hollo_pouch");
      if (item == null) {
         return false;
      } else if (player.getOffhandItem().is(item)) {
         return true;
      } else {
         for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.is(item)) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean withinReach(ServerPlayer player) {
      DrillProp prop = POUCHES.get(player.getUUID());
      return prop != null && !prop.isRemoved() && prop.level() == player.level() && player.distanceToSqr(prop) <= 25.0;
   }

   static void pickUp(ServerPlayer player, DrillProp prop) {
      if (POUCHES.get(player.getUUID()) == prop && withinReach(player) && player.isAlive() && !player.isSpectator()) {
         if (!held(player) && player.getInventory().getFreeSlot() < 0) {
            PacketDistributor.sendToPlayer(
               player,
               new QuestNoticesPayload(
                  List.of(new QuestState.Notice("blocked", "blockclover.prelude.pouch.no_room", "prelude/jul_pouch", "pouch", null, null, 0L, 0))
               ),
               new CustomPacketPayload[0]
            );
         } else {
            if (QuestService.targetedEvent(player, "recover", "hollo_pouch", "prelude/jul_pouch", "pouch", "bandit_camp")) {
               clear(player);
            }
         }
      }
   }

   static void clear(ServerPlayer player) {
      DrillProp prop = POUCHES.remove(player.getUUID());
      if (prop != null) {
         prop.discard();
      }
   }

   static void stop() {
      POUCHES.values().forEach(Entity::discard);
      POUCHES.clear();
   }
}
