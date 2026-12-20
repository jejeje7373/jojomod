package com.jojo.mod.mob.lore;

import com.jojo.mod.dialogue.DialogueActionResult;
import com.jojo.mod.dialogue.DialogueActions;
import com.jojo.mod.dialogue.DialogueContext;
import com.jojo.mod.dialogue.DialogueOption;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.SbrRaceManager;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.registry.ModItems;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;

/**
 * Builds and executes the 20 profession-specific functional aid DialogueActions with per-player
 * cooldowns and personality/reputation gates.
 */
public final class HabitantHelpActions {
   private HabitantHelpActions() {
   }

   @Nullable
   public static DialogueOption createHelpOption(DialogueContext ctx, HabitantEntity hab) {
      if (hab == null || !hab.hasLoreProfile()) {
         return null;
      }
      HabitantLoreProfile profile = hab.getLoreProfile();
      boolean lockedByRep = ctx.reputation() < profile.helpMinReputation();
      byte style = lockedByRep
         ? DialogueOption.STYLE_NORMAL
         : (profile.personality() == HabitantPersonality.AMIGABLE ? DialogueOption.STYLE_FRIENDLY : DialogueOption.STYLE_QUEST);

      return DialogueOption.builder("lore_profession_help", "Oficio: " + profile.helpLabel())
         .style(style)
         .next("root")
         .action(c -> executeHelp(c, hab, profile))
         .build();
   }

   /**
    * Attempts to execute this Habitante's profession aid inline from a conversational reply
    * without triggering cooldown/missing-material error prompts when prerequisites are unmet.
    */
   @Nullable
   public static String tryExecuteInlineHelp(DialogueContext ctx, HabitantEntity hab, HabitantLoreProfile profile) {
      if (ctx == null || hab == null || profile == null) {
         return null;
      }
      ServerPlayer player = ctx.player();
      ServerLevel level = ctx.level();
      int rep = ctx.reputation();
      if (rep < profile.helpMinReputation()) {
         return null;
      }
      if (hab.getHelpCooldownRemaining(player.getUUID(), level.getGameTime()) > 0L) {
         return null;
      }
      if (profile.helpType() == HabitantHelpType.HEAL_HORSE && findNearestHorse(level, player) == null) {
         return null;
      }
      if (profile.helpType() == HabitantHelpType.REPAIR_MAINHAND) {
         ItemStack held = player.getMainHandItem();
         if (held.isEmpty() || !held.isDamageableItem() || !held.isDamaged()) {
            return null;
         }
      }
      Item costItem = profile.resolveCostItem();
      int costCount = profile.helpCostCount();
      if (profile.personality() == HabitantPersonality.NEUTRAL && rep >= 35
         && (profile.helpType() == HabitantHelpType.REPAIR_MAINHAND || profile.helpType() == HabitantHelpType.CARTOGRAPHER_NAV)) {
         costCount = 0;
      }
      if (costItem != null && costCount > 0 && !ctx.hasItem(costItem, costCount)) {
         return null;
      }
      DialogueActionResult result = executeHelp(ctx, hab, profile);
      return result != null ? result.overrideText() : null;
   }

