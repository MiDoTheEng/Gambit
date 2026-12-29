# Gambit

Personal chess trainer for Android: learn day by day, from your own mistakes.

- **Today**: an hour's timed plan. Study days (Mon/Wed/Fri): tactics 15 + course 45. Game days (Tue/Thu/Sat):
  tactics 15 + rapid 25 + own analysis 20. Sunday: a 30+10 classical game, then analysis (about 2 hours).
  Each part has a timer and its own study sources. Weeks 1-3 cover tactics, endgames and the Italian;
  after that the topic follows the mistakes you make most.
- **Daily reminder**: 20:00 by default, change it in Settings. Skipped when the day's plan is done.
- **Mistake log**: your own three-line analysis after each game, synced between devices.
- **My mistakes**: pulls your games from Lichess and Chess.com, analyses them on the phone with Stockfish,
  and turns every mistake/blunder into a puzzle repeated on a spaced schedule (1, 3, 7, 14, 30, 60 days).
- **Tactics**: Lichess puzzles by theme, following the course.
- **Course**: 4 stages — stop hanging pieces → winning tactics → endgames → calculation.
- **Progress**: ratings from both sites over time, accuracy, where your mistakes happen.

Battery: nothing runs in the background except one daily sync while charging on Wi-Fi; the reminder is a single system alarm.
Stockfish runs single-threaded and only while analysing.

Build: GitHub Actions downloads the official Stockfish Android (arm64) binary and builds the APK;
grab `Gambit.apk` from the "latest" release.

Credits: Stockfish (GPLv3), chess pieces "cburnett" by Colin M.L. Burnett (via Lichess), puzzles from the Lichess public API.

**Look**: six colour palettes (palette button on Today). Font: Cairo (SIL OFL 1.1). Icons: Lucide (ISC).
