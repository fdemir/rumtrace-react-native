# @rumtrace/rumtrace-rn-ios

## 0.13.0-android.1

- Use the native Rumtrace Android SDK. Remove the Android code that this package had.
- The app must also install the package `rumtrace-android`. See the README.
- On Android, all native options now operate. An option that the app does not set has the same default as on iOS.

## 0.12.0-android.1

This version exists only in this fork. Changes compared to RumTrace 0.11.0:

- Add an Android module for every method in `src/NativeRumtrace.ts`.
- Redact sensitive route parameters. Add `sensitiveRoutes` to redact all params of a route.
- Send request addresses without the query and the fragment.
- Add `fullRouteNames`, which gives each tab its own view name.
- Show the app also when the SDK cannot start.
- Send a request without a `traceparent` header when Android does not record the session.
- Put the built `lib/` folder in git. Remove the npm publishing workflow and tools.

## 0.11.0

### Minor Changes

- 2e9d7e7: Add view-controller block list configuration and upgrade the native iOS SDK to 0.10.0.

  - New `blockHostingControllerViews` option to exclude SwiftUI `UIHostingController`s (and their children) from view tracking. Defaults to `true`.
  - New `viewControllerBlockListNames` option to exclude extra view-controller class-name fragments (case-insensitive) from view tracking, merged with the built-in defaults.
  - Bumps the pinned `RumtraceIosSdk` native dependency to `0.10.0`, which includes the view tracing improvements backing these options.

## 0.10.0

### Minor Changes

- 97b8257: Add Expo config plugin (`app.plugin.js`) that injects the Rumtrace and
  CocoaPods spec-repo `source` lines into the Podfile during `expo prebuild`,
  so CNG-based Expo apps don't have to hand-edit `ios/Podfile`. Plugin is
  idempotent and only requires `@expo/config-plugins` for Expo consumers
  (declared as an optional peer dependency).

## 0.9.6

### Patch Changes

- 089bec1: pod location fixed

## 0.9.5

### Patch Changes

- 3556928: init

## 0.9.4

- Initial pre-release of the React Native iOS wrapper around the Rumtrace iOS SDK.
