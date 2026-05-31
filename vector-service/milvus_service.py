from pymilvus import connections, Collection, FieldSchema, CollectionSchema, DataType, utility
import numpy as np


class MilvusService:
    BASE_COLLECTION = "code_embeddings"

    def __init__(self, host: str = "localhost", port: int = 19530, dimension: int = 384,
                 collection_suffix: str = ""):
        self.host = host
        self.port = port
        self.dimension = dimension
        self.collection_suffix = collection_suffix
        self.collection_name = f"{self.BASE_COLLECTION}{collection_suffix}"
        self._connect()

    def _connect(self):
        try:
            connections.connect(host=self.host, port=self.port)
        except Exception as e:
            print(f"Connection already exists or failed: {e}")

    def ensure_collection(self):
        if utility.has_collection(self.collection_name):
            return

        id_field = FieldSchema(
            name="id",
            dtype=DataType.VARCHAR,
            max_length=256,
            is_primary=True
        )
        embedding_field = FieldSchema(
            name="embedding",
            dtype=DataType.FLOAT_VECTOR,
            dim=self.dimension
        )
        source_field = FieldSchema(
            name="source_code",
            dtype=DataType.VARCHAR,
            max_length=8000
        )
        schema = CollectionSchema(
            fields=[id_field, embedding_field, source_field],
            description=f"Code snippet embeddings{self.collection_suffix}"
        )
        collection = Collection(name=self.collection_name, schema=schema)

        index_params = {
            "metric_type": "COSINE",
            "index_type": "IVF_FLAT",
            "params": {"nlist": 128}
        }
        collection.create_index(field_name="embedding", index_params=index_params)

    def insert(self, ids: list[str], embeddings: list[np.ndarray], source_codes: list[str]):
        try:
            collection = Collection(self.collection_name)
            truncated_sources = [s[:8000] for s in source_codes]
            entities = [ids, [e.tolist() for e in embeddings], truncated_sources]
            collection.insert(entities)
            collection.flush()
        except Exception as e:
            print(f"Insert failed: {e}")

    def search(self, query_embedding: np.ndarray, top_k: int = 20) -> list[dict]:
        try:
            collection = Collection(self.collection_name)
            collection.load()
            search_params = {"metric_type": "COSINE", "params": {"nprobe": 10}}
            results = collection.search(
                data=[query_embedding.tolist()],
                anns_field="embedding",
                param=search_params,
                limit=top_k,
                output_fields=["source_code"]
            )
            output = []
            for hit in results[0]:
                output.append({
                    "id": hit.id,
                    "score": float(hit.score),
                    "source_code": hit.entity.get("source_code", "")
                })
            return output
        except Exception as e:
            print(f"Search failed: {e}")
            return []

    def delete(self):
        if utility.has_collection(self.collection_name):
            utility.drop_collection(self.collection_name)

    def count(self) -> int:
        try:
            collection = Collection(self.collection_name)
            return collection.num_entities
        except Exception:
            return 0
