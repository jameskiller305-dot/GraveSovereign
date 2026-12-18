# Grave Sovereign (Paper 26.3)

Netherite sword plugin: undead royalty, death, necromancy, domination.

## Build
Requires JDK 25 and Gradle:

    gradle build

The jar is written to build/libs/GraveSovereign-1.0.0.jar. Drop it in your server's plugins folder.
Paper 26.3 is currently a beta line, so the build resolves the latest 26.3 beta API.

## Use
- /gravesovereign give [player]   gives the sword (permission gravesovereign.admin, default op)
- /gravesovereign reload          reloads config.yml
- /gravesovereign reset [player]  clears cooldowns and Soul Charges

## Controls
- Passive, King's Curse: Wither I (2s) on hit; every 3 hits = 1 Soul Charge (max 5)
- Ability, Royal Execution: right-click, 25s cooldown, consumes all charges for bonus damage
- Ultimate, Rise of the Fallen: sneak + right-click, 90s cooldown, 4 knights for 12s, survivors explode

An action bar shows Soul Charges and both cooldowns while the sword is held. Numbers are in config.yml.
