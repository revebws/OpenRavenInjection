package io.github.raveninjection.client.runtime;

import java.util.Random;
import java.util.SplittableRandom;

public final class ArcadicClickTiming {
   private final Random random;
   private final Random phaseRandom = new Random();
   private final ArcadicClickTiming.TimingState timingState;
   private boolean burstActive;
   private int burstClickCount;
   private int burstLength;
   private boolean fastPhaseActive = true;
   private int fastPhaseClickCount;
   private int configuredFastPhaseLength;
   private int slowPhaseClickCount;
   private int slowPhaseLength;
   private long lastClickDelayMillis;

   public ArcadicClickTiming() {
      this(new Random(), 0L);
   }

   ArcadicClickTiming(Random random, long timingSeed) {
      this.random = random;
      this.timingState = new ArcadicClickTiming.TimingState(timingSeed);
   }

   public long nextDelay(int mode, int minimumCps, int maximumCps, long nowMillis) {
      int minimum = Math.max(1, Math.min(20, Math.min(minimumCps, maximumCps)));
      int maximum = Math.max(minimum, Math.min(20, Math.max(minimumCps, maximumCps)));
      int selected = maximum == minimum ? minimum : this.random.nextInt(maximum - minimum) + minimum + 1;
      if (mode == 0) {
         return this.lastClickDelayMillis = 1000 / selected;
      }

      if (mode == 1) {
         return this.calculateLegacyRandomizedDelay(selected);
      }

      this.timingState.configureCpsRange(minimum, maximum);
      return this.timingState.getNextDelayMillis(nowMillis);
   }

   public double nextReleaseFraction(long cycleMillis) {
      double delayScale = (100L - Math.min(cycleMillis, 99L) + 45L) / 100.0;
      return (30 + this.phaseRandom.nextInt() % 10 + 40.0 * delayScale) / 100.0;
   }

   public float nextJitterOffset() {
      return this.random.nextFloat() * 14.0F - 7.0F;
   }

   private long calculateLegacyRandomizedDelay(int selectedCps) {
      if (!this.burstActive) {
         this.lastClickDelayMillis = 1000 / selectedCps;
         if (this.random.nextInt(4) == 1) {
            this.burstActive = true;
            this.burstLength = 1 + this.random.nextInt(5);
         } else if (this.random.nextInt(10) != 1 && this.random.nextInt(10) == 1) {
            this.burstActive = true;
            this.burstLength = 5 + this.random.nextInt(10);
         }
      }

      if (this.burstActive && ++this.burstClickCount >= this.burstLength) {
         this.burstClickCount = 0;
         this.burstActive = false;
      }

      if (this.random.nextInt(48) % (this.fastPhaseActive ? 6 : 10) == 0 && !this.burstActive) {
         this.lastClickDelayMillis = this.lastClickDelayMillis + this.random.nextInt(45) + 40L;
      }

      if (this.fastPhaseActive) {
         if (++this.fastPhaseClickCount >= this.configuredFastPhaseLength) {
            this.slowPhaseLength = 75 + this.random.nextInt(125);
            this.fastPhaseActive = false;
            this.fastPhaseClickCount = 0;
         }

         long phaseDelay = this.random.nextInt(5) == 3 ? 50L : 25L;
         return this.lastClickDelayMillis + phaseDelay;
      } else {
         if (++this.slowPhaseClickCount >= this.slowPhaseLength) {
            this.fastPhaseActive = true;
            this.configuredFastPhaseLength = 7 + this.random.nextInt(8);
            this.slowPhaseClickCount = 0;
         }

         return this.lastClickDelayMillis;
      }
   }

