package vesence.wui.client.modules.impl.render.base;

import lombok.RequiredArgsConstructor;
import vesence.wui.api.QClient;
import vesence.wui.api.events.implement.EventRender;
import vesence.wui.api.events.implement.EventUpdate;
import vesence.wui.api.utils.draggable.Draggable;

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
