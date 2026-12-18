package com.blockclover.client.combat;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.render.CloverPipelineHealth;
import com.blockclover.client.ui.CloverSafeBars;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.BattleModeRules;
import com.blockclover.client.ui.battle.UnlockBarPaint;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.skilltree.SkillTreeNotices;
import com.blockclover.combat.BossBarRules;
import com.blockclover.combat.Combat;
import com.blockclover.combat.EnemyBarPayload;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

public final class BossBars {
   private static final Map<Integer, BossBars.Bar> ACTIVE = new LinkedHashMap<>();
   private static final List<BossBars.Shown> SHOWN = new ArrayList<>();
   private static long nextTexture;

   private BossBars() {
   }

   public static List<BossBars.Shown> shown() {
      return List.copyOf(SHOWN);
   }

   static boolean active(int entity) {
      return ACTIVE.containsKey(entity);
   }

   static void receive(EnemyBarPayload packet, long tick) {
      BossBars.Bar existing = ACTIVE.get(packet.entity());
      if (!packet.is(4) && BossBarRules.major(packet.kit())) {
         if (existing == null || !existing.kit.equals(packet.kit())) {
            remove(packet.entity());
            ACTIVE.put(packet.entity(), new BossBars.Bar(packet, tick));
         }
      } else {
         remove(packet.entity());
      }
   }

   static void remove(int id) {
      BossBars.Bar removed = ACTIVE.remove(id);
      if (removed != null) {
         removed.texture.dispose();
         SHOWN.removeIf(s -> s.entity == id);
      }
   }

   static void clear() {
      for (BossBars.Bar bar : ACTIVE.values()) {
         bar.texture.dispose();
      }

      ACTIVE.clear();
      SHOWN.clear();
   }

   private static int bottomInset(CloverTexelFrame frame) {
      int rows = frame.rows();
      int top;
      if (BattleMode.bookBar()) {
         top = BattleModeRules.barY(rows);
         UnlockBarPaint.Needs tag = BattleMode.needsShown();
         if (tag != null) {
            top += Math.min(0, 13 - UnlockBarPaint.size(tag)[1]);
         }
      } else if (BaseBar.shown()) {
         top = BattleModeRules.beltNoticeY(rows);
      } else {
         int guiHeight = Math.ceilDiv(frame.height(), frame.guiScale());
         top = BattleModeRules.noticeY(guiHeight, frame.guiScale(), frame.t());
      }

      return Math.max(rows - top, BindNotice.bottomInset());
   }

   static void render(GuiGraphicsExtractor gui, Minecraft mc, double now) {
      SHOWN.clear();
      if (!ACTIVE.isEmpty()) {
         if (mc.level != null && mc.player != null && !mc.player.isDeadOrDying() && !mc.player.isSpectator()) {
            CloverTexelFrame frame = CloverTexelFrame.of(mc.getWindow());
            boolean visible = !mc.gui.hud.isHidden()
               && !ClientCeremony.active()
               && !ClientRevchiCutscene.active()
               && !CloverHudLayers.covered()
               && !UnlockMoment.active()
               && !QuestHud.dialogueVisible();
            PartyFramesLayout.Rect quest = visible ? QuestHud.trackerRectTexels(frame) : null;
            int top = QuestHud.topNoticeBottomTexels();
            if (SkillTreeNotices.activeNotice() != null && mc.gui.screen() == null) {
               top = Math.max(14, top) + 6 + 56;
            }

            int bottom = bottomInset(frame);
            int stack = 0;
            Iterator<BossBars.Bar> it = ACTIVE.values().iterator();

            while (it.hasNext()) {
               BossBars.Bar bar = it.next();
               Entity entity = mc.level.getEntity(bar.id);
               if (entity != null || bar.bound != null || mc.level.getGameTime() - bar.opened >= 40L) {
                  if (entity instanceof LivingEntity boss
                     && boss.isAlive()
                     && !ClientFightGroups.hasGhost(bar.id)
                     && (bar.bound == null || bar.bound == boss)
                     && !bar.ended(boss)) {
                     if (bar.bound == null && bar.before > 0.0F) {
                        bar.motion.openAfterHit(now, bar.before, boss.getMaxHealth());
                     }

                     bar.bound = boss;
                     FighterPhase phase = FighterPhase.of(boss);
                     double[] marks = BossBarRules.thresholds(bar.kit, phase != null && phase.kit().equals(bar.kit) ? phase.index() : 0);
                     bar.motion.update(now, boss.getHealth(), boss.getMaxHealth(), marks.length);
                     if (visible) {
                        BossBarPaint.Rect box = BossBarPaint.rect(frame.cols(), frame.rows(), bottom, top, PartyFrames.rect(), quest, stack++);
                        if (box != null) {
                           int x = box.x() * frame.t();
                           int y = box.y() * frame.t();
                           if (!CloverHudLayers.tabListOverlaps(x, y, x + box.w() * frame.t(), y + box.h() * frame.t())) {
                              FighterStance stance = (FighterStance)boss.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
                              boolean open = "hage_trial_knight".equals(bar.kit) && stance != null && stance.act() == 4 && now * 20.0 < stance.punishUntil();
                              bar.draw(gui, frame, box, y, marks, open, now);
                           }
                        }
                     }
                  } else {
                     bar.texture.dispose();
                     it.remove();
                  }
               }
            }
         } else {
            clear();
         }
      }
   }

