package me.bomb.amusic.bukkit.legacy;

import static me.bomb.amusic.util.HexUtils.fromBytesToHex;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.bukkit.Server;
import org.bukkit.craftbukkit.v1_10_R1.entity.CraftPlayer;
import org.bukkit.entity.Player;

import me.bomb.amusic.api.PackSender;
import net.minecraft.server.v1_10_R1.PacketPlayOutResourcePackSend;

public final class LegacyPackSender_1_10_R1 implements PackSender {
	
	private final Server server;
	private final int hostoff;
	private final byte[] host;
	
	public LegacyPackSender_1_10_R1(Server server, String host) {
		this.server = server;
		byte[] hostr, hostb = host.getBytes(StandardCharsets.UTF_8);
		this.hostoff = hostb.length;
		int i = this.hostoff + 40;
		hostr = new byte[i];
		hostr[--i] = 'p';
		hostr[--i] = 'i';
		hostr[--i] = 'z';
		hostr[--i] = '.';
		i-=36;
		System.arraycopy(hostb, 0, hostr, 0, i);
		this.host = hostr;
	}
	
	@Override
	public void send(UUID uuid, UUID resourcepackid, byte[] sha1) {
		Player player;
		if(uuid == null || resourcepackid == null|| sha1 == null || sha1.length != 20 || (player = server.getPlayer(uuid)) == null) {
			return;
		}
		byte[] host = new byte[this.host.length];
		System.arraycopy(this.host, 0, host, 0, this.host.length);
		System.arraycopy(resourcepackid.toString().getBytes(StandardCharsets.US_ASCII), 0, host, this.hostoff, 36);
		((CraftPlayer)player).getHandle().playerConnection.sendPacket(new PacketPlayOutResourcePackSend(new String(host, 0, host.length, StandardCharsets.UTF_8), fromBytesToHex(sha1)));
	}

}
