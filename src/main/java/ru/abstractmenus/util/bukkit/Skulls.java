package ru.abstractmenus.util.bukkit;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import ru.abstractmenus.api.Logger;
import ru.abstractmenus.services.ProfileStorage;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

public final class Skulls {

    private static final long FAILED_LOOKUP_TTL_MS = 5L * 60L * 1000L;

    private static final Map<String, ItemStack> skullCache = new ConcurrentHashMap<>();
    private static final Map<String, ItemStack> playerSkullCache = new ConcurrentHashMap<>();
    private static final Map<String, Long> failedLookups = new ConcurrentHashMap<>();
    private static final Map<String, Set<Runnable>> pendingLoads = new ConcurrentHashMap<>();

    static Consumer<Runnable> asyncRunner = BukkitTasks::runTaskAsync;
    static Consumer<Runnable> syncRunner = BukkitTasks::runTask;
    static Function<String, PlayerProfile> asyncProfileLoader = Skulls::fetchProfileAsync;
    static Function<PlayerProfile, ItemStack> skullBuilder = Skulls::getCustomSkull;
    static Function<String, PlayerProfile> onlineProfileLookup = Skulls::lookupOnlineProfile;

    private Skulls() {
    }

    public static void clearCache() {
        skullCache.clear();
        playerSkullCache.clear();
        failedLookups.clear();
        pendingLoads.clear();
    }

    public static void invalidatePlayerSkull(String playerName) {
        if (playerName != null) {
            String key = playerName.toLowerCase(Locale.ROOT);
            playerSkullCache.remove(key);
            failedLookups.remove(key);
        }
    }

    public static ItemStack getCustomSkull(String texture) {
        ItemStack cached = skullCache.get(texture);
        if (cached != null) return cached.clone();

        UUID uuid = UUID.nameUUIDFromBytes(("Skull:" + texture).getBytes(StandardCharsets.UTF_8));

        PlayerProfile profile = Bukkit.createProfile(uuid);
        profile.setProperty(new ProfileProperty("textures", texture));

        ItemStack result = getCustomSkull(profile);
        if (result != null) {
            skullCache.put(texture, result);
            return result.clone();
        }
        return result;
    }

    public static ItemStack getCustomSkull(PlayerProfile profile) {
        ItemStack head = createSkullItem();

        if (profile == null) return head;

        SkullMeta headMeta = (SkullMeta) head.getItemMeta();

        if (headMeta == null) return null;

        headMeta.setPlayerProfile(profile);
        head.setItemMeta(headMeta);

        return head;
    }

    public static ItemStack getPlayerSkull(String playerName) {
        return getPlayerSkull(playerName, null);
    }

    public static ItemStack getPlayerSkull(String playerName, Runnable onLoaded) {
        if (playerName == null || playerName.isEmpty()) return null;

        String key = playerName.toLowerCase(Locale.ROOT);
        ItemStack cached = playerSkullCache.get(key);
        if (cached != null) return cached.clone();

        ProfileStorage storage = ProfileStorage.instance();
        if (storage != null) {
            PlayerProfile stored = storage.getProfile(playerName);
            if (hasTextures(stored)) {
                ItemStack result = skullBuilder.apply(stored);
                if (result != null) {
                    playerSkullCache.put(key, result);
                    return result.clone();
                }
            }
        }

        PlayerProfile onlineProfile = onlineProfileLookup.apply(playerName);
        if (hasTextures(onlineProfile)) {
            ItemStack result = skullBuilder.apply(onlineProfile);
            if (result != null) {
                playerSkullCache.put(key, result);
                return result.clone();
            }
        }

        Long failedUntil = failedLookups.get(key);
        if (failedUntil != null && System.currentTimeMillis() < failedUntil) {
            return null;
        }

        boolean[] shouldLaunch = {false};
        pendingLoads.compute(key, (k, callbacks) -> {
            if (callbacks == null) {
                shouldLaunch[0] = true;
                callbacks = new LinkedHashSet<>();
            }
            if (onLoaded != null) {
                callbacks.add(onLoaded);
            }
            return callbacks;
        });

        if (shouldLaunch[0]) {
            launchAsyncPlayerSkullLoad(playerName, key);
        }

        return null;
    }

    public static void warmupPlayerSkull(String playerName) {
        getPlayerSkull(playerName, null);
    }

    public static ItemStack createSkullItem() {
        return new ItemStack(ItemUtil.getHeadMaterial());
    }

    private static void launchAsyncPlayerSkullLoad(String playerName, String key) {
        asyncRunner.accept(() -> {
            PlayerProfile fetched = null;
            try {
                fetched = asyncProfileLoader.apply(playerName);
            } catch (Throwable t) {
                Logger.warning("Failed to load skull for '" + playerName + "': " + t.getMessage());
            }

            PlayerProfile finalProfile = fetched;
            syncRunner.accept(() -> finishPlayerSkullLoad(playerName, key, finalProfile));
        });
    }

    private static void finishPlayerSkullLoad(String playerName, String key, PlayerProfile profile) {
        Set<Runnable> callbacks = pendingLoads.remove(key);

        if (hasTextures(profile)) {
            failedLookups.remove(key);
            ProfileStorage storage = ProfileStorage.instance();
            if (storage != null) {
                storage.add(playerName, profile);
            }
            ItemStack built = skullBuilder.apply(profile);
            if (built != null) {
                playerSkullCache.put(key, built);
            }
            if (callbacks != null) {
                for (Runnable callback : callbacks) {
                    try {
                        callback.run();
                    } catch (Throwable t) {
                        Logger.warning("Error refreshing menu after async skull load: " + t.getMessage());
                    }
                }
            }
        } else {
            failedLookups.put(key, System.currentTimeMillis() + FAILED_LOOKUP_TTL_MS);
        }
    }

    private static PlayerProfile lookupOnlineProfile(String playerName) {
        Player player = Bukkit.getPlayerExact(playerName);
        return player != null ? player.getPlayerProfile() : null;
    }

    private static PlayerProfile fetchProfileAsync(String playerName) {
        try {
            PlayerProfile paperProfile = Bukkit.createProfile(playerName);
            if (paperProfile.complete(true) && hasTextures(paperProfile)) {
                return paperProfile;
            }
        } catch (Throwable ignored) {
        }
        return MojangApi.loadProfileWithSkin(playerName);
    }

    private static boolean hasTextures(PlayerProfile profile) {
        if (profile == null) return false;
        if (profile.hasTextures()) return true;
        for (ProfileProperty property : profile.getProperties()) {
            if ("textures".equals(property.getName()) && property.getValue() != null && !property.getValue().isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
