package org.aternos.idletimeout;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;

import javax.annotation.Nonnull;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class IdleTimeoutPlugin extends JavaPlugin {

    public static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private final Map<UUID, PlayerInfo> playerInfoMap = new HashMap<>();
    // Own executor: the server's shared scheduler changed its API between server versions
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "IdleTimeout");
        thread.setDaemon(true);
        return thread;
    });
    private IdleTimeoutConfig config;
    private boolean loaded = false;

    public IdleTimeoutPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        // Prevent registering executor and event listeners multiple times on reload
        if (loaded) return;
        loaded = true;

        LOGGER.atInfo().log("Setting up plugin " + this.getName());
        config = IdleTimeoutConfig.load();
        executor.scheduleAtFixedRate(this::updatePlayers, 1000, 1000, TimeUnit.MILLISECONDS);
        this.getEventRegistry().register(PlayerDisconnectEvent.class, event -> playerInfoMap.remove(event.getPlayerRef().getUuid()));
    }

    protected PlayerInfo getPlayerInfo(PlayerRef playerRef) {
        return playerInfoMap.computeIfAbsent(playerRef.getUuid(), _ -> new PlayerInfo(playerRef));
    }

    protected void updatePlayers() {
        var timeout = config.getTimeoutMinutes();
        if (timeout == null) return;

        Universe universe = Universe.get();
        for (var player : universe.getPlayers()) {
            PlayerInfo info = getPlayerInfo(player);
            info.update(player);

            var kickAfter = info.getLastActiveTime().plus(timeout, ChronoUnit.MINUTES);
            if (Instant.now().isAfter(kickAfter)) {
                LOGGER.atInfo().log("Kicking idle player " + info.getUuid());
                player.getPacketHandler().disconnect(Message.raw("You have been kicked for being idle too long."));
            }
        }
    }
}
