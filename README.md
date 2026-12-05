<p align="center"><img src="docs/images/logo.png" alt="DyDiscord logo" width="128"></p>

# DyDiscord — Minecraft and Discord Made Simple

**Link your accounts. Share your chat. Connect your community.**

DyDiscord is a Minecraft–Discord integration plugin for survival, SMP and community servers. Connect player accounts, bring conversations together and follow your server through your own Discord bot.

DyDiscord combines private account linking, two-way chat, Minecraft-to-Discord roles, configurable rewards, giveaways and staff tools in one plugin. **Version 1.5.0** adds a staff chat bridge, Discord pings from Minecraft chat, a live player count in the bot status and channel topic, blocked words and blocked console commands, cleaner Discord cards and a lighter console relay, while preserving existing account links, custom settings and translations.

---

## New in 1.5.0

**Staff chat.** `/staffchat <message>` (or `/sc`) talks to online staff and a private Discord channel at the same time. Replies written in that channel show in game for staff only, and staff chat never reaches the server console.

**Discord pings.** With `chat.mentions`, writing `@Name` in Minecraft chat pings that player's linked Discord account. Only online, visible, linked players can be pinged.

**Live player count.** The bot can show "12/50 players online" as its Discord status, and a channel topic can show players, TPS and the Minecraft version, with an offline line when the server stops.

**Blocked words and commands.** `chat.blocked-words` keeps chosen words out of the relay in both directions. `console.commands.blocked-commands` keeps commands such as `op` or `stop` out of the Discord console, even for allowed staff.

**Cleaner cards.** Tickets, logs, alerts and `/whois` use a new card layout with a small source and time footer. The status card shows uptime and a colored TPS mark, and join and leave cards show the player's head with webhook chat.

**Lighter and safer.** Fewer Discord requests from the console relay, faster log cleanup and chat relay, and fixes for archived ticket threads and Folia session numbers.

Every new option starts off.

## Choose your server build

| Package | JAR | First startup |
| --- | --- | --- |
| Small | `DyDiscord-1.5.0.jar` | Internet access to resolve required libraries |
| Standalone | `DyDiscord-1.5.0-standalone.jar` | Libraries included; available on GitHub |

Install **one** JAR per server. Both packages provide the same features for **Bukkit, Spigot, Paper, Purpur and Folia**, with **Minecraft 1.20.x–26.x** as the current compatibility range. Stop the server and back up the full DyDiscord folder before replacing the JAR. Existing accounts do not need to be linked again.

