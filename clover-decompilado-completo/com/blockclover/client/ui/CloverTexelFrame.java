package com.blockclover.client.ui;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.util.Util;
import net.minecraft.util.Util.OS;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

public record CloverTexelFrame(int width, int height, int guiScale, int t) {
   public static final int SHEET_W = 840;
   public static final int SHEET_H = 472;
   public static final int MONITOR_STEP_PX = 720;
   private static final long MONITOR_REFRESH_NS = 1000000000L;
   private static volatile int qaMonitorHeight;
   @Nullable
   private static volatile CloverTexelFrame.WindowMonitorCache liveCache;

   public static CloverTexelFrame menu(Window window) {
      return menu(window.getWidth(), window.getHeight(), window.getGuiScale());
   }

   public static CloverTexelFrame menu(int width, int height, int guiScale) {
      return new CloverTexelFrame(width, height, Math.max(1, guiScale), fitTexel(width, height, 840, 472));
   }

   public static CloverTexelFrame of(Window window) {
      return of(window, 840, 472);
   }

   public static CloverTexelFrame of(Window window, int surfaceW, int surfaceH) {
      return of(window.getWidth(), window.getHeight(), window.getGuiScale(), monitorHeight(window), surfaceW, surfaceH);
   }

   public static CloverTexelFrame of(int width, int height, int guiScale, int monitorHeight) {
      return of(width, height, guiScale, monitorHeight, 840, 472);
   }

   public static CloverTexelFrame of(int width, int height, int guiScale, int monitorHeight, int surfaceW, int surfaceH) {
      return new CloverTexelFrame(width, height, Math.max(1, guiScale), texelFor(width, height, monitorHeight, surfaceW, surfaceH));
   }

   public static CloverTexelFrame of(int width, int height, int guiScale) {
      return new CloverTexelFrame(width, height, Math.max(1, guiScale), texel(width, height));
   }

   public static int texel(Window window) {
      return texel(window.getWidth(), window.getHeight(), monitorHeight(window));
   }

   public static int texel(Window window, int surfaceW, int surfaceH) {
      return texelFor(window.getWidth(), window.getHeight(), monitorHeight(window), surfaceW, surfaceH);
   }

   public static int monitorTexel(int monitorHeight) {
      int clamped = Math.max(1, monitorHeight);
      return Math.max(1, (clamped + 360) / 720);
   }

   public static int fitTexel(int width, int height, int surfaceW, int surfaceH) {
      int safeW = Math.max(0, width);
      int safeH = Math.max(0, height);
      int fitW = surfaceW > 0 ? safeW / surfaceW : Integer.MAX_VALUE;
      int fitH = surfaceH > 0 ? safeH / surfaceH : Integer.MAX_VALUE;
      return Math.max(1, Math.min(fitW, fitH));
   }

   public static int texelFor(int width, int height, int monitorHeight, int surfaceW, int surfaceH) {
      int monH = monitorHeight > 0 ? monitorHeight : height;
      return Math.max(1, Math.min(monitorTexel(monH), fitTexel(width, height, surfaceW, surfaceH)));
   }

   public static int texel(int width, int height, int monitorHeight) {
      return texelFor(width, height, monitorHeight, 840, 472);
   }

   public static int texel(int width, int height) {
      return texel(width, height, fallbackMonitorHeight(width, height));
   }

   public static int monitorHeight(@Nullable Window window) {
      int qa = qaMonitorHeight;
      if (window == null) {
         return qa;
      } else {
         long handle = window.handle();
         int x = window.getX();
         int y = window.getY();
         int w = window.getWidth();
         int h = window.getHeight();
         int sw = window.getScreenWidth();
         int sh = window.getScreenHeight();
         boolean fs = window.isFullscreen();
         long now = System.nanoTime();
         CloverTexelFrame.WindowMonitorCache cached = liveCache;
         if (cached == null
            || cached.handle != handle
            || cached.x != x
            || cached.y != y
            || cached.width != w
            || cached.height != h
            || cached.screenWidth != sw
            || cached.screenHeight != sh
            || cached.fullscreen != fs
            || cached.qaHeight != qa
            || qa <= 0 && now - cached.checkedNanos >= 1000000000L) {
            int resolved = qa > 0 ? qa : queryMonitorHeight(window);
            liveCache = new CloverTexelFrame.WindowMonitorCache(handle, x, y, w, h, sw, sh, fs, qa, resolved, now);
            return resolved;
         } else {
            return cached.monitorHeight;
         }
      }
   }

