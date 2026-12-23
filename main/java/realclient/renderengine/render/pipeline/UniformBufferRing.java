package realclient.renderengine.render.pipeline;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;

final class UniformBufferRing implements AutoCloseable {
    private final GpuBuffer[] buffers;
    private final int bufferSize;
    private final String label;
    private int cursor;

    UniformBufferRing(String label, int bufferSize, int slots) {
        this.label = label;
        this.bufferSize = bufferSize;
        this.buffers = new GpuBuffer[Math.max(2, slots)];
    }

    GpuBuffer acquire() {
        int index = cursor;
        cursor = (cursor + 1) % buffers.length;
        GpuBuffer buffer = buffers[index];
        if (buffer == null) {
            final int slot = index;
            buffer = RenderSystem.getDevice().createBuffer(
                    () -> label + "_" + slot,
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    bufferSize
            );
            buffers[index] = buffer;
        }
        return buffer;
    }

    @Override
    public void close() {
        for (int i = 0; i < buffers.length; i++) {
            if (buffers[i] != null) {
                buffers[i].close();
                buffers[i] = null;
            }
        }
        cursor = 0;
    }
}
