# Coats

Status: built. Approved 2026-12-26. Part of #74 (the coats; renaming a pet stays open).

## Why

Every cat is ginger. A second pet looks like a copy of the first, so there is little reason to adopt one, and the cat you have doesn't feel like yours. With its own coat, each cat is somebody.

## What the player sees

**Adopting.** Three kittens in different coats look out of a wide cardboard box, evenly spaced, with the middle one's head in the middle of the box. Tap one: it sits up, shuts its eyes happily, meows, and a heart rises. The text names its coat ("The black one likes you. What will you call it?"). "Adopt" works once a kitten is picked and has a name.

"Meet another litter" brings three others. Nobody is picked then, and a name that is already typed stays. The coats are dealt like cards: those you haven't met yet come first, so the third litter at the latest has shown all seven.

**After that.** The cat has its coat wherever it is drawn: in the room, in the park, in the list of pets, and in the tail, paws and eyes that give it away in hide and seek. The list of pets names the coat too ("Adult calico cat").

## The coats

| Coat | Fur | Markings | Eyes |
|---|---|---|---|
| Ginger | as today, pixel for pixel | stripes | green |
| Grey tabby | cool grey, white bib and socks | darker stripes | green |
| Black | plum black, lighter than the outline | none | gold |
| Tuxedo | plum black | white muzzle, bib, belly and socks | green |
| White | warm white | none | blue |
| Calico | white | an orange and a black patch on head and body, black tail | green |
| Siamese | cream | dark ears, muzzle, legs and tail | blue |

## Rules

- A coat is only looks. It changes no stat, line or sound.
- It is for life: chosen once, no changing it later.
- Cats from before the update are ginger.
- All coats are equally likely. None is rare or has to be earned.
- The kittens in a litter always have three different coats.

## Approaches

1. **A drawn sheet for each coat (chosen).** `generate_cat.py` draws every pose once per coat, so markings follow the body as it moves. About 180 KB per coat, 1.1 MB in all. The app loads only the sheets it shows.
2. **Swapping colours while the app runs.** Almost no extra size, but it can only exchange one colour for another: no calico patches, no Siamese points, and code to do it wherever the cat is drawn.
3. **A colour tint**, as #74 suggests. One line of code, but it colours the eyes, nose and white fur too, and can only darken: no white, no grey.

## How it is built

- **Drawing.** Colours and markings move out of the rig into a `Coat`, beside `Build` for the proportions. Patches are placed relative to the part of the body they are on, so they don't swim when the cat walks. Files are named `cat_<stage>_<coat>.png` and `tell_<stage>_<coat>.png`. The ginger ones must come out identical to today's.
- **Rules.** `Coat` is an enum in `domain/`. `Litters` deals the coats: pure, with an injected `Random`.
- **Saving.** `pets` gets a column `coat`, `'Ginger'` for every existing row. The database goes from version 4 to 5. Coats are saved by name, so they can't be renamed later.
- **Drawing it in the app.** `CatAnimations`, `tellFor` and everything that calls them take the coat along with the stage. There is no default, so that a forgotten place is a compile error and not a ginger cat.
- **The box.** `box_back` and `box_front` are redrawn wider. They are used nowhere else. A phone on its side has small art pixels, so there the kittens sit further apart, in `box_wide_*`, to be wide enough for a finger. The line "Cat (more species coming soon)" makes way for the new button.
- **For TalkBack** each kitten is a choice in a group ("Calico kitten", selected or not), at least 48 dp wide.

## How we know it works

- Every pet from a version 1, 2, 3 or 4 database is still there after the update, and ginger.
- A litter never has the same coat twice, and three litters show all seven.
- The coat survives closing the app, and reaches the room, the park, the list and hide and seek.
- The ginger sheets have not changed by a pixel.
- Pictures of every coat in every stage and pose, by day and night, looked at by a person.

## Not in this

Renaming, changing a coat later, rare coats, collars and other clothes, and other species.
