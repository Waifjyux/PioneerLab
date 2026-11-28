# PioneerLab

A production planner for **Satisfactory 1.2**. Build your factories on a grid, drop machines into them, connect them
with belts and pipes and see right away what goes in, what comes out and how much power it all needs.

> Work in progress – the basics work, more features are coming step by step.

## Features

- **Factories on a grid** – every factory is a box, machines snap into grid cells, connections are drawn as
  conveyor belts and pipes with 90° corners like in the game
- **Connect first, pick the recipe later** – connect a miner to a smelter and the smelter picks Iron Ingot by
  itself; the recipe list only shows recipes that fit the connections
- **Auto balance** – one click sets the number of machines so everything that comes in is used, optionally with
  the exact clock speed (e.g. 9 smelters at 92.59 %)
- **Overclocking and Somersloops** with the correct power formula
- **Belt and pipe overview** – hover over a belt to see how many belts of each tier you need and how full they are
- **Alternate recipes** – off, only the ones you unlocked, or all
- **World settings** – recipe cost and power consumption multipliers (Advanced Game Settings)
- **Stats** – power used / made per factory and for the whole world, factory inputs and outputs
- **Save and load** as json text (copy / paste)
- **Light and dark mode**

All game data (items, fluids, 276 recipes, machines, power values, extraction rates, generator fuels) is from
Satisfactory 1.2 and checked against the game's own `CommunityResources/Docs/en-US.json`.

## Run it

Needs Java 21.

```bash
./mvnw spring-boot:run
```

Then open http://localhost:8080. An example world to try out (iron and copper) is in
`src/test/resources/saves/iron-and-copper.json` – copy the text and paste it via **World → Load (paste text)**.

## Roadmap

- [ ] recipe lookup / planner ("what do I need for 10 Heavy Modular Frames per minute?")
- [ ] connections between factories
- [ ] belt / pipe tier per connection with a warning when it is too slow
- [ ] undo / redo
- [ ] saves as files and shared sessions

## Hobby project

PioneerLab is a hobby project that I work on in my free time. I plan to keep working on it, but I can't promise
that it will still be maintained in one or two years. If you want to build on it or keep it alive, feel free to
fork it.

## AI disclaimer

This project is built together with generative AI (Claude Code). To be clear about who did what:

**Me** – I'm a backend developer. I planned the project and its structure and wrote the core backend: the machine /
recipe model with its capability interfaces, the calculations and the overall architecture. I decide what gets built
and how it should work, and I review and test the results.

**AI** – everything else was written by AI following my plans:

- the complete **frontend** (Vaadin / React ui, styling, icons and sprites)
- **generating and populating the game data** – recipes, machine stats, power values, fuels and extraction rates,
  generated from community data and the game's Docs file and checked against the Docs with scripts and tests
- the **ui specific backend parts** that go beyond the core backend and only exist for the editor: connection
  handling, machines without a recipe, auto balance, belt / pipe tiers and the alternate recipe settings
- most of the tests

If you find a wrong value, please open an issue.

## License

PioneerLab is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0). You can use, change
and share it, but every changed version – also one that only runs as a website – has to be published under the same
license, so it stays open for everyone.

## Disclaimer

PioneerLab is a fan project and not affiliated with Coffee Stain Studios. Satisfactory is a trademark of
Coffee Stain Studios.
