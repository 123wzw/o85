package com.codesearch.service;

import com.codesearch.model.CallRelation;
import com.codesearch.model.CodeNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Record;
import org.neo4j.driver.Result;
import org.neo4j.driver.Session;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Relationship;
import org.springframework.stereotype.Service;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class Neo4jService {

    private final Driver driver;

    public void saveNodes(List<CodeNode> nodes) {
        try (Session session = driver.session()) {
            for (CodeNode node : nodes) {
                String nodeId = node.getId() != null ? node.getId() : UUID.randomUUID().toString();

                session.run(
                        "MERGE (n:CodeNode {qualifiedName: $qualifiedName}) " +
                                "SET n.id = $id, n.name = $name, " +
                                "n.type = $type, n.filePath = $filePath, " +
                                "n.startLine = $startLine, n.endLine = $endLine, " +
                                "n.sourceCode = $sourceCode, n.language = $language, " +
                                "n.repository = $repository",
                        Map.of(
                                "id", nodeId,
                                "name", node.getName() != null ? node.getName() : "",
                                "qualifiedName", node.getQualifiedName() != null ? node.getQualifiedName() : nodeId,
                                "type", node.getType() != null ? node.getType() : "UNKNOWN",
                                "filePath", node.getFilePath() != null ? node.getFilePath() : "",
                                "startLine", node.getStartLine() != null ? node.getStartLine() : 0,
                                "endLine", node.getEndLine() != null ? node.getEndLine() : 0,
                                "sourceCode", node.getSourceCode() != null ? node.getSourceCode() : "",
                                "language", node.getLanguage() != null ? node.getLanguage() : "UNKNOWN",
                                "repository", node.getRepository() != null ? node.getRepository() : ""
                        )
                );

                String label = switch (node.getType() != null ? node.getType() : "") {
                    case "CLASS", "SEALED_CLASS" -> "Class";
                    case "INTERFACE" -> "Interface";
                    case "METHOD" -> "Method";
                    case "CONSTRUCTOR" -> "Constructor";
                    case "ENUM" -> "Enum";
                    case "RECORD" -> "Record";
                    default -> "CodeElement";
                };

                session.run(
                        "MATCH (n:CodeNode {qualifiedName: $qualifiedName}) SET n:" + label,
                        Map.of("qualifiedName", node.getQualifiedName() != null ? node.getQualifiedName() : nodeId)
                );
            }
        }
        log.info("Saved {} nodes to Neo4j", nodes.size());
    }

    public void saveRelations(List<CallRelation> relations) {
        try (Session session = driver.session()) {
            for (CallRelation relation : relations) {
                String callType = relation.getCallType();
                if (callType == null) continue;

                String calleeLookup = relation.getCalleeName() != null ? relation.getCalleeName() : relation.getCalleeId();

                switch (callType) {
                    case "CONTAINS" -> {
                        session.run(
                                "MATCH (a:CodeNode {id: $callerId}) " +
                                        "MATCH (b:CodeNode {id: $calleeId}) " +
                                        "WHERE a IS NOT NULL AND b IS NOT NULL " +
                                        "MERGE (a)-[r:CONTAINS {filePath: $filePath, lineNumber: $lineNumber}]->(b)",
                                Map.of(
                                        "callerId", relation.getCallerId(),
                                        "calleeId", relation.getCalleeId(),
                                        "filePath", relation.getFilePath() != null ? relation.getFilePath() : "",
                                        "lineNumber", relation.getLineNumber() != null ? relation.getLineNumber() : 0
                                )
                        );
                    }
                    case "CALLS" -> {
                        session.run(
                                "MATCH (a:CodeNode {id: $callerId}) " +
                                        "WHERE a IS NOT NULL " +
                                        "MERGE (b:CodeNode {qualifiedName: $calleeQName}) " +
                                        "ON CREATE SET b.id = randomUUID(), b.name = $calleeName, b.type = 'METHOD' " +
                                        "MERGE (a)-[r:CALLS {filePath: $filePath, lineNumber: $lineNumber}]->(b)",
                                Map.of(
                                        "callerId", relation.getCallerId(),
                                        "calleeQName", calleeLookup,
                                        "calleeName", relation.getCalleeId(),
                                        "filePath", relation.getFilePath() != null ? relation.getFilePath() : "",
                                        "lineNumber", relation.getLineNumber() != null ? relation.getLineNumber() : 0
                                )
                        );
                    }
                    case "EXTENDS" -> {
                        session.run(
                                "MATCH (a:CodeNode {id: $callerId}) " +
                                        "MATCH (b:CodeNode {qualifiedName: $calleeQName}) " +
                                        "WHERE a IS NOT NULL AND b IS NOT NULL " +
                                        "MERGE (a)-[r:EXTENDS]->(b)",
                                Map.of(
                                        "callerId", relation.getCallerId(),
                                        "calleeQName", calleeLookup
                                )
                        );
                    }
                    case "IMPLEMENTS" -> {
                        session.run(
                                "MATCH (a:CodeNode {id: $callerId}) " +
                                        "MATCH (b:CodeNode {qualifiedName: $calleeQName}) " +
                                        "WHERE a IS NOT NULL AND b IS NOT NULL " +
                                        "MERGE (a)-[r:IMPLEMENTS]->(b)",
                                Map.of(
                                        "callerId", relation.getCallerId(),
                                        "calleeQName", calleeLookup
                                )
                        );
                    }
                    case "INSTANTIATES" -> {
                        session.run(
                                "MATCH (a:CodeNode {id: $callerId}) " +
                                        "WHERE a IS NOT NULL " +
                                        "MERGE (b:CodeNode {qualifiedName: $calleeQName}) " +
                                        "ON CREATE SET b.id = randomUUID(), b.name = $calleeName, b.type = 'CLASS' " +
                                        "MERGE (a)-[r:INSTANTIATES]->(b)",
                                Map.of(
                                        "callerId", relation.getCallerId(),
                                        "calleeQName", calleeLookup,
                                        "calleeName", relation.getCalleeId()
                                )
                        );
                    }
                }
            }
        }
        log.info("Saved {} relations to Neo4j", relations.size());
    }

    public Map<String, Object> searchByKeyword(String keyword) {
        try (Session session = driver.session()) {
            String lowerKeyword = keyword.toLowerCase();

            Result result = session.run(
                    "MATCH (n:CodeNode) " +
                            "WHERE toLower(n.name) CONTAINS $keyword " +
                            "OR toLower(n.qualifiedName) CONTAINS $keyword " +
                            "OR toLower(n.sourceCode) CONTAINS $keyword " +
                            "WITH n, " +
                            "CASE " +
                            "  WHEN toLower(n.name) = $keyword THEN 1.0 " +
                            "  WHEN toLower(n.qualifiedName) = $keyword THEN 0.95 " +
                            "  WHEN toLower(n.name) STARTS WITH $keyword THEN 0.9 " +
                            "  WHEN toLower(n.qualifiedName) STARTS WITH $keyword THEN 0.85 " +
                            "  WHEN toLower(n.name) CONTAINS $keyword THEN 0.8 " +
                            "  WHEN toLower(n.qualifiedName) CONTAINS $keyword THEN 0.7 " +
                            "  ELSE 0.5 " +
                            "END AS score " +
                            "ORDER BY score DESC " +
                            "LIMIT 30 " +
                            "WITH COLLECT({node: n, score: score}) AS matches " +
                            "UNWIND matches AS m " +
                            "WITH m.node AS n, m.score AS score " +
                            "OPTIONAL MATCH path = (n)-[:CALLS|CONTAINS|EXTENDS|IMPLEMENTS*1..2]-(m:CodeNode) " +
                            "WHERE m IS NOT NULL " +
                            "RETURN n, score, relationships(path) as rels, nodes(path) as pathNodes",
                    Map.of("keyword", lowerKeyword)
            );

            return buildGraphDataWithScores(result);
        }
    }

    public Map<String, Object> searchByNodeIds(List<String> nodeIds) {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "MATCH (n:CodeNode) WHERE n.id IN $ids OR n.qualifiedName IN $ids " +
                            "WITH n, 1.0 AS score " +
                            "OPTIONAL MATCH path = (n)-[:CALLS|CONTAINS|EXTENDS|IMPLEMENTS*1..3]-(m:CodeNode) " +
                            "WHERE m IS NOT NULL " +
                            "RETURN n, score, relationships(path) as rels, nodes(path) as pathNodes " +
                            "LIMIT 200",
                    Map.of("ids", nodeIds)
            );

            return buildGraphDataWithScores(result);
        }
    }

    public Map<String, Object> getFullGraph(String repository) {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "MATCH (n:CodeNode) " +
                            (repository != null && !repository.isEmpty() ? "WHERE n.repository = $repository " : "") +
                            "OPTIONAL MATCH (n)-[r]->(m:CodeNode) " +
                            "RETURN n, 1.0 AS score, r, m LIMIT 500",
                    repository != null && !repository.isEmpty() ? Map.of("repository", repository) : Map.of()
            );

            return buildGraphDataWithScores(result);
        }
    }

    public Map<String, Object> getPageRankScores() {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "CALL gds.pageRank.stream('codeGraph') " +
                            "YIELD nodeId, score " +
                            "RETURN gds.util.asNode(nodeId).qualifiedName AS qualifiedName, score " +
                            "ORDER BY score DESC"
            );

            Map<String, Double> scores = new HashMap<>();
            while (result.hasNext()) {
                Record record = result.next();
                scores.put(record.get("qualifiedName").asString(), record.get("score").asDouble());
            }
            return Map.of("scores", scores);
        } catch (Exception e) {
            log.warn("PageRank not available, computing fallback scores");
            return computeFallbackImportanceScores();
        }
    }

    public Map<String, Object> computeFallbackImportanceScores() {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "MATCH (n:CodeNode) " +
                            "OPTIONAL MATCH (n)-[r_out]->() " +
                            "OPTIONAL MATCH ()-[r_in]->(n) " +
                            "WITH n, " +
                            "COUNT(DISTINCT r_out) AS outDegree, " +
                            "COUNT(DISTINCT r_in) AS inDegree " +
                            "RETURN n.qualifiedName AS qualifiedName, " +
                            "(inDegree * 1.5 + outDegree * 0.5 + 1) AS importanceScore " +
                            "ORDER BY importanceScore DESC"
            );

            Map<String, Double> scores = new HashMap<>();
            double maxScore = 1.0;
            List<Record> records = result.list();
            for (Record record : records) {
                maxScore = Math.max(maxScore, record.get("importanceScore").asDouble());
            }
            for (Record record : records) {
                scores.put(record.get("qualifiedName").asString(),
                        record.get("importanceScore").asDouble() / maxScore);
            }
            return Map.of("scores", scores);
        }
    }

    public Map<String, Object> getShortestPath(String startQualifiedName, String endQualifiedName) {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "MATCH (start:CodeNode {qualifiedName: $start}), (end:CodeNode {qualifiedName: $end}) " +
                            "CALL gds.shortestPath.dijkstra.stream({" +
                            "  sourceNode: start, targetNode: end, " +
                            "  relationshipTypes: ['CALLS', 'CONTAINS'], " +
                            "  relationshipWeightProperty: null " +
                            "}) YIELD path " +
                            "RETURN nodes(path) AS pathNodes, relationships(path) AS pathRels",
                    Map.of("start", startQualifiedName, "end", endQualifiedName)
            );

            if (result.hasNext()) {
                Record record = result.next();
                return buildGraphData(
                        record.get("pathNodes").asList(Node.class::cast),
                        record.get("pathRels").asList(Relationship.class::cast)
                );
            }
            return Map.of("nodes", List.of(), "edges", List.of());
        } catch (Exception e) {
            log.warn("Shortest path algorithm not available, using manual search");
            return searchShortestPathFallback(startQualifiedName, endQualifiedName);
        }
    }

    private Map<String, Object> searchShortestPathFallback(String start, String end) {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "MATCH path = (a:CodeNode {qualifiedName: $start})" +
                            "-[:CALLS|CONTAINS*1..5]->(b:CodeNode {qualifiedName: $end}) " +
                            "RETURN nodes(path) AS pathNodes, relationships(path) AS pathRels " +
                            "ORDER BY length(path) ASC LIMIT 1",
                    Map.of("start", start, "end", end)
            );

            if (result.hasNext()) {
                Record record = result.next();
                return buildGraphData(
                        record.get("pathNodes").asList(Node.class::cast),
                        record.get("pathRels").asList(Relationship.class::cast)
                );
            }
            return Map.of("nodes", List.of(), "edges", List.of());
        }
    }

    public List<Map<String, Object>> getNeighbors(String qualifiedName, int depth) {
        try (Session session = driver.session()) {
            Result result = session.run(
                    "MATCH (n:CodeNode {qualifiedName: $name}) " +
                            "MATCH path = (n)-[:CALLS|CONTAINS*1.." + depth + "]-(m:CodeNode) " +
                            "RETURN DISTINCT m, length(path) AS distance " +
                            "ORDER BY distance ASC LIMIT 50",
                    Map.of("name", qualifiedName)
            );

            List<Map<String, Object>> neighbors = new ArrayList<>();
            while (result.hasNext()) {
                Record record = result.next();
                Node node = record.get("m").asNode();
                neighbors.add(Map.of(
                        "qualifiedName", node.get("qualifiedName").asString(""),
                        "name", node.get("name").asString(""),
                        "type", node.get("type").asString(""),
                        "distance", record.get("distance").asInt()
                ));
            }
            return neighbors;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buildGraphDataWithScores(Result result) {
        List<Map<String, Object>> nodesList = new ArrayList<>();
        List<Map<String, Object>> edgesList = new ArrayList<>();
        Map<String, Double> nodeScores = new HashMap<>();
        Set<String> seenNodeIds = new HashSet<>();
        Set<String> seenEdgeIds = new HashSet<>();

        while (result.hasNext()) {
            Record record = result.next();

            try {
                Node n = record.get("n").asNode();
                double score = record.get("score").asDouble(1.0);
                String nodeId = n.get("qualifiedName").asString(n.elementId());
                nodeScores.merge(nodeId, score, Math::max);

                addNode(nodesList, seenNodeIds, n);
            } catch (Exception ignored) {}

            try {
                var rels = record.get("rels");
                if (!rels.isNull()) {
                    for (Relationship rel : rels.asList(Relationship.class::cast)) {
                        addEdge(edgesList, seenEdgeIds, rel);
                        try {
                            Node startNode = rel.startNode();
                            Node endNode = rel.endNode();
                            addNode(nodesList, seenNodeIds, startNode);
                            addNode(nodesList, seenNodeIds, endNode);
                        } catch (Exception ignored) {}
                    }
                }
            } catch (Exception ignored) {}

            try {
                var pathNodes = record.get("pathNodes");
                if (!pathNodes.isNull()) {
                    for (Node node : pathNodes.asList(Node.class::cast)) {
                        addNode(nodesList, seenNodeIds, node);
                    }
                }
            } catch (Exception ignored) {}

            try {
                var r = record.get("r");
                if (!r.isNull()) {
                    addEdge(edgesList, seenEdgeIds, r.asRelationship());
                }
            } catch (Exception ignored) {}

            try {
                var m = record.get("m");
                if (!m.isNull()) {
                    addNode(nodesList, seenNodeIds, m.asNode());
                }
            } catch (Exception ignored) {}
        }

        for (Map<String, Object> node : nodesList) {
            String qName = (String) node.get("qualifiedName");
            if (qName != null && nodeScores.containsKey(qName)) {
                node.putIfAbsent("keywordScore", nodeScores.get(qName));
            }
        }

        return Map.of("nodes", nodesList, "edges", edgesList, "scores", nodeScores);
    }

    private Map<String, Object> buildGraphData(List<Node> nodes, List<Relationship> edges) {
        List<Map<String, Object>> nodesList = new ArrayList<>();
        List<Map<String, Object>> edgesList = new ArrayList<>();
        Set<String> seenNodeIds = new HashSet<>();
        Set<String> seenEdgeIds = new HashSet<>();

        for (Node node : nodes) {
            addNode(nodesList, seenNodeIds, node);
        }
        for (Relationship edge : edges) {
            addEdge(edgesList, seenEdgeIds, edge);
        }

        return Map.of("nodes", nodesList, "edges", edgesList);
    }

    private void addNode(List<Map<String, Object>> nodesList, Set<String> seenNodeIds, Node node) {
        String nodeKey = node.get("qualifiedName").asString(node.elementId());
        if (!seenNodeIds.contains(nodeKey)) {
            seenNodeIds.add(nodeKey);
            Map<String, Object> nodeMap = new HashMap<>();
            nodeMap.put("id", node.get("id").asString(node.elementId()));
            nodeMap.put("qualifiedName", nodeKey);
            nodeMap.put("labels", new ArrayList<>(node.labels()));
            node.asMap().forEach(nodeMap::putIfAbsent);
            nodesList.add(nodeMap);
        }
    }

    private void addEdge(List<Map<String, Object>> edgesList, Set<String> seenEdgeIds, Relationship rel) {
        String edgeId = rel.elementId() + "|" + rel.startNodeElementId() + "|" + rel.endNodeElementId();
        if (!seenEdgeIds.contains(edgeId)) {
            seenEdgeIds.add(edgeId);
            Map<String, Object> edgeMap = new HashMap<>();
            edgeMap.put("id", edgeId);
            edgeMap.put("source", rel.startNodeElementId());
            edgeMap.put("target", rel.endNodeElementId());
            edgeMap.put("type", rel.type());
            try {
                edgeMap.put("sourceQName", rel.startNode().get("qualifiedName").asString(""));
                edgeMap.put("targetQName", rel.endNode().get("qualifiedName").asString(""));
            } catch (Exception ignored) {}
            edgeMap.putAll(rel.asMap());
            edgesList.add(edgeMap);
        }
    }
}
