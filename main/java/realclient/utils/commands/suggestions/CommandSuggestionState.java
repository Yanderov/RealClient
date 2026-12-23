package realclient.utils.commands.suggestions;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class CommandSuggestionState {
   public static final int MAX_VISIBLE = 6;

   private List<CommandSuggestions.SuggestionEntry> entries = List.of();
   private int selectionIndex = 0;
   private int scrollOffset = 0;
   private String lastInput = null;
   private CommandSuggestionOverlay.Layout layout = null;
   private float revealProgress = 0.0f;
   private float animatedSelection = 0.0f;
   private long lastAnimationNanos = 0L;
   private long contentChangedNanos = 0L;

   public void refresh(String input) {
      if (input == null) {
         clear();
         return;
      }
      if (input.equals(lastInput)) {
         return;
      }
      lastInput = input;

      List<CommandSuggestions.SuggestionEntry> newEntries = List.of();
      if (CommandSuggestionManager.supportsInput(input)) {
         CommandSuggestions.SuggestionSet set = CommandSuggestionManager.collect(input);
         if (set != null && !set.isEmpty()) {
            newEntries = set.entries();
         }
      }
      boolean opening = this.entries.isEmpty() && !newEntries.isEmpty();
      this.entries = newEntries;
      this.selectionIndex = 0;
      this.scrollOffset = 0;
      this.layout = null;
      this.animatedSelection = 0.0f;
      this.contentChangedNanos = System.nanoTime();
      if (opening) {
         this.revealProgress = 0.0f;
         this.lastAnimationNanos = this.contentChangedNanos;
      }
   }

   public void clear() {
      entries = List.of();
      selectionIndex = 0;
      scrollOffset = 0;
      lastInput = null;
      layout = null;
      revealProgress = 0.0f;
      animatedSelection = 0.0f;
      lastAnimationNanos = 0L;
      contentChangedNanos = 0L;
   }

   public boolean isActive() {
      return !entries.isEmpty();
   }

   public List<CommandSuggestions.SuggestionEntry> getEntries() {
      return entries;
   }

   public int getSelectionIndex() {
      return selectionIndex;
   }

   public int getScrollOffset() {
      return scrollOffset;
   }

   public void setLayout(CommandSuggestionOverlay.Layout layout) {
      this.layout = layout;
   }

   public CommandSuggestionOverlay.Layout getLayout() {
      return layout;
   }

   public void updateAnimations() {
      long now = System.nanoTime();
      if (lastAnimationNanos == 0L) {
         lastAnimationNanos = now;
         return;
      }

      float deltaSeconds = Math.min((now - lastAnimationNanos) / 1_000_000_000.0f, 0.05f);
      lastAnimationNanos = now;
      float revealStep = 1.0f - (float)Math.exp(-deltaSeconds * 18.0f);
      float selectionStep = 1.0f - (float)Math.exp(-deltaSeconds * 24.0f);
      revealProgress += (1.0f - revealProgress) * revealStep;
      animatedSelection += (selectionIndex - animatedSelection) * selectionStep;
      if (Math.abs(1.0f - revealProgress) < 0.001f) {
         revealProgress = 1.0f;
      }
      if (Math.abs(selectionIndex - animatedSelection) < 0.001f) {
         animatedSelection = selectionIndex;
      }
   }

   public float getRevealProgress() {
      return revealProgress;
   }

   public float getAnimatedSelection() {
      return animatedSelection;
   }

   public long getContentAgeMillis() {
      return contentChangedNanos == 0L ? Long.MAX_VALUE : (System.nanoTime() - contentChangedNanos) / 1_000_000L;
   }

   public void move(int delta) {
      if (entries.isEmpty()) {
         return;
      }
      int size = entries.size();
      selectionIndex = ((selectionIndex + delta) % size + size) % size;
      ensureVisible();
   }

   public void setSelectionIndex(int index) {
      if (index < 0 || index >= entries.size()) {
         return;
      }
      selectionIndex = index;
      ensureVisible();
   }

   public void scroll(int delta) {
      int visibleCapacity = visibleCapacity();
      if (entries.size() <= visibleCapacity) {
         return;
      }
      int max = entries.size() - visibleCapacity;
      scrollOffset = Math.max(0, Math.min(max, scrollOffset + delta));
   }

   private void ensureVisible() {
      int visibleCapacity = visibleCapacity();
      if (selectionIndex < scrollOffset) {
         scrollOffset = selectionIndex;
      } else if (selectionIndex >= scrollOffset + visibleCapacity) {
         scrollOffset = selectionIndex - visibleCapacity + 1;
      }
   }

   private int visibleCapacity() {
      return layout == null ? MAX_VISIBLE : Math.max(1, layout.visibleCount());
   }

   public CommandSuggestions.SuggestionEntry getSelectedEntry() {
      if (entries.isEmpty()) {
         return null;
      }
      int index = Math.max(0, Math.min(entries.size() - 1, selectionIndex));
      return entries.get(index);
   }
}
