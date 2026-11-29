"""Erstellt für jede Version aus releases/releases.json ein GitHub-Release mit Changelog und APK.

Bereits vorhandene Releases werden übersprungen; die neueste Version wird als „Latest“ markiert.
Die APK stammt aus dist/Athletedata.apk im jeweiligen Commit.
"""
import json
import os
import subprocess
import tempfile

repo = os.environ["GITHUB_REPOSITORY"]
data = json.load(open("releases/releases.json", encoding="utf-8"))
existing = set(subprocess.run(
    ["gh", "release", "list", "--repo", repo, "--limit", "200", "--json", "tagName", "-q", ".[].tagName"],
    capture_output=True, text=True, check=True,
).stdout.split())
latest = data[-1]["version"]
tmp = tempfile.mkdtemp()

for r in data:
    v, tag = r["version"], "v" + r["version"]
    if tag in existing:
        print("vorhanden:", tag)
        continue
    apk = os.path.join(tmp, f"Athletedata-{v}.apk")
    with open(apk, "wb") as f:
        f.write(subprocess.check_output(["git", "show", f'{r["commit"]}:dist/Athletedata.apk']))
    notes = (
        f'## {r["title"]}\n\n' + "\n".join("- " + c for c in r["changes"])
        + f"\n\n**Installation:** `Athletedata-{v}.apk` herunterladen und auf dem Handy öffnen "
        "(Installation aus unbekannten Quellen erlauben). Ein Update installiert sich über die vorherige Version."
    )
    subprocess.run(
        ["gh", "release", "create", tag, apk, "--repo", repo, "--target", r["commit"],
         "--title", f"Athletedata {v}", "--notes", notes, f"--latest={'true' if v == latest else 'false'}"],
        check=True,
    )
    print("erstellt:", tag)
