package me.bomb.amusic.velocity;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.nio.file.spi.FileSystemProvider;
import java.util.EnumSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.EventManager;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.player.PlayerResourcePackStatusEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;

import me.bomb.amusic.LocalAMusic;
import me.bomb.amusic.ServerAMusic;
import me.bomb.amusic.api.PackSender;
import me.bomb.amusic.config.Configuration;
import me.bomb.amusic.hook.GeyserHook;
import me.bomb.amusic.lang.LangLoader;
import me.bomb.amusic.permission.AMusicPermission;
import me.bomb.amusic.resourcepack.packer.PackMergeEntryFile;
import me.bomb.amusic.resourcepack.packer.PackMergeSourceLocal;
import me.bomb.amusic.resourcepack.packer.ResourcepackCreator;
import me.bomb.amusic.resourcepack.server.ResourceManager;
import me.bomb.amusic.resourcepack.storage.Data;
import me.bomb.amusic.tracker.PositionTracker;
import me.bomb.amusic.util.AMusicLogger;
import me.bomb.amusic.velocity.command.LoadmusicCommand;
import me.bomb.amusic.velocity.command.PlaymusicCommand;
import me.bomb.amusic.velocity.command.RepeatCommand;
import me.bomb.amusic.velocity.event.DisconnectHandler;
import me.bomb.amusic.velocity.event.LoginHandler;
import me.bomb.amusic.velocity.event.PlayerResourcePackStatusHandler;
import me.bomb.amusic.velocity.event.ProxyShutdownHandler;

public final class AMusicVelocity {
	
	private final ProxyServer server;
	
	private final AMusicLogger logger;
	private final LocalAMusic amusic;
	private final boolean usecmd;
	
	private final LoadmusicCommand loadmusic;
	private final PlaymusicCommand playmusic;
	private final RepeatCommand repeat;
	
	private final LoginHandler login;
	private final DisconnectHandler disconnect;
	private final PlayerResourcePackStatusHandler resourcepackstatus;
	
	@Inject
	public AMusicVelocity(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
		this.logger = new AMusicLogger();
		Path plugindir = dataDirectory, mergezip = plugindir.resolve("resourcepack.zip"), configfile = plugindir.resolve("config.yml"), langfile = plugindir.resolve("lang.yml"), musicdir = plugindir.resolve("Music"), packeddir = plugindir.resolve("Packed");
		FileSystem fs = plugindir.getFileSystem();
		FileSystemProvider fsp = fs.provider();
		try {
			fsp.createDirectory(plugindir);
		} catch (IOException e) {
		}
		Configuration config = new Configuration(fs, configfile, "config.yml", false);
		String configerrors = config.errors;
		if(!configerrors.isEmpty()) {
			throw new IllegalStateException("AMusic config initialization errors: \n".concat(configerrors));
		}
		if(!config.use) {
			this.server = null;
			this.amusic = null;
			this.usecmd = false;
			this.loadmusic = null;
			this.playmusic = null;
			this.repeat = null;
			this.login = null;
			this.disconnect = null;
			this.resourcepackstatus = null;
			return;
		}
		this.server = server;
		this.usecmd = config.usecmd;
		try {
			fsp.createDirectory(musicdir);
		} catch (IOException e) {
		}
		try {
			fsp.createDirectory(packeddir);
		} catch (IOException e) {
		}
		ConcurrentHashMap<Object,InetAddress> playerips = config.sendpackstrictaccess ? new ConcurrentHashMap<Object,InetAddress>(16,0.75f,1) : null;
		boolean rgb = false;
		
		PackSender packsender = new VelocityPackSender(server);
		ResourcepackCreator lczs = new ResourcepackCreator(musicdir, config.packsizelimit, config.packsizelimit, config.packthreadcoefficient, config.packthreadlimitcount);
		PositionTracker positiontracker = new PositionTracker(new VelocitySoundStarter(server), new VelocitySoundStopper(server));
		ResourceManager resourcemanager = new ResourceManager(packsender, positiontracker, config.sendpackhost, config.packsizelimit, config.tokensalt, config.sendpackstrictaccess ? playerips.values() : null, config.sendpackifip, config.sendpackport, config.sendpackbacklog, config.sendpacktimeout, config.sendpackacceptthreads, config.sendpackexecutorsender, config.waitacceptioncount, config.waitacceptionwait, config.waitacceptionschedulerthreads);
		PackMergeSourceLocal packmergesource = new PackMergeSourceLocal(fsp.exists(mergezip) ? new PackMergeEntryFile(mergezip, config.packsizelimit) : null, musicdir, config.packsizelimit);
		Data datamanager = config.ramcache ? config.diskstore ? Data.getLocalCachedStorage(this.logger, !config.processpack, lczs, packmergesource, packeddir) : Data.getRamStorage(this.logger, !config.processpack, lczs, packmergesource) : config.diskstore ? Data.getLocalStorage(this.logger, !config.processpack, lczs, packmergesource, packeddir) : Data.getNoStorage(this.logger, !config.processpack, lczs, packmergesource);
		this.amusic = config.connectuse ? new ServerAMusic(this.logger, config.executor, lczs, positiontracker, resourcemanager, datamanager, config.connectifip, config.connectremoteip, config.connectport, config.connecttimeout, config.connectbacklog, config.connectserverfactory, config.serverexecutor, null) : new LocalAMusic(this.logger, config.executor, lczs, positiontracker, resourcemanager, datamanager);
		final ConcurrentHashMap<UUID, EnumSet<AMusicPermission>> playerspermission = new ConcurrentHashMap<UUID, EnumSet<AMusicPermission>>();
		LoadmusicCommand loadmusic = null;
		PlaymusicCommand playmusic = null;
		RepeatCommand repeat = null;
		if(this.usecmd) {
			LangLoader lang = new LangLoader(langfile, rgb ? "lang_rgb.yml" : "lang_old.yml", new VelocityMessageSender());
			loadmusic = new LoadmusicCommand(server, this.amusic, lang, playerspermission);
			playmusic = new PlaymusicCommand(server, this.amusic, lang, playerspermission);
			repeat = new RepeatCommand(server, this.amusic, lang, playerspermission);
		}
		LoginHandler login = null;
		DisconnectHandler disconnect = null;
		PlayerResourcePackStatusHandler resourcepackstatus;
		
		login = new LoginHandler(this.amusic, playerspermission, playerips, config.joinplaylist);
		disconnect = new DisconnectHandler(this.amusic, playerspermission, playerips);
		resourcepackstatus = new PlayerResourcePackStatusHandler(this.amusic.resourcemanager);
		
		this.loadmusic = loadmusic;
		this.playmusic = playmusic;
		this.repeat = repeat;
		
		this.login = login;
		this.disconnect = disconnect;
		this.resourcepackstatus = resourcepackstatus;
		
		this.logger.setLogger(new me.bomb.amusic.util.Logger() {
			@Override
			public void warn(String msg) {
				logger.warn(msg);
			}
			
			@Override
			public void info(String msg) {
				logger.info(msg);
			}
			
			@Override
			public void error(String msg) {
				logger.error(msg);
			}
		});
    }


