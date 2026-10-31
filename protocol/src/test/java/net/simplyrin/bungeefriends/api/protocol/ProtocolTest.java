package net.simplyrin.bungeefriends.api.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import org.junit.Test;

import net.simplyrin.bungeefriends.api.protocol.Protocol;
import net.simplyrin.bungeefriends.api.protocol.Protocol.Message;

public class ProtocolTest {
	@Test
	public void roundTripAndVersionBoundary() {
		UUID id = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		Message request = new Message(Protocol.REQUEST, id, actor, "areFriends", Protocol.OK,
				Collections.singletonList("Alice"));
		byte[] bytes = Protocol.encode(request);
		Message decoded = Protocol.decode(bytes);
		assertEquals(id, decoded.id);
		assertEquals(actor, decoded.actor);
		assertEquals("areFriends", decoded.operation);
		assertEquals(Collections.singletonList("Alice"), decoded.values);
		assertTrue(Protocol.isFresh(decoded, System.currentTimeMillis()));
		bytes[0] = 1;
		try { Protocol.decode(bytes); fail("Expected version rejection"); }
		catch (IllegalArgumentException expected) { }
	}

	@Test
	public void rejectsTruncationOversizeAndStaleRequests() {
		Message request = new Message(Protocol.REQUEST, UUID.randomUUID(), UUID.randomUUID(), "getOwner",
				Protocol.OK, Collections.emptyList());
		byte[] bytes = Protocol.encode(request);
		try { Protocol.decode(Arrays.copyOf(bytes, bytes.length - 1)); fail("Expected truncation rejection"); }
		catch (IllegalArgumentException expected) { }
		try { Protocol.decode(new byte[Protocol.MAX_BYTES + 1]); fail("Expected size rejection"); }
		catch (IllegalArgumentException expected) { }
		ByteBuffer.wrap(bytes).putLong(34, System.currentTimeMillis() - 31000);
		assertFalse(Protocol.isFresh(Protocol.decode(bytes), System.currentTimeMillis()));
	}

	@Test
	public void rejectsRetiredAndUnknownMessageKinds() {
		Message request = new Message(Protocol.REQUEST, UUID.randomUUID(), UUID.randomUUID(), "areFriends",
				Protocol.OK, Collections.emptyList());
		for (byte kind : new byte[] {0, 3, 5, -1}) {
			try {
				new Message(kind, request.id, request.actor, request.operation, request.status, request.values);
				fail("Expected message kind rejection: " + kind);
			} catch (IllegalArgumentException expected) { }
			byte[] bytes = Protocol.encode(request);
			bytes[1] = kind;
			try { Protocol.decode(bytes); fail("Expected wire kind rejection: " + kind); }
			catch (IllegalArgumentException expected) { }
		}
	}

	@Test
	public void remainingMessageKindsKeepTheirWireNumbersAndRoundTrip() {
		assertEquals(1, Protocol.REQUEST);
		assertEquals(2, Protocol.RESPONSE);
		assertEquals(4, Protocol.EVENT);
		for (byte kind : new byte[] {Protocol.REQUEST, Protocol.RESPONSE, Protocol.EVENT}) {
			String operation = kind == Protocol.EVENT ? "partyWarp" : "areFriends";
			Message message = new Message(kind, UUID.randomUUID(), UUID.randomUUID(), operation,
					Protocol.OK, Collections.singletonList("value"));
			byte[] bytes = Protocol.encode(message);
			assertEquals(2, bytes[0]);
			assertEquals(kind, bytes[1]);
			Message decoded = Protocol.decode(bytes);
			assertEquals(kind, decoded.kind);
			assertEquals(message.id, decoded.id);
			assertEquals(message.actor, decoded.actor);
			assertEquals(operation, decoded.operation);
			assertEquals(message.values, decoded.values);
		}
	}
}
