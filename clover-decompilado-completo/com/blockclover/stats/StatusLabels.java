package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.squad.Squads;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.TabListNameFormat;
import org.jspecify.annotations.Nullable;

public final class StatusLabels {
   public static final Resource FONT = new Resource(BlockClover.id("status_label"));
   private static final String SPACE = " ";
   public static final String KEY_PREFIX = "blockclover.status_label.";
   private static final Style PLAIN = Style.EMPTY
      .withColor(ChatFormatting.WHITE)
      .withoutShadow()
      .withBold(false)
      .withItalic(false)
      .withUnderlined(false)
      .withStrikethrough(false)
      .withObfuscated(false);

   private StatusLabels() {
   }

   public static void register() {
      TabListStatuses.register();
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StatusLabels::onNameFormat);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StatusLabels::onTabListNameFormat);
      NeoForge.EVENT_BUS.addListener(e -> refresh(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> refresh(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> refresh(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> refresh(e.getTarget()));
   }

   public static String id(Player player) {
      return (String)player.getData(CloverAttachments.STATUS_LABEL);
   }

   static String squad(Player player) {
      return Squads.squad(player);
   }

   public static void refresh(Entity entity) {
      if (entity instanceof ServerPlayer player) {
         TabListStatuses.syncIfChanged(player);
         String next = StatusLabelRules.label(CloverStats.table(), CloverStats.stats(player), squad(player));
         if (!next.equals(id(player))) {
            player.setData(CloverAttachments.STATUS_LABEL, next);
            player.refreshDisplayName();
            player.refreshTabListName();
         }
      }
   }

   @Nullable
   public static MutableComponent prefix(String id) {
      return StatusLabelRules.codePoint(id) < 0
         ? null
         : Component.empty()
            .append(Component.translatableWithFallback("blockclover.status_label." + id, "[" + StatusLabelRules.word(id) + "]").setStyle(PLAIN))
            .append(Component.literal(" ").setStyle(PLAIN));
   }

   @Nullable
   public static Component glyph(String id) {
      int cp = StatusLabelRules.codePoint(id);
      return cp < 0 ? null : Component.literal(Character.toString(cp)).setStyle(PLAIN.withFont(FONT));
   }

   static Component formatName(String id, Component name) {
      if (id.equals(StatusLabelText.leadingId(name))) {
         return name;
      } else {
         MutableComponent prefix = prefix(id);
         Component clean = strip(name);
         return (Component)(prefix == null ? clean : prefix.append(clean));
      }
   }

   private static void onNameFormat(NameFormat event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         event.setDisplayname(formatName(id(player), event.getDisplayname()));
      }
   }

   private static void onTabListNameFormat(TabListNameFormat event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         String id = id(player);
         Component name = event.getDisplayName();
         if (name == null && id.isEmpty()) {
            return;
         }

         if (name == null) {
            name = PlayerTeam.formatNameForTeam(player.getTeam(), player.getName());
         }

         event.setDisplayName(formatName(id, name));
      }
   }

   public static Component strip(Component component) {
      return StatusLabelText.render(component, null, "");
   }
}
