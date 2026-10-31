# API and Protocol 3

The 3.0.0 API is a breaking release. The shared contract is in `api-contract`; it is shaded into both endpoint JARs. The Bungee API exposes `BungeeFriendsAPI.getInstance()` and the same query/action interfaces. The Spigot API exposes `SpigotFriendsAPI.getInstance()` and methods returning `CompletableFuture`.

Read operations use typed immutable `Friend`, `PartyMember`, `PlayerStatus`, and `Page<T>` values. Page sizes are limited to 100. Actions are explicit player operations. Party membership can only be changed through invite/accept, leave, kick, leadership transfer, and disband operations. `addToParty` and public mutable `FriendUtils`/`PartyUtils` access have been removed. Status, friend-request and party-invite toggles are explicit actions.

## Wire protocol v2

The `bungeefriends:api` channel carries queries and player actions. `bungeefriends:warp` carries the scheduled-warp event. The packet includes a version byte, kind, request UUID, actor UUID, timestamp, operation, status, and bounded string values. Version 1 packets are rejected. Only request/response/event kinds 1/2/4 are accepted; wire kind 3 is retired and must not be reused. Requests are authenticated against the carrier player and their current server. Request IDs use a bounded replay cache; duplicate IDs with different payloads are rejected.

Page responses encode offset, limit, total count, then typed tuple values. The request page argument is `offset,limit`; valid limits are 1 through 100. The protocol retains a 30,000-byte packet ceiling and allows up to 512 values. The Spigot client validates response shape before completing the future.

Friend display names in the `friends` tuple are resolved for the requesting viewer, so a private nickname is returned in the existing five-field tuple without changing its shape. The additional operations are `friendNickname(target)`, `isBestFriend(target)`, and `areFriendNotificationsEnabled()`, plus the actions `setFriendNickname(target, nickname)`, `setBestFriend(target, best)`, and `setFriendNotificationsEnabled(enabled)`.

Cross-server player actions are authenticated by the network carrier UUID; callers cannot specify a different actor. Party state transitions use the existing manager methods and enforce leader/member rules and invitation expiry. Administrative force actions are not exposed. The proxy-side Java API is a trusted in-process plugin interface, so installed proxy plugins must only pass UUIDs for players on whose behalf they are authorized to act.

Warp events continue to mean scheduled delivery rather than completed teleportation.

Spigot retries requests at most three times and fails outstanding calls on player disconnect, timeout, or plugin shutdown. Futures are completed on the response-processing thread, which is normally Bukkit's primary thread; callbacks that access Bukkit state must respect that thread requirement. Do not block the primary thread with `Future.get()` or `join()`.

## Validation status

The API contract and protocol tests cover immutable paging values, protocol-version rejection, retired/unknown message-kind rejection, stable remaining wire kinds, typed page response shape, and malformed values.

2026-10-31: the full reactor completed `clean test package` with JDK 8 and the existing user Maven cache (88 tests, no failures, errors, or skips). The default sandbox cache still lacks required Maven plugins. The working command was:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk1.8.0_202'
mvn -o '-Dmaven.repo.local=C:\Users\5H11P\.m2\repository' clean test package
```

The five main 3.0.0 JARs passed checks for plugin entries, license resources, Java 8 bytecode, shared protocol packaging, and absence of retired classes, configuration resources, and command-operation bytecode. Remaining protocol classes in both endpoint JARs match the shared protocol JAR.

Live Bungee/Spigot/MySQL integration remains required before release. In particular, request rejection and unchanged old files during startup/reload require the scenarios in [the manual checklist](FUNCTION_AUDIT_MANUAL_VERIFICATION.md#移除后的升级回归); unit tests and archive inspection do not establish those live results.
