package realclient.utils.silentrot.automation;

public enum AutomationPriority {

    BACKGROUND(0), FEATURE(100), BOT(200), EMERGENCY(300);

    private final int weight;

    // $VF: synthetic field
    private AutomationPriority(int weight) {
        this.weight = weight;
    }

    public int weight() {
        return this.weight;
    }
}
