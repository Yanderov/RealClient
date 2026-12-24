package realclient.module.impl.combat;

import java.util.UUID;

/** Verbatim port of Dimasik's AutoWebTrapData (moved to impl.combat). */
public final class AutoWebTrapData {
    private UUID uuid;
    private int count = -1;
    private int total = -1;
    private int limit = -1;
    private boolean enabled;

    public boolean isUuidValid(UUID otherUuid) {
        return this.enabled && this.uuid != null && this.uuid.equals(otherUuid);
    }

    public void applyUuid(UUID otherUuid, int index, boolean flag) {
        this.applyUuid(otherUuid, index, flag, flag);
    }

    public void applyUuid(UUID otherUuid, int index, boolean flag, boolean active) {
        if (otherUuid == null || !otherUuid.equals(this.uuid) || index < this.limit) {
            this.update();
        }

        this.uuid = otherUuid;
        this.limit = index;
        if (otherUuid != null && active) {
            if (this.total < 0) {
                this.total = index;
            }

            if (!this.enabled) {
                if (flag) {
                    if (this.count < 0) {
                        this.count = index;
                    }

                    this.enabled = index > this.count;
                } else {
                    this.count = -1;
                }

                this.enabled = this.enabled | index - this.total >= 8;
            }
        } else {
            this.count = this.total = -1;
            this.enabled = false;
        }
    }

    public boolean isValidUuid(UUID otherUuid) {
        return !this.enabled && this.total >= 0 && this.uuid != null && this.uuid.equals(otherUuid);
    }

    public void update() {
        this.uuid = null;
        this.count = this.total = this.limit = -1;
        this.enabled = false;
    }
}
