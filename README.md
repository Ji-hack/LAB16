# Android Stopwatch with Foreground Service

An Android application demonstrating a stopwatch implemented using a **Foreground Service**, **Service Binding**, and **BroadcastReceiver** for real-time UI updates.

## Features

- Start, pause, resume, and reset the stopwatch
- Continues running in the background as a foreground service
- Persistent notification shows elapsed time while running
- Smooth pulse animation on the UI ring while active
- Supports Android 8.0+ (API 26+)

## Architecture

| Component | Role |
|-----------|------|
| `MainActivity` | UI controller — binds to service, receives broadcasts |
| `StopwatchService` | Foreground service — manages timer logic and notifications |
| `BroadcastReceiver` | Delivers 100ms tick updates from service to activity |

## How it works

1. Tapping **START** launches `StopwatchService` as a foreground service and binds the activity to it.
2. The service schedules a `Timer` task that fires every 100ms, broadcasting elapsed time.
3. The activity's `BroadcastReceiver` listens for these ticks and updates the display.
4. **PAUSE** accumulates elapsed time and cancels the timer; **RESUME** restarts it.
5. **RESET** stops the service entirely and resets the display.

## Project Structure

```
app/src/main/java/com/example/stopwatchservice/
├── MainActivity.java       # UI & service binding
└── StopwatchService.java   # Timer logic & foreground service
```

## Requirements

- Android Studio Hedgehog or newer
- Min SDK: 24 | Target SDK: 35
- Permissions: `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`
