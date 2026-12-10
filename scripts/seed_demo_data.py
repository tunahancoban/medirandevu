#!/usr/bin/env python3
"""
Fills a local MediRandevu with demo data through the API gateway:
departments, 40 doctors (account + profile + weekly hours) and 40 patients (account + profile).

Everything goes through the real endpoints, so passwords are hashed by auth-service and the
user ids that link auth_db, doctor_db and patient_db always match.

Safe to run again: existing departments, accounts and profiles are skipped, missing parts are added.

    python3 scripts/seed_demo_data.py
    GATEWAY_URL=http://localhost:8080 ADMIN_PASSWORD=... python3 scripts/seed_demo_data.py

Demo accounts (all on the reserved .test domain, so they are easy to tell apart and remove):
    doktor01@medirandevu.test .. doktor40@medirandevu.test   password: Doktor123!
    hasta01@medirandevu.test  .. hasta40@medirandevu.test    password: Hasta123!

Only for local development: the passwords above are public.
"""

import http.cookiejar
import json
import os
import random
import sys
import urllib.error
import urllib.request
from datetime import date

GATEWAY = os.environ.get("GATEWAY_URL", "http://localhost:8080").rstrip("/")
ADMIN_EMAIL = os.environ.get("ADMIN_EMAIL", "admin@medirandevu.com")
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "Admin123!")

DOCTOR_COUNT = 40
PATIENT_COUNT = 40
DOCTOR_PASSWORD = "Doktor123!"
PATIENT_PASSWORD = "Hasta123!"
DOMAIN = "medirandevu.test"

# Same data on every run (names, phones, hours), so the script is repeatable
rng = random.Random(2026)

DEPARTMENTS = [
    ("Göz Hastalıkları", "Göz Hastalıkları için randevu alabilirsiniz."),
    ("Kardiyoloji", "Kalp ve damar hastalıkları."),
    ("Dahiliye", "İç hastalıkları, genel kontrol ve check-up."),
    ("Ortopedi ve Travmatoloji", "Kemik, eklem ve spor yaralanmaları."),
    ("Nöroloji", "Beyin, sinir ve kas hastalıkları."),
    ("Kulak Burun Boğaz", "Kulak, burun, boğaz ve baş-boyun hastalıkları."),
    ("Dermatoloji", "Cilt, saç ve tırnak hastalıkları."),
    ("Çocuk Sağlığı ve Hastalıkları", "0-18 yaş çocuk hastalıkları ve aşı takibi."),
]

FEMALE = ["Ayşe", "Fatma", "Zeynep", "Elif", "Merve", "Esra", "Selin", "Büşra", "Derya", "Gamze",
          "Melike", "İrem", "Ceren", "Ebru", "Hande", "Nazlı", "Özge", "Şeyma", "Tuğçe", "Yasemin"]
MALE = ["Mehmet", "Ahmet", "Mustafa", "Ali", "Hüseyin", "Emre", "Burak", "Can", "Oğuz", "Serkan",
        "Kerem", "Murat", "Onur", "İbrahim", "Gökhan", "Barış", "Tolga", "Umut", "Volkan", "Yusuf"]
LAST = ["Yılmaz", "Kaya", "Demir", "Şahin", "Çelik", "Yıldız", "Yıldırım", "Öztürk", "Aydın", "Özdemir",
        "Arslan", "Doğan", "Kılıç", "Aslan", "Çetin", "Kara", "Koç", "Kurt", "Özkan", "Şimşek",
        "Polat", "Korkmaz", "Erdoğan", "Acar", "Güneş", "Işık", "Tekin", "Bulut", "Aksoy", "Karaca"]
TITLES = ["Uzm. Dr.", "Uzm. Dr.", "Uzm. Dr.", "Op. Dr.", "Doç. Dr.", "Prof. Dr."]
BLOOD_TYPES = ["A_POSITIVE", "A_NEGATIVE", "B_POSITIVE", "B_NEGATIVE",
               "AB_POSITIVE", "AB_NEGATIVE", "O_POSITIVE", "O_NEGATIVE"]
WEEKDAYS = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"]


class ApiError(Exception):
    def __init__(self, status, body):
        super().__init__(f"{status}: {body}")
        self.status = status
        self.body = body


class Session:
    """One logged-in browser-like client: keeps the HttpOnly access_token cookie between calls."""

    def __init__(self):
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def call(self, method, path, body=None):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(GATEWAY + path, data=data, method=method,
                                     headers={"Content-Type": "application/json", "Accept": "application/json"})
        try:
            with self.opener.open(req, timeout=30) as resp:
                raw = resp.read()
                return json.loads(raw) if raw else None
        except urllib.error.HTTPError as e:
            raise ApiError(e.code, e.read().decode(errors="replace")) from None

    def login(self, email, password):
        return self.call("POST", "/api/auth/login", {"email": email, "password": password})


def person(index, gender):
    first = (FEMALE if gender == "FEMALE" else MALE)[index % 20]
    last = LAST[(index * 7 + (3 if gender == "MALE" else 0)) % len(LAST)]
    return first, last