   private static void drawSolid(GuiGraphicsExtractor gui, CloverTexelSurface art) {
      for (int y = 0; y < art.h; y++) {
         int row = y * art.w;
         int x = 0;

         while (x < art.w) {
            int start = x;
            int colour = art.data[row + x++];

            while (x < art.w && art.data[row + x] == colour) {
               x++;
            }

            if (colour != 0) {
               gui.fill(start, y, x, y + 1, colour);
            }
         }
      }
   }

   private static final class Bar {
      final int id;
      final String kit;
      final long opened;
      final float before;
      final BossBarMotion motion = new BossBarMotion();
      final CloverUiTexture texture;
      @Nullable
      LivingEntity bound;
      @Nullable
      BossBars.Pixels painted;
      CloverTexelSurface art;
      String name;

      Bar(EnemyBarPayload packet, long opened) {
         this.id = packet.entity();
         this.kit = packet.kit();
         this.before = packet.before();
         this.opened = opened;
         this.texture = new CloverUiTexture("boss_bar_" + BossBars.nextTexture++);
      }

      boolean ended(LivingEntity entity) {
         FighterClaim claim = Combat.claimOf(entity);
         return claim.over() || claim.present() && !this.kit.equals(claim.kit());
      }

      void draw(GuiGraphicsExtractor gui, CloverTexelFrame frame, BossBarPaint.Rect box, int y, double[] marks, boolean open, double now) {
         double fill = this.motion.health();
         double chip = this.motion.chip(now);
         int pulse = this.motion.pulse(now);
         int len = BossBarPaint.trackWidth(box.w());
         BossBars.Pixels pixels = new BossBars.Pixels(
            box.w(), (int)Math.round(fill * len), (int)Math.round(chip * len), marks.length, pulse, open, Language.getInstance()
         );
         boolean changed = !pixels.equals(this.painted);
         if (changed) {
            if (this.art != null && this.art.w == box.w()) {
               Arrays.fill(this.art.data, 0);
            } else {
               this.art = new CloverTexelSurface(box.w(), box.h());
            }

            if (this.painted == null || pixels.language != this.painted.language) {
               this.name = Component.translatable(BossBarRules.nameKey(this.kit)).getString();
            }

            String guard = open ? Component.translatable("blockclover.combat.knight.guard_open").getString() : "";
            BossBarPaint.paint(this.art, this.name, fill, chip, marks, pulse, guard);
            this.painted = pixels;
         }

         if (!CloverPipelineHealth.preferSolidBars() && (changed || this.texture.id() == null)) {
            try {
               this.texture.upload(this.art);
            } catch (RuntimeException var21) {
               this.texture.retire();
               CloverPipelineHealth.markTexturePathFailed("major boss bar", var21);
            }
         }

         int x = box.x() * frame.t();
         frame.push(gui.pose(), x, y);

         try {
            if (!CloverSafeBars.blit(gui, this.texture.id(), 0, 0, this.art.w, this.art.h, 16777215, 1.0, false)) {
               BossBars.drawSolid(gui, this.art);
            }
         } finally {
            gui.pose().popMatrix();
         }

         BossBars.SHOWN
            .add(new BossBars.Shown(this.id, this.name, fill, chip, marks.length, pulse, open, x, y, this.art.w * frame.t(), this.art.h * frame.t()));
      }
   }

   private record Pixels(int width, int fill, int chip, int phase, int pulse, boolean guardOpen, Language language) {
   }

   public record Shown(int entity, String name, double health, double chip, int phase, int pulse, boolean guardOpen, int x, int y, int width, int height) {
   }
}
