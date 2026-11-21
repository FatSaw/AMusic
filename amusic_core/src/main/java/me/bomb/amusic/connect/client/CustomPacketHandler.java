package me.bomb.amusic.connect.client;

import java.io.InputStream;
import java.io.OutputStream;

public interface CustomPacketHandler {
	public boolean handlePacket(InputStream is, OutputStream os);
}