   public static void syncWindow(@Nullable Window window) {
      if (window != null) {
         monitorHeight(window);
      }
   }

   public static void setQaMonitorHeight(int height) {
      qaMonitorHeight = Math.max(0, height);
      liveCache = null;
   }

   public static void clearQaMonitorHeight() {
      qaMonitorHeight = 0;
      liveCache = null;
   }

   public static int qaMonitorHeight() {
      return qaMonitorHeight;
   }

   private static int fallbackMonitorHeight(int width, int height) {
      int qa = qaMonitorHeight;
      if (qa > 0) {
         return qa;
      } else {
         CloverTexelFrame.WindowMonitorCache cached = liveCache;
         return cached != null && cached.width == width && cached.height == height && cached.monitorHeight > 0 ? cached.monitorHeight : height;
      }
   }

   private static int queryMonitorHeight(Window window) {
      int fallback = Math.max(1, window.getHeight());
      if (window.handle() == 0L) {
         return fallback;
      } else {
         int modeHeight = 0;
         Monitor monitor = window.findBestMonitor();
         if (monitor != null) {
            GLFWVidMode live = GLFW.glfwGetVideoMode(monitor.monitor());
            if (live != null && live.height() > 0) {
               modeHeight = live.height();
            } else if (monitor.currentMode() != null && monitor.currentMode().getHeight() > 0) {
               modeHeight = monitor.currentMode().getHeight();
            }
         }

         if (modeHeight <= 0) {
            long primary = GLFW.glfwGetPrimaryMonitor();
            if (primary != 0L) {
               GLFWVidMode live = GLFW.glfwGetVideoMode(primary);
               if (live != null && live.height() > 0) {
                  modeHeight = live.height();
               }
            }
         }

         if (modeHeight > 0) {
            if (Util.getPlatform() == OS.OSX) {
               int screenH = window.getScreenHeight();
               int fbH = window.getHeight();
               if (screenH > 0 && fbH > screenH) {
                  modeHeight = (int)Math.max((long)modeHeight, Math.round(modeHeight * ((double)fbH / screenH)));
               }
            }

            return modeHeight;
         } else {
            return fallback;
         }
      }
   }

   public int cols() {
      return this.width / this.t;
   }

   public int rows() {
      return this.height / this.t;
   }

   public int centreX(int texelsW) {
      return Math.floorDiv(this.width - texelsW * this.t, 2);
   }

   public int centreY(int texelsH) {
      return Math.floorDiv(this.height - texelsH * this.t, 2);
   }

   public void push(Matrix3x2fStack pose, int originX, int originY) {
      pose.pushMatrix();
      pose.scale(1.0F / this.guiScale);
      pose.translate(originX, originY);
      pose.scale(this.t);
   }

   public void probe(Matrix3x2fc pose, int[] out) {
      out[0] = Math.round(pose.m20() * this.guiScale);
      out[1] = Math.round(pose.m21() * this.guiScale);
      out[2] = Math.round(pose.m00() * this.guiScale);
   }

   public int mouseTexel(double guiMouse, int origin) {
      return (int)Math.floor((guiMouse * this.guiScale - origin) / this.t);
   }

   private record WindowMonitorCache(
      long handle,
      int x,
      int y,
      int width,
      int height,
      int screenWidth,
      int screenHeight,
      boolean fullscreen,
      int qaHeight,
      int monitorHeight,
      long checkedNanos
   ) {
   }
}
