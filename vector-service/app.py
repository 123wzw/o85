from flask import Flask, request, jsonify
from flask_cors import CORS
from embedding_service import EmbeddingService
from milvus_service import MilvusService
from neo4j_sync import Neo4jSync
import os
import threading
import time
from dotenv import load_dotenv
from typing import Dict, Optional

load_dotenv()

app = Flask(__name__)
CORS(app)


class ModelManager:
    def __init__(self):
        self.models: Dict[str, EmbeddingService] = {}
        self.milvus_services: Dict[str, MilvusService] = {}
        self.active_model_id: str = "default"
        self.index_building: Dict[str, bool] = {}
        self._lock = threading.Lock()

    def load_model(self, model_id: str, model_path: str, dimension: int) -> bool:
        try:
            with self._lock:
                if model_id not in self.models:
                    self.models[model_id] = EmbeddingService(model_name=model_path)
                    self.milvus_services[model_id] = MilvusService(
                        host=os.getenv("MILVUS_HOST", "localhost"),
                        port=int(os.getenv("MILVUS_PORT", "19530")),
                        dimension=dimension,
                        collection_suffix=f"_{model_id}"
                    )
                    self.milvus_services[model_id].ensure_collection()
                return True
        except Exception as e:
            print(f"Failed to load model {model_id}: {e}")
            return False

    def unload_model(self, model_id: str) -> bool:
        try:
            with self._lock:
                if model_id == "default":
                    return False
                if model_id in self.models:
                    del self.models[model_id]
                if model_id in self.milvus_services:
                    del self.milvus_services[model_id]
                return True
        except Exception as e:
            print(f"Failed to unload model {model_id}: {e}")
            return False

    def switch_model(self, model_id: str) -> bool:
        with self._lock:
            if model_id in self.models:
                self.active_model_id = model_id
                return True
            return False

    def get_embedding_service(self, model_id: Optional[str] = None) -> EmbeddingService:
        mid = model_id or self.active_model_id
        return self.models[mid]

    def get_milvus_service(self, model_id: Optional[str] = None) -> MilvusService:
        mid = model_id or self.active_model_id
        return self.milvus_services[mid]

    def build_index_background(self, model_id: str, neo4j_sync: Neo4jSync, repository: str = ""):
        def build():
            self.index_building[model_id] = True
            try:
                print(f"Starting index build for model {model_id}...")
                nodes = neo4j_sync.fetch_all_nodes(repository) if repository else neo4j_sync.fetch_all_code()
                if not nodes:
                    print("No nodes to index")
                    return

                texts = [n.get("sourceCode", "")[:2000] for n in nodes]
                ids = [n.get("qualifiedName", n.get("id", "")) for n in nodes]

                embedding_service = self.get_embedding_service(model_id)
                milvus_service = self.get_milvus_service(model_id)

                batch_size = 32
                for i in range(0, len(ids), batch_size):
                    batch_ids = ids[i:i + batch_size]
                    batch_texts = texts[i:i + batch_size]
                    batch_embeddings = embedding_service.encode(batch_texts)
                    milvus_service.insert(batch_ids, batch_embeddings, batch_texts)
                    print(f"Indexed {min(i + batch_size, len(ids))}/{len(ids)} vectors for model {model_id}")

                print(f"Index build completed for model {model_id}, total {len(ids)} vectors")
            except Exception as e:
                print(f"Index build failed for model {model_id}: {e}")
            finally:
                self.index_building[model_id] = False

        thread = threading.Thread(target=build)
        thread.daemon = True
        thread.start()

    def hot_swap_index(self, model_id: str, neo4j_sync: Neo4jSync, repository: str = "") -> dict:
        if self.index_building.get(model_id, False):
            return {"status": "building", "message": "Index is already being built"}

        temp_collection = f"{model_id}_temp_{int(time.time())}"
        original_collection = self.milvus_services[model_id].collection_name

        def build_and_swap():
            self.index_building[model_id] = True
            try:
                temp_milvus = MilvusService(
                    host=os.getenv("MILVUS_HOST", "localhost"),
                    port=int(os.getenv("MILVUS_PORT", "19530")),
                    dimension=self.milvus_services[model_id].dimension,
                    collection_suffix=f"_{temp_collection}"
                )
                temp_milvus.ensure_collection()

                nodes = neo4j_sync.fetch_all_nodes(repository) if repository else neo4j_sync.fetch_all_code()
                texts = [n.get("sourceCode", "")[:2000] for n in nodes]
                ids = [n.get("qualifiedName", n.get("id", "")) for n in nodes]

                embedding_service = self.get_embedding_service(model_id)
                batch_size = 32
                for i in range(0, len(ids), batch_size):
                    batch_ids = ids[i:i + batch_size]
                    batch_texts = texts[i:i + batch_size]
                    batch_embeddings = embedding_service.encode(batch_texts)
                    temp_milvus.insert(batch_ids, batch_embeddings, batch_texts)

                self.milvus_services[model_id] = temp_milvus
                print(f"Hot swap completed for model {model_id}, {len(ids)} vectors")

            except Exception as e:
                print(f"Hot swap failed: {e}")
            finally:
                self.index_building[model_id] = False

        thread = threading.Thread(target=build_and_swap)
        thread.daemon = True
        thread.start()

        return {"status": "started", "message": "Hot swap index build started in background"}


model_manager = ModelManager()

