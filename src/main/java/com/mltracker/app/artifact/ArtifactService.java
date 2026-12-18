package com.mltracker.app.artifact;

import com.mltracker.app.artifact.storage.ArtifactStorage;
import com.mltracker.app.run.Run;
import com.mltracker.app.run.RunApi;

import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

@Service
public class ArtifactService implements ArtifactApi {

    private static final Logger log =
            LoggerFactory.getLogger(ArtifactService.class);

    private static final long MAX_FILE_SIZE =
            100L * 1024 * 1024;

    private final ArtifactRepository repository;
    private final ArtifactStorage storage;
    private final RunApi runApi;

    public ArtifactService(
            ArtifactRepository repository,
            ArtifactStorage storage,
            RunApi runApi
    ) {
        this.repository = repository;
        this.storage = storage;
        this.runApi = runApi;
    }

    @Transactional
    public Artifact upload(
            long userId,
            long runId,
            MultipartFile file
    ) {
        validateFile(file);

        String fileName = validateFileName(
                file.getOriginalFilename()
        );

        Run run = runApi.lockRun(userId, runId);

        if (run.status().isTerminal()) {
            throw new ArtifactConflictException(
                    "Cannot upload artifacts to a finished run"
            );
        }

        if (repository.findByName(runId, fileName).isPresent()) {
            throw new ArtifactConflictException(
                    "Artifact with this name already exists"
            );
        }

        UUID artifactId = UUID.randomUUID();

        long size;

        try (var input = file.getInputStream()) {
            size = storage.save(artifactId, input);

            registerRollbackCleanup(artifactId);

        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Cannot read uploaded file",
                    exception
            );
        }

        if (size != file.getSize()) {
            throw new IllegalStateException(
                    "Uploaded file size mismatch"
            );
        }

        repository.insert(
                artifactId,
                runId,
                fileName,
                size
        );

        return repository.findById(runId, artifactId)
                .orElseThrow(ArtifactNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Artifact> getArtifacts(
            long userId,
            long runId
    ) {
        runApi.requireAccess(userId, runId);

        return repository.findAllByRunId(runId);
    }

    @Override
    @Transactional(readOnly = true)
    public Artifact getArtifact(
            long userId,
            long runId,
            UUID artifactId
    ) {
        runApi.requireAccess(userId, runId);

        return repository.findById(runId, artifactId)
                .orElseThrow(ArtifactNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Download download(
            long userId,
            long runId,
            UUID artifactId
    ) {
        Artifact artifact = getArtifact(
                userId,
                runId,
                artifactId
        );

        Resource resource = storage.load(artifact.id());

        return new Download(artifact, resource);
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "File cannot be empty"
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(
                    "File size exceeds the allowed limit"
            );
        }
    }

    private String validateFileName(String fileName) {
        if (fileName == null
                || fileName.isBlank()
                || fileName.length() > 255
                || fileName.equals(".")
                || fileName.equals("..")
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.chars().anyMatch(Character::isISOControl)) {

            throw new IllegalArgumentException(
                    "Invalid file name"
            );
        }

        return fileName;
    }

    private void registerRollbackCleanup(UUID artifactId) {
        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(int status) {
                                if (status == STATUS_ROLLED_BACK) {
                                    try {
                                        storage.delete(artifactId);
                                    } catch (RuntimeException exception) {
                                        log.error(
                                                "Cannot clean up artifact {}",
                                                artifactId,
                                                exception
                                        );
                                    }
                                }
                            }
                        }
                );
    }

    public record Download(
            Artifact artifact,
            Resource resource
    ) {
    }
}