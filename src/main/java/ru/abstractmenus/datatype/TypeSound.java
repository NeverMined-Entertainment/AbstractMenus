package ru.abstractmenus.datatype;

import lombok.extern.slf4j.Slf4j;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import ru.abstractmenus.api.inventory.Menu;
import ru.abstractmenus.hocon.api.ConfigNode;
import ru.abstractmenus.hocon.api.serialize.NodeSerializeException;
import ru.abstractmenus.hocon.api.serialize.NodeSerializer;
import ru.abstractmenus.util.StringUtil;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Slf4j
public class TypeSound extends DataType {

    private static final Map<String, Sound> SOUNDS_BY_KEY = buildSoundMap();

    public TypeSound(String soundKey) {
        super(soundKey);
    }

    @Nullable
    public Sound getSound(Player player, Menu menu) {
        String resolvedKey = replaceFor(player, menu);
        Sound sound = resolveSound(resolvedKey);
        if (sound == null) {
            log.error("Could not find Sound '{}'", resolvedKey);
        }
        return sound;
    }

    @Nullable
    public static Sound resolveSound(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String trimmed = raw.trim();
        Sound sound = SOUNDS_BY_KEY.get(trimmed.toLowerCase(Locale.ROOT));
        if (sound != null) {
            return sound;
        }
        String normalized = trimmed;
        if (normalized.regionMatches(true, 0, "minecraft:", 0, "minecraft:".length())) {
            normalized = normalized.substring("minecraft:".length());
        }
        normalized = normalized.replace('.', '_').toUpperCase(Locale.ROOT);
        try {
            return Sound.valueOf(normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static Map<String, Sound> buildSoundMap() {
        Map<String, Sound> map = new HashMap<>();
        for (Sound sound : Sound.values()) {
            map.put(sound.name().toLowerCase(Locale.ROOT), sound);
            try {
                map.put(sound.getKey().getKey().toLowerCase(Locale.ROOT), sound);
                map.put(sound.getKey().toString().toLowerCase(Locale.ROOT), sound);
            } catch (Throwable ignored) {
            }
        }
        return map;
    }

    public static class Serializer implements NodeSerializer<TypeSound> {

        @Override
        public TypeSound deserialize(Class type, ConfigNode node) throws NodeSerializeException {
            String soundKey = node.getString();
            if (soundKey == null || soundKey.isEmpty()) {
                throw new NodeSerializeException(node, "Invalid sound name: " + soundKey);
            }
            if (!StringUtil.contains(soundKey, '%') && resolveSound(soundKey) == null) {
                throw new NodeSerializeException(node, "Could not find Sound '" + soundKey + "'");
            }
            return new TypeSound(soundKey);
        }
    }
}
