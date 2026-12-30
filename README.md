# Smart Virtual Jars

Zero-API personal finance automation on Android using `NotificationListenerService`, on-device PII redaction, adaptive merchant-rule memory, and World Bank CPI scenario budgeting.

## Repository Structure

```text
Diploma_FinancialLiteracy/
├── app/                          # Android (Java) client
│   └── src/main/java/kg/aiu/smartjars/service/
│       ├── PiiSanitizer.java     # Deterministic two-pass on-device PII redactor
│       ├── BankNotificationListener.java
│       ├── MerchantRuleManager.java  # 60-day TTL & 3-tx FX-streak reset
│       ├── SavingsGoalCalculator.java # Goal runway, exact monthly CPI compounding
│       ├── AiApiClient.java
│       └── MainActivity.java
└── smart_jars_backend/           # Python FastAPI backend & analysis artifacts
    ├── analytics_engine.py       # NLP classifier & budget/habit engine
    ├── main.py                   # FastAPI entrypoint
    ├── train_models.py           # Model training pipeline
    ├── requirements.txt          # Python dependencies
    ├── models/                   # Saved joblib models
    └── figures/                  # Generated paper figures (Fig. 1–5)
