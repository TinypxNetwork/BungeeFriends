# Hyphen coverage audit

`hyphen.yml` is evaluated as `Enable` → `Messages.<ID>` → `Categories.Enable-<Category>`.
For migrated outputs, an explicit new ID takes priority over an explicit legacy ID.
All four categories default to `true`. The 14 existing explicit `false` values in the bundled
`hyphen.yml` remain unchanged. The new `IGNORE_REMOVED` ID also defaults to `false`;
older configurations inherit an explicit `IGNORE_NOT_ADDED` override. Party outputs migrated
from `PARTY_BROADCAST` likewise keep an explicit legacy override.

Message reload results use `FRIEND_RELOAD_MESSAGES` and `CONSOLE_RELOAD_MESSAGES`;
removed language-selection IDs no longer participate in framing.

The tables name the message key or key family, the sending path and the message
ID. `C`, `L`, `P`, and `W` mean command results, lists, party notifications, and
warp notifications. A row with several keys represents one group with exactly
one opening and one closing separator. All IDs follow their category by default,
subject to the explicit bundled values listed above.

| Message key or family | Sending path | ID / category |
| --- | --- | --- |
| `Help.*` | `/friend help` | `FRIEND_HELP` / C |
| `List.Empty`, `List.Page`, list entries | `/friend list`, `/friend legacy-list` | `FRIEND_LIST_EMPTY`, `FRIEND_LIST_PAGE` / L |
| `Requests.Empty`, `Requests.Entry` | `/friend requests` | `FRIEND_REQUESTS_LIST` / L |
| `Add.Usage`, `Add.Sent`, `Add.Expired.*`, request received | `/friend add` | `FRIEND_ADD_USAGE`, `FRIEND_REQUEST_SENT`, `FRIEND_REQUEST_EXPIRED_SELF`, `FRIEND_REQUEST_EXPIRED_TARGET`, `FRIEND_REQUEST_RECEIVED` / C |
| `Remove.Usage`, `Remove.YourSelf`, `Remove.Target`, `Remove.All.*` | `/friend remove`, `/friend removeall` | `FRIEND_REMOVE_USAGE`, `FRIEND_REMOVE_DONE`, `FRIEND_REMOVE_TARGET`, `FRIEND_REMOVE_ALL_FAILED`, `FRIEND_REMOVE_ALL_CONFIRM`, `FRIEND_REMOVE_ALL_DONE` / C |
| `Accept.*`, `Deny.*` | `/friend accept`, `/friend deny` | `FRIEND_ACCEPT_USAGE`, `FRIEND_ACCEPTED`, `FRIEND_ACCEPT_NOTICE`, `FRIEND_DENY_USAGE`, `FRIEND_DENIED` / C |
| `Note.Description.*` | `/friend note` | matching `FRIEND_NOTE_*` / C |
| `Nickname.*`, `Best.*`, `Notifications.*` | `/friend nickname`, `/friend best`, `/friend notifications` | matching `FRIEND_NICKNAME_*`, `FRIEND_BEST_*`, `FRIEND_NOTIFICATIONS_*` / C |
| `Ignore.*` | `/friend ignore`, `/block` | `IGNORE_*`, `FRIEND_IGNORE_USAGE_*`, `BLOCK_*` / C or L |
| `Force-Add.*`, `Prefix.*`, `Reload.*`, `Toggle.*` | `/friend` admin and preference commands | matching `FRIEND_FORCE_ADD_*`, `FRIEND_PREFIX_*`, `FRIEND_RELOAD_*`, `FRIEND_TOGGLE_*` / C |
| `Cant-Find`, `Exceptions.*`, `No-Permission` | friend command errors | `PLAYER_NOT_FOUND`, applicable `FRIEND_*` error ID, `NO_PERMISSION` / C |
| `Help.*`, `Prefix.*`, `Reload.*` | `/friendconsole` | `CONSOLE_HELP`, `CONSOLE_PREFIX*`, `CONSOLE_RELOAD_*` / C |
| `Block.*`, `Ignore.*` | `/block` | `BLOCK_*`, `IGNORE_*` / C or L; bundled false except `PLAYER_NOT_FOUND` |

