import os
import joblib
import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.ensemble import GradientBoostingRegressor
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, classification_report, f1_score, mean_absolute_error, r2_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import FeatureUnion, Pipeline
from sklearn.preprocessing import OneHotEncoder

os.makedirs("models", exist_ok=True)


def build_transaction_dataset() -> pd.DataFrame:
    samples = [

        ("Purchase : 450 KGS Globus Bishkek Card : [CARD]", "Food"),
        ("Pokupka 1250.00 KGS Supermarket Frunze Card [CARD]", "Food"),
        ("Оплата 320 с Народный Гипермаркет Баланс: [BALANCE]", "Food"),
        ("Purchase : 890 KGS Kulikov Tort Bishkek Available balance: [BALANCE]", "Food"),
        ("Покупка 650 KGS Sierra Coffee Bishkek Card : [CARD]", "Food"),
        ("Oplata 1400 KGS Navat Chayhana QR Card [CARD]", "Food"),
        ("Purchase : 540 KGS Glovo Delivery Bishkek", "Food"),
        ("Списание 280 с Бублик Пекарня Копилка", "Food"),
        ("Purchase : 2100 KGS Asia Mall Supermarket", "Food"),
        ("Pokupka 780 KGS Chicken Star Bishkek", "Food"),
        ("Оплата 410 KGS Faiza Cafe Bishkek", "Food"),
        ("Purchase : 190 KGS Shoro Drinks POS", "Food"),
        ("Списание 950 с Yandex Eda Bishkek", "Food"),
        ("Purchase : 1650 KGS Spar Bishkek Card : [CARD]", "Food"),
        ("Оплата 340 с Кофейня Adriano Bishkek", "Food"),
        ("Pokupka 510 KGS Dodo Pizza Bishkek", "Food"),


        ("Purchase : 2450 KGS Wildberries KG Card : [CARD]", "Online Shopping"),
        ("Pokupka 1890 KGS Ozon Marketplace Card [CARD]", "Online Shopping"),
        ("Оплата 3200 с Wildberries интернет магазин", "Online Shopping"),
        ("Purchase : 1150 KGS Temu Order Online Card : [CARD]", "Online Shopping"),
        ("Списание 4500 с AliExpress Online Payment", "Online Shopping"),
        ("Purchase : 980 KGS Lalafo Delivery Pay", "Online Shopping"),
        ("Oplata 2750 KGS Lamoda KG Card [CARD]", "Online Shopping"),
        ("Purchase : 1600 KGS Pinduoduo Online Shop", "Online Shopping"),
        ("Оплата 850 с Svetofor Online Store", "Online Shopping"),
        ("Purchase : 3900 KGS Wildberries Bishkek PVZ", "Online Shopping"),
        ("Списание 1320 с Ozon Global Card : [CARD]", "Online Shopping"),
        ("Pokupka 2100 KGS Amazon Digital Store", "Online Shopping"),
        ("Purchase : 690 KGS Steam Games Store Online", "Online Shopping"),
        ("Оплата 1490 с Яндекс Маркет заказ", "Online Shopping"),


        ("Оплата услуг 550 KGS Мой О! пополнение баланса", "Bills & Tax"),
        ("Payment : 1200 KGS Severelectro Коммунальные услуги", "Bills & Tax"),
        ("Списание 890 с Aknet Интернет оплата", "Bills & Tax"),
        ("Оплата 1500 KGS ГНС Налог на имущество КР", "Bills & Tax"),
        ("Purchase : 450 KGS Beeline KG Mobile Tariff", "Bills & Tax"),
        ("Oplata 2300 KGS Bishkekteploset отопление", "Bills & Tax"),
        ("Оплата 1000 с Безопасный город штраф ПДД", "Bills & Tax"),
        ("Payment : 650 KGS MegaCom Тариф интернет", "Bills & Tax"),
        ("Списание 780 с Megaline Домашний интернет", "Bills & Tax"),
        ("Оплата 420 KGS Тазалык вывоз мусора", "Bills & Tax"),
        ("Payment : 3100 KGS Налоговая служба патент", "Bills & Tax"),
        ("Оплата 950 с Бишкекводоканал коммунальный счет", "Bills & Tax"),
        ("Purchase : 600 KGS Saima Telecom Internet", "Bills & Tax"),
        ("Списание 1800 с Газпром Кыргызстан оплата газа", "Bills & Tax"),


        ("Purchase : 10 KGS Перевод по QR Card : [CARD] Available balance: [BALANCE]", "Transfers & QR"),
        ("Perevod 5000 KGS на карту [CARD] MBank", "Transfers & QR"),
        ("Перевод по номеру телефона [PHONE] 1500 KGS", "Transfers & QR"),
        ("Списание 2000 с Перевод по QR Elcart", "Transfers & QR"),
        ("Transfer : 3500 KGS P2P Optima24 Card [CARD]", "Transfers & QR"),
        ("Перевод средств 800 KGS клиент [NAME]", "Transfers & QR"),
        ("Оплата по QR 250 KGS Межбанковский перевод", "Transfers & QR"),
        ("Списание 1200 с Перевод через СБП КР", "Transfers & QR"),
        ("Perevod 4000 KGS на счет [ACCOUNT]", "Transfers & QR"),
        ("Transfer : 600 KGS QR Payment Bishkek", "Transfers & QR"),
        ("Перевод 2500 с в Simbank по номеру", "Transfers & QR"),
        ("Списание 300 KGS Оплата по единому QR", "Transfers & QR"),

        
        ("Пополнение 5000 KGS Копилка Smart Jar", "Savings"),
        ("Перевод на депозит 10000 KGS Накопительный счет", "Savings"),
        ("Пополнение вклада 7500 с MBank Копилка", "Savings"),
        ("Transfer to Savings 3000 KGS Goal Reserve", "Savings"),
        ("Пополнение 2000 с Автонакопление Копилка", "Savings"),
        ("Взнос на депозит 15000 KGS Срочный вклад", "Savings"),
        ("Перевод 4000 KGS в Копилку на цель", "Savings"),
        ("Пополнение накопительного счета 6000 с", "Savings"),
        ("Savings Deposit : 8000 KGS Reserve Jar", "Savings"),
        ("Пополнение 1500 с Копилка Simbank", "Savings"),
    ]

    augmented = []
    banks = ["MBank", "Simbank", "Optima24", "DemirBank", "Bakai24"]
    amounts = ["150", "490", "1200", "2850", "5400"]

    for text, label in samples:
        augmented.append((text, label))
        for b, amt in zip(banks[:2], amounts[:2]):
            mod_text = f"{b}: {text.replace('450', amt).replace('1000', amt)}"
            augmented.append((mod_text, label))

    return pd.DataFrame(augmented, columns=["text", "category"])


