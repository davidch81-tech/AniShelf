# 061.009 — Cover Flow follows app appearance

The maintainer observed dropped frames when opening details from Cover Flow and chose to keep the current theme. Cover Flow now uses the same themed background and foreground roles as the library, including the landscape focus view. Entering or leaving it no longer starts an app-wide light/dark transition. The detail crossfade and local artwork tint remain. The Debug sample follows the same policy.

The previous forced-dark mode is superseded. Verify light and dark modes on a phone, including the detail handoff and returning to the same cover. Frame pacing remains a device check.

The landscape mask used to draw a rectangular tint around the entire poster column outside its transformed layer. Its opacity changed as a card left the center, exposing a floating rectangle on light backgrounds. Remove the mask. Depth still comes from rotation, scale, stacking and edge fade. Reflection keeps its separate alpha compositing.
