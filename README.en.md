<p align="center">
  <img src="docs/img/en/hero.webp" alt="atmeo – your triathlon training at a glance" width="100%">
</p>

<p align="center">
  <a href="https://github.com/nG64/Atmeo/releases/latest"><b>Download the latest APK</b></a> ·
  <a href="https://ko-fi.com/atmeodev">Support</a> ·
  <a href="README.md">Deutsch</a>
</p>

# atmeo

atmeo is a free Android app for your triathlon training. It brings the data from your watches and apps together through
[athletedata](https://www.athletedata.health) (Garmin, WHOOP, Hevy, Rouvy, Withings, Google Health) and tells you in plain words how
recovery, training and your target race are coming along. In English and German, no ads, no tracking.

> [!IMPORTANT]
> **No AI training by Anthropic.** I do not allow Anthropic to train AI on atmeo or on anything else from this project.
> This covers code, texts, images, issues, pull requests and comments. Read the full statement in
> [ANTHROPIC-AI-TRAINING-REFUSAL.md](ANTHROPIC-AI-TRAINING-REFUSAL.md#english).

<table>
  <tr><td align="center" valign="top"><img src="docs/img/en/heute.webp" width="180" alt="Today"><br><b>Today</b><br><sub>Recovery, sessions, target race</sub></td><td align="center" valign="top"><img src="docs/img/en/tagesring.webp" width="180" alt="Day ring"><br><b>Day ring</b><br><sub>Your day in 24 hours</sub></td><td align="center" valign="top"><img src="docs/img/en/rad.webp" width="180" alt="Session"><br><b>Session</b><br><sub>Route, zones and charts</sub></td><td align="center" valign="top"><img src="docs/img/en/laufen.webp" width="180" alt="Running"><br><b>Running</b><br><sub>Pace and kilometre splits</sub></td></tr>
  <tr><td align="center" valign="top"><img src="docs/img/en/plan.webp" width="180" alt="Plan"><br><b>Plan</b><br><sub>The week, stroke by stroke</sub></td><td align="center" valign="top"><img src="docs/img/en/ernaehrung.webp" width="180" alt="Nutrition"><br><b>Nutrition</b><br><sub>What is still missing today</sub></td><td align="center" valign="top"><img src="docs/img/en/schlaf.webp" width="180" alt="Sleep"><br><b>Sleep</b><br><sub>Your night as a picture</sub></td><td align="center" valign="top"><img src="docs/img/en/saison.webp" width="180" alt="Season"><br><b>Season</b><br><sub>One dot per day until the race</sub></td></tr>
  <tr><td align="center" valign="top"><img src="docs/img/en/tagebuch.webp" width="180" alt="Training diary"><br><b>Training diary</b><br><sub>Twelve months at a glance</sub></td><td align="center" valign="top"><img src="docs/img/en/einheiten.webp" width="180" alt="All sessions"><br><b>All sessions</b><br><sub>Each with its own picture</sub></td><td align="center" valign="top"><img src="docs/img/en/vergleich.webp" width="180" alt="Comparison"><br><b>Comparison</b><br><sub>Two sessions overlaid</sub></td><td align="center" valign="top"><img src="docs/img/en/schwimmen.webp" width="180" alt="Swimming"><br><b>Swimming</b><br><sub>Sets, pace and rest</sub></td></tr>
</table>

<sub>All images show sample data.</sub>

## What it does

- **Today:** one sentence for the day, sleep, readiness and form, sessions, appointments and weather; sort and hide cards as you like; point to niggles on a body map; listen to your briefing
- **Sessions:** power, heart rate, pace and lengths as charts you can scrub through, plus zones, power curve and comparison with earlier sessions; plan vs. actual, climbs and your own segments; log training done without a watch; export as a table or GPX
- **Plan:** the next 14 days with intervals, carbs and fuelling; send sessions to your watch or to ROUVY, check the week against your appointments, add sessions to Google Calendar; month plan, plan changes and a guide with voice prompts
- **Nutrition:** energy balance, macros and fluids, matched to today’s and tomorrow’s training; log frequent meals with one tap or just say them; shopping list
- **Sleep:** stages, sleep debt and every night in detail
- **Progress:** your own values on top, all sessions, bests, strength, body and trends; weekly recap as a story, year in review in three styles and as a reel; muscle map, year curve, test day, wind and tyre pressure
- **Sharing:** session, week and race as an image or short video, route in 3D, flyover with aerial images (all of Germany), all routes in one picture; the start and end can be cut off
- **Season:** training arc, target time, race course flyover with a pacing plan, “what if?”, fuelling plan based on what your stomach tolerates, packing list and race report; cheat sheet for the bike and a card for your fans
- **And:** widgets (including the day ring), notifications, app lock, light and dark design, tablet and landscape

## Installation

1. Download the latest `atmeo-x.y.z.apk` from the [releases](https://github.com/nG64/Atmeo/releases/latest) to your phone and open it (Android 8 or later).
2. Try the demo mode, which needs no account, or enter your API key from
   [athletedata](https://www.athletedata.health/dashboard/mcp) right away.

When you open the app it checks here for a new version. It is only installed after you agree, and your data is kept.

## Privacy

atmeo has no server of its own. Your values and your API key stay on your phone, the key encrypted. Please report
vulnerabilities [privately](SECURITY.md). The full privacy policy is in the app under Settings.

## Feedback and support

Report bugs and wishes as an [issue](https://github.com/nG64/Atmeo/issues/new/choose). If atmeo helps your training, you can buy me a coffee on
[Ko-fi](https://ko-fi.com/atmeodev).

© 2026 Stefan Kalnik. All rights reserved, see [LICENSE](LICENSE). atmeo is not an official athletedata product.
