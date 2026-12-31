# Reading an SSH file from a mirrored pane

## Status
Accepted for the Android maintenance branch.

## Context
An Android client may only reach a private SSH host through the desktop.

## Evidence
The terminal owns an authenticated PaneConnection. The ordinary remote file
browser can resolve a saved destination and authenticate independently.

## Decision
Keep tab.open under the existing input permission. An explicit SSH source
must match the requested window, tab, pane and destination. Capture that
pane connection and bind remote document identity and subsequent reads to
its lifetime. Reuse tab.read and the existing bounded file readers.

## Rejected alternatives
Resolving the destination again could follow a changed alias. Typing shell
commands into the visible pane can disrupt tmux or a running program.

## Consequences
Standalone ssh.exe processes need a separate phone SSH session. Old
desktops reject the extra SSH parameter. The relay protocol is unchanged.

## Validation
The mobile_ssh_preview tests cover request shape and lifetime isolation.
The accepted_sftp_can_reopen_on_the_original_pane_transport fixture checks
repeated channels and owner shutdown.

## Supersedes
None.

## Revisit when
The desktop exposes a dedicated read-only file preview capability.
