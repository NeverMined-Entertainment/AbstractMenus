package ru.abstractmenus.data.properties;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.abstractmenus.api.inventory.ItemProperty;
import ru.abstractmenus.api.inventory.Menu;
import ru.abstractmenus.hocon.api.ConfigNode;
import ru.abstractmenus.hocon.api.serialize.NodeSerializeException;
import ru.abstractmenus.hocon.api.serialize.NodeSerializer;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class PropAttributeModifier implements ItemProperty {

    private final Map<Attribute, AttributeModifier> modifiers;

    private PropAttributeModifier(Map<Attribute, AttributeModifier> modifiers) {
        this.modifiers = modifiers;
    }

    @Override
    public boolean canReplaceMaterial() {
        return false;
    }

    @Override
    public boolean isApplyMeta() {
        return true;
    }

    @Override
    public void apply(ItemStack itemStack, ItemMeta meta, Player player, Menu menu) {
        for (Map.Entry<Attribute, AttributeModifier> entry : modifiers.entrySet()) {
            meta.addAttributeModifier(entry.getKey(), entry.getValue());
        }
    }


    public static class Serializer implements NodeSerializer<PropAttributeModifier> {

        @Override
        public PropAttributeModifier deserialize(Class type, ConfigNode node) throws NodeSerializeException {
            List<ConfigNode> nodes = node.childrenList();
            Map<Attribute, AttributeModifier> map = new HashMap<>();

            for (ConfigNode entry : nodes) {
                try {
                    String modifierType = entry.node("type").getString();
                    Attribute attribute = resolveAttribute(modifierType);
                    double amount = entry.node("amount").getDouble(0);
                    AttributeModifier.Operation operation = AttributeModifier.Operation.valueOf(entry.node("operation").getString("add_number").toUpperCase(Locale.ROOT));

                    EquipmentSlot slot = null;
                    String slotName = entry.node("slot").getString(null);
                    if (slotName != null) {
                        try {
                            slot = EquipmentSlot.valueOf(slotName.toUpperCase(Locale.ROOT));
                        } catch (IllegalArgumentException ignored) {
                        }
                    }

                    String modifierName = "custom_modifier_" + attribute.name().toLowerCase(Locale.ROOT);
                    UUID uuid = UUID.nameUUIDFromBytes(modifierName.getBytes(StandardCharsets.UTF_8));
                    AttributeModifier modifier;

                    if (slot != null) {
                        modifier = new AttributeModifier(uuid, modifierName, amount, operation, slot);
                    } else {
                        modifier = new AttributeModifier(uuid, modifierName, amount, operation);
                    }

                    map.put(attribute, modifier);
                } catch (IllegalArgumentException e) {
                    throw new NodeSerializeException("Invalid attribute or operation: " + e.getMessage(), e);
                }
            }

            return new PropAttributeModifier(map);
        }

        private static Attribute resolveAttribute(String raw) {
            if (raw == null || raw.isEmpty()) {
                throw new IllegalArgumentException("Empty attribute type");
            }
            String normalized = raw.trim();
            if (normalized.regionMatches(true, 0, "minecraft:", 0, "minecraft:".length())) {
                normalized = normalized.substring("minecraft:".length());
            }
            normalized = normalized.replace('.', '_').toUpperCase(Locale.ROOT);
            try {
                return Attribute.valueOf(normalized);
            } catch (IllegalArgumentException first) {
                if (!normalized.startsWith("GENERIC_")) {
                    return Attribute.valueOf("GENERIC_" + normalized);
                }
                throw first;
            }
        }
    }
}