   private static DialogueActionResult executeHelp(DialogueContext ctx, HabitantEntity hab, HabitantLoreProfile profile) {
      ServerPlayer player = ctx.player();
      ServerLevel level = ctx.level();
      int rep = ctx.reputation();

      // 1. Personality & reputation checks
      if (rep < profile.helpMinReputation()) {
         return switch (profile.personality()) {
            case ANTIPATICO -> DialogueActionResult.message(
               "«¿Ayudarte a ti, {player}? Apenas te conozco y no me das buena espina. Gánate mi respeto primero (Reputación "
                  + rep + "/" + profile.helpMinReputation() + ").»"
            );
            case NEUTRAL -> DialogueActionResult.message(
               "«Todavía no confío lo suficiente como para hacerte ese favor, {player} (Reputación "
                  + rep + "/" + profile.helpMinReputation() + ").»"
            );
            case AMIGABLE -> DialogueActionResult.message(
               "«Oye, {player}... me cuesta ayudarte después de cómo nos trataste. Disculpa tus modales primero.»"
            );
         };
      }

      // 2. Per-player cooldown check
      long now = level.getGameTime();
      long remainingTicks = hab.getHelpCooldownRemaining(player.getUUID(), now);
      if (remainingTicks > 0L) {
         long secs = Math.max(1L, (remainingTicks + 19L) / 20L);
         return DialogueActionResult.message(
            "«Acabo de atender tu último encargo, {player}. Dame unos " + secs + " segundos antes de volver a hacerlo.»"
         );
      }

      // 3. Pre-validate context-sensitive services before consuming items or starting cooldown
      if (profile.helpType() == HabitantHelpType.HEAL_HORSE && findNearestHorse(level, player) == null) {
         return DialogueActionResult.message("«Trae a tu caballo a menos de 16 bloques o móntate en él para que pueda revisarlo, {player}.»");
      }
      if (profile.helpType() == HabitantHelpType.REPAIR_MAINHAND) {
         ItemStack held = player.getMainHandItem();
         if (held.isEmpty() || !held.isDamageableItem() || !held.isDamaged()) {
            return DialogueActionResult.message("«Sostén en tu mano principal una herramienta o arma dañada para que pueda repararla, {player}.»");
         }
      }

      // 4. Cost check (friendly personalities free; neutral/antipatico may require cost unless high-rep discount applies)
      Item costItem = profile.resolveCostItem();
      int costCount = profile.helpCostCount();
      if (profile.personality() == HabitantPersonality.NEUTRAL && rep >= 35
         && (profile.helpType() == HabitantHelpType.REPAIR_MAINHAND || profile.helpType() == HabitantHelpType.CARTOGRAPHER_NAV)) {
         costCount = 0;
      }
      if (costItem != null && costCount > 0) {
         if (!NpcQuestManager.consumeItem(player.getInventory(), costItem, costCount)) {
            return DialogueActionResult.message(
               "«Necesitas " + costCount + "x " + costItem.getDescription().getString() + " para cubrir los materiales, {player}.»"
            );
         }
      }

      // 5. Execute specific profession mechanic
      String extraInfo = applyProfessionEffect(ctx, hab, profile);

      // 6. Apply cooldown and gentle reputation reward
      hab.setHelpCooldown(player.getUUID(), now + profile.helpCooldownTicks());
      if (profile.helpType() != HabitantHelpType.PRESS_INTEL) {
         DialogueActions.modifyReputation(3).execute(ctx);
      }

      String response = profile.helpSuccessText();
      if (profile.personality() == HabitantPersonality.AMIGABLE && (ctx.playerLowHealth() || ctx.raceActive())) {
         response = response + " «¡Cuídate en esta etapa, la aldea te apoya!»";
      }
      if (!extraInfo.isEmpty()) {
         response = response + " " + extraInfo;
      }
      return DialogueActionResult.message(response);
   }

