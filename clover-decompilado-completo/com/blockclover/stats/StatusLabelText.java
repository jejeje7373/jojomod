package com.blockclover.stats;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.HoverEvent.EntityTooltipInfo;
import net.minecraft.network.chat.HoverEvent.ShowEntity;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.jspecify.annotations.Nullable;

public final class StatusLabelText {
   private static final int MAX_DEPTH = 32;
   private static final int MAX_PARTS = 2048;
   @Nullable
   private final Component sender;
   private final String expected;
   private int remaining = 2048;
   private boolean shown;

   private StatusLabelText(@Nullable Component sender, String expected) {
      this.sender = sender;
      this.expected = expected;
   }

   public static Component render(Component message, @Nullable Component sender, String expected) {
      return new StatusLabelText(sender, expected).visit(message, 0, false, false, true);
   }

   @Nullable
   public static String leadingId(@Nullable Component name) {
      return name != null && prefixShape(name) ? markerId((Component)name.getSiblings().getFirst()) : null;
   }

   public static boolean hasRenderedPrefix(Component name) {
      return prefixShape(name) && glyphLiteral((Component)name.getSiblings().getFirst());
   }

   private static boolean prefixShape(Component node) {
      List<Component> children = node.getSiblings();
      return node.getContents() instanceof PlainTextContents plain
         && plain.text().isEmpty()
         && children.size() >= 2
         && children.get(1).getContents() instanceof PlainTextContents space
         && " ".equals(space.text())
         && children.get(1).getSiblings().isEmpty();
   }

   @Nullable
   private static String markerId(Component node) {
      if (node.getContents() instanceof TranslatableContents t) {
         String key = t.getKey();
         if (key.startsWith("blockclover.status_label.") && key.length() <= "blockclover.status_label.".length() + 24) {
            String id = key.substring("blockclover.status_label.".length());
            return StatusLabelRules.IDS.contains(id) ? id : null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static boolean glyphLiteral(Component node) {
      if (StatusLabels.FONT.equals(node.getStyle().getFont()) && node.getContents() instanceof PlainTextContents text && text.text().length() == 1) {
         int code = text.text().charAt(0);
         return code >= 57344 && code < 57344 + StatusLabelRules.IDS.size();
      } else {
         return false;
      }
   }

   private Component visit(Component node, int depth, boolean inName, boolean badge, boolean allowSender) {
      if (--this.remaining >= 0 && depth <= 32) {
         inName |= allowSender && node == this.sender;
         Style style = this.cleanStyle(node.getStyle(), depth);
         String marker = markerId(node);
         ComponentContents contents = node.getContents();
         if (marker != null || glyphLiteral(node)) {
            contents = PlainTextContents.EMPTY;
         } else if (contents instanceof TranslatableContents translation) {
            Object[] args = translation.getArgs();
            if (args.length > this.remaining) {
               return Component.literal("…");
            }

            Object[] changed = null;

            for (int i = 0; i < args.length; i++) {
               if (this.remaining <= 0) {
                  return Component.literal("…");
               }

               if (args[i] instanceof Component arg) {
                  Component var25 = this.visit(arg, depth + 1, inName, false, allowSender);
                  if (arg != var25) {
                     if (changed == null) {
                        changed = (Object[])args.clone();
                     }

                     changed[i] = var25;
                  }
               } else {
                  this.remaining--;
               }
            }

            if (changed != null) {
               contents = new TranslatableContents(translation.getKey(), translation.getFallback(), changed);
            }
         }

         MutableComponent result = contents == node.getContents() && style == node.getStyle() ? null : MutableComponent.create(contents).setStyle(style);
         if (badge && marker != null) {
            Component glyph = StatusLabels.glyph(marker);
            if (node.getSiblings().isEmpty()) {
               return glyph.copy().setStyle(glyph.getStyle().applyTo(style));
            }

            result.append(glyph);
         }

         List<Component> children = node.getSiblings();
         boolean pair = prefixShape(node) && (markerId(children.getFirst()) != null || glyphLiteral(children.getFirst()));
         boolean usePrefix = inName && pair && !this.shown && this.expected.equals(markerId(children.getFirst()));
         boolean omitSpacer = pair && !usePrefix && children.getFirst().getSiblings().isEmpty();
         if (usePrefix) {
            this.shown = true;
         }

         for (int i = 0; i < children.size(); i++) {
            Component child = children.get(i);
            boolean truncated = this.remaining <= 0;
            Component output = (Component)(truncated
               ? Component.literal("…")
               : (i == 1 && omitSpacer ? null : this.visit(child, depth + 1, inName, i == 0 && usePrefix, allowSender)));
            if (result == null && output != child) {
               result = MutableComponent.create(contents).setStyle(style);
               result.getSiblings().addAll(children.subList(0, i));
            }

            if (result != null && output != null) {
               result.append(output);
            }

            if (truncated) {
               break;
            }
         }

         return (Component)(result == null ? node : result);
      } else {
         return Component.literal("…");
      }
   }

   private Style cleanStyle(Style style, int depth) {
      if (StatusLabels.FONT.equals(style.getFont())) {
         style = style.withFont(null);
      }

      HoverEvent hover = style.getHoverEvent();
      if (hover instanceof ShowText text) {
         Component clean = this.visit(text.value(), depth + 1, false, false, false);
         if (clean != text.value()) {
            return style.withHoverEvent(null).withHoverEvent(new ShowText(clean));
         }
      } else if (hover instanceof ShowEntity entity && entity.entity().name.isPresent()) {
         EntityTooltipInfo info = entity.entity();
         Component name = (Component)info.name.get();
         Component clean = this.visit(name, depth + 1, false, false, false);
         if (clean != name) {
            return style.withHoverEvent(null).withHoverEvent(new ShowEntity(new EntityTooltipInfo(info.type, info.uuid, clean)));
         }
      }

      return style;
   }
}
