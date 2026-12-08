# Features

## 1.8.0 (2026-12-07)
Adding cows is one at a time on a number pad (color and kind stay put), replacing the tag-range import.
Pastures, the map and the milk cows' breeding record are taken out; what was entered stays stored.

## 1.7.0 (2026-12-07), sync server 1.3.0
- Beef page: arrows by the year show who calved then; branch lines in the family tree; marks (♀ ♂ ★ $ ✚).
- A cow's page: calving record with days between calves; milk cows get "This pregnancy" and a breeding record, with an
  optional straw or bull box when AI'd.
- Under More: Year at a glance (compare years, print or save the calving record as PDF), Preg check day, Count the
  herd, Note for several.
- Pastures: grazing history, acres, and a map you draw by tapping corners (creek, road, house too).
- Getting things back: deleted cows kept 30 days (under Sold cows); a copy of the whole book saved to a file and
  brought back; spreadsheets; "Check this one" when two phones changed the same thing.
- Settings: four ear tag shapes.

## 1.6.1 (2026-12-05)
Six more color schemes (Feed sack, Barn, Mint, Mustard, Denim, Plum), each shown as a little page of itself in Settings.

## 1.6.0 (2026-12-05), sync server 1.2.0
Pastures (under More): name them, see who is on each and for how long, move cows. Date picker, pop-ups, tick boxes and links redrawn in the record-book style. One "Preg check" button that then asks yes or no. Records from other phones are checked before they go in. "Delete this cow" is at the bottom of the cow's page (it was hidden under Change). Feedback page under More, sent to the server with no account. Joining with cows on both sides merges them (same tag color and number is one cow); closed phones sync every hour. One GitHub issue link instead of two buttons.

## 1.5.1 (2026-12-05)
With more than one tag color, the herd is stacked by color; each phone remembers which colors it has hidden.
One cow page with everything on it (the separate "What happened?" page is gone).
The family tree is always open: every cow's line shows without tapping. A second calf is added from the cow's page.
Settings has "Report a problem" and "Ask for a feature", which open a new GitHub issue with the version and phone filled in.

## 1.5.0 (2026-12-05), sync server 1.0.0
Sharing records between up to 10 phones with a 10-digit code (own small server, newest change wins). A log that Settings
saves to Downloads. Bottom bar: Beef cows, Milk cows, More; + Add beside the title. "Past cows" is now "Sold cows".

## 1.4.0 (2026-12-05)
Talking on the to-do list adds each job as its own line, right away. Every Talk button (to-dos, names, now notes) shows a
pop-up with what it heard, with Undo and fixing. A failed update check says why.

## 1.3.1 (2026-12-05)
Updates now behave like FocusFence: checks every time the app is opened (1.2.0 and 1.3.0 could wait 20 minutes), every
6 hours in the background, one notification per version, what's new, download progress, "Not now", on/off in Settings.

## 1.3.0 (2026-12-05)
Milk list in the beef style with due date and A2 result; calendar and own-task to-do list under More; past cows; settings
(colors, bigger words, milk date reminders, Groq key); voice dictation. Removed: medicine, "don't sell", weights, money,
sale price.

## 1.2.0 (2026-12-05): named milk cows, self-update
Milk cows are added and shown by name. The app checks GitHub when opened and offers an Update button.

## 1.1.0 (2026-12-05): milk cows apart
Milk cows are out of the main tree and matching, with their own page under More: Heat / AI'd / Calved, next date per
cow, month calendar. Their heifer calves stay to milk by default. No bull/straw box.
Open: how to separate milk and beef in the UI.

## 1.0.0 (2026-12-05): "cow records"
Tags and dates first. Import by color and number range with switches; mother matching by tapping; family-tree main
screen sorted by color then number; calf entry with its own number pad; mistakes fixable from the calf or cow;
milk, bull, money and to-do list under More. Replaces the tabs and the List/Tags/Family/Years views below.
Later: backup, past years side by side. Details and open questions: `docs/INTENT.md`.

Status 2026-12-04: triaged by questionnaire and built. Waiting on feedback from real use.
Herd: under 50 head including 15 milk cows (AI bred); bull out part or all of the year; bull calves are castrated.

## In now (0.1.0-beta.4)
- Find by tag or name; add, edit, delete
- Calves show which cow they came from (lists, calf page, spreadsheet); mother can be set by tag
- Medicine with withdrawal days and "do not sell" warning
- Weights, bred, preg check yes/no, calved, calving-soon list, notes, sold, died
- Milk cows under Herd > Milk; AI bull or straw; dried off, and a dry-off date 60 days before due
- Calving: born dead, or tag it later (listed under "Needs a tag")
- Bull in and out with calving window, for beef cows
- Expenses: date, amount, what for, yearly totals

## Added 2026-12-05
- Backup, restore and spreadsheet export **removed** (last present in tag v0.1.0-beta.3)
- Keyboard: number pad for tags with ABC switch, Next/Done, Save pinned above the keyboard
- Family: each cow's mother line and calves, including sold and dead
- Experiments: views List / Tags / Family / Years, All / Beef / Milk filter; add one, several at once,
  a run of numbers, or an older calf from its mother

## Look (picked 2026-12-05)
"C, the record book": paper, ink, ruled lines, serif, ear tags. Tabs Today / Herd / Add / Money; milk and bull live
under Herd and Today. Rejected: dark "night barn" and plain white-and-blue.

## Assumed, to confirm
- Dry off 60 days before due
- The bull runs with all the beef cows at once; milk cows are AI only

## Later, low priority
- Reminders ("maybe, not very stressed")

## Not wanted for now
Extra calving detail (ease, birth weight, castration, color or photo), group actions, weaning weights, shot details,
sale records beyond what's there, pastures, year summary, milk hold warning ("don't worry about it"), milk amounts.

Research behind this: `docs/research.md`.
