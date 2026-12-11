package vesence.mixin;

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
import vesence.Vesence;
import vesence.module.impl.misc.ChatHelper;
import vesence.module.impl.misc.NameProtect;
import vesence.module.impl.visuals.CustomModels;
import vesence.module.impl.visuals.Nametags;
import vesence.module.impl.visuals.ViewModelEditorController;
import vesence.renderengine.postfx.HeldItemEditorOverlay;
import vesence.utils.commands.suggestions.CommandSuggestionPostGuiRenderer;
import vesence.utils.commands.suggestions.CommandSuggestionOverlay;
import vesence.utils.commands.suggestions.CommandSuggestions;
import vesence.utils.commands.suggestions.CommandSuggestionState;
import vesence.utils.chat.ClientChat;
import vesence.utils.friends.FriendStorage;

import java.util.List;

@Environment(EnvType.CLIENT)
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

   @Unique
   private static final String vesence$FRIEND_CLICK_MARKER = "vesence:friend:";

   @Shadow
   protected TextFieldWidget chatField;

   @Unique
   private final CommandSuggestionState vesence$suggestionState = new CommandSuggestionState();

   protected ChatScreenMixin(net.minecraft.text.Text title) {
      super(title);
   }

   @Inject(method = "init", at = @At("TAIL"))
   private void vesence$initSuggestions(CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      vesence$suggestionState.clear();
      if (chatField != null) {
         vesence$suggestionState.refresh(chatField.getText());
      }
   }

   @Inject(method = "onChatFieldUpdate", at = @At("TAIL"))
   private void vesence$onChatFieldUpdate(String chatText, CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      vesence$suggestionState.refresh(chatText);
   }

   @Inject(method = "sendMessage", at = @At("HEAD"))
   private void vesence$sillyCatChatSound(String chatText, boolean addToHistory, CallbackInfo ci) {
      if (!chatText.isBlank()) CustomModels.playNya();
   }

   @ModifyVariable(method = "sendMessage", at = @At("HEAD"), argsOnly = true)
   private String vesence$applyChatAffixes(String message) {
      if (!Vesence.isModInitialized() || Vesence.get == null || Vesence.get.manager == null) return message;
      // Command detection first: dot/slash commands bypass Chat Helper completely.
      if (message == null || message.trim().startsWith(".") || message.trim().startsWith("/")) return message;
      ChatHelper helper = Vesence.get.manager.get(ChatHelper.class);
      return helper == null || !helper.enable ? message : helper.applyAffixes(message);
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void vesence$renderSuggestions(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      if (chatField == null) return;
      vesence$suggestionState.refresh(chatField.getText());
      if (!vesence$suggestionState.isActive()) {
         vesence$suggestionState.setLayout(null);
         CommandSuggestionPostGuiRenderer.cancel(this);
         return;
      }
      vesence$suggestionState.updateAnimations();
      List<CommandSuggestions.SuggestionEntry> entries = vesence$suggestionState.getEntries();
      CommandSuggestionPostGuiRenderer.queue(this, vesence$suggestionState, chatField,
         this.width, entries, mouseX, mouseY);
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void vesence$renderViewModelEditor(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      boolean inputBlocked = chatField != null && chatField.isMouseOver(mouseX, mouseY);
      if (!inputBlocked && vesence$suggestionState.isActive()) {
         CommandSuggestionOverlay.Layout layout = vesence$suggestionState.getLayout();
         inputBlocked = layout != null && layout.contains(mouseX, mouseY);
      }
      inputBlocked |= vesence.module.impl.visuals.Hud.isEditorInteractionActive();
      ViewModelEditorController.render(context, mouseX, mouseY, inputBlocked);
   }

   /** Custom Chat draws its own rounded input field, so the vanilla black bar is skipped. */
   @org.spongepowered.asm.mixin.injection.Redirect(method = "render", at = @At(value = "INVOKE",
         target = "Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V", ordinal = 0), require = 0)
   private void vesence$customChatField(DrawContext context, int x1, int y1, int x2, int y2, int color) {
      if (vesence.module.impl.visuals.CustomChat.styleInputField()) return;
      context.fill(x1, y1, x2, y2, color);
   }

   @Inject(method = "render", at = @At("HEAD"))
   private void vesence$renderHeldItemEditorOutline(DrawContext context, int mouseX, int mouseY,
                                                    float deltaTicks, CallbackInfo ci) {
      if (!Vesence.isModInitialized()) return;
      HeldItemEditorOverlay.getInstance().renderOverlay();
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void vesence$renderNameProtectCensor(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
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
   private void vesence$keyPressed(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
      if (!Vesence.isModInitialized()) return;
      if (!vesence$suggestionState.isActive()) return;

      int key = input.key();
      switch (key) {
         case 264:
            vesence$suggestionState.move(1);
            cir.setReturnValue(true);
            break;
         case 265:
            vesence$suggestionState.move(-1);
            cir.setReturnValue(true);
            break;
         case 258:
            if (vesence$applyCompletion()) {
               cir.setReturnValue(true);
            }
            break;
         default:
            break;
      }
   }

   @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
   private void vesence$mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
      if (!Vesence.isModInitialized()) return;
      if (vesence.module.impl.visuals.Hud.handleEditorScrollScaled(mouseX, mouseY, verticalAmount)) {
         cir.setReturnValue(true);
         return;
      }
      if (vesence$suggestionState.isActive()) {
         CommandSuggestionOverlay.Layout layout = vesence$suggestionState.getLayout();
         if (layout != null && layout.contains(mouseX, mouseY)) {
            vesence$suggestionState.scroll(verticalAmount > 0 ? -1 : 1);
            cir.setReturnValue(true);
            return;
         }
      }
      if (ViewModelEditorController.mouseScrolled(verticalAmount)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
   private void vesence$mouseClicked(net.minecraft.client.gui.Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
      if (!Vesence.isModInitialized()) return;
      if (vesence$suggestionState.isActive()) {
         CommandSuggestionOverlay.Layout layout = vesence$suggestionState.getLayout();
         if (layout != null && layout.contains(click.x(), click.y())) {
            if (click.button() == 0) {
               int index = layout.entryIndexAt(click.x(), click.y());
               if (index >= 0) {
                  vesence$suggestionState.setSelectionIndex(index);
                  if (vesence$applyCompletion()) cir.setReturnValue(true);
               }
            }
            return;
         }
      }
      if ((click.button() == 0 || click.button() == 1) && vesence$handleFriendClick(click)) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "removed", at = @At("HEAD"))
   private void vesence$closeViewModelEditor(CallbackInfo ci) {
      ViewModelEditorController.screenClosed();
   }

   @Unique
   private boolean vesence$applyCompletion() {
      CommandSuggestions.SuggestionEntry entry = vesence$suggestionState.getSelectedEntry();
      if (entry == null || chatField == null) return false;
      String suffix = entry.completionSuffix();
      if (suffix == null || suffix.isEmpty()) return false;
      chatField.write(suffix);
      vesence$suggestionState.refresh(chatField.getText());
      return true;
   }

   @Unique
   private boolean vesence$handleFriendClick(net.minecraft.client.gui.Click click) {
      if (client == null || client.inGameHud == null) return false;
      DrawnTextConsumer.ClickHandler handler = new DrawnTextConsumer.ClickHandler(
              getTextRenderer(), (int) click.x(), (int) click.y());
      client.inGameHud.getChatHud().render(handler,
              client.getWindow().getScaledHeight(), client.inGameHud.getTicks(), true);
      Style style = handler.getStyle();
      String insertion = style == null ? null : style.getInsertion();
      String name = insertion != null && insertion.startsWith(vesence$FRIEND_CLICK_MARKER)
              ? insertion.substring(vesence$FRIEND_CLICK_MARKER.length())
              : vesence$playerNameAtWorldTag(click.x(), click.y());
      if (name == null || name.isBlank()) return false;
      return vesence$applyFriendAction(name, click.button());
   }

   @Unique
   private String vesence$playerNameAtWorldTag(double mouseX, double mouseY) {
      if (Vesence.get == null || Vesence.get.manager == null) return null;
      Nametags nametags = Vesence.get.manager.get(Nametags.class);
      return nametags == null ? null : nametags.getPlayerNameAtTag(mouseX, mouseY);
   }

   @Unique
   private boolean vesence$applyFriendAction(String name, int button) {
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
