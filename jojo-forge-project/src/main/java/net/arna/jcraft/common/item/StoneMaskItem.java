package net.arna.jcraft.common.item;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.Client;
import dev.architectury.platform.Platform;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ArmorItem.Type;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class StoneMaskItem extends ArmorItem {
   protected static final AzCommand DORMANT_CMD = AzCommand.create("base_controller", "animation.stone_mask.dormant", AzPlayBehaviors.LOOP);
   protected static final AzCommand CLENCH_CMD = AzCommand.create("base_controller", "animation.stone_mask.clench", AzPlayBehaviors.PLAY_ONCE);
   protected static final int CLENCH_DURATION = 100;
   protected static final Int2IntMap CLENCH = new Int2IntOpenHashMap();

   public StoneMaskItem(ArmorMaterial materialIn, Type slot, Properties builder) {
      super(materialIn, slot, builder);
   }

   public void inventoryTick(@NotNull ItemStack stack, @NotNull Level level, @NotNull Entity entity, int slot, boolean selected) {
   }

   public void appendHoverText(@NotNull ItemStack stack, @Nullable Level world, List<Component> tooltip, @NotNull TooltipFlag context) {
      tooltip.add(Component.translatable("jcraft.stonemask.desc"));
      super.appendHoverText(stack, world, tooltip, context);
   }

   static {
      if (Platform.getEnv() == Dist.CLIENT) {
         ClientTickEvent.CLIENT_POST.register((Client)client -> {
            IntSet toRemove = new IntOpenHashSet();
            IntIterator var2 = CLENCH.keySet().iterator();

            while (var2.hasNext()) {
               int i = (Integer)var2.next();
               int newTime = CLENCH.get(i) - 1;
               if (newTime <= 0) {
                  toRemove.add(i);
               } else {
                  CLENCH.put(i, newTime);
               }
            }

            toRemove.forEach(CLENCH::remove);
         });
      }
   }
}
