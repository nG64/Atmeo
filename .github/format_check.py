#!/usr/bin/env python3
"""
Format-Check gegen athletedata: ruft die Tools ab, die atmeo liest, und prüft nur den AUFBAU der Antworten
(welche Felder es gibt und welche Art sie haben). Inhalte – Werte, Termine, Notizen – werden nie ausgegeben.

Schlägt fehl (Exit 1), wenn sich ein Format so geändert hat, dass die App es nicht mehr wie erwartet lesen kann.
Braucht ATHLETEDATA_API_KEY. Lokal: ATHLETEDATA_API_KEY=… python3 .github/format_check.py
"""
import datetime, json, os, sys, time, urllib.error, urllib.request

ENDPOINT = os.environ.get("ATHLETEDATA_ENDPOINT", "https://mcp.athletedata.health/mcp")
KEY = os.environ.get("ATHLETEDATA_API_KEY", "").strip()
# Beim Release: fehlender oder abgelehnter Key nur als Warnung, damit ein Secret-Problem kein Update blockiert.
# Echte Format-Änderungen blockieren weiterhin.
SOFT_AUTH = os.environ.get("FORMAT_SOFT_AUTH") == "true"
today = datetime.date.today()
d = lambda n: (today + datetime.timedelta(days=n)).isoformat()

# Typen: obj, list, str, num, bool, null.  Pfad: a.b, [] = jedes Element einer Liste, ? am Ende = darf fehlen.
O, L, S, N, B, Z = "obj", "list", "str", "num", "bool", "null"
CHECKS = {
    ("get_readiness_today", ()): [("readiness_score?", {N, Z}), ("verdict?", {S, Z}), ("context?", {O, Z}),
                                  ("context.hrv_z?", {N, Z}), ("context.rhr_z?", {N, Z}), ("readiness_call?", {O, Z}), ("as_of?", {S, Z})],
    ("get_pmc_status", ()): [("ctl?", {N, Z}), ("atl?", {N, Z}), ("tsb?", {N, Z}), ("date?", {S, Z})],
    ("get_sleep", (("days", 3),)): [("nights", {L}), ("nights[]", {O}), ("nights[].date", {S}), ("nights[].asleep_min?", {N, Z}),
                                    ("nights[].score?", {N, Z})],
    ("get_planned_workouts", (("start_date", d(0)), ("end_date", d(7)))): [
        ("sessions", {L}), ("sessions[]", {O}), ("sessions[].date", {S}), ("sessions[].sport?", {S, Z}), ("sessions[].title?", {S, Z}),
        ("sessions[].targetDurationMin?", {N, Z}), ("sessions[].workoutBlocks?", {O, Z}), ("sessions[].workoutBlocks.blocks?", {L}),
        ("sessions[].workoutBlocks.blocks[]", {O}), ("sessions[].workoutBlocks.blocks[].kind?", {S}),
        ("sessions[].workoutBlocks.blocks[].durationSec?", {N, Z}), ("sessions[].workoutBlocks.blocks[].targetFtpPct?", {L, N, Z}),
        ("sessions[].workoutBlocks.blocks[].work?", {O}), ("sessions[].workoutBlocks.blocks[].rest?", {O}),
        ("sessions[].workoutBlocks.blocks[].repeats?", {N})],
    ("get_activity_detail", (("date", d(-1)),)): [("activity?", {O, Z}), ("other_activities_on_date?", {L, Z}),
                                                  ("other_activities_on_date[]", {O})],
    ("google_calendar_get_events", (("time_min", d(0) + "T00:00:00Z"), ("time_max", d(2) + "T00:00:00Z"), ("max_results", 50))): [
        ("items?", {L}), ("items[]", {O, S}), ("events?", {L}), ("events[]", {O, S})],
    ("get_daily_metrics", (("days", 7),)): [("rows", {L}), ("rows[]", {O}), ("rows[].date", {S})],
    ("get_athlete_context", (("include_metrics", False), ("topics", ("location", "personal")))): [
        ("memory?", {O}), ("memory.files?", {L}), ("memory.files[]", {O}), ("memory.files[].slug", {S}), ("memory.files[].content?", {S, Z}),
        ("goals?", {L, Z}), ("goals[]", {O}), ("goals[].race_date?", {S, Z}), ("goals[].priority?", {S, Z})],
    ("food_log_get", (("start_date", d(-3)), ("end_date", d(0)))): [("entries?", {L}), ("entries[]", {O})],
    ("nutrition_targets_get", ()): [("targets?", {O, Z}), ("today?", {O, Z})],
    ("get_analytics_summary", (("days", 28),)): [("weekly_volume?", {L}), ("weekly_volume[]", {O}), ("by_sport?", {O, Z})],
    ("get_power_curve", (("window_days", 90),)): [("points?", {L}), ("points[]", {O}), ("points[].durationSec?", {N})],
    ("hevy_get_workouts", (("page", 1),)): [("workouts?", {L}), ("workouts[]", {O}), ("workouts[].exercises?", {L}), ("workouts[].exercises[]", {O})],
    ("get_anomalies", ()): [("anomalies?", {L, Z}), ("anomalies[]", {O})],
}

