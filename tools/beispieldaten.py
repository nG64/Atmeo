#!/usr/bin/env python3
"""
Erzeugt alle Beispieldaten für den Demo-Modus (app/src/main/assets/demo) und die Tests (app/src/test/resources).

Alles hier ist erfunden: Alex aus Musterstadt gibt es nicht, und kein Wert stammt aus einem echten Konto.
Wer Beispieldaten braucht, ergänzt sie hier. Nie Antworten aus einem echten athletedata-Konto einfügen.

    python3 tools/beispieldaten.py          schreibt die Dateien neu
    python3 tools/beispieldaten.py --check  prüft nur, ob die Dateien zum Skript passen (Exit 1, wenn nicht)
"""
import datetime as dt, json, os, random, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src")
DEMO, TEST = os.path.join(ROOT, "main", "assets", "demo"), os.path.join(ROOT, "test", "resources")

# ---------- Alex ----------
FTP, WEIGHT, SWIM = 248, 76.4, 98
LTHR, LTHR_RUN, RHR, HRV = 171, 175, 52, 62
TODAY = dt.date(2026, 11, 28)          # Samstag, „heute“ der Beispieldaten
RACE = "2027-08-01"
CET = dt.timezone(dt.timedelta(hours=1))
rnd = random.Random(20261128)

day = lambda n: TODAY + dt.timedelta(days=n)
iso = lambda d: d.isoformat()
epoch = lambda d, h, m: int(dt.datetime(d.year, d.month, d.day, h, m, tzinfo=CET).timestamp())
def hms(sec): return f"{sec // 3600}h{sec // 60 % 60:02d}m{sec % 60:02d}s" if sec >= 3600 else f"{sec // 60}m{sec % 60:02d}s"
def pace(sec): return f"{sec // 60}:{sec % 60:02d}/km ({round(sec * 1.609344) // 60}:{round(sec * 1.609344) % 60:02d}/mi)"
demo, test = {}, {}

