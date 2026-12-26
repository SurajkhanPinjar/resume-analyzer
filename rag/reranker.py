"""Local-only cross-encoder. Start with python reranker.py."""
from fastapi import FastAPI
from pydantic import BaseModel, Field
from sentence_transformers import CrossEncoder
import uvicorn

app = FastAPI()
model = CrossEncoder("cross-encoder/ms-marco-MiniLM-L-6-v2", max_length=512)


class Request(BaseModel):
    query: str = Field(min_length=1)
    texts: list[str] = Field(min_length=1, max_length=24)


@app.post("/rerank")
def rerank(request: Request):
    pairs = [(request.query, text) for text in request.texts]
    scores = model.predict(pairs, batch_size=8)
    return {"scores": scores.tolist()}


if __name__ == "__main__":
    uvicorn.run(app, host="127.0.0.1", port=8091, access_log=False)
