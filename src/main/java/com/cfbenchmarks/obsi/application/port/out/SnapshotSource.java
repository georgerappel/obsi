package com.cfbenchmarks.obsi.application.port.out;

import java.io.IOException;
import java.io.InputStream;

/**
 * Outbound port for loading raw snapshot payloads from an external source
 * (local filesystem today; extensible to S3, HTTP, or object storage).
 */
public interface SnapshotSource {
    InputStream open(String location) throws IOException;
}