   private static String applyProfessionEffect(DialogueContext ctx, HabitantEntity hab, HabitantLoreProfile profile) {
      ServerPlayer player = ctx.player();
      ServerLevel level = ctx.level();

      switch (profile.helpType()) {
         case HEAL_HORSE -> {
            AbstractHorse horse = findNearestHorse(level, player);
            if (horse != null) {
               horse.heal(12.0F);
               horse.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 240, 1));
               horse.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 500, 0));
               level.sendParticles(ParticleTypes.HEART, horse.getX(), horse.getY() + 1.2, horse.getZ(), 10, 0.4, 0.4, 0.4, 0.02);
               level.playSound(null, horse.getX(), horse.getY(), horse.getZ(), SoundEvents.HORSE_EAT, SoundSource.NEUTRAL, 0.9F, 1.05F);
            }
         }
         case FEED_PLAYER -> {
            player.getFoodData().eat(8, 0.7F);
            NpcQuestManager.giveItem(player, new ItemStack(Items.BREAD, 3));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.7F, 1.0F);
         }
         case WATER_AND_HEAT_RESIST -> {
            ItemStack waterBottle = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER);
            NpcQuestManager.giveItem(player, waterBottle);
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 900, 0));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 0));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.NEUTRAL, 0.8F, 1.15F);
         }
         case HEAL_AND_CLEANSE -> {
            player.heal(10.0F);
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WEAKNESS);
            player.removeEffect(MobEffects.WITHER);
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            player.removeEffect(MobEffects.HUNGER);
            player.removeEffect(MobEffects.DIG_SLOWDOWN);
            level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.2, player.getZ(), 10, 0.4, 0.4, 0.4, 0.02);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.2F);
         }
         case REST_AND_TEA -> {
            NpcQuestManager.giveItem(player, new ItemStack(ModItems.HERBAL_TEA.get(), 1));
            player.getFoodData().eat(4, 0.5F);
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.75F, 1.1F);
         }
         case MORALE_SONG -> {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 900, 0));
            player.addEffect(new MobEffectInstance(MobEffects.JUMP, 900, 0));
            AbstractHorse horse = findNearestHorse(level, player);
            if (horse != null) {
               horse.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0));
            }
            level.sendParticles(ParticleTypes.NOTE, hab.getX(), hab.getY() + 2.0, hab.getZ(), 8, 0.45, 0.3, 0.45, 0.05);
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 1.1F, 1.15F);
         }
         case RACE_SCOUT_REPORT -> {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 500, 0));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.8F, 1.1F);
            return "«" + SbrRaceManager.getNextCheckpointReport(player) + "»";
         }
         case REPAIR_MAINHAND -> {
            ItemStack held = player.getMainHandItem();
            int repair = Math.max(45, (int)(held.getMaxDamage() * 0.35F));
            held.setDamageValue(Math.max(0, held.getDamageValue() - repair));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.75F, 1.15F);
            level.sendParticles(ParticleTypes.CRIT, hab.getX(), hab.getY() + 1.3, hab.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
         }
         case CARTOGRAPHER_NAV -> {
            Item navItem = hab.getRandom().nextBoolean() ? Items.COMPASS : Items.MAP;
            NpcQuestManager.giveItem(player, new ItemStack(navItem, 1));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.NEUTRAL, 0.85F, 1.0F);
            return "«" + SbrRaceManager.getNextCheckpointReport(player) + "»";
         }
         case PRESS_INTEL -> {
            DialogueActions.modifyReputation(4).execute(ctx);
            NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 1));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 0.85F, 1.05F);
            return "«" + SbrRaceManager.getNextCheckpointReport(player) + "»";
         }
         case SUPPLY_SWAP_ARROWS -> {
            NpcQuestManager.giveItem(player, new ItemStack(Items.ARROW, 12));
            NpcQuestManager.giveItem(player, new ItemStack(Items.APPLE, 2));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.9F, 1.05F);
         }
         case BET_LUCK_PAYOUT -> {
            boolean won = hab.getRandom().nextFloat() < 0.55F;
            if (won) {
               NpcQuestManager.giveItem(player, new ItemStack(Items.EMERALD, 2));
               player.addEffect(new MobEffectInstance(MobEffects.LUCK, 1200, 0));
               level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.75F, 1.25F);
               return "«¡Ganaste la cuota! Toma 2 Esmeraldas y buena fortuna.»";
            } else {
               NpcQuestManager.giveItem(player, new ItemStack(Items.GOLDEN_CARROT, 1));
               level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.9F, 0.95F);
               return "«Por poco... quédate una Zanahoria Dorada de consolación.»";
            }
         }
         case CARPENTER_WOOD -> {
            NpcQuestManager.giveItem(player, new ItemStack(Items.OAK_PLANKS, 16));
            NpcQuestManager.giveItem(player, new ItemStack(Items.TORCH, 8));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.WOOD_PLACE, SoundSource.NEUTRAL, 0.9F, 1.0F);
         }
         case MINER_ORE -> {
            NpcQuestManager.giveItem(player, new ItemStack(Items.COAL, 8));
            NpcQuestManager.giveItem(player, new ItemStack(Items.IRON_INGOT, 3));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.STONE_BREAK, SoundSource.NEUTRAL, 0.85F, 1.0F);
         }
         case COMBAT_DRILL_BUFF -> {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 900, 0));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 900, 0));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.5F, 1.25F);
         }
         case BANDIT_ESCORT_ASSIST -> {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 700, 0));
            NpcQuestManager.giveItem(player, new ItemStack(Items.ARROW, 4));
            LivingEntity threat = findNearbyThreat(level, hab);
            if (threat != null) {
               hab.setTarget(threat);
               return "«Hay un enemigo merodeando cerca; voy a encargarme de él ahora mismo.»";
            }
            hab.setTemporaryFollow(player.getUUID(), 600);
            return "«Te cubriré las espaldas durante medio minuto por la aldea.»";
         }
         case HORSE_FEED_PACK -> {
            NpcQuestManager.giveItem(player, new ItemStack(Items.GOLDEN_CARROT, 3));
            NpcQuestManager.giveItem(player, new ItemStack(Items.WHEAT, 4));
            AbstractHorse horse = findNearestHorse(level, player);
            if (horse != null) {
               horse.heal(8.0F);
               horse.addEffect(new MobEffectInstance(MobEffects.JUMP, 600, 0));
               level.sendParticles(ParticleTypes.HEART, horse.getX(), horse.getY() + 1.2, horse.getZ(), 6, 0.35, 0.35, 0.35, 0.02);
            }
         }
         case PROSPECTOR_GOLD -> {
            NpcQuestManager.giveItem(player, new ItemStack(Items.GOLD_INGOT, 3));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.1F);
         }
         case NIGHT_WATCH_BUFF -> {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1800, 0));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 900, 0));
            NpcQuestManager.giveItem(player, new ItemStack(Items.TORCH, 8));
            level.playSound(null, hab.getX(), hab.getY(), hab.getZ(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.NEUTRAL, 0.8F, 1.1F);
         }
         case APOTHECARY_TONIC -> {
            player.heal(8.0F);
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WEAKNESS);
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 0));
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 0));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.8F, 1.1F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.4, 0.4, 0.4, 0.02);
         }
      }
      return "";
   }

   @Nullable
   private static AbstractHorse findNearestHorse(ServerLevel level, ServerPlayer player) {
      if (player.getVehicle() instanceof AbstractHorse mounted && mounted.isAlive()) {
         return mounted;
      }
      List<AbstractHorse> horses = level.getEntitiesOfClass(
         AbstractHorse.class,
         player.getBoundingBox().inflate(16.0),
         h -> h != null && h.isAlive() && h.isTamed()
      );
      AbstractHorse best = null;
      double bestScore = Double.MAX_VALUE;
      for (AbstractHorse horse : horses) {
         double distSq = horse.distanceToSqr(player);
         boolean isOwner = player.getUUID().equals(horse.getOwnerUUID());
         double weighted = isOwner ? distSq * 0.25 : distSq;
         if (weighted < bestScore) {
            bestScore = weighted;
            best = horse;
         }
      }
      return best;
   }

   @Nullable
   private static LivingEntity findNearbyThreat(ServerLevel level, HabitantEntity hab) {
      List<LivingEntity> list = level.getEntitiesOfClass(
         LivingEntity.class,
         hab.getBoundingBox().inflate(18.0),
         target -> target != null && target.isAlive()
            && (target instanceof Monster || (target instanceof HumanStandUserEntity u && u.isSbrHunter()))
      );
      LivingEntity nearest = null;
      double bestDist = Double.MAX_VALUE;
      for (LivingEntity cand : list) {
         double d = hab.distanceToSqr(cand);
         if (d < bestDist) {
            bestDist = d;
            nearest = cand;
         }
      }
      return nearest;
   }
}
