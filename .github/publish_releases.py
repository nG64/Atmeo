"""Gleicht die GitHub-Releases mit releases/releases.json ab.

- Jede Version in "releases" bekommt ein Release mit Changelog und APK (fehlende werden angelegt).
- Ist "keep_latest" gesetzt (z. B. 5), bleiben die neuesten so vielen Versionen online, ältere werden samt Tag gelöscht.
- Ist "prune_others" true (ohne "keep_latest"), werden alle anderen Releases samt Tag gelöscht.
- "commit": null bedeutet der Commit, der den Workflow ausgelöst hat.
- Die APK baut und signiert der Workflow (SIGNED_DIR); ohne sie wird nichts angelegt. Ältere Versionen ohne
  Release bekommen keins mehr (es bleibt ohnehin nur die neueste online).
"""
import glob
import json
import re
import sys
import os
import subprocess
import shutil
import tempfile

repo = os.environ["GITHUB_REPOSITORY"]
head = os.environ.get("GITHUB_SHA") or subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
cfg = json.load(open("releases/releases.json", encoding="utf-8"))
releases = cfg["releases"]

existing = subprocess.run(
    ["gh", "release", "list", "--repo", repo, "--limit", "200", "--json", "tagName", "-q", ".[].tagName"],
    capture_output=True, text=True, check=True,
).stdout.split()

def vkey(tag):
    return tuple(int(x) if x.isdigit() else 0 for x in tag.lstrip("v").split("."))

keep = cfg.get("keep_latest")
# Mit keep_latest zählen auch aus releases.json nur die neuesten so vielen Versionen – ältere werden gelöscht, nicht neu angelegt
if keep:
    releases = sorted(releases, key=lambda r: vkey(r["version"]), reverse=True)[: int(keep)]
wanted = {"v" + r["version"] for r in releases}
if keep:
    newest = sorted(set(existing) | wanted, key=vkey, reverse=True)[: int(keep)]
    for tag in existing:
        if tag not in newest and tag not in wanted:
            subprocess.run(["gh", "release", "delete", tag, "--repo", repo, "--cleanup-tag", "--yes"], check=True)
            print("gelöscht (älter als die letzten", keep, "):", tag)
elif cfg.get("prune_others"):
    for tag in existing:
        if tag not in wanted:
            subprocess.run(["gh", "release", "delete", tag, "--repo", repo, "--cleanup-tag", "--yes"], check=True)
            print("gelöscht:", tag)

# releases.json ist neueste zuerst: die höchste Version ist „Latest“
newest_r = max(releases, key=lambda r: vkey(r["version"]))
latest = newest_r["version"]
tmp = tempfile.mkdtemp()
for r in releases:
    v, tag = r["version"], "v" + r["version"]
    commit = r.get("commit") or head
    name = r.get("name", "atmeo")
    notes = (
        f'## {r["title"]}\n\n' + "\n".join("- " + c for c in r["changes"])
        + f"\n\n**Installation:** `{name}-{v}.apk` herunterladen und auf dem Handy öffnen "
        "(Installation aus unbekannten Quellen erlauben). Ein Update installiert sich über die vorherige Version."
    )
    if r.get("changes_en"):
        notes += (
            f'\n\n---\n\n## 🇬🇧 {r.get("title_en", r["title"])}\n\n' + "\n".join("- " + c for c in r["changes_en"])
            + f"\n\n**Install:** download `{name}-{v}.apk` and open it on your phone "
            "(allow installs from unknown sources). An update installs over the previous version."
        )
    if tag in existing:
        # Vorhandenes Release: nur Titel und Text aktualisieren
        subprocess.run(["gh", "release", "edit", tag, "--repo", repo, "--title", f"{name} {v}", "--notes", notes,
                        f"--latest={'true' if v == latest else 'false'}"], check=True)
        print("aktualisiert:", tag)
        continue
    apk = os.path.join(tmp, f"{name}-{v}.apk")
    assets = [apk]
    signed = os.environ.get("SIGNED_DIR")
    if not (r is newest_r and r.get("commit") is None):
        print("übersprungen (keine eigene APK mehr):", tag)
        continue
    if not signed:
        sys.exit("FEHLER: keine im Workflow gebaute APK (Signierschlüssel fehlt?) – nichts veröffentlicht.")
    # Neueste Version: im Workflow gebaut und mit dem festen Schlüssel signiert
    shutil.copy(os.path.join(signed, "app.apk"), apk)
    # Schutz: die APK muss genau diese Version sein
    aapt = sorted(glob.glob(os.path.join(os.environ.get("ANDROID_HOME", "/usr/local/lib/android/sdk"), "build-tools", "*", "aapt2")))
    if aapt:
        badge = subprocess.check_output([aapt[-1], "dump", "badging", apk], text=True)
        m = re.search(r"versionName='([^']*)'", badge)
        if not m or m.group(1) != v:
            sys.exit(f"FEHLER: APK für {tag} ist Version {m.group(1) if m else '?'}, erwartet {v} – nichts veröffentlicht.")
    else:
        sys.exit("FEHLER: aapt2 nicht gefunden – Version der APK nicht prüfbar, nichts veröffentlicht.")
    subprocess.run(
        ["gh", "release", "create", tag, *assets, "--repo", repo, "--target", commit,
         "--title", f"{name} {v}", "--notes", notes, f"--latest={'true' if v == latest else 'false'}"],
        check=True,
    )
    print("erstellt:", tag)