neo4j_sync = Neo4jSync(
    uri=os.getenv("NEO4J_URI", "bolt://localhost:7687"),
    user=os.getenv("NEO4J_USER", "neo4j"),
    password=os.getenv("NEO4J_PASSWORD", "codesearch2024")
)

model_manager.load_model(
    "default",
    os.getenv("EMBEDDING_MODEL", "sentence-transformers/all-MiniLM-L6-v2"),
    int(os.getenv("EMBEDDING_DIMENSION", "384"))
)


@app.route("/embed", methods=["POST"])
def embed():
    data = request.get_json()
    texts = data.get("texts", [])
    model_id = data.get("model_id")
    if not texts:
        return jsonify({"error": "No texts provided"}), 400
    embedding_service = model_manager.get_embedding_service(model_id)
    embeddings = embedding_service.encode(texts)
    return jsonify({"embeddings": [e.tolist() for e in embeddings]})


@app.route("/search", methods=["POST"])
def search():
    data = request.get_json()
    query = data.get("query", "")
    top_k = data.get("top_k", 20)
    model_id = data.get("model_id")
    if not query:
        return jsonify({"error": "No query provided"}), 400

    embedding_service = model_manager.get_embedding_service(model_id)
    milvus_service = model_manager.get_milvus_service(model_id)

    query_embedding = embedding_service.encode_single(query)
    results = milvus_service.search(query_embedding, top_k)
    return jsonify({"results": results})


@app.route("/index-repo", methods=["POST"])
def index_repo():
    data = request.get_json()
    repository = data.get("repository", "")
    model_id = data.get("model_id")
    if not repository:
        return jsonify({"error": "No repository specified"}), 400

    nodes = neo4j_sync.fetch_all_nodes(repository)
    if not nodes:
        return jsonify({"status": "no_nodes", "count": 0})

    texts = [n.get("sourceCode", "")[:2000] for n in nodes]
    ids = [n.get("qualifiedName", n.get("id", "")) for n in nodes]

    embedding_service = model_manager.get_embedding_service(model_id)
    milvus_service = model_manager.get_milvus_service(model_id)

    embeddings = embedding_service.encode(texts)
    milvus_service.insert(ids, embeddings, texts)

    return jsonify({"status": "success", "count": len(ids)})


@app.route("/model/load", methods=["POST"])
def model_load():
    data = request.get_json()
    model_id = data.get("model_id", "")
    model_path = data.get("model_path", "")
    dimension = data.get("dimension", 768)

    if not model_id or not model_path:
        return jsonify({"status": "error", "message": "model_id and model_path required"}), 400

    if model_manager.load_model(model_id, model_path, dimension):
        return jsonify({"status": "success", "message": f"Model {model_id} loaded"})
    return jsonify({"status": "error", "message": "Failed to load model"}), 500


@app.route("/model/switch", methods=["POST"])
def model_switch():
    data = request.get_json()
    model_id = data.get("model_id", "")

    if model_manager.switch_model(model_id):
        return jsonify({
            "status": "success",
            "message": f"Switched to model {model_id}",
            "active_model": model_id
        })
    return jsonify({"status": "error", "message": "Model not found"}), 404


@app.route("/model/delete", methods=["POST"])
def model_delete():
    data = request.get_json()
    model_id = data.get("model_id", "")

    if model_manager.unload_model(model_id):
        return jsonify({"status": "success", "message": f"Model {model_id} deleted"})
    return jsonify({"status": "error", "message": "Cannot delete model"}), 400


@app.route("/model/status", methods=["GET"])
def model_status():
    model_id = request.args.get("model_id", model_manager.active_model_id)
    is_loaded = model_id in model_manager.models
    is_building = model_manager.index_building.get(model_id, False)

    return jsonify({
        "model_id": model_id,
        "active": model_id == model_manager.active_model_id,
        "loaded": is_loaded,
        "building_index": is_building
    })


@app.route("/model/list", methods=["GET"])
def model_list():
    models_info = []
    for mid in model_manager.models.keys():
        models_info.append({
            "model_id": mid,
            "active": mid == model_manager.active_model_id,
            "building_index": model_manager.index_building.get(mid, False)
        })
    return jsonify({"models": models_info, "active_model": model_manager.active_model_id})


@app.route("/index/rebuild", methods=["POST"])
def index_rebuild():
    data = request.get_json()
    model_id = data.get("model_id", model_manager.active_model_id)
    repository = data.get("repository", "")

    if model_id not in model_manager.models:
        return jsonify({"status": "error", "message": "Model not found"}), 404

    model_manager.build_index_background(model_id, neo4j_sync, repository)
    return jsonify({"status": "started", "message": "Index rebuild started in background"})


@app.route("/index/hot-swap", methods=["POST"])
def index_hot_swap():
    data = request.get_json()
    model_id = data.get("model_id", model_manager.active_model_id)
    repository = data.get("repository", "")

    if model_id not in model_manager.models:
        return jsonify({"status": "error", "message": "Model not found"}), 404

    result = model_manager.hot_swap_index(model_id, neo4j_sync, repository)
    return jsonify(result)


@app.route("/health", methods=["GET"])
def health():
    return jsonify({
        "status": "ok",
        "active_model": model_manager.active_model_id,
        "loaded_models": list(model_manager.models.keys())
    })


if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.getenv("FLASK_PORT", "5000")), debug=True, use_reloader=False)
