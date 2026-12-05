# Direction: cow records (built as 1.0.0 on 2026-12-05 at Logan's "do it and publish as full release")

## From Logan
- Called **cow records**. Mostly **tag numbers and dates**; that is the biggest thing.
- Top-down view of the herd. In spring every cow is already in, and adding a calf with its calving date to each mama is very easy.
  ("capping date" was read as calving date.)
- Visualize as a relationship table, like genealogy or file directories.
- Keep all current features; milk and bull matter much less, money and the rest too.
- Mass import (startup, seeding): popup, pick **tag color** and number range, get a list of the numbers, each with an on/off
  switch to account for gaps such as sold cows.
- 5 or 10 colors for now; sort by color when there is more than one.
- The same number can show up in two colors (confirmed).

- Dad is not technical: don't dumb it down until it's unusable, but not much more complex than it is now.

- Mothers are known for half to most of today's herd; **making matches should be easy**.

- Backup: later.

- "Birth, tag and steering": calves are tagged and bull calves steered at birth (confirmed). Calf entry: number, Heifer or Steer, date = today.
- A kept heifer keeps her birth tag for life (Claude read "Yup" as covering this).

## Claude's proposals (not decided)
- File-tree main screen, closed = one line per cow with this spring's date or "+ calf" (`build/mock/tree.png`).
- Own number pad in a slide-up panel for adding a calf.
- 10 colors; color plus number identifies a cow (needs a color field, database version 3 and a migration);
  switches start on; import creates tags only, family links later (optional "add her calves" tapping existing tags).
- The tree replaces the List/Tags/Family/Years views.

- Matching screen: tap a mother, tap her calves on a board of tags, next (`build/mock/match.png`).

## Open
Fixing mistakes; sold/died leave the main screen; whether calf tag color changes by year; twins; keeping bull calves and steers out of the waiting list.
Every cow as a top-level line or only each family's oldest; what color means; past springs side by side;
whether milk cows are on the main screen.
