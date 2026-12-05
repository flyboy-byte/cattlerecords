# The look: retro simplicity

Owner's call (2026-12-05): keep this look, and enforce it now and in future. It is a paper record book:
warm paper, dark ink, ruled lines, square corners, serif words, ear tags in their real colors.

## Rules
1. **Flat.** No shadows, gradients, blur, glow or animation for show.
2. **Colors by name** from `Ui.kt` / the palette in `Settings.kt`. Red is for headings, today and adding; `Danger` for
   overdue and warnings. All four palettes must work.
3. **Square corners** (`Square`). Only ear tags are rounded.
4. **One button** (`BigButton`): solid = the main thing or the picked choice, outlined = everything else.
5. **Our own pieces, not Android's:** `Confirm`, `Popup`, `DatePick`, `MonthGrid`, `TickBox`, `Mark`, `Link`, `Field`,
   `Choices`, `Page`, `Heading`, `Rule`. Need something new? Draw it in `Retro.kt` in the same hand.
6. **Readable outdoors:** nothing under 15sp, tap targets 56dp or more.
7. **Plain words**, one job per screen, confirm before anything destructive.
8. **Outside the app too** (web pages, maps, README pictures): same paper, ink and lines.

## Enforced by
`DesignTest` fails the build on stock Android widgets, loose colors, rounded corners or tiny text. It can't judge
layout: render with `SHOTS=<dir>` and look.

## Not covered
Android's own screens (permission prompts, the update installer, the share sheet) can't be restyled.
