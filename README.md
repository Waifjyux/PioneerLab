<p align="center">
  <img src="docs/logo.svg" alt="PioneerLab logo" width="120">
</p>

<h1 align="center">PioneerLab</h1>

<p align="center">
  <a href="https://pioneer-lab.net"><b>▶ Try it at pioneer-lab.net</b></a>
</p>

A production planner for **Satisfactory 1.2**, made for **first-time pioneers**. Build your factories on a grid,
drop machines into them, connect them with belts and pipes and see right away what goes in, what comes out and how
much power it all needs.

**Who it is for:** players who are new to Satisfactory and don't want to be overwhelmed. PioneerLab looks more like
building in the game than like a spreadsheet: start with one miner and one smelter, and add more when you need it.
Nothing has to be understood up front – the recipe follows from what you connect, the number of machines can be set
with one click, and hints are just hints. If you are a veteran looking for perfect ratios over your whole world,
an optimizing planner like Satisfactory Tools is probably the better fit.

> Work in progress – the basics work, more features are coming step by step.

## Features

- **Factories on a grid** – every factory is a box, machines snap into grid cells, connections are drawn as
  conveyor belts and pipes with 90° corners like in the game
- **Connect first, pick the recipe later** – connect a miner to a smelter and the smelter picks Iron Ingot by
  itself; the recipe list only shows recipes that fit the connections
- **Auto balance** – one click sets the number of machines so everything that comes in is used, optionally with
  the exact clock speed (e.g. 9 smelters at 92.59 %)
- **Auto setup** – "I need 40 Modular Frames per minute": the whole chain is planned and built, with base or
  alternate recipes, and any step can come from outside instead
- **Factories together** – connect what one factory has left to what another one needs
- **Overview table** – everything made and used in your world, per resource and per factory
- **Undo / redo** (Ctrl+Z / Ctrl+Y)
- **Overclocking and Somersloops** with the correct power formula
- **Belt and pipe overview** – hover over a belt to see how many belts of each tier you need and how full they are
- **Alternate recipes** – off, only the ones you unlocked, or all
- **World settings** – recipe cost and power consumption multipliers (Advanced Game Settings)
- **Stats** – power used / made per factory and for the whole world, factory inputs and outputs
- **Save and load** as a file or as text (copy / paste)
- **Light and dark mode**

All game data (items, fluids, 276 recipes, machines, power values, extraction rates, generator fuels) is from
Satisfactory 1.2 and checked against the game's own `CommunityResources/Docs/en-US.json`.

## Run it yourself

The easiest way is **[pioneer-lab.net](https://pioneer-lab.net)** – nothing to install. To run it locally you need
Java 21:

```bash
./mvnw spring-boot:run
```

Then open http://localhost:8080. An example world to try out (iron and copper) is in
`src/test/resources/saves/example.json`, a bigger one with linked factories and power in
`src/test/resources/saves/example-world.json` – load them via **World → Load** (upload the file or paste the text).

To host it yourself on a server (Docker + automatic HTTPS), see [DEPLOY.md](DEPLOY.md).

## Roadmap

- [ ] belt / pipe tier per connection with a warning when it is too slow
- [ ] saves as files and shared sessions
- [ ] splitters, mergers and storage as buffers
- [ ] transport type between factories (belt, train, truck, drone)
- [ ] smarter planning (fewest buildings / least power, reuse of byproducts)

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

If you find a wrong value or a bug, please [open an issue](https://github.com/Waifjyux/PioneerLab/issues/new/choose) and attach your save file
(World → Save → Download file) – with it I can see exactly what you see.

## License

PioneerLab is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0). You can use, change
and share it, but every changed version – also one that only runs as a website – has to be published under the same
license, so it stays open for everyone.

## Disclaimer

PioneerLab is a fan project and not affiliated with Coffee Stain Studios. Satisfactory is a trademark of
Coffee Stain Studios.
