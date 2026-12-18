package com.blockclover.mixin;

import com.blockclover.client.stats.ClientLabelNames;
import com.blockclover.client.stats.ClientStatusLabels;
import com.blockclover.client.ui.hud.TabListBoundsProvider;
import com.blockclover.client.ui.hud.TabListOverlapRules;
import com.blockclover.stats.StatusLabelText;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PlayerTabOverlay.class})
public abstract class StatusLabelTabMixin implements TabListBoundsProvider {
   @Shadow
   @Final
   private Minecraft minecraft;
   @Shadow
   @Nullable
   private Component header;
   @Shadow
   @Nullable
   private Component footer;

   @Shadow
   protected abstract List<PlayerInfo> getPlayerInfos();

   @Shadow
   public abstract Component getNameForDisplay(PlayerInfo var1);

   @ModifyArg(
      method = {"getNameForDisplay"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;decorateName(Lnet/minecraft/client/multiplayer/PlayerInfo;Lnet/minecraft/network/chat/MutableComponent;)Lnet/minecraft/network/chat/Component;"
      ),
      index = 1
   )
   private MutableComponent blockclover$statusName(MutableComponent name, @Local(argsOnly = true) PlayerInfo player) {
      return ClientLabelNames.tab(player, name);
   }

   @Inject(
      method = {"extractRenderState"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Options;getBackgroundColor(I)I"
      )}
   )
   private void blockclover$fitScoreColumn(
      CallbackInfo ci,
      @Local(name = {"maxNameWidth"}) LocalIntRef maxNameWidth,
      @Local(name = {"slotWidth"}) int slotWidth,
      @Local(name = {"widthForScore"}) int scoreWidth,
      @Local(name = {"showHead"}) boolean showHead,
      @Local(name = {"playerInfos"}) List<PlayerInfo> players
   ) {
      int available = TabListOverlapRules.availableTabNameWidth(slotWidth, showHead, scoreWidth);
      if (scoreWidth != 0 && maxNameWidth.get() > available && ClientStatusLabels.enabled()) {
         for (PlayerInfo player : players) {
            Component name = player.getTabListDisplayName();
            if (StatusLabelText.leadingId(name) != null) {
               maxNameWidth.set(Math.max(0, available));
               return;
            }
         }
      }
   }

   @ModifyArg(
      method = {"extractRenderState"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
      ),
      index = 1
   )
   private Component blockclover$fitStatusLabel(
      Component name, @Local(name = {"slotWidth"}) int slotWidth, @Local(name = {"showHead"}) boolean showHead, @Local(name = {"widthForScore"}) int scoreWidth
   ) {
      return ClientStatusLabels.fitTabName(name, slotWidth, showHead, scoreWidth, this.minecraft.font);
   }

   @Nullable
   @Override
   public TabListOverlapRules.RectPx blockclover$tabListBoundsPx(int guiWidth, int guiScale) {
      if (this.minecraft.level != null && this.minecraft.player != null && this.minecraft.getConnection() != null) {
         List<PlayerInfo> players = this.getPlayerInfos();
         if (players.isEmpty()) {
            return null;
         } else {
            Scoreboard scoreboard = this.minecraft.level.getScoreboard();
            Objective objective = scoreboard.getDisplayObjective(DisplaySlot.LIST);
            int spaceWidth = this.minecraft.font.width(" ");
            int maxNameWidth = 0;
            int maxScoreWidth = 0;

            for (PlayerInfo info : players) {
               maxNameWidth = Math.max(maxNameWidth, this.minecraft.font.width(this.getNameForDisplay(info)));
               if (objective != null && objective.getRenderType() != RenderType.HEARTS) {
                  ReadOnlyScoreInfo score = scoreboard.getPlayerScoreInfo(ScoreHolder.fromGameProfile(info.getProfile()), objective);
                  if (score != null) {
                     NumberFormat format = objective.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT);
                     int formattedWidth = this.minecraft.font.width(score.formatValue(format));
                     if (formattedWidth > 0) {
                        maxScoreWidth = Math.max(maxScoreWidth, spaceWidth + formattedWidth);
                     }
                  }
               }
            }

            int scoreWidth = objective == null ? 0 : (objective.getRenderType() == RenderType.HEARTS ? 90 : maxScoreWidth);
            boolean showHead = this.minecraft.getConnection().onlineMode();
            int headerLines = 0;
            int maxHeaderWidth = 0;
            if (this.header != null) {
               List<FormattedCharSequence> lines = this.minecraft.font.split(this.header, Math.max(1, guiWidth - 50));
               headerLines = lines.size();

               for (FormattedCharSequence line : lines) {
                  maxHeaderWidth = Math.max(maxHeaderWidth, this.minecraft.font.width(line));
               }
            }

            int footerLines = 0;
            int maxFooterWidth = 0;
            if (this.footer != null) {
               List<FormattedCharSequence> lines = this.minecraft.font.split(this.footer, Math.max(1, guiWidth - 50));
               footerLines = lines.size();

               for (FormattedCharSequence line : lines) {
                  maxFooterWidth = Math.max(maxFooterWidth, this.minecraft.font.width(line));
               }
            }

            return TabListOverlapRules.tabListBoundsPx(
               guiWidth, guiScale, players.size(), showHead, maxNameWidth, scoreWidth, headerLines, maxHeaderWidth, footerLines, maxFooterWidth
            );
         }
      } else {
         return null;
      }
   }

   @Nullable
   @Override
   public Component blockclover$tabHeader() {
      return this.header;
   }

   @Nullable
   @Override
   public Component blockclover$tabFooter() {
      return this.footer;
   }
}
