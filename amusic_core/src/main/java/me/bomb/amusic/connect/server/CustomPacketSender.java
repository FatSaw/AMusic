package me.bomb.amusic.connect.server;

import java.io.OutputStream;
import java.io.InputStream;

public interface CustomPacketSender<T extends Context> {
	public boolean sendPacket(OutputStream os, InputStream is, T context);
}
