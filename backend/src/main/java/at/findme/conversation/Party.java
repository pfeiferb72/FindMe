package at.findme.conversation;

/** Kommunikationspartei einer Konversation. */
public enum Party {
    OWNER,
    FINDER;

    public Party other() {
        return this == OWNER ? FINDER : OWNER;
    }
}
