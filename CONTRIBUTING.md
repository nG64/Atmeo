# Mitmachen / Contributing

**Fehler gefunden oder eine Idee?** Öffne ein [Issue](https://github.com/nG64/Atmeo/issues/new/choose) – die Vorlage fragt
alles Wichtige ab. Ein Screenshot hilft fast immer. Sicherheitslücken bitte vertraulich melden, siehe [SECURITY.md](SECURITY.md).

**Code beitragen?** Der Quellcode ist einsehbar, aber nicht frei lizenziert (siehe [LICENSE](LICENSE)). Sprich eine Änderung
deshalb bitte zuerst in einem Issue ab, bevor du Zeit in einen Pull Request steckst.

Wo was im Code liegt, steht in der [Projektkarte](PROJEKTKARTE.md).

Für Änderungen gilt:

- Alle Texte gibt es auf Deutsch und Englisch (`t("…", "…")`), ein Test prüft das.
- Keine echten Trainings- oder Gesundheitsdaten in Code, Tests und Bildern – nur erfundene. Die Beispieldaten für Demo
  und Tests schreibt `python3 tools/beispieldaten.py`, bitte dort ändern und nicht in den JSON-Dateien.
- `./gradlew testGithubReleaseUnitTest lintGithubRelease` läuft ohne Fehler.

---

**Found a bug or have an idea?** Open an [issue](https://github.com/nG64/Atmeo/issues/new/choose); a screenshot almost always helps.
Please report vulnerabilities privately, see [SECURITY.md](SECURITY.md).

**Want to contribute code?** The source is public but not openly licensed (see [LICENSE](LICENSE)), so please discuss a change in an
issue before you put time into a pull request. The [project map](PROJEKTKARTE.md) (in German) shows where things live in the code.
