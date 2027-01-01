# Windows display idle experiment

## Status
Experimental. Windows hosted build on mxdlzg/windows-display-idle only.

## Context
A high refresh rate machine showed unusual DWM load after display power-off.
Process counters alone cannot establish the source of compositor activity.

## Evidence
At the pinned GPUI revision, VSyncProvider already sleeps after an early
DwmFlush return. WindowsPlatform still waits and invalidates every HWND even
when all windows are minimized or the display is off.

## Decision
Observe session display status through the message window. Skip voluntary
frame waits and invalidations when the session display is off or all windows
are hidden or minimized. Recheck every 125 ms. Preserve event and I/O loops.
Skip inactive HWNDs when a sibling remains visible. Keep device-loss handling
on the next active frame. Treat unknown power states as on.

## Rejected alternatives
Freezing the entire process interrupts SSH and Relay. A new full Zed fork
is unnecessary to test this small pinned change. Do not modify local Cargo
caches. The disposable hosted Windows builder checks the revision and patch.

## Consequences
Restore may wait up to one polling interval. Compositor-owned animations
are separate. This experiment does not establish the cause of high DWM CPU.
Ordinary local builds remain unpatched.

## Validation
Policy tests cover on, off, dimmed, hidden and mixed window state. Check
the binary includes the switch and exercise setup twice on a hosted runner.
Compare identical lock/display-off workloads with the default and with
PEBREL_LEGACY_VSYNC=1 at process startup. Check wake, SSH and mobile output.

## Supersedes
None.

## Revisit when
The pinned Windows backend changes or measured behavior does not improve.
