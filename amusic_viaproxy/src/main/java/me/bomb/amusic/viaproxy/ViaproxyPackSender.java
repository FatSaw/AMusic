package me.bomb.amusic.viaproxy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.viaversion.viaversion.api.connection.UserConnection;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.Channel;
import me.bomb.amusic.api.PackSender;
import me.bomb.amusic.util.HexUtils;
import net.raphimc.viaproxy.proxy.session.ProxyConnection;

public final class ViaproxyPackSender implements PackSender {

	final static byte[] packetid;
	private final static byte[] rpack;
	
	static {
		int i = 779;
		packetid = new byte[i];
		byte id;
		while(--i > -1) {
			id = -1;
			if(i > 0x03 && i < 0x06) id = 0x3F;
			if(i > 0x2e && i < 0x30) id = 0x48;
			if(i > 0x6a && i < 0x13d) id = 0x32;
			if(i > 0x14e && i < 0x150) id = 0x33;
			if(i > 0x14f && i < 0x155) id = 0x34;
			if(i > 0x188 && i < 0x195) id = 0x37;
			if(i > 0x1dc && i < 0x1f3) id = 0x39;
			if(i > 0x23c && i < 0x243) id = 0x3A;
			if(i > 0x2de && i < 0x2e2) id = 0x39;
			if(i > 0x2ee && i < 0x2f3) id = 0x38;
			if(i > 0x2f2 && i < 0x2f7) id = 0x3C;
			if(i == 0x2f7) id = 0x3A;
			if(i == 0x2f8) id = 0x3D;
			if(i == 0x2f9) id = 0x3C;
			if(i > 0x2f9 && i < 0x2fc) id = 0x40;
			if(i == 0x2fc) id = 0x42;
			if(i == 0x2fd) id = 0x44;
			if(i > 0x2fd && i < 0x301) id = 0x46;
			if(i == 0x301) id = 0x4B;
			if(i > 0x301 && i < 0x305) id = 0x4A;
			if(i > 0x304 && i < 0x307) id = 0x4F;
			if(i > 0x306 && i < 0x309) id = 0x51;
			if(i == 0x309) id = 0x52;
			if(i == 0x30a) id = 0x53;
			packetid[i] = id;
		}
		rpack = new byte[] {0x08, 0x4D, 0x43, 0x7C, 0x52, 0x50, 0x61, 0x63, 0x6B};
	}
	
	private final ConcurrentHashMap<UUID,ProxyConnection> players;
	private final int hostoff;
	private final byte[] host;
	
	public ViaproxyPackSender(ConcurrentHashMap<UUID,ProxyConnection> players, String host) {
		this.players = players;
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
		ProxyConnection player;
		if(uuid == null || resourcepackid == null || sha1 == null || sha1.length != 20 || (player = players.get(uuid)) == null) {
			return;
		}
		byte[] host = new byte[this.host.length];
		System.arraycopy(this.host, 0, host, 0, this.host.length);
		System.arraycopy(resourcepackid.toString().getBytes(StandardCharsets.US_ASCII), 0, host, this.hostoff, 36);
		String url = new String(host, 0, host.length, StandardCharsets.UTF_8);
		
		final int version = player.getClientVersion().getVersion();
		int pid;
		if(version < 0 || version >= packetid.length || (pid = packetid[version]) == -1) {
			throw new IllegalStateException("Can not encode protocol ".concat(Integer.toString(version)));
		}
		final Channel channel = player.getC2P();
		final UserConnection connection = player.getUserConnection();
		final ByteBufAllocator allocator = channel.alloc();
		byte[] urlb = url.getBytes(StandardCharsets.UTF_8);
		int packetsize = urlb.length;
		if(version < 6) {
			packetsize += 12;
			ByteBuf buf = allocator.directBuffer(packetsize, packetsize);
			buf.writeByte(pid);
			buf.writeBytes(rpack);
			short ulength = (short) urlb.length;
			buf.writeByte(ulength >>> 8);
			buf.writeByte(ulength);
			buf.writeBytes(urlb);
			connection.sendRawPacket(buf);
			return;
		}
		sha1 = HexUtils.fromBytesToHexBytes(sha1);
		packetsize+=43;
		int i = urlb.length;
		boolean shortlength = (i & -128) != 0, hasmessageforced = version > 0x2f2;
		if(shortlength) {
			++packetsize;
		}
		if(hasmessageforced) {
			packetsize+=2;
		}
		if(version > 764) {
			packetsize+=16;
		}
		ByteBuf buf = allocator.directBuffer(packetsize, packetsize);
		buf.writeByte(pid);
		if(version > 764) {
			buf.writeLong(resourcepackid.getMostSignificantBits());
			buf.writeLong(resourcepackid.getLeastSignificantBits());
		}
		if(shortlength) {
			buf.writeByte(i & 127 | 128);
			i >>>= 7;
		}
		buf.writeByte(i);
		buf.writeBytes(urlb);
		buf.writeByte(40);
		buf.writeBytes(sha1);
		if(hasmessageforced) {
			buf.writeByte(0x00);
			buf.writeByte(0x00);
		}
		connection.sendRawPacket(buf);
	}
}
