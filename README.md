# TouchControl X

An Android assistive pointer-control prototype inspired by common AssistiveTouch and dwell-control concepts.

## Current implementation

- User-enabled AccessibilityService floating control bubble and menu.
- Persistent settings stored locally with Android SharedPreferences.
- Dwell time: 500–5000 ms, default 1500 ms (1.50 seconds, taken from the supplied iPhone reference video).
- Movement tolerance and tracking-sensitivity controls.
- Optional auto-rearm after the pointer moves.
- Android 14+ mouse-pointer event support only.
- Dwell click is dispatched at the pointer location through the official AccessibilityService gesture API.
- No screen text/window-content retrieval, analytics, ads, network permission, or remote data transfer.

## Important limitations

- This build does not process ordinary finger touchscreen input.
- It does not alter another app's touch engine and does not promise compatibility with games.
- Active Corners, sound actions, custom multi-step gestures, and other iPhone-specific behaviors are not implemented yet.
- Slider ranges other than the 1.50-second dwell default are initial app-defined values, not Apple's documented ranges.
- When pointer dwell is enabled, Android routes mouse motion events to this service; those events are not forwarded normally while capture is active. Turn dwell off to stop requesting mouse events.
- The dispatchGesture API can cancel gestures already in progress. This is an Android platform limitation.

## Privacy and permissions

The app uses an AccessibilityService for its floating control and explicitly enabled pointer dwell behavior. It does not request screen-window content retrieval. Mouse event capture is off by default and can be disabled in the app. The user must enable the service in Android Settings.

Do not declare isAccessibilityTool=true unless the app's primary purpose and actual use meet Google's accessibility-tool eligibility requirements. Google Play publication requires accurate Accessibility API declarations and prominent in-app disclosure where applicable. Play Protect results cannot be guaranteed.

## Build

GitHub Actions builds a debug APK for development/testing. A debug APK is not a Play Store release and does not establish Play Protect approval. Release signing keys must never be committed to this repository.

## Roadmap

1. Verify pointer dwell behavior on physical Android 14+ devices.
2. Add a tested, user-configurable action model and accessible menu.
3. Evaluate hot-corner actions and sound-triggered actions separately, with clear permissions and opt-in.
4. Assess any touchscreen interaction feature against Android's supported accessibility APIs and Google Play policy before implementation.
