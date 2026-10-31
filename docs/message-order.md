# Message order in messages.yml

This guide is copied to `Message-Order-Guide.md` in the plugin folder at startup.
That generated copy is replaced on each start.

Edit `plugins/BungeeFriends/messages.yml` and run `/friend reload all`
(or `/friendconsole reload all` in the console) to apply changes.
`reload config` does not reload messages. Old `Language/` files are ignored;
copy any custom strings and orders into `messages.yml` manually.

Composite outputs use the `Message-Order` section of `messages.yml`. Each
item is a full message key. Move items to reorder lines, remove an item to hide
it, or add a new message key elsewhere in the same file and reference it here.
Repeated keys print repeatedly. An empty list suppresses the whole output,
including its hyphen border.

Use `@blank` to insert an empty chat line without the plugin prefix. Add it
more than once for multiple blank lines. For example:

```yaml
Message-Order:
  Friend-List:
    - '@pagination'
    - '@blank'
    - '@entries'
```

```yaml
Message-Order:
  Party-Help:
    - Help-Party.Command
    - Help-Party.Invite
    - Custom.Party-Tip
    - Help-Party.List
Custom:
  Party-Tip: "&7Use /p invite <player> to invite someone."
```

The available order names are `Friend-Help`, `Party-Help`,
`Party-Setting-Help`, `Console-Help`, `Block-Help`, `Friend-List`,
`Friend-Legacy-List`, `Party-List`, `Block-List`, `Ignore-List`,
`Friend-Requests`, `Reply-Usage`,
`Block-Unknown`, `Friend-Request-Received`, and `Party-Invite-Received`.

`@blank` inserts one blank line in any output, including console output. Other
items starting with `@` are generated blocks. They are moved as one unit; their
text comes from these existing message keys:

| Block | Output | Edit these keys |
| --- | --- | --- |
| `@pagination` | `/friend list`, `/friend legacy-list` | `List.Page` for the page title; `Pagination.Previous`, `Pagination.Next`, `Pagination.Previous-Hover`, `Pagination.Next-Hover` for clickable buttons |
| `@pagination` | `/block list` | `Block.List-Page` for the page title; the same four `Pagination.*` button keys |
| `@entries` | Friend lists | `List.Online`, `List.Offline`, `List.Status.*` for row text; `List.Hover-Online`, `List.Hover-Offline` and their `-With-Note` variants for hover text |
| `@entries` | `/block list` | `Block.List-Format` |
| `@entries` | `/friend ignore list` | `Ignore.List-Entry` |
| `@entries` | `/friend requests` | `Requests.Entry`; `Requests.Empty` is a separate order item shown only when the list is empty |
| `@blockHelp` | Unknown `/block` argument | Keys listed under `Message-Order.Block-Help`, in that order |
| `@actions` | Friend request notice | `Add.Accept.Prefix`, `Add.Deny.Prefix`, `Add.Ignore.Prefix` for button labels; their `.Message` keys for hover text |
| `@actions` | Party invite notice | `Invite.Request.Click-here.Here` and `Invite.Request.Click-here.Accept` for button text; `Invite.Request.Click-here.Command` for hover text |

For example, to change the friend list's page title, edit `List.Page`:

```yaml
List:
  Page: "%previousPage% &6Friends %currentPage%/%maxPage% %nextPage%"
```

The plugin supplies page numbers and clickable commands. Buttons at page
boundaries are omitted automatically. Friend names, status, notes and row count
come from live data; `@entries` does not contain a literal list of players.

The order does not change existing permission checks. For example,
`Help-Party.Hijack` remains visible only to authorized players, wherever it is
placed. Party list keys and custom keys can use `%size%`, `%leader%`,
`%moderators%`, and `%members%`. Paginated list keys can use `%size%`,
`%currentPage%`, and `%maxPage%`; request and ignore lists provide `%size%`.

Message files without `Message-Order` use the bundled order while
keeping their custom message strings. Invalid keys or block names log a
warning and use the bundled order. `hyphen.yml` still controls the single pair
of separators around each output. Existing per-line prefix behavior is kept.
