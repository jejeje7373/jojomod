package net.arna.jcraft.common.util;

@FunctionalInterface
public interface TriConsumer<A, B, C> {
   void accept(A var1, B var2, C var3);
}
