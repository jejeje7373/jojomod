package com.blockclover.client.character;

import java.util.Arrays;

final class SkinMapIndex {
   static final int INITIAL_CAPACITY = 64;
   private int[] bones = new int[64];
   private float[] weights = new float[64];
   private int[] buckets = new int[128];
   private int size;
   private int recent = -1;

   void reset() {
      if (this.size != 0) {
         Arrays.fill(this.buckets, 0);
      }

      this.size = 0;
      this.recent = -1;
   }

   int size() {
      return this.size;
   }

   int referenceSlot(int bone, float weight) {
      for (int i = 0; i < this.size; i++) {
         if (this.bones[i] == bone && this.weights[i] == weight) {
            return i;
         }
      }

      if (this.size == this.bones.length) {
         this.grow();
      }

      this.bones[this.size] = bone;
      this.weights[this.size] = weight;
      return this.size++;
   }

   int slot(int bone, float weight) {
      if (this.recent >= 0 && this.bones[this.recent] == bone && this.weights[this.recent] == weight) {
         return this.recent;
      } else {
         int mask = this.buckets.length - 1;

         int bucket;
         int entry;
         for (bucket = hash(bone, weight) & mask; (entry = this.buckets[bucket]) != 0; bucket = bucket + 1 & mask) {
            int i = entry - 1;
            if (this.bones[i] == bone && this.weights[i] == weight) {
               return this.recent = i;
            }
         }

         if (this.size == this.bones.length) {
            this.grow();
            bucket = this.emptyBucket(bone, weight);
         }

         this.recent = this.size++;
         this.bones[this.recent] = bone;
         this.weights[this.recent] = weight;
         this.buckets[bucket] = this.recent + 1;
         return this.recent;
      }
   }

   private static int hash(int bone, float weight) {
      int h = (weight == 0.0F ? 0 : Float.floatToRawIntBits(weight)) ^ bone;
      h = (h ^ h >>> 16) * 2146121005;
      return h ^ h >>> 15;
   }

   private int emptyBucket(int bone, float weight) {
      int mask = this.buckets.length - 1;
      int bucket = hash(bone, weight) & mask;

      while (this.buckets[bucket] != 0) {
         bucket = bucket + 1 & mask;
      }

      return bucket;
   }

   private void grow() {
      this.bones = Arrays.copyOf(this.bones, 2 * this.size);
      this.weights = Arrays.copyOf(this.weights, 2 * this.size);
      this.buckets = new int[4 * this.size];

      for (int i = 0; i < this.size; i++) {
         this.buckets[this.emptyBucket(this.bones[i], this.weights[i])] = i + 1;
      }
   }
}
