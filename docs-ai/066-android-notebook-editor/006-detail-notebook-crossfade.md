# 066.006 — Detail and notebook crossfade

Detail and notebook destinations for the same work use an opacity transition. On enter, the notebook fades over the still-visible detail. On return, the notebook fades away over the detail. Keeping an opaque page underneath avoids revealing the app background at mid-transition. These paths carry no slide or scale animation and honor the reduced-motion setting.

The notebook can draw its hero from the detail's loaded entry while notebook data loads. The notebook query takes over once it resolves, including when the work has been removed. Both pages retain their own scroll positions. Android 0.2.5 uses version code 40.

On-device gesture and toolbar animation verification remains open.
