package com.cfbenchmarks.obsi.application.port.out;

import com.cfbenchmarks.obsi.domain.model.SnapshotInput;

import java.io.InputStream;

public interface SnapshotParser {
    SnapshotInput parse(InputStream payload);
}
