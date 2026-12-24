package realclient.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.font.DrawnTextConsumer;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import realclient.RealClient;
import realclient.module.impl.misc.ChatHelper;
import realclient.module.impl.misc.NameProtect;
import realclient.module.impl.visuals.CustomModels;
import realclient.module.impl.visuals.Nametags;
import realclient.module.impl.visuals.ViewModelEditorController;
import realclient.renderengine.postfx.HeldItemEditorOverlay;
import realclient.utils.commands.suggestions.CommandSuggestionPostGuiRenderer;
import realclient.utils.commands.suggestions.CommandSuggestionOverlay;
import realclient.utils.commands.suggestions.CommandSuggestions;
import realclient.utils.commands.suggestions.CommandSuggestionState;
import realclient.utils.chat.ClientChat;
import realclient.utils.friends.FriendStorage;

import java.util.List;

@Environment(EnvType.CLIENT)
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

   @Unique
   private static final String realclient$FRIEND_CLICK_MARKER = "realclient:friend:";

   @Shadow
   protected TextFieldWidget chatField;

   @Unique
   private final CommandSuggestionState realclient$suggestionState = new CommandSuggestionState();

   protected ChatScreenMixin(net.minecraft.text.Text title) {
      super(title);
   }

   @Inject(method = "init", at = @At("TAIL"))
   private void realclient$initSuggestions(CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      realclient$suggestionState.clear();
      if (chatField != null) {
         realclient$suggestionState.refresh(chatField.getText());
      }
   }

   @Inject(method = "onChatFieldUpdate", at = @At("TAIL"))
   private void realclient$onChatFieldUpdate(String chatText, CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      realclient$suggestionState.refresh(chatText);
   }

   @Inject(method = "sendMessage", at = @At("HEAD"))
   private void realclient$sillyCatChatSound(String chatText, boolean addToHistory, CallbackInfo ci) {
      if (!chatText.isBlank()) CustomModels.playNya();
   }

   @ModifyVariable(method = "sendMessage", at = @At("HEAD"), argsOnly = true)
   private String realclient$commandFixer(String message) {
      return realclient.module.impl.misc.CommandFixer.active()
              ? realclient.module.impl.misc.CommandFixer.resolveText(message) : message;
   }

   @ModifyVariable(method = "sendMessage", at = @At("HEAD"), argsOnly = true)
   private String realclient$applyChatAffixes(String message) {
      if (!RealClient.isModInitialized() || RealClient.get == null || RealClient.get.manager == null) return message;
      // Command detection first: dot/slash commands bypass Chat Helper completely.
      if (message == null || message.trim().startsWith(".") || message.trim().startsWith("/")) return message;
      ChatHelper helper = RealClient.get.manager.get(ChatHelper.class);
      return helper == null || !helper.enable ? message : helper.applyAffixes(message);
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void realclient$renderSuggestions(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      if (chatField == null) return;
      realclient$suggestionState.refresh(chatField.getText());
      if (!realclient$suggestionState.isActive()) {
         realclient$suggestionState.setLayout(null);
         CommandSuggestionPostGuiRenderer.cancel(this);
         return;
      }
      realclient$suggestionState.updateAnimations();
      List<CommandSuggestions.SuggestionEntry> entries = realclient$suggestionState.getEntries();
      CommandSuggestionPostGuiRenderer.queue(this, realclient$suggestionState, chatField,
         this.width, entries, mouseX, mouseY);
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void realclient$renderViewModelEditor(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      boolean inputBlocked = chatField != null && chatField.isMouseOver(mouseX, mouseY);
      if (!inputBlocked && realclient$suggestionState.isActive()) {
         CommandSuggestionOverlay.Layout layout = realclient$suggestionState.getLayout();
         inputBlocked = layout != null && layout.contains(mouseX, mouseY);
      }
      inputBlocked |= realclient.module.impl.visuals.Hud.isEditorInteractionActive();
      ViewModelEditorController.render(context, mouseX, mouseY, inputBlocked);
   }

   /** Custom Chat draws its own rounded input field, so the vanilla black bar is skipped. */
   @org.spongepowered.asm.mixin.injection.Redirect(method = "render", at = @At(value = "INVOKE",
         target = "Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V", ordinal = 0), require = 0)
   private void realclient$customChatField(DrawContext context, int x1, int y1, int x2, int y2, int color) {
      if (realclient.module.impl.visuals.CustomChat.styleInputField()) return;
      context.fill(x1, y1, x2, y2, color);
   }

   @Inject(method = "render", at = @At("HEAD"))
   private void realclient$renderHeldItemEditorOutline(DrawContext context, int mouseX, int mouseY,
                                                    float deltaTicks, CallbackInfo ci) {
      if (!RealClient.isModInitialized()) return;
      HeldItemEditorOverlay.getInstance().renderOverlay();
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void realclient$renderNameProtectCensor(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      NameProtect protect = NameProtect.getInstance();
      if (protect == null || !protect.isCensorChatEnabled()) return;

      TextFieldWidget field = this.chatField;
      if (field == null) return;

      String text = field.getText();
      if (text == null || text.isEmpty()) return;

      int censorStart = protect.getCensorStartIndex(text);
      if (censorStart < 0) return;

      int fieldX = 4;
      int fieldY = this.height - 12;
      int fieldRight = this.width - 4;

      float startX = field.getCharacterX(censorStart);
      float endX = field.getCharacterX(text.length());

      if (endX > fieldRight) endX = fieldRight;
      if (startX < fieldX) startX = fieldX;
      if (endX <= startX) return;

      int top = fieldY - 1;
      int bottom = fieldY + 9;

      context.createNewRootLayer();
      context.fill((int) startX, top, (int) Math.ceil(endX), bottom, 0xFF000000);
   }

   @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
   private void realclient$keyPressed(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
      if (!RealClient.isModInitialized()) return;
      if (!realclient$suggestionState.isActive()) return;

      int key = input.key();
      switch (key) {
         case 264:
            realclient$suggestionState.move(1);
            cir.setReturnValue(true);
            break;
         case 265:
            realclient$suggestionState.move(-1);
            cir.setReturnValue(true);
            break;
         case 258:
            if (realclient$applyCompletion()) {
               cir.setReturnValue(true);
            }
            break;
         default:
            break;
      }
   }

   @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
   private void realclient$mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
      if (!RealClient.isModInitialized()) return;
      if (realclient.module.impl.visuals.Hud.handleEditorScrollScaled(mouseX, mouseY, verticalAmount)) {
         cir.setReturnValue(true);
         return;
      }
      if (realclient$suggestionState.isActive()) {
         CommandSuggestionOverlay.Layout layout = realclient$suggestionState.getLayout();
         if (layout != null && layout.contains(mouseX, mouseY)) {
            realclient$suggestionState.scroll(verticalAmount > 0 ? -1 : 1);
            cir.setReturnValue(true);
            return;
         }
      }
      if (ViewModelEditorController.mouseScrolled(verticalAmount)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
   private void realclient$mouseClicked(net.minecraft.client.gui.Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
      if (!RealClient.isModInitialized()) return;
      if (realclient$suggestionState.isActive()) {
         CommandSuggestionOverlay.Layout layout = realclient$suggestionState.getLayout();
         if (layout != null && layout.contains(click.x(), click.y())) {
            if (click.button() == 0) {
               int index = layout.entryIndexAt(click.x(), click.y());
               if (index >= 0) {
                  realclient$suggestionState.setSelectionIndex(index);
                  if (realclient$applyCompletion()) cir.setReturnValue(true);
               }
            }
            return;
         }
      }
      if ((click.button() == 0 || click.button() == 1) && realclient$handleFriendClick(click)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "removed", at = @At("HEAD"))
   private void realclient$closeViewModelEditor(CallbackInfo ci) {
      ViewModelEditorController.screenClosed();
   }

   @Unique
   private boolean realclient$applyCompletion() {
      CommandSuggestions.SuggestionEntry entry = realclient$suggestionState.getSelectedEntry();
      if (entry == null || chatField == null) return false;
      String suffix = entry.completionSuffix();
      if (suffix == null || suffix.isEmpty()) return false;
      chatField.write(suffix);
      realclient$suggestionState.refresh(chatField.getText());
      return true;
   }

   @Unique
   private boolean realclient$handleFriendClick(net.minecraft.client.gui.Click click) {
      if (client == null || client.inGameHud == null) return false;
      DrawnTextConsumer.ClickHandler handler = new DrawnTextConsumer.ClickHandler(
              getTextRenderer(), (int) click.x(), (int) click.y());
      client.inGameHud.getChatHud().render(handler,
              client.getWindow().getScaledHeight(), client.inGameHud.getTicks(), true);
      Style style = handler.getStyle();
      String insertion = style == null ? null : style.getInsertion();
      String name = insertion != null && insertion.startsWith(realclient$FRIEND_CLICK_MARKER)
              ? insertion.substring(realclient$FRIEND_CLICK_MARKER.length())
              : realclient$playerNameAtWorldTag(click.x(), click.y());
      if (name == null || name.isBlank()) return false;
      return realclient$applyFriendAction(name, click.button());
   }

   @Unique
   private String realclient$playerNameAtWorldTag(double mouseX, double mouseY) {
      if (RealClient.get == null || RealClient.get.manager == null) return null;
      Nametags nametags = RealClient.get.manager.get(Nametags.class);
      return nametags == null ? null : nametags.getPlayerNameAtTag(mouseX, mouseY);
   }

   @Unique
   private boolean realclient$applyFriendAction(String name, int button) {
      if (name == null || name.isBlank()) return false;
      if (button == 0) {
         if (!FriendStorage.isFriend(name)) {
            FriendStorage.addFriend(name);
            ClientChat.success("Friends", "Player " + name + " added to friends");
         } else {
            ClientChat.info("Friends", "Player " + name + " is already in friends");
         }
      } else if (button == 1) {
         if (FriendStorage.isFriend(name)) {
            FriendStorage.removeFriend(name);
            ClientChat.success("Friends", "Player " + name + " removed from friends");
         } else {
            ClientChat.info("Friends", "Player " + name + " is not in the friends list");
         }
      } else {
         return false;
      }
      return true;
   }
}
