package com.cfbenchmarks.obsi.adapter.out.source;

import com.cfbenchmarks.obsi.application.port.out.SnapshotSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LocalFileSnapshotSource implements SnapshotSource {
    @Override
    public InputStream open(String location) throws IOException {
        Path path = Path.of(location);
        if (!Files.isRegularFile(path)) {
            throw new IOException("Snapshot file does not exist or is not a regular file: " + location);
        }
        return Files.newInputStream(path);
    }
}