   private static final class TimingState {
      private static final long MIN_DRIFT_INTERVAL_MILLIS = 1200L;
      private static final long MAX_DRIFT_INTERVAL_MILLIS = 3200L;
      private static final long MIN_TARGET_INTERVAL_MILLIS = 30000L;
      private static final long MAX_TARGET_INTERVAL_MILLIS = 90000L;
      private static final long IDLE_RESET_THRESHOLD_MILLIS = 1200L;
      private static final double MAX_FATIGUE = 0.4;
      private double currentCps;
      private long previousDelayMillis;
      private final long timingSalt;
      private double targetCps;
      private boolean initialized;
      private double targetOffset;
      private double pauseChanceOffset;
      private double repeatDelayChance = 0.06;
      private final SplittableRandom random;
      private double minimumCps;
      private double maximumCps;
      private long nextDriftTimestamp;
      private double fatigue;
      private int clicksSinceVariation;
      private int burstClicksRemaining;
      private long lastClickTimestamp;
      private long nextTargetTimestamp;

      TimingState(long seed) {
         long randomSeed = mixSeed(seed ^ -7046029254386353131L);
         this.random = new SplittableRandom(randomSeed);
         this.timingSalt = mixSeed(randomSeed + -3335678366873096957L);
      }

      private void scheduleTargetChange(long now) {
         this.nextTargetTimestamp = now + this.randomDuration(now, 30000L, 90000L);
      }

      private static double midpoint(double first, double second) {
         return (first + second) * 0.5;
      }

      private void scheduleDrift(long now) {
         this.nextDriftTimestamp = now + this.randomDuration(now, 1200L, 3200L);
      }

      private double sampleNormalDistribution() {
         double sampleSum = 0.0;

         for (int sampleIndex = 0; sampleIndex < 6; sampleIndex++) {
            sampleSum += this.random.nextDouble();
         }

         return (sampleSum - 3.0) * 1.22474487139;
      }

      private void initializeTiming(long now) {
         this.scheduleDrift(now);
         this.scheduleTargetChange(now);
         this.targetOffset = (this.random.nextDouble() * 2.0 - 1.0) * 0.75;
         this.targetCps = clamp(midpoint(this.minimumCps, this.maximumCps) + this.targetOffset, this.minimumCps, this.maximumCps);
      }

      private long randomDuration(long now, long minimumDuration, long maximumDuration) {
         long timeComponent = (now ^ this.timingSalt) & 65535L;
         long durationRange = maximumDuration - minimumDuration + 1L;
         return minimumDuration + (Math.abs((int)timeComponent) + this.random.nextInt((int)durationRange)) % durationRange;
      }

      private double sampleClickNoise() {
         double normalSample = this.sampleNormalDistribution();
         double variationRoll = this.random.nextDouble();
         if (variationRoll < 0.12) {
            return (this.random.nextDouble() - 0.5) * 3.0;
         } else {
            return variationRoll < 0.17 ? normalSample * (1.4 + this.random.nextDouble() * 0.6) : normalSample;
         }
      }

      private static long mixSeed(long seed) {
         seed = (seed ^ seed >>> 30) * -4658895280553007687L;
         seed = (seed ^ seed >>> 27) * -7723592293110705685L;
         return seed ^ seed >>> 31;
      }

      public void configureCpsRange(int minimumCps, int maximumCps) {
         double rawMinimumCps = Math.max(0, minimumCps);
         double rawMaximumCps = Math.max(rawMinimumCps, maximumCps);
         double scaledMinimumCps = rawMinimumCps * 1.5;
         double scaledMaximumCps = rawMaximumCps * 1.5;
         scaledMinimumCps = Math.max(0.5, scaledMinimumCps);
         scaledMaximumCps = Math.max(0.5, scaledMaximumCps);
         this.minimumCps = scaledMinimumCps;
         this.maximumCps = Math.max(scaledMinimumCps + 0.1, scaledMaximumCps);
         if (!this.initialized) {
            this.targetCps = midpoint(this.minimumCps, this.maximumCps);
            this.currentCps = clamp(this.targetCps + this.sampleNormalDistribution() * 0.25, this.minimumCps, this.maximumCps);
         }
      }