def kind(v):
    if isinstance(v, dict): return O
    if isinstance(v, list): return L
    if isinstance(v, bool): return B
    if isinstance(v, (int, float)): return N
    if isinstance(v, str): return S
    return Z

def walk(node, parts):
    """Liefert alle Werte am Pfad; fehlende Schlüssel als _MISSING."""
    if not parts: return [node]
    p, rest = parts[0], parts[1:]
    if p.endswith("[]"):
        key = p[:-2]
        lst = node.get(key, _MISSING) if key and isinstance(node, dict) else node
        if not isinstance(lst, list): return []
        return [x for e in lst for x in walk(e, rest)] if rest else list(lst)
    if not isinstance(node, dict): return []
    return walk(node[p], rest) if p in node else [_MISSING]

_MISSING = object()

def rpc(method, params, sid, rid):
    body = {"jsonrpc": "2.0", "method": method, "params": params}
    if rid is not None: body["id"] = rid
    req = urllib.request.Request(ENDPOINT, json.dumps(body).encode(), method="POST", headers={
        "Content-Type": "application/json", "Accept": "application/json, text/event-stream",
        "Authorization": "Bearer " + KEY, **({"Mcp-Session-Id": sid} if sid else {}),
        **({"MCP-Protocol-Version": "2025-06-18"} if sid else {})})
    with urllib.request.urlopen(req, timeout=60) as r:
        sid = r.headers.get("Mcp-Session-Id") or sid
        raw = r.read().decode()
        if rid is None: return None, sid
        if "text/event-stream" in (r.headers.get("Content-Type") or ""):
            data = [l[5:].strip() for l in raw.splitlines() if l.startswith("data:")]
            raw = data[-1] if data else "{}"
        msg = json.loads(raw)
        if "error" in msg: raise RuntimeError(msg["error"].get("message", "Fehler"))
        return msg.get("result", {}), sid

def main():
    if not KEY:
        print(("::warning::" if SOFT_AUTH else "") + "ATHLETEDATA_API_KEY fehlt – Secret im Repository anlegen."); return 0 if SOFT_AUTH else 1
    try:
        res, sid = rpc("initialize", {"protocolVersion": "2025-06-18", "capabilities": {}, "clientInfo": {"name": "atmeo-format-check", "version": "1"}}, None, 1)
    except urllib.error.HTTPError as e:
        if e.code in (401, 403):
            # Nur Merkmale des Keys, nie den Key selbst
            print(("::warning::" if SOFT_AUTH else "") + f"athletedata lehnt den API-Key ab (HTTP {e.code}). Secret ATHLETEDATA_API_KEY prüfen: "
                  f"Länge {len(KEY)}, beginnt mit 'sk_': {KEY.startswith('sk_')}, enthält Leerzeichen/Anführungszeichen: "
                  f"{any(c in KEY for c in ' \"\'')}, beginnt mit 'Bearer': {KEY.lower().startswith('bearer')}")
            return 0 if SOFT_AUTH else 1
        raise
    rpc("notifications/initialized", {}, sid, None)
    problems, rid = [], 2
    for (tool, args), checks in CHECKS.items():
        rid += 1
        try:
            for attempt in range(2):
                try: result, sid = rpc("tools/call", {"name": tool, "arguments": {k: list(v) if isinstance(v, tuple) else v for k, v in args}}, sid, rid); break
                except Exception:
                    if attempt: raise
                    time.sleep(3)
            text = "".join(c.get("text", "") for c in result.get("content", []) if isinstance(c, dict))
            if result.get("isError"):
                print(f"– {tool}: liefert einen Fehler (Verbindung oder Daten fehlen) – übersprungen"); continue
            try: data = json.loads(text)
            except ValueError:
                problems.append(f"{tool}: Antwort ist kein JSON mehr"); continue
            if isinstance(data, list): data = {"items": data}
            if not isinstance(data, dict):
                problems.append(f"{tool}: Antwort ist kein Objekt mehr ({kind(data)})"); continue
            bad = []
            for path, ok in checks:
                optional = path.endswith("?"); path = path.rstrip("?")
                for v in walk(data, path.split(".")):
                    if v is _MISSING:
                        if not optional: bad.append(f"{path} fehlt")
                    elif kind(v) not in ok:
                        bad.append(f"{path} ist jetzt {kind(v)} statt {'/'.join(sorted(ok))}")
            bad = sorted(set(bad))
            if bad: problems.append(f"{tool}: " + "; ".join(bad))
            # Hinweis auf Listen, deren Elemente anders aussehen als bisher (z. B. Kalender als Text)
            for k, v in data.items():
                if isinstance(v, list) and v:
                    kinds = sorted({kind(x) for x in v})
                    print(f"✓ {tool}.{k}: {len(v)} Einträge ({'/'.join(kinds)})") if kinds != [O] else None
            print(f"✓ {tool}") if not bad else print(f"✗ {tool}")
        except Exception as e:
            print(f"– {tool}: nicht erreichbar ({type(e).__name__}) – übersprungen")
    if problems:
        print("\nFORMAT GEÄNDERT – atmeo muss angepasst werden:")
        for p in problems: print("  • " + p)
        return 1
    print("\nAlle Formate wie erwartet.")
    return 0

if __name__ == "__main__":
    sys.exit(main())
