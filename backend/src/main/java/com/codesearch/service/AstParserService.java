package com.codesearch.service;

import com.codesearch.model.CallRelation;
import com.codesearch.model.CodeNode;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.visitor.VoidVisitorAdapter;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JavaParserTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AstParserService {

    private static final Pattern LAMBDA_PATTERN = Pattern.compile("\\$Lambda\\$\\d+/\\d+");

    private final Map<String, JavaParser> parserCache = new ConcurrentHashMap<>();

    private JavaParser getParser(String repoPath) {
        return parserCache.computeIfAbsent(repoPath, path -> {
            CombinedTypeSolver typeSolver = new CombinedTypeSolver();
            typeSolver.add(new ReflectionTypeSolver(false));
            try {
                Path srcPath = Paths.get(path, "src", "main", "java");
                if (srcPath.toFile().exists()) {
                    typeSolver.add(new JavaParserTypeSolver(srcPath.toFile()));
                }
            } catch (Exception ignored) {}
            JavaSymbolSolver symbolSolver = new JavaSymbolSolver(typeSolver);
            ParserConfiguration config = new ParserConfiguration()
                    .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21)
                    .setStoreTokens(true)
                    .setSymbolResolver(symbolSolver);
            return new JavaParser(config);
        });
    }

    public ParseResult parseJavaFile(String sourceCode, String filePath, String repository) {
        return parseJavaFile(sourceCode, filePath, repository, null);
    }

    public ParseResult parseJavaFile(String sourceCode, String filePath, String repository, String repoPath) {
        List<CodeNode> nodes = new ArrayList<>();
        List<CallRelation> relations = new ArrayList<>();

        try {
            JavaParser parser = repoPath != null ? getParser(repoPath) : createFallbackParser();
            ParseResult<CompilationUnit> parseResult = parser.parse(sourceCode);

            if (parseResult.isSuccessful() && parseResult.getResult().isPresent()) {
                CompilationUnit cu = parseResult.getResult().get();
                String packageName = cu.getPackageDeclaration()
                        .map(pd -> pd.getNameAsString())
                        .orElse("");

                Set<String> imports = cu.getImports().stream()
                        .map(imp -> imp.getNameAsString())
                        .collect(Collectors.toSet());

                EnhancedClassVisitor visitor = new EnhancedClassVisitor(
                        nodes, relations, filePath, repository, packageName, imports
                );
                cu.accept(visitor, null);
            } else {
                log.warn("Failed to parse file {} with full parser, using fallback method: {}",
                        filePath, parseResult.getProblems());
                parseWithFallback(sourceCode, filePath, repository, nodes, relations);
            }

        } catch (Exception e) {
            log.error("Error parsing file: {}", filePath, e);
            parseWithFallback(sourceCode, filePath, repository, nodes, relations);
        }

        return new ParseResult(nodes, relations);
    }

    private JavaParser createFallbackParser() {
        ParserConfiguration config = new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21)
                .setStoreTokens(true);
        return new JavaParser(config);
    }

    private void parseWithFallback(String sourceCode, String filePath, String repository,
                                   List<CodeNode> nodes, List<CallRelation> relations) {
        try {
            Pattern classPattern = Pattern.compile(
                    "(public|private|protected)?\\s*(abstract|final|sealed|non-sealed)?\\s*" +
                            "(class|interface|enum|record)\\s+(\\w+)");
            Pattern methodPattern = Pattern.compile(
                    "(public|private|protected)?\\s*(static|final|synchronized|default|native)?\\s*" +
                            "[\\w<>\\[\\]?,\\s]+\\s+(\\w+)\\s*\\(([^)]*)\\)");
            Pattern callPattern = Pattern.compile("(\\w+)\\s*\\(");

            String packageName = extractPackage(sourceCode);
            String currentClassId = null;
            String currentClassName = null;

            Matcher classMatcher = classPattern.matcher(sourceCode);
            while (classMatcher.find()) {
                String typeKeyword = classMatcher.group(3);
                String className = classMatcher.group(4);
                String nodeType = switch (typeKeyword) {
                    case "interface" -> "INTERFACE";
                    case "enum" -> "ENUM";
                    case "record" -> "RECORD";
                    default -> "CLASS";
                };

                currentClassId = UUID.randomUUID().toString();
                currentClassName = className;
                String qualifiedName = packageName.isEmpty()
                        ? className
                        : packageName + "." + className;

                CodeNode classNode = CodeNode.builder()
                        .id(currentClassId)
                        .name(className)
                        .qualifiedName(qualifiedName)
                        .type(nodeType)
                        .filePath(filePath)
                        .startLine(getLineNumber(sourceCode, classMatcher.start()))
                        .endLine(0)
                        .sourceCode("")
                        .language("JAVA")
                        .repository(repository)
                        .build();
                nodes.add(classNode);
            }

            if (currentClassName != null) {
                Matcher methodMatcher = methodPattern.matcher(sourceCode);
                while (methodMatcher.find()) {
                    String methodName = methodMatcher.group(3);
                    if (methodName.equals(currentClassName)) continue;

                    String methodId = UUID.randomUUID().toString();
                    String qualifiedName = packageName.isEmpty()
                            ? currentClassName + "." + methodName
                            : packageName + "." + currentClassName + "." + methodName;

                    CodeNode methodNode = CodeNode.builder()
                            .id(methodId)
                            .name(methodName)
                            .qualifiedName(qualifiedName)
                            .type("METHOD")
                            .filePath(filePath)
                            .startLine(getLineNumber(sourceCode, methodMatcher.start()))
                            .endLine(0)
                            .sourceCode("")
                            .language("JAVA")
                            .repository(repository)
                            .build();
                    nodes.add(methodNode);

                    if (currentClassId != null) {
                        relations.add(CallRelation.builder()
                                .callerId(currentClassId)
                                .calleeId(methodId)
                                .calleeName(qualifiedName)
                                .callType("CONTAINS")
                                .filePath(filePath)
                                .lineNumber(getLineNumber(sourceCode, methodMatcher.start()))
                                .build());
                    }

                    int methodStart = methodMatcher.start();
                    int nextMethodStart = findNextMethodStart(sourceCode, methodStart);
                    String methodBody = sourceCode.substring(methodStart, nextMethodStart);

                    Set<String> seenCalls = new HashSet<>();
                    Matcher callMatcher = callPattern.matcher(methodBody);
                    while (callMatcher.find()) {
                        String calleeName = callMatcher.group(1);
                        String callKey = methodId + "|" + calleeName + "|" + getLineNumber(sourceCode, methodStart + callMatcher.start());
                        if (!seenCalls.contains(callKey) && !calleeName.equals("if") && !calleeName.equals("for")
                                && !calleeName.equals("while") && !calleeName.equals("switch") && !calleeName.equals("return")) {
                            seenCalls.add(callKey);
                            relations.add(CallRelation.builder()
                                    .callerId(methodId)
                                    .calleeId(calleeName)
                                    .callType("CALLS")
                                    .filePath(filePath)
                                    .lineNumber(getLineNumber(sourceCode, methodStart + callMatcher.start()))
                                    .build());
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.error("Fallback parsing also failed for {}", filePath, e);
        }
    }

    private int findNextMethodStart(String source, int fromIndex) {
        Pattern nextPattern = Pattern.compile(
                "(public|private|protected)\\s+(static\\s+)?[\\w<>\\[\\]?,\\s]+\\s+\\w+\\s*\\(");
        Matcher m = nextPattern.matcher(source);
        if (m.find(fromIndex + 1)) {
            return m.start();
        }
        return source.length();
    }

    private String extractPackage(String sourceCode) {
        Pattern p = Pattern.compile("package\\s+([\\w.]+)\\s*;");
        Matcher m = p.matcher(sourceCode);
        return m.find() ? m.group(1) : "";
    }

    private int getLineNumber(String source, int charIndex) {
        return (int) source.substring(0, charIndex).chars().filter(c -> c == '\n').count() + 1;
    }

    private static class EnhancedClassVisitor extends VoidVisitorAdapter<Void> {
        private final List<CodeNode> nodes;
        private final List<CallRelation> relations;
        private final String filePath;
        private final String repository;
        private final String packageName;
        private final Set<String> imports;

        private String currentClassId;
        private String currentClassName;
        private String currentMethodId;
        private String currentMethodName;
        private final Map<String, String> variableTypes = new HashMap<>();

        EnhancedClassVisitor(List<CodeNode> nodes, List<CallRelation> relations,
                             String filePath, String repository, String packageName, Set<String> imports) {
            this.nodes = nodes;
            this.relations = relations;
            this.filePath = filePath;
            this.repository = repository;
            this.packageName = packageName;
            this.imports = imports;
        }

        @Override
        public void visit(ClassOrInterfaceDeclaration n, Void arg) {
            String prevClassId = currentClassId;
            String prevClassName = currentClassName;

            currentClassId = UUID.randomUUID().toString();
            currentClassName = n.getNameAsString();
            String qualifiedName = buildQualifiedName(currentClassName);
            String nodeType = n.isInterface() ? "INTERFACE" :
                    n.isSealed() ? "SEALED_CLASS" :
                            n.isRecord() ? "RECORD" : "CLASS";

            CodeNode classNode = CodeNode.builder()
                    .id(currentClassId)
                    .name(currentClassName)
                    .qualifiedName(qualifiedName)
                    .type(nodeType)
                    .filePath(filePath)
                    .startLine(n.getRange().map(r -> r.begin.line).orElse(0))
                    .endLine(n.getRange().map(r -> r.end.line).orElse(0))
                    .sourceCode(n.toString())
                    .language("JAVA")
                    .repository(repository)
                    .build();
            nodes.add(classNode);

            for (ClassOrInterfaceType extended : n.getExtendedTypes()) {
                String superQName = resolveQualifiedName(extended.getNameAsString());
                String superNodeId = UUID.randomUUID().toString();
                CodeNode superNode = CodeNode.builder()
                        .id(superNodeId)
                        .name(extended.getNameAsString())
                        .qualifiedName(superQName)
                        .type("CLASS")
                        .filePath(filePath)
                        .repository(repository)
                        .build();
                nodes.add(superNode);
                relations.add(CallRelation.builder()
                        .callerId(currentClassId)
                        .calleeId(superNodeId)
                        .calleeName(superQName)
                        .callType("EXTENDS")
                        .filePath(filePath)
                        .build());
            }

            for (ClassOrInterfaceType implemented : n.getImplementedTypes()) {
                String ifaceQName = resolveQualifiedName(implemented.getNameAsString());
                String ifaceNodeId = UUID.randomUUID().toString();
                CodeNode ifaceNode = CodeNode.builder()
                        .id(ifaceNodeId)
                        .name(implemented.getNameAsString())
                        .qualifiedName(ifaceQName)
                        .type("INTERFACE")
                        .filePath(filePath)
                        .repository(repository)
                        .build();
                nodes.add(ifaceNode);
                relations.add(CallRelation.builder()
                        .callerId(currentClassId)
                        .calleeId(ifaceNodeId)
                        .calleeName(ifaceQName)
                        .callType("IMPLEMENTS")
                        .filePath(filePath)
                        .build());
            }

            super.visit(n, arg);

            currentClassId = prevClassId;
            currentClassName = prevClassName;
        }

        @Override
        public void visit(EnumDeclaration n, Void arg) {
            String prevClassId = currentClassId;
            String prevClassName = currentClassName;

            currentClassId = UUID.randomUUID().toString();
            currentClassName = n.getNameAsString();
            String qualifiedName = buildQualifiedName(currentClassName);

            CodeNode enumNode = CodeNode.builder()
                    .id(currentClassId)
                    .name(currentClassName)
                    .qualifiedName(qualifiedName)
                    .type("ENUM")
                    .filePath(filePath)
                    .startLine(n.getRange().map(r -> r.begin.line).orElse(0))
                    .endLine(n.getRange().map(r -> r.end.line).orElse(0))
                    .sourceCode(n.toString())
                    .language("JAVA")
                    .repository(repository)
                    .build();
            nodes.add(enumNode);

            super.visit(n, arg);

            currentClassId = prevClassId;
            currentClassName = prevClassName;
        }

        @Override
        public void visit(RecordDeclaration n, Void arg) {
            String prevClassId = currentClassId;
            String prevClassName = currentClassName;

            currentClassId = UUID.randomUUID().toString();
            currentClassName = n.getNameAsString();
            String qualifiedName = buildQualifiedName(currentClassName);

            CodeNode recordNode = CodeNode.builder()
                    .id(currentClassId)
                    .name(currentClassName)
                    .qualifiedName(qualifiedName)
                    .type("RECORD")
                    .filePath(filePath)
                    .startLine(n.getRange().map(r -> r.begin.line).orElse(0))
                    .endLine(n.getRange().map(r -> r.end.line).orElse(0))
                    .sourceCode(n.toString())
                    .language("JAVA")
                    .repository(repository)
                    .build();
            nodes.add(recordNode);

            super.visit(n, arg);

            currentClassId = prevClassId;
            currentClassName = prevClassName;
        }

        @Override
        public void visit(FieldDeclaration n, Void arg) {
            String typeName = n.getCommonType().asString();
            for (VariableDeclarator var : n.getVariables()) {
                variableTypes.put(var.getNameAsString(), typeName);
            }
            super.visit(n, arg);
        }

        @Override
        public void visit(MethodDeclaration n, Void arg) {
            String prevMethodId = currentMethodId;
            String prevMethodName = currentMethodName;

            currentMethodId = UUID.randomUUID().toString();
            currentMethodName = n.getNameAsString();
            String methodQName = buildMethodQualifiedName(currentMethodName);

            CodeNode methodNode = CodeNode.builder()
                    .id(currentMethodId)
                    .name(currentMethodName)
                    .qualifiedName(methodQName)
                    .type("METHOD")
                    .filePath(filePath)
                    .startLine(n.getRange().map(r -> r.begin.line).orElse(0))
                    .endLine(n.getRange().map(r -> r.end.line).orElse(0))
                    .sourceCode(n.toString())
                    .language("JAVA")
                    .repository(repository)
                    .build();
            nodes.add(methodNode);

            if (currentClassId != null) {
                relations.add(CallRelation.builder()
                        .callerId(currentClassId)
                        .calleeId(currentMethodId)
                        .calleeName(methodQName)
                        .callType("CONTAINS")
                        .filePath(filePath)
                        .lineNumber(n.getRange().map(r -> r.begin.line).orElse(0))
                        .build());
            }

            n.getBody().ifPresent(body -> {
                body.findAll(VariableDeclarationExpr.class).forEach(vde -> {
                    String typeName = vde.getCommonType().asString();
                    for (VariableDeclarator var : vde.getVariables()) {
                        variableTypes.put(var.getNameAsString(), typeName);
                    }
                });
            });

            super.visit(n, arg);

            currentMethodId = prevMethodId;
            currentMethodName = prevMethodName;
        }

        @Override
        public void visit(ConstructorDeclaration n, Void arg) {
            String prevMethodId = currentMethodId;
            String prevMethodName = currentMethodName;

            currentMethodId = UUID.randomUUID().toString();
            currentMethodName = n.getNameAsString();
            String methodQName = buildMethodQualifiedName(currentMethodName);

            CodeNode ctorNode = CodeNode.builder()
                    .id(currentMethodId)
                    .name(currentMethodName)
                    .qualifiedName(methodQName)
                    .type("CONSTRUCTOR")
                    .filePath(filePath)
                    .startLine(n.getRange().map(r -> r.begin.line).orElse(0))
                    .endLine(n.getRange().map(r -> r.end.line).orElse(0))
                    .sourceCode(n.toString())
                    .language("JAVA")
                    .repository(repository)
                    .build();
            nodes.add(ctorNode);

            if (currentClassId != null) {
                relations.add(CallRelation.builder()
                        .callerId(currentClassId)
                        .calleeId(currentMethodId)
                        .calleeName(methodQName)
                        .callType("CONTAINS")
                        .filePath(filePath)
                        .lineNumber(n.getRange().map(r -> r.begin.line).orElse(0))
                        .build());
            }

            super.visit(n, arg);

            currentMethodId = prevMethodId;
            currentMethodName = prevMethodName;
        }

        @Override
        public void visit(MethodCallExpr call, Void arg) {
            if (currentMethodId != null) {
                String calleeName = call.getNameAsString();
                String calleeQName = resolveMethodQualifiedName(call);
                String callKey = currentMethodId + "|" + (calleeQName != null ? calleeQName : calleeName)
                        + "|" + call.getRange().map(r -> r.begin.line).orElse(0);

                if (!isDuplicateCall(callKey)) {
                    String resolvedCalleeId = calleeQName != null ? calleeQName : calleeName;
                    relations.add(CallRelation.builder()
                            .callerId(currentMethodId)
                            .callerName(buildMethodQualifiedName(currentMethodName))
                            .calleeId(resolvedCalleeId)
                            .calleeName(calleeQName != null ? calleeQName : calleeName)
                            .callType("CALLS")
                            .filePath(filePath)
                            .lineNumber(call.getRange().map(r -> r.begin.line).orElse(0))
                            .build());
                }
            }
            super.visit(call, arg);
        }

        @Override
        public void visit(ObjectCreationExpr creation, Void arg) {
            if (currentMethodId != null && creation.getType() != null) {
                String typeName = creation.getType().getNameAsString();
                String typeQName = resolveQualifiedName(typeName);
                relations.add(CallRelation.builder()
                        .callerId(currentMethodId)
                        .calleeId(typeQName)
                        .calleeName(typeQName)
                        .callType("INSTANTIATES")
                        .filePath(filePath)
                        .lineNumber(creation.getRange().map(r -> r.begin.line).orElse(0))
                        .build());
            }
            super.visit(creation, arg);
        }

        private String resolveMethodQualifiedName(MethodCallExpr call) {
            try {
                ResolvedMethodDeclaration resolved = call.resolve();
                String className = "";
                try {
                    ResolvedReferenceTypeDeclaration declaringType = resolved.declaringType();
                    className = declaringType.getQualifiedName();
                } catch (Exception ignored) {}

                String signature = className.isEmpty()
                        ? resolved.getName()
                        : className + "." + resolved.getName();

                Matcher m = LAMBDA_PATTERN.matcher(signature);
                if (m.find()) {
                    return null;
                }
                return signature;
            } catch (UnsolvedSymbolException e) {
                String simpleName = call.getNameAsString();
                Optional<Expression> scope = call.getScope();
                if (scope.isPresent()) {
                    Expression scopeExpr = scope.get();
                    if (scopeExpr instanceof NameExpr nameExpr) {
                        String varName = nameExpr.getNameAsString();
                        String typeName = variableTypes.get(varName);
                        if (typeName != null) {
                            String typeQName = resolveQualifiedName(typeName);
                            return typeQName + "." + simpleName;
                        }
                    } else if (scopeExpr instanceof ThisExpr) {
                        return buildMethodQualifiedName(simpleName);
                    } else if (scopeExpr instanceof SuperExpr) {
                        return packageName + ".super." + simpleName;
                    } else if (scopeExpr instanceof FieldAccessExpr fieldExpr) {
                        String fieldName = fieldExpr.getNameAsString();
                        String typeName = variableTypes.get(fieldName);
                        if (typeName != null) {
                            String typeQName = resolveQualifiedName(typeName);
                            return typeQName + "." + simpleName;
                        }
                    }
                }
                return buildMethodQualifiedName(simpleName);
            } catch (Exception e) {
                return null;
            }
        }

        private String resolveQualifiedName(String simpleName) {
            for (String imp : imports) {
                if (imp.endsWith("." + simpleName)) {
                    return imp;
                }
                if (imp.endsWith(".*")) {
                    String pkg = imp.substring(0, imp.length() - 2);
                    return pkg + "." + simpleName;
                }
            }
            if (packageName.isEmpty()) {
                return simpleName;
            }
            return packageName + "." + simpleName;
        }

        private String buildQualifiedName(String className) {
            return packageName.isEmpty() ? className : packageName + "." + className;
        }

        private String buildMethodQualifiedName(String methodName) {
            if (currentClassName == null) {
                return packageName.isEmpty() ? methodName : packageName + "." + methodName;
            }
            return packageName.isEmpty()
                    ? currentClassName + "." + methodName
                    : packageName + "." + currentClassName + "." + methodName;
        }

        private final Set<String> seenCallKeys = new HashSet<>();

        private boolean isDuplicateCall(String callKey) {
            return !seenCallKeys.add(callKey);
        }
    }

    public record ParseResult(List<CodeNode> nodes, List<CallRelation> relations) {}
}
