# Direction: cow records

## What matters
- Mostly **tag numbers and dates**. A top-down view of the herd, like a family tree or file directory.
- In spring every cow is already in; adding a calf with its date to each mother must be very easy.
- Whole-herd import by tag color and number range, switching off the numbers that aren't there.
- The user is not technical: useful, but not much more complex than it is now.
- Mothers are known for half to most of the herd, so matching must be easy.
- Calves are tagged and bull calves steered at birth. A kept heifer keeps her tag. A number can repeat across colors.
- Milk cows are separate; they are there for AI: heat, when bred, calendar dates. Their heifer calves stay to milk.
- Milk cows are named.
- Auto-update like FocusFence. README super simple, with screenshots, no build-it-yourself.
- Bull and money are not the focus. Backup is for later.

- 2026-12-05: bottom bar is Beef cows / Milk cows / More, with + Add up by the title; "Past cows" is "Sold cows".

## Open
- Preg check timing (35 days is a placeholder). Dry off at 60 days is unconfirmed.
- Past years side by side; whether calf tag color changes by year.

## Released as 1.3.0 (2026-12-05)
The 12-item list: milk due dates and beef-style list, A2 result, no medicine or weight logging, own-task to-do list,
calendar under More, voice dictation (Groq, light tidy, tap-talk-tap), money removed, Sold/Died to Past cows with no price,
settings with color choices.

Cow names are sent to Groq as a spelling hint (OK with the owner).

Claude's choices, to confirm: died goes to Past cows too; reminders are milk dates only, off until switched on
(heat 1 day ahead, preg check same day, dry off 3 days, calf due 7 days); colors Paper / Green / Blue / Bright;
no mic button without a key or signal (use the keyboard's mic).

## Open
More calendar features; milk/beef split in the UI; preg check timing (35) and dry off (60); backup; whose Groq key.

2026-12-05: self-update and voice work on the phone (GrapheneOS had Network permission off by default). Dictated to-do
items should become **separate lines on the one list, added right away** (1.4.0).
