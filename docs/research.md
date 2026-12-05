# Research: what a cattle records app could include

2026-12-04. Herd: under 50 head, bull calves are all castrated ("we steer everything"; reading is Claude's). US assumed, not confirmed.
**Evidence:** [BOOK] = read in the document itself. [WEB] = search summary only. The feature list and ratings are Claude's proposals.

## What the real record books track
K-State Cow/Calf Record Book MF185 (2023) [BOOK]:
- **Calving:** cow, calf, date, sex, calving ease and vigor, birth weight, cow body condition, udder score, sire, weaning weight, remarks.
- **Scales:** calving ease 1 none, 2 some help, 3 mechanical help, 4 C-section, 5 abnormal presentation. Vigor 1 nursed at once to 5 dead
  on arrival. Udder 9 tight to 1 pendulous (suspension and teat). Docility 1 docile to 6 very aggressive. Body condition 1 to 9, 5 optimum.
- **Death loss:** date, ID, age group, reason (predator, abortion, scours, pneumonia, enterotoxemia, birth, accident, cold, other), disposal.
- **Bulls:** turnout (bull, pasture, in, out); soundness exam (age, condition, date, result).
- **Vaccination (group):** date, group, product, maker, serial, lot, expiry, IM or SubQ, dose, injection site, initials.
- **Treatment:** date, ID, diagnosis, treatment, serial, lot, route, site, withdrawal date, initials.
- **Pasture:** date in/out, head, weight, grazing days, degree of use. **Supplement/mineral:** date, product, lbs, head.
- **Purchases and sales:** date, description, head, total and average weight, $/cwt, total, marketing costs.
- **Yearly:** inventory by age group, calving counts per 21 days, first and last calf date.
- **Year letters** for tags (2026 = P, 2027 = R).

Missouri Extension G2045 [WEB, page read by a helper]: cows exposed, bull in/out, AI dates; preg check date and open/days bred; calving losses;
weaning weight with cow weight; purchases with bred status; disposals with reason. Results it computes: pregnancy %, calving %,
calving spread, weaning %, pounds weaned per cow exposed.

NDSU AS1731 health checklist (2026) [BOOK]: a yearly rhythm of pre-calving scours shots; birth (colostrum, tag, castrate);
branding (shots, castrate, implant); preweaning shots; weaning (boosters, deworm); preg check 45-90 days after the bull and cull
review (age, udder, feet, disposition); cow shots 30-60 days before breeding; bull shots and exam; 30-day quarantine for new cattle;
heifer brucellosis vaccination where required.

## Selling steers
- Preconditioned (VAC-45) sales want castrated, dehorned, vaccinated, boosted, weaned 45+ days, with proof; Oklahoma's needs third-party
  verification. [WEB] A printable **calf health sheet** would serve this.
- Age and source verification wants first and last calf birth dates and an electronic tag. [WEB]
- 205-day adjusted weaning weight compares calves of different ages; valid roughly 160-250 days. [WEB]

## Culling [WEB]
Open first, then calving problems and lost calves, bad udder/feet/teeth, temperament, late calving, age with poor condition.
An app can show these on one cow screen instead of making him remember.

## Taxes [WEB, verify with a preparer]
Keep raised and bought animals apart; purchase price and date; deaths with date; sales of breeding stock apart from market calves.

## Official ID [WEB]
Tags applied since 2024-11-05 for interstate movement must be electronic. Check with the state vet.

## Using it outdoors and by older users [WEB, thin]
Signal gaps where records are made; gloves, wet hands and glare make typing hard; skill and time are bigger barriers than owning a
phone. No US study of older ranchers and apps was found, and no useful forum complaints.

## Other apps [WEB, vendor claims]
Common: offline, calving, health, breeding, pastures, reminders, pedigrees, EID scanning, reports. Ranchr lists offline and bulk actions
as paid features. Group entry is a selling point.

## Feature catalogue (Claude's rating: ★ = build for this herd, ○ = if he wants it, ✕ = skip)
| Area | Item | Rating |
|---|---|---|
| Calving | Born dead / tag later | ★ |
| Calving | Easy / helped / vet (3 buttons, not 5 codes) | ★ |
| Calving | Birth weight | ○ |
| Calving | Udder, teat, vigor scores | ○ |
| Calves | Castrated (date, band or knife), dehorned, implanted | ★ |
| Calves | Weaning date and weight | ★ |
| Calves | 205-day weight | ○ |
| Groups | One action for many: shots, deworm, castrate, wean, weigh | ★ |
| Health | Dose, shot site, lot, remembered per product | ○ |
| Health | Death cause list | ★ |
| Health | Reminders: booster due, preg check | ★ |
| Breeding | Bull in / out with calving window | ★ |
| Breeding | Preg check: bred or open | ★ |
| Cows | Cow card: calves by year, last calf, open, problems | ★ |
| Cows | "Look at culling" flags | ○ |
| Cows | Temperament, body condition | ○ |
| Cows | Color or markings, photo | ★ |
| ID | Electronic tag number | ○ |
| Sales | Sell many at once, weight, price per cwt, buyer | ★ |
| Sales | Printable calf health sheet | ○ |
| Money | Bought-from and price | ○ |
| Money | Expenses (hay, mineral, vet) | ○ |
| Year | Calf crop summary | ○ |
| Land | Pastures and moves | ○ |
| Input | Voice notes / dictation | ○ |
| Skip | Pedigrees and EPDs, EID wand, accounting, accounts and sync | ✕ |

## Not known yet
Breeding method and season, whether he keeps heifers, how he sells, what he writes down now, region, how comfortable he is typing.

## Milk cows (15, bred AI; added after the first questionnaire)
All [WEB].
- **Medicine is a food safety matter:** milk and meat have separate withdrawal times; selling milk inside the milk time is illegal if the
  milk is sold. Records: cow, date and time, diagnosis, treatment, both withdrawal times. Keep at least two years.
  **The current app has one withdrawal field and only says "do not sell".**
- Breeding: heat seen, AI date, bull/straw used, preg check (a blog says 30-45 days after AI), times bred.
- Dry off about 60 days before calving (single blog source; confirm with him or the vet).
- Action lists (due for heat, preg check, dry off, calving) are the point of dairy records.
- Milk weights per cow: only if he measures.
Sources: https://www.fda.gov/animal-veterinary/animal-health-literacy/adequate-records-help-prevent-illegal-drug-residues-and-ensure-food-safety
https://www.mda.state.mn.us/sites/default/files/inline-files/Dairy-Treatment-Checklist.pdf
https://utia.tennessee.edu/publications/wp-content/uploads/sites/269/2023/10/W969.pdf

## Triage, round 1 (Logan, 2026-12-04)
- Breeding: bull out part or all of the year; AI on the 15 milk cows.
- Extra calving detail: **none** (born dead and tag-later still go in).
- Work and health: reminders, "maybe, not very stressed". Not picked: group actions, weaning weights, shot details.
- Business: **expenses**. Not picked: sale records, pastures, year summary.
