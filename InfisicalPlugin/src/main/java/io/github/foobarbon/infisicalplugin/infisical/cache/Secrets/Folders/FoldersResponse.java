package io.github.foobarbon.infisicalplugin.infisical.cache.Secrets.Folders;

import java.util.List;

public record FoldersResponse(List<FolderEntry> folders) {

    public record FolderEntry(String id, String name) {
    }
}
