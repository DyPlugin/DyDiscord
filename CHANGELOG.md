# DyDiscord 1.5.0

This release adds a staff chat bridge, Discord pings from Minecraft chat, a live player count in the bot status and channel topic, blocked words and blocked console commands. It also gives every Discord card a cleaner look and makes the plugin lighter on busy servers. Account links, settings and custom translations are kept, and every new option starts off.

## Added

- **Staff chat.** `/staffchat <message>` (alias `/sc`) sends a message to every online player with `dydiscord.staffchat` and to the `staff-chat.channel-id` Discord channel. Messages written in that channel show in game for staff only.
  - Turn it on with `staff-chat.enabled`. The channel must be private and different from the console, panel, chat and ticket channels. Staff chat is never written to the server console.
  - Needs the Message Content intent. `dydiscord.staffchat` is given to operators through `dydiscord.admin`.
- **Discord pings from Minecraft.** With `chat.mentions`, writing `@Name` in Minecraft chat pings that player's linked Discord account. Only online, visible, linked players can be pinged, at most 3 per message, and `@everyone`, `@here` and roles are still never pinged.
- **Player count in the bot status.** With `presence.enabled`, the bot shows "12/50 players online" as its Discord status. `presence.type` picks `watching`, `playing`, `listening` or `competing`.
- **Live channel topic.** With `channel-topic.enabled`, a channel topic shows the online players, TPS and Minecraft version, and an offline line when the server stops. It uses `channel-topic.channel-id`, or the chat channel when empty, and changes at most every `channel-topic.interval-minutes` (10 or more, because Discord limits topic edits). The bot needs Manage Channel there.
- **Blocked words.** `chat.blocked-words` lists words that stop a message from being relayed, in both directions. Matching is whole-word and ignores case.
- **Blocked console commands.** `console.commands.blocked-commands` lists commands that can never be run from the Discord console channel, even by allowed staff, for example `op` or `stop`. Plugin prefixes such as `minecraft:op` are blocked too, and every blocked attempt is written to the audit log.
- All new texts in English, Turkish, German, Spanish and Russian.

## Changed

- **Cleaner Discord cards.** Ticket threads open with a titled card, and ticket, staff, alert and plugin log lines show a small footer with their source and the local time. `/whois` has a heading and turns green while the player is online.
- **Status card.** Shows the server uptime and a green, yellow or red mark next to the TPS. An unchanged card is no longer edited every update; it is refreshed at most every 10 minutes.
- **Join and leave cards** show the player's head and name when webhook chat is on.
- **In-game help** has a new layout with a clear header and separators.
- **Lighter console relay.** The console channel's permissions are checked once a minute instead of on every output flush, which saves several Discord requests per second on busy servers.
- **Faster log cleanup.** Console lines are cleaned with patterns compiled once instead of about ten new patterns per line, and line sizes are counted without copying the text.
- **Faster chat relay.** Text that needs no cleanup skips the cleanup patterns, vanish and mute checks no longer copy metadata lists, and each chat line compares settings by reference first.
- **Less database work on join.** A joining player is looked up once, and the stored name is only written when it changed.

## Fixed

- An archived ticket thread looked closed to DyDiscord, so the player's next message opened a second ticket. The thread is now found and reopened; locked threads still count as closed.
- On Folia, two regions could start a bot session at the same moment and get the same session number. Session numbers are now safe across threads.
- Chat events were read again from the main thread after the chat plugin had finished with them. The message, recipients and cancelled state are now copied on the event's own thread.
- A joining player's name update failed while the database was read-only, even when the name had not changed.

## Upgrading

Stop the server, back up the JAR and the `plugins/DyDiscord` folder, then replace the JAR with **one** 1.5.0 package (`DyDiscord-1.5.0.jar` or `DyDiscord-1.5.0-standalone.jar`). New settings and messages are added; links, settings and translations are kept. Turning staff chat on or off needs a bot restart (`/dyda bot restart`).

Full changelog: https://dynastyplugins.com/dydiscord/versions/1.5.0
