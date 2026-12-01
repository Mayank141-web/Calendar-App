## What's new in v2.2
- **Import and export `.ics` calendar files**, the standard format used by Google Calendar, Apple Calendar and Outlook.
  - **Export .ics**: everything is ticked to start with, so exporting your whole calendar is two clicks. You can also tick whole days or single events, or use **Only** *a day* / **Only** *a month*.
  - **Import .ics**: pick a file, or just **drag it onto the MyCalendar window**. Choose which days or events to add. Events already in your calendar start unticked, so you won't get duplicates.
  - Times are converted to your time zone. All-day and repeating events are labelled, and cancelled events are skipped.
- Your calendar data from earlier versions opens as it is.

**Already on v2.1?** MyCalendar will offer this update the next time you open it. Just click **Update now**.

## Install from the terminal
**macOS / Linux**
```bash
curl -fsSL https://raw.githubusercontent.com/Mayank141-web/Calendar-App/main/install.sh | sh
```
**Windows (PowerShell)**
```powershell
irm https://raw.githubusercontent.com/Mayank141-web/Calendar-App/main/install.ps1 | iex
```

## Or download a file
| System | File |
|---|---|
| Windows 10/11 | `MyCalendar-2.2-Windows-x64.msi` (installer) or `…-portable.zip` (no install) |
| macOS (Apple Silicon, M1 or newer) | `MyCalendar-2.2-macOS-AppleSilicon.dmg` |
| macOS (Intel) | `MyCalendar-2.2-macOS-Intel.dmg` |
| Ubuntu / Debian / Mint / Pop!_OS | `MyCalendar-2.2-Linux-amd64.deb` |
| Fedora / RHEL / openSUSE | `MyCalendar-2.2-Linux-x86_64.rpm` |
| Any Linux distro | `MyCalendar-2.2-Linux-x86_64.AppImage` or `.tar.gz` |
| Anything with Java 17+ | `MyCalendar-2.2.jar` |

**Coming from v2.0 or v1.0?** Install v2.2 once with the terminal command or a download. Updates are automatic after that, and your calendar carries over.
