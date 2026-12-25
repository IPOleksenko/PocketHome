package io.github.ipoleksenko.pockethome.core.teleport;

/**
 * Reasons why a delayed PocketHome teleport warmup can be cancelled on the server.
 */
public enum CancelReason {
    MOVED("Teleport cancelled: you moved."),
    DAMAGED("Teleport cancelled: you took damage."),
    ATTACKED("Teleport cancelled: you attacked."),
    BLOCK_INTERACTION("Teleport cancelled: you interacted with a block."),
    ENTITY_INTERACTION("Teleport cancelled: you interacted with an entity."),
    ITEM_USED("Teleport cancelled: you used an item."),
    SUPERSEDED("Teleport cancelled: interrupted by another request."),
    DISCONNECTED("Teleport cancelled: disconnected.");

    private final String defaultEnglishMessage;

    CancelReason(String defaultEnglishMessage) {
        this.defaultEnglishMessage = defaultEnglishMessage;
    }

    public String getDefaultEnglishMessage() {
        return defaultEnglishMessage;
    }
}
