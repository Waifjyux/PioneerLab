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

- **A short tutorial** – a guided tour in a practice world that is not saved: one miner, a few smelters and
  constructors, Auto balance, the logistics mode and Auto setup, step by step. Start it from the "?" in the top bar,
  close it any time.
- **Build like in the game** – factories are boxes on a grid, machines snap into cells, belts and pipes have
  90° corners. Hover a belt to see which belt tier you need.
- **Connect first, the recipe follows** – link a miner to a smelter and it picks Iron Ingot by itself. Change the
  ore of the miner later and the machines below follow (Copper Ore -> Copper Ingot).
- **One click for the right numbers** – Auto balance sets the number of machines (and the exact clock speed),
  Auto setup builds a whole chain like "40 Modular Frames per minute" – or as much as you need for "1000 MW of
  power". Choose what happens with left overs: use them in the factory, burn them, sink them or send them out.
- **Logistics mode (experimental)** – switch a factory from simple belts to real splitters, mergers and junctions.
  Auto setup lays the manifolds for you with tidy, short belts that never run through machines, simple splits stay
  simple (one miner, two smelters = one splitter) and lines that need more than your fastest belt are split side by
  side. The factory is simulated like in the game: too small belts, backed up lines and machines that stand still
  show up right away. Switch back to Simple and your layout is kept – change something and only that part is laid
  again. If your belts are too slow for a factory, PioneerLab tells you which tier you need and lays it again with a
  faster one.
- **Your progress** – tell PioneerLab which miners, belts and pipes you have unlocked (and which alternate recipes),
  Auto setup plans only with those. New worlds start like a new game: Mk.1 belts and pipes.
- **Build cost** – what all the buildings of a factory (or a selection) cost to build.
- **Plan together** – start a session, send the link and a password to your friends and build the same world at
  the same time. Every change shows up for everybody right away, with the name of who made it floating at the
  machine.
- **Factories together** – send what one factory has left to another one, see it all in the overview table.
- **Select several machines** – Ctrl + click or Ctrl + drag, then move, delete or duplicate them (Ctrl + D).
- **The details are there** – overclocking, Somersloops, alternate recipes, game settings, power for every factory.
- **Your worlds are saved** – no account, no password: your world is stored as soon as you change something and is
  there again on your next visit. Up to 10 worlds and 20 Plan together sessions in the world menu (click the world
  name), switch with one click. A device code opens the same worlds in another browser.
- **Save as a file**, undo / redo, light and dark mode, drawn icons or the game's own pictures, an example world
  to look around in.

All game data (items, fluids, 276 recipes, machines, power values, extraction rates, generator fuels) is from
Satisfactory 1.2 and checked against the game's own `CommunityResources/Docs/en-US.json`.

## Run it yourself

The easiest way is **[pioneer-lab.net](https://pioneer-lab.net)** – nothing to install. To run it locally you need
Java 21:

```bash
./mvnw spring-boot:run
```

Then open http://localhost:8080. Two example worlds to try out are in `src/test/resources/saves`:
`example.json` (small) and `example-world.json` (bigger, with linked factories and power). Load them via
**World → Load** (upload the file or paste the text).

Plan together sessions and saved worlds are stored as json files in `./sessions` (`pioneerlab.sessions.dir`, the
worlds in `sessions/private`, the owners in `sessions/profiles`; kept two years, `pioneerlab.worlds.delete-days`). To host it yourself on
a server (Docker + automatic HTTPS), see [DEPLOY.md](DEPLOY.md).

## Roadmap

- [x] shared sessions (plan together with a link)
- [x] belt / pipe tier per connection with a warning when it is too slow (logistics mode)
- [x] splitters and mergers (logistics mode)
- [x] reuse, burn or sink byproducts in Auto setup
- [x] worlds saved without an account, several worlds per player
- [ ] recipe cost multiplier rounded per craft exactly like the game
- [ ] smart / programmable splitters, priority mergers, storage as buffers
- [ ] transport type between factories (belt, train, truck, drone)
- [ ] smarter planning (fewest buildings / least power)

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
  handling, machines without a recipe, auto balance, belt / pipe tiers, the alternate recipe settings, the
  Plan together sessions, the saved worlds and the logistics mode (simulation, layout and belt routing)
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
