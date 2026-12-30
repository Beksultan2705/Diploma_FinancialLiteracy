"""Synthetic bank alerts. All names, cards, phones and balances are invented."""
import random

CLASSES = ["Food", "Transport", "Bills & Tax", "Other"]
MERCHANTS = {
    "Food": ["Globus", "Народный", "Frunze", "SPAR", "Бублик", "Sierra Coffee", "Navat", "Фаиза",
             "Dodo Pizza", "Chicken Star", "Куликовский", "Glovo", "KFC", "Imperia Pizza", "Adriano", "Шоро"],
    "Transport": ["Yandex Go", "Тулпар", "Namba Taxi", "Газпромнефть АЗС", "Rosneft", "Bishkek Petroleum",
                  "Партнер Нефть", "Red Petroleum", "inDrive", "Jorgo Taxi", "Бишкек Автобус", "Manas Parking",
                  "Avia Traffic", "TezJet", "Автовокзал Западный", "Smart Parking"],
    "Bills & Tax": ["Северэлектро", "Бишкектеплосеть", "Бишкекводоканал", "Газпром Кыргызстан", "Aknet",
                    "Megaline", "Saima Telecom", "Beeline KG", "MegaCom", "Nurtelecom", "Тазалык",
                    "Кыргызтелеком", "Homeline", "Налоговая служба", "Безопасный город штраф", "Ala TV"],
    "Other": ["Wildberries", "Ozon", "AliExpress", "Lamoda", "Lalafo", "Аптека Неман", "Фармамир",
              "Sulpak", "Технодом", "LC Waikiki", "DeFacto", "Cosmopark Cinema", "Раритет", "Steam",
              "World Class Fitness", "Клиника Бимед"],
}
MALAYSIA = {
    "Food": ["McDonalds KLCC", "KFC Pavilion", "Tealive", "ZUS Coffee", "OldTown White Coffee",
             "99 Speedmart", "Lotuss", "AEON Big", "Secret Recipe", "Mydin"],
    "Transport": ["Grab", "RapidKL", "Touch n Go", "Petronas", "Shell", "KTM Komuter", "PLUS Toll"],
    "Bills & Tax": ["Tenaga Nasional", "Maxis", "CelcomDigi", "Unifi", "Air Selangor", "Indah Water"],
    "Other": ["Shopee", "Lazada", "Watsons", "Guardian", "Uniqlo", "Mr DIY", "TGV Cinemas"],
}
# The first four belong to one bank and are the ones used in the rule-memory simulation.
TEMPLATES = [
    "Оплата {a} {cur}, {m}. Карта *{c}. Остаток: {b} KGS",
    "Pokupka {a} {cur}, {m}. Karta *{c}. Ostatok: {b} KGS",
    "Списание {a} {cur} {m}. Доступно: {b} KGS",
    "Оплата по QR {a} {cur}. {m}. {d} {t}",
    "Purc\u0332hase : {a} {cur} {m} Card : 4169****{c} Available balance: {b} KGS",
    "\u200eОплата {a} {cur}\u200e {m}",
    "Payment {a} {cur} to {m} from account 1180000{acct}",
    "Spisanie: {a} {cur}, {m}. Dostupno: {b} KGS",
    "Карта 4169 **** **** {c} Оплата {a} {cur} {m} {d} {t}",
    "Debit {a} {cur} at {m}. Avail. bal: {b} KGS",
    "DemirBank: оплата {a} сом, {m}, карта *{c}, баланс {b} сом",
    "Oplata {a} {cur} {m} {d}. Balans: {b} KGS",
    "Сатып алуу, оплата {a} сом, {m}. Баланс {b} сом",
    "Bakai24. Покупка {a} {cur} в {m}. Остаток {b} KGS",
    "Purchase {a} {cur} {m}. Ref {ref}. Card *{c}",
    "Оплата услуг {a} сом: {m}. Тел. +996 {p1} {p2} {p3} {p4}",
    "Оплата {a} {cur} принята. {m}. Плательщик: {person}",
    "QR payment {a} {cur} {m} {t} Balance: {b} KGS",
]
PEOPLE = ["Асан А.", "Айгуль К.", "ИВАНОВ И.", "Өмүр Т.", "Bermet S.", "NURLAN B."]


def render(rng, template, merchant, cur="KGS"):
    if rng.random() < 0.30:
        merchant += " Bishkek" if cur == "KGS" else " KL"
    if rng.random() < 0.15:
        merchant += f" #{rng.randint(1, 60)}"
    amount = rng.lognormvariate(6.2 if cur == "KGS" else 3.3, 0.9)
    return TEMPLATES[template].format(
        a=f"{amount:.2f}" if rng.random() < 0.5 else str(int(amount) + 1), cur=cur, m=merchant,
        c=f"{rng.randint(0, 9999):04d}", b=f"{rng.uniform(100, 60000):.2f}",
        d=f"{rng.randint(1, 28):02d}.{rng.randint(1, 12):02d}.2026",
        t=f"{rng.randint(8, 22):02d}:{rng.randint(0, 59):02d}",
        acct=rng.randint(10**8, 10**9 - 1), ref=rng.randint(10**5, 10**6 - 1),
        p1=rng.choice([555, 700, 777]), p2=rng.randint(10, 99), p3=rng.randint(10, 99),
        p4=rng.randint(10, 99), person=rng.choice(PEOPLE))


def build(seed=42):
    """Rows of (merchant, class, template index, raw alert)."""
    rng = random.Random(seed)
    return [(m, c, t, render(rng, t, m))
            for c in CLASSES for m in MERCHANTS[c] for t in range(len(TEMPLATES))]
