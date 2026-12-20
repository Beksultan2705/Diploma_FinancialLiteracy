from typing import Dict, List, Optional
from fastapi import FastAPI
from pydantic import BaseModel, Field
from analytics_engine import SmartJarsAnalyticsEngine

app = FastAPI(
    title="Smart Virtual Jars AI Backend",
    description="NLP Transaction Classifier, Regional Inflation Forecaster & Behavioral Habit Engine",
    version="1.0.0"
)

engine = SmartJarsAnalyticsEngine()


class ClassifyRequest(BaseModel):
    bank_name: str = Field(..., example="MBank")
    amount: float = Field(..., ge=0, example=1890.0)
    sanitized_text: str = Field(..., example="Spisanie 1890 KGS Wildberries KG Balans: [BALANCE]")
    timestamp: Optional[int] = None


class TransactionRecord(BaseModel):
    category: str
    amount: float = Field(..., ge=0)
    sanitized_text: Optional[str] = ""


class BudgetPredictionRequest(BaseModel):
    monthly_salary: float = Field(default=60000.0, gt=0)
    day_of_month: int = Field(default=12, ge=1, le=31)
    region: str = Field(default="Bishkek", example="Bishkek")
    jar_limits: Dict[str, float] = Field(
        default={
            "Food": 20000.0,
            "Bills & Tax": 10000.0,
            "Transfers & QR": 15000.0,
            "Online Shopping": 5000.0,
            "Savings": 10000.0,
        }
    )
    transactions: List[TransactionRecord] = []


@app.get("/")
def health_check():
    return {"status": "online", "service": "Smart Virtual Jars AI Engine"}


@app.post("/api/v1/classify")
def classify_transaction(req: ClassifyRequest):
    prediction = engine.classify_transaction(req.sanitized_text)
    return {
        "bank_name": req.bank_name,
        "amount": req.amount,
        "predicted_category": prediction["category"],
        "confidence": prediction["confidence"],
        "probabilities": prediction["all_probabilities"]
    }


@app.get("/api/v1/inflation/{region}")
def get_regional_inflation(region: str = "Bishkek", month: Optional[int] = None):
    return engine.predict_regional_inflation(region=region, target_month=month)


@app.post("/api/v1/predict/budget")
def predict_budget_and_habits(req: BudgetPredictionRequest):
    tx_dicts = [t.model_dump() for t in req.transactions]
    return engine.analyze_budget_and_habits(
        monthly_salary=req.monthly_salary,
        jar_limits=req.jar_limits,
        transactions=tx_dicts,
        day_of_month=req.day_of_month,
        region=req.region
    )