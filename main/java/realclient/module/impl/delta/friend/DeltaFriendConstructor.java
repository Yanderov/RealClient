package realclient.module.impl.delta.friend;

public final class DeltaFriendConstructor {
    private String name;

    public DeltaFriendConstructor() {
    }

    public DeltaFriendConstructor(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }

    public void name(String value) {
        name = value;
    }
}
