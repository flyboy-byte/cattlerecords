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

## After 1.0.0 (from Logan, 2026-12-05; proposal built on main, not released)
- Milk cows are **completely separate**. The only reason to have them is AI: heat, when bred, calendar dates.
- Bull and money are very much not the focus.
- 1.0.0 gets this wrong: milk cows sit in the main tree and its calved count, and under More.
- Claude's proposal: milk cows leave the main tree; own page with a month calendar and per cow Heat / AI / Calved,
  showing next heat watch (about 21 days), preg check and due date. Bull and money stay buried.
- Logan: streamline, make each action simple, ask simple questions when needed, "do your proposal".
- Heifer calves of milk cows **stay to milk** (switch on by default). No bull/straw box on AI (old entries still show).
- Preg check timing: Logan doesn't know yet; 35 days stays as a placeholder.
- Released as 1.1.0 (Logan first said hold, then "log and ship", 2026-12-05).
- **Open: Logan is on the fence about how to separate milk and beef cows in the UI.** Under More is not settled.
- Also unconfirmed: dry off 60 days.
- Milk cows button sits under More (Logan: "should be under more. Maybe", so open to change).
- Assumed numbers: heat cycle 21 days, preg check 35 days after AI, dry off 60 days before due.
