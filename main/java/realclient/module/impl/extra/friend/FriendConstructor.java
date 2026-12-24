package realclient.module.impl.extra.friend;

public final class FriendConstructor {
    private String name;

    public FriendConstructor() {
    }

    public FriendConstructor(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }

    public void name(String value) {
        name = value;
    }
}
