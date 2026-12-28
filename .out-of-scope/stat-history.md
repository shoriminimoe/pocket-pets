# Graphs of a pet's stats

The game has no history or graphs of hunger, cleanliness, happiness or energy.

## Why this is out of scope

The cat itself should tell you how it is doing: how it looks, what it says, what it does. The four bars are there for a quick look. A graph would make the pet something to monitor instead of someone to play with.

It would also cost more than it seems. Care events record what was done and when, not the stats, and only the last 100 are kept, about two days' worth. A graph would need a table of its own, filled in the background, and a database migration.

## Prior requests

- #73: "Feature: 7-day stat-history graph from CareEventEntity"
