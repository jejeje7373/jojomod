package com.blockclover.client.worldevent;

import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.worldevent.EventPropMark;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector4f;

public final class EventPropMarks {
   private static final int SIZE = 16;
   private static final CloverUiTexture ATLAS = new CloverUiTexture("event_prop_marks");
   private static final Set<DrillProp> TRACKED = new HashSet<>();
   private static final List<DrillProp> VISIBLE = new ArrayList<>();
   private static final Vector4f CLIP = new Vector4f();
   private static final double[] X = new double[24];
   private static final double[] Y = new double[24];
   private static final BlockPos[] AT = new BlockPos[24];
   private static int drawn;
   private static EventPropMark last = EventPropMark.NONE;

   private EventPropMarks() {
   }

   public static int drawn() {
      return drawn;
   }

   public static EventPropMark lastDrawn() {
      return last;
   }

   static void register() {
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (e.getLevel().isClientSide()
                  && e.getEntity() instanceof DrillProp prop
                  && (prop.kind() == DrillProp.Kind.SCOUT_MAP || prop.kind() == DrillProp.Kind.GRAIN_SACK)) {
                  TRACKED.add(prop);
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide() && e.getEntity() instanceof DrillProp prop) {
            TRACKED.remove(prop);
            VISIBLE.remove(prop);
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         TRACKED.clear();
         VISIBLE.clear();
         reset();
      });
      NeoForge.EVENT_BUS
         .addListener(
            Post.class,
            e -> {
               VISIBLE.clear();
               if (!TRACKED.isEmpty() && !FieldDispatchHud.current().kind().isEmpty()) {
                  LocalPlayer player = Minecraft.getInstance().player;
                  if (player != null) {
                     for (DrillProp prop : TRACKED) {
                        if (prop.eventMark() != EventPropMark.NONE
                           && !prop.isRemoved()
                           && prop.level() == player.level()
                           && player.distanceToSqr(prop) <= 576.0
                           && prop.visibleFrom(player)) {
                           VISIBLE.add(prop);
                        }
                     }
                  }
               }
            }
         );
   }

   static void reset() {
      drawn = 0;
      last = EventPropMark.NONE;
   }

   static boolean replaces(BlockPos group) {
      for (int i = 0; i < drawn; i++) {
         if (AT[i].distSqr(group) <= 64.0) {
            return true;
         }
      }

      return false;
   }

   static boolean overlaps(double x, double y) {
      for (int i = 0; i < drawn; i++) {
         if (Math.abs(X[i] - x) < 16.0 && Math.abs(Y[i] - y) < 16.0) {
            return true;
         }
      }

      return false;
   }

   static void draw(GuiGraphicsExtractor g, CloverTexelFrame f, float partial, int noticeRight, int noticeBottom) {
      for (DrillProp prop : VISIBLE) {
         if (drawn >= AT.length) {
            break;
         }

         double x = Mth.lerp(partial, prop.xo, prop.getX());
         double y = Mth.lerp(partial, prop.yo, prop.getY()) + prop.getBbHeight() + 0.42;
         double z = Mth.lerp(partial, prop.zo, prop.getZ());
         if (QuestHud.worldToClip(x, y, z, CLIP) && !(CLIP.w <= 0.05F)) {
            double u = (0.5 + 0.5 * CLIP.x / CLIP.w) * f.width() / f.t();
            double v = (0.5 - 0.5 * CLIP.y / CLIP.w) * f.height() / f.t() - 24.0;
            if (!(u < 8.0)
               && !(v < 8.0)
               && !(u > f.cols() - 8)
               && !(v > f.rows() - 32)
               && (!(u < noticeRight + 8) || !(v < noticeBottom + 8))
               && !QuestHud.overlapsGuide(u, v)
               && !overlaps(u, v)) {
               EventPropMark mark = prop.eventMark();
               if (mark != EventPropMark.NONE) {
                  if (ATLAS.id() == null) {
                     ATLAS.upload(EventPropPaint.atlas());
                  }

                  f.push(g.pose(), (int)Math.round((u - 8.0) * f.t()), (int)Math.round((v - 8.0) * f.t()));
                  ATLAS.draw(g, 0, 0, mark.ordinal() * 16, 0, 16, 16, -1);
                  g.pose().popMatrix();
                  AT[drawn] = prop.blockPosition();
                  X[drawn] = u;
                  Y[drawn] = v;
                  drawn++;
                  last = mark;
               }
            }
         }
      }
   }
}
