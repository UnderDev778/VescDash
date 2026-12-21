# RT Data visual comparison

I compared the supplied portrait image, excluding system bars and black surround, with [the browser capture](preview.png) from Chromium at 670 × 1326, demo stationary. **This is not an Android screenshot.** Native Compose is separately implemented using the same coordinate system. No emulator/device, native screenshot, automated image difference, frame-rate measurement or pixel-perfect claim. Native NOT VERIFIED means the visual result has not been independently observed; PARTIAL denotes a known difference even before running.

The reference crop starts near (36,102). Navigation is ~90 high; the cluster origin is below that. Dial centers/radii in the 670 × 1096 cluster: current (161,175)/126, duty (509,175)/126, power (335,150)/133, speed (265,548)/231, battery (512,550)/127, ESC (161,922)/126, motor (509,922)/126, consumption (335,949)/133. The image has **eight** circles, not seven. Power's edge visibly covers the adjacent scales, so its rim is drawn last in the top row, despite the conflicting prose. Speed diameter ~69% follows the picture, not the provisional 60–65%. Compose uses BoxWithConstraints and the smaller width/670, height/1096 scale, centered. System insets, minimum bar heights and footer take priority. SVG uses uniform meet scaling. No system clock or black bezel simulated.

|Element|Browser|Android|Comparison|
|---|---|---|---|
|Navigation|PARTIAL|PARTIAL|Orange underline and three tabs; centered equal tabs instead of clipping Start|
|Current|PASS|NOT VERIFIED|Signed scale and amber pointer on left|
|Power|PASS|NOT VERIFIED|0k–3k, visible central rim as in image|
|Duty|PASS|NOT VERIFIED|Signed mirrored scale, violet demo pointer|
|Speed|PASS|NOT VERIFIED|Largest, 45° through bottom and left to 315°|
|Battery|PASS|NOT VERIFIED|Overlaps right, green ticks, stationary infinity, 89%|
|Wordmark|PARTIAL|PARTIAL|Approximate lettering, Android uses italic text rather than logo|
|Intensity|PASS|NOT VERIFIED|Two thin rails and centered percentage|
|ESC temperature|PASS|NOT VERIFIED|Clockwise, blue ticks, 17 °C|
|Consumption|PASS|NOT VERIFIED|Zero vertical, average 0.5|
|Motor temperature|PASS|NOT VERIFIED|Counterclockwise, 18 °C|
|Page dots|PASS|NOT VERIFIED|Four at right, third white|
|Digital strip|PARTIAL|PARTIAL|Correct fields, system monospace not original LCD face|
|Footer|PARTIAL|PARTIAL|Gear, bordered state and CAN arrow; truthful demo status not TCP text|
|Overall|PASS|NOT VERIFIED|Dense matte overlap and three rows, slightly sharper outlines|
|Typography|PARTIAL|PARTIAL|System sans-serif, different widths and antialiasing|
|Responsiveness|PASS|NOT VERIFIED|Browser containment checked at 320×720, 360×640 and 1440×900; full-height centered portrait on wide screens|

Replay on Android: launch with cleared app storage or restart demo, pause during initial eight seconds, open RT Data page 3, capture content excluding insets. Compare rows, centering, overlap, dial angles, small text, footer and dots at default and enlarged font scales. Also check moving multi-digit readouts, dark theme, gesture navigation and rotation. The gauge angle tests cover the math only.
