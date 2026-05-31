from neo4j import GraphDatabase


class Neo4jSync:
    def __init__(self, uri: str, user: str, password: str):
        self.driver = GraphDatabase.driver(uri, auth=(user, password))

    def close(self):
        self.driver.close()

    def fetch_all_nodes(self, repository: str = "") -> list[dict]:
        with self.driver.session() as session:
            query = "MATCH (n:CodeNode) "
            params = {}
            if repository:
                query += "WHERE n.repository = $repository "
                params["repository"] = repository
            query += "RETURN n.id as id, n.qualifiedName as qualifiedName, n.sourceCode as sourceCode, n.name as name, n.type as type"
            result = session.run(query, params)
            return [record.data() for record in result]

    def fetch_all_code(self) -> list[dict]:
        with self.driver.session() as session:
            query = """
                MATCH (n:CodeNode)
                WHERE n.sourceCode IS NOT NULL AND n.sourceCode <> ''
                RETURN n.id as id, 
                       n.qualifiedName as qualifiedName, 
                       n.sourceCode as sourceCode, 
                       n.name as name, 
                       n.type as type
            """
            result = session.run(query)
            return [record.data() for record in result]

    def fetch_methods(self, repository: str = "") -> list[dict]:
        with self.driver.session() as session:
            query = "MATCH (n:CodeNode:Method) "
            params = {}
            if repository:
                query += "WHERE n.repository = $repository "
                params["repository"] = repository
            query += "RETURN n.id as id, n.qualifiedName as qualifiedName, n.sourceCode as sourceCode, n.name as name"
            result = session.run(query, params)
            return [record.data() for record in result]

    def fetch_classes(self, repository: str = "") -> list[dict]:
        with self.driver.session() as session:
            query = "MATCH (n:CodeNode:Class) "
            params = {}
            if repository:
                query += "WHERE n.repository = $repository "
                params["repository"] = repository
            query += "RETURN n.id as id, n.qualifiedName as qualifiedName, n.sourceCode as sourceCode, n.name as name"
            result = session.run(query, params)
            return [record.data() for record in result]

    def get_statistics(self) -> dict:
        with self.driver.session() as session:
            result = session.run("""
                MATCH (n:CodeNode)
                RETURN count(n) as total_nodes,
                       count(CASE WHEN n:Class THEN 1 END) as class_count,
                       count(CASE WHEN n:Method THEN 1 END) as method_count,
                       count(DISTINCT n.repository) as repo_count
            """)
            record = result.single()
            return {
                "total_nodes": record["total_nodes"],
                "class_count": record["class_count"],
                "method_count": record["method_count"],
                "repo_count": record["repo_count"]
            }
