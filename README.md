<img src="docs/icona.png" width="96" align="right" alt="AMA Schedule icon">

# AMA Schedule

A personal Android app with a home-screen widget that shows the next AMA buses in L'Aquila, Italy,
on the routes I take every day to and from the University in Coppito. The app's interface is in Italian.

> **Personal project. Unofficial and not affiliated with AMA S.p.A.**
> The timetables were copied by hand from the public PDFs on [ama.laquila.it](https://www.ama.laquila.it/linee-e-orari/elenco-linee-ama/)
> and may be out of date. If in doubt, check the AMA website.

## What it does

- **Widget** shows the departures in the next hour, one row per line (`Linea A  8:47  poi 9:37`).
  The ⇄ button switches between outbound and return. Every day at 4:00 it goes back to outbound.
- **App** lists all of the day's departures, split into outbound and return. Departures that have
  already left are faded, the next one is highlighted, and each line shows how many minutes are left.
- **News** from AMA's website (its RSS feed), fetched once a day in the background: strikes and
  service changes are tagged and shown first. Tapping a news item opens it on the AMA website.
- No GPS, and no network for the timetables: they are bundled in the app (only the news is downloaded).
  The widget refreshes only when a bus departs, so battery use is minimal.

| Direction | Stop | Lines |
| --- | --- | --- |
| Outbound | Stazione | 2U/ |
| Outbound | Viale Corrado IV | A, B |
| Return | Università Coppito → Viale Corrado IV | A, B, 2UT |

Weekday timetables only (Monday to Saturday). On Sundays and public holidays the widget says so.

## Install

Download the APK from the latest [Release](../../releases/latest), open it on your phone and allow
installs from unknown sources. Then long-press the home screen → Widgets → AMA Schedule.

## Update the timetables

The timetables are in [`orari-ama/app/src/main/assets/orari.json`](orari-ama/app/src/main/assets/orari.json).
When AMA changes its timetables, edit the file and rebuild.

## Build

You need JDK 17 and the Android SDK (platform 35). In `orari-ama/local.properties`, set where the SDK is
(`sdk.dir=/path/to/Android/Sdk`), then run:

```bash
cd orari-ama
./gradlew testDebugUnitTest assembleRelease
```

The APK is written to `orari-ama/app/build/outputs/apk/release/`.

## Documents (in Italian)

- [Brainstorm](docs/wizspec/brainstorms/2026-12-03-orari-bus-ama.md): how the idea took this shape.
- [Spec](docs/spec-widget-orari.md): the widget's rules and where the timetables come from.