# ---------- Verlauf: Belastung, Fitness, Gewicht ----------
LAST = [88, 72, 96, 52, 82, 41, 92, 187, 98, 78, None, 35, None, 36, 260]     # 14.–28. November
WEEK = [44, 0, 76, 38, 62, 132, 54]                                            # Mo–So, dazu Schwankung und ruhige Wochen
rows, ctl, atl, loads = [], 46.0, 50.0, {}
for i in range(-89, 1):
    d = day(i)
    if i >= -14: load = LAST[i + 14]
    else:
        block = [0.92, 1.05, 1.18, 0.66][((i + 89) // 7) % 4]
        load = round(WEEK[d.weekday()] * block * rnd.uniform(0.85, 1.15)) or 0
    loads[d] = load
    ctl += ((load or 0) - ctl) / 42; atl += ((load or 0) - atl) / 7
    r = {"date": iso(d), "ctl": round(ctl, 1), "dailyLoad": load}
    if (i + 89) % 4 == 0: r.update(weight=round(WEIGHT + (-i / 89) * 0.9 + rnd.uniform(-0.35, 0.35), 1), weightSource="withings")
    r.update(restingHr=round(RHR + (-i / 89) * 2 + rnd.uniform(-1.4, 1.4)), hrv=round(HRV - (-i / 89) * 4 + rnd.uniform(-4, 4)))
    r["_atl"] = atl; rows.append(r)
CTL = {r["date"]: r["ctl"] for r in rows}
yesterday = rows[-2]
pmc = {"available": True, "date": iso(day(-1)), "ctl": yesterday["ctl"], "atl": round(yesterday["_atl"], 1),
       "tsb": round(yesterday["ctl"] - yesterday["_atl"], 1), "ramp_rate": 0.8, "fitness_trend": "stable", "form_status": "neutral"}
best = max(rows, key=lambda r: r["ctl"])
frame = {"low": {"date": "2026-01-11", "ctl": 22.6}, "high": {"date": best["date"], "ctl": best["ctl"]}}
pmc["ctl_frame"] = frame

# ---------- Nächte ----------
#        Datum  ins Bett  wach     tief leicht REM wach Punkte SpO2  Atmung HRV RHR Schuld
NIGHTS = [(0,  "22:52", "06:31",  88, 237, 129,  5, 84, 95.8, 13.6, 66, 51,  95),
          (-1, "22:58", "06:08",  74, 243, 104,  9, 80, 95.6, 13.8, 61, 52, 118),
          (-2, "23:10", "06:05",  68, 240,  98,  9, 77, 96.1, 13.9, 63, 51, 132),
          (-3, "22:41", "06:12",  92, 236, 113, 10, 86, 95.9, 13.5, 65, 50, 121),
          (-4, "23:54", "06:02",  55, 219,  78, 16, 64, 95.2, 14.3, 54, 55, 158),
          (-5, "22:33", "06:20",  96, 242, 117, 12, 89, 96.0, 13.4, 67, 50,  96),
          (-6, "23:22", "07:28",  81, 268, 121, 16, 85, 95.7, 13.7, 62, 52,  88),
          (-7, "23:05", "07:10",  84, 262, 122, 17, 83, 95.9, 13.6, 60, 53, 104)]
nights = []
for n, bed, wake, deep, light, rem, awake, score, spo2, resp, hrv, rhr, debt in NIGHTS:
    asleep = deep + light + rem
    a, b = (int(x[:2]) * 60 + int(x[3:]) for x in (bed, wake))
    assert (b - a) % 1440 == asleep + awake, bed
    e = {"date": iso(day(n)), "source": "garmin", "bedtime": bed, "wake_time": wake}
    if n == 0: e["asleep"] = f"{asleep // 60}h{asleep % 60:02d}m"
    e.update(asleep_min=asleep, deep_min=deep, light_min=light, rem_min=rem, awake_min=awake, score=score)
    if n > -3: e.update(spo2_avg=spo2, respiratory_rate=resp)
    e.update(hrv_ms=hrv, resting_hr=rhr, sleep_debt_min=debt); nights.append(e)
last = nights[0]
night = {**{k: v for k, v in last.items() if k != "asleep"}, "spo2_min": 91,
         "score_factors": {"overall": "good", "duration": "good", "deep": "good", "light": "excellent", "rem": "excellent",
                           "awakenings": "good", "restlessness": "fair", "stress": "excellent"}}
STAGES = [("light", 4), ("deep", 28), ("light", 17), ("rem", 9), ("light", 24), ("deep", 41), ("awake", 2), ("light", 22), ("rem", 21), ("light", 36),
          ("deep", 19), ("light", 18), ("rem", 27), ("light", 48), ("rem", 34), ("awake", 3), ("light", 41), ("rem", 38), ("light", 27)]
levels, t = {"rem": [], "deep": [], "awake": [], "light": []}, epoch(day(-1), 22, 52)
for stage, minutes in STAGES:
    levels[stage].append({"startTimeInSeconds": t, "endTimeInSeconds": t + minutes * 60}); t += minutes * 60
for stage in levels: assert sum(x["endTimeInSeconds"] - x["startTimeInSeconds"] for x in levels[stage]) / 60 == last[f"{stage}_min"], stage
daily = [{"date": e["date"], "restingHr": e["resting_hr"], "hrv": e["hrv_ms"], "respiratoryRate": NIGHTS[i][9], "sleepDurationMin": e["asleep_min"],
          "sleepScore": e["score"], "sleepDebtMin": e["sleep_debt_min"], "sleepNeedMin": 480, "hrvBaseline60d": 61.8, "rhrBaseline60d": 52.4,
          "baselineSpread": {"respiratoryRate": {"mean": 13.7}}} for i, e in enumerate(nights[:7])][::-1]
for e in nights:
    r = next(r for r in rows if r["date"] == e["date"]); r.update(restingHr=e["resting_hr"], hrv=e["hrv_ms"])
for r in rows: r.pop("_atl")

readiness = {"status": "ok", "as_of": iso(day(-1)), "night_of": "Thursday 2026-11-26 (asleep 22:58)", "recovery_score": 61,
             "recovery_components": {"hrv": -0.6, "rhr": 0.7, "sleepContribution": 2.4, "sleepDebt": -4.8}, "readiness_score": 58, "verdict": "easy",
             "readiness_call": {"call": "train", "why": "HRV is not 1 SD or more below"},
             "context": {"hrv": 61, "hrv_baseline_60d": 62, "hrv_z": -0.12, "resting_hr": 52, "rhr_baseline_60d": 52, "rhr_z": -0.2,
                         "respiratory_rate": 13.8, "sleep_debt_min": 118},
             "adjusted_zones": {"rationale": "x", "lthr": LTHR, "lthr_run": LTHR_RUN, "ftp": FTP,
                                "hr": {"adjusted": {"z1Max": 122, "z2Max": 141, "z3Max": 158, "z4Max": LTHR}},
                                "hr_run": {"adjusted": {"z1Max": 125, "z2Max": 145, "z3Max": 162, "z4Max": LTHR_RUN}},
                                "power": {"adjusted": {f"z{i + 1}Max": round(FTP * f, 2) for i, f in enumerate((0.55, 0.75, 0.9, 1.05, 1.2, 1.5))}}}}

# ---------- Einheiten von heute ----------
RIDE_SEC, RIDE_M, AVG, NP = 4320, 28412.6, 168, 194
load_today = round((NP / FTP) ** 2 * RIDE_SEC / 36, 1)
def zones(total, *z): return {"total": hms(total), "zones": {f"z{i + 1}": {"time": hms(s) if s else "0s", "pct": round(s * 100 / total)} for i, s in enumerate(z)}}
mmp = [(60, 318.4), (300, 252.1), (600, 241.7), (1200, 221.6), (1800, 209.3), (2700, 194.8), (3600, 176.5)]
def ride(name, wind):
    return {"status": "ok", "activity": {
        "date": iso(TODAY), "source": "garmin", "sourceActivityId": "10000000001", "sportType": "Ride", "name": name, "elapsedSec": RIDE_SEC,
        "distanceMeters": RIDE_M, "elevationGainM": 164, "startTimeSec": epoch(TODAY, 7, 50), "trainingLoad": load_today, "avgPower": AVG, "normalizedPower": NP,
        "maxPower": 742, "avgHr": 146, "maxHr": 167, "powerZones": dict(z1=1120, z2=1230, z3=810, z4=690, z5=310, z6=125, z7=35),
        "hrZones": zones(RIDE_SEC, 360, 1470, 1740, 750, 0), "avgCadence": 88, "durationDisplay": hms(RIDE_SEC), "distanceDisplay": f"{RIDE_M / 1000:.2f}km"},
        "mean_max_peaks": {"power": [{"durationSec": s, "bestValue": w} for s, w in mmp]}, "stream_analysis": {"wind": wind}, "energy_kcal": 745,
        "derived_metrics": {"intensity_factor": round(NP / FTP, 2)}}
ride_detail = ride("Morgenrunde", {"mean_speed_kph": 12.4, "from_compass": "SW", "max_gust_kph": 26, "distance_share": {"head": 0.71, "tail": 0.06, "cross": 0.23}})
ride_detail["stream_analysis"]["best_efforts"] = {"metric": "power", "unit": "watts", "efforts": [{"duration_sec": s, "value": w} for s, w in
    [(5, 668), (30, 421), (60, 318), (300, 252), (1200, 222), (3600, 177)]]}
ride_detail["derived_metrics"].update(basis={"ftp_watts": FTP}, variability_index=round(NP / AVG, 2))
ride_tail = ride("Feierabendrunde", {"mean_speed_kph": 14.1, "from_compass": "SW", "max_gust_kph": 29, "distance_share": {"head": 0.04, "tail": 0.74, "cross": 0.22}})

STRENGTH_ID = "a1b2c3d4-0000-4000-8000-000000000001"
exercises = [("Kurzhantelrudern", [(10, 14, "warmup"), (10, 18, "warmup"), (12, 22), (10, 22)]), ("Latzug (Kabel)", [(12, 45), (10, 50), (10, 50)]),
             ("Bankdrücken (Kurzhantel)", [(10, 20), (10, 20), (8, 22)]), ("Liegestütze", [(18, None), (15, None), (12, None)]),
             ("Schulterdrücken (Kurzhantel)", [(12, 12)]), ("Seitheben (Kurzhantel)", [(15, 6), (15, 6)]), ("Face Pull (Kabel)", [(15, 18), (15, 18)]),
             ("Bizepscurl (Kurzhantel)", [(12, 10), (10, 12)])]
def sets(l): return [{"i": i + 1, "reps": s[0], "type": s[2] if len(s) > 2 else "normal", **({"weightKg": s[1]} if s[1] else {})} for i, s in enumerate(l)]
def volume(l): return sum(s[0] * (s[1] or 0) for s in l if len(s) < 3)
total = sum(volume(l) for _, l in exercises)
strength = {"status": "ok", "activity": {
    "date": iso(TODAY), "source": "hevy", "sourceActivityId": STRENGTH_ID, "sportType": "Strength", "name": "Kraft – Oberkörper", "startTimeSec": epoch(TODAY, 6, 50),
    "trainingLoad": 42, "totalVolume": total, "totalSets": sum(len(l) for _, l in exercises), "total_volume_display": f"{total:,} kg", "durationDisplay": "48m30s",
    "strengthExercises": [{"name": n, "sets": sets(l), "volumeKg": volume(l)} for n, l in exercises]}}
activities = {"status": "ok", "activity": {"date": "TODAY", "source": "garmin", "sourceActivityId": "10000000001", "sportType": "Ride", "name": "Morgenrunde",
              "elapsedSec": RIDE_SEC, "trainingLoad": load_today, "avgPower": AVG, "avgHr": 146, "durationDisplay": hms(RIDE_SEC), "distanceDisplay": f"{RIDE_M / 1000:.2f}km"},
              "other_activities_on_date": [
    {"source": "garmin", "source_activity_id": "10000000002", "sport_type": "Ride", "name": "Feierabendrunde", "duration_display": "1h09m20s", "distance_display": "26.93km"},
    {"source": "rouvy", "source_activity_id": "demo-ride-0001", "sport_type": "Ride", "name": "Indoor-Intervalle", "duration_display": "1h15m00s", "distance_display": "38.60km"},
    {"source": "hevy", "source_activity_id": "a1b2c3d4", "sport_type": "Strength", "name": "Kraft – Oberkörper", "duration_display": "48m30s", "distance_display": None}]}

RUN_SEC, RUN_M = 2900, 10040
run_detail = {"status": "ok", "activity": {
    "date": iso(day(-2)), "source": "garmin", "sourceActivityId": "demo-run-0001", "sportType": "Run", "name": "Tempodauerlauf – 10 km", "elapsedSec": RUN_SEC, "distanceMeters": RUN_M,
    "elevationGainM": 48, "startTimeSec": epoch(day(-2), 17, 20), "trainingLoad": 58.1, "avgHr": 159, "maxHr": 174, "avgCadence": 172, "avgStrideLengthM": 1.21,
    "avgPaceDisplay": pace(289), "hrZones": zones(RUN_SEC, 180, 610, 1240, 870, 0), "durationDisplay": hms(RUN_SEC), "distanceDisplay": f"{RUN_M / 1000:.2f}km"},
    "mean_max_peaks": {"pace": [{"durationSec": s, "paceDisplay": pace(p)} for s, p in ((60, 249), (300, 258), (600, 263), (1200, 272))]},
    "stream_analysis": {"wind": {"mean_speed_kph": 9.6, "from_compass": "SW", "max_gust_kph": 19, "distance_share": {"head": 0.33, "tail": 0.38, "cross": 0.29}}},
    "distance_bests": {"efforts": [{"distance": "1k", "time": "4:14", "elapsed_sec": 254.0}, {"distance": "mile", "time": "6:56", "elapsed_sec": 416.0},
                                   {"distance": "5k", "time": "22:55", "elapsed_sec": 1375.0}, {"distance": "10k", "time": "48:08", "elapsed_sec": 2888.0}]},
    "energy_kcal": 742, "derived_metrics": {"intensity_factor": 0.88}}

# Bahnen: gleichmäßig gebaut, dazu alles, was beim Auswerten stören kann (Pause, Fehlwende, Brust, Splitter)
laps = [f"freestyle {58 + i}.0s" for i in range(8)] + ["rest 20.0s", "freestyle 49.0s", "freestyle 51.0s", "freestyle 19.4s"] + ["freestyle 57.0s"] * 4 + \
       ["freestyle 0.9s", "freestyle 29.0s", "breaststroke 78.0s", "freestyle 68.0s"]
def lap(i, s):
    style, sec = s.split(" "); v = float(sec[:-1])
    if style == "rest" or v < 5: return f"#{i} {s}"
    p = f"{int(v * 2) // 60}:{int(v * 2) % 60:02d}/100m"
    if i == 18: return f"#{i} {s} {p} 14str swolf43 cad29 false-turn?"
    return f"#{i} {s} {p} " + ("42str swolf120 cad32" if style == "breaststroke" else "25str swolf84 cad26")
SWIM_SEC = 1800
swim_detail = {"status": "ok", "activity": {
    "date": iso(day(-6)), "sportType": "Swim", "name": "Schwimmbad", "distanceMeters": 1300, "poolLengthMeters": 50, "poolLengths": [lap(i + 1, s) for i, s in enumerate(laps)],
    "source": "garmin", "sourceActivityId": "demo-swim-0001", "elapsedSec": SWIM_SEC, "durationDisplay": hms(SWIM_SEC), "distanceDisplay": "1.30km",
    "startTimeSec": epoch(day(-6), 11, 15), "trainingLoad": 33, "avgHr": 133, "maxHr": 152, "hrZones": zones(SWIM_SEC, 290, 1040, 400, 70, 0)}}

# ---------- Listen der letzten Wochen ----------
S = lambda n, sport, name, dur, km=None: {"date": iso(day(n)), "sport": sport, "name": name, **({"distance": f"{km} km"} if km else {}), "duration": dur}
recap = [S(-12, "ride", "Arbeitsweg", "1:02:00", "24.6"), S(-12, "ride", "Arbeitsweg zurück", "1:04:30", "25.2"), S(-11, "run", "Lauf", "51:20", "9.2"),
         S(-10, "ride", "Arbeitsweg", "1:01:00", "24.5"), S(-10, "strength", "Kraft – Oberkörper", "42:00"), S(-9, "swim", "Schwimmbad", "52:10", "2.40"),
         S(-8, "ride", "Arbeitsweg", "2:05:00", "49.4"), S(-7, "ride", "Lange Ausfahrt", "4:38:00", "118.4"), S(-6, "swim", "Schwimmbad", "1:12:30", "3.60"),
         S(-6, "run", "Lockerer Lauf", "43:30", "7.3")]
swims = [S(n, "swim", "Schwimmbad", d, km) for n, km, d in ((-6, "3.60", "1:12:30"), (-9, "2.40", "52:10"), (-13, "3.00", "1:02:45"), (-16, "2.20", "46:20"),
                                                            (-18, "1.80", "38:55"), (-23, "2.00", "43:30"))]
KM = (28.4, 26.9)
routes = []
for i in range(14):
    for name, km, sec in (("Morgenrunde", KM[0], 4380), ("Feierabendrunde", KM[1], 4180)):
        w = rnd.randint(158, 172)
        routes.append({"activityName": name, "activityType": "ROAD_BIKING", "distanceInMeters": km * 1000, "durationInSeconds": sec + rnd.randint(-160, 160) + i * 9,
                       "local_date": iso(day(-5 * i)), "averageHeartRateInBeatsPerMinute": rnd.randint(141, 149), "power": {"avg_watts": w, "normalized_watts": round(w * 1.14)}})

# ---------- Kraft über die Wochen ----------
hevy = [{"start_time": f"{iso(day(-7 * i))}T{'05:50:00' if i == 0 else '16:30:00'}+00:00", "exercises": [
    {"title": "Kurzhantelrudern", "sets": ([{"type": "warmup", "weight_kg": 14, "reps": 10}, {"type": "normal", "weight_kg": 22, "reps": 12}, {"type": "normal", "weight_kg": 22, "reps": 10}]
                                           if i == 0 else [{"type": "normal", "weight_kg": 22 if i < 4 else 20, "reps": 12 - i % 4}])},
    *([{"title": "Bankdrücken (Kurzhantel)", "sets": [{"type": "normal", "weight_kg": 20, "reps": 10}]}] if i == 0 else
      [{"title": "Beinpresse (Maschine)", "sets": [{"type": "normal", "weight_kg": 130 - 5 * i, "reps": 10}]}]),
    {"title": "Liegestütze", "sets": [{"type": "normal", "reps": r} for r in ((18, 15) if i == 0 else (18 - i,))]},
    {"title": "Schulterdrücken (Kurzhantel)", "sets": [{"type": "normal", "weight_kg": 12, "reps": 15 - i}]}]} for i in range(9)]

# ---------- Plan ----------
steady = lambda minutes, z=2: {"blocks": [{"kind": "steady", "durationSec": minutes * 60, "targetHrZone": z}]}
def swim(warm, drills, reps, m, cool):
    rest = {"kind": "rest", "durationSec": 20}
    return {"blocks": [{"kind": "warmup", "targetRpe": [2, 3], "distanceMeters": warm},
                       {"kind": "interval", "rest": rest, "work": {"kind": "steady", "label": "Abschlag / Faustschwimmen im Wechsel", "swimStroke": "drill", "distanceMeters": 50}, "repeats": drills},
                       {"kind": "interval", "rest": rest, "work": {"kind": "steady", "targetRpe": [3, 4], "swimStroke": "freestyle", "distanceMeters": m}, "repeats": reps},
                       {"kind": "cooldown", "targetRpe": [2, 3], "distanceMeters": cool}]}
legs = {"blocks": [{"kind": "strength", "exerciseName": "Beinpresse", "exerciseCategory": "SQUAT", "sets": 1, "reps": 12, "weightKg": 40, "isWarmup": True},
                   {"kind": "strength", "exerciseName": "Beinpresse", "exerciseCategory": "SQUAT", "sets": 3, "reps": 10, "weightKg": 85},
                   {"kind": "strength", "exerciseName": "Wadenheben sitzend", "exerciseCategory": "CALF_RAISE", "sets": 3, "reps": 15, "weightKg": 45},
                   {"kind": "strength", "exerciseName": "Plank", "exerciseCategory": "PLANK", "sets": 3, "durationSec": 40}]}
tempo = {"blocks": [{"kind": "warmup", "durationSec": 900, "targetRpe": [2, 3]},
                    {"kind": "interval", "repeats": 4, "work": {"kind": "steady", "durationSec": 480, "targetRpe": [6, 7], "label": "Tempo"}, "rest": {"kind": "rest", "durationSec": 240}},
                    {"kind": "cooldown", "durationSec": 720, "targetRpe": [2, 3]}]}
strides = {"blocks": [{"kind": "steady", "durationSec": 1620, "targetHrZone": 2},
                      {"kind": "interval", "repeats": 6, "work": {"kind": "steady", "durationSec": 20, "targetRpe": [7, 8], "label": "Steigerung"}, "rest": {"kind": "rest", "durationSec": 60}},
                      {"kind": "cooldown", "durationSec": 300, "targetHrZone": 1}]}
PLAN = [(-5, "Ride", "Lockere Radausfahrt – 1:45 h", 105, 78, "completed", None, None), (-4, "Rest", "Ruhetag", None, None, "completed", None, None),
        (-3, "Strength", "Kraft – Oberkörper", 40, 35, "completed", None, None), (-3, "Run", "Lockerer Lauf – 40 min", 40, 40, "skipped", steady(40), None),
        (-2, "Rest", "Ruhetag", None, None, "completed", None, None),
        (-1, "Swim", "Technik im Wasser – 1.600 m", 40, 36, "completed", swim(400, 6, 5, 150, 150),
         "1.600 m mit viel Technik: 400 m einschwimmen, 6×50 m Abschlag und Faustschwimmen im Wechsel, 5×150 m ruhiges Kraul, 150 m ausschwimmen. Zwischen den Bahnen je 20 s Pause."),
        (-1, "Run", "Dauerlauf – 45 min", 45, 46, "skipped", steady(45), None),
        (0, "Ride", "Grundlage auf der Rolle – 1:15 h", 75, 62, "completed", None, None),
        (1, "Strength", "Kraft – Beine & Rumpf", 40, 34, "planned", legs, None), (1, "Swim", "Ruhiges Schwimmen – 1.400 m", 35, 30, "planned", swim(300, 4, 5, 150, 150), None),
        (2, "Run", "Dauerlauf – 40 min", 40, 41, "planned", steady(40), None),
        (3, "Ride", "Tempofahrt – 4×8 min", 75, 74, "planned", tempo, "4×8 min zügig (RPE 6–7), dazwischen je 4 min locker rollen."),
        (4, "Strength", "Kraft – Oberkörper", 40, 35, "planned", None, None), (4, "Run", "Dauerlauf mit 6×20 s Steigerungen", 40, 43, "planned", strides, None),
        (5, "Swim", "Technik im Wasser – 2.000 m", 45, 42, "planned", swim(400, 8, 5, 200, 200), None), (5, "Ride", "Lockere Radausfahrt – 1:30 h", 90, 66, "planned", None, None),
        (6, "Run", "Dauerlauf – 45 min", 45, 46, "planned", steady(45), None), (7, "Ride", "Lange Ausfahrt – 3:45 h", 225, 158, "planned", None, None),
        (8, "Strength", "Kraft – Beine & Rumpf", 40, 34, "planned", legs, None), (8, "Swim", "Intervalle im Wasser – 8×100 m", 45, 48, "planned", None, None)]
plan = [{"session_id": f"{iso(day(n))}-{i}", "date": iso(day(n)), "sport": sport, "title": title, "targetDurationMin": m, "targetLoad": l, "status": st, "workoutBlocks": b,
         "description": text, "linkedActivityId": "demo-ride-0001" if n == 0 else None} for i, (n, sport, title, m, l, st, b, text) in enumerate(PLAN)]
far = []
for w in range(17):
    easy = 0.6 if w % 4 == 3 else 1.0
    for wd, load in ((1, 55), (3, 65), (5, 130), (6, 72 + 3 * w)): far.append({"date": iso(dt.date(2026, 11, 30) + dt.timedelta(days=7 * w + wd)), "sport": "Ride", "targetLoad": round(load * easy)})

# ---------- Auswertungen ----------
nov = [dt.date(2026, 11, 1) + dt.timedelta(days=i) for i in range(28)]
acute = sum(loads[day(-i)] or 0 for i in range(7)) / 7; chronic = sum(loads[d] or 0 for d in nov) / 28
balance = {"period": "2026-11-01 to 2026-11-28", "current": {"acwr": round(acute / chronic, 2), "acwr_zone": "sweet_spot", "monotony": 1.2, "strain_foster": 582.4, "ramp_rate": 1.4,
           "sport_load_split": {"ride": 0.58, "run": 0.17, "swim": 0.18, "strength": 0.07}},
           "daily_loads": [{"date": iso(d), "load": None if i == 0 else loads[d], "acwr": None if i < 20 else round(0.94 + 0.02 * (i - 20) + rnd.uniform(-0.03, 0.03), 2)} for i, d in enumerate(nov)]}
def weeks(base, step, digits=3): return [{"week_start": iso(dt.date(2026, 9, 7) + dt.timedelta(days=7 * i)), "sessions": rnd.randint(1, 4), "ef_median": round(base + step * i + rnd.uniform(-0.02, 0.02), digits)} for i in range(12)]
def eff(sport, unit, base, step, **trend):
    w = weeks(base, step); return {"sport": sport, "ef_unit": unit, "sessions_used": sum(x["sessions"] for x in w), "weekly": w, "trend": trend}
efficiency = {"sports": [eff("ride", "W per bpm", 1.262, 0.005, label="improving", ef_change_pct=3.9, hr_shift_bpm=-1),
                         eff("run", "m/min per bpm", 1.284, 0.001, label="stable", ef_change_pct=0.7, hr_shift_bpm=-6)]}
def week(a, e, m, h, hours, s, el): return {"week_start": a, "easy_pct": e, "moderate_pct": m, "hard_pct": h, "hours": hours, "sessions": s, "eligible_sessions": el}
intensity = {"window": {"start": "2026-11-01", "end": "2026-11-28"}, "overall": {"easy_pct": 79, "moderate_pct": 13, "hard_pct": 8, "hours": 36.4, "sessions": 27, "eligible_sessions": 23},
             "weekly": [week("2026-11-02", 82, 11, 7, 10.4, 7, 6), week("2026-11-09", 76, 15, 9, 11.2, 8, 7), week("2026-11-16", 78, 14, 8, 12.4, 9, 8), week("2026-11-23", 83, 10, 7, 2.4, 3, 2)],
             "excluded": {"non_endurance_sessions": 4, "endurance_sessions_without_zone_data": 4}, "status": "ok"}
RIDE_H, SWIM_H, RUN_H, GYM_H = 14.2, 3.7, 2.0, 1.3
hours = round(RIDE_H + SWIM_H + RUN_H + GYM_H, 1)
day_best = {"ride": {"best_day": {"date": iso(day(-7)), "distance_display": "118.4km"}}, "swim": {"best_day": {"date": iso(day(-6)), "distance_display": "3.6km"}},
            "run": {"best_day": {"date": iso(day(-11)), "distance_display": "9.2km"}}}
week16 = {"Ride": 9.8, "Run": 1.6, "Strength": 0.7, "Swim": 2.1}
training = {"period": "2026-11-14 to 2026-11-27", "range_totals": {
    "from": "2026-11-14", "to": "2026-11-27", "hours": hours, "load": sum(loads[day(-i)] or 0 for i in range(1, 15)), "sessions": 16,
    "by_sport": {"Ride": RIDE_H, "Swim": SWIM_H, "Run": RUN_H, "Strength": GYM_H}, "by_sport_distance_display": {"Ride": "353.1km", "Swim": "10.6km", "Run": "21.1km"},
    "hours_per_week": hours / 2, "rate_span": {"weeks": 2}, "by_sport_hours_per_week": {"Ride": RIDE_H / 2, "Swim": SWIM_H / 2, "Run": RUN_H / 2, "Strength": GYM_H / 2}},
    "plan_adherence": {"planned_graded": 18, "completed": 14, "missed": 4, "completion_pct": 78, "key_sessions": {"completed": 4, "missed": 0}, "missed_sessions": [
        {"date": "2026-11-15", "title": "Kraft – Beine & Rumpf", "sport": "Strength"}, {"date": "2026-11-18", "title": "Dauerlauf mit 6×20 s Steigerungen", "sport": "Run"},
        {"date": "2026-11-25", "title": "Lockerer Lauf – 40 min", "sport": "Run"}, {"date": "2026-11-27", "title": "Dauerlauf – 45 min", "sport": "Run"}]},
    "weekly_volume": [{"week": "2026-11-02", "hours": 11.4, "by_sport": {"Ride": 8.0, "Swim": 1.9, "Run": 1.5}}, {"week": "2026-11-09", "hours": 12.2, "by_sport": {"Ride": 8.6, "Swim": 2.2, "Run": 1.4}},
                      {"week": "2026-11-16", "hours": round(sum(week16.values()), 1), "by_sport": week16},
                      {"week": "2026-11-23", "hours": 3.0, "by_sport": {"Ride": 1.8, "Strength": 0.6, "Swim": 0.6}, "is_partial_week": True, "days_covered": 5}],
    "hr_zones": {"total_hours": 17.5, "zones": {"z1": {"hours": 2.1, "pct": 12}, "z2": {"hours": 11.4, "pct": 65}, "z3": {"hours": 3.0, "pct": 17}, "z4": {"hours": 0.9, "pct": 5}, "z5": {"hours": 0.1, "pct": 1}}},
    "daily_records": {"by_sport": day_best}}
year_sport = {"Ride": 214.6, "Run": 61.8, "Swim": 32.5, "Strength": 21.5, "Walk": 8.0}
year = {"period": "2026-01-01 to 2026-11-29", "pmc": {"window": {"start": {"date": "2026-01-01", "ctl": 24.1}, "end": {"date": "2026-11-29", "ctl": rows[-1]["ctl"]}}, "ctl_frame": {"high": frame["high"]}},
        "range_totals": {"hours": round(sum(year_sport.values()), 1), "load": 16120, "sessions": 296, "hours_per_week": 7.11, "by_sport": year_sport,
                         "by_sport_distance_display": {"Ride": "5536.4km", "Run": "672.8km", "Swim": "94.3km", "Walk": "38.6km"}},
        "plan_adherence": {"planned_graded": 188, "completed": 149, "missed": 39, "completion_pct": 79, "key_sessions": {"completed": 41, "missed": 6}}, "_volume_coverage": "PARTIAL",
        "weekly_volume": [{"week": "2026-10-12", "hours": 10.9, "sessions": 8, "by_sport": {"Ride": 7.4, "Run": 2.6, "Strength": 0.9}},
                          {"week": "2026-11-16", "hours": round(sum(week16.values()), 1), "sessions": 10, "by_sport": week16}],
        "daily_records": {"by_sport": {"ride": {"best_day": {"date": "2026-08-09", "distance_display": "161.3km"}}, "run": {"best_day": {"date": "2026-09-13", "distance_display": "19.4km"}}, "swim": day_best["swim"]}},
        "wellness": {"hrv_avg": 60.4, "rhr_avg": 53, "sleep_avg_hours": 7.4, "days_tracked": 318}}
older = {"weekly_volume": [{"week": "2026-05-04", "hours": 15.6, "sessions": 9, "by_sport": {"Ride": 11.8, "Run": 3.8}}, {"week": "2026-10-12", "hours": 10.9, "sessions": 8, "by_sport": {"Ride": 7.4}}]}
curve = lambda *p: {"points": [{"durationSec": s, "bestValue": v} for s, v in p]}
same = ((1200, 261.4), (1800, 247.2), (2700, 239.6), (3600, 233.3))      # in den letzten 90 Tagen so gut wie im ganzen Jahr
curves = {"power90": curve((60, 452.6), (300, 291.3), (600, 272.5), *same, (5400, 205.1)), "power365": curve((60, 452.6), (300, 306.8), (600, 284.1), *same, (5400, 214.9)),
          "pace90": curve((300, 239), (600, 250), (1200, 260), (1800, 265), (3600, 281)), "pace365": curve((300, 233), (600, 246), (1200, 256), (1800, 265), (3600, 281))}

# ---------- Wetter für morgen: trocken am Morgen, Regen am Nachmittag ----------
temps = [1.8, 1.6, 1.5, 1.3, 1.4, 1.6, 1.9, 2.3, 2.9, 3.6, 4.2, 4.8, 5.1, 5.3, 5.0, 4.6, 4.1, 3.8, 3.6, 3.4, 3.3, 3.1, 2.9, 2.8]
prob = [0, 0, 0, 0, 0, 0, 2, 3, 3, 5, 8, 14, 22, 35, 52, 68, 79, 82, 80, 66, 45, 28, 16, 9]
wind = [round(9 + 3.5 * abs(((i + 5) % 12) - 6) / 6 + rnd.uniform(-0.6, 0.6), 1) for i in range(24)]
weather = {"location": "Musterstadt, Germany", "hourly": {
    "time": [f"{iso(day(1))}T{h:02d}:00" for h in range(24)], "temperature_2m": temps, "apparent_temperature": [round(x - 3.6 - (i % 3) * 0.2, 1) for i, x in enumerate(temps)],
    "precipitation_probability": prob, "precipitation": [0 if p < 35 else round((p - 30) / 40, 1) for p in prob], "wind_speed_10m": wind, "wind_gusts_10m": [round(w * 1.9, 1) for w in wind]}}

# ---------- Profil, Ziele, Kalender ----------
POOL = """Bahnenbelegung Stadtbad Musterstadt
- Mo: Frühschwimmen 6:30-8:00 (Bahnen 1-3); Öffentlich ca. 16:00-18:00
- Di: Öffentlich 12:00-14:30 (Bahn 2); Vereinstraining 19:00-20:30 (Bahnen 3-5)
- Mi: Frühschwimmen 6:30-8:00; Öffentlich 17:00-19:30
- Do: Öffentlich 14:00-17:00 (Bahnen 1-4, ab 16:00 alle); Vereinstraining 20:00-21:30
- Fr: Frühschwimmen 6:30-8:00 (Bahnen 1-3); Öffentlich 15:00-18:00
- Sa: Öffentlich 10:00-13:00
- So: Öffentlich 11:00-14:00 (Bahnen 1-3); Abendschwimmen 17:30-19:00
Pool 50 m."""
profile = {"memory": {"files": [{"slug": "swim-pool-schedule", "content": POOL}, {"slug": "nutrition", "content": "Carb powder: 1 serving = 45 g powder, 42 g carbohydrate. Electrolyte tablet: 300 mg sodium each."},
                                {"slug": "personal", "content": "- Name: Alex"}]}}
MAIN = f"- A-race: Langdistanz Musterstadt (Langdistanz-Triathlon) - {RACE} - Zielzeit gesamt 11-13h"
goals = {"memory": {"files": [{"slug": "goals", "content": f"{MAIN}, gleichmäßig durchkommen.\n{MAIN}. Ziel-CTL 95 als Trainingsziel."}]}}
structured = {"memory": {"files": [{"slug": "goals", "content": f"{MAIN}, gleichmäßig durchkommen. Ziel-CTL 95 als Trainingsziel."}]}, "goals": [
    {"race_name": "Volkstriathlon Musterstadt", "race_date": "2027-06-20", "sport": "Triathlon", "priority": "B", "goal_type": "race", "target_ctl": None, "notes": "Volkstriathlon am See"},
    {"race_name": "Langdistanz Musterstadt", "race_date": RACE, "sport": "Tri", "priority": "A", "goal_type": "race", "target_ctl": 105, "notes": "Zielzeit gesamt 11–13 Stunden, gleichmäßig durchkommen."}]}
def event(name, a, b, **more): return {"summary": name, "status": "confirmed", "start": {"dateTime": f"{iso(day(1))}T{a}:00+01:00"}, "end": {"dateTime": f"{iso(day(1))}T{b}:00+01:00"}, **more}
calendar = {"items": [event("Zahnarzt", "09:30", "10:30"), event("Familienessen", "12:30", "15:00"),
                      {"summary": "Ruhiges Schwimmen – 1.400 m (35 min)", "status": "confirmed", "start": {"date": iso(day(1))}, "end": {"date": iso(day(2))}, "planMirror": True},
                      event("Lauf (35 min)", "13:00", "13:35", planMirror=True)]}

for name, data in {
    "activities": activities, "analysis_balance": balance, "analysis_efficiency": efficiency, "analysis_intensity": intensity,
    "anomalies": {"anomalies": [{"metric": "rhr", "zScore": 2.4, "direction": "up", "date": "2026-11-16"}]}, "calendar": calendar, "curves": curves, "daily": {"rows": daily}, "goals": goals,
    "hevy": {"workouts": hevy}, "history": {"rows": rows}, "night": night, "night_timeline": {"calendarDate": iso(TODAY), "sleepLevelsMap": levels},
    "perf": {"stored_ftp_watts": FTP, "ftp_watts": 248.33, "running": {"raceEquivalents": {"5k": "21m36s", "10k": "45m02s", "marathon": "3h31m20s", "half_marathon": "1h39m50s"}, "storedSwimThresholdPaceSecPer100m": SWIM}},
    "plan120": {"sessions": far}, "plan_weeks": {"sessions": plan}, "pmc": pmc, "profile_mem": profile, "readiness": readiness, "recap_sessions": {"sessions": recap}, "ride_detail": ride_detail,
    "routes": {"activities": routes}, "run_detail": run_detail, "sleep": {"nights": nights}, "strength_detail": strength, "swim_detail": swim_detail, "swim_sessions": {"sessions": swims},
    "training": training, "weather": weather, "year": year, "year_older": older}.items(): demo[name] = data

# ---------- Nur für Tests ----------
test["goals_structured"], test["ride_detail_tail"] = structured, ride_tail
test["plan"] = {"sessions": [{"date": "TODAY", "sport": "Ride", "title": "Grundlage auf der Rolle – 1:15 h", "targetDurationMin": 75, "status": "completed", "linkedActivityId": "demo-ride-0001", "execution": "DONE"},
                             {"date": "TOMORROW", "sport": "Run", "title": "Dauerlauf – 30 min", "targetDurationMin": 30, "status": "planned", "linkedActivityId": None}]}
test["watch"] = [f"{s['date']}|{s['title']}" for s in plan if s["date"] >= iso(TODAY)]
# Plan mit englischen, Einheit mit deutschen Übungsnamen: 19 Sätze geplant, 16 gemacht
gym = [("Goblet Squat", "Goblet Squat", "SQUAT", 3, (8, 12), None, [(12, 18), (10, 18), (10, 18)]),
       ("Rumänisches Kreuzheben (Kurzhantel)", "Romanian Deadlift (Dumbbell)", "DEADLIFT", 3, (8, 12), 22, [(12, 22), (12, 22), (10, 22)]),
       ("Step-up (Kurzhantel)", "Step Up (Dumbbell)", "LUNGE", 2, (8, 12), None, [(12, 8), (10, 8)]),
       ("Wadenheben stehend", "Standing Calf Raise", "CALF_RAISE", 3, (12, 15), None, [(20, None), (18, None)]),
       ("Beckenheben", "Glute Bridge", "HIP_RAISE", 3, (10, 15), None, [(15, None), (14, None)]),
       ("Plank", "Plank", "PLANK", 3, 45, None, [55, 50, 40]), ("Vierfüßlerstand diagonal", "Bird Dog", "HIP_STABILITY", 2, (8, 10), None, [(9, None)])]
def done(l): return [{"i": i + 1, "type": "normal", "durationSec": s} for i, s in enumerate(l)] if isinstance(l[0], int) else sets(l)
vol = lambda l: 0 if isinstance(l[0], int) else volume(l)
test["strength_hevy_detail"] = {"status": "ok", "activity": {
    "id": "s1", "date": "2026-12-05", "source": "hevy", "sourceActivityId": "hevy-demo-1", "sportType": "Strength", "name": "Kraft – Beine & Rumpf", "startTimeSec": epoch(dt.date(2026, 12, 5), 17, 0), "trainingLoad": 41,
    "totalVolume": sum(vol(g[6]) for g in gym), "totalSets": sum(len(g[6]) for g in gym), "strengthExercises": [{"name": g[0], "sets": done(g[6]), "volumeKg": vol(g[6]), "workingSets": len(g[6])} for g in gym],
    "durationDisplay": "34m20s"}}
test["strength_hevy_plan"] = {"session_id": "p1", "date": "2026-12-05", "sport": "Strength", "title": "Kraft – Beine & Rumpf", "status": "completed", "linkedActivityId": "hevy-demo-1", "targetDurationMin": 40, "targetLoad": 44,
    "workoutBlocks": {"blocks": [{"kind": "strength", "sets": g[3], **({"durationSec": g[4]} if isinstance(g[4], int) else {"reps": g[4][0], "repRange": list(g[4])}), "exerciseName": g[1], "exerciseCategory": g[2],
                                  **({"weightKg": g[5]} if g[5] else {})} for g in gym]}, "execution": "PARTIAL"}

files = {os.path.join(d, n + ".json"): json.dumps(j, ensure_ascii=False) + "\n" for d, group in ((DEMO, demo), (TEST, {**demo, **test})) for n, j in group.items()}
if "--check" in sys.argv:
    bad = [os.path.relpath(f, ROOT) for f, text in files.items() if not os.path.exists(f) or open(f, encoding="utf-8").read() != text]
    print("Beispieldaten passen zum Skript" if not bad else "Weichen ab: " + ", ".join(bad)); sys.exit(1 if bad else 0)
for f, text in files.items():
    with open(f, "w", encoding="utf-8") as out: out.write(text)
print(f"{len(files)} Dateien geschrieben · CTL gestern {pmc['ctl']}, ATL {pmc['atl']}, Form {pmc['tsb']:+} · Bestwert {best['ctl']} am {best['date']} · heute {rows[-1]['ctl']} · ACWR {balance['current']['acwr']}")
