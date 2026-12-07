### Smoother Device Control on iOS 27
Fixed switching tabs inside a WLED controller (Colors, Effects, Segments, Presets) reloading the page on iOS 27.2+ and getting stuck on the Colors tab on WLED-MM devices.

### Other Improvements & Fixes
- Preserved the mobile browser user-agent token alongside `wled-native/1` in the device WebView so WLED and WLED-MM no longer default iPhones to desktop PC mode while keeping integrations like FPP working.
- Fixed the device toolbar Refresh button firing duplicate loads and resetting to the root page instead of reloading the current tab or settings page.
