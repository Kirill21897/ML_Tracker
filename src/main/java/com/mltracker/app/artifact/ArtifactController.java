package com.mltracker.app.artifact;

import com.mltracker.app.run.RunNotFoundException;
import com.mltracker.app.user.UserApi;

import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/runs/{id}/artifacts")
public class ArtifactController {

    private final ArtifactService artifactService;
    private final UserApi userApi;

    public ArtifactController(
            ArtifactService artifactService,
            UserApi userApi
    ) {
        this.artifactService = artifactService;
        this.userApi = userApi;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Artifact upload(
            @PathVariable("id") long runId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        return artifactService.upload(
                currentUserId(authentication),
                runId,
                file
        );
    }

    @GetMapping
    public List<Artifact> getArtifacts(
            @PathVariable("id") long runId,
            Authentication authentication
    ) {
        return artifactService.getArtifacts(
                currentUserId(authentication),
                runId
        );
    }

    @GetMapping("/{artifactId}")
    public Artifact getArtifact(
            @PathVariable("id") long runId,
            @PathVariable("artifactId") UUID artifactId,
            Authentication authentication
    ) {
        return artifactService.getArtifact(
                currentUserId(authentication),
                runId,
                artifactId
        );
    }

    @GetMapping("/{artifactId}/download")
    public ResponseEntity<Resource> download(
            @PathVariable("id") long runId,
            @PathVariable("artifactId") UUID artifactId,
            Authentication authentication
    ) {
        var result = artifactService.download(
                currentUserId(authentication),
                runId,
                artifactId
        );

        String contentDisposition = ContentDisposition
                .attachment()
                .filename(
                        result.artifact().fileName(),
                        StandardCharsets.UTF_8
                )
                .build()
                .toString();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(result.artifact().sizeBytes())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        contentDisposition
                )
                .body(result.resource());
    }

    private long currentUserId(Authentication authentication) {
        return userApi.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED
                ))
                .id();
    }

    @ExceptionHandler({
            RunNotFoundException.class,
            ArtifactNotFoundException.class
    })
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleNotFound(
            RuntimeException exception
    ) {
        return Map.of("error", "Resource not found");
    }

    @ExceptionHandler(ArtifactConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleConflict(
            ArtifactConflictException exception
    ) {
        return Map.of("error", exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBadRequest(
            IllegalArgumentException exception
    ) {
        return Map.of("error", exception.getMessage());
    }
}