package net.simplyrin.bungeefriends.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FriendPrefixColorTest {
	@Test
	public void colorOnlyModeUsesLastPrivateColorWithoutShowingLabel() {
		assertEquals("&a", FriendManager.colorOnlyPrefix("&7[VIP] &a"));
		assertEquals("", FriendManager.colorOnlyPrefix("[Best Friend]"));
		assertEquals("&r", FriendManager.colorOnlyPrefix("&c[Friend]&r"));
	}
}
