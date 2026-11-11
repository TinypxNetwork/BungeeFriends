package net.simplyrin.bungeefriends.api.event;

import java.util.List;
import java.util.UUID;

import net.md_5.bungee.api.plugin.Cancellable;
import net.md_5.bungee.api.plugin.Event;

/**
 * Synchronous arbitration before any default member connections are scheduled.
 * Cancelling transfers responsibility for processing and feedback to the listener;
 * it does not acknowledge successful admission. Listeners must return promptly.
 */
public final class PartyWarpRequestEvent extends Event implements Cancellable {
	private final PartyWarpEvent snapshot;
	private final UUID previousWarpId;
	private boolean cancelled;

	public PartyWarpRequestEvent(UUID warpId, UUID leaderUuid, String leaderName, String targetServer,
			PartyWarpEvent.Trigger trigger, List<UUID> memberUuids) {
		this(warpId, leaderUuid, leaderName, targetServer, trigger, memberUuids, null);
	}

	public PartyWarpRequestEvent(UUID warpId, UUID leaderUuid, String leaderName, String targetServer,
			PartyWarpEvent.Trigger trigger, List<UUID> memberUuids, UUID previousWarpId) {
		this.snapshot = new PartyWarpEvent(warpId, leaderUuid, leaderName, targetServer, trigger, memberUuids);
		this.previousWarpId = previousWarpId;
	}

	public UUID getWarpId() { return snapshot.getWarpId(); }
	public UUID getPreviousWarpId() { return previousWarpId; }
	public UUID getLeaderUuid() { return snapshot.getLeaderUuid(); }
	public String getLeaderName() { return snapshot.getLeaderName(); }
	public String getTargetServer() { return snapshot.getTargetServer(); }
	public PartyWarpEvent.Trigger getTrigger() { return snapshot.getTrigger(); }
	public List<UUID> getMemberUuids() { return snapshot.getMemberUuids(); }
	@Override public boolean isCancelled() { return cancelled; }
	@Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
}
