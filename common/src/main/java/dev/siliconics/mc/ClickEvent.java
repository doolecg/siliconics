package dev.siliconics.mc;

/** What a click on a text in the chat does. */
public record ClickEvent(Action action, String value) {
    public enum Action { OPEN_URL, RUN_COMMAND, SUGGEST_COMMAND }
    net.minecraft.util.text.event.ClickEvent vanilla() { return new net.minecraft.util.text.event.ClickEvent(net.minecraft.util.text.event.ClickEvent.Action.valueOf(action.name()), value); }
}
