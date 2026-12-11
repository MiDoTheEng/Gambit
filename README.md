# Gambit

Personal chess trainer for Android: learn day by day, from your own mistakes.

- **Today**: daily plan — tactics target, due mistake reviews, one slow (15+10) game, streak.
- **My mistakes**: pulls your games from Lichess and Chess.com, analyses them on the phone with Stockfish,
  and turns every mistake/blunder into a puzzle repeated on a spaced schedule (1, 3, 7, 14, 30, 60 days).
- **Tactics**: Lichess puzzles by theme, following the course.
- **Course**: 4 stages — stop hanging pieces → winning tactics → endgames → calculation.
- **Progress**: ratings from both sites over time, accuracy, where your mistakes happen.

Battery: nothing runs in the background except one daily sync while charging on Wi-Fi.
Stockfish runs single-threaded and only while analysing.

Build: GitHub Actions downloads the official Stockfish Android (arm64) binary and builds the APK;
grab `Gambit.apk` from the "latest" release.

Credits: Stockfish (GPLv3), chess pieces "cburnett" by Colin M.L. Burnett (via Lichess), puzzles from the Lichess public API.