	@Subscribe
	public void onProxyInitialize(ProxyInitializeEvent event) {
		if(this.amusic == null) {
			return;
		}
		
		CommandManager cmdmanager = null;
		CommandMeta loadmusicmeta = null, playmusicmeta = null, repeatmeta = null;
		
		if(this.usecmd) {
			cmdmanager = this.server.getCommandManager();
			if(this.loadmusic != null) {
				loadmusicmeta = cmdmanager.metaBuilder("loadmusic").plugin(this).build();
				cmdmanager.register(loadmusicmeta, this.loadmusic);
			}
			if(this.playmusic != null) {
				playmusicmeta = cmdmanager.metaBuilder("playmusic").plugin(this).build();
				cmdmanager.register(playmusicmeta, this.playmusic);
			}
			if(this.repeat != null) {
				repeatmeta = cmdmanager.metaBuilder("repeat").plugin(this).build();
				cmdmanager.register(repeatmeta, this.repeat);
			}
		}
		EventManager eventmanager = this.server.getEventManager();
		
		
		if(this.login != null) eventmanager.register(this, LoginEvent.class, this.login);
		if(this.disconnect != null) eventmanager.register(this, DisconnectEvent.class, this.disconnect);
		if(this.resourcepackstatus != null) eventmanager.register(this, PlayerResourcePackStatusEvent.class, this.resourcepackstatus);
		
		this.amusic.enable();
		GeyserHook geyser = null;
		try {
			geyser = new GeyserHook(this, amusic.datamanager);
			this.logger.info("Geyser hook loaded");
		} catch (NoClassDefFoundError e) {
		}
		ProxyShutdownHandler proxyshutdown = new ProxyShutdownHandler(this.logger, this.amusic, geyser, cmdmanager, loadmusicmeta, playmusicmeta, repeatmeta, eventmanager, this, this.login, this.disconnect, this.resourcepackstatus);
		eventmanager.register(this, ProxyShutdownEvent.class, proxyshutdown);
	}
	
}
