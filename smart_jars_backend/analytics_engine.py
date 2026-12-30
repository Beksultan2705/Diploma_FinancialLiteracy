from typing import Dict, List
import joblib
import numpy as np


class SmartJarsAnalyticsEngine:
    def __init__(self, classifier_path: str = "models/tx_classifier.joblib"):
        self.classifier = joblib.load(classifier_path)

    def classify_transaction(self, sanitized_text: str) -> Dict:
        probs = self.classifier.predict_proba([sanitized_text])[0]
        classes = self.classifier.classes_
        best_idx = int(np.argmax(probs))
        return {
            "category": str(classes[best_idx]),
            "confidence": round(float(probs[best_idx]), 4),
            "all_probabilities": {
                str(cls): round(float(p), 4) for cls, p in zip(classes, probs)
            }
        }

    def analyze_budget_and_habits(
        self,
        monthly_salary: float,
        jar_limits: Dict[str, float],
        transactions: List[Dict],
        day_of_month: int = 10
    ) -> Dict:
        day = max(1, min(30, day_of_month))

        spent_by_cat: Dict[str, float] = {k: 0.0 for k in jar_limits.keys()}
        count_by_cat: Dict[str, int] = {k: 0 for k in jar_limits.keys()}

        for tx in transactions:
            cat = tx.get("category", "Transfers & QR")
            amt = float(tx.get("amount", 0.0))
            if cat not in spent_by_cat:
                spent_by_cat[cat] = 0.0
                count_by_cat[cat] = 0
            spent_by_cat[cat] += amt
            count_by_cat[cat] += 1

        jar_forecasts = {}
        overshoot_jars = 0
        for jar_name, limit in jar_limits.items():
            spent = spent_by_cat.get(jar_name, 0.0)
            daily_velocity = spent / day
            projected_total = daily_velocity * 30.0
            remaining = max(0.0, limit - spent)

            if daily_velocity > 0 and remaining > 0:
                days_left = int(remaining / daily_velocity)
                depletion_day = min(31, day + days_left)
            elif remaining == 0:
                days_left = 0
                depletion_day = day
            else:
                days_left = 30 - day
                depletion_day = None

            will_exceed = projected_total > limit
            if will_exceed:
                overshoot_jars += 1

            jar_forecasts[jar_name] = {
                "allocated": round(limit, 2),
                "spent": round(spent, 2),
                "remaining": round(remaining, 2),
                "daily_velocity": round(daily_velocity, 2),
                "projected_eom_spend": round(projected_total, 2),
                "estimated_depletion_day": depletion_day,
                "status": "WARNING" if will_exceed else "ON_TRACK"
            }

        total_spent = sum(spent_by_cat.values())
        projected_total_spend = (total_spent / day) * 30.0
        projected_net_savings = max(0.0, monthly_salary - projected_total_spend)
        savings_rate_pct = round((projected_net_savings / monthly_salary) * 100.0, 1) if monthly_salary > 0 else 0.0

        alerts = []

        online_spent = spent_by_cat.get("Online Shopping", 0.0)
        online_count = count_by_cat.get("Online Shopping", 0)
        online_share = (online_spent / monthly_salary * 100.0) if monthly_salary > 0 else 0.0

        if online_count >= 3 or online_share >= 12.0:
            alerts.append({
                "type": "HABIT_WARNING",
                "severity": "HIGH" if online_share >= 18.0 else "MEDIUM",
                "title": "Frequent Online Shopping Habit Detected",
                "message": (
                    f"You made {online_count} online store purchases totaling {online_spent:.0f} KGS "
                    f"({online_share:.1f}% of salary). Watch out for impulsive marketplace spending!"
                )
            })

        for jar_name, info in jar_forecasts.items():
            if info["status"] == "WARNING" and info["estimated_depletion_day"] is not None:
                alerts.append({
                    "type": "DEPLETION_WARNING",
                    "severity": "HIGH",
                    "title": f"{jar_name} Jar Depletion Alert",
                    "message": (
                        f"At {info['daily_velocity']:.0f} KGS/day, your '{jar_name}' jar will run out "
                        f"around day {info['estimated_depletion_day']} of the month."
                    )
                })

        if savings_rate_pct < 15.0:
            alerts.append({
                "type": "SAVINGS_PACE",
                "severity": "MEDIUM",
                "title": "Low Savings Velocity",
                "message": (
                    f"Projected savings rate is {savings_rate_pct}%. Reducing discretionary transfers "
                    f"by 15% can add +{monthly_salary * 0.05:.0f} KGS to your Savings jar."
                )
            })

        health_score = 100
        health_score -= overshoot_jars * 15
        if savings_rate_pct < 20.0:
            health_score -= int((20.0 - savings_rate_pct) * 1.2)
        if online_share > 15.0:
            health_score -= 10
        health_score = max(15, min(100, health_score))

        return {
            "financial_health_score": health_score,
            "savings_velocity": {
                "projected_monthly_savings_kgs": round(projected_net_savings, 2),
                "projected_savings_rate_pct": savings_rate_pct,
                "pace_status": "STRONG" if savings_rate_pct >= 20 else "MODERATE"
            },
            "jar_forecasts": jar_forecasts,
            "behavioral_alerts": alerts
        }