package me.bomb.amusic.velocity;

import static me.bomb.amusic.util.HexUtils.fromBytesToHex;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.proxy.connection.client.ConnectedPlayer;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.Channel;
import me.bomb.amusic.api.PackSender;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;

public final class VelocityPackSender implements PackSender {
	
	private final static byte[] rpack;
	
	static {
		rpack = new byte[] {0x08, 0x4D, 0x43, 0x7C, 0x52, 0x50, 0x61, 0x63, 0x6B};
	}

	private final ProxyServer server;
	private final int hostoff;
	private final byte[] host;
	
	public VelocityPackSender(ProxyServer server, String host) {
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
		Optional<Player> oplayer;
		if(uuid == null || resourcepackid == null || sha1 == null || sha1.length != 20 || (oplayer = server.getPlayer(uuid)).isEmpty()) {
			return;
		}
		byte[] host = new byte[this.host.length];
		System.arraycopy(this.host, 0, host, 0, this.host.length);
		System.arraycopy(resourcepackid.toString().getBytes(StandardCharsets.US_ASCII), 0, host, this.hostoff, 36);
		String url = new String(host, 0, host.length, StandardCharsets.UTF_8);
		
		Player player = oplayer.get();
		if (player.getProtocolVersion().getProtocol() < 6) {
			final Channel channel = ((ConnectedPlayer) player).getConnection().getChannel();
			final ByteBufAllocator allocator = channel.alloc();
			byte[] urlb = url.getBytes(StandardCharsets.UTF_8);
			int packetsize = urlb.length;
			packetsize += 12;
			ByteBuf buf = allocator.directBuffer(packetsize, packetsize);
			buf.writeByte(0x3F);
			buf.writeBytes(rpack);
			short ulength = (short) urlb.length;
			buf.writeByte(ulength >>> 8);
			buf.writeByte(ulength);
			buf.writeBytes(urlb);
			if (channel.isActive()) {
				channel.writeAndFlush(buf);
			} else {
				buf.release();
			}
			return;
		}
		ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(resourcepackid, URI.create(url), fromBytesToHex(sha1));
		ResourcePackRequest request = ResourcePackRequest.resourcePackRequest().packs(info).build();
		try {
			player.sendResourcePacks(request);
		} catch (IllegalStateException e) {
		}
	}

}
