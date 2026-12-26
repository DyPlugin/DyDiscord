# DyDiscord 1.6.0

This release gives server shutdown a fixed time limit and supports Minecraft 26.4 and 26.4.1. It adds staff alerts from other plugins, a server freeze alert, ticket transcripts and two account linking options. Account links, settings and custom translations are kept, and every new option starts off.

## Added

- **Staff alerts from other plugins.** Plugins can post a short notice in a private staff channel with `DyDiscordAPI.sendStaffAlert(String source, String text)`.
  - Turn it on with `staff-alerts.enabled` and set `staff-alerts.channel-id`. `staff-alerts.ping-role-id` mentions a role with each alert.
  - The call works from any thread and never waits for Discord. It returns `true` when the alert was queued. It returns `false` when the bot is not connected, the feature is off or no channel is set.
  - Formatting and mentions are escaped. The source is cut at 32 characters and the text at 500. One source can send 10 alerts a minute, all sources together 30.
- **Freeze alert.** `alerts.freeze-seconds` (10 to 600) warns the alerts channel when the server thread stops ticking while players are online. A second message follows when the server responds again. It uses the channel, role and cooldown of the other health alerts.
- **Ticket transcripts.** `tickets.transcript-channel-id` receives a text file with the last 1000 messages of a ticket when the player closes it. The bot needs Attach Files in that channel and Read Message History in the tickets channel.
- **Minimum Discord account age.** `linking.min-discord-account-age-days` (up to 365) refuses to link Discord accounts that are too new. The code stays valid and no attempt is counted.
- **Link reminder.** With `linking.join-reminder`, unlinked players see a clickable message three seconds after they join.
- All new texts in English, Turkish, German, Spanish and Russian.

## Changed

- **Minecraft 26.4 and 26.4.1.** The supported range is now 1.20 to 26.4.1. Folia support covers builds up to 26.3.
- **Death and advancement messages** no longer depend on two game rule constants that the server API has marked for removal.
- **Slow Discord logins** run in the background. After 15 seconds without an answer, administrators get a notice and the bot commands work again. The bot connects on its own when Discord answers.
- **Lighter death messages.** A death now checks the visibility of the players named in the message. Before, it checked every pair of online players.

## Fixed

- Server shutdown could wait without a limit when Discord had not answered the bot login, for example during a rate limit, or when a database call was stuck. DyDiscord now stops within 10 seconds. The last 3 seconds are kept for closing the data files, and the log names any step that did not finish.
- A link confirmation that was running during shutdown could hold up the server for about 3 seconds.
- A Discord role group given during shutdown could stay with the player, because it was given before it was recorded. A running group change now finishes first.
- Link and boost reward workers now get up to 2 seconds to finish before their files close.
- Stopping the server while DyDiscord was still starting logged a false startup error.
- `/server`, the status card and the channel topic showed the Paper build with the version, such as `26.4.1.build.79`. They now show `26.4.1`.
- Ticket replies for an offline player were lost when that player left again right after joining. They now wait for the next join.

## Upgrading

Stop the server, back up the JAR and the `plugins/DyDiscord` folder, then replace the JAR with **one** 1.6.0 package (`DyDiscord-1.6.0.jar` or `DyDiscord-1.6.0-standalone.jar`). New settings and messages are added; links, settings and translations are kept. The new options apply with `/dyda reload`.

Full changelog: https://dynastyplugins.com/dydiscord/versions/1.6.0
