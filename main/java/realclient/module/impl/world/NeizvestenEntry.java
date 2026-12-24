package realclient.module.impl.world;

import java.nio.file.Path;

public record NeizvestenEntry(
    Path file, String relativePath, String name, String author, String description, boolean shared, String format, long size, long modified
) {
    public String displayName() {
        return this.name != null && !this.name.isBlank() ? this.name : this.file.getFileName().toString();
    }

    public String displayAuthor() {
        return this.author != null && !this.author.isBlank() ? this.author : "неизвестен";
    }
}