      private static double clamp(double value, double minimum, double maximum) {
         return Math.max(minimum, Math.min(maximum, value));
      }

      long getNextDelayMillis(long now) {
         if (!this.initialized) {
            this.initialized = true;
            this.initializeTiming(now);
            this.lastClickTimestamp = now;
         }

         long idleDuration = this.lastClickTimestamp == 0L ? 0L : now - this.lastClickTimestamp;
         if (idleDuration >= 1200L) {
            double recoveryAmount = Math.min(5000L, idleDuration) / 10.0;
            this.fatigue = Math.max(0.0, this.fatigue - 0.004 * recoveryAmount);
            this.burstClicksRemaining = this.random.nextDouble() < 0.7 ? 2 + this.random.nextInt(4) : 0;
            this.repeatDelayChance = 0.03 + this.random.nextDouble() * 0.06;
            this.pauseChanceOffset = this.random.nextDouble() * 0.04;
         }

         if (++this.clicksSinceVariation > 80 + this.random.nextInt(120)) {
            this.repeatDelayChance = 0.03 + this.random.nextDouble() * 0.06;
            this.pauseChanceOffset = this.random.nextDouble() * 0.04;
            this.clicksSinceVariation = 0;
         }

         if (now >= this.nextDriftTimestamp) {
            double drift = this.sampleNormalDistribution();
            this.currentCps = this.currentCps + (0.25 * (this.targetCps - this.currentCps) + 0.45 * drift);
            if (this.random.nextDouble() < 0.03) {
               this.currentCps = this.currentCps + (this.random.nextDouble() - 0.5) * 1.2;
            }

            this.currentCps = clamp(this.currentCps, this.minimumCps, this.maximumCps);
            this.scheduleDrift(now);
         }

         if (now >= this.nextTargetTimestamp) {
            this.targetOffset = (this.random.nextDouble() * 2.0 - 1.0) * 0.75;
            this.targetCps = clamp(midpoint(this.minimumCps, this.maximumCps) + this.targetOffset, this.minimumCps, this.maximumCps);
            this.scheduleTargetChange(now);
         }

         boolean isBurstClick = this.burstClicksRemaining > 0;
         double effectiveCps = this.currentCps;
         if (isBurstClick) {
            effectiveCps *= 1.0 + 0.05 * (0.4 + 0.8 * this.random.nextDouble());
            this.burstClicksRemaining--;
         }

         effectiveCps *= 1.0 - Math.min(0.4, this.fatigue);
         effectiveCps = clamp(effectiveCps, this.minimumCps, this.maximumCps);
         double baseDelay = 1000.0 / effectiveCps;
         double timingMultiplier = Math.exp(0.24 * this.sampleClickNoise());
         int maximumMicroJitter = 35 + (this.random.nextInt(11) - 5);
         double delayMillis = baseDelay * timingMultiplier + this.random.nextInt(Math.max(1, maximumMicroJitter) + 1);
         if (isBurstClick) {
            delayMillis += this.random.nextInt(15);
         }

         if (this.previousDelayMillis > 0L && this.random.nextDouble() < this.repeatDelayChance) {
            delayMillis = this.previousDelayMillis + this.random.nextInt(7) - 3L;
         }

         if (this.random.nextDouble() < 0.07) {
            delayMillis *= 0.7 + this.random.nextDouble() * 0.2;
         }

         double pauseChance = Math.min(0.04 + 0.12 * this.fatigue + this.pauseChanceOffset, 0.18);
         if (this.random.nextDouble() < pauseChance) {
            delayMillis += 50 + this.random.nextInt(101);
         }

         this.fatigue = Math.min(0.4, this.fatigue + 0.015);
         this.lastClickTimestamp = now;
         this.previousDelayMillis = (long)Math.max(1.0, Math.min(delayMillis, 2.147483647E9));
         return this.previousDelayMillis;
      }
   }
}
