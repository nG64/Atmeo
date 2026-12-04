"""Lädt das App-Bundle der neuesten Version in einen Google-Play-Track hoch.

Braucht das Secret PLAY_SERVICE_ACCOUNT_JSON (Dienstkonto mit Release-Rechten in der Play Console).
Track per PLAY_TRACK (Standard: internal). Versionshinweise DE/EN kommen aus releases/releases.json.
"""
import json
import os
import re
import sys

import requests
from google.oauth2 import service_account
from google.auth.transport.requests import Request

PACKAGE = os.environ.get("PLAY_PACKAGE", "app.atmeo")
# Ein Track oder mehrere, durch Komma getrennt (z. B. "internal,alpha")
TRACKS = [x.strip() for x in os.environ.get("PLAY_TRACK", "internal").split(",") if x.strip()] or ["internal"]
AAB = os.environ.get("PLAY_AAB", "dist/atmeo.aab")
API = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PACKAGE}"
UPLOAD = f"https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/{PACKAGE}"

# strict=False: beim Kopieren ins Secret werden die \n im Schlüssel oft zu echten Zeilenumbrüchen
info = json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"].strip(), strict=False)
cred = service_account.Credentials.from_service_account_info(info, scopes=["https://www.googleapis.com/auth/androidpublisher"])
cred.refresh(Request())
h = {"Authorization": f"Bearer {cred.token}"}

data = json.load(open("releases/releases.json", encoding="utf-8"))
_gradle = open("app/build.gradle.kts", encoding="utf-8").read()
_vname = re.search(r'versionName\s*=\s*"([^"]+)"', _gradle).group(1)
# Eintrag zur gebauten Version (die Liste kann neueste zuerst oder zuletzt führen)
rel = next((r for r in data["releases"] if r.get("version") == _vname), data["releases"][0])
notes = [
    {"language": "de-DE", "text": "\n".join("• " + c for c in rel["changes"])[:500]},
    {"language": "en-US", "text": "\n".join("• " + c for c in rel.get("changes_en", rel["changes"]))[:500]},
]


def ok(r):
    if r.status_code >= 300:
        print(r.status_code, r.text, file=sys.stderr)
        sys.exit(1)
    return r.json() if r.text else {}


import re
want = int(re.search(r"versionCode\s*=\s*(\d+)", open("app/build.gradle.kts").read()).group(1))


def publish(status, TRACK):
    """Ein Edit: Bundle hochladen (falls neu), Track setzen, abschließen. Gibt die Fehlermeldung zurück oder None."""
    edit = ok(requests.post(f"{API}/edits", headers=h))["id"]
    known = [b["versionCode"] for b in ok(requests.get(f"{API}/edits/{edit}/bundles", headers=h)).get("bundles", [])]
    if want in known:
        t = requests.get(f"{API}/edits/{edit}/tracks/{TRACK}", headers=h)
        track = t.json() if t.status_code == 200 else {}
        name = f'{rel["version"]} ({want})'
        if any(str(want) in r.get("versionCodes", []) and r.get("name") == name for r in track.get("releases", [])):
            print(f"Google Play: versionCode {want} ist schon im Track {TRACK} – nichts zu tun")
            requests.delete(f"{API}/edits/{edit}", headers=h)
            return "skip"
        code = want
    else:
        with open(AAB, "rb") as f:
            code = ok(requests.post(f"{UPLOAD}/edits/{edit}/bundles?uploadType=media",
                                    headers={**h, "Content-Type": "application/octet-stream"}, data=f, timeout=600))["versionCode"]
    r = requests.put(f"{API}/edits/{edit}/tracks/{TRACK}", headers=h, json={
        "track": TRACK,
        "releases": [{"name": f'{rel["version"]} ({code})', "versionCodes": [str(code)], "status": status, "releaseNotes": notes}],
    })
    if r.status_code < 300:
        r = requests.post(f"{API}/edits/{edit}:commit", headers=h)
    if r.status_code < 300:
        return None
    requests.delete(f"{API}/edits/{edit}", headers=h)
    return r.text


failed = False
for TRACK in TRACKS:
    status = "completed"
    err = publish(status, TRACK)
    if err == "skip":
        continue
    if err and "status draft" in err:
        # App noch nicht geprüft/veröffentlicht: außerhalb des internen Tests nur Entwürfe erlaubt
        status = "draft"
        err = publish(status, TRACK)
    if err:
        print(f"Google Play: Track {TRACK} fehlgeschlagen:\n{err}", file=sys.stderr)
        failed = True
    elif status == "draft":
        print(f"Google Play: {rel['version']} ({want}) als ENTWURF im Track {TRACK} – in der Play Console prüfen und einführen")
    else:
        print(f"Google Play: {rel['version']} ({want}) im Track {TRACK} veröffentlicht")
sys.exit(1 if failed else 0)
