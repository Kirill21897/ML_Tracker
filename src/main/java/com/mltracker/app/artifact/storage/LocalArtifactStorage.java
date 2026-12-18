package com.mltracker.app.artifact.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;

import java.util.UUID;

@Component
public class LocalArtifactStorage implements ArtifactStorage {

    private final Path rootDirectory;

    public LocalArtifactStorage(
            @Value("${mltracker.artifacts.directory:./data/artifacts}")
            String directory
    ) {
        this.rootDirectory = Path.of(directory)
                .toAbsolutePath()
                .normalize();

        try {
            Files.createDirectories(rootDirectory);
        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Cannot initialize artifact storage",
                    exception
            );
        }
    }

    @Override
    public long save(UUID id, InputStream input) {
        try {
            Path temporaryFile = Files.createTempFile(
                    rootDirectory,
                    "upload-",
                    ".tmp"
            );

            try {
                long size = Files.copy(
                        input,
                        temporaryFile,
                        StandardCopyOption.REPLACE_EXISTING
                );

                Files.move(
                        temporaryFile,
                        rootDirectory.resolve(id.toString())
                );

                return size;

            } finally {
                Files.deleteIfExists(temporaryFile);
            }

        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Cannot save artifact",
                    exception
            );
        }
    }

    @Override
    public Resource load(UUID id) {
        Path path = rootDirectory.resolve(id.toString());

        if (!Files.isRegularFile(
                path,
                LinkOption.NOFOLLOW_LINKS
        )) {
            throw new IllegalStateException(
                    "Artifact file is missing"
            );
        }

        return new FileSystemResource(path);
    }

    @Override
    public void delete(UUID id) {
        try {
            Files.deleteIfExists(
                    rootDirectory.resolve(id.toString())
            );
        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Cannot delete artifact",
                    exception
            );
        }
    }
}