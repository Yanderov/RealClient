package realclient.utils.invsee;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.input.KeyInput;
import net.minecraft.entity.EntityEquipment;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import org.lwjgl.glfw.GLFW;
import realclient.mixin.HandledScreensInvoker;

/** Экран-копия чужого инвентаря: рисует «родной» экран, но не пропускает клики (Silent RemoteInventoryScreen). */
public final class RemoteInventoryScreen extends Screen {

    private final Screen nativeScreen;
    private final RemoteInventoryClient owner;
    private final ScreenHandlerType<?> type;
    private final ScreenHandler remoteMenu;

    @SuppressWarnings({"unchecked", "rawtypes"})
    RemoteInventoryScreen(RemoteInventoryClient owner, InventoryFrame frame) {
        super(frame.title());
        this.owner = owner;
        MinecraftClient client = MinecraftClient.getInstance();
        this.type = Registries.SCREEN_HANDLER.get(frame.menuType());
        if (this.type == null) {
            throw new IllegalArgumentException("Тип окна отсутствует в этом клиенте: " + frame.menuType());
        }
        PlayerInventory inventory = new PlayerInventory(client.player, new EntityEquipment());
        this.remoteMenu = this.type.create(-1, inventory);
        HandledScreens.Provider provider = HandledScreensInvoker.silentrot$invseeConstructor((ScreenHandlerType) this.type);
        if (provider == null) {
            throw new IllegalArgumentException("Нет экрана для " + frame.menuType());
        }
        this.nativeScreen = (Screen) provider.create(this.remoteMenu, inventory, frame.title());
        this.apply(frame);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        return true;
    }

    boolean matches(InventoryFrame frame) {
        return this.type == Registries.SCREEN_HANDLER.get(frame.menuType()) && this.title.equals(frame.title());
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return true;
    }

    @Override
    public void removed() {
        this.owner.screenClosed(this);
    }

    void apply(InventoryFrame frame) {
        if (this.remoteMenu.slots.size() != frame.items().size()) {
            throw new IllegalArgumentException("Размер окна отправителя не совпадает с типом меню");
        }
        this.remoteMenu.updateSlotStacks(0, frame.items(), frame.carried());
        for (int index = 0; index < frame.data().length; index++) {
            this.remoteMenu.setProperty(index, frame.data()[index]);
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        return true;
    }

    @Override
    protected void init() {
        this.nativeScreen.init(this.width, this.height);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.nativeScreen.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE || this.client.options.inventoryKey.matchesKey(input)) {
            this.close();
        }
        return true;
    }

    @Override
    public void close() {
        this.client.setScreen(null);
    }
}
