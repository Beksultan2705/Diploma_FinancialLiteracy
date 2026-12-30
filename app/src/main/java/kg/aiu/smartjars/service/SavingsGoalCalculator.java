package kg.aiu.smartjars.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Savings-goal runway with exact monthly compounding:
 * target(T) = P0 * (1 + annualRate)^(T / 12), saved(T) = S0 + c * T.
 */
public final class SavingsGoalCalculator {

    /** Kyrgyzstan, annual CPI inflation 2025: World Bank WDI, FP.CPI.TOTL.ZG, updated 2026-12-16. */
    public static final double ANNUAL_CPI_RATE = 0.0821496;

    public static final int MAX_MONTHS = 60;

    private SavingsGoalCalculator() {}

    public static final class Projection {
        /** Values at months 0..months. */
        public final List<Double> saved = new ArrayList<>();
        public final List<Double> target = new ArrayList<>();
        public int months;

        public double finalSaved() {
            return saved.get(months);
        }

        public double finalTarget() {
            return target.get(months);
        }
    }

    public static Projection project(double startSaved, double basePrice,
                                     double monthlyDeposit, double annualRate) {
        Projection p = new Projection();
        p.saved.add(startSaved);
        p.target.add(basePrice);

        while (p.finalSaved() < p.finalTarget() && p.months < MAX_MONTHS) {
            int t = p.months + 1;
            p.saved.add(startSaved + monthlyDeposit * t);
            p.target.add(basePrice * Math.pow(1.0 + annualRate, t / 12.0));
            p.months = t;
        }
        return p;
    }
}
