# Cow Records

Simple herd records for Android. Tag numbers and dates, big buttons, works with no signal.

| The herd | Add a calf | Milk cows | Calendar |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/herd.png" width="200" alt="The herd as a family tree"> | <img src="docs/screenshots/add-calf.png" width="200" alt="Adding a calf with a big number pad"> | <img src="docs/screenshots/milk-cows.png" width="200" alt="Milk cows with their next dates"> | <img src="docs/screenshots/calendar.png" width="200" alt="Milk cow calendar"> |

## Get it

1. On the phone, **[download the latest version](https://github.com/flyboy-byte/cattlerecords/releases/latest)** (the file ending in `.apk`).
2. Open it and allow the install.

That's it. When there is a new version the app shows an **Update** button.

## What it does

- **Add the whole herd fast:** pick a tag color and a range of numbers, switch off the ones you don't have
- **Match calves to mothers** by tapping them
- **See each family:** open a cow to see her calves, and theirs
- **Add a calf:** number, heifer or steer, save
- **Milk cows by name:** heat and AI dates, calf due date, A2 test result
- **Calendar** of milk cow dates, with reminders if you switch them on
- **To-do list**, sold cows, bull dates
- **Settings:** a few colors, bigger words, voice typing

## Sharing between phones (optional)
Up to 10 phones can keep one set of records. On each, open **More → Settings** and type the 10-digit code under
**Share with other phones**. With no signal you keep working; it catches up later, and the newest change wins.
To run your own server, see [server/](server/README.md).

## Voice typing (optional)
Paste your own [Groq](https://console.groq.com/keys) key under **More → Settings** and a **Talk** button appears for
to-do items and names.

## Good to know

- Records stay on the phone unless you join sharing. No account.
- On GrapheneOS, switch on the **Network** permission for Cattle Records, or updates and voice won't work.
- The internet is used to look for updates on GitHub, and for voice typing if you add a key: what you say (and your
  cows' names, to spell them right) is sent to Groq. If you join sharing, your records go to that server.
- **There is no backup yet.** Sharing is not a backup: a deletion reaches every phone.
- If something goes wrong: **Settings → Save log to Downloads**.
- New and not yet well tried on real phones.

[GPL-3.0](LICENSE)