| Message key or family | Sending path | ID / category |
| --- | --- | --- |
| `Help-Party.*`, `List.*` | `/p help`, `/p list` | `PARTY_HELP` / C, `PARTY_LIST` / L |
| `Invite.*` | `/p invite`, invitation expiry | `PARTY_INVITE_*`, `PARTY_ALL_LEFT` / P or C |
| `Leave.*`, `Remove-Party.*` | `/p leave`, `/p remove`, `/p kickoffline` | `PARTY_LEFT`, `PARTY_PLAYER_LEFT`, `PARTY_MEMBER_REMOVED`, `PARTY_REMOVE_ME`, `PARTY_REMOVE_USAGE`, `PARTY_KICKOFFLINE_ALL_ONLINE` / P or C |
| `Promote.*`, `Demote.*`, `Transfer.*` | `/p promote`, `/p demote`, `/p transfer` | `PARTY_PROMOTED`, `PARTY_PROMOTE_USAGE`, `PARTY_DEMOTED`, `PARTY_DEMOTE_USAGE`, `PARTY_TRANSFERRED`, `PARTY_TRANSFER_USAGE` / P or C |
| `Hijack.*` | `/p hijack` | matching `PARTY_HIJACK_*` / P or C |
| `Warp.*` | `/p warp`, warp manager | `PARTY_WARP_*` / C and `WARP_*` / W |
| `Warp.External-Unavailable` | unclaimed managed target, warp manager | `PARTY_WARP_EXTERNAL_UNAVAILABLE` / C |
| `Accept-Party.*` | `/p accept` | `PARTY_ACCEPTED`, `PARTY_JOINED`, `PARTY_ACCEPT_USAGE` / P or C |
| `Help-Party-Setting.*`, `Party-Setting.Usage`, `Party-AllInvite.*`, `Party-Mute.*`, `Party-Private.*` | `/p setting`, `/p invite` | `PARTY_SETTING_HELP`, `PARTY_SETTING_USAGE`, `PARTY_SETTING_*`, `PARTY_ALL_INVITE_NO_PERMISSION`, `PARTY_PRIVATE_NO_PERMISSION` / C or P |
| `Toggle-Party.*`, `Disband.*`, `KickOffline.*`, `Chat.*` errors | remaining `/p` results | `PARTY_TOGGLE_*`, `PARTY_DISBANDED`, `PARTY_KICKOFFLINE_ALL_ONLINE`, `CHAT_NEED_PARTY`, `PARTY_CHAT_USAGE` / C or P |
| `Cant-Find`, `Exceptions.*`, `No-Joined-The-Party`, `Disband.Must-Leader` | party command errors | `PLAYER_NOT_FOUND`, `PARTY_MEMBER_NOT_FOUND`, `NO_JOINED_PARTY`, `PARTY_MUST_LEADER` / C |
| `Logout.*`, `Remove-Party.*`, connection messages | party event listener | `PARTY_LOGOUT_LEADER_DISCONNECTED`, `PARTY_LEADER_CHANGED`, `PARTY_DISBANDED`, `PARTY_CONNECTION_*`, `PARTY_MEMBER_REMOVED` / P |

| Message key or family | Sending path | ID / category |
| --- | --- | --- |
| `Tell-Command.*` errors and usage | `/tell`, `/reply` | `TELL_*` / C |
| `Reply-Command.Usage`, `Reply-Command.Target` | `/reply` | `REPLY_USAGE` / C; no stored target uses `REPLY_TARGET_NONE` / C |
| `Status-Command.*`, `Status.ChatBar.*` | `/status` | `STATUS_*` / C |
| `Chat.Update`, `Chat.Usage`, `Chat.No-Permission` | `/chat`, `/ac`, chat listener | `CHAT_UPDATED`, `CHAT_USAGE`, `CHAT_NO_PERMISSION` / C |
| `Friends.Join`, `Friends.Quit`, `Friends.Server-Move`, `Requests.Entry` | friend event listener | `FRIEND_JOINED`, `FRIEND_QUIT`, `FRIEND_SERVER_MOVE`, `FRIEND_REQUEST_REMINDER` / P |

Chat bodies (`Tell-Command.YourSelf` and `Target`, party, staff and admin chat),
`Status.ActionBar.*`, hover text, and individual list or help rows intentionally have
no separate separator. The list or help command frames the whole output once.