Java 17 bytecode; use the runtime required by your server. Proxy platforms are outside the current support claim. Optional integrations must support your selected server too. [Compatibility notes](https://github.com/DyPlugin/DyDiscord/blob/main/docs/compatibility-test.md) · [Upgrade guide](https://github.com/DyPlugin/DyDiscord/blob/main/docs/upgrade-and-rollback.md) · [Downloads](https://github.com/DyPlugin/DyDiscord/releases)

## Why DyDiscord?

**Your bot, your community.** Use your own Discord application and keep account linking, chat and console output in separate channels. The bot runs inside Minecraft; no separate bot process or external database is required.

**Private account management.** Players link through a private Discord form and view their account details privately. Unlinking requires confirmation. The account panel and private slash commands share the same account system.

**Choose what you use.** Enable either chat direction, event messages, role synchronization, rewards or console access as needed. You can turn off the panel and keep command-based account access.

**Five languages.** English, Turkish, German, Spanish and Russian messages are included. Commands use English words, and Turkish also accepts its own command words and ASCII spellings. Help and TAB follow the effective language and permissions. Explicit game/player language choices are respected; otherwise game messages follow the client or bot language.

## Link accounts, your way

Players run `/dydiscord link`, then enter their temporary, single-use code through Discord `/link` or the account panel. The panel keeps **Link Account → Unlink → My Account** in one card, using your server icon or a custom image.

Each Minecraft account links to one Discord account. Linking never grants Minecraft permissions or OP. Account records remain in local SQLite storage across restarts and supported upgrades.

## Share the conversation

Forward public Minecraft chat to Discord, Discord chat to Minecraft, or both. Message formats and optional **join, leave and death embeds** are configurable; player messages are not translated.

Minecraft ranks can come from LuckPerms, with Vault Chat as a display fallback. Discord messages use the member's server display name and highest eligible role, including its primary color. Players can use `/dydiscord chat on|off` to show or hide incoming Discord chat for themselves.

Forwarded messages do not create Discord mention notifications, unless `chat.mentions` is on: then `@Name` pings only that linked, online player. Bot/webhook messages and edits are not relayed; with `chat.attachments`, images, files and stickers appear as clickable links. Unknown Minecraft chat listeners pause outbound forwarding to protect private or moderated conversations; those systems need a supported integration.

## Keep Discord roles in step

Give linked members configured Discord roles without requiring LuckPerms. With LuckPerms, map real direct, inherited and temporary Minecraft group memberships to Discord role IDs. Temporary ranks are checked while players are offline, and unlinking or changed rules retain the information needed to clean up old managed roles.

Role synchronization runs **Minecraft → Discord**. In the other direction, optional `discord-groups` rules give LuckPerms groups for Discord roles; staff groups need explicit permission and groups given by hand are never removed. Only configured roles are managed; unrelated roles stay untouched. The bot needs **Manage Roles** and sufficient role hierarchy. Privileged, integration-managed and console-access roles are blocked from automatic distribution.

## Reward participation

Optional **first-link and boost rewards** run your installed providers' console commands. Use your existing rank, economy or website system to provide temporary ranks, currency, items or site credit. DyDiscord does not bundle those providers, and command dispatch does not prove an external reward was delivered.

Create persistent **button giveaways** with optional linked-account or role requirements. DyDiscord records entries and draws winners; the owner delivers the prizes. Discord server information, player lists, configured addresses and useful links help members find what they need.

## Follow your server from Discord

Relay actual server output to a separate console channel. Optionally authorize trusted Discord roles to run Minecraft console commands. **Log forwarding and command execution have separate switches.** Public console channels are allowed, so anyone with channel access can read the output.

The relay shows real server output without extra technical acceptance/rejection replies. Normal shutdown attempts a short yellow notification before disconnecting; bot restarts and reloads do not send it. Delivery cannot be guaranteed during crashes or network failures.

A separate status card keeps one message up to date with the server state, and an optional log channel follows DyClaim, DyRTP and DyHomes activity. Health alerts warn staff about low TPS, high memory use and player milestones, and support tickets, `/whois` and staff chat help staff answer players from Discord. The bot status and a channel topic can show the live player count.

## Familiar commands

| Command | Purpose |
| --- | --- |
| `/discord` | Show the Discord invitation |
| `/dydiscord link` | Get your private linking code |
| `/dydiscord status` | View your linked account |
| `/dydiscord unlink` | Start unlink confirmation |
| `/dydiscord chat on` or `off` | Show or hide incoming Discord chat |
| `/report <player> <reason>` | Report a player to the staff |
| `/ticket <message>` or `close` | Open, add to or close a support ticket |
| `/cheatcheck <player> [end]` | Start or end a cheat check (staff) |
| `/staffchat <message>` | Talk in staff chat, also in Discord (`dydiscord.staffchat`) |
| `/dyda help [page]` | Browse permitted administrator commands |
| `/dyda doctor` | Check setup, intents and permissions |
| `/dyda reload` | Apply valid settings and translations |

The long `/dydiscord admin` path remains available.

## Get started

1. Install one of the packages and start your server to generate the files.
2. Create your own Discord bot, invite it and configure `token` and `guild-id` in `plugins/DyDiscord/bot.yml`.
3. Reload valid settings, choose the channels you need and run `/dyda doctor`.
4. Enable the required Discord intents for the features you use. Message commands, console input and incoming Discord chat need Message Content Intent; member-event features need Server Members Intent.

Settings and messages include short English comments. Anonymous [bStats](https://bstats.org/plugin/bukkit/DyDiscord/34918) statistics can be turned off with `metrics.enabled: false`. Back up the complete data folder before upgrades; restoring local data does not undo Discord role changes or reward commands already executed.

## Source and support

[Documentation](https://github.com/DyPlugin/DyDiscord#readme) · [Türkçe rehber](https://github.com/DyPlugin/DyDiscord/blob/main/docs/README.tr.md) · [Report an issue](https://github.com/DyPlugin/DyDiscord/issues) · [Discord support](https://discord.gg/dyhub) · [License](https://github.com/DyPlugin/DyDiscord/blob/main/LICENSE)

**By Claww / DyPlugin.**
