package com.codesearch.service;

import com.codesearch.model.CodeNode;
import com.codesearch.model.CallRelation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class GitScannerService {

    @Value("${codesearch.git.repos-path}")
    private String reposPath;

    private final AstParserService astParserService;
    private final Neo4jService neo4jService;
    private final EmbeddingService embeddingService;

    public String cloneRepository(String repoUrl, String branch) {
        String repoName = extractRepoName(repoUrl);
        Path localPath = Paths.get(reposPath, repoName);

        try {
            if (Files.exists(localPath)) {
                log.info("Repository already exists, pulling latest changes: {}", repoName);
                try (Git git = Git.open(localPath.toFile())) {
                    git.pull().call();
                }
            } else {
                log.info("Cloning repository: {} to {}", repoUrl, localPath);
                Files.createDirectories(localPath.getParent());
                Git.cloneRepository()
                        .setURI(repoUrl)
                        .setDirectory(localPath.toFile())
                        .setBranch(branch != null ? branch : "main")
                        .call()
                        .close();
            }
        } catch (GitAPIException | IOException e) {
            log.error("Failed to clone/pull repository: {}", repoUrl, e);
            throw new RuntimeException("Failed to clone repository: " + e.getMessage(), e);
        }

        return localPath.toString();
    }

    public void scanRepository(String repoUrl, String branch) {
        String localPath = cloneRepository(repoUrl, branch);
        String repoName = extractRepoName(repoUrl);

        List<CodeNode> allNodes = new ArrayList<>();
        List<CallRelation> allRelations = new ArrayList<>();

        try {
            List<Path> javaFiles = findJavaFiles(localPath);
            log.info("Found {} Java files in repository: {}", javaFiles.size(), repoName);

            for (Path javaFile : javaFiles) {
                String relativePath = Paths.get(localPath).relativize(javaFile).toString();
                String sourceCode = Files.readString(javaFile);

                var parseResult = astParserService.parseJavaFile(sourceCode, relativePath, repoName, localPath);
                allNodes.addAll(parseResult.nodes());
                allRelations.addAll(parseResult.relations());
            }

            log.info("Parsed {} nodes and {} relations", allNodes.size(), allRelations.size());

            neo4jService.saveNodes(allNodes);
            neo4jService.saveRelations(allRelations);

            triggerVectorIndexing(repoName);

        } catch (IOException e) {
            log.error("Failed to scan repository: {}", repoUrl, e);
            throw new RuntimeException("Failed to scan repository: " + e.getMessage(), e);
        }
    }

    private List<Path> findJavaFiles(String directoryPath) throws IOException {
        List<Path> javaFiles = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(Paths.get(directoryPath))) {
            paths.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.toString().contains("/target/"))
                    .filter(p -> !p.toString().contains("/build/"))
                    .forEach(javaFiles::add);
        }
        return javaFiles;
    }

    private String extractRepoName(String repoUrl) {
        String name = repoUrl.substring(repoUrl.lastIndexOf('/') + 1);
        if (name.endsWith(".git")) {
            name = name.substring(0, name.length() - 4);
        }
        return name;
    }

    private void triggerVectorIndexing(String repository) {
        try {
            embeddingService.triggerIndexing(repository);
        } catch (Exception e) {
            log.warn("Failed to trigger vector indexing for repository: {}", repository, e);
        }
    }
}
