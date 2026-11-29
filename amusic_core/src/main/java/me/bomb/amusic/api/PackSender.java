package me.bomb.amusic.api;

import java.util.UUID;

public interface PackSender {
	
	/**
	 * Sends resourcepack to player.
	 */
	public void send(UUID uuid, UUID resourcepackid, byte[] sha1);
	
}
