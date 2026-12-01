package ru.abstractmenus.util;

import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import ru.abstractmenus.MainConfig;

import java.util.ArrayList;
import java.util.List;

public final class MiniMessageUtil {

    private static Replacer replacer;

    private MiniMessageUtil() {
    }

    public static void init(MainConfig config) {
        init(null, config.isUseMiniMessage());
    }

    public static void init(Plugin plugin, MainConfig config) {
        init(plugin, config.isUseMiniMessage());
    }

    public static void init(boolean useMiniMessage) {
        init(null, useMiniMessage);
    }

    public static void init(Plugin plugin, boolean useMiniMessage) {
        shutdown();
        if (useMiniMessage) {
            replacer = new ActiveReplacer(plugin != null ? BukkitAudiences.create(plugin) : null);
        } else {
            replacer = new InactiveReplacer();
        }
    }

    public static void shutdown() {
        if (replacer != null) {
            replacer.close();
        }
    }

    public static void sendParsed(List<String> input, Player player) {
        replacer.sendParsed(input, player);
    }

    public static String parseToLegacy(String input) {
        return replacer.parseToLegacy(input);
    }

    public static List<String> parseToLegacy(List<String> input) {
        return replacer.parseToLegacy(input);
    }

    private interface Replacer {

        void sendParsed(List<String> input, Player player);

        String parseToLegacy(String input);

        List<String> parseToLegacy(List<String> input);

        default void close() {
        }

    }

    private static class ActiveReplacer implements Replacer {

        private final BukkitAudiences audiences;
        private final MiniMessage miniMessage = MiniMessage.miniMessage();
        private final LegacyComponentSerializer serializer = LegacyComponentSerializer.builder()
                .character(LegacyComponentSerializer.SECTION_CHAR)
                .hexColors()
                .useUnusualXRepeatedCharacterHexFormat()
                .build();

        private ActiveReplacer(BukkitAudiences audiences) {
            this.audiences = audiences;
        }

        @Override
        public void sendParsed(List<String> input, Player player) {
            if (input == null || input.isEmpty()) return;

            for (String line : input) {
                if (line != null) {
                    send(parse(LegacyColorTagReplacer.replaceLegacyTags(line)), player);
                }
            }
        }

        @Override
        public String parseToLegacy(String input) {
            if (input == null) return null;
            if (input.isEmpty()) return input;

            return serializer.serialize(parse(LegacyColorTagReplacer.replaceLegacyTags(input)));
        }

        @Override
        public List<String> parseToLegacy(List<String> input) {
            if (input == null) return null;
            if (input.isEmpty()) return input;

            List<String> out = new ArrayList<>(input.size());
            for (String line : input) {
                out.add(parseToLegacy(line));
            }
            return out;
        }

        @Override
        public void close() {
            if (audiences != null) {
                audiences.close();
            }
        }

        private void send(Component component, Player player) {
            if (audiences != null) {
                audiences.player(player).sendMessage(component);
            } else {
                player.sendMessage(serializer.serialize(component));
            }
        }

        private Component parse(String input) {
            return miniMessage.deserialize(input);
        }
    }

    private static class InactiveReplacer implements Replacer {

        @Override
        public void sendParsed(List<String> input, Player player) {
            input.forEach(player::sendMessage);
        }

        @Override
        public String parseToLegacy(String input) {
            return input;
        }

        @Override
        public List<String> parseToLegacy(List<String> input) {
            return input;
        }
    }

}
