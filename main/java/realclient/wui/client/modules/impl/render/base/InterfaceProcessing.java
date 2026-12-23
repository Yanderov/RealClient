package realclient.wui.client.modules.impl.render.base;

import lombok.RequiredArgsConstructor;
import realclient.wui.api.QClient;
import realclient.wui.api.events.implement.EventRender;
import realclient.wui.api.events.implement.EventUpdate;
import realclient.wui.api.utils.draggable.Draggable;

@RequiredArgsConstructor
public class InterfaceProcessing implements QClient {

    public final Draggable draggable;
    private boolean unusualRectType = true;

    public boolean isUnusualRectType() {
        return unusualRectType;
    }

    public void setUnusualRectType(boolean unusualRectType) {
        this.unusualRectType = unusualRectType;
    }

    public void onUpdate(EventUpdate eventUpdate) {
    }

    public void onRender(EventRender.Default eventRender) {

    }
}