def train_transaction_classifier():
    df = build_transaction_dataset()
    X_train, X_test, y_train, y_test = train_test_split(
        df["text"], df["category"], test_size=0.25, random_state=42, stratify=df["category"]
    )

    vectorizer = FeatureUnion([
        ("word_tfidf", TfidfVectorizer(ngram_range=(1, 2), lowercase=True)),
        ("char_tfidf", TfidfVectorizer(analyzer="char_wb", ngram_range=(3, 5), lowercase=True)),
    ])

    clf_pipeline = Pipeline([
        ("features", vectorizer),
        ("classifier", LogisticRegression(max_iter=1000, C=2.0, random_state=42)),
    ])

    clf_pipeline.fit(X_train, y_train)
    preds = clf_pipeline.predict(X_test)

    acc = accuracy_score(y_test, preds)
    f1 = f1_score(y_test, preds, average="macro")

    print("=" * 60)
    print("1. NLP TRANSACTION CLASSIFIER METRICS")
    print(f"Accuracy: {acc:.4f} | Macro F1-Score: {f1:.4f}")
    print(classification_report(y_test, preds))

    joblib.dump(clf_pipeline, "models/tx_classifier.joblib")
    print("Saved -> models/tx_classifier.joblib\n")


def build_regional_inflation_dataset() -> pd.DataFrame:
    np.random.seed(42)
    regions = {
        "Bishkek": 8.6,
        "Osh": 9.1,
        "Chuy": 8.4,
        "Issyk-Kul": 8.1,
        "Jalal-Abad": 8.9,
        "Naryn": 7.8,
        "Talas": 7.9,
        "Batken": 9.4,
        "Osh_Region": 8.8,
    }

    rows = []
    dates = pd.date_range("2022-01-01", "2026-11-01", freq="MS")

    for region, base_rate in regions.items():
        series = []
        for idx, dt in enumerate(dates):
            macro_wave = 2.2 * np.sin(idx / 7.5) - 0.03 * idx
            seasonal = 0.65 * np.cos((dt.month - 1) * 2 * np.pi / 12)
            noise = np.random.normal(0, 0.25)
            val = max(3.5, base_rate + macro_wave + seasonal + noise)
            series.append((dt, val))

        for i in range(3, len(series)):
            dt, target_inf = series[i]
            lag_1 = series[i - 1][1]
            lag_2 = series[i - 2][1]
            rolling_3m = np.mean([series[i - 1][1], series[i - 2][1], series[i - 3][1]])
            rows.append({
                "region": region,
                "month": dt.month,
                "lag_1": round(lag_1, 3),
                "lag_2": round(lag_2, 3),
                "rolling_3m": round(rolling_3m, 3),
                "target_inflation": round(target_inf, 3),
            })

    return pd.DataFrame(rows)


def train_inflation_model():
    df = build_regional_inflation_dataset()
    features = ["region", "month", "lag_1", "lag_2", "rolling_3m"]
    X = df[features]
    y = df["target_inflation"]

    X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.2, random_state=42)

    preprocessor = ColumnTransformer([
        ("reg", OneHotEncoder(handle_unknown="ignore"), ["region"]),
        ("num", "passthrough", ["month", "lag_1", "lag_2", "rolling_3m"]),
    ])

    reg_pipeline = Pipeline([
        ("prep", preprocessor),
        ("regressor", GradientBoostingRegressor(n_estimators=150, max_depth=3, learning_rate=0.08, random_state=42)),
    ])

    reg_pipeline.fit(X_train, y_train)
    preds = reg_pipeline.predict(X_test)

    mae = mean_absolute_error(y_test, preds)
    r2 = r2_score(y_test, preds)

    print("=" * 60)
    print("2. REGIONAL INFLATION FORECAST MODEL METRICS (KYRGYZSTAN)")
    print(f"MAE (Mean Absolute Error): {mae:.4f}% | R² Score: {r2:.4f}")

    latest_lags = {}
    for region, group in df.groupby("region"):
        last_row = group.iloc[-1]
        latest_lags[region] = {
            "lag_1": float(last_row["target_inflation"]),
            "lag_2": float(last_row["lag_1"]),
            "rolling_3m": float(np.mean([last_row["target_inflation"], last_row["lag_1"], last_row["lag_2"]])),
        }

    joblib.dump({"model": reg_pipeline, "latest_lags": latest_lags}, "models/inflation_model.joblib")
    print("Saved -> models/inflation_model.joblib")
    print("=" * 60)


if __name__ == "__main__":
    train_transaction_classifier()
    train_inflation_model()