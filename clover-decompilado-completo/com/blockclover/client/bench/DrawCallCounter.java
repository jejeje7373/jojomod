package com.blockclover.client.bench;

public final class DrawCallCounter {
   private static int calls;
   private static int binds;

   private DrawCallCounter() {
   }

   public static void increment() {
      calls++;
   }

   public static int total() {
      return calls;
   }

   public static void bind() {
      binds++;
   }

   public static int binds() {
      return binds;
   }
}
