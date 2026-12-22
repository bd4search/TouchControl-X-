# TouchControl X

A user-controlled Android floating-assistive-control prototype.

## Current build

- Floating TC bubble and a small menu using Android's `TYPE_APPLICATION_OVERLAY`.
- The user must explicitly grant Android's **Display over other apps** special access.
- The overlay starts only after the user taps Start in the app.
- A persistent foreground-service notification is shown while the overlay runs, with a Stop action.
- No AccessibilityService is declared in this initial overlay build.
- No internet permission, analytics, ads, screen-content retrieval, or remote data transfer.

## Security and privacy

The app uses `SYSTEM_ALERT_WINDOW`, a sensitive special app access. Android requires the user to grant it in Settings. The app must not obscure security dialogs, impersonate system UI, or start the overlay without the user's action.

The foreground service uses Android's `specialUse` type for the user-started floating control and includes a manifest explanation. Google Play reviews this declaration; approval is not guaranteed. The ongoing notification provides a visible stop control.

## Important limitations

- This version implements only the movable bubble and basic menu.
- Pointer dwell, hot corners, sound actions, custom gestures, and iPhone-only system functions are not implemented.
- Android does not allow ordinary third-party apps to replace the system touch engine or guarantee identical iPhone AssistiveTouch behavior.
- This build does not claim Play Protect approval. A successful build is not a malware review or store approval.

## Build

GitHub Actions builds a debug APK for development/testing. A debug APK is not a Play Store release. Do not commit signing keys or passwords. Before public distribution, review Google Play's overlay and foreground-service policies and provide accurate disclosures.
