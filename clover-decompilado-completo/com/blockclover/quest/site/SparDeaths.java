package com.blockclover.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class SparDeaths {
   public static final ResourceKey<DamageType> SPAR = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("spar_defeat"));
   private static final Map<UUID, QuestState.Notice> PENDING = new HashMap<>();
   private static final Map<UUID, Long> LOST_AT = new HashMap<>();
   private static final Map<UUID, Vec3> RESPAWN_NEAR = new HashMap<>();

   private SparDeaths() {
   }

   @Nullable
   public static Vec3 respawnNear(UUID player) {
      return RESPAWN_NEAR.get(player);
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, SparDeaths::onDeath);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, SparDeaths::onDeathCancelled);
      NeoForge.EVENT_BUS.addListener(SparDeaths::onExperience);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, SparDeaths::onClone);
      NeoForge.EVENT_BUS.addListener(SparDeaths::onRespawn);
   }

   private static void onDeath(LivingDeathEvent event) {
      if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
         Mob rival = rival(player, event.getSource());
         if (rival != null) {
            FighterClaim claim = Combat.claimOf(rival);
            List<ServerPlayer> atBlow = new ArrayList<>(FightGroups.participants(rival));
            if (!atBlow.contains(player)) {
               atBlow.add(player);
            }

            if (!claim.over()) {
               FighterKits.yieldFight(rival);
               LOST_AT.put(rival.getUUID(), player.level().getGameTime());
               ServerPlayer host = claim.owner() == null ? null : player.level().getServer().getPlayerList().getPlayer(claim.owner());
               FighterEvents.sparLoss(host == null ? player : host, rival, claim.kit(), atBlow).run();
            }

            player.getCombatTracker()
               .recordDamage(new DamageSource(player.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SPAR), rival), 0.0F);
            if (SparRules.stashOnDeath(true, (Boolean)player.level().getGameRules().get(GameRules.KEEP_INVENTORY))) {
               stash(player);
            }

            if (player.level() == rival.level()) {
               RESPAWN_NEAR.put(player.getUUID(), rival.position());
            }

            QuestState.Notice notice = new QuestState.Notice(
               "spar_down", "blockclover.spar.down", null, player.getGameProfile().name(), null, nameKey(rival), 0L, 0
            );

            for (ServerPlayer member : atBlow) {
               if (member == player) {
                  PENDING.put(player.getUUID(), notice);
               } else if (member.connection != null) {
                  PacketDistributor.sendToPlayer(member, new QuestNoticesPayload(List.of(notice)), new CustomPacketPayload[0]);
               }
            }
         }
      }
   }

   private static Mob rival(ServerPlayer player, DamageSource source) {
      Entity by = source.getEntity();
      if (by == null && source.is(DamageTypeTags.IS_FALL) && player.getKillCredit() instanceof Mob launcher && Spars.activeWindRival(launcher, player)) {
         by = launcher;
      }

      if (!(by instanceof Mob mob)) {
         return null;
      } else {
         FighterClaim var8 = Combat.claimOf(mob);
         boolean inFight = FightGroups.roster(mob).contains(player.getUUID()) || FightGroups.canInteract(mob, player);
         boolean live = !var8.over() || LOST_AT.getOrDefault(mob.getUUID(), Long.MIN_VALUE) == player.level().getGameTime();
         return var8.present() && var8.spar() && live && inFight ? mob : null;
      }
   }

   private static String nameKey(Mob rival) {
      Component name = rival.getCustomName();
      return name != null && name.getContents() instanceof TranslatableContents key ? key.getKey() : rival.getName().getString();
   }

   private static void stash(ServerPlayer player) {
      Inventory inventory = player.getInventory();
      List<ItemStack> slots = new ArrayList<>(inventory.getContainerSize());

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         slots.add(inventory.removeItemNoUpdate(i));
      }

      player.setData(CloverQuests.SPAR_KEPT, new SparDeaths.Kept(List.copyOf(slots), player.experienceLevel, player.experienceProgress, player.totalExperience));
   }

   private static void onDeathCancelled(LivingDeathEvent event) {
      if (event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
         giveBack(player, (SparDeaths.Kept)player.getData(CloverQuests.SPAR_KEPT), true);
      }
   }

   private static void onExperience(LivingExperienceDropEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && ((SparDeaths.Kept)player.getData(CloverQuests.SPAR_KEPT)).present()) {
         event.setDroppedExperience(0);
      }
   }

   private static void onClone(Clone event) {
      if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
         SparDeaths.Kept kept = (SparDeaths.Kept)event.getOriginal().getData(CloverQuests.SPAR_KEPT);
         if (kept.present()) {
            event.getOriginal().removeData(CloverQuests.SPAR_KEPT);
            giveBack(player, kept, false);
         }
      }
   }

   private static void giveBack(ServerPlayer player, SparDeaths.Kept kept, boolean alive) {
      if (kept.present()) {
         player.removeData(CloverQuests.SPAR_KEPT);
         Inventory inventory = player.getInventory();
         List<ItemStack> left = new ArrayList<>();

         for (int i = 0; i < kept.slots().size() && i < inventory.getContainerSize(); i++) {
            ItemStack stack = kept.slots().get(i).copy();
            if (!stack.isEmpty()) {
               if (inventory.getItem(i).isEmpty()) {
                  inventory.setItem(i, stack);
               } else if (!inventory.add(stack) || !stack.isEmpty()) {
                  left.add(stack);
               }
            }
         }

         player.experienceLevel = kept.level();
         player.experienceProgress = kept.progress();
         player.totalExperience = kept.total();
         if (!left.isEmpty()) {
            if (alive) {
               left.forEach(stackx -> inventory.placeItemBackInInventory(stackx));
            } else {
               player.setData(CloverQuests.SPAR_KEPT, new SparDeaths.Kept(List.copyOf(left), -1, 0.0F, 0));
            }
         }
      }
   }

   private static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         SparDeaths.Kept left = (SparDeaths.Kept)player.getData(CloverQuests.SPAR_KEPT);
         if (left.present() && left.level() == -1) {
            player.removeData(CloverQuests.SPAR_KEPT);
            left.slots().forEach(stack -> player.getInventory().placeItemBackInInventory(stack.copy()));
         }

         RESPAWN_NEAR.remove(player.getUUID());
         QuestState.Notice notice = PENDING.remove(player.getUUID());
         if (notice != null && player.connection != null) {
            PacketDistributor.sendToPlayer(player, new QuestNoticesPayload(List.of(notice)), new CustomPacketPayload[0]);
         }
      }
   }

   static void stop() {
      PENDING.clear();
      LOST_AT.clear();
      RESPAWN_NEAR.clear();
   }

   public record Kept(List<ItemStack> slots, int level, float progress, int total) {
      public static final SparDeaths.Kept NONE = new SparDeaths.Kept(List.of(), 0, 0.0F, 0);
      static final int LEFTOVER = -1;
      public static final MapCodec<SparDeaths.Kept> CODEC = RecordCodecBuilder.mapCodec(
         i -> i.group(
               ItemStack.OPTIONAL_CODEC.listOf().fieldOf("slots").forGetter(SparDeaths.Kept::slots),
               Codec.INT.fieldOf("level").forGetter(SparDeaths.Kept::level),
               Codec.FLOAT.fieldOf("progress").forGetter(SparDeaths.Kept::progress),
               Codec.INT.fieldOf("total").forGetter(SparDeaths.Kept::total)
            )
            .apply(i, SparDeaths.Kept::new)
      );

      public boolean present() {
         return !this.slots.isEmpty() || this.level != 0 || this.progress > 0.0F || this.total > 0;
      }
   }
}
