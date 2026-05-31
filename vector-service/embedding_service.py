from sentence_transformers import SentenceTransformer
import numpy as np


class EmbeddingService:
    def __init__(self, model_name: str = "sentence-transformers/all-MiniLM-L6-v2"):
        self.model = SentenceTransformer(model_name)

    def encode(self, texts: list[str]) -> list[np.ndarray]:
        embeddings = self.model.encode(texts, show_progress_bar=False)
        return [e for e in embeddings]

    def encode_single(self, text: str) -> np.ndarray:
        return self.model.encode([text], show_progress_bar=False)[0]
