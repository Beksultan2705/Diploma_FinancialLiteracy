package kg.aiu.smartjars.service;

import org.junit.Test;
import static org.junit.Assert.*;

/** Expected values: savings-goal table in the paper; rates: World Bank WDI, FP.CPI.TOTL.ZG. */
public class SavingsGoalCalculatorTest {

    private static final double MYS_2025 = 0.0138060872293691;
    private static final double KGZ_2024 = 0.0499760701207323;
    private static final double KGZ_2025 = 0.0821496013406325;
    private static final double KGZ_2022 = 0.139229093174175;

    private static void check(double price, double deposit, double rate, int months, double target) {
        SavingsGoalCalculator.Projection p = SavingsGoalCalculator.project(0, price, deposit, rate);
        assertEquals(months, p.months);
        assertEquals(target, p.finalTarget(), 0.5);
    }

    @Test
    public void testPaperTable() {
        double[] rates = {0.0, MYS_2025, KGZ_2024, KGZ_2025, KGZ_2022};
        int[][] months = {{4, 4, 4, 4, 4}, {12, 13, 13, 14, 14}, {30, 32, 35, 39, 54}};
        double[][] targets = {
                {15000, 15069, 15246, 15400, 15666},
                {60000, 60898, 63255, 65789, 69855},
                {300000, 311172, 345855, 387753, 539350}};
        double[] prices = {15000, 60000, 300000};
        double[] deposits = {4000, 5000, 10000};
        for (int g = 0; g < prices.length; g++) {
            for (int r = 0; r < rates.length; r++) {
                check(prices[g], deposits[g], rates[r], months[g][r], targets[g][r]);
            }
        }
    }

    @Test
    public void testAlreadyReachedAndCap() {
        assertEquals(0, SavingsGoalCalculator.project(15000, 15000, 4000, KGZ_2025).months);
        SavingsGoalCalculator.Projection p = SavingsGoalCalculator.project(0, 300000, 10000, 0.15);
        assertEquals(SavingsGoalCalculator.MAX_MONTHS, p.months);
        assertTrue(p.finalSaved() < p.finalTarget());
    }
}