def phone():
    return "5" + "".join(str(rng.randint(0, 9)) for _ in range(9))


def ensure_departments(admin):
    existing = {d["name"]: d["id"] for d in admin.call("GET", "/api/departments")}
    created = 0
    for name, description in DEPARTMENTS:
        if name not in existing:
            existing[name] = admin.call("POST", "/api/departments",
                                        {"name": name, "description": description})["id"]
            created += 1
    print(f"Bölümler: {created} eklendi, toplam {len(existing)}")
    return [existing[name] for name, _ in DEPARTMENTS]


def weekly_hours(i):
    """Mon–Fri for most doctors; some start late, some have Saturday, some no lunch break."""
    start, end = ("09:00", "17:00") if i % 3 else ("10:00", "18:00")
    slot = [15, 20, 30, 30][i % 4]
    days = list(WEEKDAYS)
    if i % 5 == 0:
        days.remove("WEDNESDAY")         # one weekday off
    week = [{"dayOfWeek": d, "startTime": start, "endTime": end, "slotMinutes": slot,
             "breakStart": None if i % 4 == 3 else "12:00",
             "breakEnd": None if i % 4 == 3 else "13:00"} for d in days]
    if i % 6 == 0:
        week.append({"dayOfWeek": "SATURDAY", "startTime": "09:00", "endTime": "13:00",
                     "slotMinutes": slot, "breakStart": None, "breakEnd": None})
    return week


def seed_doctors(admin, department_ids):
    counts = {"account": 0, "profile": 0, "schedule": 0, "skipped": 0}
    for i in range(1, DOCTOR_COUNT + 1):
        email = f"doktor{i:02d}@{DOMAIN}"
        gender = "FEMALE" if i % 2 else "MALE"
        first, last = person(i, gender)

        # 1) Account (admin only). 409 = it exists already: its id comes from logging in below.
        try:
            admin.call("POST", "/api/auth/doctors", {"email": email, "password": DOCTOR_PASSWORD})
            counts["account"] += 1
        except ApiError as e:
            if e.status != 409:
                raise

        doctor = Session()
        user = doctor.login(email, DOCTOR_PASSWORD)

        # 2) Profile linked to the account
        try:
            doctor.call("GET", "/api/doctors/me")
        except ApiError as e:
            if e.status != 404:
                raise
            admin.call("POST", "/api/doctors", {
                "userId": user["id"],
                "departmentId": department_ids[(i - 1) % len(department_ids)],
                "firstName": first,
                "lastName": last,
                "title": TITLES[i % len(TITLES)],
            })
            counts["profile"] += 1

        # 3) Weekly hours, set by the doctor themselves (only if none yet)
        me = doctor.call("GET", "/api/doctors/me")
        if not doctor.call("GET", f"/api/doctors/{me['id']}/schedule"):
            doctor.call("PUT", "/api/doctors/me/schedule", {"days": weekly_hours(i)})
            counts["schedule"] += 1
        else:
            counts["skipped"] += 1
    print(f"Doktorlar: {counts['account']} hesap, {counts['profile']} profil, "
          f"{counts['schedule']} haftalık takvim eklendi ({counts['skipped']} doktorun takvimi zaten vardı)")


def seed_patients():
    counts = {"account": 0, "profile": 0}
    for i in range(1, PATIENT_COUNT + 1):
        email = f"hasta{i:02d}@{DOMAIN}"
        gender = "FEMALE" if i % 2 == 0 else "MALE"
        first, last = person(i + 5, gender)

        anon = Session()
        try:
            anon.call("POST", "/api/auth/register", {"email": email, "password": PATIENT_PASSWORD})
            counts["account"] += 1
        except ApiError as e:
            if e.status != 409:
                raise

        patient = Session()
        patient.login(email, PATIENT_PASSWORD)
        try:
            patient.call("GET", "/api/patients/me")
        except ApiError as e:
            if e.status != 404:
                raise
            birth = date(rng.randint(1945, 2015), rng.randint(1, 12), rng.randint(1, 28))
            patient.call("POST", "/api/patients/me", {
                "firstName": first,
                "lastName": last,
                "birthDate": birth.isoformat(),
                "gender": gender,
                "phone": phone(),
                "bloodType": rng.choice(BLOOD_TYPES),
            })
            counts["profile"] += 1
    print(f"Hastalar: {counts['account']} hesap, {counts['profile']} profil eklendi")


def main():
    admin = Session()
    try:
        user = admin.login(ADMIN_EMAIL, ADMIN_PASSWORD)
    except ApiError as e:
        sys.exit(f"Admin girişi başarısız ({e}). ADMIN_EMAIL / ADMIN_PASSWORD ortam değişkenlerini kontrol edin.")
    except urllib.error.URLError as e:
        sys.exit(f"Gateway'e ulaşılamadı ({GATEWAY}): {e.reason}")
    if user.get("role") != "ADMIN":
        sys.exit(f"{ADMIN_EMAIL} bir admin hesabı değil.")

    department_ids = ensure_departments(admin)
    seed_doctors(admin, department_ids)
    seed_patients()
    print("Tamam.")


if __name__ == "__main__":
    main()
