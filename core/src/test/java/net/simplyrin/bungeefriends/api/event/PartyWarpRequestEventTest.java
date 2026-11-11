package net.simplyrin.bungeefriends.api.event;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.Test;

public class PartyWarpRequestEventTest {
	@Test
	public void requestKeepsImmutableSnapshotAndPreviousIdentity() {
		UUID warp = UUID.randomUUID();
		UUID previous = UUID.randomUUID();
		UUID leader = UUID.randomUUID();
		UUID member = UUID.randomUUID();
		List<UUID> members = new ArrayList<>(Arrays.asList(member));
		PartyWarpRequestEvent event = new PartyWarpRequestEvent(warp, leader, null, "game-1",
				PartyWarpEvent.Trigger.PARTY_COMMAND, members, previous);
		members.clear();
		assertEquals(warp, event.getWarpId());
		assertEquals(previous, event.getPreviousWarpId());
		assertEquals(leader, event.getLeaderUuid());
		assertEquals("", event.getLeaderName());
		assertEquals("game-1", event.getTargetServer());
		assertEquals(PartyWarpEvent.Trigger.PARTY_COMMAND, event.getTrigger());
		assertEquals(Collections.singletonList(member), event.getMemberUuids());
		assertThrows(UnsupportedOperationException.class, () -> event.getMemberUuids().clear());
	}

	@Test
	public void requestStartsUncancelledWithoutPredecessorAndCanBeCancelled() {
		PartyWarpRequestEvent event = new PartyWarpRequestEvent(UUID.randomUUID(), UUID.randomUUID(), "Leader",
				"game-1", PartyWarpEvent.Trigger.LEADER_SERVER_SWITCH, Collections.emptyList());
		assertNull(event.getPreviousWarpId());
		assertFalse(event.isCancelled());
		event.setCancelled(true);
		assertTrue(event.isCancelled());
		event.setCancelled(false);
		assertFalse(event.isCancelled());
	}

	@Test
	public void requiredFieldsAreValidated() {
		UUID id = UUID.randomUUID();
		assertThrows(IllegalArgumentException.class, () -> new PartyWarpRequestEvent(null, id, "Leader",
				"game-1", PartyWarpEvent.Trigger.PARTY_COMMAND, Collections.emptyList()));
		assertThrows(IllegalArgumentException.class, () -> new PartyWarpRequestEvent(id, null, "Leader",
				"game-1", PartyWarpEvent.Trigger.PARTY_COMMAND, Collections.emptyList()));
		assertThrows(IllegalArgumentException.class, () -> new PartyWarpRequestEvent(id, id, "Leader",
				"game-1", null, Collections.emptyList()));
		for (String target : Arrays.asList(null, "", "  ")) {
			assertThrows(IllegalArgumentException.class, () -> new PartyWarpRequestEvent(id, id, "Leader",
					target, PartyWarpEvent.Trigger.PARTY_COMMAND, Collections.emptyList()));
		}
		assertThrows(IllegalArgumentException.class, () -> new PartyWarpRequestEvent(id, id, "Leader",
				"game-1", PartyWarpEvent.Trigger.PARTY_COMMAND, null));
	}
}
