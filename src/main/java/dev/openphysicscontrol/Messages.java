package dev.openphysicscontrol;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Map;

public final class Messages {
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.builder()
        .character(LegacyComponentSerializer.SECTION_CHAR)
        .hexColors()
        .useUnusualXRepeatedCharacterHexFormat()
        .build();
    private final LocaleService locales;

    public Messages(LocaleService locales) {
        this.locales = locales;
    }

    public void send(CommandSender recipient, String key, Map<String, String> placeholders) {
        recipient.sendMessage(render(recipient, key, placeholders));
    }

    public void send(CommandSender recipient, String key) {
        send(recipient, key, Map.of());
    }

    /** Sends a message followed by clickable labels. Only players can click, so others get the message alone. */
    public void send(CommandSender recipient, String key, Map<String, String> placeholders, List<Button> buttons) {
        if (!(recipient instanceof Player player) || buttons.isEmpty()) {
            send(recipient, key, placeholders);
            return;
        }
        // BungeeCord chat is the one component API that both Spigot and Paper accept from a relocated Adventure.
        TextComponent message = component(render(player, key, placeholders));
        for (Button button : buttons) {
            TextComponent label = component(render(player, button.key(), button.placeholders()));
            label.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, button.command()));
            label.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(TextComponent.fromLegacyText(
                render(player, "button-hover", Map.of("command", button.command()))))));
            message.addExtra(" ");
            message.addExtra(label);
        }
        player.spigot().sendMessage(message);
    }

    private static TextComponent component(String legacyText) {
        return new TextComponent(TextComponent.fromLegacyText(legacyText));
    }

    /** A label, taken from the phrase {@code key}, that runs {@code command} as the player who clicks it. */
    record Button(String key, Map<String, String> placeholders, String command) {
        Button(String key, String command) {
            this(key, Map.of(), command);
        }
    }

    public String render(CommandSender recipient, String key, Map<String, String> placeholders) {
        return render(this.locales.localeOf(recipient), key, placeholders);
    }

    public String render(String locale, String key, Map<String, String> placeholders) {
        String input = this.locales.phrase(locale, key);
        input = input.replace("<prefix>", this.locales.phrase(locale, "prefix"));
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            input = input.replace("<" + entry.getKey() + ">", escape(entry.getValue()));
        }
        Component component = this.miniMessage.deserialize(input);
        return this.legacy.serialize(component);
    }

    public String plain(CommandSender recipient, String key) {
        return plain(recipient, key, Map.of());
    }

    public String plain(CommandSender recipient, String key, Map<String, String> placeholders) {
        String locale = this.locales.localeOf(recipient);
        String input = this.locales.phrase(locale, key)
            .replace("<prefix>", this.locales.phrase(locale, "prefix"));
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            input = input.replace("<" + entry.getKey() + ">", escape(entry.getValue()));
        }
        return this.miniMessage.stripTags(input);
    }

    public void name(ItemMeta meta, CommandSender recipient, String key, Map<String, String> placeholders) {
        meta.setDisplayName(render(recipient, key, placeholders));
    }

    public void lore(ItemMeta meta, CommandSender recipient, List<String> keys) {
        meta.setLore(keys.stream().map(key -> render(recipient, key, Map.of())).toList());
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("<", "\\<");
    }
}
