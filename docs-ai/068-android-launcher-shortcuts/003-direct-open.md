# 068.003 — Open the shortcut destination directly

In 0.2.24 the NavHost mounted before it handled the launcher action. The library could draw on a cold launch, and forward navigation slid from the existing page to the destination on a warm launch.

In 0.2.25, when an action is waiting at mount, the app initializes the library and shortcut back stack before composing the NavHost. MainActivity delays its next draw until the shortcut destination is mounted. For a warm launch, it marks the new back stack entry so the forward transition and floating tab visibility change use no animation. The marker is cleared when the user leaves that entry, including when they switch tabs and might later restore the same entry. Ordinary in-app routes and Back continue to use their existing transitions. The launcher controls its own window-open animation.

On Android 17 with Pixel Launcher, the updated build opened Schedule from cold and Notebook from a running app. Categories → launcher Search → Back returned to Categories on the same task. The app build and JVM tests passed. A screen recording was saved on the phone, but the file provider blocked transfer for frame-by-frame review.
