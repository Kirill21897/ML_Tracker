package com.mltracker.app.artifact.storage;

import org.springframework.core.io.Resource;

import java.io.InputStream;
import java.util.UUID;

public interface ArtifactStorage {

    long save(UUID id, InputStream input);

    Resource load(UUID id);

    void delete(UUID id);
}